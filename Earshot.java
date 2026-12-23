package com.hezric.headphonebadge;
import android.app.Application;
import android.content.*;
import android.os.*;
import rikka.shizuku.*;

public final class Earshot extends Application implements ServiceConnection {
    private IBar bar;
    private boolean binding;
    private final Handler main=new Handler(Looper.getMainLooper());
    Runnable refresh;
    private final Runnable retry=()->binding=false;

    public void onCreate(){
        super.onCreate();
        Shizuku.addBinderReceivedListenerSticky(()->main.post(this::changed));
        Shizuku.addRequestPermissionResultListener((code,result)->main.post(this::changed));
        Shizuku.addBinderDeadListener(()->main.post(()->onServiceDisconnected(null)));
    }
    void changed(){if(refresh!=null)refresh.run();else Badge.sync(this);}
    boolean online(){return Shizuku.pingBinder();}
    boolean allowed(){
        try{return online()&&Shizuku.checkSelfPermission()==0&&Shizuku.getUid()==2000;}
        catch(RuntimeException e){return false;}
    }
    public void onServiceConnected(ComponentName name,IBinder binder){
        main.removeCallbacks(retry);binding=false;bar=IBar.Stub.asInterface(binder);changed();
    }
    public void onServiceDisconnected(ComponentName name){
        binding=false;bar=null;changed();
    }
    boolean update(int icon,String description){
        if(!allowed())return false;
        SharedPreferences state=getSharedPreferences("status",MODE_PRIVATE);
        if(icon==0&&!state.getBoolean("owned",false))return false;
        try{
            if(bar==null){
                if(!binding){
                    binding=true;
                    main.postDelayed(retry,5000);
                    Shizuku.bindUserService(new Shizuku.UserServiceArgs(new ComponentName(this,Bar.class))
                        .daemon(false).version(5).processNameSuffix("earshot"),this);
                }
                return false;
            }
            IBinder target=SystemServiceHelper.getSystemService("statusbar");
            if(target==null)return false;
            ShizukuBinderWrapper wrapper=new ShizukuBinderWrapper(target);
            Binder relay=new Binder(){
                @Override protected boolean onTransact(int code,Parcel data,Parcel reply,int flags)throws RemoteException{
                    return Binder.getCallingUid()==2000 && wrapper.transact(code,data,reply,flags);
                }
            };
            String first=Bar.slot(getPackageManager());
            String slot=state.getString("slot",first);
            if(!slot.equals(first) && !(first.equals("felica_lock") && slot.equals("mode")))return false;
            if(!slot.equals("mode") && !bar.update(relay,slot,icon,description)){
                if(icon==0 || !slot.equals("felica_lock") || state.getBoolean("owned",false))return false;
                slot="mode";
            }
            if(slot.equals("mode")){
                if(icon!=0 && getSystemService(android.app.NotificationManager.class).getCurrentInterruptionFilter()!=1)return false;
                if(!bar.update(relay,slot,icon,description))return false;
            }
            state.edit().putBoolean("owned",icon!=0).putString("slot",icon==0?null:slot).apply();
            return true;
        }catch(RemoteException|RuntimeException e){binding=false;bar=null;return false;}
    }
}
