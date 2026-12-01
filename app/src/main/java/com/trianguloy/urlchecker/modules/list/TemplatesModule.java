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

    /** shows the inline fields of a template (or applies it directly if it has no variables) */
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

        for (var name : variables) {
            var edit = new EditText(getActivity());
            edit.setHint(name);
            edit.setSingleLine(true);
            edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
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
            list.addView(row);
        }
    }
}
