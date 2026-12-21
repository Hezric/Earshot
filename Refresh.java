package com.hezric.headphonebadge;
import android.Manifest.permission;
import android.app.*;
import android.bluetooth.*;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.*;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

public final class Refresh extends Activity {
    final AudioDeviceCallback changes=new AudioDeviceCallback(){
        public void onAudioDevicesAdded(AudioDeviceInfo[] devices){render();}
        public void onAudioDevicesRemoved(AudioDeviceInfo[] devices){render();}
    };

    @Override public void onCreate(Bundle state){super.onCreate(state);setContentView(R.layout.activity_main);}
    @Override public void onResume(){super.onResume();((Earshot)getApplication()).refresh=this::render;render();getSystemService(AudioManager.class).registerAudioDeviceCallback(changes,null);}
    @Override public void onPause(){getSystemService(AudioManager.class).unregisterAudioDeviceCallback(changes);((Earshot)getApplication()).refresh=null;super.onPause();}

    @Override public void onRequestPermissionsResult(int code,String[] perms,int[] results){
        // Permanently denied: the system shows nothing, so send the user to the app page instead.
        if(!granted(permission.BLUETOOTH_CONNECT)&&!shouldShowRequestPermissionRationale(permission.BLUETOOTH_CONNECT)) openAppDetails();
        render();
    }

    boolean granted(String p){return checkSelfPermission(p)==PackageManager.PERMISSION_GRANTED;}
    void show(int id,boolean visible){findViewById(id).setVisibility(visible?View.VISIBLE:View.GONE);}

    void render(){
        String[] now=Badge.sync(this);
        ImageView badge=findViewById(R.id.badge);
        badge.setActivated(now!=null);
        badge.setImageResource(now==null?R.drawable.ic_app_audio:Forms.UI_ICONS[Forms.index(now[1])]);
        ((TextView)findViewById(R.id.name)).setText(now==null?getString(R.string.offline):now[0]);
        if(now!=null) ((TextView)findViewById(R.id.kind)).setText(getString(R.string.hero_status,getString(Forms.LABELS[Forms.index(now[1])])));
        show(R.id.kind,now!=null);
        show(R.id.hint,now==null);

        boolean bt=granted(permission.BLUETOOTH_CONNECT);
        NotificationManager nm=getSystemService(NotificationManager.class);
        NotificationChannel channel=nm.getNotificationChannel("audio");
        boolean notify=nm.areNotificationsEnabled()&&(channel==null||channel.getImportance()!=NotificationManager.IMPORTANCE_NONE);
        boolean background=!getSystemService(ActivityManager.class).isBackgroundRestricted();
        show(R.id.row_bt,!bt);
        show(R.id.row_notify,!notify);
        show(R.id.row_battery,!background);
        Earshot app=(Earshot)getApplication();
        boolean allowed=app.allowed();
        show(R.id.row_shizuku,!allowed);
        ((TextView)findViewById(R.id.shizuku_title)).setText(app.online()?R.string.shizuku_title:R.string.shizuku_start);
        ((TextView)findViewById(R.id.fix_shizuku)).setText(app.online()?R.string.shizuku_action:R.string.shizuku_open);
        show(R.id.row_ready,bt&&notify&&background&&allowed);

        LinearLayout list=findViewById(R.id.devices);
        list.removeAllViews();
        BluetoothAdapter adapter=getSystemService(BluetoothManager.class).getAdapter();
        if(bt&&adapter!=null) for(BluetoothDevice device:adapter.getBondedDevices()){
            BluetoothClass cls=device.getBluetoothClass();
            if(cls==null||cls.getMajorDeviceClass()!=BluetoothClass.Device.Major.AUDIO_VIDEO) continue;
            list.addView(row(list,device,cls.getDeviceClass(),now!=null&&device.getAddress().equals(now[2])));
        }
        show(R.id.devices_empty,list.getChildCount()==0);
    }

    View row(ViewGroup parent,BluetoothDevice device,int cod,boolean connected){
        View v=getLayoutInflater().inflate(R.layout.item_device,parent,false);
        String alias=device.getAlias(), original=device.getName();
        String name=alias!=null&&!alias.trim().isEmpty()?alias.trim():String.valueOf(original);
        String address=device.getAddress(), manual=Forms.manual(this,address);
        String auto=Forms.auto(this,name+" "+(original==null?"":original),cod);
        int i=Forms.index(manual!=null?manual:auto);
        ((ImageView)v.findViewById(R.id.icon)).setImageResource(Forms.UI_ICONS[i]);
        ((TextView)v.findViewById(R.id.name)).setText(name);
        String detail=getString(manual!=null?R.string.form_manual:R.string.form_auto,getString(Forms.LABELS[i]));
        ((TextView)v.findViewById(R.id.detail)).setText(connected?getString(R.string.device_connected,detail):detail);
        v.setActivated(connected);
        v.setOnClickListener(x->pick(name,address,auto,manual));
        return v;
    }

    /** One UI single-choice dialog: row 0 = automatic (shows what it resolves to), then every form. */
    void pick(String name,String address,String auto,String manual){
        int n=Forms.IDS.length;
        String[] labels=new String[n+1];
        labels[0]=getString(R.string.form_auto,getString(Forms.LABELS[Forms.index(auto)]));
        for(int i=0;i<n;i++) labels[i+1]=getString(Forms.LABELS[i]);
        ArrayAdapter<String> rows=new ArrayAdapter<String>(this,R.layout.item_form,labels){
            @Override public View getView(int pos,View old,ViewGroup group){
                TextView t=(TextView)super.getView(pos,old,group);
                android.graphics.drawable.Drawable d=getDrawable(Forms.UI_ICONS[pos==0?Forms.index(auto):pos-1]);
                int size=Math.round(32*getResources().getDisplayMetrics().density);
                d.setBounds(0,0,size,size);
                t.setCompoundDrawablesRelative(d,null,null,null);
                return t;
            }
        };
        new AlertDialog.Builder(this).setTitle(name)
                .setSingleChoiceItems(rows,manual==null?0:Forms.index(manual)+1,(dialog,which)->{
                    Forms.choose(this,address,which==0?null:Forms.IDS[which-1]);
                    dialog.dismiss();
                    render();
                })
                .setNegativeButton(android.R.string.cancel,null)
                .show();
    }

    public void fix(View v){
        int id=v.getId();
        if(id==R.id.fix_shizuku){
            if(((Earshot)getApplication()).online()){
                try{rikka.shizuku.Shizuku.requestPermission(46);}catch(RuntimeException e){render();}
            }else{
                Intent start=getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api");
                if(start!=null)startActivity(start);
                else startActivity(new Intent(Settings.ACTION_APPLICATION_SETTINGS));
            }
        }else if(id==R.id.fix_bt) requestPermissions(new String[]{permission.BLUETOOTH_CONNECT},1);
        else if(id==R.id.fix_notify) startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));
        else openAppDetails();
    }

    void openAppDetails(){
        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.fromParts("package",getPackageName(),null)));
    }
}
