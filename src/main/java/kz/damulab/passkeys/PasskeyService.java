package kz.damulab.passkeys;

import java.io.IOException;
import java.security.SecureRandom;
import java.util.List;
import java.util.Optional;
import java.util.SortedSet;
import java.util.TreeSet;

import com.yubico.webauthn.AssertionRequest;
import com.yubico.webauthn.AssertionResult;
import com.yubico.webauthn.FinishAssertionOptions;
import com.yubico.webauthn.FinishRegistrationOptions;
import com.yubico.webauthn.RegistrationResult;
import com.yubico.webauthn.RelyingParty;
import com.yubico.webauthn.StartAssertionOptions;
import com.yubico.webauthn.StartRegistrationOptions;
import com.yubico.webauthn.data.AuthenticatorAssertionResponse;
import com.yubico.webauthn.data.AuthenticatorAttachment;
import com.yubico.webauthn.data.AuthenticatorAttestationResponse;
import com.yubico.webauthn.data.AuthenticatorSelectionCriteria;
import com.yubico.webauthn.data.AuthenticatorTransport;
import com.yubico.webauthn.data.ByteArray;
import com.yubico.webauthn.data.ClientAssertionExtensionOutputs;
import com.yubico.webauthn.data.ClientRegistrationExtensionOutputs;
import com.yubico.webauthn.data.PublicKeyCredential;
import com.yubico.webauthn.data.PublicKeyCredentialCreationOptions;
import com.yubico.webauthn.data.PublicKeyCredentialDescriptor;
import com.yubico.webauthn.data.PublicKeyCredentialHint;
import com.yubico.webauthn.data.PublicKeyCredentialRequestOptions;
import com.yubico.webauthn.data.PublicKeyCredentialType;
import com.yubico.webauthn.data.ResidentKeyRequirement;
import com.yubico.webauthn.data.UserIdentity;
import com.yubico.webauthn.data.UserVerificationRequirement;
import com.yubico.webauthn.data.exception.Base64UrlException;
import com.yubico.webauthn.exception.AssertionFailedException;
import com.yubico.webauthn.exception.RegistrationFailedException;
import kz.damulab.users.AppUser;
import kz.damulab.users.AppUserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Выполняет серверную часть WebAuthn: выдаёт challenge, проверяет ответ системной биометрии
 * и хранит только публичный ключ. Отпечаток и другой биометрический материал на сервер не передаются.
 */
@Service
public class PasskeyService {

    private static final int USER_HANDLE_BYTES = 32;

    private final SecureRandom secureRandom = new SecureRandom();
    private final RelyingParty relyingParty;
    private final AppUserRepository users;
    private final PasskeyCredentialRepository credentials;

    public PasskeyService(
            RelyingParty relyingParty,
            AppUserRepository users,
            PasskeyCredentialRepository credentials
    ) {
        this.relyingParty = relyingParty;
        this.users = users;
        this.credentials = credentials;
    }

    /** Создаёт одноразовые параметры регистрации встроенного passkey для вошедшего пользователя. */
    @Transactional
    public PublicKeyCredentialCreationOptions startRegistration(String username) {
        AppUser user = users.findByEmailIgnoreCase(username)
                .orElseThrow(() -> new PasskeyException("User not found"));
        byte[] userHandle = ensureUserHandle(user);

        return relyingParty.startRegistration(StartRegistrationOptions.builder()
                .user(UserIdentity.builder()
                        .name(user.getEmail())
                        .displayName(user.getFullName())
                        .id(new ByteArray(userHandle))
                        .build())
                .authenticatorSelection(AuthenticatorSelectionCriteria.builder()
                        // Настройка открывается из PWA именно для биометрии этого телефона/компьютера.
                        // PLATFORM убирает выбор внешнего USB/NFC-ключа и оставляет системный
                        // механизм устройства: отпечаток, Face ID/Windows Hello или резервный PIN.
                        .authenticatorAttachment(AuthenticatorAttachment.PLATFORM)
                        // REQUIRED даёт настоящий discoverable passkey: на странице входа не нужно
                        // заранее вводить email, устройство само возвращает связанный userHandle.
                        .residentKey(ResidentKeyRequirement.REQUIRED)
                        .userVerification(UserVerificationRequirement.REQUIRED)
                        .build())
                // Chrome/Edge не предлагают телефон по QR и USB-ключ, сразу открывают биометрию устройства.
                .hints(PublicKeyCredentialHint.CLIENT_DEVICE)
                .build());
    }

