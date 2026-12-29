package kz.damulab.tutor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

import org.jsoup.Jsoup;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kz.damulab.content.Topic;
import kz.damulab.lectures.Lecture;
import kz.damulab.lectures.LectureRepository;
import kz.damulab.lectures.LectureVersion;
import kz.damulab.users.StudentProfile;
import kz.damulab.users.StudentProfileRepository;

/**
 * Поиск опубликованных уроков по словам запроса.
 *
 * <p>Уроков десятки, поэтому они сравниваются в памяти: это одинаково работает в H2 и PostgreSQL и не требует
 * отдельного индекса. Встроенного казахского словаря у полнотекстового поиска PostgreSQL нет, а здесь оба языка
 * обрабатываются одним правилом общего начала слова. При сотнях уроков стоит вернуться к индексу в БД.</p>
 */
@Service
public class LessonSearchService {

    private static final int MAX_RESULTS = 6;
    private static final int TITLE_WEIGHT = 6;
    private static final int TOPIC_WEIGHT = 4;
    private static final int CONTENT_WEIGHT = 1;

    /** Слова вопроса без учебного смысла: иначе «как решать» находило бы любой урок с задачами. */
    private static final Set<String> STOP_WORDS = Set.of(
            "как", "что", "такое", "это", "решать", "решить", "решение", "найти", "находить", "сделать", "делать",
            "объясни", "объяснить", "помоги", "помогите", "понять", "урок", "уроки", "тема", "тему", "для", "или",
            "при", "про", "по", "на", "из", "и", "в", "с", "не", "мне", "нужно", "можно", "почему", "зачем",
            "қалай", "деген", "үшін", "және", "мен", "пен", "бен", "туралы", "шешу", "шешемін", "шешуге",
            "шығару", "табу", "түсіндір", "көмектес", "сабақ", "тақырып", "керек", "болады");

    private final LectureRepository lectures;
    private final StudentProfileRepository students;

    public LessonSearchService(LectureRepository lectures, StudentProfileRepository students) {
        this.lectures = lectures;
        this.students = students;
    }

    /** Возвращает до шести уроков; при равном совпадении выше стоит урок класса ученика. */
    @Transactional(readOnly = true)
    public List<LessonSearchResult> search(String email, String query) {
        List<String> terms = terms(query);
        if (terms.isEmpty()) {
            return List.of();
        }
        Integer gradeNo = students.findByUserEmailIgnoreCase(email).map(StudentProfile::getGradeNo).orElse(null);
        record Match(Lecture lecture, int score, boolean ownGrade) {
        }
        List<Match> matches = new ArrayList<>();
        for (Lecture lecture : lectures.findAllPublishedWithTopic()) {
            int score = score(lecture.getCurrentVersion(), terms);
            if (score > 0) {
                matches.add(new Match(lecture, score,
                        Objects.equals(gradeNo, lecture.getCurrentVersion().getTopic().getGrade().getGradeNo())));
            }
        }
        return matches.stream()
                .sorted(Comparator.comparingInt(Match::score).reversed()
                        .thenComparing(Match::ownGrade, Comparator.reverseOrder())
                        .thenComparing(match -> match.lecture().getId()))
                .limit(MAX_RESULTS)
                .map(match -> view(match.lecture()))
                .toList();
    }

    /**
     * Строже обычного поиска: в названии должны быть все значимые слова запроса. Иначе урок ИИ
     * «Системы уравнений» закрыл бы собой запрос «системы неравенств», и новый урок не появился бы.
     */
    static boolean titleCovers(String title, String query) {
        List<String> terms = terms(query);
        List<String> words = words(title);
        return !terms.isEmpty() && terms.stream().allMatch(term -> contains(words, term));
    }

    private static List<String> terms(String query) {
        return words(query).stream().filter(word -> !STOP_WORDS.contains(word)).distinct().toList();
    }

    /** Урок подходит, если в названии, теме или тексте нашлось больше половины значимых слов запроса. */
    private static int score(LectureVersion version, List<String> terms) {
        Topic topic = version.getTopic();
        // Ищем сразу в RU и KK: ученик с казахским интерфейсом может набрать запрос по-русски и наоборот.
        List<String> title = words(version.getTitleRu() + " " + version.getTitleKk());
        List<String> topicTitle = words(topic.getTitleRu() + " " + topic.getTitleKk());
        List<String> content = null;
        int score = 0;
        int found = 0;
        for (String term : terms) {
            int weight = 0;
            if (contains(title, term)) {
                weight = TITLE_WEIGHT;
            } else if (contains(topicTitle, term)) {
                weight = TOPIC_WEIGHT;
            } else {
                if (content == null) {
                    content = words(text(version.getContentRuHtml()) + " " + text(version.getContentKkHtml()));
                }
                if (contains(content, term)) {
                    weight = CONTENT_WEIGHT;
                }
            }
            score += weight;
            found += weight > 0 ? 1 : 0;
        }
        return found * 2 > terms.size() ? score : 0;
    }

    private static boolean contains(List<String> words, String term) {
        return words.stream().anyMatch(word -> similar(word, term));
    }

    /**
     * Сравнивает слова по общему началу, чтобы падежи и окончания не мешали: «уравнений» и «уравнения»,
     * «теңдеулер» и «теңдеу». Начало должно быть не короче 4 букв и 55% более длинного слова.
     */
    static boolean similar(String left, String right) {
        if (left.equals(right)) {
            return true;
        }
        int limit = Math.min(left.length(), right.length());
        int common = 0;
        while (common < limit && left.charAt(common) == right.charAt(common)) {
            common++;
        }
        return common >= 4 && common * 20 >= Math.max(left.length(), right.length()) * 11;
    }

    private static List<String> words(String text) {
        return Arrays.stream(text.toLowerCase(Locale.ROOT).replace('ё', 'е').split("[^\\p{L}\\p{N}]+"))
                .filter(word -> !word.isEmpty()).toList();
    }

    private static String text(String html) {
        return html == null ? "" : Jsoup.parse(html).text();
    }

    private static LessonSearchResult view(Lecture lecture) {
        LectureVersion version = lecture.getCurrentVersion();
        Topic topic = version.getTopic();
        return new LessonSearchResult(lecture.getId(), version.getTitleRu(), version.getTitleKk(),
                topic.getSubject().getTitleRu(), topic.getSubject().getTitleKk(),
                topic.getGrade().getTitleRu(), topic.getGrade().getTitleKk());
    }
}
