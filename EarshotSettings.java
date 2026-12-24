package com.hezric.headphonebadge;
import android.content.Context;
import android.content.SharedPreferences;
import com.hezric.sill.Settings;
import java.io.IOException;
import java.util.Iterator;
import java.util.Map;
import java.util.TreeMap;
import org.json.JSONException;
import org.json.JSONObject;

/** The only settings that may travel: per-device form choices, including ignored devices. */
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
            for(Map.Entry<String,String> row:Forms.all(context).entrySet())
                devices.put(row.getKey(),row.getValue());
            JSONObject values=new JSONObject();
            values.put("devices",devices);
            return values;
        }catch(JSONException e){
            throw new IOException("Could not read device choices",e);
        }
    }

    @Override public void validate(JSONObject values)throws JSONException{
        if(values==null) throw new JSONException("missing settings");
        if(values.length()!=1 || !values.has("devices")) throw new JSONException("missing settings field");
        Object raw=values.opt("devices");
        if(!(raw instanceof JSONObject)) throw new JSONException("devices must be an object");
        try{
            choices(entries((JSONObject)raw));
        }catch(IllegalArgumentException invalid){
            throw new JSONException(invalid.getMessage());
        }
    }

    @Override public void replace(JSONObject validated)throws IOException{
        try{
            JSONObject devices=validated.getJSONObject("devices");
            TreeMap<String,String> values=choices(entries(devices));
            Forms.replace(context,values);
            SharedPreferences.Editor hidden=Badge.history(context).edit();
            for(String address:values.keySet()) hidden.remove("hidden:"+address);
            hidden.apply();
            Earshot.notifyChanged(context);
        }catch(JSONException|IllegalArgumentException e){
            throw new IOException("Invalid settings document",e);
        }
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

    private static Map<String,Object> entries(JSONObject devices)throws JSONException{
        Map<String,Object> out=new TreeMap<>();
        for(Iterator<String> keys=devices.keys();keys.hasNext();){
            String address=keys.next();
            out.put(address,devices.opt(address));
        }
        return out;
    }
}
