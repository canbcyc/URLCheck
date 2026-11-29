package com.trianguloy.urlchecker.modules.list;

import static android.graphics.Typeface.BOLD;
import static android.graphics.Typeface.ITALIC;
import static android.graphics.Typeface.MONOSPACE;

import android.content.Context;
import android.text.Editable;
import android.text.Spannable;
import android.text.TextWatcher;
import android.text.style.StyleSpan;
import android.view.View;
import android.widget.EditText;

import com.trianguloy.urlchecker.R;
import com.trianguloy.urlchecker.activities.ModulesActivity;
import com.trianguloy.urlchecker.dialogs.MainDialog;
import com.trianguloy.urlchecker.modules.AModuleConfig;
import com.trianguloy.urlchecker.modules.AModuleData;
import com.trianguloy.urlchecker.modules.AModuleDialog;
import com.trianguloy.urlchecker.url.UrlData;
import com.trianguloy.urlchecker.utilities.generics.GenericPref;
import com.trianguloy.urlchecker.utilities.methods.AndroidUtils;

/** This module shows the current url and allows manual editing */
public class TextInputModule extends AModuleData {

    public static GenericPref.BoolPref MONOSPACE_PREF(Context cntx) {
        return new GenericPref.BoolPref("text_monospace", true, cntx);
    }

    @Override
    public String getId() {
        return "text";
    }

    @Override
    public int getName() {
        return R.string.mInput_name;
    }

    @Override
    public AModuleDialog getDialog(MainDialog cntx) {
        return new TextInputDialog(cntx);
    }

    @Override
    public AModuleConfig getConfig(ModulesActivity cntx) {
        return new TextInputConfig(cntx);
    }
}

class TextInputDialog extends AModuleDialog {

    private EditText txt_url;

    public TextInputDialog(MainDialog dialog) {
        super(dialog);
    }

    @Override
    public int getLayoutId() {
        return R.layout.dialog_text;
    }

    @Override
    public void onInitialize(View views) {
        txt_url = views.findViewById(R.id.url);
        if (TextInputModule.MONOSPACE_PREF(getActivity()).get()) {
            txt_url.setTypeface(MONOSPACE);
        }

        // edit inline (no popup): every change is applied as the new url
        txt_url.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                var text = s.toString();
                if (!text.equals(getUrl())) setUrl(new UrlData(text).disableUpdates());
            }
        });
    }

    @Override
    public void onDisplayUrl(UrlData urlData) {
        var current = txt_url.getText();
        // only replace the text if it changed (keeps the cursor and the keyboard while typing)
        if (!current.toString().equals(urlData.url)) {
            txt_url.setText(urlData.url);
            current = txt_url.getText();
            txt_url.setSelection(current.length());
        }
        applySpans(current, urlData.url);
    }

    /** bold host, italic query+fragment (reapplied in place, so typing is not interrupted) */
    private void applySpans(Spannable str, String rawUri) {
        for (var span : str.getSpans(0, str.length(), StyleSpan.class)) str.removeSpan(span);

        // bold host
        try {
            var start = rawUri.indexOf("://");
            if (start != -1) {
                start += 3;
                var end = rawUri.indexOf("/", start);
                if (end == -1) end = rawUri.length();

                var userinfo = rawUri.indexOf("@", start);
                if (userinfo != -1 && userinfo < end) start = userinfo + 1;

                var port = rawUri.lastIndexOf(":", end);
                if (port != -1 && port > start) end = port;

                str.setSpan(new StyleSpan(BOLD), start, end, Spannable.SPAN_INCLUSIVE_EXCLUSIVE);
            }
        } catch (Exception e) {
            AndroidUtils.assertError("Unable to set host as bold", e);
        }

        // italic query+fragment
        try {
            var start = rawUri.indexOf("?");
            if (start == -1) start = rawUri.indexOf("#");
            if (start != -1)
                str.setSpan(new StyleSpan(ITALIC), start, rawUri.length(), Spannable.SPAN_INCLUSIVE_EXCLUSIVE);
        } catch (Exception e) {
            AndroidUtils.assertError("Unable to set query+fragment as italic", e);
        }
    }
}

class TextInputConfig extends AModuleConfig {

    public TextInputConfig(ModulesActivity cntx) {
        super(cntx);
    }

    @Override
    public int getLayoutId() {
        return R.layout.config_text;
    }

    @Override
    public void onInitialize(View views) {
        TextInputModule.MONOSPACE_PREF(getActivity()).attachToSwitch(views.findViewById(R.id.chk_monospace));
    }
}