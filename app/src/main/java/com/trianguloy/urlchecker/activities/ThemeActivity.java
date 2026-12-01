package com.trianguloy.urlchecker.activities;

import android.app.Activity;
import android.graphics.Color;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.widget.SeekBar;
import android.widget.Toast;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.trianguloy.urlchecker.R;
import com.trianguloy.urlchecker.utilities.AndroidSettings;
import com.trianguloy.urlchecker.utilities.ThemeApplier;
import com.trianguloy.urlchecker.utilities.ThemeColors;
import com.trianguloy.urlchecker.utilities.ThemeColors.Group;
import com.trianguloy.urlchecker.utilities.ThemeColors.Slot;
import com.trianguloy.urlchecker.utilities.methods.AndroidUtils;
import com.trianguloy.urlchecker.utilities.methods.LocaleUtils;

/** Theme panel: choose the theme and edit each color one by one (hex), with suggestions */
public class ThemeActivity extends Activity {

    private String editing;
    private Group group = Group.APP;
    private LinearLayout box;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AndroidSettings.setTheme(this, false);
        LocaleUtils.setLocale(this);
        setTitle(R.string.a_theme);
        AndroidUtils.configureUp(this);

        var scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        var pad = dp(12);
        box.setPadding(pad, pad, pad, pad);
        scroll.addView(box, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);

