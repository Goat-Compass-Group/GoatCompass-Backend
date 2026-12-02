package com.goatcompass.profile.application.service;

import com.goatcompass.profile.api.ProfileApi;
import com.goatcompass.profile.domain.model.valueobject.SkillAssessment;
import com.goatcompass.profile.domain.repository.CareerTargetsRepository;
import com.goatcompass.profile.domain.repository.SkillProfileRepository;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProfileQueryService implements ProfileApi {
    private final SkillProfileRepository profiles;
    private final CareerTargetsRepository targets;
    private final CareerTargetService careerTargets;

    @Override
    public Map<String, Integer> skillLevels(UUID userId) {
        return profiles.findByUserId(userId).assessments().stream()
                .collect(Collectors.toUnmodifiableMap(SkillAssessment::skillCode, SkillAssessment::level));
    }

    @Override
    public List<String> targetOccupations(UUID userId) {
        return careerTargets.visibleCodes(targets.findByUserId(userId).occupationCodes());
    }
}
