package kz.damulab;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PageSecuritySmokeTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void homePageIsPublic() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(view().name("index"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Damulab.kz")))
                .andExpect(content().string(Matchers.containsString("/css/home.css")))
                .andExpect(content().string(Matchers.containsString("/js/home.js")))
                .andExpect(content().string(Matchers.containsString("data-try-panel=\"times\"")))
                .andExpect(content().string(Matchers.containsString("data-try-panel=\"endings\"")))
                .andExpect(content().string(Matchers.not(Matchers.containsString("data-try-skip"))))
                .andExpect(content().string(Matchers.containsString("16 декабря 1991")))
                .andExpect(content().string(Matchers.containsString("href=\"/register\"")))
                .andExpect(content().string(Matchers.containsString("href=\"/login\"")))
                // Шрифты кабинета на главной не используются и не должны грузиться заранее.
                .andExpect(content().string(Matchers.not(Matchers.containsString("/fonts/nunito/"))));
    }

    @Test
    void homePageShowsEverySubjectInBothLanguages() throws Exception {
        for (String lang : java.util.List.of("ru", "kk")) {
            var titles = new java.util.HashSet<String>();
            // Предмет случайный: за 100 открытий пропустить один из трёх практически невозможно.
            for (int i = 0; i < 100; i++) {
                String html = mockMvc.perform(get("/").param("lang", lang))
                        .andExpect(status().isOk())
                        // Непереведённый ключ Thymeleaf выводит как ??home.key_kk??.
                        .andExpect(content().string(Matchers.not(Matchers.containsString("??home."))))
                        .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
                titles.add(html.replaceAll("(?s).*<h1[^>]*>([^<]*)</h1>.*", "$1"));
            }
            org.assertj.core.api.Assertions.assertThat(titles).containsExactlyInAnyOrderElementsOf("ru".equals(lang)
                    ? java.util.List.of("Подтянем математику, и вы увидите рост в цифрах", "Подтянем английский, и вы увидите рост в цифрах", "Подтянем казахский, и вы увидите рост в цифрах")
                    : java.util.List.of("Математиканы жақсартамыз, ал өсімді сандардан көресіз", "Ағылшын тілін жақсартамыз, ал өсімді сандардан көресіз", "Қазақ тілін жақсартамыз, ал өсімді сандардан көресіз"));
        }
    }

    @Test
    void homePageIsTranslatedToKazakh() throws Exception {
        mockMvc.perform(get("/").param("lang", "kk"))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("Енді сен көр. 0,35 қайда?")));
    }

    @Test
    void homePageOffersDashboardToAuthenticatedUser() throws Exception {
        mockMvc.perform(get("/").with(user("parent@damulab.kz").roles("PARENT")))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("href=\"/dashboard\"")))
                .andExpect(content().string(Matchers.not(Matchers.containsString("href=\"/register\""))));
    }

    @Test
    void loginPageIsPublic() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(view().name("auth/login"))
                // Редизайн временной концепции изолирован на index.html.
                .andExpect(content().string(Matchers.not(Matchers.containsString("/css/home.css"))))
                .andExpect(content().string(Matchers.not(Matchers.containsString("/js/home.js"))));
    }

    @Test
    void headerShowsLogoutInsteadOfLoginForAuthenticatedUser() throws Exception {
        mockMvc.perform(get("/student").with(user("student@damulab.kz").roles("STUDENT")))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("Выйти")))
                .andExpect(content().string(Matchers.not(Matchers.containsString("href=\"/login\""))))
                .andExpect(content().string(Matchers.not(Matchers.containsString("Регистрация"))));
    }

    @Test
    void adminRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/admin"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    void adminAllowsAdminRole() throws Exception {
        mockMvc.perform(get("/admin").with(user("admin@damulab.kz").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/dashboard"));
    }

    @Test
    void adminRejectsStudentRole() throws Exception {
        mockMvc.perform(get("/admin").with(user("student@damulab.kz").roles("STUDENT")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/access-denied"));
    }

    // Ошибка внутри страницы показывает наш шаблон с выходом, а не Whitelabel.
    @Test
    void errorPageOffersFreshLogin() throws Exception {
        mockMvc.perform(get("/error").accept("text/html")
                        .requestAttr("jakarta.servlet.error.status_code", 403)
                        .with(user("admin@damulab.kz").roles("ADMIN")))
                .andExpect(status().isForbidden())
                .andExpect(content().string(Matchers.containsString("Не удалось открыть страницу")))
                .andExpect(content().string(Matchers.containsString("action=\"/logout\"")))
                .andExpect(content().string(Matchers.containsString("name=\"_csrf\"")));
    }
}
