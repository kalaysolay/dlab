package kz.damulab.parentreports;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Собирает недельный отчёт родителю. Краткая версия уходит в Telegram и отвечает на вопросы «как дела,
 * что получается, что подтянуть, чем помочь»; полная открывается по ссылке и дополнительно перечисляет
 * все темы и занятия. Выводы по темам даёт {@link ParentReportTopics}, тексты — шаблоны без ИИ.
 */
@Service
public class ParentReportBuilder {
    /** В сообщении только главное: длинный перечень тем родитель не дочитает. */
    private static final int BRIEF_TOPICS = 2;
    /** Ограничение на перечисление предметов держит двуязычное сообщение в лимите Telegram 4096. */
    private static final int BRIEF_SUBJECTS = 4;
    /** Пределы длины названий нужны для того же лимита: слишком длинное сообщение Telegram отклонит целиком. */
    private static final int TOPIC_LENGTH = 80, SUBJECT_LENGTH = 40;
    private final JdbcTemplate db;
    private final ParentReportTopics topics;
    public ParentReportBuilder(JdbcTemplate db, ParentReportTopics topics) { this.db = db; this.topics = topics; }
    public record Report(String fullText, String messageText) {}

    /** Родители получают оба языка без отдельного выбора. */
    public Report bilingual(long student, LocalDate week, ZoneId zone) {
        var ru = build(student, week, zone, "ru");
        var kk = build(student, week, zone, "kk");
        return new Report("Қазақша\n" + kk.fullText() + "\nРусский\n" + ru.fullText(),
                "Қазақша\n" + kk.messageText() + "\n\nРусский\n" + ru.messageText());
    }

    /** Полная и краткая версии строятся одновременно из одних данных. */
    public Report build(long student, LocalDate week, ZoneId zone, String language) {
        boolean kk = "kk".equals(language);
        var start = week.atStartOfDay(zone).toOffsetDateTime();
        var end = week.plusWeeks(1).atStartOfDay(zone).toOffsetDateTime();
        String name = db.queryForObject("select u.full_name from student_profiles s join app_users u on u.id=s.user_id where s.id=?", String.class, student);
        String title = kk ? "coalesce(v.title_kk,v.title_ru,'Сабақ')" : "coalesce(v.title_ru,v.title_kk,'Урок')";
        // Предмет может отсутствовать (у урока нет темы, у теста — предмета): тогда занятие входит только в общее число.
        String subjectName = kk ? "coalesce(s.title_kk,s.title_ru)" : "coalesce(s.title_ru,s.title_kk)";
        var lessons = db.queryForList("select " + title + " as title," + subjectName + " as subject from student_lecture_progress p join lectures l on l.id=p.lecture_id "
                + "left join lecture_versions v on v.id=l.current_version_id left join topics a on a.id=v.topic_id left join subjects s on s.id=a.subject_id where p.student_profile_id=? and p.status='DONE' "
                + "and p.completed_at>=? and p.completed_at<? order by p.completed_at,p.id", student, start, end);
        String subject = kk ? "coalesce(s.title_kk,s.title_ru,'Тест')" : "coalesce(s.title_ru,s.title_kk,'Тест')";
        var tests = db.queryForList("select " + subject + " as title," + subjectName + " as subject,r.correct_answers,r.total_questions from test_results r "
                + "join test_sessions t on t.id=r.session_id left join subjects s on s.id=t.subject_id where t.student_profile_id=? "
                + "and coalesce(t.finished_at,r.created_at)>=? and coalesce(t.finished_at,r.created_at)<? order by r.created_at,r.id", student,start,end);
        String game = kk ? "coalesce(g.title_kk,g.title_ru,s.title_kk,s.title_ru,'Викторина')" : "coalesce(g.title_ru,g.title_kk,s.title_ru,s.title_kk,'Викторина')";
        var quizzes = db.queryForList("select " + game + " as title,r.correct_answers,r.total_questions from quiz_results r "
                + "join quiz_participants p on p.id=r.participant_id join quiz_rooms q on q.id=r.room_id "
                + "left join subjects s on s.id=q.subject_id left join quiz_game_versions g on g.id=q.game_version_id where p.student_profile_id=? and r.created_at>=? and r.created_at<? order by r.created_at,r.id",student,start,end);
        String period = week.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")) + "–"
                + week.plusDays(6).format(DateTimeFormatter.ofPattern("dd.MM.yyyy"));
        String header = kk ? "Сәлеметсіз бе!\n" + clean(name,100) + " есімді балаңыздың Damulab-тағы " + period + " кезеңіндегі оқу нәтижелері туралы есепті ұсынамыз.\n"
                : "Здравствуйте!\nОтправляем вам отчёт о занятиях ребёнка «" + clean(name,100) + "» в Damulab за период " + period + ".\n";
        StringBuilder full = new StringBuilder(header), brief = new StringBuilder(header);
        var insights = topics.find(student,start,end);
        conclusions(full,insights,!tests.isEmpty(),kk,Integer.MAX_VALUE);
        conclusions(brief,insights,!tests.isEmpty(),kk,BRIEF_TOPICS);
        if (!lessons.isEmpty() || !tests.isEmpty() || !quizzes.isEmpty()) {
            brief.append(kk ? "\n✅ Орындалды\n" : "\n✅ Выполнено\n");
            count(brief,kk ? "Тесттер" : "Тесты",tests,kk);
            count(brief,kk ? "Сабақтар" : "Уроки",lessons,kk);
            count(brief,kk ? "Викториналар" : "Викторины",quizzes,kk);
        }
        String advice = advice(student,insights,kk);
        full.append(advice); brief.append(advice);
        section(full,kk ? "📚 Аяқталған сабақтар" : "📚 Завершённые уроки",lessons,false,kk);
        section(full,kk ? "✅ Тесттер" : "✅ Тесты",tests,true,kk);
        section(full,kk ? "🎮 Викториналар" : "🎮 Викторины",quizzes,true,kk);
        if (lessons.isEmpty() && tests.isEmpty() && quizzes.isEmpty()) {
            long visits = db.queryForObject("select count(*) from student_visit_days where student_id=? and visit_day>=? and visit_day<?",Long.class,student,week,week.plusWeeks(1));
            var tracking = db.queryForObject("select started_at from parent_report_activity_tracking where id=1",OffsetDateTime.class);
            String empty;
            if (visits > 0) {
                empty = kk ? "\nОсы кезеңде балаңыз Damulab-қа кірген, бірақ аяқталған сабақтар, тесттер немесе викториналар тіркелмеді.\n"
                        : "\nЗа этот период ребёнок заходил в Damulab, но завершённых уроков, тестов или викторин пока нет.\n";
            } else if (!tracking.isAfter(start)) {
                empty = kk ? "\nОсы кезеңде балаңыздың Damulab-қа кіргені тіркелмеді. Аяқталған сабақтар, тесттер немесе викториналар жоқ.\n"
                        : "\nЗа этот период в Damulab не зафиксировано посещений ребёнка. Завершённых уроков, тестов или викторин нет.\n";
            } else {
                // Исторические недели до включения учёта не позволяют утверждать «не заходил».
                empty = kk ? "\nОсы аптада Damulab-та аяқталған сабақтар тіркелмеді. Бұл кезеңдегі кірулер туралы толық дерек жоқ.\n"
                        : "\nЗа эту неделю в Damulab не зафиксировано завершённых занятий. Полных данных о посещениях за этот период ещё нет.\n";
            }
            full.append(empty); brief.append(empty);
        }
        brief.append(kk ? "\nЕсептерді тоқтату: /stop" : "\nОстановить отчёты: /stop");
        return new Report(full.toString(),brief.toString());
    }

