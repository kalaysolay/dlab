package kz.damulab;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.session.SessionRepository;
import org.springframework.session.jdbc.JdbcIndexedSessionRepository;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Сессии хранятся в БД (Spring Session JDBC): вход переживает деплой и перезапуск контейнера,
 * и PWA не просит биометрию после каждого релиза. Тестовый профиль по умолчанию выключает
 * Spring Session ради MockHttpSession, здесь он включён обратно.
 */
@SpringBootTest(properties = "spring.autoconfigure.exclude=")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SpringSessionJdbcIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired SessionRepository<?> sessions;
    @Autowired JdbcTemplate jdbc;

    @Test
    void loginSessionIsPersistedInDatabaseAndRestoredByCookie() throws Exception {
        assertThat(sessions).isInstanceOf(JdbcIndexedSessionRepository.class);
        var login = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"student@damulab.kz\",\"password\":\"password\"}"))
                .andExpect(status().isOk())
                .andReturn();
        Cookie cookie = login.getResponse().getCookie("SESSION");
        assertThat(cookie).isNotNull();
        assertThat(cookie.getMaxAge()).isEqualTo(36 * 60 * 60);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM SPRING_SESSION WHERE PRINCIPAL_NAME = 'student@damulab.kz'", Integer.class))
                .isPositive();
        // Новый запрос без MockHttpSession: контекст безопасности читается из таблицы по cookie.
        mvc.perform(get("/api/me").cookie(cookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("student@damulab.kz"));
    }

    @Test
    void publicPagesWithCsrfFormsRenderWithDatabaseSessions() throws Exception {
        // CSRF-токен создаёт сессию во время рендера: страница не должна падать на уже отправленном ответе.
        for (String page : new String[] {"/login", "/register", "/app", "/login?reauth=true"}) {
            mvc.perform(get(page)).andExpect(status().isOk());
        }
    }
}
