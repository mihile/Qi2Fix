package kr.mihile.qiauto;

import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;

/** Dual-handle 1..12s slider: left handle = scan start, right handle = pause duration. */
final class SecondsBar extends View {
    interface OnChangeListener {
        void onChange(int startSec, int delaySec, boolean fromUser);
    }

    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path tip=new Path();
    private final float dp;
    private final boolean night;
    private final int blue, blueMuted, orange, teal, trackBg, thumbFill, muted, rangeInk;
    private final String minLabel, maxLabel, foundLabel, defaultLabel;
    private final String[] labels=new String[13];

    private int startSec=8, delaySec=10, found=0, testingStep=0;
    private int dragging=0; // 0=none, 1=left(start), 2=right(delay), 3=pending overlap disambiguation
    private float downX;
    private OnChangeListener listener;

    SecondsBar(Context c, boolean nightMode){
        super(c);
        night=nightMode;
        dp=getResources().getDisplayMetrics().density;
        blue=night?0xff84b4ff:0xff1a5ed6;
        blueMuted=night?0xff36517a:0xffa9c4f2;
        orange=night?0xffffad60:0xffc45508;
        teal=night?0xff4ce3b0:0xff008562;
        trackBg=night?0xff3b3f4a:0xffd4d9e2;
        thumbFill=night?0xff121317:Color.WHITE;
        muted=night?0xff9ba3b2:0xff5c6575;
        rangeInk=night?0xff767f90:0xff7e8796;
        minLabel=c.getString(R.string.bar_min);
        maxLabel=c.getString(R.string.bar_max);
        foundLabel=c.getString(R.string.legend_found_short);
        defaultLabel=c.getString(R.string.legend_default_short);
        p.setStrokeCap(Paint.Cap.ROUND);
        setLayoutDirection(LAYOUT_DIRECTION_LTR);
        for(int i=1;i<=12;i++)labels[i]=String.valueOf(i);
    }

    int blueColor(){return blue;}
    int orangeColor(){return orange;}
    int tealColor(){return teal;}
    int getStartSec(){return startSec;}
    int getDelaySec(){return delaySec;}

    void setOnChangeListener(OnChangeListener l){listener=l;}

    void setValues(int start, int delay){
        int d=clamp(delay);
        int s=Math.min(clamp(start), d);
        if(s!=startSec || d!=delaySec){
            startSec=s;
            delaySec=d;
            updateDescription();
            invalidate();
        }
    }

    void setFound(int n){
        found=n;
        updateDescription();
        invalidate();
    }

    void setTestingStep(int step){
        if(testingStep!=step){
            testingStep=step;
            invalidate();
        }
    }

    private static int clamp(int v){return Math.max(1, Math.min(12, v));}

    private void updateDescription(){
        setContentDescription(found>0
            ?getContext().getString(R.string.bar_cd_range_found, startSec, delaySec, found)
            :getContext().getString(R.string.bar_cd_range, startSec, delaySec));
    }

    @Override protected void onMeasure(int ws, int hs){
        int w=MeasureSpec.getSize(ws);
        int h=Math.round(92*dp);
        setMeasuredDimension(w, resolveSize(h, hs));
    }

    private float leftPad(){return 20f;}
    private float rightPad(){return 20f;}
    private float trackY(){return 49f;}

    private float valueToX(int v, float widthDp){
        float left=leftPad();
        float unit=(widthDp-left-rightPad())/11f;
        return left+(v-1)*unit;
    }

    private int xToValue(float xPx){
        float widthDp=getWidth()/dp;
        float left=leftPad();
        float unit=(widthDp-left-rightPad())/11f;
        if(unit<=0)return 1;
        float xDp=xPx/dp;
        return clamp(Math.round((xDp-left)/unit)+1);
    }

    @Override public boolean onTouchEvent(MotionEvent e){
        if(!isEnabled())return false;
        int action=e.getActionMasked();
        float widthDp=getWidth()/dp;
        float xDp=e.getX()/dp;
        float yDp=e.getY()/dp;

        if(action==MotionEvent.ACTION_DOWN){
            if(yDp<trackY()-24f || yDp>trackY()+24f)return false;
            getParent().requestDisallowInterceptTouchEvent(true);
            downX=xDp;
            float sx=valueToX(startSec, widthDp);
            float dx=valueToX(delaySec, widthDp);
            if(startSec==delaySec){
                if(Math.abs(xDp-sx)<=14f){
                    dragging=3; // decide by drag direction
                }else{
                    dragging=xDp<sx?1:2;
                    applyDrag(e.getX());
                }
            }else{
                float distS=Math.abs(xDp-sx);
                float distD=Math.abs(xDp-dx);
                dragging=distS<=distD?1:2;
                applyDrag(e.getX());
            }
            invalidate();
            return true;
        }else if(action==MotionEvent.ACTION_MOVE){
            if(dragging==3){
                float delta=xDp-downX;
                if(Math.abs(delta)>=4f){
                    dragging=delta<0?1:2;
                }else return true;
            }
            if(dragging==1 || dragging==2){
                applyDrag(e.getX());
                return true;
            }
        }else if(action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL){
            if(dragging!=0){
                dragging=0;
                getParent().requestDisallowInterceptTouchEvent(false);
                invalidate();
                return true;
            }
        }
        return super.onTouchEvent(e);
    }

