package com.trianguloy.urlchecker.modules.list;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.trianguloy.urlchecker.R;
import com.trianguloy.urlchecker.activities.ModulesActivity;
import com.trianguloy.urlchecker.dialogs.MainDialog;
import com.trianguloy.urlchecker.modules.AModuleConfig;
import com.trianguloy.urlchecker.modules.AModuleData;
import com.trianguloy.urlchecker.modules.AModuleDialog;
import com.trianguloy.urlchecker.modules.companions.InstanceFormat;
import com.trianguloy.urlchecker.modules.companions.MacroEngine;
import com.trianguloy.urlchecker.url.UrlData;
import com.trianguloy.urlchecker.utilities.generics.GenericPref.StringPref;
import com.trianguloy.urlchecker.utilities.methods.JavaUtils.Function;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Macros: a set of steps (see {@link MacroEngine}) that is applied to the links that match a pattern.
 * They can run automatically, or from a button.
 */
public class MacrosModule extends AModuleData {

    /** A saved macro */
    static class Macro {
        String name, match, steps;
        boolean auto;
    }

    /** json array of {name, match, steps, auto} */
    public static StringPref MACROS_PREF(Context cntx) {
        return new StringPref("macros_json", "[]", cntx);
    }

    static List<Macro> load(Context cntx) {
        var list = new ArrayList<Macro>();
        try {
            var array = new JSONArray(MACROS_PREF(cntx).get());
            for (var i = 0; i < array.length(); i++) {
                var o = array.getJSONObject(i);
                var m = new Macro();
                m.name = o.getString("name");
                m.match = o.getString("match");
                m.steps = o.getString("steps");
                m.auto = o.optBoolean("auto", false);
                list.add(m);
            }
        } catch (JSONException ignored) {
        }
        return list;
    }

    static void save(Context cntx, List<Macro> macros) {
        var array = new JSONArray();
        try {
            for (var m : macros) {
                array.put(new JSONObject().put("name", m.name).put("match", m.match).put("steps", m.steps).put("auto", m.auto));
            }
        } catch (JSONException ignored) {
        }
        MACROS_PREF(cntx).set(array.toString());
    }

    /** What the macros need from the other modules */
    static MacroEngine.Hooks hooks(Context cntx) {
        return new MacroEngine.Hooks() {
            @Override
            public String instance(String url) {
                var instance = InstancesModule.pick(cntx, url);
                return instance == null ? url : InstanceFormat.redirect(url, instance);
            }

            @Override
            public String follow(String url) {
                java.net.HttpURLConnection conn = null;
                try {
                    conn = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
                    conn.setInstanceFollowRedirects(false);
                    conn.setConnectTimeout(com.trianguloy.urlchecker.utilities.methods.HttpUtils.CONNECT_TIMEOUT);
                    conn.setReadTimeout(com.trianguloy.urlchecker.utilities.methods.HttpUtils.CONNECT_TIMEOUT);
                    conn.getResponseCode();
                    var location = conn.getHeaderField("Location");
                    return location == null ? url : new java.net.URL(new java.net.URL(url), location).toExternalForm();
                } catch (Exception e) {
                    // no network or no answer: the macro continues with the same link
                    return url;
                } finally {
                    if (conn != null) conn.disconnect();
                }
            }

            @Override
            public List<String> encodeParts() {
                return com.trianguloy.urlchecker.modules.companions.UrlCodec.clean(CodecModule.CHECKED_PREF(cntx).get());
            }
        };
    }

    @Override
    public String getId() {
        return "macros";
    }

    @Override
    public int getName() {
        return R.string.mMac_name;
    }

    @Override
    public boolean isEnabledByDefault() {
        return true;
    }

    @Override
    public AModuleDialog getDialog(MainDialog cntx) {
        return new MacrosDialog(cntx);
    }

    @Override
    public AModuleConfig getConfig(ModulesActivity cntx) {
        return new MacrosConfig(cntx);
    }
}

class MacrosDialog extends AModuleDialog {

    private LinearLayout buttons;
    /** every link shown since the recording started, or null if not recording */
    private List<String> recorded = null;
    /** macro name -> the url it produced last time, to not apply an automatic macro again on its own result */
    private final Map<String, String> lastOutput = new HashMap<>();

    public MacrosDialog(MainDialog dialog) {
        super(dialog);
    }

    @Override
    public int getLayoutId() {
        return R.layout.dialog_macros;
    }

    @Override
    public void onInitialize(View views) {
        buttons = views.findViewById(R.id.buttons);
    }

    @Override
    public void onModifyUrl(UrlData urlData, Function<UrlData, Boolean> setNewUrl) {
        var url = urlData.url;
        var hooks = MacrosModule.hooks(getActivity());
        for (var macro : MacrosModule.load(getActivity())) {
            // macros that use the network only run with their button
            if (!macro.auto || MacroEngine.needsNetwork(macro.steps) || !MacroEngine.matches(macro.match, url)) continue;
            if (url.equals(lastOutput.get(macro.name))) continue;
            var result = MacroEngine.apply(url, macro.steps, hooks);
            lastOutput.put(macro.name, result);
            url = result;
        }
        if (!url.equals(urlData.url)) setNewUrl.apply(new UrlData(url));
    }

