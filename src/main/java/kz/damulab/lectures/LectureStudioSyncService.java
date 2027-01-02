package kz.damulab.lectures;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Условная синхронизация одного локального урока с административным черновиком.
 * Стабильный externalId предотвращает дубли повторных загрузок, а сверка по теме и названию —
 * дубли уроков, созданных вручную или другим импортом. SHA всего ответа обнаруживает правки
 * в админке, а общая блокировка Lecture исключает перезапись между сверкой и записью.
 */
@Service
public class LectureStudioSyncService {
    private final LectureRepository lectures;
    private final LectureService service;
    private final LectureImportService importer;
    private final ObjectMapper mapper;

    public LectureStudioSyncService(LectureRepository lectures, LectureService service,
            LectureImportService importer, ObjectMapper mapper) {
        this.lectures = lectures; this.service = service; this.importer = importer; this.mapper = mapper;
    }

    /** Возвращает opaque revision; клиент сохраняет её без попыток воспроизвести Java JSON. */
    @Transactional(readOnly = true)
    public SyncResponse lookup(String externalId) {
        Lecture lecture = lectures.findByExternalIdIgnoreCase(externalId)
                .orElseThrow(() -> new LectureException("lecture_not_found"));
        return response(service.getLecture(lecture.getId()), Map.of());
    }

    /** Ищет по теме и созданные вручную уроки: у них нет externalId, поэтому lookup их не видит. */
    @Transactional(readOnly = true)
    public List<Match> matches(Long topicId, String titleRu, String titleKk) {
        return lectures.findActiveByLatestTopicId(topicId).stream().map(lecture -> {
            LectureResponse latest = service.getLecture(lecture.getId());
            return new Match(latest, revision(latest), sameTitle(latest, titleRu, titleKk));
        }).toList();
    }

    /**
     * Создаёт черновик или добавляет новую версию существующему уроку; опубликованная
     * версия остаётся доступной ученикам. Урок ищется по externalId, затем по явно
     * выбранному lectureId. Если не найден ни один, но в теме есть урок с тем же
     * названием, создание отклоняется: дубль допустим только с createSeparate.
     */
    @Transactional
    public SyncResponse sync(SyncRequest request) {
        Lecture lecture = lectures.findByExternalIdIgnoreCase(request.lesson().externalId()).orElse(null);
        if (request.lectureId() != null) {
            // externalId уже закреплён за другой лекцией: переносить его молча нельзя.
            if (lecture != null && !lecture.getId().equals(request.lectureId())) {
                throw new LectureException("lecture_sync_conflict");
            }
            lecture = lock(request.lectureId());
        }
        if (lecture != null) {
            lecture = lock(lecture.getId());
            checkRevision(service.getLecture(lecture.getId()), request.expectedRevision());
        } else if (request.expectedRevision() != null) {
            throw new LectureException("lecture_sync_conflict");
        }
        var metadata = request.lesson().metadata();
        if (lecture == null && !Boolean.TRUE.equals(request.createSeparate())
                && matches(metadata.topicId(), metadata.title().ru(), metadata.title().kk()).stream().anyMatch(Match::sameTitle)) {
            throw new LectureException("lecture_sync_exists");
        }
        var prepared = importer.prepareForStudio(request.lesson());
        try {
            LectureResponse saved = lecture == null
                    ? service.createImportedLecture(prepared.form(), request.lesson().externalId())
                    : service.updateImportedLecture(lecture.getId(), prepared.form(), request.lesson().externalId());
            return response(saved, prepared.assetUrls());
        } catch (RuntimeException ex) {
            importer.cleanupStudio(prepared);
            throw ex;
        }
    }

