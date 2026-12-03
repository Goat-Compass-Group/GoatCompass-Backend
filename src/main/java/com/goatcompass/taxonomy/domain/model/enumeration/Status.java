package com.goatcompass.taxonomy.domain.model.enumeration;

public enum Status {
    DRAFT, ACTIVE, DEPRECATED, CANDIDATE;

    public boolean isPublic() {
        return this == ACTIVE || this == DEPRECATED;
    }
}
