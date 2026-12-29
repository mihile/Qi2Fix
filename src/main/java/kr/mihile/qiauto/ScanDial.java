package kr.mihile.qiauto;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;

/** Always-visible Qi2 magnetic coil hero illustration reacting to live charging and scan state. */
final class ScanDial extends View {
    static final int OFF=0, IDLE=1, DETECT=2, PAUSE=3, FAST=4, MUTED=5;
    private static final long FRAME_MS=33L; // ~30 fps: smooth ambient glow with ~75% less CPU/GPU draw vs 120 Hz

    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path bolt=new Path();
    private final Matrix sweepMatrix=new Matrix();
    private final RectF ring=new RectF(-52,-52,52,52);
    private final float[] ticks=new float[21*4];
    private final boolean dark;
    private final float dp;

    // Palette order: OFF, IDLE, DETECT, PAUSE, FAST, MUTED
    private final int[] night={0xff6d7585, 0xff78adff, 0xff67d2ff, 0xffffb164, 0xff4ce3b0, 0xffd7a86e};
    private final int[] day  ={0xff838c9c, 0xff2260d8, 0xff0d78d6, 0xffc6570c, 0xff008562, 0xff9b692e};
    private final int[] nightHi={0xff96a0b3, 0xffc8e0ff, 0xffcbf2ff, 0xffffdfba, 0xffb8ffe5, 0xfff3d4ab};
    private final int[] dayHi  ={0xffb1b8c6, 0xff72a7ff, 0xff6ac8ff, 0xfff69d5c, 0xff5fdcb5, 0xffd5a971};

    private final Shader[] glow=new Shader[6];
    private final SweepGradient[] sheen=new SweepGradient[6];
    private final Typeface brandFace=Typeface.create("sans-serif-medium", Typeface.BOLD);

    private final Runnable nextFrame=this::invalidate;

    private int state=IDLE;
    private boolean countdown, active=true;
    private long startMs, durationMs, origin;

    ScanDial(Context c, boolean nightMode){
        super(c);
        dark=nightMode;
        dp=getResources().getDisplayMetrics().density;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        int[] base=dark?night:day;
        int[] hi=dark?nightHi:dayHi;
        for(int i=0;i<6;i++){
            int col=base[i];
            glow[i]=new RadialGradient(0,0,86,
                new int[]{withAlpha(col,dark?76:40), withAlpha(col,dark?24:12), col&0xffffff},
                new float[]{0f, 0.56f, 1f}, Shader.TileMode.CLAMP);
            sheen[i]=new SweepGradient(0,0,
                new int[]{col, hi[i], col, col},
                new float[]{0f, 0.14f, 0.30f, 1f});
        }
        int idx=0;
        for(int i=0;i<24;i++){
            if(i>=5 && i<=7)continue;
            double a=Math.toRadians(i*15);
            float cos=(float)Math.cos(a), sin=(float)Math.sin(a);
            ticks[idx++]=cos*61f; ticks[idx++]=sin*61f;
            ticks[idx++]=cos*63.5f; ticks[idx++]=sin*63.5f;
        }
        bolt.moveTo(3,-13);bolt.lineTo(-9,1);bolt.quadTo(-10,3,-8,3);bolt.lineTo(-2,3);
        bolt.lineTo(-4,12);bolt.quadTo(-4,14,-2,12);bolt.lineTo(9,-2);
        bolt.quadTo(10,-4,8,-4);bolt.lineTo(2,-4);bolt.lineTo(5,-12);
        bolt.quadTo(5,-14,3,-13);bolt.close();
        p.setStrokeCap(Paint.Cap.ROUND);
    }

    private static int withAlpha(int color, int a){
        return (color & 0x00ffffff) | (Math.max(0,Math.min(255,a)) << 24);
    }

    void setActive(boolean running){
        active=running;
        removeCallbacks(nextFrame);
        if(running)invalidate();
    }

    void setVisualState(int newState, boolean isCountdown, long clockStart, long totalDurationMs){
        state=newState;
        countdown=isCountdown && totalDurationMs>0;
        startMs=clockStart;
        durationMs=Math.max(1L, totalDurationMs);
        removeCallbacks(nextFrame);
        invalidate();
    }

    @Override protected void onWindowVisibilityChanged(int visibility){
        super.onWindowVisibilityChanged(visibility);
        removeCallbacks(nextFrame);
        if(visibility==VISIBLE && active && state!=OFF)invalidate();
    }

