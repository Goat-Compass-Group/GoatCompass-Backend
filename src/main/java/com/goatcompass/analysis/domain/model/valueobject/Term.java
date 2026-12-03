package com.goatcompass.analysis.domain.model.valueobject;

import java.util.Objects;

/**
 * Một mục từ điển: cụm từ đã chuẩn hoá (cùng cách chuẩn hoá với văn bản cần dò) và mã taxonomy mà nó chỉ tới.
 */
public record Term(String normalized, String code) {
    public Term {
        Objects.requireNonNull(normalized, "normalized");
        Objects.requireNonNull(code, "code");
    }
}
