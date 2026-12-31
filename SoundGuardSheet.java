package com.hezric.headphonebadge;

import android.app.Activity;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.Toast;
import com.hezric.sill.Expressive;

/** Sound guard controls shown in the bottom sheet opened from the settings row. */
final class SoundGuardSheet {
    private final Activity owner;

    SoundGuardSheet(Activity owner){
        this.owner=owner;
    }

    View build(){
        LinearLayout body=new LinearLayout(owner);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16),0,dp(16),dp(8));
        Protection[] current={ProtectionStore.load(owner)};
        final Expressive.StepperRow[] steppers={null,null,null};

        LinearLayout muteCard=featureCard(body,0,true);
        Switch mute=Expressive.toggle(muteCard,owner.getString(R.string.guard_mute),
                current[0].muteOnDisconnect,checked->{
                    current[0]=current[0].withMute(checked);
                    save(current[0]);
                });
        styleSwitch(mute,R.id.guard_mute);

        LinearLayout limitCard=featureCard(body,dp(10),false);
        Switch limit=Expressive.toggle(limitCard,owner.getString(R.string.guard_limit),
                current[0].limitOnConnect,checked->{
                    current[0]=current[0].withLimit(checked);
                    save(current[0]);
                    syncSteppers(current[0],steppers[0],steppers[1],steppers[2],true);
                });
        styleSwitch(limit,R.id.guard_limit);
        Expressive.StepperRow trigger=Expressive.stepperRow(body,owner.getString(R.string.guard_trigger),
                Protection.MIN_TRIGGER,Protection.MAX_TRIGGER,current[0].triggerPercent,false,false,value->{
                    current[0]=current[0].withTrigger(value);
                    save(current[0]);
                });
        identifyStepper(trigger,R.id.guard_trigger_label,R.id.guard_trigger_value);
        steppers[0]=trigger;
        Expressive.StepperRow target=Expressive.stepperRow(body,owner.getString(R.string.guard_target),
                Protection.MIN_TARGET,Protection.MAX_TARGET,current[0].targetPercent,false,true,value->{
                    current[0]=current[0].withTarget(value);
                    save(current[0]);
                });
        identifyStepper(target,R.id.guard_target_label,R.id.guard_target_value);
        steppers[1]=target;

        LinearLayout capCard=featureCard(body,dp(10),false);
        Switch cap=Expressive.toggle(capCard,owner.getString(R.string.guard_cap),
                current[0].capOnBluetooth,checked->{
                    current[0]=current[0].withCap(checked);
                    save(current[0]);
                    syncSteppers(current[0],steppers[0],steppers[1],steppers[2],true);
                });
        styleSwitch(cap,R.id.guard_cap);
        Expressive.StepperRow capRow=Expressive.stepperRow(body,owner.getString(R.string.guard_cap_limit),
                Protection.MIN_CAP,Protection.MAX_CAP,current[0].capPercent,false,true,value->{});
        identifyStepper(capRow,R.id.guard_cap_label,R.id.guard_cap_value);
        steppers[2]=capRow;
        ViewGroup capSteps=(ViewGroup)capRow.getChildAt(1);
        Button capMinus=(Button)capSteps.getChildAt(0);
        Button capPlus=(Button)capSteps.getChildAt(2);
        capMinus.setOnClickListener(v->stepCap(current,capRow,trigger,target,-Protection.CAP_STEP));
        capPlus.setOnClickListener(v->stepCap(current,capRow,trigger,target,Protection.CAP_STEP));
        syncSteppers(current[0],trigger,target,capRow,false);
        return body;
    }

    void stepCap(Protection[] current,Expressive.StepperRow row,Expressive.StepperRow trigger,
                 Expressive.StepperRow target,int delta){
        if(!current[0].capOnBluetooth) return;
        int next=Math.max(Protection.MIN_CAP,Math.min(Protection.MAX_CAP,current[0].capPercent+delta));
        if(next==current[0].capPercent) return;
        current[0]=current[0].withCapPercent(next);
        row.setValue(next);
        save(current[0]);
        syncSteppers(current[0],trigger,target,row,false);
    }

    LinearLayout featureCard(LinearLayout body,int topMargin,boolean last){
        LinearLayout card=new LinearLayout(owner);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setMinimumHeight(dp(54));
        card.setPadding(dp(13),0,dp(13),0);
        Expressive.groupSurface(card,true,last);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin=topMargin;
        body.addView(card,params);
        return card;
    }

    void styleSwitch(Switch control,int id){
        control.setId(id);
        control.setTextSize(TypedValue.COMPLEX_UNIT_SP,15);
        control.setSingleLine(true);
        control.setEllipsize(TextUtils.TruncateAt.END);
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

    void save(Protection value){
        if(!ProtectionStore.save(owner,value)){
            Toast.makeText(owner,R.string.choice_failed,Toast.LENGTH_SHORT).show();
            return;
        }
        Earshot.notifyChanged(owner);
        Earshot.audioReconcile(owner.getApplicationContext());
    }

    int dp(int value){
        return Math.round(value*owner.getResources().getDisplayMetrics().density);
    }
}
