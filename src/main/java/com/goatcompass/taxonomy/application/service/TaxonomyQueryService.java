package com.goatcompass.taxonomy.application.service;

import com.goatcompass.taxonomy.api.TaxonomyApi;
import com.goatcompass.taxonomy.domain.model.enumeration.Importance;
import com.goatcompass.taxonomy.domain.model.aggregate.JobFamily;
import com.goatcompass.taxonomy.domain.model.aggregate.Occupation;
import com.goatcompass.taxonomy.domain.model.aggregate.Skill;
import com.goatcompass.taxonomy.domain.model.enumeration.Status;
import com.goatcompass.taxonomy.domain.model.valueobject.TaxonomyCode;
import com.goatcompass.taxonomy.domain.repository.CredentialRepository;
import com.goatcompass.taxonomy.domain.repository.JobFamilyRepository;
import com.goatcompass.taxonomy.domain.repository.OccupationRepository;
import com.goatcompass.taxonomy.domain.repository.SkillRepository;
import com.goatcompass.taxonomy.domain.service.AliasNormalizer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TaxonomyQueryService implements TaxonomyApi {
    private static final int MAX_REPLACEMENT_HOPS = 5;

    private final SkillRepository skills;
    private final OccupationRepository occupations;
    private final JobFamilyRepository jobFamilies;
    private final CredentialRepository credentials;

    @Override
    public Optional<SkillSummary> findSkill(String code) {
        if (!TaxonomyCode.isValid(code)) {
            return Optional.empty();
        }
        return skills.findByCode(TaxonomyCode.of(code)).map(TaxonomyQueryService::toSummary);
    }

    @Override
    public List<SkillSummary> resolveSkills(String text) {
        String normalized = AliasNormalizer.normalize(text);
        if (normalized.isEmpty()) {
            return List.of();
        }
        return skills.findByNormalizedAlias(normalized).stream().map(TaxonomyQueryService::toSummary).toList();
    }

    @Override
    public Optional<OccupationProfile> findOccupation(String code) {
        if (!TaxonomyCode.isValid(code)) {
            return Optional.empty();
        }
        return occupations.findByCode(TaxonomyCode.of(code)).map(TaxonomyQueryService::toProfile);
    }

    @Override
    public List<JobFamilySummary> listJobFamilies() {
        return jobFamilies.findAll().stream().map(TaxonomyQueryService::toSummary).toList();
    }

    @Override
    public String normalize(String text) {
        return AliasNormalizer.normalize(text);
    }

    @Override
    public List<Term> skillTerms() {
        List<Skill> all = skills.findAll();
        Map<String, Skill> byCode = all.stream().collect(Collectors.toMap(s -> s.getCode().value(), s -> s));
        List<Term> terms = new ArrayList<>();
        for (Skill skill : all) {
            String target = activeCode(skill, byCode);
            if (target != null) {
                skill.getAliases().forEach(a -> terms.add(new Term(a.normalized(), target)));
            }
        }
        return terms;
    }

    /** Alias của nghề dùng được để so: thuộc lĩnh vực đang hiện, hoặc nghề chưa kiểm duyệt. */
    @Override
    public List<Term> occupationTerms() {
        return analyzableOccupations().stream()
                .flatMap(o -> o.getAliases().stream().map(a -> new Term(a.normalized(), o.getCode().value())))
                .toList();
    }

    @Override
    public List<CredentialSummary> findCredentials(Collection<String> codes) {
        Set<String> wanted = Set.copyOf(codes);
        return credentials.findAll().stream().filter(c -> wanted.contains(c.code().value()))
                .map(c -> new CredentialSummary(c.code().value(), c.nameVi(), c.nameEn(), c.kind().name(),
                        c.status() == Status.CANDIDATE))
                .toList();
    }

    @Override
    public CatalogDigest catalogDigest() {
        return new CatalogDigest(
                jobFamilies.findAll().stream().filter(f -> f.isVisible() || f.status() == Status.CANDIDATE)
                        .map(f -> new DigestEntry(f.code().value(), f.nameVi(), f.nameEn())).toList(),
                analyzableOccupations().stream()
                        .map(o -> new DigestEntry(o.getCode().value(), o.getNameVi(), o.getNameEn())).toList(),
                skills.findAll().stream().filter(s -> s.getStatus() != Status.DEPRECATED)
                        .map(s -> new DigestEntry(s.getCode().value(), s.getNameVi(), s.getNameEn())).toList(),
                credentials.findAll().stream().filter(c -> c.status() != Status.DEPRECATED)
                        .map(c -> new DigestEntry(c.code().value(), c.nameVi(), c.nameEn())).toList());
    }

    private List<Occupation> analyzableOccupations() {
        Set<TaxonomyCode> visible = jobFamilies.findAll().stream().filter(JobFamily::isVisible).map(JobFamily::code)
                .collect(Collectors.toSet());
        return occupations.findAll().stream()
                .filter(o -> o.getStatus() != Status.DEPRECATED)
                .filter(o -> o.getStatus() == Status.CANDIDATE || visible.contains(o.primaryJobFamily()))
                .toList();
    }

    @Override
    public List<SkillSummary> findSkills(Collection<String> codes) {
        Set<String> wanted = Set.copyOf(codes);
        return skills.findAll().stream().filter(s -> wanted.contains(s.getCode().value()))
                .map(TaxonomyQueryService::toSummary).toList();
    }

    private static String activeCode(Skill skill, Map<String, Skill> byCode) {
        Skill current = skill;
        for (int hop = 0; hop <= MAX_REPLACEMENT_HOPS && current != null; hop++) {
            if (current.getStatus() != Status.DEPRECATED) {
                return current.getCode().value();
            }
            current = current.getReplacedBy() == null ? null : byCode.get(current.getReplacedBy().value());
        }
        return null;
    }

    private static SkillSummary toSummary(Skill s) {
        return new SkillSummary(
                s.getCode().value(), s.getNameVi(), s.getNameEn(), s.getKind().name(),
                s.getAcquisition().name(), s.getWeeksToWorking(), s.fitsRoadmap(),
                s.getStatus() == Status.DEPRECATED, s.getReplacedBy() == null ? null : s.getReplacedBy().value(),
                s.getStatus() == Status.CANDIDATE
        );
    }

    private static OccupationProfile toProfile(Occupation o) {
        return new OccupationProfile(
                o.getCode().value(), o.getNameVi(), o.getNameEn(), o.primaryJobFamily().value(),
                o.isRegulated(),
                o.getSkills().stream()
                        .map(r -> new OccupationProfile.RequiredSkill(
                                r.skill().value(), r.importance() == Importance.ESSENTIAL, r.level().value()))
                        .toList(),
                o.getCredentials().stream()
                        .map(c -> new OccupationProfile.RequiredCredential(
                                c.credential().value(), c.requirement().name(), c.noteVi()))
                        .toList(),
                o.getStatus() == Status.CANDIDATE
        );
    }

    private static JobFamilySummary toSummary(JobFamily f) {
        return new JobFamilySummary(f.code().value(), f.nameVi(), f.nameEn(), f.isVisible());
    }
}