        editing = ThemeColors.activeTheme(this);
        build();
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            onBackPressed();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }

    private String themeName(String theme) {
        switch (theme) {
            case ThemeColors.LIGHT:
                return getString(R.string.spin_lightTheme);
            case ThemeColors.SEPIA:
                return getString(R.string.spin_sepiaTheme);
            default:
                return getString(R.string.spin_darkTheme);
        }
    }

    private AndroidSettings.Theme themeEnum(String theme) {
        switch (theme) {
            case ThemeColors.LIGHT:
                return AndroidSettings.Theme.LIGHT;
            case ThemeColors.SEPIA:
                return AndroidSettings.Theme.SEPIA;
            default:
                return AndroidSettings.Theme.DARK;
        }
    }

    private void build() {
        box.removeAllViews();

        // theme selector
        var themes = new LinearLayout(this);
        for (var theme : ThemeColors.THEMES) {
            var b = new Button(this, null, android.R.attr.buttonBarButtonStyle);
            b.setText(themeName(theme));
            b.setTypeface(null, theme.equals(editing) ? Typeface.BOLD : Typeface.NORMAL);
            b.setOnClickListener(v -> {
                editing = theme;
                build();
            });
            themes.addView(b, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        }
        box.addView(themes);

        // use this theme
        var use = new Button(this);
        use.setText(getString(R.string.theme_use, themeName(editing)));
        use.setOnClickListener(v -> {
            AndroidSettings.THEME_PREF(this).set(themeEnum(editing));
            AndroidSettings.markForReloading(this);
            AndroidSettings.reload(this);
        });
        box.addView(use);

        // group selector (app screens / the window that opens when a link is received)
        var groups = new LinearLayout(this);
        for (var g : Group.values()) {
            var b = new Button(this, null, android.R.attr.buttonBarButtonStyle);
            b.setText(g.name);
            b.setTypeface(null, g == group ? Typeface.BOLD : Typeface.NORMAL);
            b.setOnClickListener(v -> {
                group = g;
                build();
            });
            groups.addView(b, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        }
        box.addView(groups);

        if (group == Group.DIALOG) {
            var hint = new TextView(this);
            hint.setText(R.string.theme_dialogHint);
            box.addView(hint);
        }

        // slots
        for (var slot : Slot.values()) addSlot(slot);

        // font (applies to the whole app)
        var fontLabel = new TextView(this);
        fontLabel.setText(R.string.theme_font);
        fontLabel.setPadding(0, dp(16), 0, 0);
        box.addView(fontLabel);
        var fontRow = new LinearLayout(this);
        var importFont = new Button(this);
        importFont.setText(R.string.theme_fontImport);
        importFont.setOnClickListener(v -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), REQUEST_FONT));
        fontRow.addView(importFont);
        var resetFont = new Button(this, null, android.R.attr.buttonBarButtonStyle);
        resetFont.setText(R.string.theme_fontReset);
        resetFont.setOnClickListener(v -> {
            var file = ThemeApplier.fontFile(this);
            if (file != null) //noinspection ResultOfMethodCallIgnored
                file.delete();
            Toast.makeText(this, R.string.theme_fontRestart, Toast.LENGTH_LONG).show();
        });
        fontRow.addView(resetFont);
        box.addView(fontRow);
    }

    private static final int REQUEST_FONT = 4711;

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_FONT || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        var target = new java.io.File(getFilesDir(), "custom_font");
        try (var in = getContentResolver().openInputStream(data.getData());
             var out = new java.io.FileOutputStream(target)) {
            if (in == null) throw new java.io.IOException("No stream");
            var buffer = new byte[16384];
            int read;
            while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
        } catch (java.io.IOException e) {
            Toast.makeText(this, R.string.theme_fontError, Toast.LENGTH_LONG).show();
            return;
        }
        // applied to what is shown now, and to every screen opened from now on
        ThemeApplier.apply(this, true, false);
        Toast.makeText(this, R.string.theme_fontDone, Toast.LENGTH_LONG).show();
    }

    private GradientDrawable rounded(int color) {
        var d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(6));
        return d;
    }

    private void addSlot(Slot slot) {
        var pref = ThemeColors.pref(this, editing, group, slot);
        var theme = editing;
        var slotGroup = group;

        var label = new TextView(this);
        label.setText(slot.name);
        label.setPadding(0, dp(12), 0, 0);
        box.addView(label);

        var row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);

        var swatch = new View(this);
        row.addView(swatch, new LinearLayout.LayoutParams(dp(40), dp(40)));

        var hex = new EditText(this);
        hex.setSingleLine(true);
        hex.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        hex.setHint("#RRGGBB");
        hex.setText(pref.get());
        row.addView(hex, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        var reset = new Button(this, null, android.R.attr.buttonBarButtonStyle);
        reset.setText(R.string.theme_reset);
        reset.setOnClickListener(v -> hex.setText(ThemeColors.defaultHex(theme, slot)));
        row.addView(reset);
        box.addView(row);

        final var opacity = slot == Slot.HIGHLIGHT ? new SeekBar(this) : null;
        if (opacity != null) {
            opacity.setMax(100);
            var initial = ThemeColors.color(this, theme, slotGroup, slot);
            opacity.setProgress(Math.round(Color.alpha(initial) * 100f / 255f));
            opacity.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                    if (!fromUser) return;
                    var current = ThemeColors.parse(hex.getText().toString());
                    if (current == null) current = ThemeColors.color(ThemeActivity.this, theme, slotGroup, slot);
                    var alpha = Math.round(progress * 255f / 100f);
                    hex.setText(String.format("#%02X%06X", alpha, current & 0xFFFFFF));
                }

                @Override
                public void onStartTrackingTouch(SeekBar bar) {
                }

                @Override
                public void onStopTrackingTouch(SeekBar bar) {
                }
            });
            var opacityLabel = new TextView(this);
            opacityLabel.setText(R.string.theme_opacity);
            box.addView(opacityLabel);
            box.addView(opacity);
        }
        swatch.setTag(R.id.tag_skip_theme, Boolean.TRUE);
        swatch.setBackground(rounded(ThemeColors.color(this, theme, slotGroup, slot)));
        hex.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                var color = ThemeColors.parse(s.toString());
                if (color == null) return; // ignore invalid while typing
                var text = s.toString().trim();
                pref.set(text.startsWith("#") ? text.toUpperCase() : "#" + text.toUpperCase());
                swatch.setBackground(rounded(color));
                if (opacity != null) opacity.setProgress(Math.round(Color.alpha(color) * 100f / 255f));
                // live preview if this is the theme in use
                if (slotGroup == Group.APP && theme.equals(ThemeColors.activeTheme(ThemeActivity.this)))
                    ThemeApplier.apply(ThemeActivity.this, true, false);
            }
        });

        // suggestions
        var scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        var chips = new LinearLayout(this);
        for (var suggestion : ThemeColors.SUGGESTIONS) {
            var chip = new View(this);
            chip.setBackground(rounded(Color.parseColor(suggestion[0])));
            chip.setTag(R.id.tag_skip_theme, Boolean.TRUE);
            chip.setClickable(true);
            chip.setContentDescription(suggestion[1].isEmpty() ? suggestion[0] : suggestion[1] + " " + suggestion[0]);
            chip.setOnClickListener(v -> hex.setText(suggestion[0]));
            var params = new LinearLayout.LayoutParams(dp(36), dp(36));
            params.setMargins(dp(3), dp(3), dp(3), dp(3));
            chips.addView(chip, params);
        }
        scroll.addView(chips);
        box.addView(scroll);
    }
}
