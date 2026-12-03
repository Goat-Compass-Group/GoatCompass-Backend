package com.goatcompass.analysis.domain.service;

import com.goatcompass.analysis.domain.model.valueobject.Mention;
import com.goatcompass.analysis.domain.model.valueobject.Segment;
import com.goatcompass.analysis.domain.model.valueobject.Term;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Dò các cụm từ điển trong văn bản đã chuẩn hoá, theo nguyên tắc chỉ nhận cụm có trong từ điển (không đoán).
 */
public final class TermMatcher {
    /** Số câu trích dẫn tối đa cho mỗi mã. */
    public static final int MAX_EVIDENCE = 3;

    private final Map<String, Set<String>> codesByPhrase = new HashMap<>();
    private final int longestPhrase;

    public TermMatcher(Collection<Term> terms) {
        int longest = 0;
        for (Term term : terms) {
            List<String> tokens = tokens(term.normalized());
            if (!tokens.isEmpty()) {
                codesByPhrase.computeIfAbsent(String.join(" ", tokens), k -> new LinkedHashSet<>()).add(term.code());
                longest = Math.max(longest, tokens.size());
            }
        }
        this.longestPhrase = longest;
    }

    /** Các mã được nhắc, theo thứ tự xuất hiện lần đầu. */
    public List<Mention> find(List<Segment> segments) {
        Map<String, Acc> byCode = new LinkedHashMap<>();
        for (int index = 0; index < segments.size(); index++) {
            Segment segment = segments.get(index);
            List<String> tokens = tokens(segment.normalized());
            int i = 0;
            while (i < tokens.size()) {
                int length = 0;
                Set<String> codes = null;
                for (int n = Math.min(longestPhrase, tokens.size() - i); n >= 1 && codes == null; n--) {
                    codes = codesByPhrase.get(String.join(" ", tokens.subList(i, i + n)));
                    length = n;
                }
                if (codes == null) {
                    i++;
                    continue;
                }
                for (String code : codes) {
                    byCode.computeIfAbsent(code, Acc::new).add(index, segment, codes);
                }
                i += length;
            }
        }
        return byCode.values().stream().map(Acc::toMention).toList();
    }

    /** Tách theo khoảng trắng; bỏ dấu chấm cuối từ ("excel." → "excel") nhưng giữ ".net", "node.js". */
    private static List<String> tokens(String normalized) {
        if (normalized == null || normalized.isBlank()) {
            return List.of();
        }
        return Arrays.stream(normalized.strip().split(" "))
                .map(t -> t.replaceAll("\\.+$", ""))
                .filter(t -> !t.isEmpty())
                .toList();
    }

    private static final class Acc {
        private final String code;
        private int firstIndex = -1;
        private final Set<String> evidence = new LinkedHashSet<>();
        private final Set<String> alternatives = new LinkedHashSet<>();
        private boolean everUnambiguous;

        Acc(String code) {
            this.code = code;
        }

        void add(int index, Segment segment, Set<String> codes) {
            if (firstIndex < 0) {
                firstIndex = index;
            }
            if (evidence.size() < MAX_EVIDENCE) {
                evidence.add(segment.original());
            }
            if (codes.size() == 1) {
                everUnambiguous = true;
            } else {
                codes.stream().filter(c -> !c.equals(code)).forEach(alternatives::add);
            }
        }

        Mention toMention() {
            return new Mention(code, firstIndex, new ArrayList<>(evidence), everUnambiguous ? Set.of() : alternatives);
        }
    }
}
