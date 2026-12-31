package com.hezric.headphonebadge;
import android.content.Context;
import com.hezric.sill.Settings;
import java.io.IOException;
import java.util.Iterator;
import java.util.Map;
import java.util.TreeMap;
import org.json.JSONException;
import org.json.JSONObject;

/** The only settings that may travel: per-device forms and sound guard choices. */
final class EarshotSettings implements Settings {
    private static final int SCHEMA_VERSION=1;
    private final Context context;

    EarshotSettings(Context context){
        this.context=context;
    }

    @Override public String appId(){
        return context.getPackageName();
    }

    @Override public int version(){
        return SCHEMA_VERSION;
    }

    @Override public JSONObject snapshot()throws IOException{
        try{
            JSONObject devices=new JSONObject();
            for(Map.Entry<String,String> row:Identity.devices(context).choices().entrySet())
                devices.put(row.getKey(),row.getValue());
            Protection protection=ProtectionStore.load(context);
            JSONObject guard=new JSONObject();
            guard.put("muteOnDisconnect",protection.muteOnDisconnect);
            guard.put("limitOnConnect",protection.limitOnConnect);
            guard.put("triggerPercent",protection.triggerPercent);
            guard.put("targetPercent",protection.targetPercent);
            guard.put("capOnBluetooth",protection.capOnBluetooth);
            guard.put("capPercent",protection.capPercent);
            JSONObject values=new JSONObject();
            values.put("devices",devices);
            values.put("protection",guard);
            return values;
        }catch(JSONException e){
            throw new IOException("Could not read settings",e);
        }
    }

    static final class Snapshot {
        final TreeMap<String,String> devices;
        final Protection protection;

        Snapshot(TreeMap<String,String> devices,Protection protection){
            this.devices=devices;
            this.protection=protection;
        }
    }

    /** Validate a complete settings map without depending on the Android JSON runtime. */
    static Snapshot parse(Map<String,?> values){
        if(values==null) throw new IllegalArgumentException("missing settings");
        for(String key:values.keySet())
            if(!"devices".equals(key) && !"protection".equals(key))
                throw new IllegalArgumentException("unknown settings field");
        if(!values.containsKey("devices")) throw new IllegalArgumentException("missing settings field");
        TreeMap<String,String> devices=choices(asMap(values.get("devices"),"devices must be an object"));
        Protection protection=Protection.DEFAULTS;
        if(values.containsKey("protection")){
            Object raw=values.get("protection");
            if(!(raw instanceof Map<?,?>)) throw new IllegalArgumentException("protection must be an object");
            protection=Protection.fromMap(asMap(raw,"protection must be an object"));
        }
        return new Snapshot(devices,protection);
    }

    @Override public void validate(JSONObject values)throws JSONException{
        if(values==null) throw new JSONException("missing settings");
        try{
            parse(entries(values));
        }catch(IllegalArgumentException invalid){
            throw new JSONException(invalid.getMessage());
        }
    }

    @Override public void replace(JSONObject validated)throws IOException{
        Snapshot snapshot;
        try{
            snapshot=parse(entries(validated));
        }catch(JSONException|IllegalArgumentException e){
            throw new IOException("Invalid settings document",e);
        }
        Protection previous=ProtectionStore.load(context);
        if(!ProtectionStore.save(context,snapshot.protection))
            throw new IOException("Could not save sound guard settings");
        try{
            Identity.devices(context).replaceChoices(snapshot.devices);
        }catch(IOException e){
            ProtectionStore.save(context,previous);
            throw e;
        }
        afterReplace(()->Earshot.notifyChanged(context),()->Earshot.audioReconcile(context));
    }

    static void afterReplace(Runnable notifyChanged,Runnable audioReconcile){
        notifyChanged.run();
        audioReconcile.run();
    }

    /** Validate a device map without depending on the Android JSON runtime. */
    static TreeMap<String,String> choices(Map<String,?> devices){
        if(devices==null) throw new IllegalArgumentException("devices must be an object");
        TreeMap<String,String> values=new TreeMap<>();
        for(Map.Entry<String,?> row:devices.entrySet()){
            if(values.size()>=Forms.MAX_DEVICES) throw new IllegalArgumentException("too many devices");
            String address=row.getKey();
            Object form=row.getValue();
            if(!Forms.validAddress(address)) throw new IllegalArgumentException("invalid device address");
            if(!(form instanceof String) || !Forms.validForm((String)form))
                throw new IllegalArgumentException("invalid device form");
            values.put(address,(String)form);
        }
        return values;
    }

    private static Map<String,Object> asMap(Object raw,String error){
        if(!(raw instanceof Map<?,?>)) throw new IllegalArgumentException(error);
        Map<String,Object> out=new TreeMap<>();
        for(Map.Entry<?,?> row:((Map<?,?>)raw).entrySet()){
            if(!(row.getKey() instanceof String)) throw new IllegalArgumentException("keys must be strings");
            out.put((String)row.getKey(),row.getValue());
        }
        return out;
    }

    private static Map<String,Object> entries(JSONObject values)throws JSONException{
        Map<String,Object> out=new TreeMap<>();
        for(Iterator<String> keys=values.keys();keys.hasNext();){
            String name=keys.next();
            Object value=values.opt(name);
            if(value instanceof JSONObject) out.put(name,entries((JSONObject)value));
            else out.put(name,value);
        }
        return out;
    }
}
