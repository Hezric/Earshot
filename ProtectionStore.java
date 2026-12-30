package com.hezric.headphonebadge;

import android.content.Context;
import android.content.SharedPreferences;

/** Local persistence for sound guard choices; included in managed backups. */
final class ProtectionStore {
    private static final String PREFS = "protection";
    private static final String MUTE = "muteOnDisconnect";
    private static final String LIMIT = "limitOnConnect";
    private static final String TRIGGER = "triggerPercent";
    private static final String TARGET = "targetPercent";

    private ProtectionStore() {}

    static Protection load(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        try {
            return new Protection(
                    prefs.getBoolean(MUTE, Protection.DEFAULT_MUTE),
                    prefs.getBoolean(LIMIT, Protection.DEFAULT_LIMIT),
                    prefs.getInt(TRIGGER, Protection.DEFAULT_TRIGGER),
                    prefs.getInt(TARGET, Protection.DEFAULT_TARGET));
        } catch (RuntimeException invalid) {
            return Protection.DEFAULTS;
        }
    }

    static boolean save(Context context, Protection value) {
        if (value == null) return false;
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean(MUTE, value.muteOnDisconnect)
                .putBoolean(LIMIT, value.limitOnConnect)
                .putInt(TRIGGER, value.triggerPercent)
                .putInt(TARGET, value.targetPercent)
                .commit();
    }
}
