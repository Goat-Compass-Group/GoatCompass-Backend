package com.goatcompass.profile.infrastructure.persistence.mapper;

import com.goatcompass.profile.domain.model.valueobject.SkillAssessment;
import com.goatcompass.profile.infrastructure.persistence.entity.ProfileSkillEntity;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

@Mapper(componentModel = "spring")
public interface ProfileSkillEntityMapper {

    @Mapping(target = "skillCode", source = "id.skillCode")
    SkillAssessment toDomain(ProfileSkillEntity entity);

    @Mapping(target = "id", ignore = true)
    void updateEntity(SkillAssessment assessment, @MappingTarget ProfileSkillEntity entity);
}
