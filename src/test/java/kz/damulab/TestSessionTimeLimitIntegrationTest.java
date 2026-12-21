package kz.damulab;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.OffsetDateTime;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import kz.damulab.config.DamulabTestingProperties;
import kz.damulab.content.GradeRepository;
import kz.damulab.content.SubjectRepository;
import kz.damulab.testing.TestSession;
import kz.damulab.testing.TestSessionRepository;
import kz.damulab.testing.TestSessionStatus;

/**
 * Серверное ограничение времени теста: таймер в браузере только показывает остаток,
 * а принимать ли ответы и как закрыть просроченную сессию, решает сервер.
 * Чтобы не ждать реальные 25 минут, тесты сдвигают started_at (и при необходимости answered_at) в прошлое.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TestSessionTimeLimitIntegrationTest {

    private static final String STUDENT = "student@damulab.kz";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SubjectRepository subjects;

    @Autowired
    private GradeRepository grades;

    @Autowired
    private TestSessionRepository sessions;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private DamulabTestingProperties testingProperties;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void activeSessionReportsServerDeadlineAndRemainingTime() throws Exception {
        JsonNode session = startSession();
        int limit = session.path("timeLimitSeconds").asInt();

        assertThat(limit).isPositive();
        assertThat(session.path("deadlineAt").isMissingNode()).isFalse();
        assertThat(session.path("remainingSeconds").asLong()).isBetween(limit - 5L, (long) limit);
        assertThat(session.path("timeExpired").asBoolean()).isFalse();
    }

    @Test
    void answerAfterDeadlineIsRejectedAndInTimeAnswersAreCounted() throws Exception {
        JsonNode session = startSession();
        Long sessionId = session.path("id").asLong();
        answerAllCorrectly(session);

        // Весь тест «происходил» в прошлом: и старт, и ответы сдвигаем на одинаковое время за дедлайн.
        long shift = session.path("timeLimitSeconds").asLong() + grace() + 60;
        shiftStartedAt(sessionId, shift);
        shiftAnsweredAt(sessionId, shift);

        JsonNode firstQuestion = session.path("questions").get(0);
        perform(patch("/api/test-sessions/{sessionId}/answers", sessionId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(answerBody(firstQuestion, "{\"selected\":[]}")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("session_time_expired"));

        perform(get("/api/test-sessions/{sessionId}", sessionId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("in_progress"))
                .andExpect(jsonPath("$.remainingSeconds").value(0))
                .andExpect(jsonPath("$.timeExpired").value(true));

        // Отклонённый поздний ответ не испортил сохранённый вовремя: результат 100%.
        perform(post("/api/test-sessions/{sessionId}/finish", sessionId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.percent").value(100));

        TestSession finished = sessions.findById(sessionId).orElseThrow();
        assertThat(finished.getStatus()).isEqualTo(TestSessionStatus.FINISHED);
        // Просроченная сессия закрывается моментом дедлайна, а не временем вызова finish.
        assertThat(finished.getFinishedAt()).isEqualTo(finished.getDeadlineAt());
    }

    @Test
    void answerWithinGraceWindowIsStillAccepted() throws Exception {
        JsonNode session = startSession();
        Long sessionId = session.path("id").asLong();
        assertThat(grace()).isGreaterThan(5);

        // Таймер уже на нуле, но льготное окно на сетевую задержку ещё не закончилось.
        shiftStartedAt(sessionId, session.path("timeLimitSeconds").asLong() + 2);

        JsonNode question = session.path("questions").get(0);
        perform(patch("/api/test-sessions/{sessionId}/answers", sessionId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(answerBody(question, correctAnswer(question))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.remainingSeconds").value(0))
                .andExpect(jsonPath("$.timeExpired").value(false));
    }

    @Test
    void answerStoredAfterDeadlineIsNotCountedOnFinish() throws Exception {
        JsonNode session = startSession();
        Long sessionId = session.path("id").asLong();
        answerAllCorrectly(session);

        // Сдвигаем только старт: ответы оказываются записанными позже допустимого срока
        // (так выглядела бы запись в обход проверки submitAnswer).
        shiftStartedAt(sessionId, session.path("timeLimitSeconds").asLong() + grace() + 60);

        perform(post("/api/test-sessions/{sessionId}/finish", sessionId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correctAnswers").value(0))
                .andExpect(jsonPath("$.percent").value(0));
    }

    @Test
    void openingExpiredSessionPageFinishesItAndShowsResult() throws Exception {
        JsonNode session = startSession();
        Long sessionId = session.path("id").asLong();
        shiftStartedAt(sessionId, session.path("timeLimitSeconds").asLong() + grace() + 60);

        perform(get("/student/test-sessions/{sessionId}", sessionId))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/student/test-sessions/" + sessionId + "/result"))
                .andExpect(flash().attribute("timeExpired", true));

        assertThat(sessions.findById(sessionId).orElseThrow().getStatus()).isEqualTo(TestSessionStatus.FINISHED);
    }

    @Test
    void lateFormSubmissionIgnoresAnswersAndFinishesSession() throws Exception {
        JsonNode session = startSession();
        Long sessionId = session.path("id").asLong();
        shiftStartedAt(sessionId, session.path("timeLimitSeconds").asLong() + grace() + 60);

        // Форма приходит после окончания времени: ответы в ней не засчитываются.
        MockHttpServletRequestBuilder form = post("/student/test-sessions/{sessionId}/finish", sessionId);
        for (JsonNode question : session.path("questions")) {
            form = form.param("answer_" + question.path("id").asLong(), "B");
        }
        perform(form)
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/student/test-sessions/" + sessionId + "/result"))
                .andExpect(flash().attribute("timeExpired", true));

        perform(get("/api/test-sessions/{sessionId}/result", sessionId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correctAnswers").value(0));
    }

    private org.springframework.test.web.servlet.ResultActions perform(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.with(user(STUDENT).roles("STUDENT")).with(csrf()));
    }

    private int grace() {
        return testingProperties.getTimeLimitGraceSeconds();
    }

    private void shiftStartedAt(Long sessionId, long seconds) {
        jdbc.update("update test_sessions set started_at = ? where id = ?",
                OffsetDateTime.now().minusSeconds(seconds), sessionId);
    }

    private void shiftAnsweredAt(Long sessionId, long seconds) {
        jdbc.update("""
                update student_answers set answered_at = ?
                where session_question_id in (select id from test_session_questions where session_id = ?)
                """, OffsetDateTime.now().minusSeconds(seconds - 30), sessionId);
    }

    private void answerAllCorrectly(JsonNode session) throws Exception {
        Long sessionId = session.path("id").asLong();
        for (JsonNode question : session.path("questions")) {
            perform(patch("/api/test-sessions/{sessionId}/answers", sessionId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(answerBody(question, correctAnswer(question))))
                    .andExpect(status().isOk());
        }
    }

    private JsonNode startSession() throws Exception {
        Long subjectId = subjects.findAllByOrderByTitleRuAsc().stream()
                .filter(subject -> "math".equals(subject.getCode()))
                .findFirst()
                .orElseThrow()
                .getId();
        Long gradeId = grades.findAllByOrderByGradeNoAsc().stream()
                .filter(grade -> Integer.valueOf(4).equals(grade.getGradeNo()))
                .findFirst()
                .orElseThrow()
                .getId();
        String response = perform(post("/api/test-sessions")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "testType": "SUBJECT",
                          "subjectId": %d,
                          "gradeId": %d,
                          "language": "ru",
                          "questionCount": 10
                        }
                        """.formatted(subjectId, gradeId)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response);
    }

    /** Правильные ответы на демо-вопросы математики 4 класса (те же, что в TestingHubIntegrationTest). */
    private String correctAnswer(JsonNode question) {
        return switch (question.path("type").asText()) {
            case "SCQ" -> "{\"selected\":[\"B\"]}";
            case "MCQ" -> "{\"selected\":[\"A\",\"C\"]}";
            case "MATCHING" -> "{\"pairs\":{\"50%\":\"0.5\",\"25%\":\"0.25\"}}";
            case "FILL_IN" -> "{\"answers\":{\"[[1]]\":\"30\"}}";
            default -> "{}";
        };
    }

    private String answerBody(JsonNode question, String answer) {
        return """
                {
                  "sessionQuestionId": %d,
                  "answer": %s
                }
                """.formatted(question.path("id").asLong(), answer);
    }
}
