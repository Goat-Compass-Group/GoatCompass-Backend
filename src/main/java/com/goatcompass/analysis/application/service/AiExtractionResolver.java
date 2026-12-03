package com.goatcompass.analysis.application.service;

import com.goatcompass.analysis.domain.model.valueobject.JdExtraction;
import com.goatcompass.taxonomy.api.TaxonomyApi;
import com.goatcompass.taxonomy.api.TaxonomyApi.JobFamilySummary;
import com.goatcompass.taxonomy.api.TaxonomyApi.OccupationProfile;
import com.goatcompass.taxonomy.api.TaxonomyApi.SkillSummary;
import com.goatcompass.taxonomy.api.TaxonomyDiscoveryApi;
import com.goatcompass.taxonomy.api.TaxonomyDiscoveryApi.NewCredential;
import com.goatcompass.taxonomy.api.TaxonomyDiscoveryApi.NewOccupation;
import com.goatcompass.taxonomy.api.TaxonomyDiscoveryApi.NewSkill;
import com.goatcompass.taxonomy.api.TaxonomyDiscoveryApi.SkillLink;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
class AiExtractionResolver {
    static final int MAX_EVIDENCE_LENGTH = 200;
    private static final int MIN_EVIDENCE_LENGTH = 3;

    private final TaxonomyApi taxonomy;
    private final TaxonomyDiscoveryApi discovery;

    ResolvedJd resolve(JdExtraction extraction, String normalizedText, Set<String> visibleFamilies) {
        Function<String, String> quote = q -> verifiedQuote(q, normalizedText);

        Map<String, SkillSummary> knownSkills = index(taxonomy.findSkills(validCodes(
                extraction.skills().stream().map(JdExtraction.Skill::code))), SkillSummary::code);
        Map<String, ResolvedSkill> skills = new LinkedHashMap<>();
        for (JdExtraction.Skill s : extraction.skills()) {
            String evidence = quote.apply(s.evidence());
            String code = evidence == null ? null : skillCode(s, knownSkills);
            if (code != null) {
                skills.merge(code, new ResolvedSkill(code, Math.clamp(s.level(), 1, 4), s.essential(), List.of(evidence)),
                        ResolvedSkill::merge);
            }
        }

        Set<String> knownCredentials = taxonomy.findCredentials(validCodes(
                        extraction.credentials().stream().map(JdExtraction.Credential::code))).stream()
                .map(TaxonomyApi.CredentialSummary::code).collect(Collectors.toSet());
        Map<String, ResolvedCredential> credentials = new LinkedHashMap<>();
        for (JdExtraction.Credential c : extraction.credentials()) {
            String evidence = quote.apply(c.evidence());
            String code = evidence == null ? null : credentialCode(c, knownCredentials);
            if (code != null) {
                credentials.merge(code, new ResolvedCredential(code, c.required(), evidence),
                        (a, b) -> new ResolvedCredential(code, a.required() || b.required(), a.evidence()));
            }
        }

        ResolvedOccupation occupation = occupation(extraction.occupation(), quote, visibleFamilies,
                List.copyOf(skills.values()));
        return new ResolvedJd(occupation, List.copyOf(skills.values()), List.copyOf(credentials.values()));
    }

    private String skillCode(JdExtraction.Skill s, Map<String, SkillSummary> known) {
        SkillSummary existing = known.get(blankToEmpty(s.code()));
        if (existing != null) {
            if (!existing.deprecated()) {
                return existing.code();
            }
            return existing.replacedBy() == null ? null
                    : taxonomy.findSkill(existing.replacedBy()).filter(r -> !r.deprecated()).map(SkillSummary::code)
                    .orElse(null);
        }
        if (isBlank(s.nameVi()) && isBlank(s.nameEn())) {
            return null;
        }
        return discover(() -> discovery.discoverSkill(
                new NewSkill(s.nameVi(), s.nameEn(), s.kind(), s.weeksToWorking())), "kỹ năng", s.nameVi());
    }

    private String credentialCode(JdExtraction.Credential c, Set<String> known) {
        if (known.contains(blankToEmpty(c.code()))) {
            return c.code();
        }
        if (isBlank(c.nameVi()) && isBlank(c.nameEn())) {
            return null;
        }
        return discover(() -> discovery.discoverCredential(new NewCredential(c.nameVi(), c.nameEn(), c.kind())),
                "chứng chỉ", c.nameVi());
    }

