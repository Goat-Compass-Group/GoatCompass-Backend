package com.goatcompass.profile.infrastructure.persistence.repository.adapter;

import com.goatcompass.profile.domain.model.aggregate.CareerTargets;
import com.goatcompass.profile.domain.repository.CareerTargetsRepository;
import com.goatcompass.profile.infrastructure.persistence.entity.ProfileTargetOccupationEntity;
import com.goatcompass.profile.infrastructure.persistence.repository.ProfileTargetOccupationJpaRepository;
import java.time.Instant;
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
class CareerTargetsRepositoryAdapter implements CareerTargetsRepository {
    private final ProfileTargetOccupationJpaRepository jpa;

    @Override
    public CareerTargets findByUserId(UUID userId) {
        return CareerTargets.of(userId, jpa.findByIdUserIdOrderByPriorityAsc(userId).stream()
                .map(e -> e.getId().getOccupationCode()).toList());
    }

    @Override
    public void save(CareerTargets targets) {
        Map<String, ProfileTargetOccupationEntity> existing = jpa.findByIdUserIdOrderByPriorityAsc(targets.userId())
                .stream().collect(Collectors.toMap(e -> e.getId().getOccupationCode(), Function.identity()));
        Instant now = Instant.now();
        List<ProfileTargetOccupationEntity> keep = new ArrayList<>();
        List<String> codes = targets.occupationCodes();
        for (int i = 0; i < codes.size(); i++) {
            ProfileTargetOccupationEntity entity = existing.remove(codes.get(i));
            if (entity == null) {
                entity = new ProfileTargetOccupationEntity(targets.userId(), codes.get(i), now);
            }
            entity.setPriority((short) (i + 1));
            keep.add(entity);
        }
        jpa.deleteAll(existing.values());
        jpa.saveAll(keep);
    }
}
