package kz.damulab.auth;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

import jakarta.mail.MessagingException;
import jakarta.mail.SendFailedException;
import jakarta.mail.internet.MimeMessage;

/**
 * Отправка готового HTML-письма по обычному SMTP со STARTTLS.
 *
 * <p>Запасной путь на случай, когда HTTP API провайдера недоступен с сервера. Включается
 * настройкой {@code damulab.email-verification.transport=SMTP}. В логах нет адресов,
 * паролей и ссылок с токенами.</p>
 */
@Component
public class SmtpMailTransport {

    private static final Logger log = LoggerFactory.getLogger(SmtpMailTransport.class);
    private static final String TIMEOUT_MS = "10000";

    private final EmailVerificationProperties properties;

    public SmtpMailTransport(EmailVerificationProperties properties) {
        this.properties = properties;
    }

    /**
     * Передаёт письмо SMTP-серверу.
     *
     * @throws EmailDeliveryException при ошибке настройки, сети или отказе сервера
     */
    public EmailSendResult send(String to, String subject, String html) {
        EmailVerificationProperties.Smtp smtp = properties.getSmtp();
        requireConfigured(smtp.getHost(), "EMAIL_SMTP_HOST");
        requireConfigured(smtp.getUsername(), "EMAIL_SMTP_USERNAME");
        requireConfigured(smtp.getPassword(), "EMAIL_SMTP_PASSWORD");
        requireConfigured(properties.getFrom(), "EMAIL_FROM");

        JavaMailSenderImpl sender = createSender(smtp);
        try {
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, false, StandardCharsets.UTF_8.name());
            helper.setFrom(properties.getFrom(), properties.getSenderName());
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(html, true);
            sender.send(message);
            // Message-ID назначает JavaMail при отправке; кода HTTP у SMTP нет.
            return new EmailSendResult(true, to, message.getMessageID(), null);
        } catch (MailAuthenticationException ex) {
            throw failure(EmailDeliveryAttemptStatus.CONFIGURATION_ERROR, "SMTP_AUTH_FAILED",
                    "SMTP-сервер не принял логин или пароль", ex);
        } catch (MailSendException ex) {
            // Отказ по адресу или отправителю отличаем от обрыва связи: повтор во втором случае имеет смысл.
            boolean rejected = ex.getFailedMessages().values().stream()
                    .anyMatch(SendFailedException.class::isInstance);
            throw rejected
                    ? failure(EmailDeliveryAttemptStatus.REJECTED, "PROVIDER_REJECTED",
                            "SMTP-сервер отклонил письмо", ex)
                    : failure(EmailDeliveryAttemptStatus.NETWORK_ERROR, "PROVIDER_UNAVAILABLE",
                            "SMTP-сервер недоступен", ex);
        } catch (MailException | MessagingException | UnsupportedEncodingException ex) {
            throw failure(EmailDeliveryAttemptStatus.INVALID_RESPONSE, "PROVIDER_CLIENT_ERROR",
                    "Не удалось подготовить или отправить письмо", ex);
        }
    }

    private JavaMailSenderImpl createSender(EmailVerificationProperties.Smtp smtp) {
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(smtp.getHost());
        sender.setPort(smtp.getPort());
        sender.setUsername(smtp.getUsername());
        sender.setPassword(smtp.getPassword());
        sender.setDefaultEncoding(StandardCharsets.UTF_8.name());

        Properties mail = sender.getJavaMailProperties();
        mail.setProperty("mail.smtp.auth", "true");
        // Без TLS пароль ушёл бы открытым текстом, поэтому шифрование обязательно.
        mail.setProperty("mail.smtp.starttls.enable", "true");
        mail.setProperty("mail.smtp.starttls.required", Boolean.toString(smtp.isStarttlsRequired()));
        mail.setProperty("mail.smtp.ssl.checkserveridentity", "true");
        // По умолчанию JavaMail ждёт бесконечно: регистрация не должна зависать вместе с почтой.
        mail.setProperty("mail.smtp.connectiontimeout", TIMEOUT_MS);
        mail.setProperty("mail.smtp.timeout", TIMEOUT_MS);
        mail.setProperty("mail.smtp.writetimeout", TIMEOUT_MS);
        return sender;
    }

    private void requireConfigured(String value, String envName) {
        if (value == null || value.isBlank()) {
            throw new EmailDeliveryException(EmailDeliveryAttemptStatus.CONFIGURATION_ERROR, null,
                    "MISSING_CONFIGURATION", "Не задана переменная " + envName);
        }
    }

    private EmailDeliveryException failure(
            EmailDeliveryAttemptStatus status, String code, String message, Exception cause
    ) {
        log.warn("Ошибка отправки по SMTP: status={}, code={}", status, code);
        return new EmailDeliveryException(status, null, code, message, cause);
    }
}
