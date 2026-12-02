package com.goatcompass.profile.infrastructure.persistence.repository;

import com.goatcompass.profile.infrastructure.persistence.entity.ProfileSkillEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProfileSkillJpaRepository extends JpaRepository<ProfileSkillEntity, ProfileSkillEntity.Id> {
    List<ProfileSkillEntity> findByIdUserIdOrderByAssessedAtDesc(UUID userId);
}
