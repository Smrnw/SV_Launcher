package com.smrnw.svlauncher;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Build;
import android.view.View;
import android.view.WindowManager;

import java.util.ArrayList;
import java.util.Calendar;

/** One schedule for the launcher windows and the optional TV-wide dimmer. */
final class NightMode {
    static final String SCHEDULE = "scheduled", FROM = "from", UNTIL = "until", LEVEL = "level";
    private static NightMode instance;
    private final Context app;
    final SharedPreferences prefs;
    private final ArrayList<Runnable> listeners = new ArrayList<>();
    private boolean listening;
    private AccessibilityService service;
    private View shade;
    int percent = 100;
    boolean active;

    static NightMode get(Context context) {
        if (instance == null) instance = new NightMode(context.getApplicationContext());
        return instance;
    }

    private NightMode(Context app) {
        this.app = app;
        prefs = app.getSharedPreferences("night_mode", Context.MODE_PRIVATE);
    }

    boolean scheduled() { return prefs.getBoolean(SCHEDULE, false); }
    int level() { return prefs.getInt(LEVEL, 50); }
    int time(String key) { return prefs.getInt(key, FROM.equals(key) ? 22 * 60 : 7 * 60); }
    boolean coversOtherApps() { return shade != null; }

    void watch(Runnable listener) { listeners.add(listener); refresh(); }
    void unwatch(Runnable listener) { listeners.remove(listener); refresh(); }

    void bind(AccessibilityService next) {
        if (service != next) removeShade();
        service = next;
        refresh();
    }

    void setScheduled(boolean on) {
        prefs.edit().putBoolean(SCHEDULE, on).remove("manual").remove("expires").apply();
        refresh();
    }

    void setValue(String key, int value) {
        SharedPreferences.Editor change = prefs.edit().putInt(key, value);
        if (!LEVEL.equals(key) && scheduled()) change.remove("manual").remove("expires");
        change.apply();
        refresh();
    }

    void toggle() {
        refresh();
        Calendar now = Calendar.getInstance();
        long expires = scheduled() ? Math.min(next(now, time(FROM)), next(now, time(UNTIL)))
                : Long.MAX_VALUE;
        prefs.edit().putBoolean("manual", !active).putLong("expires", expires).apply();
        refresh();
    }

    private static long next(Calendar now, int minute) {
        Calendar edge = (Calendar) now.clone();
        edge.set(Calendar.HOUR_OF_DAY, minute / 60);
        edge.set(Calendar.MINUTE, minute % 60);
        edge.set(Calendar.SECOND, 0);
        edge.set(Calendar.MILLISECOND, 0);
        if (!edge.after(now)) edge.add(Calendar.DATE, 1);
        return edge.getTimeInMillis();
    }

    private final BroadcastReceiver clock = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_TIME_CHANGED.equals(intent.getAction())
                    || Intent.ACTION_TIMEZONE_CHANGED.equals(intent.getAction())) {
                prefs.edit().remove("manual").remove("expires").apply();
            }
            refresh(false);
        }
    };

    private void refresh() { refresh(true); }

    private void refresh(boolean force) {
        boolean wasActive = active;
        int previous = percent;
        boolean auto = scheduled();
        boolean needClock = auto && (service != null || !listeners.isEmpty());
        if (needClock != listening) {
            if (needClock) {
                IntentFilter filter = new IntentFilter(Intent.ACTION_TIME_TICK);
                filter.addAction(Intent.ACTION_TIME_CHANGED);
                filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
                filter.addAction(Intent.ACTION_SCREEN_ON);
                app.registerReceiver(clock, filter);
            } else app.unregisterReceiver(clock);
            listening = needClock;
        }
        active = false;
        if (auto) {
            Calendar now = Calendar.getInstance();
            int minute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
            int start = time(FROM), end = time(UNTIL);
            active = start < end ? minute >= start && minute < end : minute >= start || minute < end;
        }
        if (System.currentTimeMillis() < prefs.getLong("expires", 0))
            active = prefs.getBoolean("manual", active);

        percent = active ? level() : 100;
        if (!force && wasActive == active && previous == percent) return;
        updateShade();
        for (Runnable listener : listeners) listener.run();
    }

    private void removeShade() {
        if (shade != null) {
            ((WindowManager) service.getSystemService(Context.WINDOW_SERVICE)).removeViewImmediate(shade);
            shade = null;
        }
    }

    private void updateShade() {
        if (service == null || percent == 100 || Build.VERSION.SDK_INT < 22) {
            removeShade();
            return;
        }
        if (shade == null) {
            View view = new View(service);
            view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            WindowManager.LayoutParams p = new WindowManager.LayoutParams(-1, -1,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT);
            p.setTitle("SV Launcher Night Mode");
            try {
                ((WindowManager) service.getSystemService(Context.WINDOW_SERVICE)).addView(view, p);
                shade = view;
            } catch (WindowManager.BadTokenException | SecurityException ignored) {
                return; // Local launcher windows still dim if the firmware refuses this window.
            }
        }
        shade.setBackgroundColor(color());
    }

    int color() { return Color.argb(Math.round(255 * (100 - percent) / 100f), 0, 0, 0); }
}
