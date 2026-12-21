package kz.damulab.parentreports;

import java.time.OffsetDateTime;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Готовит для {@link ParentReportBuilder} выводы по темам: что получается, что подтянуть, куда движется предмет.
 *
 * <p>Считает по проверенным ответам в завершённых тестах, а не по {@code skill_mastery}: там хранится
 * только текущее накопленное значение без истории, поэтому «было — стало» и отчёт за прошедшую неделю
 * из него не получить. ИИ не используется. Викторины не учитываются: они проверяют скорость и играются
 * в группе, а их вопросы не всегда привязаны к теме.</p>
 */
@Service
public class ParentReportTopics {
    /** Меньше пяти ответов по теме — случайность, а не вывод: такую тему родителю не показываем. */
    static final int MIN_TOPIC_ANSWERS = 5;
    /** Предмет сравниваем с прошлым только на заметном объёме: один тест по умолчанию — 10 вопросов. */
    static final int MIN_SUBJECT_ANSWERS = 10;
    /** Та же граница «уверенно», что в карте знаний ученика (AnalyticsService.status). */
    static final int STRONG_PERCENT = 75;
    /** Колебания меньше 10 процентных пунктов не называем ни прогрессом, ни спадом. */
    static final int NOTICEABLE_CHANGE = 10;
    /** Недели до отчётной; вместе с ней получается окно в четыре недели. */
    private static final int PREVIOUS_WEEKS = 3;

    private final JdbcTemplate db;
    public ParentReportTopics(JdbcTemplate db) {this.db=db;}

    /** Верные и все ответы; процент округляется до целого, как в остальном отчёте. */
    public record Score(int correct,int total) {
        int percent() {return total==0?0:(int)Math.round(100.0*correct/total);}
        Score plus(Score other) {return new Score(correct+other.correct,total+other.total);}
    }
    /**
     * Вывод по теме или предмету.
     * @param score ответы, на которых основан вывод
     * @param before результат предыдущих трёх недель либо null, если сравнивать не с чем
     * @param fourWeeks true, если за одну неделю ответов мало и вывод сделан по четырём неделям
     */
    public record Insight(String titleRu,String titleKk,String subjectRu,String subjectKk,long topicId,
            Score score,Score before,boolean fourWeeks) {
        int change() {return before==null?0:score.percent()-before.percent();}
    }
    /** Сильные темы — от лучшей, слабые — от самой трудной, предметы — от наибольшего роста. */
    public record Insights(List<Insight> subjects,List<Insight> strong,List<Insight> weak) {}

    /** Период отчёта полуоткрытый: [start, end). В него попадают только темы, которыми ребёнок занимался на этой неделе. */
    public Insights find(long student,OffsetDateTime start,OffsetDateTime end) {
        // Основная тема выбирается как в QuestionVersion.getPrimaryTopic: отмеченная, иначе с меньшим id.
        // Вопрос без ответа засчитан тестом как неверный и здесь тоже, чтобы цифры сходились с баллами.
        var rows=db.queryForList("select a.id,a.title_ru,a.title_kk,s.id as subject_id,s.title_ru as subject_ru,s.title_kk as subject_kk,"
                + "sum(case when x.at>=? then 1 else 0 end) as week_total,"
                + "sum(case when x.at>=? and x.is_correct then 1 else 0 end) as week_correct,"
                + "sum(case when x.at<? then 1 else 0 end) as before_total,"
                + "sum(case when x.at<? and x.is_correct then 1 else 0 end) as before_correct "
                + "from (select e.is_correct,coalesce(t.finished_at,r.created_at) as at,"
                + "coalesce((select min(l.topic_id) from question_version_topics l where l.question_version_id=q.question_version_id and l.is_primary=true),"
                + "(select min(l.topic_id) from question_version_topics l where l.question_version_id=q.question_version_id)) as topic_id "
                + "from test_sessions t join test_results r on r.session_id=t.id join test_session_questions q on q.session_id=t.id "
                + "join answer_evaluations e on e.session_question_id=q.id where t.student_profile_id=?) x "
                + "join topics a on a.id=x.topic_id join subjects s on s.id=a.subject_id where x.at>=? and x.at<? "
                + "group by a.id,a.title_ru,a.title_kk,s.id,s.title_ru,s.title_kk order by a.id",
                start,start,start,start,student,start.minusWeeks(PREVIOUS_WEEKS),end);
        var strong=new ArrayList<Insight>();
        var weak=new ArrayList<Insight>();
        var bySubject=new LinkedHashMap<Object,Insight>();
        for(var row:rows) {
            String subjectRu=(String)row.get("subject_ru"),subjectKk=(String)row.get("subject_kk");
            Score week=score(row,"week"),before=score(row,"before");
            bySubject.merge(row.get("subject_id"),new Insight(subjectRu,subjectKk,subjectRu,subjectKk,0,week,before,false),
                    (a,b)->new Insight(subjectRu,subjectKk,subjectRu,subjectKk,0,a.score().plus(b.score()),a.before().plus(b.before()),false));
            if(week.total()==0) continue;
            // Адаптивный тест разбрасывает вопросы по многим темам, и за неделю часто набирается 2–3 ответа.
            // Тогда берём четыре недели и честно помечаем это; если не хватает и их, вывода не делаем.
            boolean enough=week.total()>=MIN_TOPIC_ANSWERS;
            Score score=enough?week:week.plus(before);
            if(score.total()<MIN_TOPIC_ANSWERS) continue;
            Score comparable=enough && before.total()>=MIN_TOPIC_ANSWERS?before:null;
            var topic=new Insight((String)row.get("title_ru"),(String)row.get("title_kk"),subjectRu,subjectKk,
                    ((Number)row.get("id")).longValue(),score,comparable,!enough);
            (score.percent()>=STRONG_PERCENT?strong:weak).add(topic);
        }
        // При равном проценте убедительнее тема с большим числом ответов.
        Comparator<Insight> byVolume=Comparator.comparingInt(i->-i.score().total());
        strong.sort(Comparator.<Insight>comparingInt(i->-i.score().percent()).thenComparing(byVolume));
        weak.sort(Comparator.<Insight>comparingInt(i->i.score().percent()).thenComparing(byVolume));
        var subjects=bySubject.values().stream()
                .filter(i->i.score().total()>=MIN_SUBJECT_ANSWERS && i.before().total()>=MIN_SUBJECT_ANSWERS)
                .sorted(Comparator.<Insight>comparingInt(i->-i.change())).toList();
        return new Insights(subjects,strong,weak);
    }

    /** Опубликованный урок по теме, который ребёнок ещё не завершил: его можно сразу посоветовать. */
    public Optional<Map<String,Object>> lesson(long student,long topic) {
        return db.queryForList("select v.title_ru,v.title_kk from lectures l join lecture_versions v on v.id=l.current_version_id "
                + "where l.status='PUBLISHED' and v.topic_id=? and not exists (select 1 from student_lecture_progress p "
                + "where p.lecture_id=l.id and p.student_profile_id=? and p.status='DONE') order by l.id limit 1",topic,student).stream().findFirst();
    }
    private static Score score(Map<String,Object> row,String prefix) {
        return new Score(((Number)row.get(prefix+"_correct")).intValue(),((Number)row.get(prefix+"_total")).intValue());
    }
}