    @Override
    public void onDisplayUrl(UrlData urlData) {
        // while recording, remember each link (automatic changes and the user's ones)
        if (recorded != null && !urlData.url.equals(recorded.get(recorded.size() - 1))) recorded.add(urlData.url);
        buttons.removeAllViews();
        var hooks = MacrosModule.hooks(getActivity());
        var any = false;
        for (var macro : MacrosModule.load(getActivity())) {
            if (!MacroEngine.matches(macro.match, urlData.url)) continue;
            any = true;
            var button = new Button(getActivity(), null, android.R.attr.buttonBarButtonStyle);
            button.setAllCaps(false);
            button.setMinWidth(0);
            button.setText("▶ " + macro.name);
            button.setOnClickListener(v -> {
                var start = getUrl();
                if (!MacroEngine.needsNetwork(macro.steps)) {
                    var result = MacroEngine.apply(start, macro.steps, hooks);
                    if (!result.equals(start)) setUrl(new UrlData(result));
                    return;
                }
                // uses the network: in the background
                button.setEnabled(false);
                button.setText("… " + macro.name);
                new Thread(() -> {
                    var result = MacroEngine.apply(start, macro.steps, hooks);
                    getActivity().runOnUiThread(() -> {
                        button.setEnabled(true);
                        button.setText("▶ " + macro.name);
                        if (!result.equals(getUrl())) setUrl(new UrlData(result));
                    });
                }).start();
            });
            buttons.addView(button, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        // record / save button: after pressing record, the changes made to the link become a macro
        var record = new Button(getActivity(), null, android.R.attr.buttonBarButtonStyle);
        record.setAllCaps(false);
        record.setMinWidth(0);
        record.setText(recorded == null ? R.string.mMac_record : R.string.mMac_saveRecording);
        record.setOnClickListener(v -> {
            if (recorded == null) {
                recorded = new ArrayList<>();
                recorded.add(getUrl());
                Toast.makeText(getActivity(), R.string.mMac_recording, Toast.LENGTH_SHORT).show();
            } else {
                if (!getUrl().equals(recorded.get(recorded.size() - 1))) recorded.add(getUrl());
                var result = MacroEngine.inferChain(recorded);
                var host = result == null ? null : InstanceFormat.hostOf(result[0]);
                if (host == null) {
                    Toast.makeText(getActivity(), R.string.mMac_nothingRecorded, Toast.LENGTH_SHORT).show();
                } else {
                    var macros = MacrosModule.load(getActivity());
                    var m = new MacrosModule.Macro();
                    m.name = host + " #" + (macros.size() + 1);
                    m.match = host.startsWith("www.") ? host.substring(4) : host;
                    m.steps = result[1];
                    m.auto = false;
                    macros.add(m);
                    MacrosModule.save(getActivity(), macros);
                    Toast.makeText(getActivity(), getActivity().getString(R.string.mMac_saved, m.name), Toast.LENGTH_LONG).show();
                }
                recorded = null;
            }
            onDisplayUrl(new UrlData(getUrl()));
        });
        buttons.addView(record, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setVisibility(true);
    }
}

class MacrosConfig extends AModuleConfig {

    private LinearLayout list;
    private EditText name, match, steps;
    private Switch auto;
    private Button save;
    /** index of the macro being edited, or -1 */
    private int editing = -1;

    public MacrosConfig(ModulesActivity cntx) {
        super(cntx);
    }

    @Override
    public int getLayoutId() {
        return R.layout.config_macros;
    }

    @Override
    public void onInitialize(View views) {
        list = views.findViewById(R.id.list);
        name = views.findViewById(R.id.new_name);
        match = views.findViewById(R.id.new_match);
        steps = views.findViewById(R.id.new_steps);
        auto = views.findViewById(R.id.new_auto);
        save = views.findViewById(R.id.add);

        save.setOnClickListener(v -> {
            var macro = new MacrosModule.Macro();
            macro.name = name.getText().toString().trim();
            macro.match = match.getText().toString().trim();
            macro.steps = steps.getText().toString().trim();
            macro.auto = auto.isChecked();
            if (macro.name.isEmpty() || macro.match.isEmpty() || macro.steps.isEmpty()) return;

            var problem = MacroEngine.validate(macro.steps);
            if (problem != null) {
                Toast.makeText(getActivity(), getActivity().getString(R.string.mMac_invalid, problem), Toast.LENGTH_LONG).show();
                return;
            }

            var macros = MacrosModule.load(getActivity());
            if (editing >= 0 && editing < macros.size()) macros.set(editing, macro);
            else macros.add(macro);
            MacrosModule.save(getActivity(), macros);
            clearForm();
            refresh();
        });
        refresh();
    }

    private void clearForm() {
        editing = -1;
        name.setText("");
        match.setText("");
        steps.setText("");
        auto.setChecked(false);
        save.setText(R.string.mCodec_add);
    }

    private void refresh() {
        list.removeAllViews();
        var macros = MacrosModule.load(getActivity());
        for (var i = 0; i < macros.size(); i++) {
            var index = i;
            var macro = macros.get(i);

            var row = new LinearLayout(getActivity());
            row.setOrientation(LinearLayout.HORIZONTAL);

            // tap to edit
            var label = new TextView(getActivity());
            label.setText((macro.auto ? "⚡ " : "") + macro.name + "\n" + macro.match);
            label.setOnClickListener(v -> {
                editing = index;
                name.setText(macro.name);
                match.setText(macro.match);
                steps.setText(macro.steps);
                auto.setChecked(macro.auto);
                save.setText(R.string.mMac_save);
            });
            row.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

            var delete = new Button(getActivity(), null, android.R.attr.buttonBarButtonStyle);
            delete.setText("✕");
            delete.setMinWidth(0);
            delete.setOnClickListener(v -> {
                var current = MacrosModule.load(getActivity());
                current.remove(index);
                MacrosModule.save(getActivity(), current);
                clearForm();
                refresh();
            });
            row.addView(delete);
            list.addView(row);
        }
    }
}
