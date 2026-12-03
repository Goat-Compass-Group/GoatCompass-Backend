package com.goatcompass.taxonomy.api;

import java.util.List;
import java.util.UUID;

public interface TaxonomyDiscoveryApi {
    int PUBLISH_THRESHOLD = 3;

    String discoverJobFamily(String nameVi, String nameEn);

    String discoverSkill(NewSkill skill);

    String discoverCredential(NewCredential credential);

    String discoverOccupation(NewOccupation occupation);

    void recordSightings(UUID userId, Sightings sightings);

    record NewSkill(String nameVi, String nameEn, String kind, Integer weeksToWorking) {
    }

    record NewCredential(String nameVi, String nameEn, String kind) {
    }

    record NewOccupation(
            String nameVi, String nameEn, String titleInJd, String jobFamilyCode, List<SkillLink> skills
    ) {
        public NewOccupation {
            skills = List.copyOf(skills);
        }
    }

    record SkillLink(String skillCode, boolean essential, int level) {
    }

    record Sightings(List<String> jobFamilies, List<String> occupations, List<String> skills, List<String> credentials) {
        public Sightings {
            jobFamilies = List.copyOf(jobFamilies);
            occupations = List.copyOf(occupations);
            skills = List.copyOf(skills);
            credentials = List.copyOf(credentials);
        }
    }
}