package com.smrnw.svlauncher;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.Iterator;
import java.util.Map;

/**
 * Saves the launcher settings to a JSON file in the app folder on shared storage
 * and reads them back, e.g. to move a setup to another TV. The PIN never goes
 * into the file.
 */
final class Backup {

    private static final String FILE_NAME = "sv-launcher-backup.json";
    private static final int FORMAT = 1;
    private static final int MAX_BYTES = 1024 * 1024;

    private Backup() {
    }

    /** Where the backup lives; null when shared storage is not available. */
    static File file(Context context) {
        try {
            File dir = context.getExternalFilesDir("backup");
            return dir == null ? null : new File(dir, FILE_NAME);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Writes the backup file. Call off the main thread. */
    static boolean save(Context context) {
        File file = file(context);
        if (file == null) return false;
        try {
            JSONObject values = new JSONObject();
            for (Map.Entry<String, ?> e : Prefs.sp(context).getAll().entrySet()) {
                Object value = e.getValue();
                if (Prefs.BACKUP_KEYS.contains(e.getKey()) && isSupported(value)) {
                    values.put(e.getKey(), value);
                }
            }
            JSONObject root = new JSONObject();
            root.put("format", FORMAT);
            root.put("settings", values);
            try (FileOutputStream out = new FileOutputStream(file)) {
                out.write(root.toString(2).getBytes("UTF-8"));
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Replaces the current settings with the ones from the backup file. Only known
     * keys with values of the expected kind are taken: the file sits on shared
     * storage, so it is treated as untrusted input. Call off the main thread.
     */
    static boolean restore(Context context) {
        File file = file(context);
        if (file == null || !file.isFile() || file.length() > MAX_BYTES) return false;
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream((int) file.length());
            try (FileInputStream in = new FileInputStream(file)) {
                byte[] buf = new byte[8 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) bytes.write(buf, 0, n);
            }
            JSONObject root = new JSONObject(bytes.toString("UTF-8"));
            if (root.optInt("format") != FORMAT) return false;
            JSONObject values = root.getJSONObject("settings");

            SharedPreferences sp = Prefs.sp(context);
            SharedPreferences.Editor editor = sp.edit();
            for (String key : Prefs.BACKUP_KEYS) editor.remove(key);
            for (Iterator<String> it = values.keys(); it.hasNext(); ) {
                String key = it.next();
                if (!Prefs.BACKUP_KEYS.contains(key)) continue;
                Object value = values.get(key);
                if (value instanceof String) {
                    editor.putString(key, (String) value);
                } else if (value instanceof Boolean) {
                    editor.putBoolean(key, (Boolean) value);
                } else if (value instanceof Integer) {
                    editor.putInt(key, (Integer) value);
                }
            }
            editor.apply();
            Prefs.revision++;
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean isSupported(Object value) {
        return value instanceof String || value instanceof Boolean || value instanceof Integer;
    }
}
