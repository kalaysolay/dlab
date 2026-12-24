package kz.damulab.tutor;

import java.util.UUID;

/** Ответ API: идентификатор нужен странице, чтобы продолжить только что начатый разбор. */
public record TutorReply(UUID sessionId, String text) {
}
