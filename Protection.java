package com.hezric.headphonebadge;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Sound guard choices shared by runtime checks and managed backups. */
final class Protection {
    static final boolean DEFAULT_MUTE = true;
    static final boolean DEFAULT_LIMIT = true;
    static final int DEFAULT_TRIGGER = 100;
    static final int DEFAULT_TARGET = 20;
    static final int MIN_TRIGGER = 60;
    static final int MAX_TRIGGER = 100;
    static final int MIN_TARGET = 0;
    static final int MAX_TARGET = 50;
    static final boolean DEFAULT_CAP = false;
    static final int DEFAULT_CAP_PERCENT = 60;
    static final int MIN_CAP = 20;
    static final int MAX_CAP = 90;
    static final int CAP_STEP = 5;
    static final Protection DEFAULTS = new Protection(
            DEFAULT_MUTE, DEFAULT_LIMIT, DEFAULT_TRIGGER, DEFAULT_TARGET,
            DEFAULT_CAP, DEFAULT_CAP_PERCENT);
    private static final Set<String> LEGACY_FIELDS = Set.of(
            "muteOnDisconnect", "limitOnConnect", "triggerPercent", "targetPercent");
    private static final Set<String> FIELDS = Set.of(
            "muteOnDisconnect", "limitOnConnect", "triggerPercent", "targetPercent",
            "capOnBluetooth", "capPercent");

    final boolean muteOnDisconnect;
    final boolean limitOnConnect;
    final int triggerPercent;
    final int targetPercent;
    final boolean capOnBluetooth;
    final int capPercent;

    Protection(boolean muteOnDisconnect, boolean limitOnConnect,
               int triggerPercent, int targetPercent,
               boolean capOnBluetooth, int capPercent) {
        if (triggerPercent < MIN_TRIGGER || triggerPercent > MAX_TRIGGER)
            throw new IllegalArgumentException("invalid trigger percent");
        if (targetPercent < MIN_TARGET || targetPercent > MAX_TARGET)
            throw new IllegalArgumentException("invalid target percent");
        if (capPercent < MIN_CAP || capPercent > MAX_CAP || capPercent % CAP_STEP != 0)
            throw new IllegalArgumentException("invalid cap percent");
        this.muteOnDisconnect = muteOnDisconnect;
        this.limitOnConnect = limitOnConnect;
        this.triggerPercent = triggerPercent;
        this.targetPercent = targetPercent;
        this.capOnBluetooth = capOnBluetooth;
        this.capPercent = capPercent;
    }

    Protection withMute(boolean value) {
        return new Protection(value, limitOnConnect, triggerPercent, targetPercent,
                capOnBluetooth, capPercent);
    }

    Protection withLimit(boolean value) {
        return new Protection(muteOnDisconnect, value, triggerPercent, targetPercent,
                capOnBluetooth, capPercent);
    }

    Protection withTrigger(int value) {
        return new Protection(muteOnDisconnect, limitOnConnect, value, targetPercent,
                capOnBluetooth, capPercent);
    }

    Protection withTarget(int value) {
        return new Protection(muteOnDisconnect, limitOnConnect, triggerPercent, value,
                capOnBluetooth, capPercent);
    }

    Protection withCap(boolean value) {
        return new Protection(muteOnDisconnect, limitOnConnect, triggerPercent, targetPercent,
                value, capPercent);
    }

    Protection withCapPercent(int value) {
        return new Protection(muteOnDisconnect, limitOnConnect, triggerPercent, targetPercent,
                capOnBluetooth, value);
    }

    int activeCount() {
        return (muteOnDisconnect ? 1 : 0) + (limitOnConnect ? 1 : 0) + (capOnBluetooth ? 1 : 0);
    }

    static Protection fromMap(Map<String, ?> values) {
        if (values == null
                || (!values.keySet().equals(FIELDS) && !values.keySet().equals(LEGACY_FIELDS)))
            throw new IllegalArgumentException("invalid protection fields");
        Object mute = values.get("muteOnDisconnect");
        Object limit = values.get("limitOnConnect");
        if (!(mute instanceof Boolean) || !(limit instanceof Boolean))
            throw new IllegalArgumentException("protection switches must be booleans");
        boolean cap = DEFAULT_CAP;
        int capPercent = DEFAULT_CAP_PERCENT;
        if (values.keySet().equals(FIELDS)) {
            Object capValue = values.get("capOnBluetooth");
            if (!(capValue instanceof Boolean))
                throw new IllegalArgumentException("cap switch must be a boolean");
            cap = (Boolean) capValue;
            capPercent = integer(values.get("capPercent"), "capPercent", MIN_CAP, MAX_CAP);
            if (capPercent % CAP_STEP != 0)
                throw new IllegalArgumentException("capPercent must use 5 percent steps");
        }
        return new Protection((Boolean) mute, (Boolean) limit,
                integer(values.get("triggerPercent"), "triggerPercent", MIN_TRIGGER, MAX_TRIGGER),
                integer(values.get("targetPercent"), "targetPercent", MIN_TARGET, MAX_TARGET),
                cap, capPercent);
    }

    private static int integer(Object value, String name, int min, int max) {
        if (!(value instanceof Byte || value instanceof Short
                || value instanceof Integer || value instanceof Long))
            throw new IllegalArgumentException(name + " must be an integer");
        long number = ((Number) value).longValue();
        if (number < min || number > max)
            throw new IllegalArgumentException(name + " is out of range");
        return (int) number;
    }

    Map<String, Object> toMap() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("muteOnDisconnect", muteOnDisconnect);
        out.put("limitOnConnect", limitOnConnect);
        out.put("triggerPercent", triggerPercent);
        out.put("targetPercent", targetPercent);
        out.put("capOnBluetooth", capOnBluetooth);
        out.put("capPercent", capPercent);
        return out;
    }

    @Override public boolean equals(Object other) {
        if (!(other instanceof Protection)) return false;
        Protection that = (Protection) other;
        return muteOnDisconnect == that.muteOnDisconnect
                && limitOnConnect == that.limitOnConnect
                && triggerPercent == that.triggerPercent
                && targetPercent == that.targetPercent
                && capOnBluetooth == that.capOnBluetooth
                && capPercent == that.capPercent;
    }

    @Override public int hashCode() {
        return java.util.Objects.hash(muteOnDisconnect, limitOnConnect,
                triggerPercent, targetPercent, capOnBluetooth, capPercent);
    }
}
