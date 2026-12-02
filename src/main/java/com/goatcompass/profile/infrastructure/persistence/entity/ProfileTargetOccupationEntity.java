package com.goatcompass.profile.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "profile_target_occupation")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProfileTargetOccupationEntity {
    @EmbeddedId
    private Id id;
    @Column(nullable = false)
    private short priority;
    @Column(nullable = false)
    private Instant addedAt;

    public ProfileTargetOccupationEntity(UUID userId, String occupationCode, Instant addedAt) {
        this.id = new Id(userId, occupationCode);
        this.addedAt = addedAt;
    }

    @Embeddable
    @Getter
    @EqualsAndHashCode
    @NoArgsConstructor(access = AccessLevel.PROTECTED)
    @AllArgsConstructor
    public static class Id implements Serializable {
        @Column(name = "user_id", nullable = false)
        private UUID userId;
        @Column(name = "occupation_code", nullable = false, length = 100)
        private String occupationCode;
    }
}
