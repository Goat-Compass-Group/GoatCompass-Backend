package com.goatcompass.profile.application.service;

import com.goatcompass.profile.application.command.ProfileCommands.AssessSkillCommand;
import com.goatcompass.profile.application.command.ProfileCommands.MergeSkillsCommand;
import com.goatcompass.profile.application.query.ProfileViews.SkillAssessmentView;
import com.goatcompass.profile.application.query.ProfileViews.SkillMergeView;
import com.goatcompass.profile.domain.model.aggregate.SkillProfile;
import com.goatcompass.profile.domain.model.enumeration.AssessmentSource;
import com.goatcompass.profile.domain.model.valueobject.SkillAssessment;
import com.goatcompass.profile.domain.repository.SkillProfileRepository;
import com.goatcompass.shared.application.exception.NotFoundException;
import com.goatcompass.shared.application.exception.ServiceException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SkillProfileService {
    public static final int MAX_MERGE_ENTRIES = 1000;
    private static final String LEVEL_MESSAGE = "Mức kỹ năng phải từ %d đến %d"
            .formatted(SkillAssessment.MIN_LEVEL, SkillAssessment.MAX_LEVEL);

    private final SkillProfileRepository profiles;
    private final TaxonomyLookup taxonomy;

    @Transactional(readOnly = true)
    public List<SkillAssessmentView> getSkills(UUID userId) {
        return views(profiles.findByUserId(userId));
    }

    @Transactional
    public SkillAssessmentView assess(UUID userId, AssessSkillCommand command) throws ServiceException {
        if (!SkillAssessment.isValidLevel(command.level())) {
            throw new ServiceException(LEVEL_MESSAGE);
        }
        String code = taxonomy.resolveSkill(command.skillCode())
                .orElseThrow(() -> new NotFoundException("Không tìm thấy kỹ năng " + command.skillCode()));
        SkillProfile profile = profiles.findByUserId(userId);
        SkillAssessment assessment = profile.assess(code, command.level(), AssessmentSource.SELF, Instant.now());
        profiles.save(profile);
        return SkillAssessmentView.of(assessment);
    }

    @Transactional
    public void remove(UUID userId, String skillCode) {
        SkillProfile profile = profiles.findByUserId(userId);
        if (profile.remove(skillCode)) {
            profiles.save(profile);
        }
    }

    @Transactional
    public void clear(UUID userId) {
        SkillProfile profile = profiles.findByUserId(userId);
        profile.clear();
        profiles.save(profile);
    }

    @Transactional
    public SkillMergeView merge(UUID userId, MergeSkillsCommand command) throws ServiceException {
        if (command.entries().size() > MAX_MERGE_ENTRIES) {
            throw new ServiceException("Gộp tối đa " + MAX_MERGE_ENTRIES + " kỹ năng mỗi lần");
        }
        Instant now = Instant.now();
        SkillProfile profile = profiles.findByUserId(userId);
        Map<String, Optional<String>> resolved = new HashMap<>();
        List<String> skipped = new ArrayList<>();
        boolean changed = false;

        for (MergeSkillsCommand.Entry entry : command.entries()) {
            Optional<String> code = resolved.computeIfAbsent(entry.skillCode(), taxonomy::resolveSkill);
            if (code.isEmpty() || !SkillAssessment.isValidLevel(entry.level())) {
                skipped.add(entry.skillCode());
                continue;
            }
            if (entry.assessedAt() == null) {
                // Không rõ lúc đánh giá: chỉ bổ sung kỹ năng server chưa có
                if (profile.find(code.get()).isEmpty()) {
                    profile.assess(code.get(), entry.level(), AssessmentSource.SELF, now);
                    changed = true;
                }
                continue;
            }
            Instant at = entry.assessedAt().isAfter(now) ? now : entry.assessedAt();
            changed |= profile.merge(new SkillAssessment(code.get(), entry.level(), AssessmentSource.SELF, at));
        }

        if (changed) {
            profiles.save(profile);
        }
        return new SkillMergeView(views(profile), skipped);
    }

    private static List<SkillAssessmentView> views(SkillProfile profile) {
        return profile.assessments().stream().map(SkillAssessmentView::of).toList();
    }
}
