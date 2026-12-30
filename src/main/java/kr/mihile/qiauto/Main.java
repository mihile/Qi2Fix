package kr.mihile.qiauto;

import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.*;
import android.provider.Settings;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.view.*;
import android.widget.*;
import rikka.shizuku.Shizuku;

public class Main extends Activity {
    Switch toggle;
    SecondsBar delay;
    Button scan8, scan1, scanStop;
    LinearLayout scanIdleRow;
    ScanDial dial;
    TextView heroStatus, heroSub, delayValue, delayHint;

    boolean dark;
    boolean resumeEnable, openedManager, resumed;
    int plugged, online=-1, batteryStatus;
    Boolean lastToggleOn;

    final Handler ui=new Handler(Looper.getMainLooper());

    final Runnable tick=new Runnable(){
        public void run(){
            if(!resumed)return;
            renderStatus();
            SharedPreferences p=Monitor.prefs(Main.this);
            Monitor m=Monitor.current;
            boolean needTick=p.getBoolean("scan",false) || (m!=null && (m.waiting || m.cycling));
            if(needTick)ui.postDelayed(this,250);
        }
    };

    final SharedPreferences.OnSharedPreferenceChangeListener changed=(p,k)->ui.post(this::refresh);

    final BroadcastReceiver batteryReceiver=new BroadcastReceiver(){
        public void onReceive(Context c, Intent i){
            readBattery(i);
            renderStatus();
        }
    };

    final Runnable checkManager=()->{
        if(!resumed || (!resumeEnable && !Monitor.enabled(this)))return;
        if(Shizuku.pingBinder()){
            if(resumeEnable || Monitor.allowed()){
                resumeEnable=false;
                enableMonitor();
            }
        }else if(!openedManager){
            Intent launch=getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api");
            if(launch==null){
                resumeEnable=false;
                Toast.makeText(this,R.string.toast_install_shizuku,Toast.LENGTH_LONG).show();
                return;
            }
            openedManager=true;
            try{startActivity(launch);}
            catch(ActivityNotFoundException|SecurityException e){
                resumeEnable=false;
                Toast.makeText(this,R.string.toast_open_shizuku_fail,Toast.LENGTH_LONG).show();
            }
        }
    };

    final Shizuku.OnBinderReceivedListener connected=()->ui.post(()->{
        if(resumed){
            if(resumeEnable)checkManager.run();
            refresh();
        }
    });

    final Shizuku.OnRequestPermissionResultListener permission=(code,result)->{
        if(code==12 && result==0 && !toggle.isChecked())toggle.performClick();
    };

