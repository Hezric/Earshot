package com.hezric.headphonebadge;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.view.animation.PathInterpolator;
import android.view.animation.OvershootInterpolator;
import com.hezric.sill.R;

final class DeviceArt extends View {
    private static final int N=120;
    private static final int[] BARS={6,15,27,13,21};
    static final float SHIELD_HALF_WIDTH=43f;
    static final float SHIELD_TOP=-50f;
    static final float SHIELD_BOTTOM=53f;
    static final float SHIELD_GLYPH_HALF=35f;
    static final float SHIELD_GLYPH_SHIFT=-2f;
    static final float SHIELD_REST_SCALE=.84f;
    private final android.animation.ArgbEvaluator colors=new android.animation.ArgbEvaluator();
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Outline fill=new Outline(),halo=new Outline();
    private final Path shield=new Path(),shieldShade=new Path();
    private final float[] to=new float[N*2];
    private final PathInterpolator ease=new PathInterpolator(.2f,0,0,1);
    private final OvershootInterpolator spring=new OvershootInterpolator(1.45f);
    private final ValueAnimator loop=ValueAnimator.ofFloat(0,4620);
    private final ValueAnimator change=ValueAnimator.ofFloat(0,1);
    private final ValueAnimator tap=ValueAnimator.ofFloat(0,1);
    private final ValueAnimator shieldChange=ValueAnimator.ofFloat(0,1);
    private final int accent,container,surface,onContainer,variant,onAccent;
    private final RadialGradient glow,shadow;
    private Drawable icon,previous;
    private float fade;
    private int background;
    private int form=-1;
    private float seconds,progress,kick=1,online,startOnline;
    private boolean visible,shieldOn;
    private float shieldT;

    static boolean shieldActive(int activeGuards){
        return activeGuards>0;
    }

    static int iconIndex(int form){
        return form==Contour.OFF?0:form;
    }

    private static void shieldShape(Path path,boolean half){
        if(half){
            path.moveTo(0,-49);
            path.quadTo(2,-49,5,-48);
            path.quadTo(22,-41,36,-39);
            path.quadTo(43,-38,43,-30);
            path.lineTo(43,-8);
            path.quadTo(43,32,5,50);
            path.quadTo(2,52,0,52);
        }else{
            path.moveTo(-5,-48);
            path.quadTo(0,-50,5,-48);
            path.quadTo(22,-41,36,-39);
            path.quadTo(43,-38,43,-30);
            path.lineTo(43,-8);
            path.quadTo(43,32,5,50);
            path.quadTo(0,53,-5,50);
            path.quadTo(-43,32,-43,-8);
            path.lineTo(-43,-30);
            path.quadTo(-43,-38,-36,-39);
            path.quadTo(-22,-41,-5,-48);
        }
        path.close();
    }

    DeviceArt(Context c){
        super(c);
        accent=com.hezric.sill.Expressive.color(c,R.color.sill_primary);
        container=com.hezric.sill.Expressive.color(c,R.color.sill_tonal);
        surface=com.hezric.sill.Expressive.color(c,R.color.sill_surface_container_highest);
        onContainer=com.hezric.sill.Expressive.color(c,R.color.sill_on_tonal);
        variant=com.hezric.sill.Expressive.color(c,R.color.sill_ink_variant);
        onAccent=com.hezric.sill.Expressive.color(c,R.color.sill_on_primary);
        glow=new RadialGradient(0,0,118,container,container&0xffffff,Shader.TileMode.CLAMP);
        shadow=new RadialGradient(0,0,72,accent,accent&0xffffff,Shader.TileMode.CLAMP);
        shieldShape(shield,false);
        shieldShape(shieldShade,true);
        // The 44 s, 70 s and 3 s cycles all end together.
        loop.setDuration(4620000);
        loop.setRepeatCount(ValueAnimator.INFINITE);
        loop.setInterpolator(new LinearInterpolator());
        loop.addUpdateListener(a->{seconds=(float)a.getAnimatedValue(); invalidate();});
        change.setDuration(850);
        change.setInterpolator(new LinearInterpolator());
        change.addUpdateListener(a->blend((float)a.getAnimatedValue()));
        tap.setDuration(560);
        tap.setValues(android.animation.PropertyValuesHolder.ofKeyframe("scale",
                android.animation.Keyframe.ofFloat(0,1),android.animation.Keyframe.ofFloat(.28f,.92f),
                android.animation.Keyframe.ofFloat(.66f,1.045f),android.animation.Keyframe.ofFloat(1,1)));
        tap.setInterpolator(new android.view.animation.DecelerateInterpolator());
        tap.addUpdateListener(a->{kick=(float)a.getAnimatedValue(); invalidate();});
        shieldChange.setDuration(380);
        shieldChange.setInterpolator(new LinearInterpolator());
        shieldChange.addUpdateListener(a->{
            shieldT=(float)a.getAnimatedValue();
            updateIconTint();
            invalidate();
        });
        setOnClickListener(v->{if(motion() && form!=Contour.OFF) tap.start();});
    }

