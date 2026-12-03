package com.trianguloy.urlchecker.modules.list;

import android.content.Context;
import android.graphics.Typeface;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;

import com.trianguloy.urlchecker.R;
import com.trianguloy.urlchecker.activities.ModulesActivity;
import com.trianguloy.urlchecker.dialogs.MainDialog;
import com.trianguloy.urlchecker.modules.AModuleConfig;
import com.trianguloy.urlchecker.modules.AModuleData;
import com.trianguloy.urlchecker.modules.AModuleDialog;
import com.trianguloy.urlchecker.modules.companions.UrlCodec;
import com.trianguloy.urlchecker.url.UrlData;
import com.trianguloy.urlchecker.utilities.generics.GenericPref.ListStringPref;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Encodes a url into a short text (removing selected parts) and decodes it back.
 * Also has buttons to insert the removed parts in their place (scheme, www., .com...)
 */
public class CodecModule extends AModuleData {

    private static final List<String> DEFAULT_ITEMS = Arrays.asList("https://", "http://", "www.", ".com", ".net", ".org");
    private static final List<String> DEFAULT_CHECKED = Arrays.asList("https://", "http://", "www.", ".com");

    /** all the parts that can be used (shown as buttons in the dialog, as checkboxes in the config) */
    public static ListStringPref ITEMS_PREF(Context cntx) {
        return new ListStringPref("codec_items", ";", DEFAULT_ITEMS, cntx);
    }

    /** the parts removed when encoding */
    public static ListStringPref CHECKED_PREF(Context cntx) {
        return new ListStringPref("codec_checked", ";", DEFAULT_CHECKED, cntx);
    }

    /** file extensions whose dot is removed when encoding and restored when decoding */
    public static ListStringPref EXT_PREF(Context cntx) {
        return new ListStringPref("codec_ext", ";", UrlCodec.DEFAULT_EXTENSIONS, cntx);
    }

    @Override
    public String getId() {
        return "codec";
    }

    @Override
    public int getName() {
        return R.string.mCodec_name;
    }

    @Override
    public AModuleDialog getDialog(MainDialog cntx) {
        return new CodecDialog(cntx);
    }

    @Override
    public AModuleConfig getConfig(ModulesActivity cntx) {
        return new CodecConfig(cntx);
    }
}

class CodecDialog extends AModuleDialog {

    private Button btnDecode;
    private Button btnEncode;
    private LinearLayout parts;
    private List<String> items = new java.util.ArrayList<>();
    private List<String> checked = new java.util.ArrayList<>();
    private List<String> extensions = UrlCodec.DEFAULT_EXTENSIONS;

    /** domain endings (".net") that are listed but not checked: only their dot is removed */
    private List<String> keepTlds() {
        var result = new java.util.ArrayList<String>();
        for (var item : items) {
            if (item.startsWith(".") && UrlCodec.kindOf(item) == UrlCodec.Kind.HOST_SUFFIX) {
                var removed = false;
                for (var c : checked) if (c.equalsIgnoreCase(item)) removed = true;
                if (!removed) result.add(item);
            }
        }
        return result;
    }

    public CodecDialog(MainDialog dialog) {
        super(dialog);
    }

    @Override
    public int getLayoutId() {
        return R.layout.dialog_codec;
    }

    @Override
    public void onInitialize(View views) {
        btnDecode = views.findViewById(R.id.decode);
        btnEncode = views.findViewById(R.id.encode);
        parts = views.findViewById(R.id.parts);

        btnDecode.setOnClickListener(v -> setUrl(new UrlData(UrlCodec.decode(getUrl(), extensions, keepTlds())).disableUpdates()));
        btnEncode.setOnClickListener(v -> setUrl(new UrlData(UrlCodec.encode(getUrl(), checked, extensions, keepTlds())).disableUpdates()));
    }

    @Override
    public void onPrepareUrl(UrlData urlData) {
        // reload the prefs (they may change from the config)
        items = UrlCodec.clean(CodecModule.ITEMS_PREF(getActivity()).get());
        checked = UrlCodec.clean(CodecModule.CHECKED_PREF(getActivity()).get());
        extensions = UrlCodec.clean(CodecModule.EXT_PREF(getActivity()).get());
    }

