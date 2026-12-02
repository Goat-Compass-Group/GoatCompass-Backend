package com.goatcompass.profile.domain.model.valueobject;

import com.goatcompass.profile.domain.model.enumeration.AssessmentSource;
import java.time.Instant;
import java.util.Objects;

public record SkillAssessment(String skillCode, int level, AssessmentSource source, Instant assessedAt) {
    public static final int MIN_LEVEL = 0;
    public static final int MAX_LEVEL = 4;

    public SkillAssessment {
        if (skillCode == null || skillCode.isBlank()) {
            throw new IllegalArgumentException("Mã kỹ năng không được để trống");
        }
        if (!isValidLevel(level)) {
            throw new IllegalArgumentException("Mức kỹ năng phải từ " + MIN_LEVEL + " đến " + MAX_LEVEL);
        }
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(assessedAt, "assessedAt");
    }

    public static boolean isValidLevel(int level) {
        return level >= MIN_LEVEL && level <= MAX_LEVEL;
    }

    public boolean isNewerThan(SkillAssessment other) {
        return assessedAt.isAfter(other.assessedAt);
    }
}
