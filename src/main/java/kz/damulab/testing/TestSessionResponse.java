package kz.damulab.testing;

import java.time.OffsetDateTime;
import java.util.List;

public record TestSessionResponse(
        Long id,
        String status,
        String testType,
        Long subjectId,
        String subjectTitle,
        Long gradeId,
        String gradeTitle,
        String language,
        Integer difficulty,
        OffsetDateTime startedAt,
        OffsetDateTime finishedAt,
        int timeLimitSeconds,
        /* Серверный дедлайн: startedAt + timeLimitSeconds. */
        OffsetDateTime deadlineAt,
        /* Сколько секунд осталось до дедлайна по часам сервера; браузер стартует таймер с этого значения. */
        long remainingSeconds,
        /* true, если время вышло окончательно (с учётом льготного окна) и ответы больше не принимаются. */
        boolean timeExpired,
        List<SessionQuestionResponse> questions
) {
}
