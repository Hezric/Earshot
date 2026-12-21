package com.hezric.headphonebadge;
import android.os.IBinder;
import android.content.pm.PackageManager;
import java.io.*;

public final class Bar extends IBar.Stub {
    static String slot(PackageManager pm){
        // API 35 has no public FEATURE_STYLUS constant.
        if(!pm.hasSystemFeature("com.sec.feature.spen_usp") && !pm.hasSystemFeature("android.hardware.touchscreen.stylus")
                && !pm.hasSystemFeature("android.hardware.stylus"))return "remote_spen";
        return pm.hasSystemFeature(PackageManager.FEATURE_NFC_HOST_CARD_EMULATION_NFCF)
                ||pm.hasSystemFeature("com.sonyericsson.android.felica")?"mode":"felica_lock";
    }
    @Override public void destroy(){System.exit(0);}

    private static boolean modeAvailable(boolean remove)throws IOException{
        Process dump=new ProcessBuilder("/system/bin/dumpsys","-t","2","statusbar").start();
        boolean valid=false,owned=false;
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(dump.getInputStream()))){
            for(String line;(line=reader.readLine())!=null;){
                if(line.contains(" -> StatusBarIcon("))valid=true;
                if(line.startsWith("mode -> ")){
                    if(!line.contains("pkg=com.hezric.headphonebadge "))return false;
                    owned=true;
                }
            }
        }finally{dump.destroy();}
        if(owned)return true;
        if(remove||!valid)return false;
        Process ui=new ProcessBuilder("/system/bin/dumpsys","-t","2","activity","service",
                "com.android.systemui/.SystemUIService","StatusBarIconControllerImpl").start();
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(ui.getInputStream()))){
            for(String line;(line=reader.readLine())!=null;)if(line.contains("(mode) holder=null"))return true;
            return false;
        }finally{ui.destroy();}
    }

    @Override public boolean update(IBinder remote,String slot,int icon,String description) {
        try {
            if(!slot.equals("remote_spen")&&!slot.equals("felica_lock")&&
                    !(slot.equals("mode")&&modeAvailable(icon==0)))return false;
            Class<?> api=Class.forName("com.android.internal.statusbar.IStatusBarService");
            Object service=Class.forName(api.getName()+"$Stub").getMethod("asInterface",IBinder.class).invoke(null,remote);
            if(icon==0)api.getMethod("removeIcon",String.class).invoke(service,slot);
            else api.getMethod("setIcon",String.class,String.class,int.class,int.class,String.class)
                    .invoke(service,slot,"com.hezric.headphonebadge",icon,0,description);
            return true;
        }catch(IOException|ReflectiveOperationException|RuntimeException e){return false;}
    }
}
