package com.goatcompass.analysis.domain.model.valueobject;

/**
 * Một câu/dòng của văn bản: bản gốc (để trích dẫn) và bản đã chuẩn hoá (để dò).
 */
public record Segment(String original, String normalized) {
}
