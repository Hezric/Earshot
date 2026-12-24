package com.hezric.headphonebadge;
import android.bluetooth.BluetoothClass;
import android.content.Context;
import android.content.SharedPreferences;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import java.util.regex.Pattern;

/** Form-factor registry shared by the notification and the UI.
 *  IDS are the stable contract for stored overrides and for the model dictionary. */
final class Forms {
    static final String[] IDS={"tws","overear","openear","neckband","speaker","car","generic"};
    static final String IGNORE="ignore";
    static final int[] ICONS={R.drawable.ic_stat_earbuds,R.drawable.ic_stat_headphones,R.drawable.ic_stat_openear,
            R.drawable.ic_stat_neckband,R.drawable.ic_stat_speaker,R.drawable.ic_stat_car,R.drawable.ic_stat_audio};
    static final int[] UI_ICONS={R.drawable.ic_app_earbuds,R.drawable.ic_app_headphones,R.drawable.ic_app_openear,
            R.drawable.ic_app_neckband,R.drawable.ic_app_speaker,R.drawable.ic_app_car,R.drawable.ic_app_audio};
    static final int[] LABELS={R.string.form_tws,R.string.form_overear,R.string.form_openear,
            R.string.form_neckband,R.string.form_speaker,R.string.form_car,R.string.form_generic};

    static final int MAX_DEVICES=256;
    private static final Pattern ADDRESS=Pattern.compile("[0-9A-F]{2}(?::[0-9A-F]{2}){5}");
    private static final Object STORE_LOCK=new Object();
    private static final String STORE_NAME="forms.properties";
    private static final String LEGACY_PREFS="forms";

    static int index(String id){
        for(int i=0;i<IDS.length;i++) if(IDS[i].equals(id)) return i;
        return IDS.length-1;
    }

    static boolean validAddress(String address){
        return address!=null && ADDRESS.matcher(address).matches();
    }

    static boolean validForm(String id){
        if(IGNORE.equals(id)) return true;
        if(id==null) return false;
        for(String known:IDS) if(known.equals(id)) return true;
        return false;
    }

    static boolean isIgnored(String id){
        return IGNORE.equals(id);
    }

    static boolean ignored(Context c,String address){
        return isIgnored(manual(c,address));
    }

    /** The user's choice for a Bluetooth address, or null while automatic. */
    static String manual(Context c,String address){
        if(!validAddress(address)) return null;
        synchronized(STORE_LOCK){
            try{ return load(c).get(address); }
            catch(IOException unreadable){ return null; }
        }
    }

    static boolean choose(Context c,String address,String id){
        if(!validAddress(address)) return false;
        if(id!=null && !validForm(id)) return false;
        synchronized(STORE_LOCK){
            Map<String,String> values;
            try{ values=load(c); }
            catch(IOException unreadable){ return false; }
            if(id!=null && !values.containsKey(address) && values.size()>=MAX_DEVICES) return false;
            if(id==null) values.remove(address);
            else values.put(address,id);
            try{
                save(c,values);
                return true;
            }catch(IOException e){
                return false;
            }
        }
    }

    /** Stored manual choices; only validated address/form pairs are returned. */
    static Map<String,String> all(Context c)throws IOException{
        synchronized(STORE_LOCK){ return load(c); }
    }

    /** Atomically replaces every stored choice after validating the complete snapshot. */
    static void replace(Context c,Map<String,String> values)throws IOException{
        TreeMap<String,String> clean=new TreeMap<>();
        if(values!=null) for(Map.Entry<String,String> row:values.entrySet()){
            String address=row.getKey(),form=row.getValue();
            if(!validAddress(address) || !validForm(form)) throw new IOException("Invalid device choice");
            if(clean.size()>=MAX_DEVICES && !clean.containsKey(address)) throw new IOException("Too many device choices");
            clean.put(address,form);
        }
        synchronized(STORE_LOCK){ save(c,clean); }
    }

    private static File storeFile(Context c){
        return new File(c.getFilesDir(),STORE_NAME);
    }

