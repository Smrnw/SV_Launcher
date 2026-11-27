package com.smrnw.svlauncher;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;

/** Everything the launcher remembers between runs. */
final class Prefs {

    static final int WALLPAPER_CLOUD = 0;
    static final int WALLPAPER_OWN = 1;
    static final int WALLPAPER_OFF = 2;
    static final int WALLPAPER_BUILTIN = 3;

    /** Minutes between wallpaper changes; 0 means "only when the home screen opens". */
    static final int[] WALLPAPER_INTERVALS = {0, 1, 5, 15, 60};
    /** Extra darkening of the wallpaper, in percent, by level. */
    static final int[] WALLPAPER_DIM = {0, 25, 45, 65};

    static final int SORT_NAME = 0;
    static final int SORT_USAGE = 1;
    static final int SORT_NEWEST = 2;

    static final int MIN_COLUMNS = 4;
    static final int MAX_COLUMNS = 6;

    private static final String FILE = "launcher";
    private static final String KEY_PINNED = "pinned";
    private static final String KEY_HIDDEN = "hidden";
    private static final String KEY_RECENT = "recent";
    private static final String KEY_SHOW_RECENT = "show_recent";
    private static final String KEY_LABELS = "labels";
    private static final String KEY_FOLDERS = "folders";
    private static final String KEY_LAUNCHES = "launches";
    private static final String KEY_LOCKED = "locked";
    private static final String KEY_SORT = "sort";
    private static final String KEY_COLUMNS = "columns";
    private static final String KEY_WALLPAPER = "wallpaper";
    private static final String KEY_WALLPAPER_INTERVAL = "wallpaper_interval";
    private static final String KEY_WALLPAPER_DIM = "wallpaper_dim";
    private static final String KEY_CLOUD_THEME = "cloud_theme";
    private static final String KEY_CLOUD_PICTURE = "cloud_picture";
    private static final String KEY_STATS = "stats";
    private static final String KEY_NAV_SOUND = "nav_sound";
    private static final String KEY_CLEANER_STATUS = "cleaner_status";
    private static final String KEY_JUNK_CHECKED = "junk_checked";
    // Not part of a backup: on another TV the wizard has to run again, the
    // accessibility service is not enabled there yet.
    private static final String KEY_SETUP_DONE = "setup_done";
    // Deliberately absent from BACKUP_KEYS: a backup file must not carry the PIN.
    private static final String KEY_PIN_HASH = "pin_hash";
    private static final String KEY_PIN_SALT = "pin_salt";

    /** The settings that travel with a backup file. */
    static final HashSet<String> BACKUP_KEYS = new HashSet<>(Arrays.asList(
            KEY_PINNED, KEY_HIDDEN, KEY_RECENT, KEY_SHOW_RECENT, KEY_LABELS, KEY_FOLDERS,
            KEY_LAUNCHES, KEY_LOCKED, KEY_SORT, KEY_COLUMNS, KEY_WALLPAPER,
            KEY_WALLPAPER_INTERVAL, KEY_WALLPAPER_DIM, KEY_CLOUD_THEME, KEY_CLOUD_PICTURE,
            KEY_STATS, KEY_NAV_SOUND, KEY_CLEANER_STATUS,
            KEY_JUNK_CHECKED));

    /**
     * Grows with every write. The home screen compares it with the value it saw
     * last to find out whether the settings screen changed anything meanwhile.
     */
    static volatile int revision;

    private Prefs() {
    }

    static SharedPreferences sp(Context context) {
        return context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    // --------------------------------------------------------------------- apps

    /**
     * Pinned items in the order the user arranged them: package names, and folders
     * as "#name".
     */
    static ArrayList<String> pinned(Context context) {
        return list(context, KEY_PINNED);
    }

    static void setPinned(Context context, Collection<String> keys) {
        putLines(context, KEY_PINNED, keys);
    }

    static HashSet<String> hidden(Context context) {
        return new HashSet<>(list(context, KEY_HIDDEN));
    }

    static void setHidden(Context context, Collection<String> packages) {
        putLines(context, KEY_HIDDEN, packages);
    }

    /** Recently launched packages, newest first. */
    static ArrayList<String> recent(Context context) {
        return list(context, KEY_RECENT);
    }

    static void setRecent(Context context, Collection<String> packages) {
        putLines(context, KEY_RECENT, packages);
    }

    static boolean showRecent(Context context) {
        return sp(context).getBoolean(KEY_SHOW_RECENT, true);
    }

    static void setShowRecent(Context context, boolean show) {
        putBoolean(context, KEY_SHOW_RECENT, show);
    }

    /** Names the user gave to apps: package -> label. */
    static HashMap<String, String> labels(Context context) {
        return new HashMap<>(map(context, KEY_LABELS));
    }

    static void setLabels(Context context, Map<String, String> labels) {
        putMap(context, KEY_LABELS, labels);
    }

    /** Folders in creation order: name -> packages. */
    static LinkedHashMap<String, ArrayList<String>> folders(Context context) {
        LinkedHashMap<String, ArrayList<String>> out = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : map(context, KEY_FOLDERS).entrySet()) {
            ArrayList<String> packages = new ArrayList<>();
            for (String pkg : e.getValue().split(",")) {
                if (!pkg.isEmpty()) packages.add(pkg);
            }
            out.put(e.getKey(), packages);
        }
        return out;
    }

