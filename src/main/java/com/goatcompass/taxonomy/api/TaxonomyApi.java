package com.goatcompass.taxonomy.api;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TaxonomyApi {
    Optional<SkillSummary> findSkill(String code);

    List<SkillSummary> resolveSkills(String text);

    Optional<OccupationProfile> findOccupation(String code);

    List<JobFamilySummary> listJobFamilies();

    String normalize(String text);

    List<Term> skillTerms();

    List<Term> occupationTerms();

    List<SkillSummary> findSkills(Collection<String> codes);

    List<CredentialSummary> findCredentials(Collection<String> codes);

    CatalogDigest catalogDigest();

    record Term(String normalized, String code) {
    }

    record SkillSummary(
            String code, String nameVi, String nameEn, String kind, String acquisition,
            Integer weeksToWorking, boolean fitsRoadmap, boolean deprecated, String replacedBy, boolean candidate
    ) {
    }

    record CredentialSummary(String code, String nameVi, String nameEn, String kind, boolean candidate) {
    }

    record CatalogDigest(
            List<DigestEntry> jobFamilies, List<DigestEntry> occupations, List<DigestEntry> skills,
            List<DigestEntry> credentials
    ) {
    }

    record DigestEntry(String code, String nameVi, String nameEn) {
    }

    record OccupationProfile(
            String code, String nameVi, String nameEn, String primaryJobFamily,
            boolean regulated, List<RequiredSkill> skills, List<RequiredCredential> credentials, boolean candidate
    ) {

        public record RequiredSkill(String skillCode, boolean essential, int level) {
        }

        public record RequiredCredential(String credentialCode, String requirement, String noteVi) {
        }
    }

    record JobFamilySummary(String code, String nameVi, String nameEn, boolean visible) {
    }
}
