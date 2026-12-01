package com.trianguloy.urlchecker.utilities;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;

import com.trianguloy.urlchecker.R;
import com.trianguloy.urlchecker.utilities.generics.GenericPref.StringPref;

/**
 * The user-editable colors: 3 themes (dark, light, sepia) x 2 groups (the app screens, and the window that opens
 * when a link is received) x {@link Slot} colors.
 */
public final class ThemeColors {

    private ThemeColors() {
    }

    /** Each part of the interface that can be colored */
    public enum Slot {
        BACKGROUND("background", R.string.theme_background),
        TEXT("text", R.string.theme_text),
        TEXT_DIM("textdim", R.string.theme_textDim),
        ACCENT("accent", R.string.theme_accent),
        BAR("bar", R.string.theme_bar),
        BAR_TEXT("bartext", R.string.theme_barText),
        FIELD("field", R.string.theme_field),
        BUTTON("button", R.string.theme_button),
        BUTTON_TEXT("buttontext", R.string.theme_buttonText),
        DIVIDER("divider", R.string.theme_divider),
        ICON("icon", R.string.theme_icon),
        /** behind selected text. Accepts #AARRGGBB: the alpha is its opacity */
        HIGHLIGHT("highlight", R.string.theme_highlight);

        public final String id;
        public final int name;

        Slot(String id, int name) {
            this.id = id;
            this.name = name;
        }
    }

    /** Where the colors apply */
    public enum Group {
        /** the activities (main screen, settings, modules...) */
        APP("", R.string.theme_groupApp),
        /** the window that opens when a link is received */
        DIALOG("dlg_", R.string.theme_groupDialog);

        public final String prefix;
        public final int name;

        Group(String prefix, int name) {
            this.prefix = prefix;
            this.name = name;
        }
    }

    public static final String DARK = "dark";
    public static final String LIGHT = "light";
    public static final String SEPIA = "sepia";
    public static final String[] THEMES = {DARK, LIGHT, SEPIA};

    /** Default colors, in the {@link Slot} order */
    private static String[] defaults(String theme) {
        switch (theme) {
            case LIGHT:
                return new String[]{"#F5F5F5", "#212121", "#666666", "#10A7B5", "#DDDDDD", "#212121", "#9E9E9E", "#DDDDDD", "#212121", "#CCCCCC", "#3D4147", "#6610A7B5"};
            case SEPIA:
                return new String[]{"#E4D5C3", "#3B2F1E", "#6B5B45", "#9C121B", "#E9D8AC", "#3B2F1E", "#B8A58A", "#E9D8AC", "#3B2F1E", "#C9B79B", "#6B5B45", "#669C121B"};
            default:
                return new String[]{"#22262B", "#DDDDDD", "#9AA0A6", "#10A7B5", "#3D4147", "#DDDDDD", "#2C3138", "#3D4147", "#DDDDDD", "#4A5057", "#10A7B5", "#6610A7B5"};
        }
    }

    /** Suggested colors: [hex, name] */
    public static final String[][] SUGGESTIONS = {
            {"#92BA4D", ""}, {"#FBCA27", ""}, {"#DDDDDD", ""}, {"#3D4147", ""}, {"#10A7B5", ""},
            {"#9C121B", ""}, {"#E4D5C3", ""}, {"#E9D8AC", ""}, {"#E20486", ""},
            {"#FF69B4", "Hot Pink"}, {"#F5F5F5", "White Smoke"}, {"#F5DEB3", "Wheat"},
    };

    public static String defaultHex(String theme, Slot slot) {
        return defaults(theme)[slot.ordinal()];
    }

    public static StringPref pref(Context cntx, String theme, Group group, Slot slot) {
        // the app group keeps the key names of the first version
        return new StringPref("theme_" + theme + "_" + group.prefix + slot.id, defaultHex(theme, slot), cntx);
    }

    /** Parses "#RRGGBB", "RRGGBB" or "#AARRGGBB". Returns null if invalid */
    public static Integer parse(String hex) {
        if (hex == null) return null;
        var h = hex.trim();
        if (!h.startsWith("#")) h = "#" + h;
        if (h.length() != 7 && h.length() != 9) return null;
        try {
            return Color.parseColor(h);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** The color of a slot (the default if the saved one is invalid) */
    public static int color(Context cntx, String theme, Group group, Slot slot) {
        var parsed = parse(pref(cntx, theme, group, slot).get());
        return parsed != null ? parsed : parse(defaultHex(theme, slot));
    }

    /** The theme currently in use (depends on the theme setting) */
    public static String activeTheme(Context cntx) {
        switch (AndroidSettings.THEME_PREF(cntx).get()) {
            case DARK:
                return DARK;
            case LIGHT:
                return LIGHT;
            case SEPIA:
                return SEPIA;
            default:
                var night = cntx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
                return night == Configuration.UI_MODE_NIGHT_NO ? LIGHT : DARK;
        }
    }
}
