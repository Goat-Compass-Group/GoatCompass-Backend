package com.goatcompass.analysis.application.query;

import com.goatcompass.analysis.domain.model.enumeration.LevelSource;
import java.util.List;

public final class AnalysisViews {
    private AnalysisViews() {
    }

    public record AnalyzeJdQuery(String text, String occupationCode) {
    }

    /**
     * @param occupation          nghề dùng để lấy mức yêu cầu; null nếu không nhận ra và không chọn nghề nào
     * @param detectedOccupations nghề nhận ra từ cách gọi trong JD, theo thứ tự xuất hiện
     * @param skills              kỹ năng JD nhắc tới, theo thứ tự xuất hiện
     * @param segmentCount        số câu/dòng đã đọc
     */
    public record JdAnalysisView(
            OccupationRefView occupation, List<OccupationRefView> detectedOccupations,
            List<JdSkillView> skills, int segmentCount
    ) {
    }

    public record OccupationRefView(String code, String nameVi, String evidence) {
    }

    /**
     * Một kỹ năng JD yêu cầu.
     *
     * @param level       mức yêu cầu 1–4 (xem {@code levelSource})
     * @param essential   là kỹ năng thiết yếu của nghề dùng để so
     * @param ambiguous   cụm trong JD thuộc nhiều kỹ năng và không phân định được bằng nghề
     * @param evidence    câu trong JD nhắc tới kỹ năng
     */
    public record JdSkillView(
            String code, String nameVi, String nameEn, String kind, String acquisition, Integer weeksToWorking,
            int level, LevelSource levelSource, boolean essential, boolean ambiguous, List<String> evidence
    ) {
    }
}
