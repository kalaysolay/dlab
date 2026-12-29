package kz.damulab.tutor;

import java.time.OffsetDateTime;

/** Урок, написанный ИИ по поисковому запросу; {@code content} — Markdown с формулами {@code $…$}. */
public record AiLesson(Long id, String title, Integer gradeNo, String language, String content, OffsetDateTime createdAt) {
}
