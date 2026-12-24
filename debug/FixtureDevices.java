package com.hezric.headphonebadge;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Synthetic rows never touch Bluetooth, manual choices or connection history. */
public final class FixtureDevices extends Devices {
    private static final String STORE="earshot_audio_fixture";
    private final SharedPreferences prefs;
    private final String mode;
    private final Entry first;

    static Devices open(Context context){
        SharedPreferences prefs=context.getSharedPreferences(STORE,Context.MODE_PRIVATE);
        String mode=prefs.getString("mode",null);
        return mode==null?new Devices(context):new FixtureDevices(context,prefs,mode);
    }

    private FixtureDevices(Context context,SharedPreferences prefs,String mode){
        super(context);
        this.prefs=prefs;
        this.mode=mode;
        first=entry(1,"Luna Buds",prefs.getString("form","tws"),"2026-12-23");
    }

    static Entry entry(int id,String name,String form,String date){
        return new Entry(String.format(java.util.Locale.ROOT,"02:00:00:00:00:%02X",id),name,form,date);
    }

    @Override boolean available(){return true;}
    @Override String manual(String address){return prefs.getString(address,null);}

    @Override Badge.Output current(){
        if(mode.equals("off")) return Badge.clear(context);
        String choice=manual(first.address);
        return Badge.publish(context,first.name,choice==null?first.automatic:choice,
                first.address,first.automatic);
    }

    @Override List<Entry> paired(){
        List<Entry> entries=samples(first,mode);
        entries.removeIf(e->prefs.getBoolean("hidden:"+e.address,false)
                && prefs.getString(e.address,null)==null);
        return entries;
    }

    static List<Entry> samples(Entry first,String mode){
        List<Entry> entries=new ArrayList<>();
        entries.add(first);
        if(!mode.equals("single")){
            entries.add(entry(2,"Alto Studio","overear","2026-12-22"));
            entries.add(entry(3,"Orbit Mini","speaker","2026-12-18"));
            entries.add(entry(4,"Aurora Drive","car","2026-12-11"));
            entries.add(entry(5,"Breeze Air","openear","2026-12-07"));
            entries.add(entry(6,"Halo Flex","neckband","2026-12-03"));
            entries.add(entry(7,"Echo Link","generic","2026-11-28"));
            entries.add(entry(8,"Iris Mini","tws","2026-11-20"));
        }
        return entries;
    }

    @Override boolean choose(String address,String choice,boolean forget){
        prefs.edit().putString(address,choice).putBoolean("hidden:"+address,forget).apply();
        return true;
    }

    static Map<String,String> savedChoices(Map<String,?> entries){
        Map<String,Object> choices=new TreeMap<>();
        for(Map.Entry<String,?> row:entries.entrySet()){
            if(Forms.validAddress(row.getKey())) choices.put(row.getKey(),row.getValue());
        }
        return EarshotSettings.choices(choices);
    }

    @Override Map<String,String> choices(){
        return savedChoices(prefs.getAll());
    }

    @Override void replaceChoices(Map<String,String> values){
        SharedPreferences.Editor editor=prefs.edit();
        for(String address:choices().keySet()) editor.remove(address);
        for(Map.Entry<String,String> row:values.entrySet()){
            editor.putString(row.getKey(),row.getValue()).remove("hidden:"+row.getKey());
        }
        editor.apply();
    }

    public static final class Receiver extends BroadcastReceiver {
        @Override public void onReceive(Context context,Intent intent){
            String mode=intent.getStringExtra("mode");
            String form=intent.getStringExtra("form");
            if(!"com.hezric.earshot.debug.AUDIO_FIXTURE".equals(intent.getAction())
                    || mode==null || !List.of("off","single","multi","real").contains(mode)
                    || (form!=null&&!Forms.validForm(form))){
                setResultCode(1);
                return;
            }
            SharedPreferences.Editor editor=context.getSharedPreferences(STORE,Context.MODE_PRIVATE).edit().clear();
            if(!mode.equals("real")) editor.putString("mode",mode).putString("form",form);
            editor.apply();
            Earshot.notifyChanged(context);
            setResultCode(0);
        }
    }
}
