package com.goatcompass.taxonomy.domain.model.valueobject;

import com.goatcompass.taxonomy.domain.model.enumeration.Acquisition;
import com.goatcompass.taxonomy.domain.model.enumeration.CredentialKind;
import com.goatcompass.taxonomy.domain.model.enumeration.Importance;
import com.goatcompass.taxonomy.domain.model.enumeration.SkillKind;
import java.util.List;
import java.util.Objects;

public final class NewCandidate {
    private NewCandidate() {
    }

    public record JobFamily(TaxonomyCode code, String nameVi, String nameEn) {
        public JobFamily {
            Objects.requireNonNull(code, "code");
        }
    }

    public record Skill(
            TaxonomyCode code, String nameVi, String nameEn, SkillKind kind, Acquisition acquisition,
            Integer weeksToWorking, List<Alias> aliases
    ) {
        public Skill {
            Objects.requireNonNull(code, "code");
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(acquisition, "acquisition");
            aliases = List.copyOf(aliases);
        }
    }

    public record Credential(TaxonomyCode code, String nameVi, String nameEn, CredentialKind kind) {
        public Credential {
            Objects.requireNonNull(code, "code");
            Objects.requireNonNull(kind, "kind");
        }
    }

    public record Occupation(
            TaxonomyCode code, String nameVi, String nameEn, TaxonomyCode jobFamily, List<Alias> aliases,
            List<SkillLink> skills
    ) {
        public Occupation {
            Objects.requireNonNull(code, "code");
            Objects.requireNonNull(jobFamily, "jobFamily");
            aliases = List.copyOf(aliases);
            skills = List.copyOf(skills);
        }
    }

    public record SkillLink(TaxonomyCode skill, Importance importance, ProficiencyLevel level) {
    }
}
