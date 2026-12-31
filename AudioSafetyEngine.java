package com.hezric.headphonebadge;

/** Event and settle-timer logic behind {@link AudioSafety}, independent of Android services. */
final class AudioSafetyEngine {
    interface Host {
        AudioGuard.Route currentRoute();
        int volume();
        int maxVolume();
        void setVolume(int index);
        boolean anyBluetoothOutput();
        Protection settings();
        long now();
        void postConfirm(Runnable action, long delayMs);
        void cancelConfirm(Runnable action);
        void persist(AudioGuard.Route route);
    }

    private final Host host;
    private final AudioGuard guard = new AudioGuard();
    private final Runnable confirm = this::confirmPending;
    private boolean primed;
    private long pendingSince;

    AudioSafetyEngine(Host host) {
        this.host = host;
    }

    void restore(AudioGuard.Route route) {
        guard.restore(route);
    }

    boolean pendingMute() {
        return guard.pendingMute();
    }

    void prime() {
        if (primed) return;
        primed = true;
        guard.restore(host.currentRoute());
        host.persist(guard.last());
        apply(guard.enforceCap(guard.last(), host.volume(), host.maxVolume(), host.settings()));
    }

    void routeChanged() {
        if (!primed) return;
        evaluate(host.currentRoute(), false);
    }

    void reconcile() {
        if (!primed) return;
        evaluate(host.currentRoute(), true);
    }

    void volumeChanged() {
        if (!primed) return;
        AudioGuard.Route current = host.currentRoute();
        if (!current.equals(guard.last())) {
            evaluate(current, false);
            return;
        }
        if (!current.confirmedBluetooth()) return;
        apply(guard.enforceCap(current, host.volume(), host.maxVolume(), host.settings()));
    }

    void onBroadcast(boolean disconnect, String address) {
        boolean warm = primed;
        primed = true;
        AudioGuard.Route current = host.currentRoute();
        if (!guard.pendingMute() && !disconnect
                && current.kind == AudioGuard.Kind.SPEAKER
                && guard.last().kind == AudioGuard.Kind.BLUETOOTH) {
            // Connection and adapter-on broadcasts are not evidence of a Bluetooth drop.
            guard.restore(current);
            host.persist(guard.last());
            return;
        }
        if (!guard.pendingMute() && disconnect
                && guard.last().kind == AudioGuard.Kind.BLUETOOTH
                && current.kind == AudioGuard.Kind.SPEAKER) {
            boolean matches = address != null && !address.isEmpty()
                    && guard.last().address.equalsIgnoreCase(address);
            if (!matches && (!warm || (address != null && !address.isEmpty()))) {
                // A cold wake or unrelated device event must not treat a stale route as active.
                guard.restore(current);
                host.persist(guard.last());
                return;
            }
        }
        evaluate(current, false);
    }

    private void evaluate(AudioGuard.Route current, boolean settled) {
        boolean wasPending = guard.pendingMute();
        AudioGuard.Action action = guard.onRoute(
                current, host.volume(), host.maxVolume(), host.settings());
        apply(action);
        boolean pending = guard.pendingMute();
        if (pending && !wasPending) {
            pendingSince = host.now();
            host.cancelConfirm(confirm);
            host.postConfirm(confirm, AudioSafety.SETTLE_MS);
        } else if (!pending && wasPending) {
            host.cancelConfirm(confirm);
        }
        host.persist(guard.last());
        if (pending && settled) maybeConfirm();
    }

    private void maybeConfirm() {
        if (!guard.pendingMute()) return;
        if (host.now() - pendingSince < AudioSafety.SETTLE_MS) return;
        host.cancelConfirm(confirm);
        confirmPending();
    }

    private boolean anyBluetoothOutput() {
        return host.anyBluetoothOutput();
    }

    private void apply(AudioGuard.Action action) {
        if (action == null) return;
        if (action.type == AudioGuard.ActionType.MUTE) host.setVolume(0);
        else if (action.type == AudioGuard.ActionType.LOWER) host.setVolume(action.index);
    }

    private void confirmPending() {
        if (!guard.pendingMute()) return;
        AudioGuard.Route current = host.currentRoute();
        if (current.kind != AudioGuard.Kind.SPEAKER) {
            evaluate(current, false);
            return;
        }
        if (anyBluetoothOutput()) {
            // Media moved to the speaker while Bluetooth stayed connected; leave volume alone.
            guard.restore(AudioGuard.Route.SPEAKER);
            host.cancelConfirm(confirm);
            host.persist(guard.last());
            return;
        }
        Protection settings = host.settings();
        AudioGuard.Action action = guard.confirmMute(current, settings);
        if (action.type == AudioGuard.ActionType.MUTE) host.setVolume(0);
        host.persist(guard.last());
    }
}
