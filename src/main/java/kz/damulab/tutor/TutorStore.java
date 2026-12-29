package kz.damulab.tutor;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Хранение разборов, дневных счётчиков и кэша подсказок.
 * Это JDBC, а не JPA-сущности, по той же причине, что и история переводчика: исторические тесты
 * запускают приложение на старых миграциях, и Hibernate validate потребовал бы новые таблицы.
 */
@Repository
class TutorStore {

    private final JdbcTemplate jdbc;

    TutorStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    List<TutorSessionView> recentSessions(Long studentId) {
        return jdbc.query("""
                select id, title from tutor_sessions
                where student_profile_id = ? order by updated_at desc limit 10
                """, (row, index) -> new TutorSessionView(row.getObject("id", UUID.class), row.getString("title")),
                studentId);
    }

    /** Чужой и несуществующий разбор неотличимы: владелец проверяется в самом запросе. */
    boolean ownsSession(Long studentId, UUID sessionId) {
        Integer count = jdbc.queryForObject(
                "select count(*) from tutor_sessions where id = ? and student_profile_id = ?",
                Integer.class, sessionId, studentId);
        return count != null && count > 0;
    }

    List<TutorMessage> messages(UUID sessionId) {
        return jdbc.query("select role, content, has_photo from tutor_messages where session_id = ? order by id",
                (row, index) -> new TutorMessage("STUDENT".equals(row.getString("role")),
                        row.getString("content"), row.getBoolean("has_photo")), sessionId);
    }

    /**
     * Сохраняет вопрос и ответ вместе, после успешного вызова AI: сбой провайдера
     * не оставляет в истории вопрос без ответа, и ученик может просто повторить отправку.
     */
    @Transactional
    void saveExchange(Long studentId, UUID sessionId, String newTitle, TutorMessage question, String answer) {
        OffsetDateTime now = OffsetDateTime.now();
        if (newTitle != null) {
            jdbc.update("""
                    insert into tutor_sessions(id, student_profile_id, title, created_at, updated_at)
                    values (?, ?, ?, ?, ?)
                    """, sessionId, studentId, newTitle, now, now);
        } else if (jdbc.update("update tutor_sessions set updated_at = ? where id = ?", now, sessionId) == 0) {
            // Ученик удалил разбор в другой вкладке, пока модель отвечала.
            throw new TutorException(HttpStatus.NOT_FOUND, "tutor_session_not_found");
        }
        insertMessage(sessionId, "STUDENT", question.text(), question.photo(), now);
        insertMessage(sessionId, "TUTOR", answer, false, now);
    }

    private void insertMessage(UUID sessionId, String role, String text, boolean photo, OffsetDateTime now) {
        jdbc.update("""
                insert into tutor_messages(session_id, role, content, has_photo, created_at)
                values (?, ?, ?, ?, ?)
                """, sessionId, role, text, photo, now);
    }

    void deleteSession(Long studentId, UUID sessionId) {
        jdbc.update("delete from tutor_sessions where id = ? and student_profile_id = ?", sessionId, studentId);
    }

    int totalRequests(LocalDate day) {
        Integer total = jdbc.queryForObject(
                "select coalesce(sum(requests), 0) from tutor_daily_usage where usage_day = ?", Integer.class, day);
        return total == null ? 0 : total;
    }

    /**
     * Списывает попытку одним условным UPDATE: две вкладки не могут вместе превысить лимит.
     * Метод намеренно без общей транзакции: в PostgreSQL конфликт вставки прервал бы её целиком.
     */
    boolean reserve(Long studentId, LocalDate day, int photos, int maxRequests, int maxPhotos) {
        try {
            jdbc.update("insert into tutor_daily_usage(student_profile_id, usage_day) select cast(? as bigint), cast(? as date) "
                    + "where not exists (select 1 from tutor_daily_usage where student_profile_id = ? and usage_day = ?)",
                    studentId, day, studentId, day);
        } catch (DuplicateKeyException ignored) {
            // Строку только что создал параллельный запрос; дальше всё решает условный UPDATE.
        }
        return jdbc.update("""
                update tutor_daily_usage set requests = requests + 1, photos = photos + ?
                where student_profile_id = ? and usage_day = ? and requests < ? and photos + ? <= ?
                """, photos, studentId, day, maxRequests, photos, maxPhotos) == 1;
    }

    Optional<String> cachedHint(String key) {
        return jdbc.queryForList("select hint from tutor_hint_cache where cache_key = ?", String.class, key)
                .stream().findFirst();
    }

    void cacheHint(String key, String hint) {
        try {
            jdbc.update("insert into tutor_hint_cache(cache_key, hint, created_at) values (?, ?, ?)",
                    key, hint, OffsetDateTime.now());
        } catch (DuplicateKeyException ignored) {
            // Такой же запрос одновременно задал другой ученик: достаточно одной записи.
        }
    }

    /** Уроки для класса и языка ученика: чужой класс дал бы материал не того уровня. */
    List<AiLesson> lessons(Integer gradeNo, String language) {
        return jdbc.query("""
                select id, title, grade_no, language, content, created_at from tutor_lessons
                where language = ? and coalesce(grade_no, 0) = ? order by id
                """, TutorStore::lesson, language, gradeNo == null ? 0 : gradeNo);
    }

    /** Все уроки для проверки администратором, новые сверху. */
    List<AiLesson> latestLessons() {
        return jdbc.query("""
                select id, title, grade_no, language, content, created_at from tutor_lessons
                order by id desc limit 200
                """, TutorStore::lesson);
    }

    Optional<AiLesson> lesson(Long id) {
        return jdbc.query("select id, title, grade_no, language, content, created_at from tutor_lessons where id = ?",
                TutorStore::lesson, id).stream().findFirst();
    }

    Optional<AiLesson> lessonByKey(String key) {
        return jdbc.query("""
                select id, title, grade_no, language, content, created_at from tutor_lessons where cache_key = ?
                """, TutorStore::lesson, key).stream().findFirst();
    }

    /** Одинаковый запрос двух учеников одновременно даёт одну запись: второй получает урок первого. */
    AiLesson saveLesson(String key, Integer gradeNo, String language, String title, String content) {
        try {
            jdbc.update("""
                    insert into tutor_lessons(cache_key, grade_no, language, title, content, created_at)
                    values (?, ?, ?, ?, ?, ?)
                    """, key, gradeNo, language, title, content, OffsetDateTime.now());
        } catch (DuplicateKeyException ignored) {
            // Запись уже есть, ниже вернётся она.
        }
        return lessonByKey(key).orElseThrow();
    }

    void deleteLesson(Long id) {
        jdbc.update("delete from tutor_lessons where id = ?", id);
    }

    private static AiLesson lesson(ResultSet row, int index) throws SQLException {
        return new AiLesson(row.getLong("id"), row.getString("title"), row.getObject("grade_no", Integer.class),
                row.getString("language"), row.getString("content"), row.getObject("created_at", OffsetDateTime.class));
    }

    @Transactional
    void purge(OffsetDateTime before) {
        jdbc.update("delete from tutor_sessions where updated_at < ?", before);
        jdbc.update("delete from tutor_hint_cache where created_at < ?", before);
        jdbc.update("delete from tutor_daily_usage where usage_day < ?", before.toLocalDate());
    }
}