    private boolean motion(){
        return visible && ValueAnimator.areAnimatorsEnabled();
    }

    @Override public void onVisibilityAggregated(boolean shown){
        super.onVisibilityAggregated(shown);
        visible=shown;
        updateMotion();
    }

    @Override protected void onDetachedFromWindow(){
        visible=false;
        updateMotion();
        super.onDetachedFromWindow();
    }

    private void updateMotion(){
        if(!motion()){
            loop.cancel();
            tap.cancel();
            change.cancel();
            shieldChange.cancel();
            shieldT=shieldOn?1f:0f;
            if(icon!=null) blend(1);
            kick=1;
        }else if(form==Contour.OFF){
            loop.cancel();
        }else if(form>=0 && !loop.isStarted()){
            loop.start();
        }
    }

    void setShield(boolean on){
        if(shieldOn==on) return;
        shieldOn=on;
        shieldChange.cancel();
        float target=on?1f:0f;
        if(!motion()){
            shieldT=target;
            updateIconTint();
            invalidate();
            return;
        }
        shieldChange.setFloatValues(shieldT,target);
        shieldChange.start();
    }

    void bind(int next){
        if(next==form){updateMotion();return;}
        boolean animate=form>=0 && motion();
        change.cancel();
        tap.cancel();
        kick=1;
        startOnline=online;
        form=next;
        fill.snapshot();
        halo.snapshot();
        for(int i=0;i<N;i++){
            double t=i*2*Math.PI/N-Math.PI/2;
            double r=Contour.radius(form,t);
            to[i*2]=(float)(r*Math.cos(t));
            to[i*2+1]=(float)(r*Math.sin(t));
        }
        int index=iconIndex(next);
        previous=animate?icon:null;
        icon=getContext().getDrawable(Forms.UI_ICONS[index]).mutate();
        setClickable(next!=Contour.OFF);
        icon.setBounds(-35,-35,35,35);
        updateIconTint();
        setContentDescription(getContext().getString(next==Contour.OFF?
                com.hezric.headphonebadge.R.string.offline:Forms.LABELS[index]));
        if(animate) change.start(); else blend(1);
        updateMotion();
    }

    private void updateIconTint(){
        if(icon==null) return;
        int base=(int)colors.evaluate(online,variant,onContainer);
        float mix=Math.min(1f,shieldT*380f/250f);
        icon.setTint((int)colors.evaluate(mix,base,onAccent));
    }

    private final class Outline {
        final Path path=new Path();
        final float[] points=new float[N*2],from=new float[N*2];

        void snapshot(){
            System.arraycopy(points,0,from,0,points.length);
        }

