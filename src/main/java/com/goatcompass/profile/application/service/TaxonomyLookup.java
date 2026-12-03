package com.goatcompass.profile.application.service;

import com.goatcompass.taxonomy.api.TaxonomyApi;
import com.goatcompass.taxonomy.api.TaxonomyApi.JobFamilySummary;
import com.goatcompass.taxonomy.api.TaxonomyApi.SkillSummary;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class TaxonomyLookup {
    private static final int MAX_REPLACEMENT_HOPS = 5;

    private final TaxonomyApi taxonomy;

    Optional<String> resolveSkill(String code) {
        String current = code == null ? null : code.trim();
        for (int hop = 0; hop <= MAX_REPLACEMENT_HOPS && current != null && !current.isEmpty(); hop++) {
            Optional<SkillSummary> skill = taxonomy.findSkill(current);
            if (skill.isEmpty()) {
                return Optional.empty();
            }
            if (!skill.get().deprecated()) {
                return Optional.of(skill.get().code());
            }
            current = skill.get().replacedBy();
        }
        return Optional.empty();
    }

    Set<String> visibleJobFamilies() {
        return taxonomy.listJobFamilies().stream().filter(JobFamilySummary::visible).map(JobFamilySummary::code)
                .collect(Collectors.toUnmodifiableSet());
    }

    boolean isVisibleOccupation(String code, Set<String> visibleJobFamilies) {
        return taxonomy.findOccupation(code)
                .filter(o -> !o.candidate())
                .filter(o -> visibleJobFamilies.contains(o.primaryJobFamily()))
                .isPresent();
    }
}
