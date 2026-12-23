package com.hezric.headphonebadge;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Binder;
import android.os.IBinder;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import rikka.shizuku.SystemServiceHelper;

public final class Bar extends IBar.Stub {
    private static final String PACKAGE=Identity.ID;
    private static final Pattern OWNER=Pattern.compile(
            "^StatusBarIcon\\(icon=Icon\\(typ=RESOURCE pkg=([A-Za-z0-9_.]+) id=");
    private final int appUid;

    // Shizuku 13 constructs the Binder directly with the package context.
    public Bar(Context context){
        if(android.os.Process.myUid()!=2000 || !PACKAGE.equals(context.getPackageName()))
            throw new SecurityException("Expected shell and Earshot context");
        appUid=context.getApplicationInfo().uid;
    }

    @Override public boolean update(String slot,int icon,String description){
        return appUid>0 && Binder.getCallingUid()==appUid && apply(slot,icon,description);
    }

    @Override public void destroy(){
        int caller=Binder.getCallingUid();
        if(caller==2000 || caller==appUid) System.exit(0);
    }

    static List<String> candidates(PackageManager pm){
        List<String> slots=new ArrayList<>();
        if("Google".equalsIgnoreCase(android.os.Build.MANUFACTURER)){
            slots.add("headset");
            return slots;
        }
        boolean stylus=pm.hasSystemFeature("com.sec.feature.spen_usp")
                || pm.hasSystemFeature("android.hardware.touchscreen.stylus")
                || pm.hasSystemFeature("android.hardware.stylus");
        if(!stylus){
            slots.add("remote_spen");
            return slots;
        }
        boolean felica=pm.hasSystemFeature(PackageManager.FEATURE_NFC_HOST_CARD_EMULATION_NFCF)
                || pm.hasSystemFeature("com.sonyericsson.android.felica");
        if(felica){
            slots.add("mode");
            slots.add("felica_lock");
        }else{
            slots.add("felica_lock");
            slots.add("mode");
        }
        return slots;
    }

    static boolean hasIconData(String dump){
        if(dump==null) return false;
        int start=dump.indexOf("mIcons=");
        int icon=dump.indexOf(" -> StatusBarIcon(",start);
        int end=dump.indexOf("\n  mCurrentRequestAddTilePackages=",start);
        return start>=0 && end>start && (dump.substring(start+"mIcons=".length(),end).trim().isEmpty()
                || (icon>start && icon<end));
    }

    /** Returns null when the slot is absent, "" when explicitly empty, or its package/unknown marker. */
    static String slotOwner(String dump,String slot){
        if(dump==null || slot==null) return null;
        String prefix=slot+" -> ";
        for(String raw:dump.split("\\R")){
            String line=raw.trim();
            if(!line.startsWith(prefix)) continue;
            String rest=line.substring(prefix.length()).trim();
            if(rest.isEmpty() || "null".equals(rest)) return "";
            Matcher match=OWNER.matcher(rest);
            if(match.find()) return match.group(1);
            return "?";
        }
        return null;
    }

    static boolean isKnownSlot(String slot){
        return "headset".equals(slot) || "remote_spen".equals(slot) || "felica_lock".equals(slot) || "mode".equals(slot);
    }

    private static String statusbarDump(){
        Process process=null;
        try{
            process=new ProcessBuilder("/system/bin/dumpsys","-t","2","statusbar").start();
            StringBuilder out=new StringBuilder();
            try(BufferedReader reader=new BufferedReader(new InputStreamReader(
                    process.getInputStream(),StandardCharsets.UTF_8))){
                for(String line;(line=reader.readLine())!=null;) out.append(line).append('\n');
            }
            return process.waitFor()==0?out.toString():null;
        }catch(InterruptedException e){
            Thread.currentThread().interrupt();
            return null;
        }catch(IOException|RuntimeException e){
            return null;
        }finally{
            if(process!=null) process.destroy();
        }
    }

    static boolean emptyHolder(String line,String slot){
        return isKnownSlot(slot) && line.trim().matches("[0-9]+:\\("+slot+"\\) holder=null");
    }

    private static boolean slotFree(String slot){
        Process process=null;
        try{
            process=new ProcessBuilder("/system/bin/dumpsys","-t","2","activity","service",
                    "com.android.systemui/.SystemUIService","StatusBarIconControllerImpl").start();
            try(BufferedReader reader=new BufferedReader(new InputStreamReader(
                    process.getInputStream(),StandardCharsets.UTF_8))){
                for(String line;(line=reader.readLine())!=null;)
                    if(emptyHolder(line,slot)) return true;
            }
            return false;
        }catch(IOException|RuntimeException e){
            return false;
        }finally{
            if(process!=null) process.destroy();
        }
    }

    private static boolean apply(String slot,int icon,String description){
        if(!isKnownSlot(slot) || (icon!=0 && description==null)) return false;
        String dump=statusbarDump();
        if(!hasIconData(dump)) return false;
        String owner=slotOwner(dump,slot);
        if(icon==0){
            if(owner==null || owner.isEmpty()) return true;
            if(!PACKAGE.equals(owner)) return false;
        }else{
            if(owner!=null && !owner.isEmpty() && !PACKAGE.equals(owner)) return false;
            if(!PACKAGE.equals(owner) && !slotFree(slot)) return false;
        }
        try{
            IBinder remote=SystemServiceHelper.getSystemService("statusbar");
            if(remote==null) return false;
            Class<?> api=Class.forName("com.android.internal.statusbar.IStatusBarService");
            Object service=Class.forName(api.getName()+"$Stub").getMethod("asInterface",IBinder.class)
                    .invoke(null,remote);
            if(icon==0) api.getMethod("removeIcon",String.class).invoke(service,slot);
            else api.getMethod("setIcon",String.class,String.class,int.class,int.class,String.class)
                    .invoke(service,slot,PACKAGE,icon,0,description);
            return true;
        }catch(ReflectiveOperationException|RuntimeException e){
            return false;
        }
    }
}
