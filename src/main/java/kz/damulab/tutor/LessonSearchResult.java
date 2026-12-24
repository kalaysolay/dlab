package kz.damulab.tutor;

/** Найденный урок с названиями на обоих языках: язык выбирает шаблон. */
public record LessonSearchResult(
        Long id, String titleRu, String titleKk, String subjectRu, String subjectKk, String gradeRu, String gradeKk
) {
}