    @Override
    public void onDisplayUrl(UrlData urlData) {
        var encoded = UrlCodec.isEncoded(urlData.url);
        btnDecode.setEnabled(encoded);
        btnEncode.setEnabled(!encoded);

        // the insert buttons make no sense on an encoded text
        parts.removeAllViews();
        if (encoded) return;
        for (var item : items) {
            var button = new Button(getActivity(), null, android.R.attr.buttonBarButtonStyle);
            button.setAllCaps(false);
            button.setMinWidth(0);
            button.setText(item);
            // bold if the part is already in the url
            button.setTypeface(null, isPresent(urlData.url, item) ? Typeface.BOLD : Typeface.NORMAL);
            button.setOnClickListener(v -> setUrl(new UrlData(apply(getUrl(), item)).disableUpdates()));
            parts.addView(button, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
    }

    private String apply(String url, String item) {
        switch (UrlCodec.kindOf(item)) {
            case SCHEME:
                return UrlCodec.setScheme(url, item);
            case HOST_SUFFIX:
                return UrlCodec.toggleSuffix(url, item, items);
            default:
                return UrlCodec.togglePrefix(url, item);
        }
    }

    private boolean isPresent(String url, String item) {
        return UrlCodec.hasPart(url, item);
    }
}

class CodecConfig extends AModuleConfig {

    private LinearLayout list;
    private ListStringPref itemsPref;
    private ListStringPref checkedPref;

    public CodecConfig(ModulesActivity cntx) {
        super(cntx);
    }

    @Override
    public int getLayoutId() {
        return R.layout.config_codec;
    }

    @Override
    public void onInitialize(View views) {
        itemsPref = CodecModule.ITEMS_PREF(getActivity());
        checkedPref = CodecModule.CHECKED_PREF(getActivity());
        list = views.findViewById(R.id.list);

        var ext = views.<EditText>findViewById(R.id.extensions);
        var extPref = CodecModule.EXT_PREF(getActivity());
        ext.setText(String.join(",", UrlCodec.clean(extPref.get())));
        ext.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void afterTextChanged(android.text.Editable e) {
                var parts = new ArrayList<String>();
                for (var part : e.toString().split("[,;\\s]+")) {
                    var t = part.trim().replace(".", "");
                    if (!t.isEmpty()) parts.add(t);
                }
                extPref.set(parts);
            }
        });

        var edit = views.<EditText>findViewById(R.id.new_item);
        views.findViewById(R.id.add).setOnClickListener(v -> {
            var text = edit.getText().toString().trim();
            var items = UrlCodec.clean(itemsPref.get());
            if (!text.isEmpty() && !items.contains(text)) {
                items.add(text);
                itemsPref.set(items);
                edit.setText("");
                refresh();
            }
        });
        refresh();
    }

    private void refresh() {
        list.removeAllViews();
        var items = UrlCodec.clean(itemsPref.get());
        var checked = UrlCodec.clean(checkedPref.get());

        for (var item : items) {
            var row = new LinearLayout(getActivity());
            row.setOrientation(LinearLayout.HORIZONTAL);

            var check = new CheckBox(getActivity());
            check.setText(item);
            check.setChecked(checked.contains(item));
            check.setOnCheckedChangeListener((b, isChecked) -> {
                var current = UrlCodec.clean(checkedPref.get());
                current.remove(item);
                if (isChecked) current.add(item);
                checkedPref.set(current);
            });
            row.addView(check, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

            var delete = new Button(getActivity(), null, android.R.attr.buttonBarButtonStyle);
            delete.setText("✕");
            delete.setMinWidth(0);
            delete.setOnClickListener(v -> {
                var newItems = new ArrayList<>(UrlCodec.clean(itemsPref.get()));
                newItems.remove(item);
                itemsPref.set(newItems);
                var newChecked = UrlCodec.clean(checkedPref.get());
                newChecked.remove(item);
                checkedPref.set(newChecked);
                refresh();
            });
            row.addView(delete);

            list.addView(row);
        }
    }
}
