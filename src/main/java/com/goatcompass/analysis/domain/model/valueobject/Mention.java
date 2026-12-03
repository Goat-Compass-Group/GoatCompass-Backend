package com.goatcompass.analysis.domain.model.valueobject;

import java.util.List;
import java.util.Set;

/**
 * Một mã taxonomy được nhắc trong văn bản.
 *
 * @param code         mã kỹ năng/nghề
 * @param firstIndex   thứ tự câu đầu tiên nhắc tới (để giữ thứ tự xuất hiện)
 * @param evidence     các câu gốc nhắc tới, không trùng, theo thứ tự, tối đa {@code TermMatcher.MAX_EVIDENCE}
 * @param alternatives mã khác cùng khớp đúng cụm đó (cụm nhập nhằng). Rỗng nếu có ít nhất một lần khớp không nhập nhằng
 */
public record Mention(String code, int firstIndex, List<String> evidence, Set<String> alternatives) {
    public Mention {
        evidence = List.copyOf(evidence);
        alternatives = Set.copyOf(alternatives);
    }

    public boolean ambiguous() {
        return !alternatives.isEmpty();
    }
}