package com.goatcompass.taxonomy.domain.repository;

import com.goatcompass.taxonomy.domain.model.enumeration.DiscoveryType;
import com.goatcompass.taxonomy.domain.model.enumeration.Status;
import com.goatcompass.taxonomy.domain.model.valueobject.KnownEntry;
import com.goatcompass.taxonomy.domain.model.valueobject.NewCandidate;
import com.goatcompass.taxonomy.domain.model.valueobject.TaxonomyCode;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TaxonomyDiscoveryRepository {
    List<KnownEntry> known(DiscoveryType type);

    void create(NewCandidate.JobFamily jobFamily);

    void create(NewCandidate.Skill skill);

    void create(NewCandidate.Credential credential);

    void create(NewCandidate.Occupation occupation);

    Optional<Status> statusOf(DiscoveryType type, TaxonomyCode code);

    Optional<TaxonomyCode> primaryJobFamily(TaxonomyCode occupation);

    /** @return false nếu người này đã được ghi nhận gặp mục này từ trước */
    boolean recordSighting(DiscoveryType type, TaxonomyCode code, UUID userId, Instant seenAt);

    long countSightings(DiscoveryType type, TaxonomyCode code);

    /** CANDIDATE → ACTIVE. */
    void publish(DiscoveryType type, TaxonomyCode code);
}
