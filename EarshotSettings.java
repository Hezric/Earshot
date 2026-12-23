package com.hezric.headphonebadge;
import android.content.Context;
import com.hezric.sill.Settings;
import java.io.IOException;
import java.util.Iterator;
import java.util.Map;
import java.util.TreeMap;
import org.json.JSONException;
import org.json.JSONObject;

/** The only settings that may travel: manual per-device form choices. */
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
        JSONObject devices=(JSONObject)raw;
        int count=0;
        for(Iterator<String> addresses=devices.keys();addresses.hasNext();){
            String address=addresses.next();
            if(++count>Forms.MAX_DEVICES) throw new JSONException("too many devices");
            if(!Forms.validAddress(address)) throw new JSONException("invalid device address");
            Object form=devices.opt(address);
            if(!(form instanceof String) || !Forms.validForm((String)form))
                throw new JSONException("invalid device form");
        }
    }

    @Override public void replace(JSONObject validated)throws IOException{
        try{
            JSONObject devices=validated.getJSONObject("devices");
            TreeMap<String,String> values=new TreeMap<>();
            for(Iterator<String> keys=devices.keys();keys.hasNext();){
                String address=keys.next();
                values.put(address,devices.getString(address));
            }
            Forms.replace(context,values);
            Earshot.notifyChanged(context);
        }catch(JSONException e){
            throw new IOException("Invalid settings document",e);
        }
    }
}
