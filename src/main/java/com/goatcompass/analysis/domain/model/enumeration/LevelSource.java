package com.goatcompass.analysis.domain.model.enumeration;

public enum LevelSource {
    JD,
    OCCUPATION,
    DEFAULT;

    /** Mức mặc định khi JD nhắc tới một kỹ năng: "Làm được việc". */
    public static final int DEFAULT_LEVEL = 2;
}