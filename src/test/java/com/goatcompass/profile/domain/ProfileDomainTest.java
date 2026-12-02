package com.goatcompass.profile.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goatcompass.profile.domain.model.aggregate.CareerTargets;
import com.goatcompass.profile.domain.model.aggregate.SkillProfile;
import com.goatcompass.profile.domain.model.enumeration.AssessmentSource;
import com.goatcompass.profile.domain.model.valueobject.SkillAssessment;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProfileDomainTest {
    private static final UUID USER = UUID.randomUUID();
    private static final Instant T1 = Instant.parse("2026-12-01T08:00:00Z");
    private static final Instant T2 = Instant.parse("2026-12-02T08:00:00Z");

    @Test
    void mergeKeepsTheNewerAssessment() {
        SkillProfile profile = SkillProfile.of(USER, List.of(
                new SkillAssessment("seo", 3, AssessmentSource.SELF, T2),
                new SkillAssessment("meta-ads", 1, AssessmentSource.SELF, T1)));

        assertThat(profile.merge(new SkillAssessment("seo", 2, AssessmentSource.SELF, T1))).isFalse();
        assertThat(profile.merge(new SkillAssessment("meta-ads", 2, AssessmentSource.SELF, T2))).isTrue();
        assertThat(profile.merge(new SkillAssessment("google-analytics", 0, AssessmentSource.SELF, T1))).isTrue();

        assertThat(profile.find("seo")).map(SkillAssessment::level).contains(3);
        assertThat(profile.find("meta-ads")).map(SkillAssessment::level).contains(2);
        assertThat(profile.find("google-analytics")).map(SkillAssessment::level).contains(0);
    }

    @Test
    void sameTimestampKeepsWhatIsAlreadyStored() {
        SkillProfile profile = SkillProfile.of(USER, List.of(new SkillAssessment("seo", 3, AssessmentSource.SELF, T1)));
        assertThat(profile.merge(new SkillAssessment("seo", 1, AssessmentSource.SELF, T1))).isFalse();
        assertThat(profile.find("seo")).map(SkillAssessment::level).contains(3);
    }

    @Test
    void levelMustBeBetweenZeroAndFour() {
        assertThatThrownBy(() -> new SkillAssessment("seo", 5, AssessmentSource.SELF, T1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SkillAssessment("seo", -1, AssessmentSource.SELF, T1))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void careerTargetsAreDistinctOrderedAndAtMostThree() {
        CareerTargets targets = CareerTargets.of(USER, List.of());
        targets.replace(List.of("seo-specialist", "brand-executive", "seo-specialist"));
        assertThat(targets.occupationCodes()).containsExactly("seo-specialist", "brand-executive");

        assertThatThrownBy(() -> targets.replace(List.of("a", "b", "c", "d")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(targets.occupationCodes()).containsExactly("seo-specialist", "brand-executive");
    }
}
