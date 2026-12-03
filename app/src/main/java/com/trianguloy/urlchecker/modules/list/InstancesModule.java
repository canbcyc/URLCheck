package com.trianguloy.urlchecker.modules.list;

import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.trianguloy.urlchecker.R;
import com.trianguloy.urlchecker.activities.ModulesActivity;
import com.trianguloy.urlchecker.dialogs.MainDialog;
import com.trianguloy.urlchecker.modules.AModuleConfig;
import com.trianguloy.urlchecker.modules.AModuleData;
import com.trianguloy.urlchecker.modules.AModuleDialog;
import com.trianguloy.urlchecker.modules.companions.InstanceFormat;
import com.trianguloy.urlchecker.modules.companions.InstanceStore;
import com.trianguloy.urlchecker.url.UrlData;
import com.trianguloy.urlchecker.utilities.generics.GenericPref.BoolPref;
import com.trianguloy.urlchecker.utilities.generics.GenericPref.StringPref;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Random;
import com.trianguloy.urlchecker.utilities.methods.JavaUtils.Function;

/**
 * Redirects links of a site (x.com) to one of the imported instances (nitter.net).
 * Any number of sites, each with its own imported list.
 */
public class InstancesModule extends AModuleData {

    public static BoolPref AUTO_PREF(Context cntx) {
        return new BoolPref("inst_auto", false, cntx);
    }

    public static BoolPref RANDOM_PREF(Context cntx) {
        return new BoolPref("inst_random", true, cntx);
    }

    /** An instance for the url (random or first, depending on the setting), or null if there is none */
    public static String pick(Context cntx, String url) {
        var store = new InstanceStore(cntx);
        var host = InstanceFormat.hostOf(url);
        var source = InstanceFormat.findSource(store.sources(), host);
        if (source == null) return null;
        var instances = store.load(source);
        if (instances.isEmpty()) return null;
        if (!RANDOM_PREF(cntx).get()) return instances.get(0);
        return instances.get(new Random().nextInt(instances.size()));
    }

    public static StringPref HISTORY_PREF(Context cntx) {
        return new StringPref("inst_history", "[]", cntx);
    }

    /** The last redirected links: {original, redirected, time}. Newest first */
    public static List<String[]> history(Context cntx) {
        var result = new ArrayList<String[]>();
        try {
            var array = new JSONArray(HISTORY_PREF(cntx).get());
            for (var i = 0; i < array.length(); i++) {
                var o = array.getJSONObject(i);
                result.add(new String[]{o.getString("original"), o.getString("redirected"), o.optString("time", "")});
            }
        } catch (JSONException ignored) {
        }
        return result;
    }

    /** Keeps the link that was redirected, in case the instance fails and the original is needed */
    public static void remember(Context cntx, String original, String redirected) {
        var items = history(cntx);
        // the same redirection again: just move it first
        for (var i = items.size() - 1; i >= 0; i--)
            if (items.get(i)[1].equals(redirected)) items.remove(i);
        items.add(0, new String[]{original, redirected, java.text.DateFormat.getDateTimeInstance().format(new java.util.Date())});
        while (items.size() > 10) items.remove(items.size() - 1);
        var array = new JSONArray();
        try {
            for (var item : items)
                array.put(new JSONObject().put("original", item[0]).put("redirected", item[1]).put("time", item[2]));
        } catch (JSONException ignored) {
        }
        HISTORY_PREF(cntx).set(array.toString());
    }

    /** where [url] is: the instance it is on ({source, index, original}), or null */
    public static Object[] findCurrent(Context cntx, String url) {
        var store = new InstanceStore(cntx);
        for (var source : store.sources()) {
            var instances = store.load(source);
            for (var i = 0; i < instances.size(); i++) {
                var original = InstanceFormat.original(url, source, instances.get(i));
                if (original != null) return new Object[]{source, i, original};
            }
        }
        return null;
    }

    @Override
    public String getId() {
        return "instances";
    }

    @Override
    public int getName() {
        return R.string.mInst_name;
    }

    @Override
    public boolean isEnabledByDefault() {
        return true;
    }

    @Override
    public AModuleDialog getDialog(MainDialog cntx) {
        return new InstancesDialog(cntx);
    }

    @Override
    public AModuleConfig getConfig(ModulesActivity cntx) {
        return new InstancesConfig(cntx);
    }
}

class InstancesDialog extends AModuleDialog {

    private static final Random RANDOM = new Random();

    private InstanceStore store;
    private Button button;
    private Button prev;
    private Button next;
    private String currentInstance;
    /** when the shown link is already on an instance: {source, index, original} */
    private Object[] onInstance;

