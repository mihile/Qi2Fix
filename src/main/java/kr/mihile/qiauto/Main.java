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
    Button scan;
    ScanDial dial;
    TextView heroStatus, heroBanner, heroSub, delayValue, delayHint;

    boolean dark;
    boolean resumeEnable, openedManager, resumed;
    int plugged, online=-1, batteryStatus, batteryHealth=BatteryManager.BATTERY_HEALTH_GOOD;
    int batteryTempTenths, currentEvent, protectionState;
    Boolean lastToggleOn, lastScanActive;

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
        batteryHealth=i.getIntExtra("health", BatteryManager.BATTERY_HEALTH_GOOD);
        batteryTempTenths=i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);
        currentEvent=i.getIntExtra("current_event", 0);
        protectionState=i.getIntExtra("protection", 0);
    }

    int thermalStatus(){
        PowerManager pm=getSystemService(PowerManager.class);
        return pm!=null?pm.getCurrentThermalStatus():PowerManager.THERMAL_STATUS_NONE;
    }

    String formatTemp(){
        return String.format(java.util.Locale.US, "%.1f°C", batteryTempTenths/10f);
    }

    void setBanner(String message, boolean alert){
        if(message==null || message.isEmpty()){
            heroBanner.setVisibility(View.GONE);
            return;
        }
        heroBanner.setText(message);
        int bg=alert?(dark?0xff382414:0xffffeedc):(dark?0xff242833:0xffe9edf5);
        int fg=alert?(dark?0xffffbe7b:0xffa94700):(dark?0xffb6c2d6:0xff445066);
        GradientDrawable pill=new GradientDrawable();
        pill.setCornerRadius(dp(14));
        pill.setColor(bg);
        heroBanner.setBackground(pill);
        heroBanner.setTextColor(fg);
        heroBanner.setVisibility(View.VISIBLE);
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

        heroBanner=text(12, dark?0xffffbe7b:0xffa94700);
        heroBanner.setTypeface(Typeface.DEFAULT_BOLD);
        heroBanner.setGravity(Gravity.CENTER);
        heroBanner.setPadding(dp(12), dp(4), dp(12), dp(4));
        heroBanner.setVisibility(View.GONE);
        LinearLayout.LayoutParams blp=new LinearLayout.LayoutParams(-2, -2);
        blp.topMargin=dp(7);
        hero.addView(heroBanner, blp);

        heroSub=text(13, dark?0xff9ba3b2:0xff5c6575);
        heroSub.setGravity(Gravity.CENTER);
        heroSub.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams subLp=new LinearLayout.LayoutParams(-1, -2);
        subLp.topMargin=dp(6);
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
        delay.setOnChangeListener((startSec, delaySec, user)->{
            if(user){
                Monitor.prefs(Main.this).edit()
                    .putInt("scan_start", startSec)
                    .putInt("seconds", delaySec)
                    .remove("result").apply();
            }
            updateDelayReadout(delaySec, Monitor.prefs(Main.this));
            updateScanLabel(Monitor.prefs(Main.this));
        });
        LinearLayout.LayoutParams barLp=new LinearLayout.LayoutParams(-1,-2);
        barLp.topMargin=dp(8);
        card.addView(delay, barLp);

        scan=new Button(this);
        scan.setAllCaps(false);
        scan.setTextSize(15);
        scan.setTypeface(Typeface.DEFAULT_BOLD);
        scan.setStateListAnimator(null);
        LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-1, dp(48));
        bp.topMargin=dp(10);
        card.addView(scan, bp);
        scan.setOnClickListener(v->{
            SharedPreferences pref=Monitor.prefs(this);
            boolean active=pref.getBoolean("scan",false);
            if(!active && !Monitor.allowed()){
                if(!Shizuku.pingBinder()){openedManager=false;checkManager.run();}
                else Shizuku.requestPermission(12);
                return;
            }
            Intent intent=new Intent(this,Monitor.class).setAction(active?Monitor.CANCEL:Monitor.SEARCH);
            if(!active)intent.putExtra(Monitor.EXTRA_START, delay.getStartSec());
            startForegroundService(intent);
        });
    }

    void styleScanButton(boolean active){
        if(lastScanActive==null || lastScanActive!=active){
            lastScanActive=active;
            int bgColor=active?(dark?0xff3b1e24:0xfffde8eb):(dark?0xff1e3252:0xffe5eeff);
            int textColor=active?(dark?0xffff8c97:0xffc62839):(dark?0xff90bdff:0xff1a5ed6);
            int ripple=active?0x26ff6b7a:0x224589ff;
            GradientDrawable shape=new GradientDrawable();
            shape.setCornerRadius(dp(24));
            shape.setColor(bgColor);
            scan.setBackground(new RippleDrawable(ColorStateList.valueOf(ripple), shape, null));
            scan.setTextColor(textColor);
        }
        updateScanLabel(Monitor.prefs(this));
    }

    void updateScanLabel(SharedPreferences pref){
        boolean active=pref.getBoolean("scan",false);
        String label=active
            ?getString(R.string.btn_scan_stop)
            :getString(R.string.btn_scan_range, delay.getStartSec());
        scan.setText(label);
        scan.setContentDescription(label);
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

        boolean fastSetting=Settings.System.getInt(getContentResolver(),"wireless_fast_charging",0)==1;
        boolean warmFlag=(currentEvent & 0x20)!=0;
        boolean coldFlag=(currentEvent & 0x10)!=0;
        int thermal=thermalStatus();
        boolean heatLimit=batteryHealth==BatteryManager.BATTERY_HEALTH_OVERHEAT
            || warmFlag
            || (wireless && (batteryTempTenths>=391 || thermal>=PowerManager.THERMAL_STATUS_MODERATE));
        boolean coldLimit=batteryHealth==BatteryManager.BATTERY_HEALTH_COLD || coldFlag;
        boolean pausedBySystem=wireless && batteryStatus==BatteryManager.BATTERY_STATUS_NOT_CHARGING;
        boolean fullNow=wireless && batteryStatus==BatteryManager.BATTERY_STATUS_FULL;
        String tempStr=formatTemp();

        String limitBanner=null;
        if(wireless){
            if(!fastSetting) limitBanner=getString(R.string.limit_setting_off);
            else if(heatLimit) limitBanner=getString(R.string.limit_heat, tempStr);
            else if(coldLimit) limitBanner=getString(R.string.limit_cold, tempStr);
            else if(pausedBySystem && protectionState!=0) limitBanner=getString(R.string.limit_battery_protect);
            else if(pausedBySystem) limitBanner=getString(R.string.limit_paused_system);
        }

        if(!on){
            dial.setVisualState(ScanDial.OFF, false, 0, 0);
            heroStatus.setText(R.string.status_off_title);
            setBanner(limitBanner, true);
            heroSub.setText(R.string.status_off_sub);
            return;
        }

        if(!allowed){
            dial.setVisualState(ScanDial.MUTED, false, 0, 0);
            heroStatus.setText(R.string.status_shizuku_title);
            setBanner(limitBanner, true);
            heroSub.setText(R.string.status_shizuku_sub);
            return;
        }

        if(activeScan){
            int phase=p.getInt("phase",0);
            int startSec=Math.max(1, Math.min(12, p.getInt("scan_start",8)));
            int step=Math.max(1, p.getInt("step",startSec));
            long clock=p.getLong("clock",0);
            boolean attached=p.getBoolean("attached",false);
            boolean fast=p.getBoolean("fast",false);
            setBanner(limitBanner, true);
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
            setBanner(limitBanner, true);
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
            setBanner(limitBanner, true);
            int leftSec=(int)((Math.max(0, m.liveClock+6000L-now)+999)/1000);
            dial.setVisualState(ScanDial.DETECT, true, m.liveClock, 6000L);
            heroStatus.setText(getString(R.string.status_waiting_title, leftSec));
            heroSub.setText(R.string.status_waiting_sub);
            return;
        }

        if(fastNow){
            dial.setVisualState(ScanDial.FAST, false, 0, 0);
            heroStatus.setText(R.string.status_fast_title);
            if(warmFlag || batteryTempTenths>=405 || thermal>=PowerManager.THERMAL_STATUS_MODERATE){
                setBanner(getString(R.string.limit_heat_warn, tempStr), true);
                heroSub.setText(R.string.status_fast_hot_sub);
            }else{
                setBanner(null, false);
                heroSub.setText(R.string.status_fast_sub);
            }
            return;
        }

        if(pausedBySystem){
            dial.setVisualState(ScanDial.MUTED, false, 0, 0);
            heroStatus.setText(R.string.status_paused_system_title);
            setBanner(limitBanner, true);
            if(heatLimit) heroSub.setText(getString(R.string.status_heat_limit_sub, tempStr));
            else if(coldLimit) heroSub.setText(getString(R.string.status_cold_limit_sub, tempStr));
            else if(protectionState!=0) heroSub.setText(R.string.status_battery_protect_sub);
            else heroSub.setText(R.string.status_paused_system_sub);
            return;
        }

        if(fullNow){
            dial.setVisualState(ScanDial.FAST, false, 0, 0);
            heroStatus.setText(R.string.status_full_title);
            setBanner(null, false);
            heroSub.setText(R.string.status_full_sub);
            return;
        }

        if(normalNow){
            if(!fastSetting){
                dial.setVisualState(ScanDial.MUTED, false, 0, 0);
                heroStatus.setText(R.string.status_fast_setting_off_title);
                setBanner(getString(R.string.limit_setting_off), true);
                heroSub.setText(R.string.status_fast_setting_off_sub);
            }else if(heatLimit){
                dial.setVisualState(ScanDial.MUTED, false, 0, 0);
                heroStatus.setText(R.string.status_heat_limit_title);
                setBanner(getString(R.string.limit_heat, tempStr), true);
                heroSub.setText(getString(R.string.status_heat_limit_sub, tempStr));
            }else if(coldLimit){
                dial.setVisualState(ScanDial.MUTED, false, 0, 0);
                heroStatus.setText(R.string.status_cold_limit_title);
                setBanner(getString(R.string.limit_cold, tempStr), true);
                heroSub.setText(getString(R.string.status_cold_limit_sub, tempStr));
            }else if(p.getBoolean("used",false)){
                dial.setVisualState(ScanDial.MUTED, false, 0, 0);
                heroStatus.setText(R.string.status_normal_used_title);
                setBanner(null, false);
                heroSub.setText(R.string.status_normal_used_sub);
            }else{
                dial.setVisualState(ScanDial.DETECT, false, 0, 0);
                heroStatus.setText(R.string.status_normal_detected_title);
                setBanner(null, false);
                heroSub.setText(R.string.status_normal_detected_sub);
            }
            return;
        }

        dial.setVisualState(ScanDial.IDLE, false, 0, 0);
        heroStatus.setText(R.string.status_idle_title);
        setBanner(null, false);
        heroSub.setText(getString(R.string.status_idle_sub, savedSec));
    }

    void refreshDelay(){
        SharedPreferences pref=Monitor.prefs(this);
        boolean active=pref.getBoolean("scan",false);
        int n=pref.getInt("seconds",10);
        int startSec=Math.max(1, Math.min(n, pref.getInt("scan_start", Math.min(8, n))));
        boolean testing=active && pref.getInt("phase",0)==2;
        int step=testing?pref.getInt("step",startSec):0;
        delay.setEnabled(!active);
        delay.setValues(startSec, n);
        delay.setTestingStep(step);
        delay.setFound(pref.getInt("found",0));
        updateDelayReadout(testing?step:n, pref);

        delayHint.setText(active
            ?getString(R.string.delay_hint_scan, startSec)
            :getString(R.string.delay_hint_idle));

        styleScanButton(active);
        scan.setEnabled(Monitor.enabled(this));
        scan.setAlpha(scan.isEnabled()?1f:0.45f);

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
