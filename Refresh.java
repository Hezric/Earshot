package com.hezric.headphonebadge;
import android.Manifest.permission;
import android.app.*;
import android.bluetooth.*;
import android.content.Intent;
import com.hezric.sill.AdaptiveScreen;
import com.hezric.sill.Expressive;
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
    private AdaptiveScreen screen;
    private LinearLayout column;

    @SuppressWarnings("deprecation")
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        app=(Earshot)getApplication();
        // Target 35 enforces edge-to-edge; keep the shell edge-to-edge on Android 12–14 too.
        getWindow().setDecorFitsSystemWindows(false);
        FrameLayout root=new FrameLayout(this);
        setContentView(root);
        screen=new AdaptiveScreen(root,getString(R.string.section_settings),getString(android.R.string.cancel));
        column=screen.settings;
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
        screen.stage.removeAllViews();
        screen.primary.removeAllViews();
        column.removeAllViews();
        Badge.Output now=Badge.sync(this);
        buildHero(now);
        buildIcons(now);
        buildDevices(now);
        buildStatus(now);
        Expressive.backup(column,getString(R.string.backup_title),getString(R.string.import_action),
                ()->launchTransfer(false),getString(R.string.export_action),()->
                new AlertDialog.Builder(this).setMessage(R.string.backup_detail)
                    .setPositiveButton(R.string.export_action,(d,w)->launchTransfer(true))
                    .setNegativeButton(android.R.string.cancel,null).show());
    }

    void buildHero(Badge.Output now){
        LinearLayout stage=screen.stage;
        stage.setPadding(dp(20),0,dp(20),0);
        LinearLayout header=new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        stage.addView(header,-1,-2);
        Expressive.title(header,getString(R.string.app)).setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        Button more=ui.link(header,getString(R.string.section_settings));
        more.setOnClickListener(v->screen.openSettings());
        more.setVisibility(screen.isSplit()?View.GONE:View.VISIBLE);
        header.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->
                more.setVisibility(screen.isSplit()?View.GONE:View.VISIBLE));
        LinearLayout hero=new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER);
        stage.addView(hero,new LinearLayout.LayoutParams(-1,-2,1));
        FrameLayout art=Expressive.petals(hero);
        int size=dp(252);
        art.setLayoutParams(new LinearLayout.LayoutParams(size,size));
        ImageView image=new ImageView(this);
        if(now==null){
            art.setAlpha(.48f);
            image.setImageResource(R.drawable.pulse);
        }else{
            int[] images={R.drawable.art_buds,R.drawable.art_cans,R.drawable.art_buds,
                    R.drawable.art_band,R.drawable.art_speaker,R.drawable.ic_app_car,R.drawable.ic_app_audio};
            image.setImageResource(images[Forms.index(now.form)]);
            image.setContentDescription(getString(Forms.LABELS[Forms.index(now.form)]));
        }
        art.addView(image,-1,-1);
        if(now!=null) Expressive.badge(hero,getString(R.string.connected),true);
        TextView title=Expressive.title(hero,now==null?getString(R.string.offline):now.title);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0,dp(16),0,dp(8));
        TextView hint=label(getString(now==null?R.string.hint:now.direct?R.string.right:
                now.visible?R.string.left:R.string.notify_title),
                14,com.hezric.sill.R.color.sill_ink_variant,false);
        hint.setGravity(Gravity.CENTER);
        addPlain(hero,hint,0);
    }

    void buildIcons(Badge.Output now){
        LinearLayout heading=new LinearLayout(this);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        screen.primary.addView(heading,-1,-2);
        heading.addView(label(getString(R.string.icons),16,com.hezric.sill.R.color.sill_ink,true),
                new LinearLayout.LayoutParams(0,-2,1));
        boolean editable=now!=null && Forms.validAddress(now.address);
        if(editable && Forms.manual(this,now.address)==null)
            Expressive.badge(heading,getString(R.string.standard),false);
        LinearLayout tiles=new LinearLayout(this);
        screen.primary.addView(tiles,-1,-2);
        int[] labels={R.string.buds,R.string.cans,R.string.speaker,R.string.band};
        int index=0;
        for(int i:new int[]{0,1,4,3}){
            boolean selected=now!=null && Forms.IDS[i].equals(now.form);
            Button button=ui.link(tiles,getString(labels[index++]));
            LinearLayout.LayoutParams cell=new LinearLayout.LayoutParams(0,-2,1);
            if(index>1) cell.setMarginStart(dp(6));
            button.setLayoutParams(cell);
            button.setGravity(Gravity.CENTER);
            button.setTextSize(13);
            button.setSelected(selected);
            button.setEnabled(editable);
            button.setAlpha(editable?1f:.45f);
            button.setPadding(0,dp(14),0,dp(12));
            button.setBackgroundResource(selected?com.hezric.sill.R.drawable.sill_primary:com.hezric.sill.R.drawable.sill_card);
            int tint=color(selected?com.hezric.sill.R.color.sill_on_primary:com.hezric.sill.R.color.sill_ink);
            button.setTextColor(tint);
            Drawable icon=getDrawable(Forms.UI_ICONS[i]).mutate();
            icon.setTint(tint);
            icon.setBounds(0,0,dp(30),dp(30));
            button.setCompoundDrawables(null,icon,null,null);
            button.setCompoundDrawablePadding(dp(8));
            if(editable) button.setOnClickListener(v->save(now.address,now.automatic,Forms.IDS[i]));
        }
    }

    void save(String address,String automatic,String choice){
        boolean saved=Forms.choose(this,address,automatic.equals(choice)?null:choice);
        Toast.makeText(this,saved?R.string.saved:R.string.choice_failed,Toast.LENGTH_SHORT).show();
        render();
    }

    void buildStatus(Badge.Output now){
        boolean bt=granted(permission.BLUETOOTH_CONNECT);
        NotificationManager manager=getSystemService(NotificationManager.class);
        NotificationChannel channel=manager.getNotificationChannel("audio");
        boolean notify=manager.areNotificationsEnabled()
                &&(channel==null||channel.getImportance()!=NotificationManager.IMPORTANCE_NONE);
        boolean background=!getSystemService(ActivityManager.class).isBackgroundRestricted();
        boolean shizukuReady=now!=null?now.direct:app.shellState()==ShellAccess.State.READY && !Boolean.FALSE.equals(app.enhancement());
        buildShizuku();
        if(bt&&background&&(notify||shizukuReady)) return;
        ViewGroup card=ui.card(column);
        boolean first=true;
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
    }

    void addIssue(ViewGroup card,int title,int detail,int action,boolean primary,
            View.OnClickListener listener){
        addPlain(card,label(getString(title),16,com.hezric.sill.R.color.sill_ink,true),space());
        addPlain(card,label(getString(detail),14,com.hezric.sill.R.color.sill_ink_variant,false),space()/4);
        Button button=ui.action(card,getString(action),primary);
        button.setOnClickListener(listener);
    }

    void buildShizuku(){
        ShellAccess.State state=app.shellState();
        boolean ask=state==ShellAccess.State.DENIED;
        if(state==ShellAccess.State.UNSUPPORTED){
            ui.status(column,getString(R.string.shizuku_unavailable),false);
            return;
        }
        Expressive.access(column,getString(R.string.shizuku_title),
                getString(ask?R.string.shizuku_action:R.string.shizuku_open),
                state==ShellAccess.State.READY,app.enhancement(),
                ()->{if(ask) app.requestShizukuPermission(SHIZUKU_REQUEST); else openShizuku();},
                app::enableDirect);
    }

    void buildDevices(Badge.Output now){
        column.addView(label(getString(R.string.section_devices),16,com.hezric.sill.R.color.sill_ink,true));
        ViewGroup card=column;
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
        List<View> rows=new ArrayList<>();
        for(BluetoothDevice device:devices){
            View row=deviceRow(device,now);
            if(row!=null) rows.add(row);
        }
        Expressive.items(card,rows.toArray(new View[0]),getString(R.string.all,rows.size()),getString(R.string.less));
    }

    View deviceRow(BluetoothDevice device,Badge.Output now){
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
        boolean connected=now!=null&&address.equals(now.address);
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
        labels[0]=getString(R.string.standard)+" · "+getString(Forms.LABELS[Forms.index(auto)]);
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
                    dialog.dismiss();
                    save(address,auto,chosen);
                })
                .setNegativeButton(android.R.string.cancel,null)
                .show();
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
