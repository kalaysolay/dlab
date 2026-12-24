package kz.damulab.tutor;

import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import kz.damulab.web.PageController;

/** Кабинет показывает вход к репетитору только при включённом {@code damulab.tutor.enabled}. */
@ControllerAdvice(assignableTypes = PageController.class)
public class TutorNavigationAdvice {

    private final TutorProperties properties;

    public TutorNavigationAdvice(TutorProperties properties) {
        this.properties = properties;
    }

    @ModelAttribute("tutorAvailable")
    boolean available() {
        return properties.isEnabled();
    }
}