    /** Динамика предметов, затем сильные и слабые темы; limit ограничивает каждый список. */
    private static void conclusions(StringBuilder out, ParentReportTopics.Insights insights, boolean hasTests, boolean kk, int limit) {
        if (!insights.subjects().isEmpty()) out.append('\n');
        insights.subjects().stream().limit(limit).forEach(i -> out.append(trend(i,kk)).append('\n'));
        topicList(out,kk ? "💪 Мықты жақтары" : "💪 Сильные стороны",insights.strong(),kk,limit);
        topicList(out,kk ? "🔧 Пысықтау керек" : "🔧 Нужно подтянуть",insights.weak(),kk,limit);
        // Молчание о темах выглядело бы как «всё хорошо», поэтому прямо говорим, что данных пока мало.
        if (hasTests && insights.strong().isEmpty() && insights.weak().isEmpty())
            out.append(kk ? "\nМықты және әлсіз тақырыптарды анықтауға жауаптар әзірге жеткіліксіз.\n"
                    : "\nЧтобы назвать сильные и слабые темы, ответов пока мало.\n");
    }
    /** Название предмета стоит перед двоеточием: так его не нужно склонять ни на одном языке. */
    private static String trend(ParentReportTopics.Insight i, boolean kk) {
        String name = clean(kk ? i.titleKk() : i.titleRu(),SUBJECT_LENGTH);
        int was = i.before().percent(), now = i.score().percent();
        if (i.change() >= ParentReportTopics.NOTICEABLE_CHANGE)
            return kk ? "📈 " + name + ": айтарлықтай ілгерілеу бар. Дұрыс жауаптар: бұрын " + was + "%, қазір " + now + "%."
                    : "📈 " + name + ": заметный прогресс. Верных ответов было " + was + "%, стало " + now + "%.";
        // Адаптивный тест мог подобрать вопросы труднее, поэтому сообщаем факт и не говорим «стал учиться хуже».
        if (i.change() <= -ParentReportTopics.NOTICEABLE_CHANGE)
            return kk ? "📉 " + name + ": дұрыс жауаптар азайды. Бұрын " + was + "%, қазір " + now + "%."
                    : "📉 " + name + ": верных ответов стало меньше. Было " + was + "%, стало " + now + "%.";
        return kk ? "➡️ " + name + ": нәтиже тұрақты, дұрыс жауаптар " + now + "%."
                : "➡️ " + name + ": результат стабильный, верных ответов " + now + "%.";
    }
    private static void topicList(StringBuilder out, String heading, List<ParentReportTopics.Insight> list, boolean kk, int limit) {
        if (list.isEmpty()) return;
        out.append('\n').append(heading).append('\n');
        for (var i : list.subList(0,Math.min(limit,list.size()))) {
            var score = i.score();
            out.append("• ").append(clean(kk ? i.titleKk() : i.titleRu(),TOPIC_LENGTH)).append(" (").append(clean(kk ? i.subjectKk() : i.subjectRu(),SUBJECT_LENGTH)).append(") — ")
                    .append(kk ? "дұрыс жауаптар: " + score.correct() + "/" + score.total() : "верно " + score.correct() + " из " + score.total());
            if (i.fourWeeks()) out.append(kk ? ", соңғы 4 аптада" : " за 4 недели");
            if (i.change() >= ParentReportTopics.NOTICEABLE_CHANGE) out.append(kk ? ", өсіп келеді: бұрын " : ", растёт: раньше было ").append(i.before().percent()).append('%');
            else if (i.change() <= -ParentReportTopics.NOTICEABLE_CHANGE) out.append(kk ? ", бұрын " : ", раньше было ").append(i.before().percent()).append('%');
            out.append('\n');
        }
    }
    /** Одно простое действие для родителя: по самой трудной теме либо похвала, если трудных тем нет. */
    private String advice(long student, ParentReportTopics.Insights insights, boolean kk) {
        if (insights.weak().isEmpty()) {
            if (insights.strong().isEmpty()) return "";
            var best = insights.strong().getFirst();
            return kk ? "\n💡 Балаңызды мақтап қойыңыз: «" + clean(best.titleKk(),TOPIC_LENGTH) + "» тақырыбы жақсы меңгерілген.\n"
                    : "\n💡 Похвалите ребёнка: тема «" + clean(best.titleRu(),TOPIC_LENGTH) + "» хорошо освоена.\n";
        }
        var hardest = insights.weak().getFirst();
        String text = kk ? "\n💡 Қалай көмектесуге болады: балаңыздан «" + clean(hardest.titleKk(),TOPIC_LENGTH) + "» тақырыбын өз сөзімен түсіндіріп беруін сұраңыз."
                : "\n💡 Как помочь: попросите ребёнка объяснить своими словами тему «" + clean(hardest.titleRu(),TOPIC_LENGTH) + "».";
        var lesson = topics.lesson(student,hardest.topicId());
        if (lesson.isPresent()) {
            Object first = lesson.get().get(kk ? "title_kk" : "title_ru"), second = lesson.get().get(kk ? "title_ru" : "title_kk");
            text += (kk ? " Damulab-та осы тақырып бойынша сабақ бар: «" : " В Damulab есть урок по этой теме: «")
                    + clean(Objects.toString(first != null ? first : second,""),TOPIC_LENGTH) + "».";
        }
        return text + "\n";
    }
    /** Строка вида «Уроки: 6 (Математика — 4, Русский язык — 2)»: числа без склонения существительных. */
    private static void count(StringBuilder out, String label, List<Map<String,Object>> rows, boolean kk) {
        if (rows.isEmpty()) return;
        var bySubject = new TreeMap<String,Integer>();
        for (var row : rows) if (row.get("subject") != null) bySubject.merge(clean((String) row.get("subject"),SUBJECT_LENGTH),1,Integer::sum);
        out.append("• ").append(label).append(": ").append(rows.size());
        if (!bySubject.isEmpty()) {
            var parts = new ArrayList<String>();
            bySubject.entrySet().stream().sorted(Map.Entry.<String,Integer>comparingByValue().reversed()).limit(BRIEF_SUBJECTS)
                    .forEach(e -> parts.add(e.getKey() + " — " + e.getValue()));
            if (bySubject.size() > BRIEF_SUBJECTS) parts.add(kk ? "т.б." : "и другие");
            out.append(" (").append(String.join(", ",parts)).append(')');
        }
        out.append('\n');
    }
    /** Подробный перечень занятий есть только в полной версии. */
    private static void section(StringBuilder full, String label, List<Map<String,Object>> rows, boolean scores, boolean kk) {
        if (rows.isEmpty()) return;
        full.append("\n").append(label).append(": ").append(rows.size()).append('\n');
        int correct=0,total=0;
        for (var row : rows) {
            String line="• " + clean(Objects.toString(row.get("title"),""),100);
            if (scores) {
                int c=((Number)row.get("correct_answers")).intValue(), t=((Number)row.get("total_questions")).intValue();
                correct+=c; total+=t; line+=" — " + c + "/" + t;
            }
            full.append(line).append('\n');
        }
        if(scores && total>0) full.append(kk ? "Дұрыс жауаптар: " : "Верных ответов: ").append(correct).append('/').append(total)
                .append(" (").append(Math.round(100.0*correct/total)).append("%)\n");
    }
    private static String clean(String value,int max) {
        String text=value.replaceAll("[\\p{Cntrl}]"," ");
        return text.length()>max ? text.substring(0,max)+"…" : text;
    }
}
