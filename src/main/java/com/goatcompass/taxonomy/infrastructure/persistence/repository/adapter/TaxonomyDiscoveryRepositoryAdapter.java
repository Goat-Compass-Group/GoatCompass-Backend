package com.goatcompass.taxonomy.infrastructure.persistence.repository.adapter;

import com.goatcompass.taxonomy.domain.model.enumeration.DiscoveryType;
import com.goatcompass.taxonomy.domain.model.enumeration.Origin;
import com.goatcompass.taxonomy.domain.model.enumeration.Status;
import com.goatcompass.taxonomy.domain.model.valueobject.Alias;
import com.goatcompass.taxonomy.domain.model.valueobject.KnownEntry;
import com.goatcompass.taxonomy.domain.model.valueobject.NewCandidate;
import com.goatcompass.taxonomy.domain.model.valueobject.TaxonomyCode;
import com.goatcompass.taxonomy.domain.repository.TaxonomyDiscoveryRepository;
import com.goatcompass.taxonomy.domain.service.AliasNormalizer;
import com.goatcompass.taxonomy.infrastructure.persistence.entity.CodedEntity;
import com.goatcompass.taxonomy.infrastructure.persistence.entity.CredentialEntity;
import com.goatcompass.taxonomy.infrastructure.persistence.entity.JobFamilyEntity;
import com.goatcompass.taxonomy.infrastructure.persistence.entity.OccupationEntity;
import com.goatcompass.taxonomy.infrastructure.persistence.entity.OccupationJobFamilyEntity;
import com.goatcompass.taxonomy.infrastructure.persistence.entity.OccupationSkillEntity;
import com.goatcompass.taxonomy.infrastructure.persistence.entity.SkillEntity;
import com.goatcompass.taxonomy.infrastructure.persistence.entity.TaxonomyDiscoveryEntity;
import com.goatcompass.taxonomy.infrastructure.persistence.entity.embeddable.AliasEmbeddable;
import com.goatcompass.taxonomy.infrastructure.persistence.repository.CredentialJpaRepository;
import com.goatcompass.taxonomy.infrastructure.persistence.repository.JobFamilyJpaRepository;
import com.goatcompass.taxonomy.infrastructure.persistence.repository.OccupationJpaRepository;
import com.goatcompass.taxonomy.infrastructure.persistence.repository.SkillJpaRepository;
import com.goatcompass.taxonomy.infrastructure.persistence.repository.TaxonomyDiscoveryJpaRepository;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
class TaxonomyDiscoveryRepositoryAdapter implements TaxonomyDiscoveryRepository {
    /** Lĩnh vực tự thêm xếp sau mọi lĩnh vực đã kiểm duyệt. */
    private static final int DISCOVERED_SORT_ORDER = 1000;

    private final JobFamilyJpaRepository jobFamilies;
    private final SkillJpaRepository skills;
    private final CredentialJpaRepository credentials;
    private final OccupationJpaRepository occupations;
    private final TaxonomyDiscoveryJpaRepository discoveries;

    @Override
    public List<KnownEntry> known(DiscoveryType type) {
        return switch (type) {
            case JOB_FAMILY -> jobFamilies.findAll().stream()
                    .map(e -> entry(e, e.getStatus(), null, List.of())).toList();
            case SKILL -> skills.findAll().stream()
                    .map(e -> entry(e, e.getStatus(), e.getReplacedBy(), e.getAliases())).toList();
            case CREDENTIAL -> credentials.findAll().stream()
                    .map(e -> entry(e, e.getStatus(), e.getReplacedBy(), List.of())).toList();
            case OCCUPATION -> occupations.findAll().stream()
                    .map(e -> entry(e, e.getStatus(), e.getReplacedBy(), e.getAliases())).toList();
        };
    }

    @Override
    public void create(NewCandidate.JobFamily f) {
        JobFamilyEntity e = new JobFamilyEntity(f.code().value(), f.nameVi(), f.nameEn());
        e.setStatus(Status.CANDIDATE);
        e.setSortOrder(DISCOVERED_SORT_ORDER);
        e.setOrigin(Origin.DISCOVERED);
        jobFamilies.save(e);
    }

    @Override
    public void create(NewCandidate.Skill s) {
        SkillEntity e = new SkillEntity(s.code().value(), s.nameVi(), s.nameEn(), s.kind(), s.acquisition());
        e.setWeeksToWorking(s.weeksToWorking() == null ? null : s.weeksToWorking().shortValue());
        e.updateStatus(Status.CANDIDATE, null);
        e.setOrigin(Origin.DISCOVERED);
        s.aliases().forEach(a -> e.getAliases().add(embeddable(a)));
        skills.save(e);
    }

