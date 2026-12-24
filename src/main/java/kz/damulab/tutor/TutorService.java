package kz.damulab.tutor;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import kz.damulab.ai.AiRuntimeSelection;
import kz.damulab.users.StudentProfile;
import kz.damulab.users.StudentProfileRepository;

/**
 * Пошаговый разбор задачи и подсказка к поисковому запросу.
 * Транзакция во время вызова AI не удерживается: ответ может идти десятки секунд.
 */
@Service
public class TutorService {

    static final int MAX_TEXT = 2000;
    static final int MAX_QUERY = 200;
    private static final int MAX_MESSAGES = 60;
    private static final int RECENT_MESSAGES = 16;
    private static final DateTimeFormatter TITLE_DATE = DateTimeFormatter.ofPattern("dd.MM HH:mm");

    /** Однозначная короткая жалоба не должна зависеть от ответа модели. Условие задачи сюда не попадает: фраза целиком. */
    private static final Pattern DISTRESS = Pattern.compile(
            "(?iu)^\\s*(?:я )?(?:хочу умереть|не хочу жить|убью себя|хочу убить себя)[.!?\\s]*$"
                    + "|^\\s*меня (?:дома |в школе )?(?:бьют|избивают)[.!?\\s]*$"
                    + "|^\\s*(?:менің )?(?:өлгім келеді|өмір сүргім келмейді)[.!?\\s]*$"
                    + "|^\\s*мені (?:үйде |мектепте )?ұрады[.!?\\s]*$");

    private final TutorProperties properties;
    private final TutorStore store;
    private final TutorLlmClient llm;
    private final StudentProfileRepository students;
    private final Clock clock;
    private final ZoneId zone;

    public TutorService(
            TutorProperties properties,
            TutorStore store,
            TutorLlmClient llm,
            StudentProfileRepository students,
            Clock clock,
            @Value("${damulab.ui.server-time-zone:Asia/Almaty}") String zone
    ) {
        this.properties = properties;
        this.store = store;
        this.llm = llm;
        this.students = students;
        this.clock = clock;
        this.zone = ZoneId.of(zone);
    }

    public boolean isEnabled() {
        return properties.isEnabled();
    }

    public boolean isPhotoEnabled() {
        return properties.isPhotoEnabled();
    }

    public List<TutorSessionView> recentSessions(String email) {
        return store.recentSessions(student(email).getId());
    }

    /** Возвращает реплики своего разбора; чужой идентификатор даёт 404. */
    public List<TutorMessage> messages(String email, UUID sessionId) {
        requireOwned(student(email), sessionId);
        return store.messages(sessionId);
    }

    public void delete(String email, UUID sessionId) {
        store.deleteSession(student(email).getId(), sessionId);
    }

    /**
     * Принимает вопрос, шаг решения или снимок и возвращает следующую реплику репетитора.
     *
     * @param sessionId {@code null} начинает новый разбор
     * @param photo     байты снимка или {@code null}; снимок нигде не сохраняется
     */
    public TutorReply ask(String email, UUID sessionId, String rawText, byte[] photo, String language) {
        requireEnabled();
        StudentProfile student = student(email);
        String text = rawText == null ? "" : rawText.trim();
        if (text.length() > MAX_TEXT || text.isEmpty() && photo == null) {
            throw new TutorException(HttpStatus.BAD_REQUEST, "tutor_text_invalid");
        }
        if (photo != null && !properties.isPhotoEnabled()) {
            throw new TutorException(HttpStatus.BAD_REQUEST, "tutor_photo_disabled");
        }
        List<TutorMessage> history = new ArrayList<>();
        if (sessionId != null) {
            requireOwned(student, sessionId);
            history.addAll(store.messages(sessionId));
            // Длинный разбор дорожает с каждой репликой: полезнее начать новый.
            if (history.size() >= MAX_MESSAGES) {
                throw new TutorException(HttpStatus.CONFLICT, "tutor_session_full");
            }
        }
        boolean kk = "kk".equals(language);
        // Для снимка без текста название собирается из даты: одинаковые строки в списке не различить.
        String newTitle = text.isEmpty()
                ? (kk ? "Фотодағы есеп · " : "Задача с фото · ") + TITLE_DATE.format(clock.instant().atZone(zone))
                : title(text);
        if (text.isEmpty()) {
            text = kk ? "Фотодағы есепті шешуге көмектес." : "Помоги решить задачу с фото.";
        }
        UUID id = sessionId == null ? UUID.randomUUID() : sessionId;
        TutorMessage question = new TutorMessage(true, text, photo != null);

        String answer;
        if (DISTRESS.matcher(text).matches()) {
            answer = distressAnswer(kk);
        } else {
            // Снимок проверяем до списания лимита: испорченный файл не должен стоить попытки.
            String photoDataUrl = photo == null ? null : TutorPhoto.toDataUrl(photo);
            AiRuntimeSelection route = llm.route();
            reserve(student, photo == null ? 0 : 1);
            history.add(question);
            answer = llm.reply(route, TutorPrompts.tutor(student.getGradeNo(), language), trim(history), photoDataUrl);
        }
        store.saveExchange(student.getId(), id, sessionId == null ? newTitle : null, question, answer);
        return new TutorReply(id, answer);
    }

