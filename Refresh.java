package com.hezric.headphonebadge;
import android.Manifest.permission;
import android.app.*;
import android.content.Intent;
import com.hezric.sill.AdaptiveScreen;
import com.hezric.sill.Expressive;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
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
import java.util.List;
import org.json.JSONException;

public final class Refresh extends Activity implements Expressive.BluePalette {
    static final int EXPORT_REQUEST=41;
    static final int IMPORT_REQUEST=42;
    static final int SHIZUKU_REQUEST=46;
    private final NativeComponents ui=new NativeComponents();
    private Earshot app;
    private AdaptiveScreen screen;
    private LinearLayout column,coverFooter;
    private DeviceArt art;
    private TextView status,title,hint;
    private View footerGap;
    private Dialog panel,guardPanel;
    private LinearLayout allRows,preview;
    private ScrollView deviceScroll;
    private int previewSpace=-1,previewWidth;
    private Badge.Output current;
    private Devices devices;
    private List<Devices.Entry> remembered;
    private LinearLayout hero;
    private boolean wide;
    private String previousChoice;
    private boolean animateChoice;
    private int previousRoute=-1;
    private static final int NOTIFICATIONS=47;

    @SuppressWarnings("deprecation")
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        app=(Earshot)getApplication();
        // Target 35 enforces edge-to-edge; keep the shell edge-to-edge on Android 12–14 too.
        getWindow().setDecorFitsSystemWindows(false);
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(color(com.hezric.sill.R.color.sill_page));
        root.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(bars.left,bars.top,bars.right,bars.bottom);
            return WindowInsets.CONSUMED;
        });
        setContentView(root);
        screen=new AdaptiveScreen(root,getString(R.string.section_settings),getString(R.string.close));
        screen.setLayoutParams(new LinearLayout.LayoutParams(-1,0,1));
        coverFooter=new LinearLayout(this);
        coverFooter.setPadding(dp(16),dp(6),dp(16),dp(16));
        root.addView(coverFooter,-1,-2);
        column=screen.settings;
        column.setPadding(dp(16),0,dp(16),0);
        wide=getResources().getConfiguration().screenWidthDp>=600;
        screen.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            if(wide!=screen.isSplit()) screen.post(()->{
                wide=screen.isSplit();
                render();
            });
        });
        buildHero();
        screen.getViewTreeObserver().addOnPreDrawListener(this::fitPreview);
        if(state!=null && state.getBoolean("devices")) screen.post(this::allDevices);
    }

    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);
        state.putBoolean("devices",panel!=null && panel.isShowing());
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
        if(code==NOTIFICATIONS){
            if(results.length>0 && results[0]==PackageManager.PERMISSION_GRANTED) app.selectRoute(Badge.LEFT);
            else render();
            return;
        }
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

    int color(int id){
        return Expressive.color(this,id);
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
        screen.primary.removeAllViews();
        column.removeAllViews();
        devices=Identity.devices(this);
        current=devices.current();
        hero.setGravity(Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        hero.setPadding(dp(16),wide?dp(90):0,dp(16),0);
        screen.stage.setGravity(Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        ((LinearLayout.LayoutParams)screen.stage.getLayoutParams()).weight=0;
        screen.primary.setPadding(dp(16),dp(wide?4:10),dp(16),dp(6));
        art.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(wide?290:212)));
        art.setShield(DeviceArt.shieldActive(ProtectionStore.load(this).activeCount()));
        art.bind(current==null?Contour.OFF:Forms.index(current.form));
        ((LinearLayout.LayoutParams)status.getLayoutParams()).topMargin=dp(wide?24:10);
        status.setVisibility(current==null?View.GONE:View.VISIBLE);
        title.setText(current==null?getString(R.string.waiting):current.title);
        hint.setText(current==null?R.string.hint:Badge.hint(current.route,current.visible));
        buildIcons(current);
        buildAccess();
        buildDevices(current);
        buildStatus();
        buildProtection();
        screen.pinFooter();
        footerGap=column.getChildAt(column.getChildCount()-1);
        LinearLayout footer=Expressive.footer(column,getString(R.string.backup_title),getString(R.string.import_action),
                ()->launchTransfer(false),getString(R.string.export_action),()->
                new AlertDialog.Builder(this).setMessage(R.string.backup_detail)
                    .setPositiveButton(R.string.export_action,(d,w)->launchTransfer(true))
                    .setNegativeButton(android.R.string.cancel,null).show(),
                getString(R.string.about),Identity.VERSION,()->Expressive.aboutSheet(this,getString(R.string.app),
                    Identity.VERSION,getString(R.string.about_detail),R.mipmap.ic_launcher,
                    "https://github.com/Hezric/Earshot",
                    getString(R.string.close),getString(R.string.no_browser)));
        ((ViewGroup)footer.getChildAt(0)).getChildAt(0).setId(R.id.backup_title);
        coverFooter.removeAllViews();
        coverFooter.setVisibility(wide?View.GONE:View.VISIBLE);
        if(!wide){
            // Split Sill's two-row group across the settings sheet and the fixed footer.
            View about=footer.getChildAt(1);
            footer.removeView(about);
            Expressive.groupSurface(footer.getChildAt(0),true,true);
            Expressive.groupSurface(about,true,true);
            coverFooter.addView(about,-1,-2);
        }
    }

    void buildHero(){
        LinearLayout stage=screen.stage;
        LinearLayout header=new LinearLayout(this);
        header.setPadding(dp(20),0,dp(8),0);
        header.setMinimumHeight(dp(54));
        header.setGravity(Gravity.CENTER_VERTICAL);
        stage.addView(header,-1,-2);
        TextView appTitle=Expressive.title(header,getString(R.string.app));
        appTitle.setId(R.id.app_title);
        appTitle.setTextSize(23);
        appTitle.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        // The sheet header carries Settings on compact screens; the wide pane has no standalone heading.
        screen.settingsAction(header,getString(R.string.section_settings),new View(this));
        hero=new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        stage.addView(hero,-1,-2);
        art=new DeviceArt(this);
        hero.addView(art);
        status=ui.status(hero,"",true);
        LinearLayout.LayoutParams tag=new LinearLayout.LayoutParams(-2,-2);
        ((GradientDrawable)status.getBackground().mutate()).setStroke(dp(1),color(com.hezric.sill.R.color.sill_outline_variant));
        status.setTextSize(12);
        status.setPadding(dp(9),dp(4),dp(9),dp(4));
        status.setLayoutParams(tag);
        status.setTextColor(color(com.hezric.sill.R.color.sill_on_secondary_container));
        status.setSelected(true);
        status.setText(R.string.connected);
        android.graphics.drawable.Drawable dot=getDrawable(com.hezric.sill.R.drawable.sill_dot).mutate();
        dot.setTint(color(com.hezric.sill.R.color.sill_primary));
        status.setCompoundDrawablesRelativeWithIntrinsicBounds(dot,null,null,null);
        title=Expressive.title(hero,"");
        title.setId(R.id.status_title);
        title.setGravity(Gravity.CENTER);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        title.setPadding(0,dp(8),0,dp(2));
        hint=label("",13,com.hezric.sill.R.color.sill_ink_variant,false);
        hint.setId(R.id.status_hint);
        hint.setGravity(Gravity.CENTER);
        addPlain(hero,hint,0);
    }

    LinearLayout heading(int text){
        LinearLayout line=new LinearLayout(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setMinimumHeight(dp(48));
        line.setPadding(dp(4),0,dp(4),0);
        addPlain(screen.primary,line,text==R.string.section_devices?dp(10):0);
        TextView caption=label(getString(text),16,com.hezric.sill.R.color.sill_ink,true);
        caption.setAccessibilityHeading(true);
        if(getResources().getConfiguration().fontScale>=1.2f){
            line.setOrientation(LinearLayout.VERTICAL);
            line.addView(caption);
        }else line.addView(caption,new LinearLayout.LayoutParams(0,-2,1));
        return line;
    }

    void buildIcons(Badge.Output now){
        LinearLayout line=heading(R.string.icons);
        line.getChildAt(0).setId(R.id.device_heading);
        boolean enabled=now!=null && Forms.validAddress(now.address);
        String manual=enabled?devices.manual(now.address):null;
        tiles(screen.primary,enabled,manual,choice->{
            previousChoice=manual;
            animateChoice=!java.util.Objects.equals(choice,manual);
            save(now.address,choice,false);
            animateChoice=false;
        });
    }

    static int columns(int paneDp,float fontScale){
        return (paneDp-32-9)/4f>=64*fontScale?4:2;
    }

    static int tileTextSize(String language){
        return "en".equals(language)?12:13;
    }

    void tiles(LinearLayout parent,boolean enabled,String manual,java.util.function.Consumer<String> select){
        int[] labels={R.string.standard,R.string.buds,R.string.cans,R.string.open,R.string.band,
                R.string.speaker,R.string.car,R.string.form_generic};
        int width=getResources().getConfiguration().screenWidthDp;
        int columns=columns(wide?width/2:width,getResources().getConfiguration().fontScale);
        for(int i=0;i<labels.length;i+=columns){
            LinearLayout row=new LinearLayout(this);
            addPlain(parent,row,i==0?0:dp(3));
            for(int j=i;j<i+columns;j++){
                String id=j==0?null:Forms.IDS[j-1];
                boolean selected=enabled && java.util.Objects.equals(id,manual);
                Button button=Expressive.tile(row,getString(labels[j]),
                        j==0?R.drawable.ic_auto:Forms.UI_ICONS[j-1],selected,j==i,j==i+columns-1,
                        animateChoice && (selected || java.util.Objects.equals(previousChoice,id)));
                LinearLayout.LayoutParams cell=new LinearLayout.LayoutParams(0,-1,1);
                if(j>i) cell.setMarginStart(dp(3));
                button.setLayoutParams(cell);
                if(columns==4){
                    int maxSp=tileTextSize(getResources().getConfiguration().getLocales().get(0).getLanguage());
                    button.setAutoSizeTextTypeUniformWithConfiguration(11,maxSp,1,TypedValue.COMPLEX_UNIT_SP);
                    button.setMaxLines(1);
                }
                if(j==0) button.setId(R.id.device_tile_auto);
                else if(j==1) button.setId(R.id.device_tile_earbuds);
                button.setEnabled(enabled);
                button.setAlpha(enabled?1:.48f);
                button.setOnClickListener(v->select.accept(id));
            }
        }
    }

    void save(String address,String choice,boolean forget){
        if(!devices.choose(address,choice,forget)){
            Toast.makeText(this,R.string.choice_failed,Toast.LENGTH_SHORT).show();
            return;
        }
        boolean reopen=panel!=null && panel.isShowing();
        render();
        if(reopen) allDevices();
    }

    void buildAccess(){
        boolean bt=devices.available();
        boolean background=!getSystemService(ActivityManager.class).isBackgroundRestricted();
        if(!bt) addIssue(R.string.bt_title,R.string.bt_detail,R.string.bt_action,
                v->requestPermissions(new String[]{permission.BLUETOOTH_CONNECT},1));
        if(!background) addIssue(R.string.battery_title,R.string.battery_detail,R.string.battery_action,
                v->openAppDetails());
    }

    void addIssue(int title,int detail,int action,View.OnClickListener listener){
        LinearLayout row=new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(58));
        row.setPadding(dp(13),dp(4),dp(3),dp(4));
        Expressive.groupSurface(row,true,true);
        addPlain(screen.primary,row,dp(3));
        LinearLayout copy=new LinearLayout(this);
        copy.setOrientation(LinearLayout.VERTICAL);
        row.addView(copy,new LinearLayout.LayoutParams(0,-2,1));
        addPlain(copy,label(getString(title),15,com.hezric.sill.R.color.sill_ink,true),0);
        addPlain(copy,label(getString(detail),12,com.hezric.sill.R.color.sill_ink_variant,false),0);
        Expressive.action(row,getString(action)).setOnClickListener(listener);
    }

    void buildStatus(){
        TextView heading=label(getString(R.string.notify_title),16,com.hezric.sill.R.color.sill_ink,true);
        heading.setPadding(dp(4),0,dp(4),0);
        heading.setAccessibilityHeading(true);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.setMinimumHeight(dp(wide?48:38));
        addPlain(column,heading,0);
        LinearLayout row=new LinearLayout(this);
        addPlain(column,row,0);
        int[] labels={R.string.route_off,R.string.route_left,R.string.route_right};
        int[] icons={R.drawable.ic_route_off,R.drawable.ic_route_left,R.drawable.ic_route_right};
        int selected=app.route();
        boolean changed=previousRoute>=0 && previousRoute!=selected;
        for(int i=0;i<labels.length;i++){
            int route=i;
            Button tile=Expressive.tile(row,getString(labels[i]),icons[i],route==selected,
                    route==Badge.OFF,route==Badge.RIGHT,changed && (route==previousRoute || route==selected));
            tile.setMinHeight(dp(70));
            LinearLayout.LayoutParams cell=new LinearLayout.LayoutParams(0,-1,1);
            if(i>0) cell.setMarginStart(dp(3));
            tile.setLayoutParams(cell);
            // Off may be a permission fallback. An explicit tap must replace the saved route.
            tile.setOnClickListener(v->chooseRoute(route));
        }
        previousRoute=selected;
    }

    void chooseRoute(int route){
        if(route==Badge.LEFT && !app.notifications()){
            render();
            if(android.os.Build.VERSION.SDK_INT>=33 && !granted(permission.POST_NOTIFICATIONS)){
                requestPermissions(new String[]{permission.POST_NOTIFICATIONS},NOTIFICATIONS);
            }else startActivityForResult(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()),NOTIFICATIONS);
        }else if(route==Badge.RIGHT && app.shellState()!=ShellAccess.State.READY){
            render();
            showShizukuNotice();
        }else app.selectRoute(route);
    }

    void buildProtection(){
        Protection protection=ProtectionStore.load(this);
        int active=protection.activeCount();
        LinearLayout row=new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(54));
        row.setPadding(dp(13),0,dp(13),0);
        row.setId(R.id.guard_entry);
        Expressive.groupSurface(row,true,true);
        TypedValue background=new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground,background,true);
        row.setForeground(getDrawable(background.resourceId));
        row.setClipToOutline(true);
        row.setClickable(true);
        row.setFocusable(true);
        addPlain(column,row,dp(10));
        TextView title=label(getString(R.string.guard_title),16,com.hezric.sill.R.color.sill_ink,true);
        title.setId(R.id.guard_title);
        title.setMaxLines(1);
        row.addView(title,new LinearLayout.LayoutParams(0,LinearLayout.LayoutParams.WRAP_CONTENT,1));
        TextView summary=label(active==0?getString(R.string.guard_summary_off)
                :getString(R.string.guard_summary_on,active),14,com.hezric.sill.R.color.sill_ink_variant,false);
        summary.setId(R.id.guard_summary);
        summary.setGravity(Gravity.CENTER_VERTICAL);
        summary.setMaxLines(1);
        summary.setFontFeatureSettings("tnum");
        android.graphics.drawable.Drawable chevron=getDrawable(com.hezric.sill.R.drawable.sill_chevron).mutate();
        chevron.setTint(color(com.hezric.sill.R.color.sill_ink_variant));
        summary.setCompoundDrawablesRelativeWithIntrinsicBounds(null,null,chevron,null);
        summary.setCompoundDrawablePadding(dp(4));
        row.addView(summary,new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,LinearLayout.LayoutParams.WRAP_CONTENT));
        row.setOnClickListener(v->openGuardSheet());
    }

    void openGuardSheet(){
        Dialog sheet=screen.openPanel(getString(R.string.guard_title),getString(R.string.close),
                new SoundGuardSheet(this).build());
        guardPanel=sheet;
        sheet.setOnDismissListener(d->{
            if(guardPanel==d) guardPanel=null;
            if(!isFinishing() && !isDestroyed()) render();
        });
        if(android.animation.ValueAnimator.areAnimatorsEnabled()){
            View decor=sheet.getWindow().getDecorView();
            decor.setTranslationY(dp(96));
            decor.animate().translationY(0).setDuration(400)
                    .setInterpolator(new android.view.animation.OvershootInterpolator(1.4f)).start();
        }
    }
    void buildDevices(Badge.Output now){
        LinearLayout line=heading(R.string.section_devices);
        remembered=devices.paired();
        remembered.sort((a,b)->{
            if(now!=null){
                int connected=Boolean.compare(b.address.equals(now.address),a.address.equals(now.address));
                if(connected!=0) return connected;
            }
            int date=b.date.compareTo(a.date);
            return date!=0?date:a.address.compareTo(b.address);
        });
        if(!remembered.isEmpty()){
            Button all=ui.link(line,getString(R.string.all,remembered.size()));
            all.setLayoutParams(new LinearLayout.LayoutParams(-2,-2));
            line.setPaddingRelative(dp(4),0,dp(12),0);
            all.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
            all.setTextSize(13);
            all.setTextColor(color(com.hezric.sill.R.color.sill_primary));
            all.setLetterSpacing(0);
            all.setOnClickListener(v->allDevices());
        }
        preview=new LinearLayout(this);
        preview.setOrientation(LinearLayout.VERTICAL);
        if(wide||remembered.isEmpty()){
            deviceScroll=null;
            addPlain(screen.primary,preview,0);
            if(remembered.isEmpty()) rows(preview,0);
        }else{
            deviceScroll=new ScrollView(this);
            deviceScroll.addView(preview,-1,-2);
            deviceScroll.setVerticalScrollBarEnabled(false);
            Expressive.groupSurface(deviceScroll,true,true);
            deviceScroll.getBackground().setAlpha(0);
            deviceScroll.setClipToOutline(true);
            addPlain(screen.primary,deviceScroll,0);
            rows(preview,remembered.size());
        }
        previewSpace=-1;
        if(allRows!=null && panel!=null && panel.isShowing()){
            allRows.removeAllViews();
            rows(allRows,remembered.size());
        }
    }

    static int fitRows(int space,int gap,int[] heights){
        for(int i=0;i<heights.length;i++){
            space-=heights[i]+(i==0?0:gap);
            if(space<0) return i;
        }
        return heights.length;
    }

    // Decide before drawing, once both the stage and the settings have real, localized heights.
    boolean fitPreview(){
        if(preview==null || remembered.isEmpty() || preview.getWidth()==0 || wide!=screen.isSplit()) return true;
        // The weighted footer gap can yield its extra height to complete device rows.
        int extra=wide?Math.max(0,footerGap.getMeasuredHeight()-footerGap.getLayoutParams().height):0;
        int space=Math.max(0,screen.getHeight()+extra-screen.getPaddingTop()-screen.getPaddingBottom()
                -(wide?column.getMeasuredHeight():screen.stage.getMeasuredHeight())
                -screen.primary.getMeasuredHeight()+(wide?preview:deviceScroll).getMeasuredHeight());
        if(space==previewSpace && previewWidth==preview.getWidth()) return true;
        previewSpace=space;
        previewWidth=preview.getWidth();
        if(!wide){
            int height=0;
            for(int i=0;i<preview.getChildCount();i++){
                int bottom=preview.getChildAt(i).getBottom();
                if(bottom>space) break;
                height=bottom;
            }
            deviceScroll.getLayoutParams().height=height;
            deviceScroll.requestLayout();
            return false;
        }
        int width=View.MeasureSpec.makeMeasureSpec(previewWidth,View.MeasureSpec.EXACTLY);
        int gap=dp(3);
        int[] heights=new int[remembered.size()];
        List<View> candidates=new java.util.ArrayList<>();
        int used=0;
        for(Devices.Entry entry:remembered){
            View row=deviceRow(entry,current);
            row.measure(width,View.MeasureSpec.UNSPECIFIED);
            heights[candidates.size()]=row.getMeasuredHeight();
            used+=row.getMeasuredHeight()+(candidates.isEmpty()?0:gap);
            candidates.add(row);
            if(used>space) break;
        }
        int count=fitRows(space,gap,heights);
        preview.removeAllViews();
        for(int i=0;i<count;i++){
            View row=candidates.get(i);
            Expressive.groupSurface(row,i==0,i==count-1);
            addPlain(preview,row,i==0?0:gap);
        }
        preview.requestLayout();
        return false;
    }

    void rows(LinearLayout parent,int limit){
        int count=Math.min(limit,remembered.size());
        if(count==0) addPlain(parent,label(getString(R.string.devices_empty),14,
                com.hezric.sill.R.color.sill_ink_variant,false),0);
        for(int i=0;i<count;i++){
            View row=deviceRow(remembered.get(i),current);
            Expressive.groupSurface(row,i==0,i==count-1);
            if(parent!=preview){
                row.setMinimumHeight(dp(60));
                ((GradientDrawable)row.getBackground()).setColor(color(com.hezric.sill.R.color.sill_high));
            }
            addPlain(parent,row,i==0?0:dp(3));
        }
    }

    LinearLayout panelBody(){
        LinearLayout body=new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16),0,dp(16),0);
        return body;
    }

    void allDevices(){
        LinearLayout body=panelBody();
        rows(body,remembered.size());
        allRows=body;
        panel=screen.openPanel(getString(R.string.section_devices),getString(R.string.close),body);
    }

    static String connectionLabel(boolean connected,String currentLabel,String date){
        if(connected) return currentLabel;
        return date.isEmpty()?"":date.substring(5);
    }

    View deviceRow(Devices.Entry device,Badge.Output now){
        String address=device.address,name=device.name,auto=device.automatic;
        String manual=devices.manual(address);
        boolean ignored=Forms.isIgnored(manual);
        int i=Forms.index(manual!=null&&!ignored?manual:auto);
        boolean connected=now!=null&&address.equals(now.address);
        String detail=getString(ignored?R.string.ignored:Forms.LABELS[i]);

        LinearLayout row=new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(56));
        row.setPadding(dp(12),dp(6),dp(12),dp(6));
        TypedValue background=new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground,background,true);
        row.setForeground(getDrawable(background.resourceId));
        row.setClickable(true);
        row.setFocusable(true);
        row.setContentDescription(getString(R.string.device_type_description,name,detail));

        ImageView icon=new ImageView(this);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        icon.setImageResource(ignored?R.drawable.ic_route_off:Forms.UI_ICONS[i]);
        GradientDrawable tile=new GradientDrawable();
        tile.setShape(GradientDrawable.OVAL);
        tile.setColor(color(connected?com.hezric.sill.R.color.sill_tonal:com.hezric.sill.R.color.sill_lowest));
        icon.setBackground(tile);
        icon.setImageTintList(ColorStateList.valueOf(color(connected
                ?com.hezric.sill.R.color.sill_on_tonal:com.hezric.sill.R.color.sill_primary)));
        icon.setPadding(dp(8),dp(8),dp(8),dp(8));
        LinearLayout.LayoutParams iconParams=new LinearLayout.LayoutParams(dp(36),dp(36));
        iconParams.setMarginEnd(dp(12));
        row.addView(icon,iconParams);

        LinearLayout texts=new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView title=label(name,14,com.hezric.sill.R.color.sill_ink,false);
        texts.addView(title,new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,LinearLayout.LayoutParams.WRAP_CONTENT));
        texts.addView(label(detail,12,com.hezric.sill.R.color.sill_ink_variant,false),
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT));
        row.addView(texts,new LinearLayout.LayoutParams(0,LinearLayout.LayoutParams.WRAP_CONTENT,1f));

        String date=device.date;
        String value=connectionLabel(connected,getString(R.string.current),date);
        if(!value.isEmpty()){
            TextView stamp=label(value,12,connected?com.hezric.sill.R.color.sill_on_tonal:
                    com.hezric.sill.R.color.sill_ink_variant,connected);
            stamp.setFontFeatureSettings("tnum");
            if(connected){
                GradientDrawable capsule=new GradientDrawable();
                capsule.setColor(color(com.hezric.sill.R.color.sill_tonal));
                capsule.setCornerRadius(dp(24));
                stamp.setBackground(capsule);
                stamp.setPadding(dp(6),dp(3),dp(6),dp(3));
            }
            LinearLayout.LayoutParams stampParams=new LinearLayout.LayoutParams(-2,-2);
            stampParams.setMarginStart(dp(6));
            row.addView(stamp,stampParams);
            row.setContentDescription(getString(R.string.device_description,name,detail,connected?value:date));
        }
        row.setOnClickListener(v->pick(name,address,auto,manual));
        return row;
    }

    void pick(String name,String address,String auto,String manual){
        LinearLayout body=panelBody();
        boolean ignored=devices.ignored(address);
        String state=ignored?getString(R.string.ignored):
                getString(Forms.LABELS[Forms.index(manual==null?auto:manual)]);
        addPlain(body,label(getString(manual==null?R.string.form_auto:R.string.form_manual,
                state),14,com.hezric.sill.R.color.sill_ink_variant,false),0);
        tiles(body,true,manual,choice->save(address,choice,false));
        LinearLayout ignoreRow=new LinearLayout(this);
        Button ignore=Expressive.action(ignoreRow,getString(ignored?R.string.ignored:R.string.ignore));
        ignore.setLayoutParams(new LinearLayout.LayoutParams(-1,-2));
        ignore.setEnabled(!ignored);
        ignore.setAlpha(ignored?.48f:1);
        ignore.setOnClickListener(v->save(address,Forms.IGNORE,false));
        addPlain(body,ignoreRow,dp(10));
        LinearLayout actions=new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        addPlain(body,actions,dp(10));
        Button reset=Expressive.action(actions,getString(R.string.reset));
        reset.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        reset.setOnClickListener(v->save(address,null,false));
        Button delete=Expressive.action(actions,getString(R.string.forget));
        delete.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        TypedValue error=new TypedValue();
        if(getTheme().resolveAttribute(android.R.attr.colorError,error,true))
            delete.setTextColor(error.resourceId==0?error.data:getColor(error.resourceId));
        delete.setOnClickListener(v->new AlertDialog.Builder(this).setTitle(name)
                .setMessage(R.string.forget_detail)
                .setPositiveButton(R.string.forget,(d,w)->save(address,null,true))
                .setNegativeButton(android.R.string.cancel,null).show());
        allRows=null;
        panel=screen.openPanel(name,getString(R.string.close),body);
    }

    void launchTransfer(boolean export){
        SafTransfer transfer=Earshot.transfer(this);
        Intent intent=export?transfer.createDocument():transfer.openDocument();
        startActivityForResult(intent,export?EXPORT_REQUEST:IMPORT_REQUEST);
    }

    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==NOTIFICATIONS){
            if(app.notifications()) app.selectRoute(Badge.LEFT);
            return;
        }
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
                    count=Identity.devices(this).choices().size();
                }
                ok=true;
            }catch(IOException|JSONException|RuntimeException e){
                ok=false;
            }
            boolean success=ok;
            int imported=count;
            runOnUiThread(()->{
                if(isDestroyed()||isFinishing()) return;
                if(!success){
                    if(export) Toast.makeText(this,R.string.export_failed,Toast.LENGTH_SHORT).show();
                    else new AlertDialog.Builder(this).setTitle(R.string.import_failed)
                            .setMessage(R.string.import_failed_detail).setPositiveButton(R.string.close,null).show();
                    return;
                }
                if(export) Toast.makeText(this,R.string.export_done,Toast.LENGTH_SHORT).show();
                else Toast.makeText(this,getString(R.string.import_done,imported),
                        Toast.LENGTH_SHORT).show();
                if(!export) render();
            });
        });
    }

    void showShizukuNotice(){
        String close=getString(R.string.close);
        if(app.shellState()==ShellAccess.State.DENIED){
            Expressive.shizukuNotice(this,getString(R.string.shizuku_permission),getString(R.string.shizuku_detail),
                    close,getString(R.string.request_access),()->app.requestShizukuPermission(SHIZUKU_REQUEST));
            return;
        }
        Intent start=getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api");
        Expressive.shizukuNotice(this,getString(R.string.shizuku_unavailable),getString(R.string.shizuku_setup),
                close,start==null?null:getString(R.string.open_shizuku),start==null?null:()->startActivity(start));
    }

    void openAppDetails(){
        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package",getPackageName(),null)));
    }
}
