package com.hezric.headphonebadge;
import android.bluetooth.BluetoothClass;
import android.content.Context;
import android.content.SharedPreferences;

/** Form-factor registry shared by the notification and the UI.
 *  IDS are the stable contract for stored overrides and for the model dictionary. */
final class Forms {
    static final String[] IDS={"tws","overear","openear","neckband","speaker","car","generic"};
    static final int[] ICONS={R.drawable.ic_stat_earbuds,R.drawable.ic_stat_headphones,R.drawable.ic_stat_openear,
            R.drawable.ic_stat_neckband,R.drawable.ic_stat_speaker,R.drawable.ic_stat_car,R.drawable.ic_stat_audio};
    static final int[] UI_ICONS={R.drawable.ic_app_earbuds,R.drawable.ic_app_headphones,R.drawable.ic_app_openear,
            R.drawable.ic_app_neckband,R.drawable.ic_app_speaker,R.drawable.ic_app_car,R.drawable.ic_app_audio};
    static final int[] LABELS={R.string.form_tws,R.string.form_overear,R.string.form_openear,
            R.string.form_neckband,R.string.form_speaker,R.string.form_car,R.string.form_generic};

    static int index(String id){
        for(int i=0;i<IDS.length;i++) if(IDS[i].equals(id)) return i;
        return IDS.length-1;
    }

    static SharedPreferences prefs(Context c){return c.getSharedPreferences("forms",Context.MODE_PRIVATE);}

    /** The user's choice for a Bluetooth address, or null while automatic. */
    static String manual(Context c,String address){return address==null?null:prefs(c).getString(address,null);}

    static void choose(Context c,String address,String id){
        SharedPreferences.Editor e=prefs(c).edit();
        (id==null?e.remove(address):e.putString(address,id)).apply();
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

    /** Manual choice wins over automatic detection. */
    static String resolve(Context c,String address,String model,int cod){
        String m=manual(c,address);
        return m!=null?m:auto(c,model,cod);
    }
}
