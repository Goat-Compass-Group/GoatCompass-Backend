package com.goatcompass.profile.domain.repository;

import com.goatcompass.profile.domain.model.aggregate.CareerTargets;
import java.util.UUID;

public interface CareerTargetsRepository {
    CareerTargets findByUserId(UUID userId);

    void save(CareerTargets targets);
}
