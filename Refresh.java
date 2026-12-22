package com.hezric.headphonebadge;
import android.Manifest.permission;
import android.app.*;
import android.bluetooth.*;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.media.*;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import com.hezric.sill.NativeComponents;
import com.hezric.sill.SafTransfer;
import com.hezric.sill.ShellAccess;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONException;

public final class Refresh extends Activity {
    static final int EXPORT_REQUEST=41;
    static final int IMPORT_REQUEST=42;
    static final int SHIZUKU_REQUEST=46;
    private final NativeComponents ui=new NativeComponents();
    private Earshot app;
    private ViewGroup column;

    @SuppressWarnings("deprecation")
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        app=(Earshot)getApplication();
        // Target 35 enforces edge-to-edge; keep the shell edge-to-edge on Android 12–14 too.
        getWindow().setDecorFitsSystemWindows(false);
        FrameLayout root=new FrameLayout(this);
        setContentView(root);
        column=ui.shell(root);
    }

    @Override public void onResume(){
        super.onResume();
        app.refresh=this::render;
        render();
    }

    @Override public void onPause(){
        app.refresh=null;
        super.onPause();
    }

    @Override public void onRequestPermissionsResult(int code,String[] perms,int[] results){
        // Permanently denied: the system shows nothing, so send the user to the app page instead.
        if(!granted(permission.BLUETOOTH_CONNECT)&&!shouldShowRequestPermissionRationale(permission.BLUETOOTH_CONNECT))
            openAppDetails();
        render();
    }

    boolean granted(String permission){
        return checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED;
    }

    int dp(int value){
        return Math.round(value*getResources().getDisplayMetrics().density);
    }

    int space(){
        return getResources().getDimensionPixelSize(com.hezric.sill.R.dimen.sill_space);
    }

    int color(int id){
        return getColor(id);
    }

    TextView label(CharSequence text,float sp,int color,boolean medium){
        TextView view=new TextView(this);
        view.setText(text);
        view.setTextColor(color(color));
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP,sp);
        view.setTypeface(Typeface.create(medium?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
        return view;
    }

    void addPlain(ViewGroup card,View view,int topMargin){
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin=topMargin;
        card.addView(view,params);
    }

    void render(){
        if(column==null) return;
        ViewParent parent=column.getParent();
        ScrollView shell=parent instanceof ScrollView?(ScrollView)parent:null;
        int scrollY=shell!=null?shell.getScrollY():0;
        column.removeAllViews();
        String[] now=Badge.sync(this);
        buildHero(now);
        buildStatus();
        buildDevices(now);
        buildBackup();
        buildFooter();
        if(shell!=null && scrollY>0) shell.post(()->shell.scrollTo(0,scrollY));
    }

    void buildHero(String[] now){
        ImageView badge=new ImageView(this);
        badge.setBackgroundResource(R.drawable.badge_hero);
        badge.setImageResource(now==null?R.drawable.ic_app_audio:Forms.UI_ICONS[Forms.index(now[1])]);
        badge.setImageTintList(ColorStateList.valueOf(color(now==null
                ?com.hezric.sill.R.color.sill_on_tonal:com.hezric.sill.R.color.sill_on_primary)));
        badge.setPadding(dp(24),dp(24),dp(24),dp(24));
        badge.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        badge.setActivated(now!=null);
        int side=dp(getResources().getConfiguration().screenWidthDp>=600?112:96);
        LinearLayout.LayoutParams iconParams=new LinearLayout.LayoutParams(side,side);
        iconParams.gravity=Gravity.CENTER_HORIZONTAL;
        column.addView(badge,iconParams);
        TextView title=label(now!=null?now[0]:getString(R.string.app),20,
                com.hezric.sill.R.color.sill_ink,true);
        title.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                getResources().getDimension(com.hezric.sill.R.dimen.sill_title));
        title.setGravity(Gravity.CENTER_HORIZONTAL);
        addPlain(column,title,dp(20));
        String status=now==null?getString(R.string.offline)
                :getString(R.string.hero_status,getString(Forms.LABELS[Forms.index(now[1])]));
        TextView tag=ui.status(column,status,now!=null);
        LinearLayout.LayoutParams params=(LinearLayout.LayoutParams)tag.getLayoutParams();
        params.gravity=Gravity.CENTER_HORIZONTAL;
        params.topMargin=dp(12);
        if(now==null){
            TextView hint=label(getString(R.string.hint),14,com.hezric.sill.R.color.sill_ink_variant,false);
            hint.setGravity(Gravity.CENTER_HORIZONTAL);
            addPlain(column,hint,dp(12));
        }
    }

    void buildStatus(){
        boolean bt=granted(permission.BLUETOOTH_CONNECT);
        NotificationManager manager=getSystemService(NotificationManager.class);
        NotificationChannel channel=manager.getNotificationChannel("audio");
        boolean notify=manager.areNotificationsEnabled()
                &&(channel==null||channel.getImportance()!=NotificationManager.IMPORTANCE_NONE);
        boolean background=!getSystemService(ActivityManager.class).isBackgroundRestricted();
        boolean shizukuReady=app.shellState()==ShellAccess.State.READY;
        boolean ready=bt&&background&&(notify||shizukuReady);
        String section=getString(R.string.section_status);
        if(ready){
            ui.heading(column,section);
        }else{
            LinearLayout header=new LinearLayout(this);
            header.setGravity(Gravity.CENTER_VERTICAL);
            TextView heading=ui.heading(header,section);
            LinearLayout.LayoutParams params=(LinearLayout.LayoutParams)heading.getLayoutParams();
            header.setPadding(0,params.topMargin,0,params.bottomMargin);
            params.topMargin=params.bottomMargin=0;
            params.width=LinearLayout.LayoutParams.WRAP_CONTENT;
            params.setMarginEnd(space()/2);
            TextView tag=ui.status(header,getString(R.string.setup_needed),false);
            LinearLayout.LayoutParams tagParams=(LinearLayout.LayoutParams)tag.getLayoutParams();
            tagParams.topMargin=0;
            tagParams.gravity=Gravity.CENTER_VERTICAL;
            addPlain(column,header,0);
        }
        ViewGroup card=ui.card(column);
        if(ready){
            LinearLayout row=new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            ImageView check=new ImageView(this);
            check.setImageResource(R.drawable.ic_check);
            check.setImageTintList(ColorStateList.valueOf(color(com.hezric.sill.R.color.sill_primary)));
            check.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            row.addView(check,dp(40),dp(40));
            LinearLayout text=new LinearLayout(this);
            text.setOrientation(LinearLayout.VERTICAL);
            text.setPaddingRelative(space(),0,0,0);
            text.addView(label(getString(R.string.ready_title),16,com.hezric.sill.R.color.sill_ink,true));
            text.addView(label(getString(R.string.ready_detail),13,com.hezric.sill.R.color.sill_ink_variant,false));
            row.addView(text);
            addPlain(card,row,0);
        }else{
            addPlain(card,label(getString(R.string.setup_detail),14,com.hezric.sill.R.color.sill_ink_variant,false),0);
        }
        boolean first=!ready;
        if(!bt){
            addIssue(card,R.string.bt_title,R.string.bt_detail,R.string.bt_action,first,
                    v->requestPermissions(new String[]{permission.BLUETOOTH_CONNECT},1));
            first=false;
        }
        if(!notify&&!shizukuReady){
            addIssue(card,R.string.notify_title,R.string.notify_detail,R.string.notify_action,first,
                    v->startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName())));
            first=false;
        }
        if(!background){
            addIssue(card,R.string.battery_title,R.string.battery_detail,R.string.battery_action,first,
                    v->openAppDetails());
        }
        buildShizuku();
    }

    void addIssue(ViewGroup card,int title,int detail,int action,boolean primary,
            View.OnClickListener listener){
        addPlain(card,label(getString(title),16,com.hezric.sill.R.color.sill_ink,true),space());
        addPlain(card,label(getString(detail),14,com.hezric.sill.R.color.sill_ink_variant,false),space()/4);
        Button button=ui.action(card,getString(action),primary);
        button.setOnClickListener(listener);
    }

    void buildShizuku(){
        // Optional direct icon; notifications stay usable without Shizuku.
        ShellAccess.State state=app.shellState();
        ViewGroup card=ui.card(column);
        if(state==ShellAccess.State.READY){
            ui.status(card,getString(R.string.shizuku_ready),true);
            addPlain(card,label(getString(R.string.shizuku_detail),14,
                    com.hezric.sill.R.color.sill_ink_variant,false),space()/2);
        }else if(state==ShellAccess.State.UNSUPPORTED){
            ui.status(card,getString(R.string.shizuku_unavailable),false);
            addPlain(card,label(getString(R.string.shizuku_optional),14,
                    com.hezric.sill.R.color.sill_ink_variant,false),space()/2);
        }else if(state==ShellAccess.State.DENIED){
            addPlain(card,label(getString(R.string.shizuku_title),16,
                    com.hezric.sill.R.color.sill_ink,true),0);
            addPlain(card,label(getString(R.string.shizuku_optional),14,
                    com.hezric.sill.R.color.sill_ink_variant,false),space()/4);
            Button action=ui.action(card,getString(R.string.shizuku_action),false);
            action.setOnClickListener(v->app.requestShizukuPermission(SHIZUKU_REQUEST));
        }else{
            addPlain(card,label(getString(R.string.shizuku_start),16,
                    com.hezric.sill.R.color.sill_ink,true),0);
            addPlain(card,label(getString(R.string.shizuku_optional),14,
                    com.hezric.sill.R.color.sill_ink_variant,false),space()/4);
            Button action=ui.action(card,getString(R.string.shizuku_open),false);
            action.setOnClickListener(v->openShizuku());
        }
    }

    void buildDevices(String[] now){
        ui.heading(column,getString(R.string.section_devices));
        ViewGroup card=ui.card(column);
        boolean bt=granted(permission.BLUETOOTH_CONNECT);
        BluetoothAdapter adapter=getSystemService(BluetoothManager.class).getAdapter();
        List<BluetoothDevice> devices=new ArrayList<>();
        if(bt&&adapter!=null){
            try{
                for(BluetoothDevice device:adapter.getBondedDevices()){
                    BluetoothClass cls=device.getBluetoothClass();
                    if(cls!=null&&cls.getMajorDeviceClass()==BluetoothClass.Device.Major.AUDIO_VIDEO)
                        devices.add(device);
                }
            }catch(SecurityException ignored){
                // Permission can be revoked between the check and the enumeration.
            }
        }
        if(devices.isEmpty()){
            addPlain(card,label(getString(R.string.devices_empty),14,
                    com.hezric.sill.R.color.sill_ink_variant,false),0);
            return;
        }
        for(BluetoothDevice device:devices){
            View row=deviceRow(device,now);
            if(row!=null) card.addView(row,new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,LinearLayout.LayoutParams.WRAP_CONTENT));
        }
    }

    View deviceRow(BluetoothDevice device,String[] now){
        BluetoothClass cls;
        String alias,original,address;
        try{
            cls=device.getBluetoothClass();
            if(cls==null) return null;
            alias=device.getAlias();
            original=device.getName();
            address=device.getAddress();
        }catch(SecurityException e){
            return null;
        }
        String name=alias!=null&&!alias.trim().isEmpty()?alias.trim():original==null?getString(R.string.form_generic):original;
        int cod=cls.getDeviceClass();
        String manual=Forms.manual(this,address);
        String auto=Forms.auto(this,name+" "+(original==null?"":original),cod);
        int i=Forms.index(manual!=null?manual:auto);
        boolean connected=now!=null&&address.equals(now[2]);
        String detail=getString(manual!=null?R.string.form_manual:R.string.form_auto,getString(Forms.LABELS[i]));
        String detailText=connected?getString(R.string.device_connected,detail):detail;

        LinearLayout row=new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(64));
        row.setPadding(0,dp(12),0,dp(12));
        TypedValue background=new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground,background,true);
        row.setBackgroundResource(background.resourceId);
        row.setClickable(true);
        row.setFocusable(true);
        row.setContentDescription(name+", "+detailText);

        ImageView icon=new ImageView(this);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        icon.setImageResource(Forms.UI_ICONS[i]);
        GradientDrawable tile=new GradientDrawable();
        tile.setCornerRadius(dp(12));
        tile.setColor(color(connected?com.hezric.sill.R.color.sill_primary:com.hezric.sill.R.color.sill_tonal));
        icon.setBackground(tile);
        icon.setImageTintList(ColorStateList.valueOf(color(connected
                ?com.hezric.sill.R.color.sill_on_primary:com.hezric.sill.R.color.sill_on_tonal)));
        icon.setPadding(dp(8),dp(8),dp(8),dp(8));
        LinearLayout.LayoutParams iconParams=new LinearLayout.LayoutParams(dp(40),dp(40));
        iconParams.setMarginEnd(space());
        row.addView(icon,iconParams);

        LinearLayout texts=new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView title=label(name,16,com.hezric.sill.R.color.sill_ink,false);
        texts.addView(title,new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,LinearLayout.LayoutParams.WRAP_CONTENT));
        texts.addView(label(detailText,13,com.hezric.sill.R.color.sill_ink_variant,false),
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT));
        row.addView(texts,new LinearLayout.LayoutParams(0,LinearLayout.LayoutParams.WRAP_CONTENT,1f));

        ImageView next=new ImageView(this);
        next.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        next.setImageResource(R.drawable.ic_next);
        next.setImageTintList(ColorStateList.valueOf(color(com.hezric.sill.R.color.sill_outline)));
        LinearLayout.LayoutParams nextParams=new LinearLayout.LayoutParams(dp(20),dp(20));
        nextParams.setMarginStart(space()/2);
        row.addView(next,nextParams);
        row.setOnClickListener(v->pick(name,address,auto,manual));
        return row;
    }

    /** Single-choice dialog: row 0 = automatic (shows what it resolves to), then every form. */
    void pick(String name,String address,String auto,String manual){
        int n=Forms.IDS.length;
        String[] labels=new String[n+1];
        labels[0]=getString(R.string.form_auto,getString(Forms.LABELS[Forms.index(auto)]));
        for(int i=0;i<n;i++) labels[i+1]=getString(Forms.LABELS[i]);
        ArrayAdapter<String> rows=new ArrayAdapter<String>(this,
                android.R.layout.simple_list_item_single_choice,labels){
            @Override public View getView(int position,View convertView,ViewGroup group){
                TextView row=(TextView)super.getView(position,convertView,group);
                Drawable icon=getDrawable(Forms.UI_ICONS[position==0?Forms.index(auto):position-1]);
                int size=dp(32);
                icon.setBounds(0,0,size,size);
                row.setCompoundDrawablesRelative(icon,null,null,null);
                row.setCompoundDrawablePadding(dp(16));
                row.setCompoundDrawableTintList(ColorStateList.valueOf(
                        color(com.hezric.sill.R.color.sill_ink)));
                return row;
            }
        };
        new AlertDialog.Builder(this).setTitle(name)
                .setSingleChoiceItems(rows,manual==null?0:Forms.index(manual)+1,(dialog,which)->{
                    String chosen=which==0?null:Forms.IDS[which-1];
                    if(!Forms.choose(this,address,chosen))
                        Toast.makeText(this,R.string.choice_failed,Toast.LENGTH_SHORT).show();
                    dialog.dismiss();
                    render();
                })
                .setNegativeButton(android.R.string.cancel,null)
                .show();
    }

    void buildBackup(){
        ui.heading(column,getString(R.string.section_settings));
        ViewGroup card=ui.card(column);
        addPlain(card,label(getString(R.string.backup_title),16,
                com.hezric.sill.R.color.sill_ink,true),0);
        addPlain(card,label(getString(R.string.backup_detail),14,
                com.hezric.sill.R.color.sill_ink_variant,false),space()/4);
        Button export=ui.action(card,getString(R.string.export_action),true);
        export.setOnClickListener(v->launchTransfer(true));
        Button importButton=ui.action(card,getString(R.string.import_action),false);
        importButton.setOnClickListener(v->launchTransfer(false));
        ui.actions(card,importButton,export);
    }

    void launchTransfer(boolean export){
        SafTransfer transfer=Earshot.transfer(this);
        Intent intent=export?transfer.createDocument():transfer.openDocument();
        startActivityForResult(intent,export?EXPORT_REQUEST:IMPORT_REQUEST);
    }

    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK||data==null||data.getData()==null) return;
        boolean export;
        if(request==EXPORT_REQUEST) export=true;
        else if(request==IMPORT_REQUEST) export=false;
        else return;
        Uri uri=data.getData();
        SafTransfer transfer=Earshot.transfer(this);
        Earshot.worker(this).execute(()->{
            boolean ok=false;
            int count=0;
            try{
                if(export) transfer.write(this,uri);
                else{
                    transfer.read(this,uri);
                    count=Forms.all(this).size();
                }
                ok=true;
            }catch(IOException|JSONException|RuntimeException e){
                ok=false;
            }
            boolean success=ok;
            int imported=count;
            runOnUiThread(()->{
                if(isDestroyed()) return;
                if(!success){
                    Toast.makeText(this,export?R.string.export_failed:R.string.import_failed,
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                if(export) Toast.makeText(this,R.string.export_done,Toast.LENGTH_SHORT).show();
                else Toast.makeText(this,getString(R.string.import_done,imported),
                        Toast.LENGTH_SHORT).show();
                if(!export) render();
            });
        });
    }

    void buildFooter(){
        int space=space();
        TextView footer=label(getString(R.string.footer),12,
                com.hezric.sill.R.color.sill_ink_variant,false);
        LinearLayout.LayoutParams footerParams=new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,LinearLayout.LayoutParams.WRAP_CONTENT);
        footerParams.topMargin=space*2;
        column.addView(footer,footerParams);
        String version=appVersion();
        if(!version.isEmpty()){
            TextView versionView=label(getString(R.string.version,version),12,
                    com.hezric.sill.R.color.sill_ink_variant,false);
            LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,LinearLayout.LayoutParams.WRAP_CONTENT);
            params.topMargin=space/4;
            column.addView(versionView,params);
        }
    }

    String appVersion(){
        try{
            PackageInfo info=getPackageManager().getPackageInfo(getPackageName(),0);
            return info.versionName==null?"":info.versionName;
        }catch(PackageManager.NameNotFoundException e){
            return "";
        }
    }

    void openShizuku(){
        Intent start=getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api");
        if(start!=null) startActivity(start);
        else startActivity(new Intent(Settings.ACTION_APPLICATION_SETTINGS));
    }

    void openAppDetails(){
        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package",getPackageName(),null)));
    }
}
