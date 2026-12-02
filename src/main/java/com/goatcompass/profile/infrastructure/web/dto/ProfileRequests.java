package com.goatcompass.profile.infrastructure.web.dto;

import com.goatcompass.profile.application.service.SkillProfileService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

public final class ProfileRequests {
    private ProfileRequests() {
    }

    public record AssessSkillRequest(
            @NotNull(message = "Mức kỹ năng không được để trống")
            @Min(value = 0, message = "Mức kỹ năng phải từ 0 đến 4")
            @Max(value = 4, message = "Mức kỹ năng phải từ 0 đến 4")
            Integer level
    ) {
    }

    public record MergeSkillsRequest(
            @NotNull(message = "Danh sách kỹ năng không được để trống")
            @Size(max = SkillProfileService.MAX_MERGE_ENTRIES, message = "Gộp tối đa 1000 kỹ năng mỗi lần")
            List<@Valid @NotNull MergeEntry> entries
    ) {

        /** Mức sai không làm hỏng cả lần gộp: service bỏ qua và trả về trong {@code skipped}. */
        public record MergeEntry(
                @NotBlank(message = "Mã kỹ năng không được để trống") String skillCode,
                @NotNull(message = "Mức kỹ năng không được để trống") Integer level,
                Instant assessedAt
        ) {
        }
    }

    public record ReplaceTargetsRequest(
            @NotNull(message = "Danh sách nghề không được để trống")
            @Size(max = 3, message = "Chọn tối đa 3 nghề mục tiêu")
            List<@NotBlank(message = "Mã nghề không được để trống") String> occupationCodes
    ) {
    }
}
