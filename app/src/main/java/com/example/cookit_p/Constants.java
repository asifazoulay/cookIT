package com.example.cookit_p;

public final class Constants {
    private Constants() {}

    public static final String[] CATEGORIES = {
            "ארוחת בוקר", "ארוחת צהריים", "ארוחת ערב", "קינוחים", "חטיפים", "סלטים", "מרקים"
    };

    /** Max prep-time filter options (minutes); 0 means "any". */
    public static final int[] TIME_FILTERS = {0, 15, 30, 60};

    public static final String EXTRA_RECIPE_ID = "recipe_id";
    public static final String EXTRA_RECIPE_JSON = "recipe_json";
}