    @Override protected void onDetachedFromWindow(){
        removeCallbacks(nextFrame);
        super.onDetachedFromWindow();
    }

    private void fill(int color){p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(color);}
    private void stroke(int color,float width){p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setColor(color);p.setStrokeWidth(width);}

    @Override protected void onDraw(Canvas c){
        if(!isShown())return;
        long now=SystemClock.elapsedRealtime();
        if(origin==0)origin=now;
        boolean animate=active && ValueAnimator.areAnimatorsEnabled();
        int col=(dark?night:day)[state];
        long period=state==FAST?1700L:(state==DETECT?1900L:2800L);
        float phase=animate?((now-origin)%period)/(float)period:0.25f;
        float pulse=(float)(0.5-0.5*Math.cos(phase*2*Math.PI));
        float sheenDeg=animate?((now-origin)%3400L)/3400f*360f:30f;

        float w=getWidth()/dp;
        float h=getHeight()/dp;
        float cx=w*0.5f, cy=h*0.5f;

        c.save();
        c.scale(dp,dp);
        c.translate(cx,cy);

        // 1. Soft ambient radial halo
        p.setStyle(Paint.Style.FILL);
        p.setShader(glow[state]);
        int haloAlpha=state==OFF?105:(state==FAST?(int)(210+45*pulse):(int)(165+55*pulse));
        p.setAlpha(haloAlpha);
        c.drawCircle(0,0,86,p);
        p.setShader(null);

        // 2. Smooth expanding Qi2 field ripples (calmly paused when OFF or receiver paused)
        if(state!=OFF && state!=PAUSE){
            int count=state==FAST?3:2;
            float baseAlpha=state==FAST?112:(state==DETECT?96:(state==MUTED?52:68));
            for(int i=0;i<count;i++){
                float f=(phase + i/(float)count)%1f;
                float ease=1f-(1f-f)*(1f-f);
                stroke(col, 1.55f - 1.05f*ease);
                p.setAlpha((int)(baseAlpha * Math.sin(Math.PI*f) * (1f-f)));
                c.drawCircle(0,0,54f + 31f*ease,p);
            }
        }

        // 3. Subtle Qi2 magnetic alignment guide ticks around the coil
        stroke(col, 1.2f);
        p.setAlpha(state==OFF?28:(int)(38 + 20*pulse));
        c.drawLines(ticks, p);

        // 4. Inner dial glass disc
        fill(col);
        p.setAlpha(dark?(state==OFF?10:18):(state==OFF?8:14));
        c.drawCircle(0,0,43,p);
        stroke(col, 1.0f);
        p.setAlpha(state==OFF?34:64);
        c.drawCircle(0,0,43,p);

        // 5. Main Qi2 dual-arc coil ring (drains cleanly during countdown, soft sheen otherwise)
        float span=1f;
        if(countdown){
            long left=startMs + durationMs - now;
            span=Math.max(0f, Math.min(1f, left/(float)durationMs));
        }
        for(int side=-1;side<=1;side+=2){
            float from=90+side*18;
            stroke(col, 5.4f);
            p.setAlpha(state==OFF?34:46);
            c.drawArc(ring, from, side*162f, false, p);

            if(span>0f){
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(5.4f);
                if(!countdown && state!=OFF){
                    sweepMatrix.setRotate(sheenDeg);
                    sheen[state].setLocalMatrix(sweepMatrix);
                    p.setShader(sheen[state]);
                    p.setAlpha(state==FAST?255:(int)(210+45*pulse));
                }else{
                    p.setShader(null);
                    p.setColor(col);
                    p.setAlpha(state==OFF?125:255);
                }
                c.drawArc(ring, from, side*162f*span, false, p);
                p.setShader(null);
            }
        }

        // 6. Center "Qi2" mark and bottom lightning icon
        fill(col);
        p.setAlpha(state==OFF?175:255);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(31);
        p.setTypeface(brandFace);
        c.drawText("Qi2", 0, 10.5f, p);

        c.save();
        c.translate(0, 52);
        c.scale(0.80f, 0.80f);
        p.setAlpha(state==OFF?140:(state==FAST?255:(int)(195+60*pulse)));
        c.drawPath(bolt, p);
        c.restore();

        c.restore();

        if(animate && getWindowVisibility()==VISIBLE && state!=OFF){
            removeCallbacks(nextFrame);
            postDelayed(nextFrame, FRAME_MS);
        }
    }
}
