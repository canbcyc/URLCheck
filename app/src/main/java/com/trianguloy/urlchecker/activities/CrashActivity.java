package com.trianguloy.urlchecker.activities;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.trianguloy.urlchecker.R;

/** Shows the stack trace of a crash. Runs in its own process, so it survives the crash. */
public class CrashActivity extends Activity {

    public static final String EXTRA_TRACE = "trace";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle(R.string.crash_title);

        var trace = getIntent().getStringExtra(EXTRA_TRACE);
        if (trace == null) trace = "";
        var text = trace;

        var pad = (int) (12 * getResources().getDisplayMetrics().density);
        var root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);
        root.setFitsSystemWindows(true);

        var desc = new TextView(this);
        desc.setText(R.string.crash_desc);
        root.addView(desc);

        var buttons = new LinearLayout(this);
        var copy = new Button(this);
        copy.setText(R.string.crash_copy);
        copy.setOnClickListener(v -> {
            var clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(ClipData.newPlainText("crash", text));
            Toast.makeText(this, R.string.crash_copied, Toast.LENGTH_SHORT).show();
        });
        buttons.addView(copy, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        var share = new Button(this);
        share.setText(R.string.crash_share);
        share.setOnClickListener(v -> startActivity(Intent.createChooser(
                new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null)));
        buttons.addView(share, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        var close = new Button(this);
        close.setText(R.string.crash_close);
        close.setOnClickListener(v -> finish());
        buttons.addView(close, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        root.addView(buttons);

        var scroll = new ScrollView(this);
        var body = new TextView(this);
        body.setText(trace);
        body.setTypeface(Typeface.MONOSPACE);
        body.setTextSize(11);
        body.setTextIsSelectable(true);
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        setContentView(root);
    }
}
