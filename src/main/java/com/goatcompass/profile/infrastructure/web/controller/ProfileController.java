package com.goatcompass.profile.infrastructure.web.controller;

import com.goatcompass.profile.application.command.ProfileCommands.AssessSkillCommand;
import com.goatcompass.profile.application.command.ProfileCommands.MergeSkillsCommand;
import com.goatcompass.profile.application.command.ProfileCommands.ReplaceTargetsCommand;
import com.goatcompass.profile.application.query.ProfileViews.CareerTargetsView;
import com.goatcompass.profile.application.query.ProfileViews.SkillAssessmentView;
import com.goatcompass.profile.application.query.ProfileViews.SkillMergeView;
import com.goatcompass.profile.application.service.CareerTargetService;
import com.goatcompass.profile.application.service.SkillProfileService;
import com.goatcompass.profile.infrastructure.web.dto.ProfileRequests.AssessSkillRequest;
import com.goatcompass.profile.infrastructure.web.dto.ProfileRequests.MergeSkillsRequest;
import com.goatcompass.profile.infrastructure.web.dto.ProfileRequests.ReplaceTargetsRequest;
import com.goatcompass.shared.application.exception.ServiceException;
import com.goatcompass.shared.infrastructure.security.SecurityContextHelper;
import com.goatcompass.shared.infrastructure.web.annotation.ApiMessage;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/profile")
@RequiredArgsConstructor
public class ProfileController {
    private final SkillProfileService skillProfileService;
    private final CareerTargetService careerTargetService;
    private final SecurityContextHelper securityContextHelper;

    @GetMapping("/skills")
    public List<SkillAssessmentView> getSkills() throws ServiceException {
        return skillProfileService.getSkills(securityContextHelper.requireCurrentUserId());
    }

    @PutMapping("/skills/{code}")
    @ApiMessage("Đã lưu mức kỹ năng")
    public SkillAssessmentView assess(@PathVariable String code, @Valid @RequestBody AssessSkillRequest request)
            throws ServiceException {
        return skillProfileService.assess(securityContextHelper.requireCurrentUserId(),
                new AssessSkillCommand(code, request.level()));
    }

    @DeleteMapping("/skills/{code}")
    @ApiMessage("Đã xoá đánh giá kỹ năng")
    public void remove(@PathVariable String code) throws ServiceException {
        skillProfileService.remove(securityContextHelper.requireCurrentUserId(), code);
    }

    @DeleteMapping("/skills")
    @ApiMessage("Đã xoá toàn bộ hồ sơ kỹ năng")
    public void clear() throws ServiceException {
        skillProfileService.clear(securityContextHelper.requireCurrentUserId());
    }

    @PostMapping("/skills/merge")
    @ApiMessage("Đã gộp hồ sơ kỹ năng")
    public SkillMergeView merge(@Valid @RequestBody MergeSkillsRequest request) throws ServiceException {
        return skillProfileService.merge(securityContextHelper.requireCurrentUserId(), new MergeSkillsCommand(
                request.entries().stream()
                        .map(e -> new MergeSkillsCommand.Entry(e.skillCode(), e.level(), e.assessedAt()))
                        .toList()));
    }

    @GetMapping("/targets")
    public CareerTargetsView getTargets() throws ServiceException {
        return careerTargetService.getTargets(securityContextHelper.requireCurrentUserId());
    }

    @PutMapping("/targets")
    @ApiMessage("Đã lưu nghề mục tiêu")
    public CareerTargetsView replaceTargets(@Valid @RequestBody ReplaceTargetsRequest request)
            throws ServiceException {
        return careerTargetService.replace(securityContextHelper.requireCurrentUserId(),
                new ReplaceTargetsCommand(request.occupationCodes()));
    }
}