    public InstancesDialog(MainDialog dialog) {
        super(dialog);
    }

    @Override
    public int getLayoutId() {
        return R.layout.dialog_instances;
    }

    @Override
    public void onInitialize(View views) {
        store = new InstanceStore(getActivity());
        button = views.findViewById(R.id.instance);
        prev = views.findViewById(R.id.prev);
        next = views.findViewById(R.id.next);
        button.setOnClickListener(v -> {
            if (currentInstance != null) go(getUrl(), InstanceFormat.redirect(getUrl(), currentInstance));
        });
        prev.setOnClickListener(v -> step(-1));
        next.setOnClickListener(v -> step(1));
    }

    /** sets the new link, remembering where it came from */
    private void go(String original, String redirected) {
        if (redirected == null || redirected.equals(original)) return;
        InstancesModule.remember(getActivity(), original, redirected);
        setUrl(new UrlData(redirected));
    }

    /** moves to the previous (-1) or next (1) instance of the site */
    private void step(int direction) {
        if (onInstance == null) return;
        var instances = store.load((String) onInstance[0]);
        if (instances.isEmpty()) return;
        var index = ((int) onInstance[1] + direction + instances.size()) % instances.size();
        var original = (String) onInstance[2];
        go(original, InstanceFormat.redirect(original, instances.get(index)));
    }

    /** picks an instance for the url, or null if the site is not registered */
    private String pick(String url) {
        var host = InstanceFormat.hostOf(url);
        var source = InstanceFormat.findSource(store.sources(), host);
        if (source == null) return null;
        var instances = store.load(source);
        if (instances.isEmpty()) return null;

        if (!InstancesModule.RANDOM_PREF(getActivity()).get()) return instances.get(0);
        // random, avoiding the current host if possible
        for (var attempt = 0; attempt < 5; attempt++) {
            var candidate = instances.get(RANDOM.nextInt(instances.size()));
            if (instances.size() == 1 || !host.equalsIgnoreCase(InstanceFormat.hostOf(InstanceFormat.redirect(url, candidate))))
                return candidate;
        }
        return instances.get(0);
    }

    @Override
    public void onModifyUrl(UrlData urlData, Function<UrlData, Boolean> setNewUrl) {
        if (!InstancesModule.AUTO_PREF(getActivity()).get()) return;
        var instance = pick(urlData.url);
        if (instance == null) return;
        // only if it actually changes the host (avoids loops when the instance is the same site)
        var redirected = InstanceFormat.redirect(urlData.url, instance);
        if (InstanceFormat.hostOf(redirected) != null && !InstanceFormat.hostOf(redirected).equalsIgnoreCase(InstanceFormat.hostOf(urlData.url))) {
            InstancesModule.remember(getActivity(), urlData.url, redirected);
            setNewUrl.apply(new UrlData(redirected));
        }
    }

    @Override
    public void onDisplayUrl(UrlData urlData) {
        // already on an instance: arrows to move between them
        onInstance = InstancesModule.findCurrent(getActivity(), urlData.url);
        if (onInstance != null) {
            currentInstance = null;
            var count = store.load((String) onInstance[0]).size();
            setVisibility(true);
            prev.setVisibility(count > 1 ? View.VISIBLE : View.GONE);
            next.setVisibility(count > 1 ? View.VISIBLE : View.GONE);
            button.setClickable(false);
            button.setText(getActivity().getString(R.string.mInst_on, InstanceFormat.hostOf(urlData.url), (int) onInstance[1] + 1, count));
            return;
        }

        prev.setVisibility(View.GONE);
        next.setVisibility(View.GONE);
        button.setClickable(true);
        currentInstance = pick(urlData.url);
        if (currentInstance == null) {
            setVisibility(false);
            return;
        }
        setVisibility(true);
        button.setText(getActivity().getString(R.string.mInst_use, InstanceFormat.hostOf(InstanceFormat.redirect(urlData.url, currentInstance))));
    }
}

class InstancesConfig extends AModuleConfig {

    private InstanceStore store;
    private LinearLayout list;
    private EditText source;

    public InstancesConfig(ModulesActivity cntx) {
        super(cntx);
    }

    @Override
    public int getLayoutId() {
        return R.layout.config_instances;
    }

