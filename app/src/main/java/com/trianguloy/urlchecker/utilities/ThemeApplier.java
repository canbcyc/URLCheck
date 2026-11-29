package com.trianguloy.urlchecker.utilities;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.Switch;
import android.widget.TextView;

import com.trianguloy.urlchecker.R;
import com.trianguloy.urlchecker.utilities.ThemeColors.Slot;

/**
 * Applies the user colors (see {@link ThemeColors}) to an activity, walking its views.
 * New views (added later) are colored automatically, each view only once unless forced.
 */
public final class ThemeApplier {

    private ThemeApplier() {
    }

    private static class Palette {
        int background, text, textDim, accent, bar, field;
    }

    private static Palette palette(Activity a) {
        var theme = ThemeColors.activeTheme(a);
        var p = new Palette();
        p.background = ThemeColors.color(a, theme, Slot.BACKGROUND);
        p.text = ThemeColors.color(a, theme, Slot.TEXT);
        p.textDim = ThemeColors.color(a, theme, Slot.TEXT_DIM);
        p.accent = ThemeColors.color(a, theme, Slot.ACCENT);
        p.bar = ThemeColors.color(a, theme, Slot.BAR);
        p.field = ThemeColors.color(a, theme, Slot.FIELD);
        return p;
    }

    /** Call after setting the activity theme (in onCreate). Colors the activity once it is created, and every new view after */
    public static void install(Activity a, boolean dialog) {
        new Handler(Looper.getMainLooper()).post(() -> {
            if (a.isFinishing() || a.isDestroyed()) return;
            apply(a, true, dialog);
            a.getWindow().getDecorView().getViewTreeObserver().addOnGlobalLayoutListener(() -> apply(a, false, dialog));
        });
    }

    /** Colors the activity now. If force, already colored views are colored again (use it after changing a color) */
    public static void apply(Activity a, boolean force, boolean dialog) {
        var p = palette(a);

        if (force) {
            // window background
            if (dialog) {
                var bg = new GradientDrawable();
                bg.setColor(p.background);
                bg.setCornerRadius(12 * a.getResources().getDisplayMetrics().density);
                a.getWindow().setBackgroundDrawable(bg);
            } else {
                a.getWindow().setBackgroundDrawable(new ColorDrawable(p.background));
            }
            // action bar
            var bar = a.getActionBar();
            if (bar != null) bar.setBackgroundDrawable(new ColorDrawable(p.bar));
        }

        walk(a.getWindow().getDecorView(), p, force);
    }

    private static void walk(View v, Palette p, boolean force) {
        if (force || v.getTag(R.id.tag_themed) == null) {
            style(v, p);
            v.setTag(R.id.tag_themed, Boolean.TRUE);
        }
        if (v instanceof ViewGroup) {
            var group = (ViewGroup) v;
            for (var i = 0; i < group.getChildCount(); i++) walk(group.getChildAt(i), p, force);
        }
    }

    private static void style(View v, Palette p) {
        if (v instanceof TextView) {
            var t = (TextView) v;
            t.setTextColor(v instanceof Button ? p.accent : p.text);
            t.setHintTextColor(p.textDim);
            t.setLinkTextColor(p.accent);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            if (v instanceof EditText) {
                v.setBackgroundTintList(ColorStateList.valueOf(p.field));
            }
            if (v instanceof CompoundButton) {
                ((CompoundButton) v).setButtonTintList(ColorStateList.valueOf(p.accent));
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && v instanceof Switch) {
            ((Switch) v).setThumbTintList(ColorStateList.valueOf(p.accent));
        }
    }
}
