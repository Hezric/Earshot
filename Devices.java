package com.hezric.headphonebadge;

import android.Manifest.permission;
import android.bluetooth.*;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import java.io.IOException;
import java.util.Map;
import java.util.ArrayList;
import java.util.List;

class Devices {
    static final class Entry {
        final String address,name,automatic,date;

        Entry(String address,String name,String automatic,String date){
            this.address=address;
            this.name=name;
            this.automatic=automatic;
            this.date=date;
        }
    }

    final Context context;
    Devices(Context context){this.context=context;}

    boolean available(){
        return context.checkSelfPermission(permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED;
    }

    Badge.Output current(){return Badge.sync(context);}
    String manual(String address){return Forms.manual(context,address);}
    boolean ignored(String address){return Forms.isIgnored(manual(address));}

    boolean choose(String address,String choice,boolean forget){
        if(!Forms.choose(context,address,choice)) return false;
        if(forget) Badge.history(context).edit().remove(address).putBoolean("hidden:"+address,true).apply();
        return true;
    }

    Map<String,String> choices()throws IOException{
        return Forms.all(context);
    }

    void replaceChoices(Map<String,String> values)throws IOException{
        Forms.replace(context,values);
        SharedPreferences.Editor hidden=Badge.history(context).edit();
        for(String address:values.keySet()) hidden.remove("hidden:"+address);
        hidden.apply();
    }

    static boolean pairedVisible(int major,boolean hasClass,String manual,boolean hidden){
        if(!Forms.isIgnored(manual) && (!hasClass || !Badge.audioMajor(major))) return false;
        return manual!=null || !hidden;
    }

    List<Entry> paired(){
        List<Entry> result=new ArrayList<>();
        BluetoothAdapter adapter=context.getSystemService(BluetoothManager.class).getAdapter();
        if(!available() || adapter==null) return result;
        SharedPreferences history=Badge.history(context);
        try{
            for(BluetoothDevice device:adapter.getBondedDevices()){
                BluetoothClass cls=device.getBluetoothClass();
                String address=device.getAddress();
                String manual=Forms.manual(context,address);
                int major=cls==null?0:cls.getMajorDeviceClass();
                if(!pairedVisible(major,cls!=null,manual,history.getBoolean("hidden:"+address,false))) continue;
                String alias=device.getAlias(),original=device.getName();
                String name=alias!=null&&!alias.trim().isEmpty()?alias.trim():
                        original==null?context.getString(R.string.form_generic):original;
                String auto=Forms.auto(context,name+" "+(original==null?"":original),
                        cls==null?0:cls.getDeviceClass());
                result.add(new Entry(address,name,auto,history.getString(address,"")));
            }
        }catch(SecurityException ignored){
            // Bluetooth access may be revoked while enumerating the paired devices.
        }
        return result;
    }
}
