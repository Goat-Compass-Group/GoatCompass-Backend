package com.goatcompass.profile.application.query;

import com.goatcompass.profile.domain.model.valueobject.SkillAssessment;
import java.time.Instant;
import java.util.List;

public final class ProfileViews {
    private ProfileViews() {
    }

    public record SkillAssessmentView(String skillCode, int level, String source, Instant assessedAt) {

        public static SkillAssessmentView of(SkillAssessment assessment) {
            return new SkillAssessmentView(assessment.skillCode(), assessment.level(), assessment.source().name(),
                    assessment.assessedAt());
        }
    }

    public record SkillMergeView(List<SkillAssessmentView> skills, List<String> skipped) {
    }

    public record CareerTargetsView(List<String> occupationCodes) {
    }
}
