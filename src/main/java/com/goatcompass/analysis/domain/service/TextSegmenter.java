package com.goatcompass.analysis.domain.service;

import com.goatcompass.analysis.domain.model.valueobject.Segment;
import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;

/**
 * Tách văn bản (JD, CV) thành câu/dòng để dò từ điển và trích dẫn lại cho người dùng xem.
 * Tách theo xuống dòng và dấu kết câu; bỏ ký hiệu đầu dòng (-, •, 1.) và câu quá ngắn chỉ có ký hiệu.
 */
public final class TextSegmenter {
    public static final int MAX_EVIDENCE_LENGTH = 200;

    private static final Pattern LINES = Pattern.compile("\\R+");
    private static final Pattern SENTENCES = Pattern.compile("(?<=[.!?;])\\s+");
    private static final Pattern BULLET = Pattern.compile("^\\s*(?:[-–—*•·●▪◦>+]+\\s+|\\d{1,2}[.)]\\s+)");
    private static final Pattern SPACES = Pattern.compile("\\s+");

    private TextSegmenter() {
    }

    public static List<Segment> split(String text, UnaryOperator<String> normalizer) {
        List<Segment> segments = new ArrayList<>();
        if (text == null) {
            return segments;
        }
        for (String line : LINES.split(text)) {
            for (String sentence : SENTENCES.split(line)) {
                String original = SPACES.matcher(BULLET.matcher(sentence).replaceFirst("")).replaceAll(" ").strip();
                String normalized = normalizer.apply(original);
                if (!normalized.isEmpty()) {
                    segments.add(new Segment(shorten(original), normalized));
                }
            }
        }
        return segments;
    }

    private static String shorten(String s) {
        return s.length() <= MAX_EVIDENCE_LENGTH ? s : s.substring(0, MAX_EVIDENCE_LENGTH - 1).strip() + "…";
    }
}
