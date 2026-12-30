package com.hezric.headphonebadge;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.util.List;

/** Applies one-shot sound guard decisions to STREAM_MUSIC without extra permissions. */
final class AudioSafety {
    static final long SETTLE_MS = 1500;
    private static final long PRIME_MS = 700;
    private static final String STATE = "audio_route";
    private static final String KEY_KIND = "kind";
    private static final String KEY_ADDRESS = "address";
    private final Context context;
    private final AudioManager audio;
    private final Handler main;
    private final AudioGuard guard = new AudioGuard();
    private boolean primed;
    private long pendingSince;
    private final Runnable confirm = this::confirmPending;
    private final Runnable prime = () -> {
        if (primed) return;
        primed = true;
        guard.restore(currentRoute());
        persist();
    };

    AudioSafety(Context context) {
        this.context = context.getApplicationContext();
        audio = this.context.getSystemService(AudioManager.class);
        main = new Handler(Looper.getMainLooper());
        guard.restore(loadRoute());
        main.postDelayed(prime, PRIME_MS);
    }

    private AudioGuard.Route loadRoute() {
        SharedPreferences prefs = context.getSharedPreferences(STATE, Context.MODE_PRIVATE);
        String kind = prefs.getString(KEY_KIND, null);
        if (kind == null) return AudioGuard.Route.NONE;
        try {
            return new AudioGuard.Route(AudioGuard.Kind.valueOf(kind),
                    prefs.getString(KEY_ADDRESS, ""));
        } catch (IllegalArgumentException invalid) {
            return AudioGuard.Route.NONE;
        }
    }

    private void persist() {
        AudioGuard.Route route = guard.last();
        context.getSharedPreferences(STATE, Context.MODE_PRIVATE).edit()
                .putString(KEY_KIND, route.kind.name())
                .putString(KEY_ADDRESS, route.address)
                .commit();
    }

    static boolean isBluetoothMedia(int type) {
        return type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                || type == AudioDeviceInfo.TYPE_BLE_HEADSET
                || type == AudioDeviceInfo.TYPE_BLE_SPEAKER
                || type == AudioDeviceInfo.TYPE_BLE_BROADCAST
                || type == AudioDeviceInfo.TYPE_HEARING_AID;
    }

    static boolean isExternalWired(int type) {
        switch (type) {
            case AudioDeviceInfo.TYPE_WIRED_HEADSET:
            case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:
            case AudioDeviceInfo.TYPE_USB_HEADSET:
            case AudioDeviceInfo.TYPE_USB_DEVICE:
            case AudioDeviceInfo.TYPE_USB_ACCESSORY:
            case AudioDeviceInfo.TYPE_LINE_ANALOG:
            case AudioDeviceInfo.TYPE_LINE_DIGITAL:
            case AudioDeviceInfo.TYPE_HDMI:
            case AudioDeviceInfo.TYPE_HDMI_ARC:
            case AudioDeviceInfo.TYPE_HDMI_EARC:
                return true;
            default:
                return false;
        }
    }

    static AudioGuard.Kind kind(int type) {
        if (isBluetoothMedia(type)) return AudioGuard.Kind.BLUETOOTH;
        if (type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) return AudioGuard.Kind.SPEAKER;
        return AudioGuard.Kind.OTHER;
    }

