package kz.damulab.auth;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Настройки подтверждения email и отправки писем через SMTP.BZ (HTTP API или SMTP).
 *
 * <p>Поведение управляется ключами {@code damulab.email-verification.*}. При выключенном
 * {@code enabled} регистрация остаётся синхронной и сразу активирует пользователя — это удобно
 * для локальной разработки. В production секрет API передаётся только через окружение.</p>
 */
@Component
@ConfigurationProperties(prefix = "damulab.email-verification")
public class EmailVerificationProperties {

    private boolean enabled;
    private String publicBaseUrl = "http://localhost:8080";
    private Duration tokenTtl = Duration.ofHours(24);
    private Duration resendCooldown = Duration.ofMinutes(1);
    private String apiBaseUrl = "https://api.smtp.bz/v1";
    private String apiKey;
    private String from;
    private String senderName = "Damulab";
    private Transport transport = Transport.API;
    private final Smtp smtp = new Smtp();

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getPublicBaseUrl() {
        return publicBaseUrl;
    }

    public void setPublicBaseUrl(String publicBaseUrl) {
        this.publicBaseUrl = publicBaseUrl;
    }

    public Duration getTokenTtl() {
        return tokenTtl;
    }

    public void setTokenTtl(Duration tokenTtl) {
        this.tokenTtl = tokenTtl;
    }

    public Duration getResendCooldown() {
        return resendCooldown;
    }

    public void setResendCooldown(Duration resendCooldown) {
        this.resendCooldown = resendCooldown;
    }

    public String getApiBaseUrl() {
        return apiBaseUrl;
    }

    public void setApiBaseUrl(String apiBaseUrl) {
        this.apiBaseUrl = apiBaseUrl;
    }

    public String getApiKey() {
        return apiKey;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }

    public String getFrom() {
        return from;
    }

    public void setFrom(String from) {
        this.from = from;
    }

    public String getSenderName() {
        return senderName;
    }

    public void setSenderName(String senderName) {
        this.senderName = senderName;
    }

    public Transport getTransport() {
        return transport;
    }

    public void setTransport(Transport transport) {
        this.transport = transport;
    }

    public Smtp getSmtp() {
        return smtp;
    }

    /** Способ отправки: HTTP API SMTP.BZ или обычный SMTP. */
    public enum Transport {
        API,
        SMTP
    }

    /** Доступ к SMTP-серверу; используется только при {@code transport=SMTP}. */
    public static class Smtp {

        private String host = "connect.smtp.bz";
        private int port = 587;
        private String username;
        private String password;
        /** Отключается только в тестах с локальным сервером без TLS. */
        private boolean starttlsRequired = true;

        public String getHost() {
            return host;
        }

        public void setHost(String host) {
            this.host = host;
        }

        public int getPort() {
            return port;
        }

        public void setPort(int port) {
            this.port = port;
        }

        public String getUsername() {
            return username;
        }

        public void setUsername(String username) {
            this.username = username;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }

        public boolean isStarttlsRequired() {
            return starttlsRequired;
        }

        public void setStarttlsRequired(boolean starttlsRequired) {
            this.starttlsRequired = starttlsRequired;
        }
    }
}
