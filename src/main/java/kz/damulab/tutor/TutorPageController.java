package kz.damulab.tutor;

import java.security.Principal;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

/** Страницы репетитора и поиска. */
@Controller
public class TutorPageController {

    private final TutorService tutor;
    private final LessonSearchService lessons;

    public TutorPageController(TutorService tutor, LessonSearchService lessons) {
        this.tutor = tutor;
        this.lessons = lessons;
    }

    /**
     * Открывает новый или сохранённый разбор. {@code q} приходит из поиска и только заполняет поле:
     * переход по ссылке сам по себе не тратит платный запрос.
     */
    @GetMapping("/student/tutor")
    String tutor(
            Principal principal,
            @RequestParam(required = false) UUID session,
            @RequestParam(required = false) String q,
            Model model
    ) {
        if (!tutor.isEnabled()) {
            return "redirect:/student";
        }
        List<TutorMessage> messages = List.of();
        if (session != null) {
            try {
                messages = tutor.messages(principal.getName(), session);
            } catch (TutorException ex) {
                // Разбор удалён или принадлежит другому ученику: открываем чистую страницу.
                return "redirect:/student/tutor";
            }
        }
        model.addAttribute("sessionId", session);
        model.addAttribute("messages", messages);
        model.addAttribute("sessions", tutor.recentSessions(principal.getName()));
        model.addAttribute("draft", session == null && q != null ? limit(q, TutorService.MAX_TEXT) : "");
        model.addAttribute("photoEnabled", tutor.isPhotoEnabled());
        return "student/tutor";
    }

    /** Урок, написанный ИИ по запросу. Он общий для всех учеников и не содержит данных автора запроса. */
    @GetMapping("/student/ai-lessons/{id}")
    String lesson(@PathVariable Long id, Model model) {
        return tutor.lesson(id).map(lesson -> {
            model.addAttribute("lesson", lesson);
            return "student/ai-lesson";
        }).orElse("redirect:/student/search");
    }

    /**
     * Уроки ищутся на сервере сразу: сначала проверенные, затем ранее написанные ИИ.
     * Подсказку и недостающий урок страница догружает сама.
     */
    @GetMapping("/student/search")
    String search(Principal principal, @RequestParam(defaultValue = "") String q, Locale locale, Model model) {
        String query = limit(q.trim(), TutorService.MAX_QUERY);
        model.addAttribute("query", query);
        List<LessonSearchResult> results = query.isEmpty() ? List.of() : lessons.search(principal.getName(), query);
        model.addAttribute("results", results);
        model.addAttribute("aiLessons", query.isEmpty() || !results.isEmpty() ? List.of()
                : tutor.findLessons(principal.getName(), query, locale.getLanguage()));
        model.addAttribute("tutorAvailable", tutor.isEnabled());
        return "student/search";
    }

    private static String limit(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }
}
