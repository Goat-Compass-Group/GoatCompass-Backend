package com.goatcompass.taxonomy.domain.model.valueobject;

import com.goatcompass.taxonomy.domain.model.enumeration.Status;
import java.util.Set;

public record KnownEntry(TaxonomyCode code, Status status, TaxonomyCode replacedBy, Set<String> names) {
    public KnownEntry {
        names = Set.copyOf(names);
    }
}
