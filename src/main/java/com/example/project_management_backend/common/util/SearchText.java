package com.example.project_management_backend.common.util;

import java.util.Locale;

public final class SearchText {

    private SearchText() {
    }

    /** Lower-case "contains" pattern for LIKE ... ESCAPE '!', so % and _ typed by a user are plain text. */
    public static String toLikePattern(String search) {
        String text = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        return "%" + text.replaceAll("[!%_]", "!$0") + "%";
    }
}