    AudioGuard.Route currentRoute() {
        if (audio == null) return AudioGuard.Route.NONE;
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                AudioAttributes media = new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA).build();
                List<AudioDeviceInfo> devices = audio.getAudioDevicesForAttributes(media);
                if (devices != null) {
                    AudioGuard.Route external = null;
                    AudioGuard.Route other = null;
                    boolean speaker = false;
                    for (AudioDeviceInfo device : devices) {
                        if (device == null) continue;
                        int type = device.getType();
                        if (isBluetoothMedia(type)) {
                            String address = device.getAddress();
                            return AudioGuard.Route.bluetooth(address == null ? "" : address.trim());
                        }
                        if (isExternalWired(type)) external = AudioGuard.Route.OTHER;
                        else if (type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) speaker = true;
                        else if (other == null) other = AudioGuard.Route.OTHER;
                    }
                    if (external != null) return external;
                    if (speaker) return AudioGuard.Route.SPEAKER;
                    if (other != null) return other;
                }
            } catch (RuntimeException | LinkageError unavailable) {
                // Fall back to the output list below.
            }
        }
        try {
            AudioDeviceInfo[] devices = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS);
            if (devices == null) return AudioGuard.Route.NONE;
            boolean speaker = false;
            boolean external = false;
            for (AudioDeviceInfo device : devices) {
                if (device == null) continue;
                int type = device.getType();
                if (isBluetoothMedia(type)) {
                    String address = device.getAddress();
                    return AudioGuard.Route.bluetooth(address == null ? "" : address.trim());
                }
                if (isExternalWired(type)) external = true;
                if (type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) speaker = true;
            }
            if (external) return AudioGuard.Route.OTHER;
            if (speaker) return AudioGuard.Route.SPEAKER;
        } catch (RuntimeException | LinkageError unavailable) {
            // Route information is unavailable; leave volume untouched.
        }
        return AudioGuard.Route.NONE;
    }

    private int volume() {
        if (audio == null) return -1;
        try {
            return audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        } catch (RuntimeException unavailable) {
            return -1;
        }
    }

    private int maxVolume() {
        if (audio == null) return 0;
        try {
            return audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        } catch (RuntimeException unavailable) {
            return 0;
        }
    }

    private void apply(AudioGuard.Action action) {
        if (action == null || audio == null) return;
        if (action.type == AudioGuard.ActionType.MUTE) setVolume(0);
        else if (action.type == AudioGuard.ActionType.LOWER) setVolume(action.index);
    }

    private void setVolume(int index) {
        if (audio == null) return;
        try {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, Math.max(0, index), 0);
        } catch (RuntimeException unavailable) {
            // Volume control can be refused by a fixed-volume policy; stay silent.
        }
    }

    private void evaluate(AudioGuard.Route current, boolean settled) {
        boolean wasPending = guard.pendingMute();
        int volume = volume();
        int max = maxVolume();
        Protection settings = ProtectionStore.load(context);
        AudioGuard.Action action = guard.onRoute(current, volume, max, settings);
        apply(action);
        boolean pending = guard.pendingMute();
        if (pending && !wasPending) {
            pendingSince = SystemClock.uptimeMillis();
            if (settled) pendingSince -= SETTLE_MS;
            main.removeCallbacks(confirm);
            main.postDelayed(confirm, SETTLE_MS);
        }
        persist();
        if (pending && settled) maybeConfirm();
    }

    private void maybeConfirm() {
        if (!guard.pendingMute()) return;
        if (SystemClock.uptimeMillis() - pendingSince < SETTLE_MS) return;
        main.removeCallbacks(confirm);
        confirmPending();
    }

    private boolean anyBluetoothOutput() {
        if (audio == null) return false;
        try {
            AudioDeviceInfo[] devices = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS);
            if (devices == null) return false;
            for (AudioDeviceInfo device : devices)
                if (device != null && isBluetoothMedia(device.getType())) return true;
        } catch (RuntimeException | LinkageError unavailable) {
            // Unknown route state is handled as if no Bluetooth remained.
        }
        return false;
    }

    private void confirmPending() {
        if (!guard.pendingMute()) return;
        AudioGuard.Route current = currentRoute();
        if (current.kind != AudioGuard.Kind.SPEAKER) {
            evaluate(current, false);
            return;
        }
        if (anyBluetoothOutput()) {
            // Media moved to the speaker while Bluetooth stayed connected; leave volume alone.
            guard.restore(AudioGuard.Route.SPEAKER);
            persist();
            return;
        }
        Protection settings = ProtectionStore.load(context);
        AudioGuard.Action action = guard.confirmMute(current, settings);
        if (action.type == AudioGuard.ActionType.MUTE) setVolume(0);
        persist();
    }

    void routeChanged() {
        if (!primed) return;
        evaluate(currentRoute(), false);
    }

    void reconcile() {
        if (!primed) return;
        evaluate(currentRoute(), true);
    }

    private static boolean isAudioBroadcast(String action) {
        return BluetoothAdapter.ACTION_STATE_CHANGED.equals(action)
                || BluetoothDevice.ACTION_ACL_CONNECTED.equals(action)
                || BluetoothDevice.ACTION_ACL_DISCONNECTED.equals(action)
                || action.endsWith(".profile.action.CONNECTION_STATE_CHANGED")
                || "android.bluetooth.action.LE_AUDIO_CONNECTION_STATE_CHANGED".equals(action);
    }

    private static boolean isDisconnect(Intent intent, String action) {
        if (BluetoothAdapter.ACTION_STATE_CHANGED.equals(action)) {
            int state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR);
            return state == BluetoothAdapter.STATE_TURNING_OFF || state == BluetoothAdapter.STATE_OFF;
        }
        if (BluetoothDevice.ACTION_ACL_DISCONNECTED.equals(action)) return true;
        if (BluetoothDevice.ACTION_ACL_CONNECTED.equals(action)) return false;
        int state = intent.getIntExtra(BluetoothProfile.EXTRA_STATE, -1);
        return state == BluetoothProfile.STATE_DISCONNECTED
                || state == BluetoothProfile.STATE_DISCONNECTING;
    }

    @SuppressWarnings("deprecation")
    private static String deviceAddress(Intent intent) {
        BluetoothDevice device;
        if (Build.VERSION.SDK_INT >= 33) {
            device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice.class);
        } else {
            device = (BluetoothDevice) intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
        }
        if (device == null) return null;
        try {
            return device.getAddress();
        } catch (SecurityException denied) {
            return null;
        }
    }

    void onBroadcast(Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (action == null || !isAudioBroadcast(action)) return;
        boolean warm = primed;
        primed = true;
        AudioGuard.Route current = currentRoute();
        boolean disconnect = isDisconnect(intent, action);
        if (!disconnect && current.kind == AudioGuard.Kind.SPEAKER
                && guard.last().kind == AudioGuard.Kind.BLUETOOTH) {
            // Connection and adapter-on broadcasts are not evidence of a Bluetooth drop.
            guard.restore(current);
            persist();
            return;
        }
        if (disconnect && guard.last().kind == AudioGuard.Kind.BLUETOOTH
                && current.kind == AudioGuard.Kind.SPEAKER) {
            String address = deviceAddress(intent);
            boolean matches = address != null && !address.isEmpty()
                    && guard.last().address.equalsIgnoreCase(address);
            if (!matches && (!warm || (address != null && !address.isEmpty()))) {
                // A cold wake or unrelated device event must not treat a stale route as active.
                guard.restore(current);
                persist();
                return;
            }
        }
        evaluate(current, false);
    }
}
