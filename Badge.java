package com.hezric.headphonebadge;
import android.app.*;
import android.bluetooth.*;
import android.content.*;
import android.media.*;
import android.os.*;
import static android.media.AudioDeviceInfo.*;

public final class Badge extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        sync(context);
        // Bluetooth broadcasts can precede AudioPolicy routing. Reconcile once per event.
        PendingResult pending = goAsync();
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            try { sync(context); } finally { pending.finish(); }
        }, 1600);
    }

    static boolean earbuds(String model, int cod) {
        String s=model.toLowerCase(java.util.Locale.ROOT);
        if (s.matches(".*(airpods max|wh-|headphone).*")) return false;
        if (s.matches(".*(buds|airpods|pods|wf-|tws|enc[o]|true wireless).*")) return true;
        if (s.matches(".*(studio|quietcomfort|qc|momentum).*")) return false;
        return cod == BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET;
    }

    /** Posts or clears the badge; returns {title, form id, address} of the routed device, or null. */
    static String[] sync(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        for (AudioDeviceInfo output : context.getSystemService(AudioManager.class)
                .getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            int type = output.getType();
            if (type != TYPE_BLUETOOTH_A2DP && type != TYPE_BLE_HEADSET &&
                    type != TYPE_BLUETOOTH_SCO && type != TYPE_HEARING_AID) continue;
            String name = output.getProductName().toString().trim();
            if (name.equals(Build.MODEL) || BluetoothAdapter.checkBluetoothAddress(name)) name="";
            int cod=0;
            String model=name;
            BluetoothAdapter adapter=context.getSystemService(BluetoothManager.class).getAdapter();
            if (adapter!=null && BluetoothAdapter.checkBluetoothAddress(output.getAddress()) &&
                    context.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT)==0) {
                BluetoothDevice device=adapter.getRemoteDevice(output.getAddress());
                BluetoothClass cls=device.getBluetoothClass();
                if (cls!=null) cod=cls.getDeviceClass();
                String alias=device.getAlias(), original=device.getName();
                if (alias!=null && !alias.trim().isEmpty() && !BluetoothAdapter.checkBluetoothAddress(alias)) name=alias.trim();
                model=name+" "+(original==null?"":original);
            }
            String address=output.getAddress();
            String form=Forms.resolve(context,address,model,cod);
            int i=Forms.index(form);
            String kind=context.getString(Forms.LABELS[i]);
            String title=name.isEmpty()?kind:name;
            if(((Earshot)context.getApplicationContext()).update(Forms.ICONS[i],kind)){
                manager.cancel(1);
                return new String[]{title, form, address};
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
            return new String[]{title, form, address};
        }
        ((Earshot)context.getApplicationContext()).update(0,"");
        manager.cancel(1);
        return null;
    }
}
