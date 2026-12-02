package com.goatcompass.profile.infrastructure.persistence.repository.adapter;

import com.goatcompass.profile.domain.model.aggregate.SkillProfile;
import com.goatcompass.profile.domain.model.valueobject.SkillAssessment;
import com.goatcompass.profile.domain.repository.SkillProfileRepository;
import com.goatcompass.profile.infrastructure.persistence.entity.ProfileSkillEntity;
import com.goatcompass.profile.infrastructure.persistence.mapper.ProfileSkillEntityMapper;
import com.goatcompass.profile.infrastructure.persistence.repository.ProfileSkillJpaRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
class SkillProfileRepositoryAdapter implements SkillProfileRepository {
    private final ProfileSkillJpaRepository jpa;
    private final ProfileSkillEntityMapper mapper;

    @Override
    public SkillProfile findByUserId(UUID userId) {
        return SkillProfile.of(userId,
                jpa.findByIdUserIdOrderByAssessedAtDesc(userId).stream().map(mapper::toDomain).toList());
    }

    @Override
    public void save(SkillProfile profile) {
        Map<String, ProfileSkillEntity> existing = jpa.findByIdUserIdOrderByAssessedAtDesc(profile.userId()).stream()
                .collect(Collectors.toMap(e -> e.getId().getSkillCode(), Function.identity()));
        List<ProfileSkillEntity> keep = new ArrayList<>();
        for (SkillAssessment assessment : profile.assessments()) {
            ProfileSkillEntity entity = existing.remove(assessment.skillCode());
            if (entity == null) {
                entity = new ProfileSkillEntity(profile.userId(), assessment.skillCode());
            }
            mapper.updateEntity(assessment, entity);
            keep.add(entity);
        }
        jpa.deleteAll(existing.values());
        jpa.saveAll(keep);
    }
}