    private ResolvedOccupation occupation(
            JdExtraction.Occupation o, Function<String, String> quote, Set<String> visibleFamilies,
            List<ResolvedSkill> skills
    ) {
        if (o == null) {
            return null;
        }
        String evidence = quote.apply(o.evidence());
        if (evidence == null) {
            return null;
        }
        Optional<OccupationProfile> existing = usable(o.code(), visibleFamilies);
        if (existing.isPresent()) {
            return new ResolvedOccupation(existing.get().code(), evidence, null);
        }
        if (isBlank(o.nameVi()) && isBlank(o.nameEn())) {
            return null;
        }
        String family = jobFamily(o);
        if (family == null) {
            return null;
        }
        List<SkillLink> links = skills.stream().map(s -> new SkillLink(s.code(), s.essential(), s.level())).toList();
        String code = discover(() -> discovery.discoverOccupation(
                new NewOccupation(o.nameVi(), o.nameEn(), o.titleInJd(), family, links)), "nghề", o.nameVi());
        // Trùng một nghề có sẵn nhưng đang ẩn (lĩnh vực chưa công bố) thì không dùng để so
        return usable(code, visibleFamilies).map(p -> new ResolvedOccupation(p.code(), evidence, family)).orElse(null);
    }

    private String jobFamily(JdExtraction.Occupation o) {
        String code = blankToEmpty(o.jobFamilyCode());
        if (taxonomy.listJobFamilies().stream().map(JobFamilySummary::code).anyMatch(code::equals)) {
            return code;
        }
        if (isBlank(o.jobFamilyNameVi()) && isBlank(o.jobFamilyNameEn())) {
            return null;
        }
        return discover(() -> discovery.discoverJobFamily(o.jobFamilyNameVi(), o.jobFamilyNameEn()),
                "lĩnh vực", o.jobFamilyNameVi());
    }

    private Optional<OccupationProfile> usable(String code, Set<String> visibleFamilies) {
        if (isBlank(code)) {
            return Optional.empty();
        }
        return taxonomy.findOccupation(code)
                .filter(p -> p.candidate() || visibleFamilies.contains(p.primaryJobFamily()));
    }

    /** Lỗi khi thêm một mục mới không được làm hỏng cả lượt phân tích: bỏ mục đó. */
    private static String discover(java.util.function.Supplier<String> action, String type, String name) {
        try {
            return action.get();
        } catch (RuntimeException e) {
            log.warn("Không thêm được {} '{}' từ JD: {}", type, name, e.getMessage());
            return null;
        }
    }

    /**
     * Câu trích của AI phải nằm nguyên trong JD (so sau khi chuẩn hoá: bỏ dấu, chữ thường, gộp khoảng trắng).
     *
     * @return câu trích để hiển thị (cắt nếu quá dài), hoặc null nếu không tìm thấy trong JD
     */
    private String verifiedQuote(String quote, String normalizedText) {
        if (quote == null) {
            return null;
        }
        String normalized = taxonomy.normalize(quote);
        if (normalized.length() < MIN_EVIDENCE_LENGTH || !normalizedText.contains(normalized)) {
            log.debug("Bỏ mục AI vì câu trích không có trong JD: {}", quote);
            return null;
        }
        String display = quote.strip().replaceAll("\\s+", " ");
        return display.length() <= MAX_EVIDENCE_LENGTH ? display
                : display.substring(0, MAX_EVIDENCE_LENGTH - 1).stripTrailing() + "…";
    }

    private static List<String> validCodes(Stream<String> codes) {
        return codes.filter(c -> !isBlank(c)).map(String::strip).distinct().toList();
    }

    private static <T> Map<String, T> index(List<T> items, Function<T, String> key) {
        return items.stream().collect(Collectors.toMap(key, Function.identity(), (a, b) -> a));
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static String blankToEmpty(String s) {
        return s == null ? "" : s.strip();
    }

    record ResolvedJd(ResolvedOccupation occupation, List<ResolvedSkill> skills, List<ResolvedCredential> credentials) {
        static final ResolvedJd EMPTY = new ResolvedJd(null, List.of(), List.of());
    }

    /** @param discoveredFamily lĩnh vực của nghề vừa tự thêm (null nếu nghề có sẵn) */
    record ResolvedOccupation(String code, String evidence, String discoveredFamily) {
    }

    record ResolvedSkill(String code, int level, boolean essential, List<String> evidence) {
        ResolvedSkill merge(ResolvedSkill other) {
            List<String> all = new ArrayList<>(evidence);
            other.evidence().stream().filter(e -> !all.contains(e)).forEach(all::add);
            return new ResolvedSkill(code, Math.max(level, other.level()), essential || other.essential(), all);
        }
    }

    record ResolvedCredential(String code, boolean required, String evidence) {
    }
}
