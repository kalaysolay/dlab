package kz.damulab.tutor;

/** Одна реплика разбора. {@code student=false} — ответ репетитора. */
public record TutorMessage(boolean student, String text, boolean photo) {
}