    @Override
    public void create(NewCandidate.Credential c) {
        CredentialEntity e = new CredentialEntity(c.code().value(), c.nameVi(), c.nameEn(), c.kind());
        e.updateStatus(Status.CANDIDATE, null);
        e.setOrigin(Origin.DISCOVERED);
        credentials.save(e);
    }

    @Override
    public void create(NewCandidate.Occupation o) {
        JobFamilyEntity family = jobFamilies.findAll().stream()
                .filter(f -> f.getCode().equals(o.jobFamily().value())).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Không có lĩnh vực " + o.jobFamily()));
        OccupationEntity e = new OccupationEntity(o.code().value(), o.nameVi(), o.nameEn());
        e.updateStatus(Status.CANDIDATE, null);
        e.setOrigin(Origin.DISCOVERED);
        o.aliases().forEach(a -> e.getAliases().add(embeddable(a)));
        OccupationEntity saved = occupations.save(e);
        saved.getJobFamilies().add(new OccupationJobFamilyEntity(saved, family, true));
        for (NewCandidate.SkillLink link : o.skills()) {
            skills.findByCode(link.skill().value()).ifPresent(skill -> saved.getSkills().add(
                    new OccupationSkillEntity(saved, skill, link.importance(), (short) link.level().value())));
        }
    }

    @Override
    public Optional<Status> statusOf(DiscoveryType type, TaxonomyCode code) {
        return switch (type) {
            case JOB_FAMILY -> jobFamilies.findAll().stream().filter(f -> f.getCode().equals(code.value()))
                    .findFirst().map(JobFamilyEntity::getStatus);
            case SKILL -> skills.findByCode(code.value()).map(SkillEntity::getStatus);
            case CREDENTIAL -> credentials.findByCode(code.value()).map(CredentialEntity::getStatus);
            case OCCUPATION -> occupations.findByCode(code.value()).map(OccupationEntity::getStatus);
        };
    }

    @Override
    public Optional<TaxonomyCode> primaryJobFamily(TaxonomyCode occupation) {
        return occupations.findByCode(occupation.value()).flatMap(o -> o.getJobFamilies().stream()
                .filter(OccupationJobFamilyEntity::isPrimaryFamily).findFirst()
                .map(f -> TaxonomyCode.of(f.getJobFamily().getCode())));
    }

    @Override
    public boolean recordSighting(DiscoveryType type, TaxonomyCode code, UUID userId, Instant seenAt) {
        TaxonomyDiscoveryEntity.Id id = new TaxonomyDiscoveryEntity.Id(type, code.value(), userId);
        if (discoveries.existsById(id)) {
            return false;
        }
        discoveries.save(new TaxonomyDiscoveryEntity(type, code.value(), userId, seenAt));
        return true;
    }

    @Override
    public long countSightings(DiscoveryType type, TaxonomyCode code) {
        return discoveries.countByIdEntityTypeAndIdCode(type, code.value());
    }

    @Override
    public void publish(DiscoveryType type, TaxonomyCode code) {
        switch (type) {
            case JOB_FAMILY -> jobFamilies.findAll().stream()
                    .filter(f -> f.getCode().equals(code.value()) && f.getStatus() == Status.CANDIDATE)
                    .forEach(f -> f.setStatus(Status.ACTIVE));
            case SKILL -> skills.findByCode(code.value()).filter(s -> s.getStatus() == Status.CANDIDATE)
                    .ifPresent(s -> s.updateStatus(Status.ACTIVE, null));
            case CREDENTIAL -> credentials.findByCode(code.value()).filter(c -> c.getStatus() == Status.CANDIDATE)
                    .ifPresent(c -> c.updateStatus(Status.ACTIVE, null));
            case OCCUPATION -> occupations.findByCode(code.value()).filter(o -> o.getStatus() == Status.CANDIDATE)
                    .ifPresent(o -> o.updateStatus(Status.ACTIVE, null));
        }
    }

    private static KnownEntry entry(CodedEntity e, Status status, CodedEntity replacedBy, List<AliasEmbeddable> aliases) {
        Set<String> names = new HashSet<>();
        Stream.of(e.getNameVi(), e.getNameEn()).map(AliasNormalizer::normalize).forEach(names::add);
        aliases.forEach(a -> names.add(a.getNormalized()));
        names.remove("");
        return new KnownEntry(TaxonomyCode.of(e.getCode()), status,
                replacedBy == null ? null : TaxonomyCode.of(replacedBy.getCode()), names);
    }

    private static AliasEmbeddable embeddable(Alias a) {
        return new AliasEmbeddable(a.text(), a.normalized(), a.lang());
    }
}