        void blend(float f){
            for(int i=0;i<points.length;i++) points[i]=from[i]+f*(to[i]-from[i]);
            path.rewind();
            path.moveTo(points[0],points[1]);
            for(int i=0;i<points.length;i+=2){
                int a=(i+points.length-2)%points.length,b=(i+2)%points.length,c=(i+4)%points.length;
                path.cubicTo(points[i]+(points[b]-points[a])/6,points[i+1]+(points[b+1]-points[a+1])/6,
                        points[b]-(points[c]-points[i])/6,points[b+1]-(points[c+1]-points[i+1])/6,
                        points[b],points[b+1]);
            }
            path.close();
        }
    }

    private void blend(float f){
        float ms=f*850;
        fade=Math.min(1,ms/220);
        if(fade==1) previous=null;
        progress=spring.getInterpolation(Math.min(1,ms/320));
        online=startOnline+((form==Contour.OFF?0:1)-startOnline)*Math.min(1,ms/300);
        background=(int)colors.evaluate(online,surface,container);
        updateIconTint();
        fill.blend(ease.getInterpolation(Math.min(1,ms/650)));
        halo.blend(ease.getInterpolation(f));
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas){
        if(icon==null || getWidth()==0 || getHeight()==0) return;
        float unit=Math.min(getHeight()/240f,getWidth()/310f);
        canvas.translate(getWidth()/2f,getHeight()/2f);
        canvas.scale(unit,unit);
        paint.setShader(glow);
        paint.setAlpha((int)(online*110));
        canvas.drawCircle(0,0,118,paint);
        canvas.save();
        canvas.translate(0,110);
        canvas.scale(1,.17f);
        paint.setShader(shadow);
        paint.setAlpha((int)(online*28));
        canvas.drawCircle(0,0,72,paint);
        canvas.restore();
        paint.setShader(null);
        paint.setColor(accent);
        paint.setAlpha((int)(51+online*76));
        float edge=getWidth()*.455f/unit;
        for(int j=0;j<BARS.length;j++){
            float h=BARS[j]*(float)(1-.3*online*(1-Math.cos((seconds+j*.42)*Math.PI/1.5)))/2;
            float x=edge-j*7;
            canvas.drawRoundRect(x-1.5f,-h,x+1.5f,h,2,2,paint);
            canvas.drawRoundRect(-x-1.5f,-h,-x+1.5f,h,2,2,paint);
        }
        canvas.save();
        canvas.rotate(-360*seconds/70);
        canvas.scale(98.9f,98.9f);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.2f/98.9f);
        paint.setAlpha((int)(36+online*51));
        canvas.drawPath(halo.path,paint);
        canvas.restore();
        canvas.scale(kick,kick);
        canvas.save();
        canvas.rotate(360*seconds/44);
        canvas.scale(86,86);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(background);
        canvas.drawPath(fill.path,paint);
        canvas.restore();
        float shieldOpacity=Math.min(1f,shieldT*380f/250f);
        float shieldEase=ease.getInterpolation(shieldT);
        if(shieldOpacity>0f){
            float shieldScale=SHIELD_REST_SCALE+(1f-SHIELD_REST_SCALE)*shieldEase;
            canvas.save();
            canvas.scale(shieldScale,shieldScale);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(null);
            paint.setColor(accent);
            paint.setAlpha(Math.round(255f*shieldOpacity));
            canvas.drawPath(shield,paint);
            paint.setColor(onContainer);
            paint.setAlpha(Math.round(255f*.19f*shieldOpacity));
            canvas.drawPath(shieldShade,paint);
            canvas.restore();
        }
        canvas.save();
        canvas.translate(0,SHIELD_GLYPH_SHIFT*shieldEase);
        if(previous!=null){
            canvas.save();
            canvas.scale(1-.14f*fade,1-.14f*fade);
            previous.setAlpha(Math.round(255*(1-fade)));
            previous.draw(canvas);
            canvas.restore();
        }
        icon.setAlpha(Math.round(255*fade));
        float pop=.8f+.2f*progress;
        canvas.scale(pop,pop);
        icon.draw(canvas);
        canvas.restore();
    }
}
