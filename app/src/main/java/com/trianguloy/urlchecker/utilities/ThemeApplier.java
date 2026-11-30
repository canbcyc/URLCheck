package com.trianguloy.urlchecker.utilities;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import com.trianguloy.urlchecker.R;
import com.trianguloy.urlchecker.utilities.ThemeColors.Group;
import com.trianguloy.urlchecker.utilities.ThemeColors.Slot;

/**
 * Applies the user colors (see {@link ThemeColors}) to an activity, walking its views.
 * New views (added later) are colored automatically, each view only once unless forced.
 */
public final class ThemeApplier {

    private ThemeApplier() {
    }

    private static class Palette {
        int background, text, textDim, accent, bar, barText, field, button, buttonText, divider, icon;
        float density;
    }

    private static Palette palette(Activity a, boolean dialog) {
        var theme = ThemeColors.activeTheme(a);
        var group = dialog ? Group.DIALOG : Group.APP;
        var p = new Palette();
        p.background = ThemeColors.color(a, theme, group, Slot.BACKGROUND);
        p.text = ThemeColors.color(a, theme, group, Slot.TEXT);
        p.textDim = ThemeColors.color(a, theme, group, Slot.TEXT_DIM);
        p.accent = ThemeColors.color(a, theme, group, Slot.ACCENT);
        p.bar = ThemeColors.color(a, theme, group, Slot.BAR);
        p.barText = ThemeColors.color(a, theme, group, Slot.BAR_TEXT);
        p.field = ThemeColors.color(a, theme, group, Slot.FIELD);
        p.button = ThemeColors.color(a, theme, group, Slot.BUTTON);
        p.buttonText = ThemeColors.color(a, theme, group, Slot.BUTTON_TEXT);
        p.divider = ThemeColors.color(a, theme, group, Slot.DIVIDER);
        p.icon = ThemeColors.color(a, theme, group, Slot.ICON);
        p.density = a.getResources().getDisplayMetrics().density;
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
        var p = palette(a, dialog);

        if (force) {
            applyWindow(a, p, dialog);
            // action bar
            var bar = a.getActionBar();
            if (bar != null) {
                bar.setBackgroundDrawable(new ColorDrawable(p.bar));
                var title = new SpannableString(a.getTitle() == null ? "" : a.getTitle());
                title.setSpan(new ForegroundColorSpan(p.barText), 0, title.length(), Spanned.SPAN_INCLUSIVE_INCLUSIVE);
                bar.setTitle(title);
            }
        }

        walk(a.getWindow().getDecorView(), p, force);
    }

    /** window background, status and navigation bars */
    private static void applyWindow(Activity a, Palette p, boolean dialog) {
        var window = a.getWindow();
        var decor = window.getDecorView();

        // Tint the existing background instead of replacing it: it carries the padding/insets of the window
        // (replacing it breaks how the window width and its content are shown)
        var background = decor.getBackground();
        Drawable colored;
        if (background == null) {
            colored = new ColorDrawable(p.background);
        } else {
            var state = background.getConstantState();
            colored = (state != null ? state.newDrawable() : background).mutate();
            colored.setColorFilter(p.background, PorterDuff.Mode.SRC_IN);
        }
        window.setBackgroundDrawable(colored);

        if (!dialog && Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            window.setStatusBarColor(p.bar);
            window.setNavigationBarColor(p.background);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                var flags = decor.getSystemUiVisibility();
                flags = isLight(p.bar) ? flags | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR : flags & ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    flags = isLight(p.background) ? flags | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : flags & ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                }
                decor.setSystemUiVisibility(flags);
            }
        }
    }

    private static boolean isLight(int color) {
        return (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)) > 150;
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
        var lollipop = Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP;
        var marshmallow = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M;

        if (v instanceof TextView) {
            var t = (TextView) v;
            // CompoundButton (checkbox, switch) is also a Button
            t.setTextColor(v instanceof CompoundButton || !(v instanceof Button) ? p.text : p.buttonText);
            t.setHintTextColor(p.textDim);
            t.setLinkTextColor(p.accent);
            if (marshmallow) t.setCompoundDrawableTintList(ColorStateList.valueOf(p.icon));
        }

        if (lollipop) {
            if (v instanceof EditText) {
                v.setBackgroundTintList(ColorStateList.valueOf(p.field));
            } else if (v instanceof Button && !(v instanceof CompoundButton)) {
                // flat buttons have no fill, so this only shows on the normal ones
                v.setBackgroundTintList(ColorStateList.valueOf(p.button));
            }
            if (v instanceof CompoundButton) {
                ((CompoundButton) v).setButtonTintList(ColorStateList.valueOf(p.accent));
            }
            if (v instanceof SeekBar) {
                var s = (SeekBar) v;
                s.setProgressTintList(ColorStateList.valueOf(p.accent));
                s.setThumbTintList(ColorStateList.valueOf(p.accent));
            }
        }
        if (marshmallow && v instanceof Switch) {
            var s = (Switch) v;
            s.setThumbTintList(ColorStateList.valueOf(p.accent));
            s.setTrackTintList(ColorStateList.valueOf((p.accent & 0x00FFFFFF) | 0x66000000));
        }

        if (v instanceof ImageView) {
            var image = (ImageView) v;
            if (image.getDrawable() == null) {
                // an image without source is used as a divider
                image.setBackgroundColor(p.divider);
            } else if (lollipop) {
                image.setImageTintList(ColorStateList.valueOf(p.icon));
            }
        } else if (v.getClass() == View.class) {
            // a thin plain view is a separator
            var lp = v.getLayoutParams();
            if (lp != null && lp.height > 0 && lp.height <= 2 * p.density) v.setBackgroundColor(p.divider);
        }
    }
}