    /** Короткое объяснение к поисковому запросу; одинаковые запросы отвечаются из кэша бесплатно. */
    public String hint(String email, String rawQuery, String language) {
        requireEnabled();
        StudentProfile student = student(email);
        String query = rawQuery == null ? "" : rawQuery.trim().replaceAll("\\s+", " ");
        if (query.isEmpty() || query.length() > MAX_QUERY) {
            throw new TutorException(HttpStatus.BAD_REQUEST, "tutor_text_invalid");
        }
        if (DISTRESS.matcher(query).matches()) {
            return distressAnswer("kk".equals(language));
        }
        AiRuntimeSelection route = llm.route();
        // Модель входит в ключ: после смены модели или заглушки старые подсказки не показываются.
        String key = sha256(String.join("\n", route.provider().name(), route.model(), language,
                String.valueOf(student.getGradeNo()), query.toLowerCase(Locale.ROOT)));
        return store.cachedHint(key).orElseGet(() -> {
            reserve(student, 0);
            String hint = llm.reply(route, TutorPrompts.hint(student.getGradeNo(), language),
                    List.of(new TutorMessage(true, query, false)), null);
            store.cacheHint(key, hint);
            return hint;
        });
    }

    /** Старые разборы удаляются сами: переписка ребёнка не должна копиться бессрочно. */
    @Scheduled(initialDelayString = "3600000", fixedDelayString = "86400000")
    void purge() {
        store.purge(OffsetDateTime.now(clock).minusDays(properties.getRetentionDays()));
    }

    /**
     * Попытка списывается до вызова и не возвращается при сбое: провайдер мог успеть
     * выполнить запрос и выставить за него счёт.
     */
    private void reserve(StudentProfile student, int photos) {
        LocalDate day = LocalDate.now(clock.withZone(zone));
        // Общий потолок проверяется без блокировки: превышение на пару параллельных запросов не страшно.
        if (store.totalRequests(day) >= properties.getTotalDailyRequests()) {
            throw new TutorException(HttpStatus.TOO_MANY_REQUESTS, "tutor_limit_total");
        }
        if (!store.reserve(student.getId(), day, photos,
                properties.getStudentDailyRequests(), properties.getStudentDailyPhotos())) {
            throw new TutorException(HttpStatus.TOO_MANY_REQUESTS,
                    photos > 0 ? "tutor_limit_photo" : "tutor_limit_student");
        }
    }

    /** Оставляет начало (условие задачи и первый разбор) и последние реплики. */
    private static List<TutorMessage> trim(List<TutorMessage> history) {
        if (history.size() <= RECENT_MESSAGES + 2) {
            return history;
        }
        List<TutorMessage> result = new ArrayList<>(history.subList(0, 2));
        // Хвост начинаем с реплики ученика, чтобы роли по-прежнему чередовались.
        int from = history.size() - RECENT_MESSAGES;
        result.addAll(history.subList(history.get(from).student() ? from : from + 1, history.size()));
        return result;
    }

    private static String title(String text) {
        String line = text.replaceAll("\\s+", " ");
        return line.length() <= 80 ? line : line.substring(0, 79) + "…";
    }

    private static String distressAnswer(boolean kk) {
        return kk
                ? "Бұл өте маңызды, әрі сен жалғыз емессің. Қазір өзің сенетін ересек адамға айтшы: ата-анаңа, "
                + "туысыңа немесе мұғаліміңе. **111** нөміріне тәулік бойы қоңырау шалуға болады, онда балаларға көмектеседі. "
                + "Дәл қазір қауіп төніп тұрса, **112** нөміріне қоңырау шал."
                : "Это очень важно, и ты не один на один с этим. Расскажи прямо сейчас взрослому, которому доверяешь: "
                + "родителям, родственнику или учителю. Можно круглосуточно позвонить по номеру **111**, там помогают детям. "
                + "Если опасность прямо сейчас, звони **112**.";
    }

    private void requireEnabled() {
        if (!properties.isEnabled()) {
            throw new TutorException(HttpStatus.NOT_FOUND, "tutor_disabled");
        }
    }

    private void requireOwned(StudentProfile student, UUID sessionId) {
        if (!store.ownsSession(student.getId(), sessionId)) {
            throw new TutorException(HttpStatus.NOT_FOUND, "tutor_session_not_found");
        }
    }

    private StudentProfile student(String email) {
        return students.findByUserEmailIgnoreCase(email)
                .orElseThrow(() -> new TutorException(HttpStatus.NOT_FOUND, "tutor_student_not_found"));
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
