package com.trianguloy.urlchecker.modules.list;

import android.content.Context;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.trianguloy.urlchecker.R;
import com.trianguloy.urlchecker.activities.ModulesActivity;
import com.trianguloy.urlchecker.dialogs.MainDialog;
import com.trianguloy.urlchecker.modules.AModuleConfig;
import com.trianguloy.urlchecker.modules.AModuleData;
import com.trianguloy.urlchecker.modules.AModuleDialog;
import com.trianguloy.urlchecker.modules.companions.TemplateUtil;
import com.trianguloy.urlchecker.url.UrlData;
import com.trianguloy.urlchecker.utilities.generics.GenericPref.StringPref;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Link templates with fixed parts and variable parts: https://www.youtube.com/watch?v={id}
 * Choose a template, type the variables (inline, no popup) and the url is built.
 */
public class TemplatesModule extends AModuleData {

    /** json array of {name, pattern} */
    public static StringPref TEMPLATES_PREF(Context cntx) {
        return new StringPref("templates_json", "[]", cntx);
    }

    /** [name, pattern] pairs */
    public static List<String[]> load(Context cntx) {
        var list = new ArrayList<String[]>();
        try {
            var array = new JSONArray(TEMPLATES_PREF(cntx).get());
            for (var i = 0; i < array.length(); i++) {
                var o = array.getJSONObject(i);
                list.add(new String[]{o.getString("name"), o.getString("pattern")});
            }
        } catch (JSONException ignored) {
        }
        return list;
    }

    public static void save(Context cntx, List<String[]> templates) {
        var array = new JSONArray();
        try {
            for (var t : templates) array.put(new JSONObject().put("name", t[0]).put("pattern", t[1]));
        } catch (JSONException ignored) {
        }
        TEMPLATES_PREF(cntx).set(array.toString());
    }

    @Override
    public String getId() {
        return "templates";
    }

    @Override
    public int getName() {
        return R.string.mTpl_name;
    }

    @Override
    public boolean isEnabledByDefault() {
        return false;
    }

    @Override
    public AModuleDialog getDialog(MainDialog cntx) {
        return new TemplatesDialog(cntx);
    }

    @Override
    public AModuleConfig getConfig(ModulesActivity cntx) {
        return new TemplatesConfig(cntx);
    }
}

class TemplatesDialog extends AModuleDialog {

    private LinearLayout buttons;
    private LinearLayout form;
    private LinearLayout fields;
    private Button apply;
    private String selectedPattern;
    private final Map<String, EditText> inputs = new HashMap<>();

    public TemplatesDialog(MainDialog dialog) {
        super(dialog);
    }

    @Override
    public int getLayoutId() {
        return R.layout.dialog_templates;
    }

    @Override
    public void onInitialize(View views) {
        buttons = views.findViewById(R.id.buttons);
        form = views.findViewById(R.id.form);
        fields = views.findViewById(R.id.fields);
        apply = views.findViewById(R.id.apply);
        apply.setOnClickListener(v -> {
            var values = new HashMap<String, String>();
            for (var entry : inputs.entrySet()) values.put(entry.getKey(), entry.getValue().getText().toString());
            setUrl(new UrlData(TemplateUtil.fill(selectedPattern, values)));
        });
    }

