package com.goatcompass.analysis.domain.model.valueobject;

import java.util.List;

public record JdExtraction(Occupation occupation, List<Skill> skills, List<Credential> credentials) {
    public JdExtraction {
        skills = skills == null ? List.of() : List.copyOf(skills);
        credentials = credentials == null ? List.of() : List.copyOf(credentials);
    }

    public record Occupation(
            String code, String nameVi, String nameEn, String titleInJd,
            String jobFamilyCode, String jobFamilyNameVi, String jobFamilyNameEn, String evidence
    ) {
    }

    public record Skill(
            String code, String nameVi, String nameEn, String kind, int weeksToWorking, int level,
            boolean essential, String evidence
    ) {
    }

    public record Credential(String code, String nameVi, String nameEn, String kind, boolean required, String evidence) {
    }
}
