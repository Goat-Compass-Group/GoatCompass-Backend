package com.goatcompass.analysis.application.query;

import com.goatcompass.analysis.domain.model.enumeration.AiStatus;
import com.goatcompass.analysis.domain.model.enumeration.LevelSource;
import java.util.List;
import java.util.UUID;

public final class AnalysisViews {
    private AnalysisViews() {
    }

    public record AnalyzeJdQuery(String text, String occupationCode, UUID userId) {
    }

    /**
     * @param occupation          nghề dùng để lấy mức yêu cầu; null nếu không nhận ra và không chọn nghề nào
     * @param detectedOccupations nghề nhận ra trong JD (AI trước, rồi tới cách gọi trong từ điển)
     * @param skills              kỹ năng JD yêu cầu, theo thứ tự xuất hiện
     * @param credentials         bằng cấp, chứng chỉ, giấy phép JD yêu cầu (chỉ AI đọc được)
     * @param segmentCount        số câu/dòng đã đọc
     * @param ai                  AI có tham gia không; khác USED thì kết quả chỉ từ từ điển
     */
    public record JdAnalysisView(
            OccupationRefView occupation, List<OccupationRefView> detectedOccupations,
            List<JdSkillView> skills, List<JdCredentialView> credentials, int segmentCount, AiStatus ai
    ) {
    }

    public record OccupationRefView(String code, String nameVi, String evidence, boolean candidate) {
    }

    /**
     * Một kỹ năng JD yêu cầu.
     *
     * @param level       mức yêu cầu 1–4 (xem {@code levelSource})
     * @param essential   JD bắt buộc (AI đọc), hoặc là kỹ năng thiết yếu của nghề dùng để so
     * @param ambiguous   cụm trong JD thuộc nhiều kỹ năng và không phân định được bằng nghề
     * @param candidate   kỹ năng tự thêm từ JD, chưa kiểm duyệt
     * @param evidence    câu trong JD nhắc tới kỹ năng (tối đa 3)
     */
    public record JdSkillView(
            String code, String nameVi, String nameEn, String kind, String acquisition, Integer weeksToWorking,
            int level, LevelSource levelSource, boolean essential, boolean ambiguous, boolean candidate,
            List<String> evidence
    ) {
    }

    /**
     * @param kind     CERTIFICATE, DEGREE hoặc LICENSE
     * @param required JD bắt buộc; false là "ưu tiên"
     */
    public record JdCredentialView(
            String code, String nameVi, String nameEn, String kind, boolean required, boolean candidate,
            String evidence
    ) {
    }
}
