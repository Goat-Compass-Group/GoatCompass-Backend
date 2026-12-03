package com.goatcompass.taxonomy.domain.service;

import com.goatcompass.taxonomy.domain.model.valueobject.TaxonomyCode;
import java.util.Set;
import java.util.regex.Pattern;

public final class CandidateCodes {
    static final int MAX_LENGTH = 80;
    private static final Pattern NOT_CODE = Pattern.compile("[^a-z0-9]+");

    private CandidateCodes() {
    }

    public static TaxonomyCode unique(String name, String fallback, Set<String> taken) {
        String base = slug(name);
        if (base.isEmpty()) {
            base = fallback;
        }
        String code = base;
        for (int i = 2; taken.contains(code); i++) {
            code = base + "-" + i;
        }
        return TaxonomyCode.of(code);
    }

    static String slug(String name) {
        String s = NOT_CODE.matcher(AliasNormalizer.normalize(name)).replaceAll("-");
        s = trimDashes(s);
        if (s.length() > MAX_LENGTH) {
            s = trimDashes(s.substring(0, MAX_LENGTH));
        }
        return s;
    }

    private static String trimDashes(String s) {
        int start = 0;
        int end = s.length();
        while (start < end && s.charAt(start) == '-') {
            start++;
        }
        while (end > start && s.charAt(end - 1) == '-') {
            end--;
        }
        return s.substring(start, end);
    }
}