    /** Публикация требует отдельного запроса и той же проверенной версии, что показана клиенту. */
    @Transactional
    public SyncResponse publish(PublishRequest request) {
        Lecture lecture = lectures.findByExternalIdIgnoreCase(request.externalId())
                .orElseThrow(() -> new LectureException("lecture_not_found"));
        lock(lecture.getId());
        checkRevision(service.getLecture(lecture.getId()), request.expectedRevision());
        return response(service.publish(lecture.getId()), Map.of());
    }

    /** Версия renderer читается из поставляемого JS, а не из независимо устаревающей константы. */
    public Map<String, Object> capabilities() {
        try (var stream = new ClassPathResource("static/js/lecture-content.js").getInputStream()) {
            String js = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            var match = java.util.regex.Pattern.compile("version: '([^']+)'").matcher(js);
            if (!match.find()) throw new IllegalStateException("Renderer version is missing");
            return Map.of("kind", "damulab.lesson-studio", "syncVersion", "1.0", "lessonSchemaVersion", 2,
                    "rendererVersion", match.group(1), "conditionalWrites", true,
                    // Мастерская по этому флагу понимает, что доступны /matches и lectureId в /sync.
                    "lectureMatching", true,
                    "controlModes", Set.of("NONE", "AUTO"),
                    "features", Set.of("formula-display", "table-headers", "table-spans", "nested-lists",
                            "semantic-blocks", "images", "youtube"));
        } catch (java.io.IOException ex) { throw new IllegalStateException("Cannot read renderer version", ex); }
    }

    private Lecture lock(Long id) {
        return lectures.findByIdForUpdate(id).orElseThrow(() -> new LectureException("lecture_not_found"));
    }
    private void checkRevision(LectureResponse lecture, String expected) {
        if (expected == null || !revision(lecture).equals(expected)) throw new LectureException("lecture_sync_conflict");
    }
    /** Достаточно совпадения на одном языке: вручную созданный урок может быть переведён иначе. */
    private boolean sameTitle(LectureResponse lecture, String titleRu, String titleKk) {
        return sameText(lecture.titleRu(), titleRu) || sameText(lecture.titleKk(), titleKk);
    }
    private boolean sameText(String left, String right) {
        String key = titleKey(left);
        return !key.isEmpty() && key.equals(titleKey(right));
    }
    /** «§10. Как появление…» и «Как появление» — одно название: номер параграфа и пунктуация не важны. */
    private String titleKey(String value) {
        return value == null ? "" : java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFC)
                .toLowerCase(Locale.ROOT).replace('ё', 'е').replaceFirst("^\\s*§\\s*[\\d.–—-]+\\s*", "")
                .replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }
    private SyncResponse response(LectureResponse lecture, Map<String, String> assets) {
        return new SyncResponse(lecture, revision(lecture), assets);
    }
    private String revision(LectureResponse lecture) {
        try {
            var document = (com.fasterxml.jackson.databind.node.ObjectNode) mapper.valueToTree(lecture);
            // PostgreSQL/H2 могут округлять наносекунды после commit. Время не
            // определяет содержание версии: иначе первый read-back создаёт ложный
            // конфликт. Статус, ID версии, весь контент, контроль и вложения остаются.
            document.remove(java.util.List.of("updatedAt", "publishedAt"));
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(mapper.writeValueAsBytes(document)));
        }
        catch (Exception ex) { throw new IllegalStateException("Cannot compute lecture revision", ex); }
    }

    public record SyncRequest(@jakarta.validation.Valid @jakarta.validation.constraints.NotNull LectureImportRequest.Lesson lesson,
            @jakarta.validation.constraints.Pattern(regexp = "[a-f0-9]{64}") String expectedRevision,
            Long lectureId, Boolean createSeparate) { }
    public record Match(LectureResponse lecture, String revision, boolean sameTitle) { }
    public record PublishRequest(@jakarta.validation.constraints.NotBlank String externalId,
            @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Pattern(regexp = "[a-f0-9]{64}") String expectedRevision) { }
    public record SyncResponse(LectureResponse lecture, String revision, Map<String, String> assetUrls) { }
}
