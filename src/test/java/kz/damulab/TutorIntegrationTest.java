package kz.damulab;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import javax.imageio.ImageIO;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import kz.damulab.ai.AiProviderCode;
import kz.damulab.ai.AiRuntimeSettingRepository;
import kz.damulab.ai.AiUsageType;
import kz.damulab.common.StudentLimitExemptions;
import kz.damulab.tutor.TutorProperties;

/** Репетитор и поиск целиком; вместо внешнего AI отвечает локальный HTTP-сервер, который запоминает запросы. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class TutorIntegrationTest {

    private static final String STUDENT = "student@damulab.kz";
    private static final List<JsonNode> REQUESTS = new CopyOnWriteArrayList<>();
    private static final ObjectMapper JSON = new ObjectMapper();
    private static HttpServer server;
    private static volatile int providerStatus = 200;
    private static volatile String finishReason = "stop";
    /** Непустое значение заменяет обычную реплику: так проверяется ответ с уроком. */
    private static volatile String lessonAnswer;

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private AiRuntimeSettingRepository settings;
    @Autowired
    private TutorProperties properties;
    @Autowired
    private StudentLimitExemptions exemptions;

    @DynamicPropertySource
    static void localProvider(DynamicPropertyRegistry registry) throws Exception {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            REQUESTS.add(JSON.readTree(exchange.getRequestBody()));
            byte[] body = JSON.writeValueAsBytes(Map.of("choices", List.of(Map.of(
                    "finish_reason", finishReason,
                    "message", Map.of("content", lessonAnswer != null ? lessonAnswer
                            : "Шаг " + REQUESTS.size() + ": $x + 1$")))));
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(providerStatus, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        String url = "http://127.0.0.1:" + server.getAddress().getPort();
        registry.add("damulab.ai.real-providers-enabled", () -> true);
        registry.add("damulab.ai.deepseek.base-url", () -> url);
        registry.add("damulab.ai.deepseek.api-key", () -> "test-key");
        registry.add("damulab.ai.openai.base-url", () -> url);
        registry.add("damulab.ai.openai.api-key", () -> "test-key");
    }

    @AfterAll
    static void stopProvider() {
        server.stop(0);
    }

    @BeforeEach
    void reset() {
        REQUESTS.clear();
        providerStatus = 200;
        finishReason = "stop";
        lessonAnswer = null;
        properties.setEnabled(true);
        properties.setPhotoEnabled(true);
        exemptions.setExemptStudentIds(java.util.Set.of());
        properties.setStudentDailyRequests(60);
        properties.setStudentDailyPhotos(10);
        properties.setTotalDailyRequests(1000);
        jdbc.update("delete from tutor_sessions");
        jdbc.update("delete from tutor_daily_usage");
        jdbc.update("delete from tutor_hint_cache");
        jdbc.update("delete from tutor_lessons");
        route(AiProviderCode.DEEPSEEK, "deepseek-flash");
    }

    @Test
    void continuesDialogueWithHistoryAndWithoutPersonalData() throws Exception {
        String session = session(ask(null, "Реши $2x + 3 = 7$", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.text").value("Шаг 1: $x + 1$")));
        ask(session, "Вычту 3", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.sessionId").value(session));

        JsonNode second = REQUESTS.get(1);
        assertThat(second.path("model").asText()).isEqualTo("deepseek-flash");
        assertThat(second.path("messages")).extracting(node -> node.path("role").asText())
                .containsExactly("system", "user", "assistant", "user");
        assertThat(second.path("messages").path(0).path("content").asText())
                .contains("Never give the final answer", "Russian");
        assertThat(second.toString()).doesNotContain(STUDENT, "test-key");

        mockMvc.perform(get("/student/tutor").param("session", session).with(user(STUDENT).roles("STUDENT")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Вычту 3")))
                .andExpect(content().string(containsString("data-tutor-markdown=\"true\">Шаг 2: $x + 1$")));
    }

    @Test
    void sendsCleanedPhotoOnceAndDoesNotStoreIt() throws Exception {
        byte[] png = png(2400, 1200);
        String session = session(ask(null, "", png).andExpect(status().isOk()));
        ask(session, "Дай подсказку", null).andExpect(status().isOk());

        JsonNode first = REQUESTS.get(0).path("messages").path(1).path("content");
        String url = first.path(1).path("image_url").path("url").asText();
        assertThat(url).startsWith("data:image/jpeg;base64,");
        BufferedImage sent = ImageIO.read(new java.io.ByteArrayInputStream(
                java.util.Base64.getDecoder().decode(url.substring(url.indexOf(',') + 1))));
        assertThat(sent.getWidth()).isEqualTo(1600);
        assertThat(sent.getHeight()).isEqualTo(800);
        assertThat(REQUESTS.get(1).toString()).doesNotContain("image_url");
        assertThat(jdbc.queryForObject("select count(*) from tutor_messages where has_photo", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select title from tutor_sessions", String.class)).startsWith("Задача с фото · ");
        assertThat(jdbc.queryForObject("select photos from tutor_daily_usage", Integer.class)).isEqualTo(1);
    }

    @Test
    void openAiRequestDisablesStorage() throws Exception {
        route(AiProviderCode.OPENAI, "gpt-5.6-terra");
        ask(null, "Объясни дроби", null).andExpect(status().isOk());
        assertThat(REQUESTS.get(0).path("store").asBoolean(true)).isFalse();
        assertThat(REQUESTS.get(0).has("max_completion_tokens")).isTrue();
        assertThat(REQUESTS.get(0).has("thinking")).isFalse();
    }

    @Test
    void rejectsBrokenPhotoAndEmptyInputWithoutSpendingLimit() throws Exception {
        ask(null, "", "не картинка".getBytes(StandardCharsets.UTF_8)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("tutor_photo_invalid"));
        ask(null, "  ", null).andExpect(status().isBadRequest());
        ask(null, "а".repeat(2001), null).andExpect(status().isBadRequest());
        properties.setPhotoEnabled(false);
        ask(null, "", png(10, 10)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("tutor_photo_disabled"));
        assertThat(REQUESTS).isEmpty();
        assertThat(jdbc.queryForObject("select count(*) from tutor_daily_usage", Integer.class)).isZero();
    }

    @Test
    void stopsAtStudentPhotoAndPortalLimits() throws Exception {
        properties.setStudentDailyPhotos(1);
        ask(null, "", png(10, 10)).andExpect(status().isOk());
        ask(null, "", png(10, 10)).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error").value("tutor_limit_photo"));
        properties.setStudentDailyRequests(2);
        ask(null, "Ещё вопрос", null).andExpect(status().isOk());
        ask(null, "И ещё", null).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error").value("tutor_limit_student"));
        properties.setTotalDailyRequests(2);
        ask(null, "И ещё", null).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error").value("tutor_limit_total"));
        assertThat(REQUESTS).hasSize(2);
    }

    @Test
    void exemptStudentSkipsPersonalLimitButNotTheSharedOne() throws Exception {
        properties.setStudentDailyRequests(1);
        ask(null, "Первый", null).andExpect(status().isOk());
        ask(null, "Второй", null).andExpect(status().isTooManyRequests());
        exemptions.setExemptStudentIds(java.util.Set.of(jdbc.queryForObject(
                "select p.id from student_profiles p join app_users u on u.id = p.user_id where u.email = ?",
                Long.class, STUDENT)));
        ask(null, "Второй", null).andExpect(status().isOk());
        // Расход тестировщика продолжает считаться, поэтому общий потолок срабатывает и для него.
        properties.setTotalDailyRequests(2);
        ask(null, "Третий", null).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error").value("tutor_limit_total"));
    }

    @Test
    void providerFailureOrCutAnswerIsNotSaved() throws Exception {
        providerStatus = 500;
        ask(null, "Вопрос", null).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("tutor_unavailable"));
        providerStatus = 200;
        finishReason = "length";
        ask(null, "Вопрос", null).andExpect(status().isServiceUnavailable());
        assertThat(jdbc.queryForObject("select count(*) from tutor_sessions", Integer.class)).isZero();
    }

    @Test
    void anotherStudentCannotReadContinueOrDeleteSession() throws Exception {
        String session = session(ask(null, "Мой вопрос", null));
        String other = "tutor-other@damulab.kz";
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                {"fullName":"Другой Ученик","email":"%s","password":"password123","role":"STUDENT",
                 "gradeNo":5,"preferredLanguage":"ru"}
                """.formatted(other))).andExpect(status().is2xxSuccessful());

        mockMvc.perform(request(session, "Чужой", null).with(user(other).roles("STUDENT")).with(csrf()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/student/tutor").param("session", session).with(user(other).roles("STUDENT")))
                .andExpect(redirectedUrl("/student/tutor"));
        mockMvc.perform(delete("/api/student/tutor/sessions/{id}", session)
                .with(user(other).roles("STUDENT")).with(csrf())).andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("select count(*) from tutor_sessions", Integer.class)).isEqualTo(1);

        mockMvc.perform(delete("/api/student/tutor/sessions/{id}", session)
                .with(user(STUDENT).roles("STUDENT")).with(csrf())).andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("select count(*) from tutor_messages", Integer.class)).isZero();
    }

    @Test
    void distressPhraseGetsHelpWithoutProvider() throws Exception {
        ask(null, "Я не хочу жить.", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.text").value(containsString("111")));
        assertThat(REQUESTS).isEmpty();
    }

    @Test
    void searchFindsPublishedLessonAndCachesHint() throws Exception {
        Long lesson = publishLesson("Системы линейных уравнений", "Сызықтық теңдеулер жүйесі");
        for (String query : List.of("как решать системы уравнений", "теңдеулер жүйесін қалай шешемін")) {
            mockMvc.perform(get("/student/search").param("q", query).with(user(STUDENT).roles("STUDENT")))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("/student/lectures/" + lesson)))
                    .andExpect(content().string(containsString("tutor-hint")));
        }
        mockMvc.perform(get("/student/search").param("q", "как решать").with(user(STUDENT).roles("STUDENT")))
                .andExpect(content().string(not(containsString("/student/lectures/" + lesson))));

        hint("Системы  уравнений").andExpect(status().isOk());
        hint("системы уравнений").andExpect(status().isOk()).andExpect(jsonPath("$.text").value("Шаг 1: $x + 1$"));
        assertThat(REQUESTS).hasSize(1);
        assertThat(jdbc.queryForObject("select requests from tutor_daily_usage", Integer.class)).isEqualTo(1);
    }

    @Test
    void emptySearchCreatesLessonOnceForEveryoneAndAdminCanDeleteIt() throws Exception {
        search("как решать квадратные неравенства").andExpect(content().string(containsString("tutor-new-lesson")));
        lessonAnswer = "# Квадратные неравенства\n\n### Главная идея\nСмотрим на знак $x^2 - 4$.";
        lesson("как решать квадратные неравенства").andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Квадратные неравенства"));
        lesson("квадратное неравенство").andExpect(status().isOk());
        assertThat(REQUESTS).hasSize(1);
        assertThat(jdbc.queryForObject("select count(*) from tutor_lessons", Integer.class)).isEqualTo(1);

        Long id = jdbc.queryForObject("select id from tutor_lessons", Long.class);
        search("квадратные неравенства").andExpect(content().string(containsString("/student/ai-lessons/" + id)))
                .andExpect(content().string(not(containsString("tutor-new-lesson"))));
        // Похожая, но другая тема не должна прятаться за уже написанным уроком.
        search("квадратные уравнения").andExpect(content().string(containsString("tutor-new-lesson")));
        mockMvc.perform(get("/student/ai-lessons/{id}", id).with(user(STUDENT).roles("STUDENT")))
                .andExpect(content().string(containsString("Смотрим на знак $x^2 - 4$.")))
                .andExpect(content().string(not(containsString("# Квадратные"))));

        mockMvc.perform(get("/admin/ai-lessons").with(user(STUDENT).roles("STUDENT")))
                .andExpect(redirectedUrl("/access-denied"));
        mockMvc.perform(get("/admin/ai-lessons").with(user("admin@damulab.kz").roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Квадратные неравенства")));
        mockMvc.perform(post("/admin/ai-lessons/{id}/delete", id).with(user("admin@damulab.kz").roles("ADMIN"))
                .with(csrf())).andExpect(redirectedUrl("/admin/ai-lessons"));
        mockMvc.perform(get("/student/ai-lessons/{id}", id).with(user(STUDENT).roles("STUDENT")))
                .andExpect(redirectedUrl("/student/search"));
    }

    @Test
    void nonStudyQueryDoesNotBecomeLesson() throws Exception {
        lessonAnswer = "NOT_A_LESSON";
        lesson("скачать игру").andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error").value("tutor_not_a_lesson"));
        lesson("не хочу жить").andExpect(status().isUnprocessableEntity());
        assertThat(REQUESTS).hasSize(1);
        assertThat(jdbc.queryForObject("select count(*) from tutor_lessons", Integer.class)).isZero();
    }

    @Test
    void tutorPageOffersCameraAndGallerySeparately() throws Exception {
        mockMvc.perform(get("/student/tutor").with(user(STUDENT).roles("STUDENT")))
                .andExpect(content().string(containsString("capture=\"environment\"")))
                .andExpect(content().string(containsString("id=\"tutor-photo\"")));
    }

    @Test
    void disabledTutorKeepsLessonSearch() throws Exception {
        properties.setEnabled(false);
        mockMvc.perform(get("/student/tutor").with(user(STUDENT).roles("STUDENT"))).andExpect(redirectedUrl("/student"));
        ask(null, "Вопрос", null).andExpect(status().isNotFound());
        hint("дроби").andExpect(status().isNotFound());
        lesson("дроби").andExpect(status().isNotFound());
        search("дроби").andExpect(content().string(not(containsString("tutor-new-lesson"))));
        mockMvc.perform(get("/student/search").param("q", "дроби").with(user(STUDENT).roles("STUDENT")))
                .andExpect(status().isOk()).andExpect(content().string(not(containsString("tutor-hint"))));
        mockMvc.perform(get("/student").with(user(STUDENT).roles("STUDENT")))
                .andExpect(content().string(containsString("/student/search")))
                .andExpect(content().string(not(containsString("href=\"/student/tutor\""))));
        assertThat(REQUESTS).isEmpty();
    }

    @Test
    void parentCannotUseTutor() throws Exception {
        mockMvc.perform(request(null, "Вопрос", null).with(user("parent@damulab.kz").roles("PARENT")).with(csrf()))
                .andExpect(status().isForbidden());
        assertThat(REQUESTS).isEmpty();
    }

    private void route(AiProviderCode provider, String model) {
        var setting = settings.findById(AiUsageType.TUTOR).orElseThrow();
        setting.update(provider, model, "test");
        settings.save(setting);
    }

    private ResultActions ask(String session, String text, byte[] photo) throws Exception {
        return mockMvc.perform(request(session, text, photo).with(user(STUDENT).roles("STUDENT")).with(csrf()));
    }

    private ResultActions search(String query) throws Exception {
        return mockMvc.perform(get("/student/search").param("q", query).with(user(STUDENT).roles("STUDENT")))
                .andExpect(status().isOk());
    }

    private ResultActions lesson(String query) throws Exception {
        return mockMvc.perform(post("/api/student/tutor/lessons").param("query", query)
                .with(user(STUDENT).roles("STUDENT")).with(csrf()));
    }

    private ResultActions hint(String query) throws Exception {
        return mockMvc.perform(post("/api/student/tutor/hint").param("query", query)
                .with(user(STUDENT).roles("STUDENT")).with(csrf()));
    }

    private static MockMultipartHttpServletRequestBuilder request(String session, String text, byte[] photo) {
        MockMultipartHttpServletRequestBuilder request = multipart("/api/student/tutor/messages");
        if (photo != null) {
            request.file(new MockMultipartFile("photo", "task.jpg", "image/jpeg", photo));
        }
        if (session != null) {
            request.param("sessionId", session);
        }
        request.param("text", text);
        return request;
    }

    private static String session(ResultActions result) throws Exception {
        return JSON.readTree(result.andReturn().getResponse().getContentAsString()).path("sessionId").asText();
    }

    private static byte[] png(int width, int height) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB), "png", output);
        return output.toByteArray();
    }

    private Long publishLesson(String ru, String kk) throws Exception {
        Long subject = jdbc.queryForObject("select id from subjects where code = 'math'", Long.class);
        Long grade = jdbc.queryForObject("select id from grades where grade_no = 5", Long.class);
        long topic = created("/api/admin/topics", """
                {"subjectId":%d,"gradeId":%d,"code":"tutor-search","titleRu":"Алгебра","titleKk":"Алгебра"}
                """.formatted(subject, grade));
        long lecture = created("/api/admin/lectures", """
                {"topicId":%d,"titleRu":"%s","titleKk":"%s","contentRu":"Материал","contentKk":"Материал",
                 "source":"test","controlMode":"NONE"}
                """.formatted(topic, ru, kk));
        mockMvc.perform(post("/api/admin/lectures/{id}/publish", lecture)
                .with(user("admin@damulab.kz").roles("ADMIN")).with(csrf())).andExpect(status().isOk());
        return lecture;
    }

    private long created(String url, String body) throws Exception {
        return JSON.readTree(mockMvc.perform(post(url).with(user("admin@damulab.kz").roles("ADMIN")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).path("id").asLong();
    }
}
