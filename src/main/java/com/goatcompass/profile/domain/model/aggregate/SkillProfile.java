package com.goatcompass.profile.domain.model.aggregate;

import com.goatcompass.profile.domain.model.enumeration.AssessmentSource;
import com.goatcompass.profile.domain.model.valueobject.SkillAssessment;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public class SkillProfile {
    private final UUID userId;
    private final Map<String, SkillAssessment> assessments = new LinkedHashMap<>();

    private SkillProfile(UUID userId, Collection<SkillAssessment> existing) {
        this.userId = Objects.requireNonNull(userId, "userId");
        existing.forEach(a -> assessments.put(a.skillCode(), a));
    }

    public static SkillProfile of(UUID userId, Collection<SkillAssessment> existing) {
        return new SkillProfile(userId, existing);
    }

    public UUID userId() {
        return userId;
    }

    public List<SkillAssessment> assessments() {
        return List.copyOf(assessments.values());
    }

    public Optional<SkillAssessment> find(String skillCode) {
        return Optional.ofNullable(assessments.get(skillCode));
    }

    public SkillAssessment assess(String skillCode, int level, AssessmentSource source, Instant at) {
        SkillAssessment assessment = new SkillAssessment(skillCode, level, source, at);
        assessments.put(skillCode, assessment);
        return assessment;
    }

    /**
     * Gộp một đánh giá từ nơi khác (ví dụ trình duyệt lúc chưa đăng nhập): kỹ năng chưa có thì thêm, đã có thì giữ
     * đánh giá mới hơn. Trả về true nếu hồ sơ thay đổi.
     */
    public boolean merge(SkillAssessment incoming) {
        SkillAssessment current = assessments.get(incoming.skillCode());
        if (current != null && !incoming.isNewerThan(current)) {
            return false;
        }
        assessments.put(incoming.skillCode(), incoming);
        return true;
    }

    public boolean remove(String skillCode) {
        return assessments.remove(skillCode) != null;
    }

    public void clear() {
        assessments.clear();
    }
}
