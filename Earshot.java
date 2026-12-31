package com.hezric.headphonebadge;
import android.app.Application;
import android.app.NotificationManager;
import android.content.*;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.*;
import com.hezric.sill.JsonCodec;
import com.hezric.sill.SafTransfer;
import com.hezric.sill.ShellAccess;
import com.hezric.sill.ShizukuAccess;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class Earshot extends Application implements ServiceConnection {
    static final int SERVICE_VERSION=7;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Object barLock=new Object();
    private IBar bar;
    private boolean binding;
    private ShizukuAccess shell;
    private EarshotSettings settings;
    private SafTransfer transfer;
    private AudioSafety safety;
    private ExecutorService worker;
    Runnable refresh;
    private final Runnable retry=()->{synchronized(barLock){binding=false;}};
    private final AudioDeviceCallback routeChanges=new AudioDeviceCallback(){
        @Override public void onAudioDevicesAdded(AudioDeviceInfo[] devices){routeChanged();}
        @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] devices){routeChanged();}
    };

    private void routeChanged(){
        if(safety!=null) safety.routeChanged();
        changed();
    }

    @Override public void onCreate(){
        super.onCreate();
        settings=new EarshotSettings(this);
        transfer=new SafTransfer(new JsonCodec(),settings);
        safety=new AudioSafety(this);
        worker=Executors.newSingleThreadExecutor(runnable->{
            Thread thread=new Thread(runnable,"earshot-settings");
            thread.setDaemon(true);
            return thread;
        });
        shell=new ShizukuAccess(this,()->main.post(this::changed));
        rikka.shizuku.Shizuku.addRequestPermissionResultListener((code,result)->{
            if(code==Refresh.SHIZUKU_REQUEST && result==0) main.post(()->selectRoute(Badge.RIGHT));
        });
        AudioManager audio=getSystemService(AudioManager.class);
        if(audio!=null){
            audio.registerAudioDeviceCallback(routeChanges,main);
            if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.S)
                audio.addOnModeChangedListener(command->main.post(command),mode->changed());
        }
    }

    static EarshotSettings settings(Context context){
        Context app=context.getApplicationContext();
        if(app instanceof Earshot) return ((Earshot)app).settings;
        return new EarshotSettings(app!=null?app:context);
    }

    static SafTransfer transfer(Context context){
        Context app=context.getApplicationContext();
        if(app instanceof Earshot) return ((Earshot)app).transfer;
        return new SafTransfer(new JsonCodec(),new EarshotSettings(app!=null?app:context));
    }

    static ExecutorService worker(Context context){
        Context app=context.getApplicationContext();
        if(app instanceof Earshot) return ((Earshot)app).worker;
        return Executors.newSingleThreadExecutor();
    }

    static void notifyChanged(Context context){
        Context app=context.getApplicationContext();
        if(app instanceof Earshot) ((Earshot)app).changed();
    }

    static void audioBroadcast(Context context,Intent intent){
        Context app=context.getApplicationContext();
        if(app instanceof Earshot && ((Earshot)app).safety!=null)
            ((Earshot)app).safety.onBroadcast(intent);
    }

    static void audioReconcile(Context context){
        Context app=context.getApplicationContext();
        if(!(app instanceof Earshot)) return;
        Earshot earshot=(Earshot)app;
        if(earshot.safety==null) return;
        if(Looper.myLooper()==Looper.getMainLooper()) earshot.safety.reconcile();
        else earshot.main.post(()->{
            if(earshot.safety!=null) earshot.safety.reconcile();
        });
    }

    static boolean ignored(Context context,String address){
        return Forms.ignored(context,address);
    }

    void changed(){
        if(Looper.myLooper()!=Looper.getMainLooper()){main.post(this::changed);return;}
        if(refresh!=null) refresh.run();
        else Identity.devices(this).current();
    }

    ShellAccess.State shellState(){
        return shell==null?ShellAccess.State.OFFLINE:shell.state();
    }

    void requestShizukuPermission(int requestCode){
        if(shell!=null) shell.request(requestCode);
    }

    @Override public void onServiceConnected(ComponentName name,IBinder binder){
        main.removeCallbacks(retry);
        synchronized(barLock){
            bar=IBar.Stub.asInterface(binder);
            binding=false;
        }
        changed();
    }

    @Override public void onServiceDisconnected(ComponentName name){
        synchronized(barLock){
            bar=null;
            binding=false;
        }
        changed();
    }

    boolean notifications(){
        NotificationManager manager=getSystemService(NotificationManager.class);
        android.app.NotificationChannel channel=manager.getNotificationChannel("audio");
        return manager.areNotificationsEnabled()
                && (channel==null || channel.getImportance()!=NotificationManager.IMPORTANCE_NONE);
    }

    int route(){
        SharedPreferences prefs=getSharedPreferences("status",MODE_PRIVATE);
        int legacy=prefs.contains("direct")?(prefs.getBoolean("direct",false)?Badge.RIGHT:Badge.LEFT):Badge.OFF;
        return Badge.choose(Badge.OFF,prefs.getInt("route",legacy),notifications(),shellState()==ShellAccess.State.READY);
    }

    void selectRoute(int requested){
        int choice=Badge.choose(route(),requested,notifications(),shellState()==ShellAccess.State.READY);
        getSharedPreferences("status",MODE_PRIVATE).edit().putInt("route",choice).remove("direct").apply();
        changed();
    }

    boolean update(int icon,String description){
        SharedPreferences state=getSharedPreferences("status",MODE_PRIVATE);
        if(icon==0 && !state.getBoolean("owned",false)) return true;
        if(shellState()!=ShellAccess.State.READY) return false;
        IBar service;
        synchronized(barLock){
            service=bar;
            if(service==null){
                if(!binding){
                    binding=true;
                    main.postDelayed(retry,5000);
                    try{
                        shell.bind(Bar.class,SERVICE_VERSION,this);
                    }catch(RuntimeException|LinkageError e){
                        main.removeCallbacks(retry);
                        binding=false;
                        return false;
                    }
                }
                return false;
            }
        }
        try{
            if(icon==0){
                String slot=state.getString("slot",null);
                if(slot==null || slot.isEmpty()){
                    state.edit().putBoolean("owned",false).putString("slot",null).apply();
                    return true;
                }
                if(!service.update(slot,0,"")) return false;
                state.edit().putBoolean("owned",false).putString("slot",null).apply();
                return true;
            }
            String saved=state.getString("slot",null);
            NotificationManager manager=getSystemService(NotificationManager.class);
            java.util.List<String> candidates=Bar.candidates(getPackageManager());
            if(state.getBoolean("owned",false) && candidates.remove(saved)) candidates.add(0,saved);
            for(String slot:candidates){
                if("mode".equals(slot) && manager!=null
                        && manager.getCurrentInterruptionFilter()!=NotificationManager.INTERRUPTION_FILTER_ALL)
                    continue;
                if(service.update(slot,icon,description)){
                    state.edit().putBoolean("owned",true).putString("slot",slot).apply();
                    return true;
                }
            }
            return false;
        }catch(RemoteException|RuntimeException e){
            synchronized(barLock){
                bar=null;
                binding=false;
            }
            return false;
        }
    }
}
