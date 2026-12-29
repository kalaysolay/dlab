package kz.damulab.tutor;

import java.io.IOException;
import java.security.Principal;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** API репетитора; роль STUDENT требует SecurityConfig для всего /api/student/**. */
@RestController
@RequestMapping("/api/student/tutor")
public class TutorApiController {

    private final TutorService service;

    public TutorApiController(TutorService service) {
        this.service = service;
    }

    /** Одна форма для нового разбора и продолжения: снимок своего решения можно прислать и посреди разговора. */
    @PostMapping("/messages")
    TutorReply ask(
            Principal principal,
            @RequestParam(required = false) UUID sessionId,
            @RequestParam(required = false) String text,
            @RequestParam(required = false) MultipartFile photo,
            Locale locale
    ) {
        return service.ask(principal.getName(), sessionId, text, bytes(photo), locale.getLanguage());
    }

    @DeleteMapping("/sessions/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(Principal principal, @PathVariable UUID id) {
        service.delete(principal.getName(), id);
    }

    /** Подсказка грузится отдельно от страницы поиска, чтобы найденные уроки появлялись сразу. */
    @PostMapping("/hint")
    Map<String, String> hint(Principal principal, @RequestParam String query, Locale locale) {
        return Map.of("text", service.hint(principal.getName(), query, locale.getLanguage()));
    }

    /** Пишет урок для пустого поиска; страница открывает его по идентификатору. */
    @PostMapping("/lessons")
    Map<String, Object> lesson(Principal principal, @RequestParam String query, Locale locale) {
        AiLesson lesson = service.createLesson(principal.getName(), query, locale.getLanguage());
        return Map.of("id", lesson.id(), "title", lesson.title());
    }

    private static byte[] bytes(MultipartFile photo) {
        if (photo == null || photo.isEmpty()) {
            return null;
        }
        try {
            return photo.getBytes();
        } catch (IOException ex) {
            throw new TutorException(HttpStatus.BAD_REQUEST, "tutor_photo_invalid");
        }
    }
}
