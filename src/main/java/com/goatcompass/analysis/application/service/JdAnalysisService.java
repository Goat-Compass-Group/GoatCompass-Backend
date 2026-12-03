package com.goatcompass.analysis.application.service;

import com.goatcompass.analysis.application.port.JdExtractionPort;
import com.goatcompass.analysis.application.query.AnalysisViews.AnalyzeJdQuery;
import com.goatcompass.analysis.application.query.AnalysisViews.JdAnalysisView;
import com.goatcompass.analysis.application.query.AnalysisViews.JdCredentialView;
import com.goatcompass.analysis.application.query.AnalysisViews.JdSkillView;
import com.goatcompass.analysis.application.query.AnalysisViews.OccupationRefView;
import com.goatcompass.analysis.application.service.AiExtractionResolver.ResolvedCredential;
import com.goatcompass.analysis.application.service.AiExtractionResolver.ResolvedJd;
import com.goatcompass.analysis.application.service.AiExtractionResolver.ResolvedSkill;
import com.goatcompass.analysis.domain.model.enumeration.AiStatus;
import com.goatcompass.analysis.domain.model.enumeration.LevelSource;
import com.goatcompass.analysis.domain.model.valueobject.JdExtraction;
import com.goatcompass.analysis.domain.model.valueobject.Mention;
import com.goatcompass.analysis.domain.model.valueobject.Segment;
import com.goatcompass.analysis.domain.model.valueobject.Term;
import com.goatcompass.analysis.domain.service.TermMatcher;
import com.goatcompass.analysis.domain.service.TextSegmenter;
import com.goatcompass.shared.application.exception.NotFoundException;
import com.goatcompass.shared.application.exception.ServiceException;
import com.goatcompass.taxonomy.api.TaxonomyApi;
import com.goatcompass.taxonomy.api.TaxonomyApi.CredentialSummary;
import com.goatcompass.taxonomy.api.TaxonomyApi.JobFamilySummary;
import com.goatcompass.taxonomy.api.TaxonomyApi.OccupationProfile;
import com.goatcompass.taxonomy.api.TaxonomyApi.OccupationProfile.RequiredSkill;
import com.goatcompass.taxonomy.api.TaxonomyApi.SkillSummary;
import com.goatcompass.taxonomy.api.TaxonomyDiscoveryApi;
import com.goatcompass.taxonomy.api.TaxonomyDiscoveryApi.Sightings;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class JdAnalysisService {
    public static final int MAX_TEXT_LENGTH = 20_000;
    static final int MAX_EVIDENCE = 3;
    private static final int CACHE_SIZE = 200;

    private final TaxonomyApi taxonomy;
    private final TaxonomyDiscoveryApi discovery;
    private final JdExtractionPort extractor;
    private final AiExtractionResolver resolver;

    private final Map<String, JdExtraction> cache = Collections.synchronizedMap(
            new LinkedHashMap<>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, JdExtraction> eldest) {
                    return size() > CACHE_SIZE;
                }
            });

    public JdAnalysisView analyze(AnalyzeJdQuery query) throws ServiceException {
        String text = query.text() == null ? "" : query.text().strip();
        if (text.isEmpty()) {
            throw new ServiceException("Hãy dán nội dung JD");
        }
        if (text.length() > MAX_TEXT_LENGTH) {
            throw new ServiceException("JD dài quá " + MAX_TEXT_LENGTH + " ký tự");
        }

        List<Segment> segments = TextSegmenter.split(text, taxonomy::normalize);
        String normalizedText = taxonomy.normalize(text);
        Set<String> visibleFamilies = taxonomy.listJobFamilies().stream().filter(JobFamilySummary::visible)
                .map(JobFamilySummary::code).collect(Collectors.toSet());

        Optional<JdExtraction> extraction = extractor.isEnabled() ? extract(text) : Optional.empty();
        AiStatus ai = !extractor.isEnabled() ? AiStatus.DISABLED
                : extraction.isPresent() ? AiStatus.USED : AiStatus.FAILED;
        ResolvedJd resolved = extraction.map(x -> resolver.resolve(x, normalizedText, visibleFamilies))
                .orElse(ResolvedJd.EMPTY);

        Map<String, OccupationRefView> detected = new LinkedHashMap<>();
        if (resolved.occupation() != null) {
            usableOccupation(resolved.occupation().code(), visibleFamilies).ifPresent(o -> detected.put(o.code(),
                    new OccupationRefView(o.code(), o.nameVi(), resolved.occupation().evidence(), o.candidate())));
        }
        for (Mention m : matcher(taxonomy.occupationTerms()).find(segments)) {
            usableOccupation(m.code(), visibleFamilies).ifPresent(o -> detected.putIfAbsent(o.code(),
                    new OccupationRefView(o.code(), o.nameVi(), m.evidence().getFirst(), o.candidate())));
        }

        OccupationProfile compared = chooseOccupation(query.occupationCode(), detected.values(), visibleFamilies);
        Map<String, RequiredSkill> required = compared == null ? Map.of()
                : compared.skills().stream().collect(Collectors.toMap(RequiredSkill::skillCode, Function.identity()));

        List<SkillDraft> drafts = skillDrafts(resolved, segments, required, normalizedText);
        Map<String, SkillSummary> skills = taxonomy.findSkills(drafts.stream().map(SkillDraft::code).toList())
                .stream().collect(Collectors.toMap(SkillSummary::code, Function.identity()));
        List<JdSkillView> skillViews = drafts.stream().filter(d -> skills.containsKey(d.code()))
                .map(d -> d.toView(skills.get(d.code())))
                .toList();
        List<JdCredentialView> credentialViews = credentialViews(resolved.credentials());

        recordSightings(query.userId(), resolved, detected.values(), skillViews, credentialViews);

        OccupationRefView occupation = compared == null ? null
                : Optional.ofNullable(detected.get(compared.code()))
                .orElse(new OccupationRefView(compared.code(), compared.nameVi(), null, compared.candidate()));
        return new JdAnalysisView(occupation, List.copyOf(detected.values()), skillViews, credentialViews,
                segments.size(), ai);
    }

    private Optional<JdExtraction> extract(String text) {
        String key = sha256(text);
        JdExtraction cached = cache.get(key);
        if (cached != null) {
            return Optional.of(cached);
        }
        Optional<JdExtraction> extraction = extractor.extract(text, taxonomy.catalogDigest());
        extraction.ifPresent(x -> cache.put(key, x));
        return extraction;
    }

    /** Kỹ năng AI rút ra trước, rồi bổ sung kỹ năng từ điển bắt được mà AI bỏ sót; sắp theo vị trí trong JD. */
    private List<SkillDraft> skillDrafts(
            ResolvedJd resolved, List<Segment> segments, Map<String, RequiredSkill> required, String normalizedText
    ) {
        Map<String, SkillDraft> drafts = new LinkedHashMap<>();
        for (ResolvedSkill s : resolved.skills()) {
            drafts.put(s.code(), new SkillDraft(s.code(), s.level(), LevelSource.JD, s.essential(), false,
                    new ArrayList<>(s.evidence())));
        }
        List<Mention> mentions = matcher(taxonomy.skillTerms()).find(segments).stream()
                .filter(m -> !m.ambiguous() || required.containsKey(m.code()) || drafts.containsKey(m.code())
                        || m.alternatives().stream().noneMatch(a -> required.containsKey(a) || drafts.containsKey(a)))
                .toList();
        for (Mention m : mentions) {
            SkillDraft existing = drafts.get(m.code());
            if (existing != null) {
                existing.addEvidence(m.evidence(), taxonomy::normalize);
                continue;
            }
            if (m.alternatives().stream().anyMatch(drafts::containsKey)) {
                continue; // AI đã chọn một nghĩa khác của cụm nhập nhằng này
            }
            RequiredSkill inOccupation = required.get(m.code());
            boolean fromOccupation = inOccupation != null;
            drafts.put(m.code(), new SkillDraft(m.code(),
                    fromOccupation ? inOccupation.level() : LevelSource.DEFAULT_LEVEL,
                    fromOccupation ? LevelSource.OCCUPATION : LevelSource.DEFAULT,
                    fromOccupation && inOccupation.essential(), m.ambiguous(), new ArrayList<>(m.evidence())));
        }
        return drafts.values().stream()
                .sorted(Comparator.comparingInt(d -> d.position(normalizedText, taxonomy::normalize)))
                .toList();
    }

    private List<JdCredentialView> credentialViews(List<ResolvedCredential> resolved) {
        Map<String, CredentialSummary> byCode = taxonomy.findCredentials(
                        resolved.stream().map(ResolvedCredential::code).toList()).stream()
                .collect(Collectors.toMap(CredentialSummary::code, Function.identity()));
        return resolved.stream().filter(c -> byCode.containsKey(c.code())).map(c -> {
            CredentialSummary s = byCode.get(c.code());
            return new JdCredentialView(s.code(), s.nameVi(), s.nameEn(), s.kind(), c.required(), s.candidate(),
                    c.evidence());
        }).toList();
    }

    /** Ghi nhận người dùng đã gặp các mục chưa kiểm duyệt (đủ người thì mục được công khai). */
    private void recordSightings(
            UUID userId, ResolvedJd resolved, java.util.Collection<OccupationRefView> occupations,
            List<JdSkillView> skills, List<JdCredentialView> credentials
    ) {
        Sightings sightings = new Sightings(
                Stream.ofNullable(resolved.occupation()).map(o -> o.discoveredFamily())
                        .filter(java.util.Objects::nonNull).toList(),
                occupations.stream().filter(OccupationRefView::candidate).map(OccupationRefView::code).toList(),
                skills.stream().filter(JdSkillView::candidate).map(JdSkillView::code).toList(),
                credentials.stream().filter(JdCredentialView::candidate).map(JdCredentialView::code).toList());
        boolean any = !sightings.jobFamilies().isEmpty() || !sightings.occupations().isEmpty()
                || !sightings.skills().isEmpty() || !sightings.credentials().isEmpty();
        if (userId == null || !any) {
            return;
        }
        try {
            discovery.recordSightings(userId, sightings);
        } catch (RuntimeException e) {
            log.warn("Không ghi nhận được lượt gặp mục chưa kiểm duyệt: {}", e.getMessage());
        }
    }

    private OccupationProfile chooseOccupation(
            String code, java.util.Collection<OccupationRefView> detected, Set<String> visible
    ) throws NotFoundException {
        if (code != null && !code.isBlank()) {
            return usableOccupation(code.strip(), visible)
                    .orElseThrow(() -> new NotFoundException("Không tìm thấy nghề " + code.strip()));
        }
        return detected.stream().findFirst().flatMap(d -> usableOccupation(d.code(), visible)).orElse(null);
    }

    /** Nghề dùng được để so: thuộc lĩnh vực đang hiện, hoặc nghề chưa kiểm duyệt tự thêm từ JD. */
    private Optional<OccupationProfile> usableOccupation(String code, Set<String> visibleFamilies) {
        return taxonomy.findOccupation(code).filter(o -> o.candidate() || visibleFamilies.contains(o.primaryJobFamily()));
    }

    private static TermMatcher matcher(List<TaxonomyApi.Term> terms) {
        return new TermMatcher(terms.stream().map(t -> new Term(t.normalized(), t.code())).toList());
    }

    private static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private record SkillDraft(
            String code, int level, LevelSource levelSource, boolean essential, boolean ambiguous,
            List<String> evidence
    ) {
        /** Thêm câu trích chưa có (so sau chuẩn hoá, câu này chứa câu kia cũng tính là trùng), tối đa 3. */
        void addEvidence(List<String> more, Function<String, String> normalize) {
            for (String e : more) {
                String n = normalize.apply(e);
                boolean duplicate = evidence.stream().map(normalize)
                        .anyMatch(existing -> existing.contains(n) || n.contains(existing));
                if (!duplicate && evidence.size() < MAX_EVIDENCE) {
                    evidence.add(e);
                }
            }
        }

        int position(String normalizedText, Function<String, String> normalize) {
            int index = normalizedText.indexOf(normalize.apply(evidence.getFirst()).replace("…", "").strip());
            return index < 0 ? Integer.MAX_VALUE : index;
        }

        JdSkillView toView(SkillSummary s) {
            return new JdSkillView(s.code(), s.nameVi(), s.nameEn(), s.kind(), s.acquisition(), s.weeksToWorking(),
                    level, levelSource, essential, ambiguous, s.candidate(),
                    List.copyOf(evidence.subList(0, Math.min(evidence.size(), MAX_EVIDENCE))));
        }
    }
}