    /** Проверяет attestation против сохранённого challenge/origin/RP ID и сохраняет публичный ключ. */
    @Transactional
    public void finishRegistration(String username, String requestJson, String credentialJson) {
        AppUser user = users.findByEmailIgnoreCase(username)
                .orElseThrow(() -> new PasskeyException("User not found"));
        try {
            PublicKeyCredentialCreationOptions request = PublicKeyCredentialCreationOptions.fromJson(requestJson);
            // Смена аккаунта в соседней вкладке не должна привязать ключ к другому владельцу.
            if (!request.getUser().getId().equals(new ByteArray(user.getWebAuthnUserHandle()))) {
                throw new PasskeyException("Registration account changed");
            }
            PublicKeyCredential<AuthenticatorAttestationResponse, ClientRegistrationExtensionOutputs> response =
                    PublicKeyCredential.parseRegistrationResponseJson(credentialJson);
            RegistrationResult result = relyingParty.finishRegistration(FinishRegistrationOptions.builder()
                    .request(request)
                    .response(response)
                    .build());
            PasskeyCredential credential = new PasskeyCredential(
                    user,
                    result.getKeyId().getId().getBase64Url(),
                    result.getPublicKeyCose().getBytes(),
                    result.getSignatureCount(),
                    result.isDiscoverable().orElse(false),
                    result.isBackupEligible(),
                    result.isBackedUp()
            );
            // Пустой набор для браузеров без getTransports(): тогда ограничений при входе не будет.
            credential.setTransports(result.getKeyId().getTransports().orElse(new TreeSet<>()));
            credentials.save(credential);
        } catch (IOException | RegistrationFailedException | RuntimeException ex) {
            throw new PasskeyException("Passkey registration failed", ex);
        }
    }

    /**
     * Создаёт challenge входа. Пустой username запускает passwordless-поиск discoverable passkey,
     * а переданный email сохраняет совместимость со старыми недискаверируемыми ключами.
     */
    @Transactional(readOnly = true)
    public AssertionRequest startLogin(String username) {
        return startLogin(username, null);
    }

    /**
     * Как {@link #startLogin(String)}, но если устройство помнит ID своего встроенного ключа,
     * запрос сужается до него одного с транспортом internal. Тогда ОС не показывает выбор
     * «где взять ключ» (телефон, USB, другой менеджер паролей), а сразу просит отпечаток или PIN.
     * ID ключа не секрет: подпись всё равно проверяется, а неизвестный ID тихо даёт обычный запрос.
     */
    @Transactional(readOnly = true)
    public AssertionRequest startLogin(String username, String deviceCredentialId) {
        Optional<PasskeyCredential> deviceCredential = Optional.ofNullable(deviceCredentialId)
                .map(String::trim)
                .filter(value -> !value.isBlank() && value.length() <= 512)
                .flatMap(credentials::findFirstByCredentialId);
        if (deviceCredential.isPresent()) {
            return startDeviceLogin(deviceCredential.get());
        }
        Optional<String> normalizedUsername = Optional.ofNullable(username)
                .map(String::trim)
                .filter(value -> !value.isBlank());
        if (normalizedUsername.isPresent()
                && !credentials.existsByUserEmailIgnoreCase(normalizedUsername.get())) {
            throw new PasskeyException("key_not_found", "Для этого аккаунта не найден ключ доступа. Войдите по паролю и включите биометрию в профиле.");
        }
        StartAssertionOptions.StartAssertionOptionsBuilder builder = StartAssertionOptions.builder()
                .userVerification(UserVerificationRequirement.REQUIRED);
        normalizedUsername.ifPresent(builder::username);
        return relyingParty.startAssertion(builder.build());
    }