    void readBattery(Intent i){
        if(i==null)return;
        plugged=i.getIntExtra("plugged",0);
        online=i.getIntExtra("online",-1);
        batteryStatus=i.getIntExtra("status",0);
    }

    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}

    TextView text(int size, int color){
        TextView t=new TextView(this);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    void enableMonitor(){
        if(!Monitor.allowed()){Shizuku.requestPermission(12);return;}
        Monitor.prefs(this).edit().putBoolean("on",true).commit();
        startForegroundService(new Intent(this,Monitor.class));
        refresh();
    }

    void addHero(LinearLayout page){
        LinearLayout hero=new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        hero.setPadding(dp(8),dp(24),dp(8),dp(20));

        dial=new ScanDial(this, dark);
        LinearLayout.LayoutParams dlp=new LinearLayout.LayoutParams(-1, dp(186));
        hero.addView(dial, dlp);

        heroStatus=text(18, dark?0xfff5f6fa:0xff15171c);
        heroStatus.setTypeface(Typeface.DEFAULT_BOLD);
        heroStatus.setGravity(Gravity.CENTER);
        heroStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        LinearLayout.LayoutParams slp=new LinearLayout.LayoutParams(-1, -2);
        slp.topMargin=dp(2);
        hero.addView(heroStatus, slp);

        heroSub=text(13, dark?0xff9ba3b2:0xff5c6575);
        heroSub.setGravity(Gravity.CENTER);
        heroSub.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams subLp=new LinearLayout.LayoutParams(-1, -2);
        subLp.topMargin=dp(5);
        hero.addView(heroSub, subLp);

        page.addView(hero, new LinearLayout.LayoutParams(-1, -2));
    }

    void addDelay(LinearLayout page){
        LinearLayout card=new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(22),dp(20),dp(22),dp(18));
        GradientDrawable bg=new GradientDrawable();
        bg.setCornerRadius(dp(26));
        bg.setColor(dark?0xff1a1a1e:Color.WHITE);
        card.setBackground(bg);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=dp(14);
        page.addView(card,lp);

        LinearLayout header=new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        card.addView(header, new LinearLayout.LayoutParams(-1,-2));

        TextView label=text(17, dark?0xfff5f6fa:0xff15171c);
        label.setText(R.string.delay_title);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));

        delayValue=text(17, dark?0xff84b4ff:0xff1a5ed6);
        delayValue.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(delayValue, new LinearLayout.LayoutParams(-2, -2));

        delayHint=text(13, dark?0xff9ba3b2:0xff5c6575);
        delayHint.setLineSpacing(dp(2), 1f);
        delayHint.setText(R.string.delay_hint_idle);
        LinearLayout.LayoutParams hlp=new LinearLayout.LayoutParams(-1,-2);
        hlp.topMargin=dp(5);
        card.addView(delayHint, hlp);

        delay=new SecondsBar(this, dark);
        delay.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar bar, int n, boolean user){
                if(user){
                    Monitor.prefs(Main.this).edit().putInt("seconds",n).remove("result").apply();
                }
                updateDelayReadout(n, Monitor.prefs(Main.this));
            }
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){}
        });
        LinearLayout.LayoutParams barLp=new LinearLayout.LayoutParams(-1,-2);
        barLp.topMargin=dp(8);
        card.addView(delay, barLp);

        scanIdleRow=new LinearLayout(this);
        scanIdleRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowLp=new LinearLayout.LayoutParams(-1, dp(48));
        rowLp.topMargin=dp(10);
        card.addView(scanIdleRow, rowLp);

        scan8=pillButton(R.string.btn_scan_from_8,
            dark?0xff1e3252:0xffe5eeff, dark?0xff90bdff:0xff1a5ed6, 0x224589ff);
        LinearLayout.LayoutParams b8Lp=new LinearLayout.LayoutParams(0, -1, 1f);
        b8Lp.rightMargin=dp(5);
        scanIdleRow.addView(scan8, b8Lp);

        scan1=pillButton(R.string.btn_scan_from_1,
            dark?0xff26272c:0xffeff1f5, dark?0xffd0d6e2:0xff3d4554, 0x1a8899aa);
        LinearLayout.LayoutParams b1Lp=new LinearLayout.LayoutParams(0, -1, 1f);
        b1Lp.leftMargin=dp(5);
        scanIdleRow.addView(scan1, b1Lp);

        scanStop=pillButton(R.string.btn_scan_stop,
            dark?0xff3b1e24:0xfffde8eb, dark?0xffff8c97:0xffc62839, 0x26ff6b7a);
        LinearLayout.LayoutParams stopLp=new LinearLayout.LayoutParams(-1, dp(48));
        stopLp.topMargin=dp(10);
        card.addView(scanStop, stopLp);

        scan8.setOnClickListener(v->startScan(8));
        scan1.setOnClickListener(v->startScan(1));
        scanStop.setOnClickListener(v->startForegroundService(new Intent(this,Monitor.class).setAction(Monitor.CANCEL)));
    }

    Button pillButton(int textRes, int bgColor, int textColor, int ripple){
        Button b=new Button(this);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setStateListAnimator(null);
        b.setPadding(dp(8),0,dp(8),0);
        b.setSingleLine(true);
        GradientDrawable shape=new GradientDrawable();
        shape.setCornerRadius(dp(24));
        shape.setColor(bgColor);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(ripple), shape, null));
        b.setTextColor(textColor);
        b.setText(textRes);
        b.setContentDescription(getString(textRes));
        return b;
    }

    void startScan(int startSeconds){
        if(!Monitor.allowed()){
            if(!Shizuku.pingBinder()){openedManager=false;checkManager.run();}
            else Shizuku.requestPermission(12);
            return;
        }
        startForegroundService(new Intent(this,Monitor.class)
            .setAction(Monitor.SEARCH)
            .putExtra(Monitor.EXTRA_START, startSeconds));
    }

    void updateDelayReadout(int n, SharedPreferences pref){
        boolean active=pref.getBoolean("scan",false);
        int phase=pref.getInt("phase",0);
        int found=pref.getInt("found",0);
        if(active && phase==2){
            delayValue.setText(getString(R.string.sec_testing, n));
            delayValue.setTextColor(delay.orangeColor());
        }else{
            delayValue.setText(getString(R.string.sec_value, n));
            if(found>0 && n==found)delayValue.setTextColor(delay.orangeColor());
            else if(n==10)delayValue.setTextColor(delay.blueColor());
            else delayValue.setTextColor(dark?0xfff5f6fa:0xff15171c);
        }
    }

    String localizeResult(String code){
        if(code==null || code.isEmpty() || code.equals("wait") || code.equals("confirm")
            || code.equals("pausing") || code.equals("fast") || code.equals("checking"))return "";
        if(code.startsWith("ok:")){
            try{return getString(R.string.toast_scan_found, Integer.parseInt(code.substring(3)));}
            catch(Exception ignored){return "";}
        }
        switch(code){
            case "err_start": return getString(R.string.toast_cycle_start_fail);
            case "err_disconnected": return getString(R.string.toast_scan_disconnected);
            case "err_unplugged": return getString(R.string.toast_scan_unplugged);
            case "err_not_found": return getString(R.string.toast_scan_not_found);
            case "err_busy": return getString(R.string.toast_scan_busy);
            case "err_fast_off": return getString(R.string.toast_fast_setting_off);
            default: return "";
        }
    }

    void renderStatus(){
        SharedPreferences p=Monitor.prefs(this);
        boolean on=p.getBoolean("on",false);
        boolean allowed=Monitor.allowed();
        boolean activeScan=p.getBoolean("scan",false);
        boolean wireless=plugged==BatteryManager.BATTERY_PLUGGED_WIRELESS;
        boolean charging=batteryStatus==BatteryManager.BATTERY_STATUS_CHARGING;
        boolean fastNow=wireless && online==100 && charging;
        boolean normalNow=wireless && online==10 && charging;
        int savedSec=p.getInt("seconds",10);
        long now=SystemClock.elapsedRealtime();

        if(!on){
            dial.setVisualState(ScanDial.OFF, false, 0, 0);
            heroStatus.setText(R.string.status_off_title);
            heroSub.setText(R.string.status_off_sub);
            return;
        }

        if(!allowed){
            dial.setVisualState(ScanDial.MUTED, false, 0, 0);
            heroStatus.setText(R.string.status_shizuku_title);
            heroSub.setText(R.string.status_shizuku_sub);
            return;
        }

        if(activeScan){
            int phase=p.getInt("phase",0);
            int startSec=Math.max(1, Math.min(12, p.getInt("scan_start",1)));
            int step=Math.max(1, p.getInt("step",startSec));
            long clock=p.getLong("clock",0);
            boolean attached=p.getBoolean("attached",false);
            boolean fast=p.getBoolean("fast",false);
            if(phase==0){
                dial.setVisualState(ScanDial.IDLE, false, 0, 0);
                heroStatus.setText(R.string.scan_wait_title);
                heroSub.setText(fastNow
                    ?getString(R.string.scan_wait_sub_fast)
                    :getString(R.string.scan_wait_sub_idle, startSec));
            }else if(phase==1){
                int leftSec=(int)((Math.max(0, clock+6000L-now)+999)/1000);
                dial.setVisualState(ScanDial.DETECT, true, clock, 6000L);
                heroStatus.setText(getString(R.string.scan_confirm_title, leftSec));
                heroSub.setText(getString(R.string.scan_confirm_sub, startSec));
            }else{
                long dur=step*1000L;
                long left=clock+dur-now;
                if(!attached && left>0){
                    int leftSec=(int)((left+999)/1000);
                    dial.setVisualState(ScanDial.PAUSE, true, clock, dur);
                    heroStatus.setText(getString(R.string.scan_pause_title, step, leftSec));
                    heroSub.setText(getString(R.string.scan_pause_sub, step));
                }else if(attached && fast){
                    dial.setVisualState(ScanDial.FAST, false, 0, 0);
                    heroStatus.setText(getString(R.string.scan_fast_title, step));
                    heroSub.setText(R.string.scan_fast_sub);
                }else{
                    dial.setVisualState(ScanDial.DETECT, false, 0, 0);
                    heroStatus.setText(getString(R.string.scan_check_title, step));
                    heroSub.setText(R.string.scan_check_sub);
                }
            }
            return;
        }

        Monitor m=Monitor.current;
        if(m!=null && m.cycling){
            long dur=Math.max(1, m.seconds)*1000L;
            long left=m.liveClock+dur-now;
            if(!m.returned && left>0){
                int leftSec=(int)((left+999)/1000);
                dial.setVisualState(ScanDial.PAUSE, true, m.liveClock, dur);
                heroStatus.setText(getString(R.string.status_pausing_title, leftSec));
                heroSub.setText(R.string.status_pausing_sub);
            }else{
                dial.setVisualState(ScanDial.DETECT, false, 0, 0);
                heroStatus.setText(R.string.status_reconnecting_title);
                heroSub.setText(R.string.status_reconnecting_sub);
            }
            return;
        }

        if(m!=null && m.waiting){
            int leftSec=(int)((Math.max(0, m.liveClock+6000L-now)+999)/1000);
            dial.setVisualState(ScanDial.DETECT, true, m.liveClock, 6000L);
            heroStatus.setText(getString(R.string.status_waiting_title, leftSec));
            heroSub.setText(R.string.status_waiting_sub);
            return;
        }

        if(fastNow){
            dial.setVisualState(ScanDial.FAST, false, 0, 0);
            heroStatus.setText(R.string.status_fast_title);
            heroSub.setText(R.string.status_fast_sub);
            return;
        }

        if(normalNow){
            boolean fastSetting=Settings.System.getInt(getContentResolver(),"wireless_fast_charging",0)==1;
            if(!fastSetting){
                dial.setVisualState(ScanDial.MUTED, false, 0, 0);
                heroStatus.setText(R.string.status_fast_setting_off_title);
                heroSub.setText(R.string.status_fast_setting_off_sub);
            }else if(p.getBoolean("used",false)){
                dial.setVisualState(ScanDial.MUTED, false, 0, 0);
                heroStatus.setText(R.string.status_normal_used_title);
                heroSub.setText(R.string.status_normal_used_sub);
            }else{
                dial.setVisualState(ScanDial.DETECT, false, 0, 0);
                heroStatus.setText(R.string.status_normal_detected_title);
                heroSub.setText(R.string.status_normal_detected_sub);
            }
            return;
        }

        dial.setVisualState(ScanDial.IDLE, false, 0, 0);
        heroStatus.setText(R.string.status_idle_title);
        heroSub.setText(getString(R.string.status_idle_sub, savedSec));
    }

    void refreshDelay(){
        SharedPreferences pref=Monitor.prefs(this);
        boolean active=pref.getBoolean("scan",false);
        int n=pref.getInt("seconds",10);
        int shown=active && pref.getInt("phase",0)==2 ? pref.getInt("step",n) : n;
        delay.setEnabled(!active);
        delay.setProgress(shown);
        delay.setFound(pref.getInt("found",0));
        updateDelayReadout(shown, pref);

        int startSec=Math.max(1, Math.min(12, pref.getInt("scan_start",1)));
        delayHint.setText(active
            ?getString(R.string.delay_hint_scan, startSec)
            :getString(R.string.delay_hint_idle));

        boolean enabled=Monitor.enabled(this);
        scanIdleRow.setVisibility(active?View.GONE:View.VISIBLE);
        scanStop.setVisibility(active?View.VISIBLE:View.GONE);
        scan8.setEnabled(enabled); scan8.setAlpha(enabled?1f:0.45f);
        scan1.setEnabled(enabled); scan1.setAlpha(enabled?1f:0.45f);
        scanStop.setEnabled(enabled); scanStop.setAlpha(enabled?1f:0.45f);

        if(!active){
            String code=pref.getString("result","");
            if(!code.isEmpty()){
                pref.edit().remove("result").apply();
                String msg=localizeResult(code);
                if(!msg.isEmpty())Toast.makeText(this,msg,Toast.LENGTH_SHORT).show();
            }
        }
        ui.removeCallbacks(tick);
        tick.run();
    }

    void refresh(){
        boolean on=Monitor.prefs(this).getBoolean("on",false);
        boolean ready=Monitor.allowed();
        toggle.setChecked(on);
        String status=getString(on?R.string.switch_on:R.string.switch_off);
        String sub=getString(on
            ?(ready?R.string.switch_sub_connected:R.string.switch_sub_shizuku_wait)
            :R.string.switch_sub_off);
        SpannableString label=new SpannableString(status+"\n"+sub);
        int subStart=status.length()+1;
        int flags=Spanned.SPAN_EXCLUSIVE_EXCLUSIVE;
        label.setSpan(new StyleSpan(Typeface.BOLD),0,status.length(),flags);
        label.setSpan(new RelativeSizeSpan(0.71f),subStart,label.length(),flags);
        label.setSpan(new ForegroundColorSpan(dark?0xffb1bccf:0xff556377),subStart,label.length(),flags);
        toggle.setText(label);
        if(lastToggleOn==null || lastToggleOn!=on){
            lastToggleOn=on;
            toggle.setTextColor(on?(dark?0xff90bdff:0xff1a5ed6):(dark?0xfff5f6fa:0xff15171c));
            GradientDrawable bg=new GradientDrawable();
            bg.setCornerRadius(dp(26));
            bg.setColor(on?(dark?0xff132645:0xffdcebff):(dark?0xff1a1a1e:Color.WHITE));
            toggle.setBackground(bg);
        }
        refreshDelay();
    }

    public void onCreate(Bundle bundle){
        super.onCreate(bundle);
        SharedPreferences legacy=Monitor.prefs(this);
        if(!legacy.contains("found")){
            int saved=legacy.getInt("seconds",10);
            boolean matched=legacy.getString("result","").startsWith(saved+"초에서 고속 충전 확인")
                && !legacy.getBoolean("scan",false);
            legacy.edit().putInt("found",matched?saved:0).remove("result").apply();
        }
        if(bundle!=null){
            resumeEnable=bundle.getBoolean("resumeEnable");
            openedManager=bundle.getBoolean("openedManager");
        }
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        dark=(getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;

        LinearLayout page=new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(Gravity.CENTER_HORIZONTAL);
        page.setBackgroundColor(dark?0xff000000:0xfff2f3f7);
        page.setOnApplyWindowInsetsListener((v,w)->{
            Insets i=w.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(i.left+dp(16), i.top+dp(6), i.right+dp(16), i.bottom+dp(20));
            return w;
        });

        addHero(page);

        toggle=new Switch(this);
        toggle.setPadding(dp(22),dp(16),dp(22),dp(16));
        toggle.setMinHeight(dp(76));
        toggle.setGravity(Gravity.CENTER_VERTICAL);
        toggle.setTextSize(18);
        toggle.setSingleLine(false);
        toggle.setLineSpacing(dp(3),1f);
        toggle.setOnClickListener(v->{
            boolean on=toggle.isChecked();
            try{
                if(on){
                    resumeEnable=true;
                    openedManager=false;
                    ui.removeCallbacks(checkManager);
                    checkManager.run();
                }else{
                    resumeEnable=false;
                    ui.removeCallbacks(checkManager);
                    Monitor.prefs(this).edit().putBoolean("on",false).putBoolean("scan",false).remove("result").commit();
                    stopService(new Intent(this,Monitor.class));
                    Monitor.prefs(this).edit().putBoolean("used",false).apply();
                }
            }catch(Exception e){
                android.util.Log.e("QiAuto","Cannot start",e);
                Monitor.prefs(this).edit().putBoolean("on",false).putBoolean("scan",false).remove("result").commit();
                Toast.makeText(this,R.string.toast_perm_check,Toast.LENGTH_LONG).show();
            }
            refresh();
        });
        LinearLayout.LayoutParams tlp=new LinearLayout.LayoutParams(-1,-2);
        tlp.topMargin=dp(6);
        page.addView(toggle, tlp);

        addDelay(page);

        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.addView(page);
        setContentView(scroll);

        Shizuku.addRequestPermissionResultListener(permission);
        Shizuku.addBinderReceivedListener(connected);
    }

    public void onSaveInstanceState(Bundle out){
        out.putBoolean("resumeEnable",resumeEnable);
        out.putBoolean("openedManager",openedManager);
        super.onSaveInstanceState(out);
    }

    public void onDestroy(){
        Shizuku.removeBinderReceivedListener(connected);
        Shizuku.removeRequestPermissionResultListener(permission);
        super.onDestroy();
    }

    public void onPause(){
        Monitor.onStateChange=null;
        Monitor.prefs(this).unregisterOnSharedPreferenceChangeListener(changed);
        try{unregisterReceiver(batteryReceiver);}catch(Exception ignored){}
        resumed=false;
        dial.setActive(false);
        ui.removeCallbacks(tick);
        ui.removeCallbacks(checkManager);
        super.onPause();
    }

    public void onResume(){
        super.onResume();
        Monitor.prefs(this).registerOnSharedPreferenceChangeListener(changed);
        Monitor.onStateChange=this::refresh;
        Intent sticky=registerReceiver(batteryReceiver, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        readBattery(sticky);
        resumed=true;
        dial.setActive(true);
        refresh();
        ui.postDelayed(checkManager,900);
    }
}
