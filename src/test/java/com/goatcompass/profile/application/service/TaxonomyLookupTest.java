package com.goatcompass.profile.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.goatcompass.taxonomy.api.TaxonomyApi;
import com.goatcompass.taxonomy.api.TaxonomyApi.SkillSummary;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class TaxonomyLookupTest {
    private final TaxonomyApi taxonomy = mock(TaxonomyApi.class);
    private final TaxonomyLookup lookup = new TaxonomyLookup(taxonomy);

    @Test
    void activeSkillResolvesToItself() {
        when(taxonomy.findSkill("seo")).thenReturn(Optional.of(skill("seo", false, null)));
        assertThat(lookup.resolveSkill(" seo ")).contains("seo");
    }

    @Test
    void deprecatedSkillFollowsItsReplacement() {
        when(taxonomy.findSkill("universal-analytics")).thenReturn(Optional.of(skill("universal-analytics", true, "ga4")));
        when(taxonomy.findSkill("ga4")).thenReturn(Optional.of(skill("ga4", false, null)));
        assertThat(lookup.resolveSkill("universal-analytics")).contains("ga4");
    }

    @Test
    void unknownOrDeadEndOrCyclicSkillsAreRejected() {
        when(taxonomy.findSkill("khong-co")).thenReturn(Optional.empty());
        when(taxonomy.findSkill("old")).thenReturn(Optional.of(skill("old", true, null)));
        when(taxonomy.findSkill("a")).thenReturn(Optional.of(skill("a", true, "b")));
        when(taxonomy.findSkill("b")).thenReturn(Optional.of(skill("b", true, "a")));

        assertThat(lookup.resolveSkill("khong-co")).isEmpty();
        assertThat(lookup.resolveSkill("old")).isEmpty();
        assertThat(lookup.resolveSkill("a")).isEmpty();
        assertThat(lookup.resolveSkill("")).isEmpty();
    }

    private static SkillSummary skill(String code, boolean deprecated, String replacedBy) {
        return new SkillSummary(code, code, code, "TECHNICAL", "QUICK", 4, true, deprecated, replacedBy, false);
    }
}