    static void setFolders(Context context, Map<String, ArrayList<String>> folders) {
        LinkedHashMap<String, String> flat = new LinkedHashMap<>();
        for (Map.Entry<String, ArrayList<String>> e : folders.entrySet()) {
            flat.put(e.getKey(), TextUtils.join(",", e.getValue()));
        }
        putMap(context, KEY_FOLDERS, flat);
    }

    /** How many times each package was launched from here; feeds "sort by usage". */
    static HashMap<String, Integer> launches(Context context) {
        HashMap<String, Integer> out = new HashMap<>();
        for (Map.Entry<String, String> e : map(context, KEY_LAUNCHES).entrySet()) {
            try {
                out.put(e.getKey(), Integer.parseInt(e.getValue()));
            } catch (NumberFormatException ignored) {
                // A damaged counter simply starts from zero again.
            }
        }
        return out;
    }

    static void setLaunches(Context context, Map<String, Integer> launches) {
        LinkedHashMap<String, String> flat = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> e : launches.entrySet()) {
            flat.put(e.getKey(), e.getValue().toString());
        }
        putMap(context, KEY_LAUNCHES, flat);
    }

    /** Packages that ask for the PIN before they start. */
    static HashSet<String> locked(Context context) {
        return new HashSet<>(list(context, KEY_LOCKED));
    }

    static void setLocked(Context context, Collection<String> packages) {
        putLines(context, KEY_LOCKED, packages);
    }

    static int sort(Context context) {
        return bounded(context, KEY_SORT, SORT_NAME, SORT_NEWEST, SORT_NAME);
    }

    static void setSort(Context context, int mode) {
        putInt(context, KEY_SORT, mode);
    }

    static int columns(Context context) {
        return bounded(context, KEY_COLUMNS, MIN_COLUMNS, MAX_COLUMNS, 5);
    }

    static void setColumns(Context context, int columns) {
        putInt(context, KEY_COLUMNS, columns);
    }

    /** True once the "hide nameless system apps?" question has been asked. */
    static boolean junkChecked(Context context) {
        return sp(context).getBoolean(KEY_JUNK_CHECKED, false);
    }

    static void setJunkChecked(Context context) {
        sp(context).edit().putBoolean(KEY_JUNK_CHECKED, true).apply();
    }

    /** True once the first-start wizard has been completed. */
    static boolean setupDone(Context context) {
        return sp(context).getBoolean(KEY_SETUP_DONE, false);
    }

    static void setSetupDone(Context context) {
        putBoolean(context, KEY_SETUP_DONE, true);
    }

    // ---------------------------------------------------------------- wallpaper

    static int wallpaperMode(Context context) {
        return bounded(context, KEY_WALLPAPER, WALLPAPER_CLOUD, WALLPAPER_BUILTIN, WALLPAPER_CLOUD);
    }

    static void setWallpaperMode(Context context, int mode) {
        putInt(context, KEY_WALLPAPER, mode);
    }

    /** Theme folder of the cloud collection. */
    static String cloudTheme(Context context) {
        return sp(context).getString(KEY_CLOUD_THEME, Wallpapers.DEFAULT_THEME);
    }

    /** A single picture of the theme, or "" for the whole theme. */
    static String cloudPicture(Context context) {
        return sp(context).getString(KEY_CLOUD_PICTURE, "");
    }

    static void setCloud(Context context, String theme, String picture) {
        sp(context).edit().putString(KEY_CLOUD_THEME, theme)
                .putString(KEY_CLOUD_PICTURE, picture).apply();
        revision++;
    }

    /** Index into {@link #WALLPAPER_INTERVALS}. */
    static int wallpaperInterval(Context context) {
        return bounded(context, KEY_WALLPAPER_INTERVAL, 0, WALLPAPER_INTERVALS.length - 1, 2);
    }

    static void setWallpaperInterval(Context context, int index) {
        putInt(context, KEY_WALLPAPER_INTERVAL, index);
    }

    /** Index into {@link #WALLPAPER_DIM}. */
    static int wallpaperDim(Context context) {
        return bounded(context, KEY_WALLPAPER_DIM, 0, WALLPAPER_DIM.length - 1, 0);
    }

    static void setWallpaperDim(Context context, int level) {
        putInt(context, KEY_WALLPAPER_DIM, level);
    }

    // --------------------------------------------------------------- indicators

    /** Bit mask of {@link SystemStats} indicators shown on the home screen. */
    static int statsMask(Context context) {
        return sp(context).getInt(KEY_STATS, SystemStats.ALL) & SystemStats.ALL;
    }

    static void setStatsMask(Context context, int mask) {
        putInt(context, KEY_STATS, mask & SystemStats.ALL);
    }

    /** Click sound while moving through the apps with the remote. */
    static boolean navSound(Context context) {
        return sp(context).getBoolean(KEY_NAV_SOUND, true);
    }

    static void setNavSound(Context context, boolean on) {
        putBoolean(context, KEY_NAV_SOUND, on);
    }

    /** SV Cleaner's state next to the date, if SV Cleaner is installed. */
    static boolean cleanerStatus(Context context) {
        return sp(context).getBoolean(KEY_CLEANER_STATUS, true);
    }

    static void setCleanerStatus(Context context, boolean on) {
        putBoolean(context, KEY_CLEANER_STATUS, on);
    }

    // ---------------------------------------------------------------------- pin

    /** Empty when no PIN is set. */
    static String pinHash(Context context) {
        return sp(context).getString(KEY_PIN_HASH, "");
    }

    static String pinSalt(Context context) {
        return sp(context).getString(KEY_PIN_SALT, "");
    }

    static void setPin(Context context, String hash, String salt) {
        sp(context).edit().putString(KEY_PIN_HASH, hash).putString(KEY_PIN_SALT, salt).apply();
        revision++;
    }

    // ------------------------------------------------------------------ helpers

    /** A stored number that is only trusted while it lies inside its valid range. */
    private static int bounded(Context context, String key, int min, int max, int fallback) {
        int value;
        try {
            value = sp(context).getInt(key, fallback);
        } catch (ClassCastException e) {
            return fallback; // a restored backup put something else under this key
        }
        return value < min || value > max ? fallback : value;
    }

    private static void putInt(Context context, String key, int value) {
        sp(context).edit().putInt(key, value).apply();
        revision++;
    }

    private static void putBoolean(Context context, String key, boolean value) {
        sp(context).edit().putBoolean(key, value).apply();
        revision++;
    }

    // Lists are stored as one string, a line per item; maps as "key<TAB>value"
    // lines. Package names cannot contain either separator, and free text is
    // cleaned before it gets here.
    private static ArrayList<String> list(Context context, String key) {
        ArrayList<String> out = new ArrayList<>();
        String joined = sp(context).getString(key, "");
        if (joined == null || joined.isEmpty()) return out;
        for (String s : joined.split("\n")) {
            if (!s.isEmpty()) out.add(s);
        }
        return out;
    }

    private static void putLines(Context context, String key, Collection<String> lines) {
        sp(context).edit().putString(key, TextUtils.join("\n", lines)).apply();
        revision++;
    }

    private static LinkedHashMap<String, String> map(Context context, String key) {
        LinkedHashMap<String, String> out = new LinkedHashMap<>();
        for (String line : list(context, key)) {
            int tab = line.indexOf('\t');
            if (tab > 0 && tab < line.length() - 1) {
                out.put(line.substring(0, tab), line.substring(tab + 1));
            }
        }
        return out;
    }

    private static void putMap(Context context, String key, Map<String, String> map) {
        ArrayList<String> lines = new ArrayList<>(map.size());
        for (Map.Entry<String, String> e : map.entrySet()) {
            lines.add(clean(e.getKey()) + '\t' + clean(e.getValue()));
        }
        putLines(context, key, lines);
    }

    /** Free text typed by the user, made safe for the line-based storage. */
    static String clean(String text) {
        return text.replace('\n', ' ').replace('\t', ' ').trim();
    }
}
