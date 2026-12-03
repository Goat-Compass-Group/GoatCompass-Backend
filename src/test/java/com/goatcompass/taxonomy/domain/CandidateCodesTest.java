package com.goatcompass.taxonomy.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.goatcompass.taxonomy.domain.service.CandidateCodes;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CandidateCodesTest {

    @Test
    void slugsEnglishNameAndAvoidsTakenCodes() {
        assertThat(CandidateCodes.unique("F&B Store Manager", "occupation", Set.of()).value())
                .isEqualTo("f-b-store-manager");
        assertThat(CandidateCodes.unique("Quản lý  đội ngũ!", "skill", Set.of()).value())
                .isEqualTo("quan-ly-doi-ngu");
        assertThat(CandidateCodes.unique("Node.js", "skill", Set.of("node-js", "node-js-2")).value())
                .isEqualTo("node-js-3");
    }

    @Test
    void fallsBackWhenNameHasNoLettersAndCapsLength() {
        assertThat(CandidateCodes.unique("&&&", "skill", Set.of("skill")).value()).isEqualTo("skill-2");
        String code = CandidateCodes.unique("word ".repeat(40), "skill", Set.of()).value();
        assertThat(code).hasSizeLessThanOrEqualTo(80).doesNotEndWith("-");
    }
}
