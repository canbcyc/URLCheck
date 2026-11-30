package com.trianguloy.urlchecker.utilities;

import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Process;
import android.util.Log;

import com.trianguloy.urlchecker.BuildConfig;
import com.trianguloy.urlchecker.activities.CrashActivity;

/** Shows the details of a crash in a screen (that can be copied), instead of only "the app keeps stopping" */
public final class CrashReporter {

    private CrashReporter() {
    }

    private static boolean installed = false;

    public static void install(Context cntx) {
        if (installed) return;
        installed = true;

        var app = cntx.getApplicationContext();
        var previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            try {
                var trace = Log.getStackTraceString(throwable);
                if (trace.length() > 30000) trace = trace.substring(0, 30000);
                var header = BuildConfig.APPLICATION_ID + " " + BuildConfig.VERSION_NAME
                        + "\nAndroid " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ") "
                        + Build.MANUFACTURER + " " + Build.MODEL + "\n\n";
                app.startActivity(new Intent(app, CrashActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)
                        .putExtra(CrashActivity.EXTRA_TRACE, header + trace));
            } catch (Throwable ignored) {
                // nothing else to do
            }
            if (previous != null) {
                previous.uncaughtException(thread, throwable);
            } else {
                Process.killProcess(Process.myPid());
                System.exit(10);
            }
        });
    }
}
