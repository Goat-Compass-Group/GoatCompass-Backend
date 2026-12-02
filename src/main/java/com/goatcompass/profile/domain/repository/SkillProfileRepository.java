package com.goatcompass.profile.domain.repository;

import com.goatcompass.profile.domain.model.aggregate.SkillProfile;
import java.util.UUID;

public interface SkillProfileRepository {
    SkillProfile findByUserId(UUID userId);

    void save(SkillProfile profile);
}