    private static Map<String,String> load(Context c)throws IOException{
        Map<String,String> out=new TreeMap<>();
        File file=storeFile(c);
        if(file.exists()){
            Properties properties=new Properties();
            try(InputStream in=new AtomicFile(file).openRead()){
                properties.load(in);
            }catch(IllegalArgumentException e){
                throw new IOException("Unreadable device choices",e);
            }
            for(String key:properties.stringPropertyNames()){
                String form=properties.getProperty(key);
                if(!validAddress(key) || !validForm(form)) throw new IOException("Invalid device choice");
                out.put(key,form);
            }
            return out;
        }
        // Carry installed 0.1.x choices from the legacy preferences file into the atomic store.
        SharedPreferences legacy=c.getSharedPreferences(LEGACY_PREFS,Context.MODE_PRIVATE);
        for(Map.Entry<String,?> row:legacy.getAll().entrySet()){
            Object value=row.getValue();
            if(row.getKey()!=null && value instanceof String
                    && validAddress(row.getKey()) && validForm((String)value))
                out.put(row.getKey(),(String)value);
        }
        if(!out.isEmpty()){
            try{
                save(c,out);
                // Keep the legacy copy for recovery. Even an empty new store takes precedence.
            }catch(IOException ignored){
                // The legacy preferences stay intact and readable until the next save succeeds.
            }
        }
        return out;
    }

    private static void save(Context c,Map<String,String> values)throws IOException{
        AtomicFile file=new AtomicFile(storeFile(c));
        FileOutputStream out=null;
        try{
            out=file.startWrite();
            Properties properties=new Properties();
            for(Map.Entry<String,String> row:values.entrySet())
                properties.setProperty(row.getKey(),row.getValue());
            properties.store(out,null);
            out.getFD().sync();
            file.finishWrite(out);
            out=null;
            if(!file.getBaseFile().isFile() || new File(file.getBaseFile()+".new").exists())
                throw new IOException("Atomic replacement failed");
        }catch(IOException|RuntimeException e){
            if(out!=null) file.failWrite(out);
            if(e instanceof IOException) throw (IOException)e;
            throw new IOException("Could not save device choices",e);
        }
    }

    private static final class Rule {
        final int priority;
        final String form;
        final java.util.regex.Pattern pattern;
        Rule(org.json.JSONObject row)throws org.json.JSONException{
            priority=row.getInt("priority");
            form=IDS[index(row.getString("category"))];
            pattern=java.util.regex.Pattern.compile(row.getString("pattern"),java.util.regex.Pattern.CASE_INSENSITIVE);
        }
    }
    private static Rule[] rules;
    private static synchronized Rule[] catalog(Context c){
        if(rules==null){
            try(java.io.InputStream in=c.getResources().openRawResource(R.raw.headphone_catalog)){
                java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream();
                byte[] buffer=new byte[4096];
                for(int n;(n=in.read(buffer))!=-1;)bytes.write(buffer,0,n);
                org.json.JSONArray rows=new org.json.JSONObject(bytes.toString("UTF-8")).getJSONArray("rules");
                Rule[] loaded=new Rule[rows.length()];
                for(int i=0;i<loaded.length;i++)loaded[i]=new Rule(rows.getJSONObject(i));
                java.util.Arrays.sort(loaded,java.util.Comparator.comparingInt(r->r.priority));
                rules=loaded;
            }catch(java.io.IOException|org.json.JSONException|IllegalArgumentException e){rules=new Rule[0];}
        }
        return rules;
    }
    static String auto(Context c,String model,int cod){
        for(Rule rule:catalog(c))if(rule.pattern.matcher(model).find())return rule.form;
        switch(cod){
            case BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES:return "overear";
            case BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET:return "tws";
            case BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER:
            case BluetoothClass.Device.AUDIO_VIDEO_PORTABLE_AUDIO: return "speaker";
            case BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO:
            case BluetoothClass.Device.AUDIO_VIDEO_HANDSFREE: return "car";
        }
        if(model.trim().isEmpty()&&cod==0) return "generic";
        if(Badge.earbuds(model,cod))return "tws";
        return model.toLowerCase(java.util.Locale.ROOT).matches(".*(airpods max|wh-|headphone|studio|quietcomfort|qc|momentum).*")?"overear":"generic";
    }
}
