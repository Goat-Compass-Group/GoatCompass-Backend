package com.goatcompass.analysis.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.goatcompass.analysis.domain.model.valueobject.Mention;
import com.goatcompass.analysis.domain.model.valueobject.Segment;
import com.goatcompass.analysis.domain.model.valueobject.Term;
import com.goatcompass.analysis.domain.service.TermMatcher;
import com.goatcompass.analysis.domain.service.TextSegmenter;
import com.goatcompass.taxonomy.domain.service.AliasNormalizer;
import java.util.List;
import org.junit.jupiter.api.Test;

class TermMatcherTest {
    private static final TermMatcher MATCHER = new TermMatcher(List.of(
            term("chạy quảng cáo", "paid-advertising"),
            term("chạy quảng cáo facebook", "meta-ads"),
            term("SEO", "seo"),
            term("Excel", "excel"),
            term(".NET", "dotnet"),
            term("truyền thông", "public-relations"),
            term("truyền thông", "media-planning")));

    @Test
    void longestPhraseWinsWithoutOverlap() {
        List<Mention> found = find("Chạy quảng cáo Facebook cho sản phẩm mới.");

        assertThat(found).extracting(Mention::code).containsExactly("meta-ads");
    }

    @Test
    void matchesWholeWordsWithoutDiacriticsAndTrailingDots() {
        List<Mention> found = find("Biết SEO và Excel. Từng ở Seoul.\nKinh nghiệm .NET là lợi thế");

        assertThat(found).extracting(Mention::code).containsExactly("seo", "excel", "dotnet");
        assertThat(find("chay quang cao tren nhieu kenh")).extracting(Mention::code).containsExactly("paid-advertising");
    }

    @Test
    void keepsFirstAppearanceOrderAndEvidenceSentences() {
        List<Mention> found = find("""
                - Làm SEO website.
                - Báo cáo bằng Excel; tối ưu SEO hàng tuần.
                """);

        assertThat(found).extracting(Mention::code).containsExactly("seo", "excel");
        assertThat(found.getFirst().evidence()).containsExactly("Làm SEO website.", "tối ưu SEO hàng tuần.");
        assertThat(found.getFirst().firstIndex()).isZero();
    }

    @Test
    void sharedPhraseIsAmbiguousUnlessAlsoMatchedAlone() {
        List<Mention> found = find("Phối hợp phòng truyền thông.");

        assertThat(found).extracting(Mention::code).containsExactly("public-relations", "media-planning");
        assertThat(found).allMatch(Mention::ambiguous);
        assertThat(found.getFirst().alternatives()).containsExactly("media-planning");
    }

    @Test
    void segmenterDropsBulletsAndShortensLongSentences() {
        List<Segment> segments = TextSegmenter.split("• Excel\n2) SEO\n\n" + "a".repeat(300), AliasNormalizer::normalize);

        assertThat(segments).extracting(Segment::original).startsWith("Excel", "SEO");
        assertThat(segments.get(2).original()).hasSize(TextSegmenter.MAX_EVIDENCE_LENGTH).endsWith("…");
    }

    private static List<Mention> find(String text) {
        return MATCHER.find(TextSegmenter.split(text, AliasNormalizer::normalize));
    }

    private static Term term(String text, String code) {
        return new Term(AliasNormalizer.normalize(text), code);
    }
}
