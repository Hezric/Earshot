package com.hezric.headphonebadge;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import com.hezric.sill.Expressive;

/** Standalone Sound guard page opened from the settings entry row. */
public final class SoundGuardActivity extends Activity implements Expressive.BluePalette {
    @SuppressWarnings("deprecation")
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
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
        root.addView(header(),-1,-2);
        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout body=new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16),dp(4),dp(16),dp(16));
        scroll.addView(body,new ScrollView.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        root.addView(scroll,new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,0,1));
        build(body);
    }

    LinearLayout header(){
        LinearLayout header=new LinearLayout(this);
        header.setMinimumHeight(dp(54));
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0,0,dp(20),0);
        ImageButton back=new ImageButton(this);
        back.setId(R.id.guard_back);
        back.setContentDescription(getString(R.string.back));
        back.setImageResource(R.drawable.ic_guard_back);
        back.setImageTintList(ColorStateList.valueOf(color(com.hezric.sill.R.color.sill_ink_variant)));
        TypedValue ripple=new TypedValue();
        if(getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless,ripple,true))
            back.setBackground(getDrawable(ripple.resourceId));
        back.setPadding(0,0,0,0);
        back.setScaleType(ImageView.ScaleType.CENTER);
        back.setOnClickListener(v->finish());
        header.addView(back,new LinearLayout.LayoutParams(dp(48),dp(48)));
        TextView title=Expressive.title(header,getString(R.string.guard_title));
        title.setId(R.id.guard_page_title);
        title.setTextSize(23);
        title.setMaxLines(1);
        title.setLayoutParams(new LinearLayout.LayoutParams(0,LinearLayout.LayoutParams.WRAP_CONTENT,1));
        return header;
    }

    void build(LinearLayout body){
        Protection[] current={ProtectionStore.load(this)};
        final Expressive.StepperRow[] steppers={null,null,null};

        LinearLayout muteCard=featureCard(body,0,true);
        Switch mute=Expressive.toggle(muteCard,getString(R.string.guard_mute),
                current[0].muteOnDisconnect,checked->{
                    current[0]=current[0].withMute(checked);
                    saveProtection(current[0]);
                });
        mute.setId(R.id.guard_mute);
        addDetail(muteCard,R.id.guard_mute_detail,R.string.guard_mute_detail);

        LinearLayout limitCard=featureCard(body,dp(10),false);
        Switch limit=Expressive.toggle(limitCard,getString(R.string.guard_limit),
                current[0].limitOnConnect,checked->{
                    current[0]=current[0].withLimit(checked);
                    saveProtection(current[0]);
                    syncSteppers(current[0],steppers[0],steppers[1],steppers[2],true);
                });
        limit.setId(R.id.guard_limit);
        addDetail(limitCard,R.id.guard_limit_detail,R.string.guard_limit_detail);
        Expressive.StepperRow trigger=Expressive.stepperRow(body,getString(R.string.guard_trigger),
                Protection.MIN_TRIGGER,Protection.MAX_TRIGGER,current[0].triggerPercent,false,false,value->{
                    current[0]=current[0].withTrigger(value);
                    saveProtection(current[0]);
                });
        identifyStepper(trigger,R.id.guard_trigger_label,R.id.guard_trigger_value);
        steppers[0]=trigger;
        Expressive.StepperRow target=Expressive.stepperRow(body,getString(R.string.guard_target),
                Protection.MIN_TARGET,Protection.MAX_TARGET,current[0].targetPercent,false,true,value->{
                    current[0]=current[0].withTarget(value);
                    saveProtection(current[0]);
                });
        identifyStepper(target,R.id.guard_target_label,R.id.guard_target_value);
        steppers[1]=target;

        LinearLayout capCard=featureCard(body,dp(10),false);
        Switch cap=Expressive.toggle(capCard,getString(R.string.guard_cap),
                current[0].capOnBluetooth,checked->{
                    current[0]=current[0].withCap(checked);
                    saveProtection(current[0]);
                    syncSteppers(current[0],steppers[0],steppers[1],steppers[2],true);
                });
        cap.setId(R.id.guard_cap);
        addDetail(capCard,R.id.guard_cap_detail,R.string.guard_cap_detail);
        Expressive.StepperRow capRow=Expressive.stepperRow(body,getString(R.string.guard_cap_limit),
                Protection.MIN_CAP,Protection.MAX_CAP,current[0].capPercent,false,true,value->{});
        identifyStepper(capRow,R.id.guard_cap_label,R.id.guard_cap_value);
        steppers[2]=capRow;
        ViewGroup capSteps=(ViewGroup)capRow.getChildAt(1);
        Button capMinus=(Button)capSteps.getChildAt(0);
        Button capPlus=(Button)capSteps.getChildAt(2);
        capMinus.setOnClickListener(v->stepCap(current,capRow,trigger,target,-Protection.CAP_STEP));
        capPlus.setOnClickListener(v->stepCap(current,capRow,trigger,target,Protection.CAP_STEP));
        syncSteppers(current[0],trigger,target,capRow,false);
    }

    void stepCap(Protection[] current,Expressive.StepperRow row,Expressive.StepperRow trigger,
                 Expressive.StepperRow target,int delta){
        if(!current[0].capOnBluetooth) return;
        int next=Math.max(Protection.MIN_CAP,Math.min(Protection.MAX_CAP,current[0].capPercent+delta));
        if(next==current[0].capPercent) return;
        current[0]=current[0].withCapPercent(next);
        row.setValue(next);
        saveProtection(current[0]);
        syncSteppers(current[0],trigger,target,row,false);
    }

    LinearLayout featureCard(LinearLayout body,int topMargin,boolean last){
        LinearLayout card=new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(13),dp(4),dp(13),dp(10));
        Expressive.groupSurface(card,true,last);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin=topMargin;
        body.addView(card,params);
        return card;
    }

    void addDetail(LinearLayout card,int id,int text){
        TextView detail=label(getString(text),13,com.hezric.sill.R.color.sill_ink_variant,false);
        detail.setId(id);
        card.addView(detail,new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    static void identifyStepper(Expressive.StepperRow row,int labelId,int valueId){
        row.getChildAt(0).setId(labelId);
        ((ViewGroup)row.getChildAt(1)).getChildAt(1).setId(valueId);
    }

    void syncSteppers(Protection value,Expressive.StepperRow trigger,Expressive.StepperRow target,
                      Expressive.StepperRow cap,boolean animate){
        setStepperEnabled(trigger,value.limitOnConnect,value.triggerPercent,
                Protection.MIN_TRIGGER,Protection.MAX_TRIGGER,animate);
        setStepperEnabled(target,value.limitOnConnect,value.targetPercent,
                Protection.MIN_TARGET,Protection.MAX_TARGET,animate);
        setStepperEnabled(cap,value.capOnBluetooth,value.capPercent,
                Protection.MIN_CAP,Protection.MAX_CAP,animate);
    }

    void setStepperEnabled(Expressive.StepperRow row,boolean enabled,int value,int min,int max,boolean animate){
        ViewGroup steps=(ViewGroup)row.getChildAt(1);
        View label=row.getChildAt(0);
        View minus=steps.getChildAt(0);
        View number=steps.getChildAt(1);
        View plus=steps.getChildAt(2);
        boolean minusOn=enabled && value>min;
        boolean plusOn=enabled && value<max;
        label.setEnabled(enabled);
        number.setEnabled(enabled);
        minus.setEnabled(minusOn);
        plus.setEnabled(plusOn);
        minus.setAlpha(enabled?(minusOn?1f:.35f):1f);
        plus.setAlpha(enabled?(plusOn?1f:.35f):1f);
        fade(row,enabled?1f:.42f,animate);
    }

    void fade(View view,float alpha,boolean animate){
        view.animate().cancel();
        if(animate && android.animation.ValueAnimator.areAnimatorsEnabled())
            view.animate().alpha(alpha).setDuration(160).start();
        else
            view.setAlpha(alpha);
    }

    void saveProtection(Protection value){
        if(!ProtectionStore.save(this,value)){
            Toast.makeText(this,R.string.choice_failed,Toast.LENGTH_SHORT).show();
            return;
        }
        Earshot.audioReconcile(getApplicationContext());
    }

    int dp(int value){
        return Math.round(value*getResources().getDisplayMetrics().density);
    }

    int color(int id){
        return Expressive.color(this,id);
    }

    TextView label(CharSequence text,float sp,int colorId,boolean medium){
        TextView view=new TextView(this);
        view.setText(text);
        view.setTextColor(color(colorId));
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP,sp);
        view.setTypeface(Typeface.create(medium?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
        return view;
    }
}
