package com.goatcompass.analysis.application.service;

import com.goatcompass.analysis.application.query.AnalysisViews.AnalyzeJdQuery;
import com.goatcompass.analysis.application.query.AnalysisViews.JdAnalysisView;
import com.goatcompass.analysis.application.query.AnalysisViews.JdSkillView;
import com.goatcompass.analysis.application.query.AnalysisViews.OccupationRefView;
import com.goatcompass.analysis.domain.model.enumeration.LevelSource;
import com.goatcompass.analysis.domain.model.valueobject.Mention;
import com.goatcompass.analysis.domain.model.valueobject.Segment;
import com.goatcompass.analysis.domain.model.valueobject.Term;
import com.goatcompass.analysis.domain.service.TermMatcher;
import com.goatcompass.analysis.domain.service.TextSegmenter;
import com.goatcompass.shared.application.exception.NotFoundException;
import com.goatcompass.shared.application.exception.ServiceException;
import com.goatcompass.taxonomy.api.TaxonomyApi;
import com.goatcompass.taxonomy.api.TaxonomyApi.JobFamilySummary;
import com.goatcompass.taxonomy.api.TaxonomyApi.OccupationProfile;
import com.goatcompass.taxonomy.api.TaxonomyApi.OccupationProfile.RequiredSkill;
import com.goatcompass.taxonomy.api.TaxonomyApi.SkillSummary;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class JdAnalysisService {
    public static final int MAX_TEXT_LENGTH = 20_000;

    private final TaxonomyApi taxonomy;

    public JdAnalysisView analyze(AnalyzeJdQuery query) throws ServiceException {
        String text = query.text() == null ? "" : query.text().strip();
        if (text.isEmpty()) {
            throw new ServiceException("Hãy dán nội dung JD");
        }
        if (text.length() > MAX_TEXT_LENGTH) {
            throw new ServiceException("JD dài quá " + MAX_TEXT_LENGTH + " ký tự");
        }

        List<Segment> segments = TextSegmenter.split(text, taxonomy::normalize);
        Set<String> visibleFamilies = taxonomy.listJobFamilies().stream().filter(JobFamilySummary::visible)
                .map(JobFamilySummary::code).collect(Collectors.toSet());

        List<OccupationRefView> detected = new ArrayList<>();
        for (Mention m : matcher(taxonomy.occupationTerms()).find(segments)) {
            visibleOccupation(m.code(), visibleFamilies)
                    .ifPresent(o -> detected.add(new OccupationRefView(o.code(), o.nameVi(), m.evidence().getFirst())));
        }

        OccupationProfile compared = chooseOccupation(query.occupationCode(), detected, visibleFamilies);
        Map<String, RequiredSkill> required = compared == null ? Map.of()
                : compared.skills().stream().collect(Collectors.toMap(RequiredSkill::skillCode, Function.identity()));

        List<Mention> mentions = matcher(taxonomy.skillTerms()).find(segments).stream()
                .filter(m -> !m.ambiguous() || required.containsKey(m.code())
                        || m.alternatives().stream().noneMatch(required::containsKey))
                .toList();
        Map<String, SkillSummary> skills = taxonomy.findSkills(mentions.stream().map(Mention::code).toList()).stream()
                .collect(Collectors.toMap(SkillSummary::code, Function.identity()));

        List<JdSkillView> views = mentions.stream().filter(m -> skills.containsKey(m.code()))
                .map(m -> toView(m, skills.get(m.code()), required.get(m.code())))
                .toList();

        OccupationRefView occupation = compared == null ? null : detected.stream()
                .filter(d -> d.code().equals(compared.code())).findFirst()
                .orElse(new OccupationRefView(compared.code(), compared.nameVi(), null));
        return new JdAnalysisView(occupation, detected, views, segments.size());
    }

    private OccupationProfile chooseOccupation(String code, List<OccupationRefView> detected, Set<String> visible)
            throws NotFoundException {
        if (code != null && !code.isBlank()) {
            return visibleOccupation(code.strip(), visible)
                    .orElseThrow(() -> new NotFoundException("Không tìm thấy nghề " + code.strip()));
        }
        return detected.isEmpty() ? null : visibleOccupation(detected.getFirst().code(), visible).orElse(null);
    }

    private Optional<OccupationProfile> visibleOccupation(String code, Set<String> visibleFamilies) {
        return taxonomy.findOccupation(code).filter(o -> visibleFamilies.contains(o.primaryJobFamily()));
    }

    private static JdSkillView toView(Mention m, SkillSummary s, RequiredSkill inOccupation) {
        boolean fromOccupation = inOccupation != null;
        return new JdSkillView(s.code(), s.nameVi(), s.nameEn(), s.kind(), s.acquisition(), s.weeksToWorking(),
                fromOccupation ? inOccupation.level() : LevelSource.DEFAULT_LEVEL,
                fromOccupation ? LevelSource.OCCUPATION : LevelSource.DEFAULT,
                fromOccupation && inOccupation.essential(), m.ambiguous(), m.evidence());
    }

    private static TermMatcher matcher(List<TaxonomyApi.Term> terms) {
        return new TermMatcher(terms.stream().map(t -> new Term(t.normalized(), t.code())).toList());
    }
}
