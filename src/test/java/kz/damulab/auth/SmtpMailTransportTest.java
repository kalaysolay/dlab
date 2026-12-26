package kz.damulab.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import kz.damulab.parentlink.SmtpBzParentLinkInvitationEmailSender;
import kz.damulab.users.AppUser;

/** Проверяет отправку по SMTP на локальном учебном сервере, без внешней сети. */
class SmtpMailTransportTest {

    private FakeSmtpServer server;

    @AfterEach
    void stopServer() throws IOException {
        if (server != null) {
            server.close();
        }
    }

    @Test
    void deliversVerificationEmailThroughSmtp() throws IOException {
        server = new FakeSmtpServer("235 ok", "250 ok");
        EmailVerificationProperties properties = properties(server.port());

        EmailSendResult result = new SmtpBzVerificationEmailSender(
                properties, RestClient.builder(), new SmtpMailTransport(properties)
        ).sendVerificationEmail(new AppUser("student@example.com", "hash", "Student", null), "test_token-123");

        assertThat(result.result()).isTrue();
        assertThat(result.recipientEmail()).isEqualTo("student@example.com");
        assertThat(result.providerMessageId()).isNotBlank().hasSizeLessThanOrEqualTo(255);
        assertThat(result.httpStatus()).isNull();
        assertThat(server.lines()).anyMatch(line -> line.startsWith("MAIL FROM:<no-reply@damulab.kz>"));
        assertThat(server.lines()).anyMatch(line -> line.startsWith("RCPT TO:<student@example.com>"));
        assertThat(server.lines()).anyMatch(line -> line.startsWith("Content-Type: text/html;charset=UTF-8"));
    }

    @Test
    void deliversParentInvitationThroughSmtp() throws IOException {
        server = new FakeSmtpServer("235 ok", "250 ok");
        EmailVerificationProperties properties = properties(server.port());

        EmailSendResult result = new SmtpBzParentLinkInvitationEmailSender(
                properties, RestClient.builder(), new SmtpMailTransport(properties)
        ).sendInvitation("student@example.com", "secret_token");

        assertThat(result.result()).isTrue();
        assertThat(server.lines()).anyMatch(line -> line.startsWith("RCPT TO:<student@example.com>"));
    }

    @Test
    void reportsWrongCredentialsAsConfigurationError() throws IOException {
        server = new FakeSmtpServer("535 authentication failed", "250 ok");

        EmailDeliveryException error = sendExpectingFailure(properties(server.port()));

        assertThat(error.getStatus()).isEqualTo(EmailDeliveryAttemptStatus.CONFIGURATION_ERROR);
        assertThat(error.getErrorCode()).isEqualTo("SMTP_AUTH_FAILED");
        assertThat(error.getMessage()).doesNotContain("smtp-password");
    }

    @Test
    void reportsRejectedRecipient() throws IOException {
        server = new FakeSmtpServer("235 ok", "550 no such user");

        EmailDeliveryException error = sendExpectingFailure(properties(server.port()));

        assertThat(error.getStatus()).isEqualTo(EmailDeliveryAttemptStatus.REJECTED);
    }

    @Test
    void reportsUnavailableServerAsNetworkError() throws IOException {
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0)) {
            closedPort = socket.getLocalPort();
        }

        EmailDeliveryException error = sendExpectingFailure(properties(closedPort));

        assertThat(error.getStatus()).isEqualTo(EmailDeliveryAttemptStatus.NETWORK_ERROR);
    }

    @Test
    void neverSendsPasswordWhenServerHasNoTls() throws IOException {
        server = new FakeSmtpServer("235 ok", "250 ok");
        EmailVerificationProperties properties = properties(server.port());
        properties.getSmtp().setStarttlsRequired(true);

        sendExpectingFailure(properties);

        assertThat(server.lines()).noneMatch(line -> line.startsWith("AUTH"));
    }

    @Test
    void reportsMissingPassword() {
        EmailVerificationProperties properties = properties(1);
        properties.getSmtp().setPassword("");

        EmailDeliveryException error = sendExpectingFailure(properties);

        assertThat(error.getStatus()).isEqualTo(EmailDeliveryAttemptStatus.CONFIGURATION_ERROR);
        assertThat(error.getMessage()).contains("EMAIL_SMTP_PASSWORD");
    }

    private EmailDeliveryException sendExpectingFailure(EmailVerificationProperties properties) {
        return catchThrowableOfType(
                () -> new SmtpMailTransport(properties).send("student@example.com", "Тема", "<p>Текст</p>"),
                EmailDeliveryException.class
        );
    }

    private EmailVerificationProperties properties(int port) {
        EmailVerificationProperties properties = new EmailVerificationProperties();
        properties.setTransport(EmailVerificationProperties.Transport.SMTP);
        properties.setFrom("no-reply@damulab.kz");
        properties.setPublicBaseUrl("https://damulab.kz");
        properties.getSmtp().setHost("127.0.0.1");
        properties.getSmtp().setPort(port);
        properties.getSmtp().setUsername("smtp-user");
        properties.getSmtp().setPassword("smtp-password");
        properties.getSmtp().setStarttlsRequired(false);
        return properties;
    }

    /** Минимальный SMTP-сервер: отвечает на команды JavaMail и запоминает полученные строки. */
    private static final class FakeSmtpServer implements AutoCloseable {

        private final ServerSocket socket = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"));
        private final List<String> lines = new CopyOnWriteArrayList<>();
        private final String authReply;
        private final String recipientReply;

        FakeSmtpServer(String authReply, String recipientReply) throws IOException {
            this.authReply = authReply;
            this.recipientReply = recipientReply;
            Thread thread = new Thread(this::serve, "fake-smtp");
            thread.setDaemon(true);
            thread.start();
        }

        int port() {
            return socket.getLocalPort();
        }

        List<String> lines() {
            return lines;
        }

        private void serve() {
            try (Socket client = socket.accept();
                    BufferedReader in = new BufferedReader(
                            new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8));
                    OutputStream out = client.getOutputStream()) {
                reply(out, "220 fake");
                boolean data = false;
                for (String line = in.readLine(); line != null; line = in.readLine()) {
                    lines.add(line);
                    if (data) {
                        // Тело письма заканчивается строкой из одной точки.
                        if (line.equals(".")) {
                            data = false;
                            reply(out, "250 queued");
                        }
                    } else if (line.startsWith("EHLO")) {
                        reply(out, "250-fake\r\n250 AUTH PLAIN");
                    } else if (line.startsWith("AUTH")) {
                        reply(out, authReply);
                    } else if (line.startsWith("RCPT")) {
                        reply(out, recipientReply);
                    } else if (line.equals("DATA")) {
                        data = true;
                        reply(out, "354 go");
                    } else if (line.equals("QUIT")) {
                        reply(out, "221 bye");
                        return;
                    } else {
                        reply(out, "250 ok");
                    }
                }
            } catch (IOException ignored) {
                // Клиент или тест закрыл соединение.
            }
        }

        private void reply(OutputStream out, String text) throws IOException {
            out.write((text + "\r\n").getBytes(StandardCharsets.US_ASCII));
            out.flush();
        }

        @Override
        public void close() throws IOException {
            socket.close();
        }
    }
}
