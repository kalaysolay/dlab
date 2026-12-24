package kz.damulab.tutor;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Настройки {@code damulab.tutor.*}. При {@code enabled=false} репетитор и подсказка в поиске закрыты
 * и на страницах, и в API, а поиск по урокам продолжает работать. {@code photoEnabled=false}
 * оставляет только текст: ни один снимок не уходит внешнему провайдеру.
 */
@Component
@ConfigurationProperties(prefix = "damulab.tutor")
public class TutorProperties {

    private boolean enabled;
    private boolean photoEnabled = true;
    /** Все платные запросы ученика за день: сообщения репетитору и подсказки в поиске. */
    private int studentDailyRequests = 60;
    private int studentDailyPhotos = 10;
    /** Общий потолок портала за день: защита от неожиданного счёта. */
    private int totalDailyRequests = 1000;
    /** Через сколько дней без новых сообщений разбор удаляется. */
    private int retentionDays = 30;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isPhotoEnabled() {
        return photoEnabled;
    }

    public void setPhotoEnabled(boolean photoEnabled) {
        this.photoEnabled = photoEnabled;
    }

    public int getStudentDailyRequests() {
        return studentDailyRequests;
    }

    public void setStudentDailyRequests(int studentDailyRequests) {
        this.studentDailyRequests = studentDailyRequests;
    }

    public int getStudentDailyPhotos() {
        return studentDailyPhotos;
    }

    public void setStudentDailyPhotos(int studentDailyPhotos) {
        this.studentDailyPhotos = studentDailyPhotos;
    }

    public int getTotalDailyRequests() {
        return totalDailyRequests;
    }

    public void setTotalDailyRequests(int totalDailyRequests) {
        this.totalDailyRequests = totalDailyRequests;
    }

    public int getRetentionDays() {
        return retentionDays;
    }

    public void setRetentionDays(int retentionDays) {
        this.retentionDays = retentionDays;
    }
}
