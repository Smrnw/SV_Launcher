package com.smrnw.svlauncher;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.ContentObserver;
import android.database.Cursor;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.TextUtils;
import android.view.View;
import android.widget.TextView;

/**
 * SV Cleaner's status next to the date: a coloured dot and one word on a matte
 * plate ("All good", "Time to clean up", ...). The plate is a button that opens
 * SV Cleaner.
 *
 * SV Cleaner publishes a one-row status at {@link #URI} and announces every change
 * on it, so the plate follows a cleaning as it starts and ends. A slow timer covers
 * memory filling up, which happens without an announcement. Without SV Cleaner the
 * query returns nothing and the plate stays hidden. The contract is described in
 * SV Cleaner's docs/INTEGRATION.md.
 */
final class CleanerStatus {

    static final String PACKAGE = "com.smrnw.svcleaner";
    private static final Uri URI = Uri.parse("content://com.smrnw.svcleaner.status/status");
    private static final long REFRESH_MS = 30 * 1000L;

    // Dot colours by state; the same hues the TV's own UI uses for such signals.
    private static final int GREEN = 0xFF34C759;
    private static final int YELLOW = 0xFFFFC53D;
    private static final int RED = 0xFFFF453A;
    private static final int BLUE = 0xFF4DA3FF;

    private final Activity activity;
    private final View chip;
    private final TextView text;
    private final GradientDrawable dot = new GradientDrawable();
    private boolean on;

    private final ContentObserver observer = new ContentObserver(Worker.MAIN) {
        @Override
        public void onChange(boolean selfChange) {
            refresh();
        }
    };

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            refresh();
            Worker.MAIN.postDelayed(this, REFRESH_MS);
        }
    };

    CleanerStatus(Activity activity, View chip) {
        this.activity = activity;
        this.chip = chip;
        text = chip.findViewById(R.id.cleaner_status);
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(GREEN);
        chip.findViewById(R.id.cleaner_dot).setBackground(dot);
        chip.setOnClickListener(v -> open());
    }

    static boolean installed(Context context) {
        try {
            context.getPackageManager().getPackageInfo(PACKAGE, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** Shows and follows the status while the home screen is visible; hides it otherwise. */
    void setEnabled(boolean enable) {
        if (enable == on) {
            if (on) refresh();
            return;
        }
        on = enable;
        Context app = activity.getApplicationContext();
        if (on) {
            try {
                app.getContentResolver().registerContentObserver(URI, false, observer);
            } catch (RuntimeException ignored) {
                // The timer still keeps the status fresh.
            }
            Worker.MAIN.post(tick);
        } else {
            app.getContentResolver().unregisterContentObserver(observer);
            Worker.MAIN.removeCallbacks(tick);
            hide();
        }
    }

    /** The plate is focusable, so it must give the focus back before it goes. */
    private void hide() {
        if (chip.getVisibility() == View.GONE) return;
        boolean hadFocus = chip.hasFocus();
        chip.setVisibility(View.GONE);
        if (hadFocus) {
            View settings = activity.findViewById(R.id.settings);
            if (settings != null) settings.requestFocus();
        }
    }

    private void open() {
        PackageManager pm = activity.getPackageManager();
        Intent intent = pm.getLeanbackLaunchIntentForPackage(PACKAGE);
        if (intent == null) intent = pm.getLaunchIntentForPackage(PACKAGE);
        if (intent == null) return;
        try {
            activity.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException | SecurityException ignored) {
            // Uninstalled a moment ago: the next refresh hides the plate.
        }
    }

    private void refresh() {
        Worker.bg(() -> {
            final String[] status = read();
            Worker.MAIN.post(() -> {
                if (!on) return;
                if (status == null || TextUtils.isEmpty(status[1])) {
                    hide();
                    return;
                }
                dot.setColor(colour(status[0]));
                text.setText(status[1]);
                chip.setVisibility(View.VISIBLE);
            });
        });
    }

    private static int colour(String state) {
        if ("cleaning".equals(state)) return BLUE;
        if ("high".equals(state)) return RED;
        if ("warn".equals(state)) return YELLOW;
        return GREEN;
    }

    /** {state, line}, or null if SV Cleaner is missing. */
    private String[] read() {
        try (Cursor c = activity.getContentResolver().query(URI, null, null, null, null)) {
            if (c == null || !c.moveToFirst()) return null;
            int state = c.getColumnIndex("state");
            int line = c.getColumnIndex("line");
            if (line < 0) return null;
            return new String[]{state < 0 ? "" : c.getString(state), c.getString(line)};
        } catch (RuntimeException e) {
            return null; // not installed, being updated, or an older contract
        }
    }
}
