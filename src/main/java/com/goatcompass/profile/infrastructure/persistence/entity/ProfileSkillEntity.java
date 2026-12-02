package com.goatcompass.profile.infrastructure.persistence.entity;

import com.goatcompass.profile.domain.model.enumeration.AssessmentSource;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
@Table(name = "profile_skill")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProfileSkillEntity {
    @EmbeddedId
    private Id id;
    @Column(nullable = false)
    private short level;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AssessmentSource source;
    @Column(nullable = false)
    private Instant assessedAt;

    public ProfileSkillEntity(UUID userId, String skillCode) {
        this.id = new Id(userId, skillCode);
    }

    @Embeddable
    @Getter
    @EqualsAndHashCode
    @NoArgsConstructor(access = AccessLevel.PROTECTED)
    @AllArgsConstructor
    public static class Id implements Serializable {
        @Column(name = "user_id", nullable = false)
        private UUID userId;
        @Column(name = "skill_code", nullable = false, length = 100)
        private String skillCode;
    }
}
