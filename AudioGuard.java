package com.hezric.headphonebadge;

import java.util.Objects;

/** One-shot volume decisions at Bluetooth media route boundaries. */
final class AudioGuard {
    enum Kind { NONE, SPEAKER, BLUETOOTH, OTHER }

    static final class Route {
        static final Route NONE = new Route(Kind.NONE, "");
        static final Route SPEAKER = new Route(Kind.SPEAKER, "");
        static final Route OTHER = new Route(Kind.OTHER, "");
        final Kind kind;
        final String address;
        final boolean confirmed;

        Route(Kind kind, String address) {
            this(kind, address, false);
        }

        Route(Kind kind, String address, boolean confirmed) {
            this.kind = kind == null ? Kind.NONE : kind;
            this.address = this.kind == Kind.BLUETOOTH && address != null ? address : "";
            this.confirmed = this.kind == Kind.BLUETOOTH && confirmed;
        }

        /** An active Bluetooth route confirmed by the platform media-route query. */
        static Route bluetooth(String address) {
            return new Route(Kind.BLUETOOTH, address, true);
        }

        /** A Bluetooth device inferred from the connected-output list without an active-route answer. */
        static Route inferredBluetooth(String address) {
            return new Route(Kind.BLUETOOTH, address, false);
        }

        boolean confirmedBluetooth() {
            return kind == Kind.BLUETOOTH && confirmed;
        }

        @Override public boolean equals(Object other) {
            if (!(other instanceof Route)) return false;
            Route that = (Route) other;
            return kind == that.kind && address.equalsIgnoreCase(that.address);
        }

        @Override public int hashCode() {
            return Objects.hash(kind, address.toUpperCase(java.util.Locale.ROOT));
        }

        @Override public String toString() {
            return kind + (address.isEmpty() ? "" : ":" + address);
        }
    }

    enum ActionType { NONE, MUTE, LOWER }

    static final class Action {
        static final Action NONE = new Action(ActionType.NONE, 0);
        static final Action MUTE = new Action(ActionType.MUTE, 0);
        final ActionType type;
        final int index;

        private Action(ActionType type, int index) {
            this.type = type;
            this.index = index;
        }

        static Action lower(int index) {
            return new Action(ActionType.LOWER, index);
        }
    }

    private Route last = Route.NONE;
    private boolean pendingMute;

    Route last() {
        return last;
    }

    boolean pendingMute() {
        return pendingMute;
    }

    void restore(Route route) {
        last = route == null ? Route.NONE : route;
        pendingMute = false;
    }

    /** Ceiling index for a trigger percent, never below the requested percent. */
    static int thresholdIndex(int max, int percent) {
        if (max <= 0) return 0;
        long value = ((long) max * percent + 99) / 100;
        return (int) Math.max(0, Math.min(max, value));
    }

    /** Floor index for a target percent, never above the requested percent. */
    static int targetIndex(int max, int percent) {
        if (max <= 0) return 0;
        long value = (long) max * percent / 100;
        return (int) Math.max(0, Math.min(max, value));
    }

    /** Ceiling index for a maximum percentage, never above the requested percent. */
    static int capIndex(int max, int percent) {
        return targetIndex(max, percent);
    }

    /** Continuous ceiling while a confirmed Bluetooth media route is active. */
    Action enforceCap(Route current, int volume, int max, Protection settings) {
        if (current == null || !current.confirmedBluetooth()) return Action.NONE;
        if (settings == null) settings = Protection.DEFAULTS;
        if (!settings.capOnBluetooth || max <= 0 || volume < 0) return Action.NONE;
        int cap = capIndex(max, settings.capPercent);
        return volume > cap ? Action.lower(cap) : Action.NONE;
    }

    Action onRoute(Route current, int volume, int max, Protection settings) {
        if (current == null) current = Route.NONE;
        if (settings == null) settings = Protection.DEFAULTS;
        if (current.kind == Kind.BLUETOOTH) {
            boolean wasPending = pendingMute;
            pendingMute = false;
            boolean same = !wasPending && last.kind == Kind.BLUETOOTH
                    && last.address.equalsIgnoreCase(current.address);
            last = current;
            if (!same && settings.limitOnConnect && max > 0 && volume >= 0) {
                int trigger = thresholdIndex(max, settings.triggerPercent);
                int target = targetIndex(max, settings.targetPercent);
                if (current.confirmed && settings.capOnBluetooth)
                    target = Math.min(target, capIndex(max, settings.capPercent));
                if (volume >= trigger && volume > target) return Action.lower(target);
            }
            return enforceCap(current, volume, max, settings);
        }
        if (current.kind == Kind.SPEAKER && last.kind == Kind.BLUETOOTH) {
            if (settings.muteOnDisconnect) {
                pendingMute = true;
                return Action.NONE;
            }
            pendingMute = false;
            last = current;
            return Action.NONE;
        }
        pendingMute = false;
        last = current;
        return Action.NONE;
    }

    Action confirmMute(Route current, Protection settings) {
        if (!pendingMute) return Action.NONE;
        pendingMute = false;
        if (settings == null) settings = Protection.DEFAULTS;
        if (current == null || current.kind != Kind.SPEAKER) return Action.NONE;
        boolean fromBluetooth = last.kind == Kind.BLUETOOTH;
        last = current;
        return fromBluetooth && settings.muteOnDisconnect ? Action.MUTE : Action.NONE;
    }
}
