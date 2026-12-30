package com.hezric.headphonebadge;
import android.app.*;
import android.bluetooth.*;
import android.content.*;
import android.media.*;
import android.os.*;
import java.util.List;
import java.util.function.Predicate;
import static android.media.AudioDeviceInfo.*;

public final class Badge extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        Earshot.audioBroadcast(context, intent);
        Earshot.notifyChanged(context);
        // Bluetooth broadcasts can precede AudioPolicy routing. Reconcile once per event.
        PendingResult pending = goAsync();
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            try {
                Earshot.audioReconcile(context);
                Earshot.notifyChanged(context);
            } finally { pending.finish(); }
        }, 1600);
    }

    static boolean earbuds(String model, int cod) {
        String s=model.toLowerCase(java.util.Locale.ROOT);
        if (s.matches(".*(airpods max|wh-|headphone).*")) return false;
        if (s.matches(".*(buds|airpods|pods|wf-|tws|enc[o]|true wireless).*")) return true;
        if (s.matches(".*(studio|quietcomfort|qc|momentum).*")) return false;
        return cod == BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET;
    }

    static boolean mediaOutput(int type) {
        return type == TYPE_BLUETOOTH_A2DP || type == TYPE_BLE_HEADSET
                || type == TYPE_HEARING_AID;
    }

    static boolean callOutput(int type) {
        return type == TYPE_BLUETOOTH_SCO;
    }

    static boolean supportedOutput(int type) {
        return mediaOutput(type) || callOutput(type);
    }

    static boolean audioMajor(int major) {
        return major == BluetoothClass.Device.Major.AUDIO_VIDEO
                || major == BluetoothClass.Device.Major.UNCATEGORIZED
                || major == BluetoothClass.Device.Major.MISC;
    }

    static boolean inCall(int mode) {
        return mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION;
    }

    static int modeOrNormal(java.util.function.IntSupplier mode) {
        try {
            return mode.getAsInt();
        } catch (RuntimeException unavailable) {
            return AudioManager.MODE_NORMAL;
        }
    }

    static boolean callFallback(int sdk, boolean inCall) {
        return sdk < 33 && inCall;
    }

    /** Accept media outputs and, only on the voice route during a call, SCO audio. */
    static boolean acceptableOutput(int type, int major, boolean hasClass, boolean ignored,
            boolean callRoute, boolean inCall) {
        if (ignored) return false;
        if (hasClass && !audioMajor(major)) return false;
        if (mediaOutput(type)) return true;
        return callRoute && inCall && callOutput(type);
    }

    static <T> T firstOutput(List<T> devices, Predicate<T> accepts) {
        if (devices == null) return null;
        for (T device : devices) {
            if (device != null && accepts.test(device)) return device;
        }
        return null;
    }

    private static AudioDeviceInfo chooseOutput(Context context, List<AudioDeviceInfo> devices,
            BluetoothAdapter adapter, boolean canClass, boolean callRoute, boolean inCall) {
        return firstOutput(devices, device -> {
            int type = device.getType();
            if (!supportedOutput(type)) return false;
            String address = device.getAddress();
            boolean ignored = Earshot.ignored(context, address);
            boolean hasClass = false;
            int major = 0;
            if (canClass && Forms.validAddress(address)) {
                try {
                    BluetoothClass cls = adapter.getRemoteDevice(address).getBluetoothClass();
                    if (cls != null) {
                        hasClass = true;
                        major = cls.getMajorDeviceClass();
                    }
                } catch (SecurityException | IllegalArgumentException unavailable) {
                    // Permission can be revoked between calls; keep audio-protocol filtering.
                }
            }
            return acceptableOutput(type, major, hasClass, ignored, callRoute, inCall);
        });
    }

    /** Prefer the device routed for media or calls, then fall back to a connected media output. */
    private static AudioDeviceInfo routedOutput(Context context, AudioManager audio,
            BluetoothAdapter adapter, boolean canClass, boolean inCall) {
        if (audio == null || Build.VERSION.SDK_INT < 33) return null;
        try {
            AudioAttributes attributes = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA).build();
            AudioDeviceInfo active = chooseOutput(context,
                    audio.getAudioDevicesForAttributes(attributes), adapter, canClass, false, inCall);
            if (active != null) return active;
        } catch (RuntimeException | LinkageError unavailable) {
            // The device can reject the route query; keep the remaining checks.
        }
        if (!inCall) return null;
        try {
            AudioAttributes attributes = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).build();
            return chooseOutput(context, audio.getAudioDevicesForAttributes(attributes),
                    adapter, canClass, true, inCall);
        } catch (RuntimeException | LinkageError unavailable) {
            return null;
        }
    }

    static final class Output {
        final String title, form, address, automatic;
        final int route;
        final boolean visible;
        Output(String title,String form,String address,String automatic,int route,boolean visible){
            this.title=title;
            this.form=form;
            this.address=address;
            this.automatic=automatic;
            this.route=route;
            this.visible=visible;
        }
    }

    static SharedPreferences history(Context context){
        return context.getSharedPreferences("connections",Context.MODE_PRIVATE);
    }

    static Output sync(Context context) {
        AudioManager audio = context.getSystemService(AudioManager.class);
        BluetoothManager manager = context.getSystemService(BluetoothManager.class);
        BluetoothAdapter adapter = manager==null?null:manager.getAdapter();
        boolean canClass = adapter!=null &&
                context.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT)==0;
        int mode = audio==null?AudioManager.MODE_NORMAL:modeOrNormal(audio::getMode);
        boolean inCall = inCall(mode);
        AudioDeviceInfo output = routedOutput(context,audio,adapter,canClass,inCall);
        if (output == null && audio != null)
            output = chooseOutput(context,java.util.Arrays.asList(
                    audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)),adapter,canClass,
                    callFallback(Build.VERSION.SDK_INT,inCall),inCall);
        if (output != null) {
            String name = output.getProductName().toString().trim();
            if (name.equals(Build.MODEL) || BluetoothAdapter.checkBluetoothAddress(name)) name="";
            int cod=0;
            String model=name;
            String address=output.getAddress();
            if (canClass && Forms.validAddress(address)) {
                try{
                    BluetoothDevice device=adapter.getRemoteDevice(output.getAddress());
                    BluetoothClass cls=device.getBluetoothClass();
                    if (cls!=null) cod=cls.getDeviceClass();
                    String alias=device.getAlias(), original=device.getName();
                    if (alias!=null && !alias.trim().isEmpty() && !BluetoothAdapter.checkBluetoothAddress(alias)) name=alias.trim();
                    model=name+" "+(original==null?"":original);
                }catch(SecurityException revoked){
                    // Route information remains available without Nearby devices.
                }
            }
            if(Forms.validAddress(address)){
                SharedPreferences history=history(context);
                String today=java.time.LocalDate.now().toString();
                if(!address.equals(history.getString("active",null))){
                    history.edit().putString("active",address).putString(address,today)
                            .remove("hidden:"+address).apply();
                }
            }
            String automatic=Forms.auto(context,model,cod);
            String manual=Forms.manual(context,address);
            String form=manual==null?automatic:manual;
            int i=Forms.index(form);
            String kind=context.getString(Forms.LABELS[i]);
            String title=name.isEmpty()?kind:name;
            return publish(context,title,form,address,automatic);
        }
        history(context).edit().remove("active").apply();
        return clear(context);
    }

    static final int OFF=0,LEFT=1,RIGHT=2;

    static int choose(int previous,int requested,boolean notifications,boolean shell){
        if(requested==OFF || (requested==LEFT && notifications) || (requested==RIGHT && shell))
            return requested;
        return previous;
    }

    static int hint(int route,boolean visible){
        if(route==RIGHT) return visible?R.string.right:R.string.right_pending;
        return route==LEFT && visible?R.string.left:R.string.icon_off;
    }

    static Output publish(Context context,String title,String form,String address,String automatic){
        if(Forms.isIgnored(form)) return clear(context);
        Earshot app=(Earshot)context.getApplicationContext();
        NotificationManager manager=context.getSystemService(NotificationManager.class);
        int i=Forms.index(form);
        String kind=context.getString(Forms.LABELS[i]);
        int route=app.route();
        if(route==RIGHT){
            manager.cancel(1);
            boolean visible=app.update(Forms.ICONS[i],kind);
            return new Output(title,form,address,automatic,RIGHT,visible);
        }
        boolean cleared=app.update(0,"");
        if(route==OFF || !cleared){
            manager.cancel(1);
            return new Output(title,form,address,automatic,route,false);
        }
        NotificationChannel channel = new NotificationChannel("audio", context.getString(R.string.channel),
                NotificationManager.IMPORTANCE_LOW);
        channel.setSound(null, null);
        channel.enableVibration(false);
        channel.setShowBadge(false);
        channel.setLockscreenVisibility(Notification.VISIBILITY_SECRET);
        manager.createNotificationChannel(channel);
        manager.notify(1, new Notification.Builder(context, channel.getId())
                .setSmallIcon(Forms.UI_ICONS[i])
                .setColor(context.getColor(android.R.color.system_accent1_600))
                .setContentTitle(title)
                .setContentText(context.getString(R.string.connected))
                .setSubText(kind)
                // Tapping the card opens the app, where a wrong form can be corrected.
                .setContentIntent(PendingIntent.getActivity(context, 0,
                        new Intent(context, Refresh.class), PendingIntent.FLAG_IMMUTABLE))
                .setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false)
                .setVisibility(Notification.VISIBILITY_SECRET).build());
        return new Output(title,form,address,automatic,LEFT,manager.areNotificationsEnabled()
                && manager.getNotificationChannel("audio").getImportance()!=NotificationManager.IMPORTANCE_NONE);
    }

    static Output clear(Context context){
        ((Earshot)context.getApplicationContext()).update(0,"");
        context.getSystemService(NotificationManager.class).cancel(1);
        return null;
    }
}
