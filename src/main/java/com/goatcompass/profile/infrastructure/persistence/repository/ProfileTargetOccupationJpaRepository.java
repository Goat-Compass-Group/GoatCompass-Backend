package com.goatcompass.profile.infrastructure.persistence.repository;

import com.goatcompass.profile.infrastructure.persistence.entity.ProfileTargetOccupationEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProfileTargetOccupationJpaRepository
        extends JpaRepository<ProfileTargetOccupationEntity, ProfileTargetOccupationEntity.Id> {
    List<ProfileTargetOccupationEntity> findByIdUserIdOrderByPriorityAsc(UUID userId);
}
