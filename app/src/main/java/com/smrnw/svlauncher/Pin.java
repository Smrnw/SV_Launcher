package com.smrnw.svlauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.os.SystemClock;
import android.text.InputFilter;
import android.text.InputType;
import android.widget.EditText;
import android.widget.Toast;

import java.security.MessageDigest;
import java.security.SecureRandom;

/**
 * Optional PIN in front of the launcher settings and of apps the user marked.
 *
 * It keeps children and guests out of things on this home screen; it is not a
 * system-wide lock. Only a salted hash of the PIN is stored.
 */
final class Pin {

    static final int MIN_LENGTH = 4;
    static final int MAX_LENGTH = 8;

    private static final int HASH_ROUNDS = 2000;
    private static final int FREE_ATTEMPTS = 5;
    private static final long LOCKOUT_MS = 30_000L;

    // Wrong guesses are counted per process: enough to make typing all 10 000
    // four-digit combinations on a remote a hopeless exercise.
    private static int failures;
    private static long lockedUntil;

    private Pin() {
    }

    static boolean isSet(Context context) {
        return !Prefs.pinHash(context).isEmpty();
    }

    /** Sets a new PIN, or removes it when {@code pin} is null. */
    static void set(Context context, String pin) {
        if (pin == null) {
            Prefs.setPin(context, "", "");
            return;
        }
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        String saltHex = hex(salt);
        Prefs.setPin(context, hash(pin, saltHex), saltHex);
    }

    static boolean isValid(String pin) {
        return pin.matches("\\d{" + MIN_LENGTH + "," + MAX_LENGTH + "}");
    }

    private static boolean matches(Context context, String pin) {
        String expected = Prefs.pinHash(context);
        String actual = hash(pin, Prefs.pinSalt(context));
        // Constant-time comparison; cheap to do properly.
        return MessageDigest.isEqual(expected.getBytes(), actual.getBytes());
    }

    /**
     * Runs {@code action} at once when no PIN is set, otherwise asks for the PIN
     * and runs it only after the right one was entered.
     */
    static void guard(final Activity activity, final Runnable action) {
        if (!isSet(activity)) {
            action.run();
            return;
        }
        final EditText input = numberField(activity);
        new AlertDialog.Builder(activity)
                .setTitle(R.string.pin_enter)
                .setView(input)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    long now = SystemClock.elapsedRealtime();
                    if (now < lockedUntil) {
                        Toast.makeText(activity, R.string.pin_wait, Toast.LENGTH_SHORT).show();
                    } else if (matches(activity, input.getText().toString())) {
                        failures = 0;
                        action.run();
                    } else {
                        if (++failures >= FREE_ATTEMPTS) lockedUntil = now + LOCKOUT_MS;
                        Toast.makeText(activity, R.string.pin_wrong, Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
    }

    /** A masked, digits-only field for PIN dialogs. */
    static EditText numberField(Context context) {
        EditText input = new EditText(context);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(MAX_LENGTH)});
        input.setSingleLine();
        return input;
    }

    private static String hash(String pin, String salt) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] value = (salt + ':' + pin).getBytes("UTF-8");
            for (int i = 0; i < HASH_ROUNDS; i++) {
                value = digest.digest(value);
            }
            return hex(value);
        } catch (Exception e) {
            // SHA-256 and UTF-8 are guaranteed on Android.
            throw new IllegalStateException(e);
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
        }
        return sb.toString();
    }
}
