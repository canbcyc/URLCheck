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
        return false;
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
    private String currentInstance;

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
        button.setOnClickListener(v -> {
            if (currentInstance != null)
                setUrl(new UrlData(InstanceFormat.redirect(getUrl(), currentInstance)));
        });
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
            setNewUrl.apply(new UrlData(redirected));
        }
    }

    @Override
    public void onDisplayUrl(UrlData urlData) {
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
        refresh();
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
