package kz.damulab.parentreports;

import static org.assertj.core.api.Assertions.*;
import java.time.*;
import java.util.UUID;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/** Проверяет выводы отчёта на настоящей схеме: темы, динамику, границы недели и пороги. */
@SpringBootTest @ActiveProfiles("test") @Transactional
class ParentReportTopicsIntegrationTest {
    static final ZoneId ZONE=ZoneId.of("Asia/Almaty");
    static final LocalDate WEEK=LocalDate.of(2026,11,2);
    @Autowired JdbcTemplate db;
    @Autowired ParentReportBuilder builder;
    long student,math,russian;
    OffsetDateTime start;
    @BeforeEach void fixture() {
        start=WEEK.atStartOfDay(ZONE).toOffsetDateTime();
        String mail="topics-"+UUID.randomUUID()+"@example.test";
        db.update("insert into app_users(email,password_hash,full_name,enabled) values (?,'test','Серик',true)",mail);
        db.update("insert into student_profiles(user_id,preferred_language) select id,'ru' from app_users where email=?",mail);
        student=max("student_profiles");
        math=subject("Математика","Математика");russian=subject("Русский язык","Орыс тілі");
    }
    long max(String table) {return db.queryForObject("select max(id) from "+table,Long.class);}
    long subject(String ru,String kk) {
        db.update("insert into subjects(code,title_ru,title_kk,description_ru,description_kk) values (?,?,?,'','')",UUID.randomUUID().toString(),ru,kk);
        return max("subjects");
    }
    long topic(long subject,String ru,String kk) {
        db.update("insert into topics(subject_id,grade_id,code,title_ru,title_kk) values (?,(select min(id) from grades),?,?,?)",subject,UUID.randomUUID().toString(),ru,kk);
        return max("topics");
    }
    /** Завершённый тест, все вопросы которого относятся к одной теме. */
    void test(long subject,long topic,OffsetDateTime at,int correct,int total) {
        db.update("insert into test_sessions(student_profile_id,test_type,status,subject_id,language,started_at,finished_at,time_limit_seconds) values (?,'SUBJECT','FINISHED',?,'ru',?,?,600)",student,subject,at,at);
        long session=max("test_sessions");
        for(int i=0;i<total;i++) {
            db.update("insert into questions(status) values ('PUBLISHED')");
            db.update("insert into question_versions(question_id,version_no,question_type,subject_id,difficulty,body_ru,body_kk,source,answer_key_json) values (?,1,'SCQ',?,1,'?','?','test','[]')",max("questions"),subject);
            db.update("insert into question_version_topics(question_version_id,topic_id,is_primary) values (?,?,true)",max("question_versions"),topic);
            db.update("insert into test_session_questions(session_id,question_version_id,order_no) values (?,?,?)",session,max("question_versions"),i);
            db.update("insert into answer_evaluations(session_question_id,is_correct,points_awarded,details_json) values (?,?,0,'{}')",max("test_session_questions"),i<correct);
        }
        db.update("insert into test_results(session_id,total_questions,correct_answers,score,max_score,percent,created_at) values (?,?,?,?,?,?,?)",session,total,correct,correct,total,100*correct/total,at);
    }
    long lecture(long topic,String ru,String kk) {
        db.update("insert into lectures(status) values ('PUBLISHED')");
        long lecture=max("lectures");
        db.update("insert into lecture_versions(lecture_id,version_no,topic_id,title_ru,title_kk,control_mode) values (?,1,?,?,?,'NONE')",lecture,topic,ru,kk);
        db.update("update lectures set current_version_id=? where id=?",max("lecture_versions"),lecture);
        return lecture;
    }
    void done(long lecture) {
        db.update("insert into student_lecture_progress(student_profile_id,lecture_id,status,started_at,completed_at) values (?,?,'DONE',?,?)",student,lecture,start,start.plusDays(1));
    }
    String message() {return builder.build(student,WEEK,ZONE,"ru").messageText();}

