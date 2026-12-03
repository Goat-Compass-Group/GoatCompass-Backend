package com.goatcompass.taxonomy.application.service;

import com.goatcompass.taxonomy.api.TaxonomyDiscoveryApi;
import com.goatcompass.taxonomy.domain.model.enumeration.Acquisition;
import com.goatcompass.taxonomy.domain.model.enumeration.CredentialKind;
import com.goatcompass.taxonomy.domain.model.enumeration.DiscoveryType;
import com.goatcompass.taxonomy.domain.model.enumeration.Importance;
import com.goatcompass.taxonomy.domain.model.enumeration.SkillKind;
import com.goatcompass.taxonomy.domain.model.enumeration.Status;
import com.goatcompass.taxonomy.domain.model.aggregate.Skill;
import com.goatcompass.taxonomy.domain.model.valueobject.Alias;
import com.goatcompass.taxonomy.domain.model.valueobject.KnownEntry;
import com.goatcompass.taxonomy.domain.model.valueobject.NewCandidate;
import com.goatcompass.taxonomy.domain.model.valueobject.ProficiencyLevel;
import com.goatcompass.taxonomy.domain.model.valueobject.TaxonomyCode;
import com.goatcompass.taxonomy.domain.repository.TaxonomyDiscoveryRepository;
import com.goatcompass.taxonomy.domain.service.AliasNormalizer;
import com.goatcompass.taxonomy.domain.service.CandidateCodes;
import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class TaxonomyDiscoveryService implements TaxonomyDiscoveryApi {
    static final int MAX_NAME_LENGTH = 200;
    private static final int MAX_REPLACEMENT_HOPS = 5;

    private final TaxonomyDiscoveryRepository repository;
    private final Clock clock = Clock.systemUTC();

    @Override
    @Transactional
    public synchronized String discoverJobFamily(String nameVi, String nameEn) {
        Names names = Names.of(nameVi, nameEn);
        List<KnownEntry> known = repository.known(DiscoveryType.JOB_FAMILY);
        return find(known, names.normalized()).orElseGet(() -> {
            TaxonomyCode code = newCode(names, "job-family", known);
            repository.create(new NewCandidate.JobFamily(code, names.vi(), names.en()));
            log.info("Thêm lĩnh vực chưa kiểm duyệt từ JD: {}", code);
            return code;
        }).value();
    }

    @Override
    @Transactional
    public synchronized String discoverSkill(NewSkill skill) {
        Names names = Names.of(skill.nameVi(), skill.nameEn());
        List<KnownEntry> known = repository.known(DiscoveryType.SKILL);
        return find(known, names.normalized()).orElseGet(() -> {
            TaxonomyCode code = newCode(names, "skill", known);
            Integer weeks = skill.weeksToWorking() == null || skill.weeksToWorking() < 1 ? null : skill.weeksToWorking();
            boolean quick = weeks != null && weeks <= Skill.ROADMAP_WEEKS;
            repository.create(new NewCandidate.Skill(code, names.vi(), names.en(),
                    parse(SkillKind.class, skill.kind(), SkillKind.TECHNICAL),
                    quick ? Acquisition.QUICK : Acquisition.EXTENDED, quick ? weeks : null, names.aliases()));
            log.info("Thêm kỹ năng chưa kiểm duyệt từ JD: {}", code);
            return code;
        }).value();
    }

    @Override
    @Transactional
    public synchronized String discoverCredential(NewCredential credential) {
        Names names = Names.of(credential.nameVi(), credential.nameEn());
        List<KnownEntry> known = repository.known(DiscoveryType.CREDENTIAL);
        return find(known, names.normalized()).orElseGet(() -> {
            TaxonomyCode code = newCode(names, "credential", known);
            repository.create(new NewCandidate.Credential(code, names.vi(), names.en(),
                    parse(CredentialKind.class, credential.kind(), CredentialKind.CERTIFICATE)));
            log.info("Thêm chứng chỉ chưa kiểm duyệt từ JD: {}", code);
            return code;
        }).value();
    }

    @Override
    @Transactional
    public synchronized String discoverOccupation(NewOccupation occupation) {
        Names names = Names.of(occupation.nameVi(), occupation.nameEn()).withTitle(occupation.titleInJd());
        List<KnownEntry> known = repository.known(DiscoveryType.OCCUPATION);
        return find(known, names.normalized()).orElseGet(() -> {
            TaxonomyCode family = TaxonomyCode.of(occupation.jobFamilyCode());
            if (repository.statusOf(DiscoveryType.JOB_FAMILY, family).isEmpty()) {
                throw new IllegalArgumentException("Không có lĩnh vực " + family);
            }
            Map<String, NewCandidate.SkillLink> links = new LinkedHashMap<>();
            for (SkillLink link : occupation.skills()) {
                if (TaxonomyCode.isValid(link.skillCode())
                        && repository.statusOf(DiscoveryType.SKILL, TaxonomyCode.of(link.skillCode())).isPresent()) {
                    links.putIfAbsent(link.skillCode(), new NewCandidate.SkillLink(TaxonomyCode.of(link.skillCode()),
                            link.essential() ? Importance.ESSENTIAL : Importance.OPTIONAL,
                            ProficiencyLevel.of(Math.clamp(link.level(), 1, 4))));
                }
            }
            TaxonomyCode code = newCode(names, "occupation", known);
            repository.create(new NewCandidate.Occupation(code, names.vi(), names.en(), family, names.aliases(),
                    List.copyOf(links.values())));
            log.info("Thêm nghề chưa kiểm duyệt từ JD: {} (lĩnh vực {})", code, family);
            return code;
        }).value();
    }

    @Override
    @Transactional
    public synchronized void recordSightings(UUID userId, Sightings sightings) {
        sight(userId, DiscoveryType.JOB_FAMILY, sightings.jobFamilies());
        sight(userId, DiscoveryType.SKILL, sightings.skills());
        sight(userId, DiscoveryType.CREDENTIAL, sightings.credentials());
        sight(userId, DiscoveryType.OCCUPATION, sightings.occupations());
    }

    private void sight(UUID userId, DiscoveryType type, List<String> codes) {
        codes.stream().filter(TaxonomyCode::isValid).distinct().map(TaxonomyCode::of).forEach(code -> {
            boolean candidate = repository.statusOf(type, code).filter(s -> s == Status.CANDIDATE).isPresent();
            if (!candidate || !repository.recordSighting(type, code, userId, clock.instant())) {
                return;
            }
            if (repository.countSightings(type, code) >= PUBLISH_THRESHOLD) {
                publish(type, code);
            }
        });
    }

    private void publish(DiscoveryType type, TaxonomyCode code) {
        repository.publish(type, code);
        log.info("Công khai mục tự thêm từ JD sau {} người dùng: {} {}", PUBLISH_THRESHOLD, type, code);
        if (type == DiscoveryType.OCCUPATION) {
            // Nghề đã công khai thì lĩnh vực mới của nó cũng phải công khai, nếu không nghề vẫn bị ẩn
            repository.primaryJobFamily(code)
                    .filter(f -> repository.statusOf(DiscoveryType.JOB_FAMILY, f).orElse(null) == Status.CANDIDATE)
                    .ifPresent(f -> repository.publish(DiscoveryType.JOB_FAMILY, f));
        }
    }

    /** Mục có sẵn trùng tên; đã ngừng dùng thì đi theo mã thay thế. Ưu tiên mục còn dùng. */
    private static Optional<TaxonomyCode> find(List<KnownEntry> known, Set<String> names) {
        Map<String, KnownEntry> byCode = known.stream()
                .collect(Collectors.toMap(e -> e.code().value(), Function.identity(), (a, b) -> a));
        List<KnownEntry> matches = known.stream().filter(e -> e.names().stream().anyMatch(names::contains)).toList();
        return Stream.concat(matches.stream().filter(e -> e.status() != Status.DEPRECATED),
                        matches.stream().filter(e -> e.status() == Status.DEPRECATED))
                .map(e -> active(e, byCode))
                .flatMap(Optional::stream)
                .findFirst();
    }

    private static Optional<TaxonomyCode> active(KnownEntry entry, Map<String, KnownEntry> byCode) {
        KnownEntry current = entry;
        for (int hop = 0; hop <= MAX_REPLACEMENT_HOPS && current != null; hop++) {
            if (current.status() != Status.DEPRECATED) {
                return Optional.of(current.code());
            }
            current = current.replacedBy() == null ? null : byCode.get(current.replacedBy().value());
        }
        return Optional.empty();
    }

    private static TaxonomyCode newCode(Names names, String fallback, List<KnownEntry> known) {
        Set<String> taken = known.stream().map(e -> e.code().value()).collect(Collectors.toSet());
        return CandidateCodes.unique(names.en(), fallback, taken);
    }

    private static <E extends Enum<E>> E parse(Class<E> type, String value, E fallback) {
        try {
            return value == null ? fallback : Enum.valueOf(type, value.strip().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }

    /** Tên đã làm sạch; thiếu một trong hai thứ tiếng thì dùng tên còn lại. */
    private record Names(String vi, String en, String title) {
        static Names of(String nameVi, String nameEn) {
            String vi = clean(nameVi);
            String en = clean(nameEn);
            if (vi.isEmpty() && en.isEmpty()) {
                throw new IllegalArgumentException("Mục mới phải có tên");
            }
            return new Names(vi.isEmpty() ? en : vi, en.isEmpty() ? vi : en, "");
        }

        Names withTitle(String titleInJd) {
            return new Names(vi, en, clean(titleInJd));
        }

        Set<String> normalized() {
            return Stream.of(vi, en, title).map(AliasNormalizer::normalize).filter(s -> !s.isEmpty())
                    .collect(Collectors.toSet());
        }

        /** Alias: tên tiếng Việt, tiếng Anh, chức danh trên JD; bỏ trùng sau chuẩn hoá. */
        List<Alias> aliases() {
            Map<String, Alias> byNormalized = new LinkedHashMap<>();
            List<Alias> candidates = new ArrayList<>(List.of(alias(vi, "vi"), alias(en, "en")));
            if (!title.isEmpty()) {
                candidates.add(alias(title, title.chars().allMatch(c -> c < 128) ? "en" : "vi"));
            }
            candidates.stream().filter(a -> !a.normalized().isEmpty())
                    .forEach(a -> byNormalized.putIfAbsent(a.normalized(), a));
            return List.copyOf(byNormalized.values());
        }

        private static Alias alias(String text, String lang) {
            return new Alias(text, AliasNormalizer.normalize(text), lang);
        }

        private static String clean(String s) {
            if (s == null) {
                return "";
            }
            String trimmed = s.strip().replaceAll("\\s+", " ");
            return trimmed.length() > MAX_NAME_LENGTH ? trimmed.substring(0, MAX_NAME_LENGTH).strip() : trimmed;
        }
    }
}