    private void applyDrag(float xPx){
        int v=xToValue(xPx);
        int nextS=startSec, nextD=delaySec;
        if(dragging==1){
            nextS=Math.min(v, delaySec);
        }else if(dragging==2){
            nextD=v;
            if(nextS>nextD)nextS=nextD;
        }
        if(nextS!=startSec || nextD!=delaySec){
            startSec=nextS;
            delaySec=nextD;
            updateDescription();
            invalidate();
            if(listener!=null)listener.onChange(startSec, delaySec, true);
        }
    }

    private void drawBadge(Canvas c, String text, int color, float x, float y, float halfW, boolean filled){
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        p.setAlpha(filled?225:38);
        c.drawRoundRect(x-halfW, y-11.5f, x+halfW, y+11.5f, 8f, 8f, p);
        tip.rewind();
        tip.moveTo(x-3.8f, y+11.5f);
        tip.lineTo(x, y+15.5f);
        tip.lineTo(x+3.8f, y+11.5f);
        tip.close();
        c.drawPath(tip, p);

        p.setColor(filled?(night?0xff0c1118:Color.WHITE):color);
        p.setAlpha(255);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        c.drawText(text, x, y-(p.ascent()+p.descent())*0.5f, p);
    }

    private float drawLegendItem(Canvas c, float x, float y, int dotColor, String text){
        p.setStyle(Paint.Style.FILL);
        p.setColor(dotColor);
        p.setAlpha(255);
        c.drawCircle(x+3.3f, y, 3.2f, p);
        p.setColor(muted);
        p.setTextAlign(Paint.Align.LEFT);
        c.drawText(text, x+10.5f, y-(p.ascent()+p.descent())*0.5f, p);
        return x+10.5f+p.measureText(text);
    }

