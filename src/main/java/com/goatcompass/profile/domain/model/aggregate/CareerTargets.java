package com.goatcompass.profile.domain.model.aggregate;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public class CareerTargets {
    public static final int MAX_TARGETS = 3;

    private final UUID userId;
    private List<String> occupationCodes;

    private CareerTargets(UUID userId, List<String> occupationCodes) {
        this.userId = Objects.requireNonNull(userId, "userId");
        this.occupationCodes = normalize(occupationCodes);
    }

    public static CareerTargets of(UUID userId, List<String> occupationCodes) {
        return new CareerTargets(userId, occupationCodes);
    }

    public UUID userId() {
        return userId;
    }

    public List<String> occupationCodes() {
        return occupationCodes;
    }

    public void replace(List<String> codes) {
        occupationCodes = normalize(codes);
    }

    public static List<String> distinct(List<String> codes) {
        return List.copyOf(new LinkedHashSet<>(codes));
    }

    private static List<String> normalize(List<String> codes) {
        List<String> distinct = distinct(Objects.requireNonNull(codes, "occupationCodes"));
        if (distinct.size() > MAX_TARGETS) {
            throw new IllegalArgumentException("Chọn tối đa " + MAX_TARGETS + " nghề mục tiêu");
        }
        if (distinct.stream().anyMatch(c -> c == null || c.isBlank())) {
            throw new IllegalArgumentException("Mã nghề không được để trống");
        }
        return distinct;
    }
}
