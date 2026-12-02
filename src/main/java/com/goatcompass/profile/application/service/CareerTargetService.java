package com.goatcompass.profile.application.service;

import com.goatcompass.profile.application.command.ProfileCommands.ReplaceTargetsCommand;
import com.goatcompass.profile.application.query.ProfileViews.CareerTargetsView;
import com.goatcompass.profile.domain.model.aggregate.CareerTargets;
import com.goatcompass.profile.domain.repository.CareerTargetsRepository;
import com.goatcompass.shared.application.exception.NotFoundException;
import com.goatcompass.shared.application.exception.ServiceException;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CareerTargetService {
    private final CareerTargetsRepository targets;
    private final TaxonomyLookup taxonomy;

    @Transactional(readOnly = true)
    public CareerTargetsView getTargets(UUID userId) {
        return new CareerTargetsView(visibleCodes(targets.findByUserId(userId).occupationCodes()));
    }

    @Transactional
    public CareerTargetsView replace(UUID userId, ReplaceTargetsCommand command) throws ServiceException {
        List<String> codes = CareerTargets.distinct(command.occupationCodes().stream().map(String::trim).toList());
        if (codes.size() > CareerTargets.MAX_TARGETS) {
            throw new ServiceException("Chọn tối đa " + CareerTargets.MAX_TARGETS + " nghề mục tiêu");
        }
        Set<String> visibleFamilies = taxonomy.visibleJobFamilies();
        for (String code : codes) {
            if (!taxonomy.isVisibleOccupation(code, visibleFamilies)) {
                throw new NotFoundException("Không tìm thấy nghề " + code);
            }
        }

        CareerTargets current = targets.findByUserId(userId);
        current.replace(codes);
        targets.save(current);
        return new CareerTargetsView(current.occupationCodes());
    }

    List<String> visibleCodes(List<String> codes) {
        if (codes.isEmpty()) {
            return codes;
        }
        Set<String> visibleFamilies = taxonomy.visibleJobFamilies();
        return codes.stream().filter(code -> taxonomy.isVisibleOccupation(code, visibleFamilies)).toList();
    }
}
