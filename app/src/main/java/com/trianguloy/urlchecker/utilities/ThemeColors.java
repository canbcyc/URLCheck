package com.trianguloy.urlchecker.utilities;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;

import com.trianguloy.urlchecker.R;
import com.trianguloy.urlchecker.utilities.generics.GenericPref.StringPref;

/** The user-editable colors of the 3 themes (dark, light, sepia) */
public final class ThemeColors {

    private ThemeColors() {
    }

    /** Each editable color of a theme */
    public enum Slot {
        BACKGROUND("background", R.string.theme_background),
        TEXT("text", R.string.theme_text),
        TEXT_DIM("textdim", R.string.theme_textDim),
        ACCENT("accent", R.string.theme_accent),
        BAR("bar", R.string.theme_bar),
        FIELD("field", R.string.theme_field);

        public final String id;
        public final int name;

        Slot(String id, int name) {
            this.id = id;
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
                return new String[]{"#F5F5F5", "#212121", "#666666", "#10A7B5", "#DDDDDD", "#BBBBBB"};
            case SEPIA:
                return new String[]{"#E4D5C3", "#3B2F1E", "#6B5B45", "#9C121B", "#E9D8AC", "#B8A58A"};
            default:
                return new String[]{"#22262B", "#DDDDDD", "#9AA0A6", "#10A7B5", "#3D4147", "#3D4147"};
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

    public static StringPref pref(Context cntx, String theme, Slot slot) {
        return new StringPref("theme_" + theme + "_" + slot.id, defaultHex(theme, slot), cntx);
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
    public static int color(Context cntx, String theme, Slot slot) {
        var parsed = parse(pref(cntx, theme, slot).get());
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

    /** true if the theme should use the light base (dark text) */
    public static boolean isLightBase(String theme) {
        return !DARK.equals(theme);
    }
}
