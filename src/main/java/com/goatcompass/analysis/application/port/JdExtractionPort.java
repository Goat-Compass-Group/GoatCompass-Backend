package com.goatcompass.analysis.application.port;

import com.goatcompass.analysis.domain.model.valueobject.JdExtraction;
import com.goatcompass.taxonomy.api.TaxonomyApi.CatalogDigest;
import java.util.Optional;

public interface JdExtractionPort {
    boolean isEnabled();

    Optional<JdExtraction> extract(String jdText, CatalogDigest catalog);
}