    @Override
    public void onDisplayUrl(UrlData urlData) {
        buttons.removeAllViews();
        var templates = TemplatesModule.load(getActivity());
        setVisibility(true);
        if (templates.isEmpty()) {
            // nothing defined yet: a shortcut to where they are created
            var add = new Button(getActivity(), null, android.R.attr.buttonBarButtonStyle);
            add.setAllCaps(false);
            add.setMinWidth(0);
            add.setText(R.string.mTpl_addFirst);
            add.setOnClickListener(v -> getActivity().startActivity(new android.content.Intent(getActivity(), com.trianguloy.urlchecker.activities.ModulesActivity.class)
                    .putExtra(com.trianguloy.urlchecker.activities.ModulesActivity.EXTRA_MODULE, "templates")));
            buttons.addView(add, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return;
        }

        for (var template : templates) {
            var b = new Button(getActivity(), null, android.R.attr.buttonBarButtonStyle);
            b.setAllCaps(false);
            b.setMinWidth(0);
            b.setText(template[0]);
            b.setOnClickListener(v -> select(template[1]));
            buttons.addView(b, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
    }

    /**
     * Shows the inline fields of a template (or applies it directly if it has no variables).
     * What is typed in the main box fills the variables: {url}/{link} get the whole text,
     * and the first other variable gets it too if it is not a link (a search word, for example).
     * If every variable is filled, the new link is built right away.
     */
    private void select(String pattern) {
        selectedPattern = pattern;
        fields.removeAllViews();
        inputs.clear();

        var variables = TemplateUtil.variables(pattern);
        if (variables.isEmpty()) {
            form.setVisibility(View.GONE);
            setUrl(new UrlData(pattern));
            return;
        }

        var typed = getUrl() == null ? "" : getUrl().trim();
        var isLink = typed.contains("://");
        var textUsed = false;
        var filled = new HashMap<String, String>();
        for (var name : variables) {
            var lower = name.toLowerCase(java.util.Locale.ROOT);
            if (!typed.isEmpty() && (lower.equals("url") || lower.equals("link"))) {
                filled.put(name, typed);
            } else if (!typed.isEmpty() && !isLink && !textUsed) {
                filled.put(name, typed);
                textUsed = true;
            }
        }

        if (filled.size() == variables.size()) {
            form.setVisibility(View.GONE);
            setUrl(new UrlData(TemplateUtil.fill(pattern, filled)));
            return;
        }

        for (var name : variables) {
            var edit = new EditText(getActivity());
            edit.setHint(name);
            edit.setSingleLine(true);
            edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
            if (filled.containsKey(name)) edit.setText(filled.get(name));
            fields.addView(edit, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            inputs.put(name, edit);
        }
        form.setVisibility(View.VISIBLE);
    }
}

class TemplatesConfig extends AModuleConfig {

    private LinearLayout list;

    public TemplatesConfig(ModulesActivity cntx) {
        super(cntx);
    }

    @Override
    public int getLayoutId() {
        return R.layout.config_templates;
    }

    @Override
    public void onInitialize(View views) {
        list = views.findViewById(R.id.list);
        var name = views.<EditText>findViewById(R.id.new_name);
        var pattern = views.<EditText>findViewById(R.id.new_pattern);
        views.findViewById(R.id.add).setOnClickListener(v -> {
            var n = name.getText().toString().trim();
            var p = pattern.getText().toString().trim();
            if (n.isEmpty() || p.isEmpty()) return;
            var templates = TemplatesModule.load(getActivity());
            templates.add(new String[]{n, p});
            TemplatesModule.save(getActivity(), templates);
            name.setText("");
            pattern.setText("");
            refresh();
        });
        refresh();
    }

    private void refresh() {
        list.removeAllViews();
        var templates = TemplatesModule.load(getActivity());
        for (var i = 0; i < templates.size(); i++) {
            var index = i;
            var template = templates.get(i);

            var row = new LinearLayout(getActivity());
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, dp(6), 0, dp(6));

            var label = new TextView(getActivity());
            label.setText(template[0] + "\n" + template[1]);
            row.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

            var delete = new Button(getActivity(), null, android.R.attr.buttonBarButtonStyle);
            delete.setText("✕");
            delete.setMinWidth(0);
            delete.setOnClickListener(v -> {
                var current = TemplatesModule.load(getActivity());
                current.remove(index);
                TemplatesModule.save(getActivity(), current);
                refresh();
            });
            row.addView(delete);
            row.setOnTouchListener(new RowGestures(row, index));
            list.addView(row);
        }
    }

    private int dp(int value) {
        return Math.round(value * getActivity().getResources().getDisplayMetrics().density);
    }

    /** replaces a row with inline editors (no popup) */
    private void edit(LinearLayout row, int index) {
        var templates = TemplatesModule.load(getActivity());
        if (index >= templates.size()) return;
        var template = templates.get(index);

        row.removeAllViews();
        row.setOrientation(LinearLayout.VERTICAL);
        row.setOnTouchListener(null);
        var name = new EditText(getActivity());
        name.setText(template[0]);
        name.setHint(R.string.mTpl_nameHint);
        name.setSingleLine(true);
        var pattern = new EditText(getActivity());
        pattern.setText(template[1]);
        pattern.setHint(R.string.mTpl_patternHint);
        pattern.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        row.addView(name);
        row.addView(pattern);

        var buttons = new LinearLayout(getActivity());
        var save = new Button(getActivity(), null, android.R.attr.buttonBarButtonStyle);
        save.setText(R.string.mTpl_save);
        save.setOnClickListener(v -> {
            var n = name.getText().toString().trim();
            var p = pattern.getText().toString().trim();
            if (n.isEmpty() || p.isEmpty()) return;
            var current = TemplatesModule.load(getActivity());
            if (index < current.size()) current.set(index, new String[]{n, p});
            TemplatesModule.save(getActivity(), current);
            refresh();
        });
        var cancel = new Button(getActivity(), null, android.R.attr.buttonBarButtonStyle);
        cancel.setText(R.string.mTpl_cancel);
        cancel.setOnClickListener(v -> refresh());
        buttons.addView(save);
        buttons.addView(cancel);
        row.addView(buttons);
    }

    /** moves a template to another position */
    private void move(int from, int to) {
        var templates = TemplatesModule.load(getActivity());
        if (from == to || from >= templates.size()) return;
        to = Math.max(0, Math.min(templates.size() - 1, to));
        templates.add(to, templates.remove(from));
        TemplatesModule.save(getActivity(), templates);
        refresh();
    }

    /** swipe to the right: edit. Long press and move: reorder */
    private class RowGestures implements View.OnTouchListener {
        private final LinearLayout row;
        private final int index;
        private float downX, downY;
        private boolean dragging, decided;
        private final Runnable longPress;

        RowGestures(LinearLayout row, int index) {
            this.row = row;
            this.index = index;
            longPress = () -> {
                dragging = true;
                row.getParent().requestDisallowInterceptTouchEvent(true);
                row.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                row.setAlpha(0.6f);
            };
        }

        @Override
        public boolean onTouch(View v, android.view.MotionEvent event) {
            var slop = android.view.ViewConfiguration.get(getActivity()).getScaledTouchSlop();
            switch (event.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    downX = event.getRawX();
                    downY = event.getRawY();
                    dragging = false;
                    decided = false;
                    row.postDelayed(longPress, android.view.ViewConfiguration.getLongPressTimeout());
                    return true;
                case android.view.MotionEvent.ACTION_MOVE: {
                    var dx = event.getRawX() - downX;
                    var dy = event.getRawY() - downY;
                    if (dragging) {
                        row.setTranslationY(dy);
                        return true;
                    }
                    if (!decided && (Math.abs(dx) > slop || Math.abs(dy) > slop)) {
                        decided = true;
                        row.removeCallbacks(longPress);
                        if (dx > dp(48) && Math.abs(dx) > Math.abs(dy)) {
                            edit(row, index);
                            return true;
                        }
                        // vertical: let the screen scroll
                        if (Math.abs(dy) >= Math.abs(dx)) return false;
                    }
                    if (decided && dx > dp(48) && Math.abs(dx) > Math.abs(dy)) {
                        edit(row, index);
                    }
                    return true;
                }
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    row.removeCallbacks(longPress);
                    if (dragging) {
                        dragging = false;
                        var center = row.getTop() + row.getHeight() / 2f + row.getTranslationY();
                        row.setTranslationY(0);
                        row.setAlpha(1f);
                        var target = index;
                        for (var i = 0; i < list.getChildCount(); i++) {
                            var other = list.getChildAt(i);
                            if (center >= other.getTop() && center <= other.getBottom()) target = i;
                        }
                        if (center < 0) target = 0;
                        if (center > list.getHeight()) target = list.getChildCount() - 1;
                        move(index, target);
                    }
                    return true;
            }
            return true;
        }
    }
}
