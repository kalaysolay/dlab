package kz.damulab.tutor;

import java.util.UUID;

/** Строка в списке недавних разборов. */
public record TutorSessionView(UUID id, String title) {
}
