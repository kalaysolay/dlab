package kz.damulab.auth;

/** Нормализованный успешный ответ почтового провайдера; {@code httpStatus} пуст при отправке по SMTP. */
public record EmailSendResult(
        boolean result,
        String recipientEmail,
        String providerMessageId,
        Integer httpStatus
) {
}