    @Override protected void onDraw(Canvas c){
        c.save();
        c.scale(dp, dp);

        float w=getWidth()/dp;
        float left=leftPad(), right=rightPad();
        float unit=(w-left-right)/11f;
        float y=trackY();
        float x1=left, x12=w-right;
        float sx=left+(startSec-1)*unit;
        float dx=left+(delaySec-1)*unit;
        float baseX=left+9f*unit;
        float hitX=left+(found-1)*unit;
        float alphaMul=isEnabled()?1f:0.45f;

        // 1. Base track (1..12)
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(4.5f);
        p.setColor(trackBg);
        p.setAlpha((int)(255*alphaMul));
        c.drawLine(x1, y, x12, y, p);

        // 2. Muted blue fill from 1 to startSec
        if(startSec>1){
            p.setColor(blueMuted);
            p.setAlpha((int)(210*alphaMul));
            c.drawLine(x1, y, sx, y, p);
        }

        // 3. Soft teal scan-range highlight from startSec to 12
        p.setColor(teal);
        p.setAlpha((int)((night?110:95)*alphaMul));
        c.drawLine(sx, y, x12, y, p);

        // 4. Primary blue segment from startSec to delaySec
        if(delaySec>startSec){
            p.setColor(blue);
            p.setAlpha((int)(245*alphaMul));
            c.drawLine(sx, y, dx, y, p);
        }

        // 5. Subtle track anchor dots for default (10) and found
        p.setStyle(Paint.Style.FILL);
        p.setColor(blue);
        p.setAlpha((int)(140*alphaMul));
        c.drawCircle(baseX, y, 2.2f, p);
        if(found>0 && found!=10){
            p.setColor(orange);
            p.setAlpha((int)(155*alphaMul));
            c.drawCircle(hitX, y, 2.2f, p);
        }

        // 6. Pointer badges above track (10 default, found, plus active drag tooltip)
        float badgeY=y-25f;
        float halfW=(found>0 && Math.abs(found-10)==1)?Math.min(14.5f, unit*0.44f):15f;
        p.setTextSize(Math.min(14f, halfW*1.12f));
        if(dragging==1){
            drawBadge(c, labels[startSec]+"~", teal, sx, badgeY, 17f, true);
        }else if(dragging==2){
            drawBadge(c, labels[delaySec], blue, dx, badgeY, 15.5f, true);
        }else{
            drawBadge(c, labels[10], blue, baseX, badgeY, halfW, false);
            if(found==10){
                p.setColor(orange);
                p.setAlpha(255);
                c.drawCircle(baseX+halfW-2.5f, badgeY-9f, 3.3f, p);
            }else if(found>0){
                drawBadge(c, labels[found], orange, hitX, badgeY, halfW, false);
            }
        }

        // 7. Handles (or active testing step indicator while scanning)
        if(testingStep>0){
            float tx=left+(clamp(testingStep)-1)*unit;
            p.setStyle(Paint.Style.FILL);
            p.setColor(orange);
            p.setAlpha(45);
            c.drawCircle(tx, y, 16f, p);
            p.setColor(thumbFill);
            p.setAlpha(255);
            c.drawCircle(tx, y, 9.5f, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(3f);
            p.setColor(orange);
            c.drawCircle(tx, y, 9.5f, p);
        }else if(startSec==delaySec){
            if(dragging==1 || dragging==2){
                p.setStyle(Paint.Style.FILL);
                p.setColor(dragging==1?teal:blue);
                p.setAlpha(42);
                c.drawCircle(dx, y, 18f, p);
            }
            p.setStyle(Paint.Style.FILL);
            p.setColor(thumbFill);
            p.setAlpha(255);
            c.drawCircle(dx, y, 11f, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.8f);
            p.setColor(blue);
            p.setAlpha((int)(255*alphaMul));
            c.drawCircle(dx, y, 11f, p);
            p.setStrokeWidth(2.2f);
            p.setColor(teal);
            p.setAlpha((int)(255*alphaMul));
            c.drawCircle(dx, y, 6.2f, p);
        }else{
            // Left handle: scan start (teal)
            float sr=dragging==1?10.5f:8.8f;
            if(dragging==1){
                p.setStyle(Paint.Style.FILL);
                p.setColor(teal);
                p.setAlpha(42);
                c.drawCircle(sx, y, 17f, p);
            }
            p.setStyle(Paint.Style.FILL);
            p.setColor(thumbFill);
            p.setAlpha(255);
            c.drawCircle(sx, y, sr, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.6f);
            p.setColor(teal);
            p.setAlpha((int)(255*alphaMul));
            c.drawCircle(sx, y, sr, p);
            p.setStyle(Paint.Style.FILL);
            c.drawCircle(sx, y, 2.4f, p);

            // Right handle: pause duration (blue)
            float dr=dragging==2?11.5f:9.8f;
            if(dragging==2){
                p.setStyle(Paint.Style.FILL);
                p.setColor(blue);
                p.setAlpha(42);
                c.drawCircle(dx, y, 18f, p);
            }
            p.setStyle(Paint.Style.FILL);
            p.setColor(thumbFill);
            p.setAlpha(255);
            c.drawCircle(dx, y, dr, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(3f);
            p.setColor(blue);
            p.setAlpha((int)(255*alphaMul));
            c.drawCircle(dx, y, dr, p);
        }

        // 8. Bottom row: 1초 ... centered legend ... 12초
        float bottomY=y+26f;
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(Typeface.DEFAULT);
        p.setTextSize(11.5f);
        p.setColor(rangeInk);
        p.setAlpha(255);
        float baseline=bottomY-(p.ascent()+p.descent())*0.5f;
        p.setTextAlign(Paint.Align.LEFT);
        c.drawText(minLabel, left-2f, baseline, p);
        p.setTextAlign(Paint.Align.RIGHT);
        c.drawText(maxLabel, w-right+2f, baseline, p);

        // Centered compact legend: Start Xs · Found · Default
        p.setTextSize(11.8f);
        String startText=getContext().getString(R.string.legend_start, startSec);
        float gap=11f;
        float wStart=10.5f+p.measureText(startText);
        float wDef=10.5f+p.measureText(defaultLabel);
        if(found>0){
            float wFound=10.5f+p.measureText(foundLabel);
            float total=wStart+gap+wFound+gap+wDef;
            float cx=(w-total)*0.5f;
            cx=drawLegendItem(c, cx, bottomY, teal, startText)+gap;
            cx=drawLegendItem(c, cx, bottomY, orange, foundLabel)+gap;
            drawLegendItem(c, cx, bottomY, blue, defaultLabel);
        }else{
            float total=wStart+gap+wDef;
            float cx=(w-total)*0.5f;
            cx=drawLegendItem(c, cx, bottomY, teal, startText)+gap;
            drawLegendItem(c, cx, bottomY, blue, defaultLabel);
        }

        c.restore();
    }
}