    private AssertionRequest startDeviceLogin(PasskeyCredential credential) {
        String email = credential.getUser().getEmail();
        AssertionRequest request = relyingParty.startAssertion(StartAssertionOptions.builder()
                .username(email)
                .userVerification(UserVerificationRequirement.REQUIRED)
                .hints(PublicKeyCredentialHint.CLIENT_DEVICE)
                .build());
        // Браузер сохраняет ID только после входа встроенным authenticator (attachment=platform),
        // поэтому internal здесь верен и для старых ключей без сохранённых transports.
        SortedSet<AuthenticatorTransport> transports = new TreeSet<>(List.of(AuthenticatorTransport.INTERNAL));
        PublicKeyCredentialDescriptor descriptor = PublicKeyCredentialDescriptor.builder()
                .id(byteArrayFromBase64Url(credential.getCredentialId()))
                .type(PublicKeyCredentialType.PUBLIC_KEY)
                .transports(transports)
                .build();
        PublicKeyCredentialRequestOptions options = request.getPublicKeyCredentialRequestOptions().toBuilder()
                .allowCredentials(List.of(descriptor))
                .build();
        return request.toBuilder().publicKeyCredentialRequestOptions(options).build();
    }

    /** Проверяет подпись authenticator и возвращает email владельца подтверждённого ключа. */
    @Transactional
    public String finishLogin(String requestJson, String credentialJson) {
        try {
            AssertionRequest request = AssertionRequest.fromJson(requestJson);
            PublicKeyCredential<AuthenticatorAssertionResponse, ClientAssertionExtensionOutputs> response =
                    PublicKeyCredential.parseAssertionResponseJson(credentialJson);
            // После неудачной настройки ключ может остаться на телефоне без записи на сервере.
            if (!credentials.existsByCredentialId(response.getId().getBase64Url())) {
                throw new PasskeyException("key_not_registered",
                        "Этот ключ не зарегистрирован в Damulab. Войдите по паролю или через Google "
                                + "и заново включите биометрию в профиле.");
            }
            AssertionResult result = relyingParty.finishAssertion(FinishAssertionOptions.builder()
                    .request(request)
                    .response(response)
                    .build());
            if (!result.isSuccess()) {
                throw new PasskeyException("Passkey authentication failed");
            }
            PasskeyCredential credential = credentials.findByCredentialIdAndUserWebAuthnUserHandle(
                            result.getCredentialId().getBase64Url(),
                            result.getUserHandle().getBytes()
                    )
                    .orElseThrow(() -> new PasskeyException("Passkey credential not found"));
            credential.markUsed(result.getSignatureCount(), result.isBackedUp());
            return result.getUsername();
        } catch (PasskeyException ex) {
            throw ex;
        } catch (IOException | AssertionFailedException | RuntimeException ex) {
            throw new PasskeyException("Passkey authentication failed", ex);
        }
    }

    /**
     * Данные для WebAuthn Signal API: менеджер паролей удаляет ключи этого аккаунта, которых нет
     * в базе, и обновляет имя на карточке ключа. Пустой результат — у аккаунта ещё нет ключей.
     */
    @Transactional(readOnly = true)
    public Optional<PasskeySignals> signals(String username) {
        return users.findByEmailIgnoreCase(username)
                .filter(user -> user.getWebAuthnUserHandle() != null)
                .map(user -> new PasskeySignals(
                        new ByteArray(user.getWebAuthnUserHandle()).getBase64Url(),
                        credentials.findAllByUserEmailIgnoreCase(username).stream()
                                .map(PasskeyCredential::getCredentialId)
                                .toList(),
                        user.getEmail(),
                        user.getFullName()
                ));
    }

    public record PasskeySignals(String userId, List<String> credentialIds, String name, String displayName) {
    }

    /** Показывает, есть ли у аккаунта хотя бы один сохранённый публичный WebAuthn-ключ. */
    @Transactional(readOnly = true)
    public boolean hasPasskey(String username) {
        return credentials.existsByUserEmailIgnoreCase(username);
    }

    private ByteArray byteArrayFromBase64Url(String value) {
        try {
            return ByteArray.fromBase64Url(value);
        } catch (Base64UrlException ex) {
            throw new IllegalStateException("Invalid stored passkey credential id", ex);
        }
    }

    private byte[] ensureUserHandle(AppUser user) {
        byte[] userHandle = user.getWebAuthnUserHandle();
        if (userHandle != null) {
            return userHandle;
        }
        byte[] generated = new byte[USER_HANDLE_BYTES];
        secureRandom.nextBytes(generated);
        user.setWebAuthnUserHandle(generated);
        users.save(user);
        return generated;
    }
}
