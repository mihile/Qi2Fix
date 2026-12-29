package kr.mihile.qiauto;

import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.widget.SeekBar;

/** Native 1..12s slider with fixed marker badges above and clean range + legend below. */
final class SecondsBar extends SeekBar {
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path tip=new Path();
    private final float dp;
    private final int blue, orange, muted, rangeInk;
    private final String minLabel, maxLabel, foundLabel, defaultLabel, default10Label;
    private int found;
    private final String[] labels=new String[13];

    SecondsBar(Context c, boolean night){
        super(c);
        dp=getResources().getDisplayMetrics().density;
        blue=night?0xff84b4ff:0xff1a5ed6;
        orange=night?0xffffad60:0xffc45508;
        muted=night?0xff9ba3b2:0xff5c6575;
        rangeInk=night?0xff767f90:0xff7e8796;
        minLabel=c.getString(R.string.bar_min);
        maxLabel=c.getString(R.string.bar_max);
        foundLabel=c.getString(R.string.legend_found);
        defaultLabel=c.getString(R.string.legend_default);
        default10Label=c.getString(R.string.legend_default_10);
        setMin(1);
        setMax(12);
        setLayoutDirection(LAYOUT_DIRECTION_LTR);
        setPadding(Math.round(18*dp), Math.round(38*dp), Math.round(18*dp), Math.round(28*dp));
        p.setStrokeCap(Paint.Cap.ROUND);
        for(int i=1;i<=12;i++)labels[i]=String.valueOf(i);
    }

    int blueColor(){return blue;}
    int orangeColor(){return orange;}

    void setFound(int n){
        found=n;
        setContentDescription(n>0
            ?getContext().getString(R.string.bar_cd_with_found, n)
            :getContext().getString(R.string.bar_cd_base));
        invalidate();
    }

    @Override public boolean onTouchEvent(MotionEvent event){
        if(event.getActionMasked()==MotionEvent.ACTION_DOWN &&
            (event.getY()<getPaddingTop()-6*dp || event.getY()>getHeight()-getPaddingBottom()+6*dp)){
            return false;
        }
        return super.onTouchEvent(event);
    }

    @Override protected synchronized void onMeasure(int ws, int hs){
        int h=Math.round((38+32+28)*dp);
        super.onMeasure(ws, MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
    }

    private void drawBadge(Canvas c, int n, int color, float x, float y, float halfW){
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        p.setAlpha(38);
        c.drawRoundRect(x-halfW, y-11.5f, x+halfW, y+11.5f, 8f, 8f, p);
        tip.rewind();
        tip.moveTo(x-3.8f, y+11.5f);
        tip.lineTo(x, y+15.5f);
        tip.lineTo(x+3.8f, y+11.5f);
        tip.close();
        c.drawPath(tip, p);

        p.setColor(color);
        p.setAlpha(255);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        c.drawText(labels[n], x, y-(p.ascent()+p.descent())*0.5f, p);
    }

    private float drawLegendItem(Canvas c, float x, float y, int dotColor, String text){
        p.setStyle(Paint.Style.FILL);
        p.setColor(dotColor);
        c.drawCircle(x+3.5f, y, 3.3f, p);
        p.setColor(muted);
        p.setTextAlign(Paint.Align.LEFT);
        c.drawText(text, x+11f, y-(p.ascent()+p.descent())*0.5f, p);
        return x+11f+p.measureText(text);
    }

    @Override protected synchronized void onDraw(Canvas c){
        super.onDraw(c);
        c.save();
        c.scale(dp,dp);

        float w=getWidth()/dp;
        float left=getPaddingLeft()/dp;
        float right=getPaddingRight()/dp;
        float unit=(w-left-right)/11f;
        float trackY=(getHeight()+getPaddingTop()-getPaddingBottom())/(2f*dp);

        float baseX=left+9f*unit;
        float hitX=left+(found-1)*unit;
        float badgeY=trackY-24f;

        // Subtle tick anchor marks on the track for default (10) and found
        p.setStyle(Paint.Style.FILL);
        p.setColor(blue);
        p.setAlpha(120);
        c.drawCircle(baseX, trackY, 2.2f, p);
        if(found>0 && found!=10){
            p.setColor(orange);
            p.setAlpha(135);
            c.drawCircle(hitX, trackY, 2.2f, p);
        }

        // Pointer pills above track
        float halfW=(found>0 && Math.abs(found-10)==1)?Math.min(14.5f, unit*0.44f):15f;
        p.setTextSize(Math.min(14f, halfW*1.12f));
        drawBadge(c, 10, blue, baseX, badgeY, halfW);
        if(found==10){
            p.setColor(orange);
            p.setAlpha(255);
            c.drawCircle(baseX+halfW-2.5f, badgeY-9f, 3.3f, p);
        }else if(found>0){
            drawBadge(c, found, orange, hitX, badgeY, halfW);
        }

        // Bottom row: 1초 ... centered legend ... 12초
        float bottomY=trackY+24f;
        p.setTypeface(Typeface.DEFAULT);
        p.setTextSize(11.5f);
        p.setColor(rangeInk);
        float textBaseline=bottomY-(p.ascent()+p.descent())*0.5f;
        p.setTextAlign(Paint.Align.LEFT);
        c.drawText(minLabel, left-2f, textBaseline, p);
        p.setTextAlign(Paint.Align.RIGHT);
        c.drawText(maxLabel, w-right+2f, textBaseline, p);

        // Centered legend in the spacious middle between min and max
        p.setTextSize(12f);
        if(found>0){
            float gap=14f;
            float totalW=(11f+p.measureText(foundLabel)) + gap + (11f+p.measureText(defaultLabel));
            float startX=(w-totalW)*0.5f;
            float after=drawLegendItem(c, startX, bottomY, orange, foundLabel);
            drawLegendItem(c, after+gap, bottomY, blue, defaultLabel);
        }else{
            float totalW=11f+p.measureText(default10Label);
            drawLegendItem(c, (w-totalW)*0.5f, bottomY, blue, default10Label);
        }

        c.restore();
    }
}