    @Test void tellsProgressStrongWeakCountsAndAdvice() {
        long equations=topic(math,"Системы уравнений","Теңдеулер жүйесі"),fractions=topic(math,"Сложение дробей","Бөлшектерді қосу");
        long spelling=topic(russian,"Правописание","Емле");
        test(math,equations,start.minusWeeks(1),5,10);
        test(math,equations,start.plusDays(1),9,10);
        test(math,fractions,start.plusDays(2),3,8);
        done(lecture(equations,"Урок 1","1-сабақ"));done(lecture(equations,"Урок 2","2-сабақ"));done(lecture(spelling,"Урок 3","3-сабақ"));
        lecture(fractions,"Как складывать дроби","Бөлшектерді қалай қосамыз");
        String text=message();
        assertThat(text).contains("📈 Математика: заметный прогресс. Верных ответов было 50%, стало 67%.",
                "💪 Сильные стороны\n• Системы уравнений (Математика) — верно 9 из 10, растёт: раньше было 50%",
                "🔧 Нужно подтянуть\n• Сложение дробей (Математика) — верно 3 из 8\n",
                "• Тесты: 2 (Математика — 2)","• Уроки: 3 (Математика — 2, Русский язык — 1)",
                "тему «Сложение дробей». В Damulab есть урок по этой теме: «Как складывать дроби».");
        assertThat(builder.build(student,WEEK,ZONE,"kk").messageText()).contains("Теңдеулер жүйесі (Математика) — дұрыс жауаптар: 9/10",
                "Пысықтау керек\n• Бөлшектерді қосу","Сабақтар: 3 (Математика — 2, Орыс тілі — 1)","«Бөлшектерді қалай қосамыз»");
    }
    @Test void fewAnswersGiveNoConclusionAndNextWeekIsExcluded() {
        long topic=topic(math,"Проценты","Пайыздар");
        test(math,topic,start.plusDays(1),4,4);
        // Начало следующей недели уже не входит в отчёт, иначе ответов хватило бы для вывода.
        test(math,topic,start.plusWeeks(1),10,10);
        assertThat(message()).contains("ответов пока мало","Тесты: 1").doesNotContain("Сильные стороны","Нужно подтянуть","💡");
    }
    @Test void smallWeekFallsBackToFourWeeksOnlyForPractisedTopics() {
        long practised=topic(math,"Проценты","Пайыздар"),old=topic(math,"Углы","Бұрыштар");
        test(math,practised,start.minusWeeks(2),2,3);test(math,practised,start.plusDays(1),3,3);
        test(math,old,start.minusWeeks(1),0,10);
        // Старше четырёхнедельного окна: на вывод не влияет.
        test(math,practised,start.minusWeeks(4),0,10);
        assertThat(message()).contains("Проценты (Математика) — верно 5 из 6 за 4 недели","Похвалите ребёнка").doesNotContain("Углы");
    }
    @Test void finishedLessonIsNotAdvisedAndDropIsReportedAsFact() {
        long topic=topic(math,"Проценты","Пайыздар");
        test(math,topic,start.minusWeeks(1),9,10);test(math,topic,start.plusDays(1),4,10);
        done(lecture(topic,"Уже пройден","Өтілген"));
        assertThat(message()).contains("верных ответов стало меньше. Было 90%, стало 40%","верно 4 из 10, раньше было 90%").doesNotContain("Уже пройден","В Damulab есть урок");
    }
    @Test void messageKeepsTwoTopicsAndFitsTelegramWhileFullListsAll() {
        String longTitle="Очень длинное название темы ".repeat(8);
        for(int s=0;s<6;s++) {
            long subject=subject("Предмет "+s+" "+"с длинным названием ".repeat(4),"Пән "+s+" "+"ұзақ атауы бар ".repeat(5));
            for(int correct:new int[]{10,2}) {
                long topic=topic(subject,s+longTitle,s+longTitle);
                test(subject,topic,start.minusWeeks(1),5,10);test(subject,topic,start.plusDays(1),correct,10);
                done(lecture(topic,longTitle,longTitle));lecture(topic,longTitle,longTitle);
            }
        }
        var report=builder.bilingual(student,WEEK,ZONE);
        assertThat(report.messageText().length()).isLessThan(4096);
        assertThat(message().split("верно ",-1)).hasSize(5);
        assertThat(builder.build(student,WEEK,ZONE,"ru").fullText().split("верно ",-1)).hasSize(13);
        assertThat(message()).contains("и другие");
    }
}
