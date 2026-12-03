package com.goatcompass.taxonomy.infrastructure.persistence.repository;

import com.goatcompass.taxonomy.domain.model.enumeration.DiscoveryType;
import com.goatcompass.taxonomy.infrastructure.persistence.entity.TaxonomyDiscoveryEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TaxonomyDiscoveryJpaRepository extends JpaRepository<TaxonomyDiscoveryEntity, TaxonomyDiscoveryEntity.Id> {
    long countByIdEntityTypeAndIdCode(DiscoveryType entityType, String code);
}
