package com.goatcompass.profile.api;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface ProfileApi {
    Map<String, Integer> skillLevels(UUID userId);

    List<String> targetOccupations(UUID userId);
}
