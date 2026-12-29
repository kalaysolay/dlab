package kz.damulab.common;

import java.util.Set;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Ученики-тестировщики без личных дневных лимитов: ключ {@code damulab.limits.exempt-student-ids},
 * в нём id из {@code student_profiles}. Расход таких учеников по-прежнему считается,
 * а общие потолки портала на них действуют: счёт от провайдера остаётся ограниченным.
 */
@Component
@ConfigurationProperties(prefix = "damulab.limits")
public class StudentLimitExemptions {

    private Set<Long> exemptStudentIds = Set.of();

    public boolean isExempt(Long studentId) {
        return exemptStudentIds.contains(studentId);
    }

    public Set<Long> getExemptStudentIds() {
        return exemptStudentIds;
    }

    public void setExemptStudentIds(Set<Long> exemptStudentIds) {
        this.exemptStudentIds = Set.copyOf(exemptStudentIds);
    }
}
