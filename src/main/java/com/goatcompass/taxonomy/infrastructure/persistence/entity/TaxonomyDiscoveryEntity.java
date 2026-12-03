package com.goatcompass.taxonomy.infrastructure.persistence.entity;

import com.goatcompass.taxonomy.domain.model.enumeration.DiscoveryType;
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

@Entity
@Table(name = "taxonomy_discovery")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TaxonomyDiscoveryEntity {
    @EmbeddedId
    private Id id;
    @Column(nullable = false)
    private Instant seenAt;

    public TaxonomyDiscoveryEntity(DiscoveryType entityType, String code, UUID userId, Instant seenAt) {
        this.id = new Id(entityType, code, userId);
        this.seenAt = seenAt;
    }

    @Embeddable
    @Getter
    @EqualsAndHashCode
    @NoArgsConstructor(access = AccessLevel.PROTECTED)
    @AllArgsConstructor
    public static class Id implements Serializable {
        @Enumerated(EnumType.STRING)
        @Column(name = "entity_type", nullable = false, length = 20)
        private DiscoveryType entityType;
        @Column(name = "code", nullable = false, length = CodedEntity.CODE_LENGTH)
        private String code;
        @Column(name = "user_id", nullable = false)
        private UUID userId;
    }
}
