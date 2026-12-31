package com.hezric.headphonebadge;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothProfile;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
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
    // Hidden platform broadcast/extras not exposed in the public SDK stubs.
    private static final String VOLUME_CHANGED_ACTION = "android.media.VOLUME_CHANGED_ACTION";
    private static final String EXTRA_VOLUME_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE";
    private final Context context;
    private final AudioManager audio;
    private final Handler main;
    private final AudioSafetyEngine engine;
    private final Runnable prime;
    private final BroadcastReceiver volumeChanges = new BroadcastReceiver() {
        @Override public void onReceive(Context sender, Intent intent) {
            if (intent == null || !VOLUME_CHANGED_ACTION.equals(intent.getAction())) return;
            int stream = intent.getIntExtra(EXTRA_VOLUME_STREAM_TYPE, -1);
            if (stream != AudioManager.STREAM_MUSIC) return;
            engine.volumeChanged();
        }
    };

    AudioSafety(Context context) {
        this.context = context.getApplicationContext();
        audio = this.context.getSystemService(AudioManager.class);
        main = new Handler(Looper.getMainLooper());
        engine = new AudioSafetyEngine(new Host());
        engine.restore(loadRoute());
        prime = engine::prime;
        IntentFilter volumeFilter = new IntentFilter(VOLUME_CHANGED_ACTION);
        if (Build.VERSION.SDK_INT >= 33) {
            this.context.registerReceiver(volumeChanges, volumeFilter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            this.context.registerReceiver(volumeChanges, volumeFilter);
        }
        main.postDelayed(prime, PRIME_MS);
    }

    private final class Host implements AudioSafetyEngine.Host {
        @Override public AudioGuard.Route currentRoute() {
            return AudioSafety.this.currentRoute();
        }

        @Override public int volume() {
            return AudioSafety.this.volume();
        }

        @Override public int maxVolume() {
            return AudioSafety.this.maxVolume();
        }

        @Override public void setVolume(int index) {
            AudioSafety.this.setVolume(index);
        }

        @Override public boolean anyBluetoothOutput() {
            return AudioSafety.this.anyBluetoothOutput();
        }

        @Override public Protection settings() {
            return ProtectionStore.load(context);
        }

        @Override public long now() {
            return SystemClock.uptimeMillis();
        }

        @Override public void postConfirm(Runnable action, long delayMs) {
            main.postDelayed(action, delayMs);
        }

        @Override public void cancelConfirm(Runnable action) {
            main.removeCallbacks(action);
        }

        @Override public void persist(AudioGuard.Route route) {
            AudioSafety.this.persist(route);
        }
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

    private void persist(AudioGuard.Route route) {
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
                    // Connected-output fallback cannot prove the active route; never cap on it.
                    return AudioGuard.Route.inferredBluetooth(address == null ? "" : address.trim());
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

    private void setVolume(int index) {
        if (audio == null) return;
        try {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, Math.max(0, index), 0);
        } catch (RuntimeException unavailable) {
            // Volume control can be refused by a fixed-volume policy; stay silent.
        }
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

    void routeChanged() {
        engine.routeChanged();
    }

    void reconcile() {
        engine.reconcile();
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
        engine.onBroadcast(isDisconnect(intent, action), deviceAddress(intent));
    }
}