    @Override
    public void onInitialize(View views) {
        var activity = (ModulesActivity) getActivity();
        store = new InstanceStore(activity);
        list = views.findViewById(R.id.list);
        source = views.findViewById(R.id.source);

        InstancesModule.AUTO_PREF(activity).attachToSwitch(views.findViewById(R.id.chk_auto));
        InstancesModule.RANDOM_PREF(activity).attachToSwitch(views.findViewById(R.id.chk_random));

        views.findViewById(R.id.import_list).setOnClickListener(v -> {
            var intent = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*");
            var code = activity.getResultCodeInjector().registerActivityResult((resultCode, data) -> {
                if (resultCode == android.app.Activity.RESULT_OK && data != null && data.getData() != null)
                    importFrom(data.getData());
            });
            activity.startActivityForResult(intent, code);
        });
        history = views.findViewById(R.id.history);
        refresh();
    }

    private LinearLayout history;

    private void refreshHistory() {
        history.removeAllViews();
        var items = InstancesModule.history(getActivity());
        if (items.isEmpty()) {
            var empty = new TextView(getActivity());
            empty.setText(R.string.mInst_historyEmpty);
            history.addView(empty);
            return;
        }
        for (var item : items) {
            var row = new LinearLayout(getActivity());
            row.setOrientation(LinearLayout.HORIZONTAL);

            var label = new TextView(getActivity());
            label.setText(item[1] + "\n← " + item[0] + (item[2].isEmpty() ? "" : "\n" + item[2]));
            label.setTextSize(12);
            label.setTextIsSelectable(true);
            row.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

            var copy = new Button(getActivity(), null, android.R.attr.buttonBarButtonStyle);
            copy.setText("⧉");
            copy.setMinWidth(0);
            copy.setContentDescription(getActivity().getString(R.string.mInst_copyOriginal));
            copy.setOnClickListener(v -> {
                var clipboard = (android.content.ClipboardManager) getActivity().getSystemService(Context.CLIPBOARD_SERVICE);
                if (clipboard != null) {
                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("", item[0]));
                    Toast.makeText(getActivity(), R.string.mInst_copied, Toast.LENGTH_SHORT).show();
                }
            });
            row.addView(copy);

            var open = new Button(getActivity(), null, android.R.attr.buttonBarButtonStyle);
            open.setText("↗");
            open.setMinWidth(0);
            open.setContentDescription(getActivity().getString(R.string.mInst_openOriginal));
            open.setOnClickListener(v -> {
                try {
                    getActivity().startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(item[0])));
                } catch (RuntimeException e) {
                    Toast.makeText(getActivity(), R.string.toast_noApp, Toast.LENGTH_SHORT).show();
                }
            });
            row.addView(open);
            history.addView(row);
        }
    }

    private void importFrom(Uri uri) {
        var activity = getActivity();
        var typedSource = source.getText().toString();
        var fileName = displayName(uri);
        var fallback = typedSource.trim().isEmpty() ? fileName : typedSource;

        // background: lists may be big
        new Thread(() -> {
            try (InputStream in = activity.getContentResolver().openInputStream(uri)) {
                if (in == null) throw new IOException("No stream");
                var out = new ByteArrayOutputStream();
                var buffer = new byte[16384];
                int read;
                while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
                var counts = store.importText(out.toString(StandardCharsets.UTF_8.name()), fallback);

                var total = 0;
                for (var c : counts.values()) total += c;
                var message = activity.getString(R.string.mInst_imported, counts.size(), total);
                activity.runOnUiThread(() -> {
                    Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
                    refresh();
                });
            } catch (IOException e) {
                activity.runOnUiThread(() -> Toast.makeText(activity, R.string.mInst_error, Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    /** file name without extension */
    private String displayName(Uri uri) {
        String name = "";
        try (Cursor cursor = getActivity().getContentResolver().query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                var index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index != -1) name = cursor.getString(index);
            }
        } catch (Exception ignored) {
        }
        var dot = name.lastIndexOf('.');
        // "x.com.txt" -> "x.com", "list.txt" -> "list" (use the Source field to set the real one)
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private void refresh() {
        refreshHistory();
        list.removeAllViews();
        for (var site : store.sources()) {
            var row = new LinearLayout(getActivity());
            row.setOrientation(LinearLayout.HORIZONTAL);

            var label = new TextView(getActivity());
            List<String> instances = store.load(site);
            label.setText(site + " (" + instances.size() + ")");
            row.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

            var delete = new Button(getActivity(), null, android.R.attr.buttonBarButtonStyle);
            delete.setText("✕");
            delete.setMinWidth(0);
            delete.setOnClickListener(v -> {
                store.delete(site);
                refresh();
            });
            row.addView(delete);
            list.addView(row);
        }
    }
}
