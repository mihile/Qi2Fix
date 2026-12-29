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
    TextView heroStatus, heroSub, delayValue, delayHint;

    boolean dark;
    boolean resumeEnable, openedManager, resumed;
    int plugged, online=-1, batteryStatus;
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
                Toast.makeText(this,"Shizuku 앱을 먼저 설치해 주세요.",Toast.LENGTH_LONG).show();
                return;
            }
            openedManager=true;
            try{startActivity(launch);}
            catch(ActivityNotFoundException|SecurityException e){
                resumeEnable=false;
                Toast.makeText(this,"Shizuku 앱을 열 수 없어요.",Toast.LENGTH_LONG).show();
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
        label.setText("충전 일시정지 시간");
        label.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));

        delayValue=text(17, dark?0xff84b4ff:0xff1a5ed6);
        delayValue.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(delayValue, new LinearLayout.LayoutParams(-2, -2));

        delayHint=text(13, dark?0xff9ba3b2:0xff5c6575);
        delayHint.setLineSpacing(dp(2), 1f);
        delayHint.setText("고속 충전 재연결을 위해 충전을 멈춰두는 시간이에요");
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

        scan=new Button(this);
        scan.setAllCaps(false);
        scan.setTextSize(15);
        scan.setTypeface(Typeface.DEFAULT_BOLD);
        scan.setStateListAnimator(null);
        LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-1, dp(48));
        bp.topMargin=dp(10);
        card.addView(scan, bp);
        scan.setOnClickListener(v->{
            boolean active=Monitor.prefs(this).getBoolean("scan",false);
            if(!active && !Monitor.allowed()){
                if(!Shizuku.pingBinder()){openedManager=false;checkManager.run();}
                else Shizuku.requestPermission(12);
                return;
            }
            startForegroundService(new Intent(this,Monitor.class).setAction(active?Monitor.CANCEL:Monitor.SEARCH));
        });
    }

    void styleScanButton(boolean active){
        if(lastScanActive!=null && lastScanActive==active)return;
        lastScanActive=active;
        int bgColor=active?(dark?0xff3b1e24:0xfffde8eb):(dark?0xff1e3252:0xffe5eeff);
        int textColor=active?(dark?0xffff8c97:0xffc62839):(dark?0xff90bdff:0xff1a5ed6);
        int ripple=active?0x26ff6b7a:0x224589ff;
        GradientDrawable shape=new GradientDrawable();
        shape.setCornerRadius(dp(24));
        shape.setColor(bgColor);
        scan.setBackground(new RippleDrawable(ColorStateList.valueOf(ripple), shape, null));
        scan.setTextColor(textColor);
        scan.setText(active?"탐색 중지":"내 충전기 최적 시간 찾기");
        scan.setContentDescription(active?"탐색 중지":"내 충전기 최적 시간 찾기");
    }

    void updateDelayReadout(int n, SharedPreferences pref){
        boolean active=pref.getBoolean("scan",false);
        int phase=pref.getInt("phase",0);
        int found=pref.getInt("found",0);
        if(active && phase==2){
            delayValue.setText(n+"초 테스트");
            delayValue.setTextColor(delay.orangeColor());
        }else{
            delayValue.setText(n+"초");
            if(found>0 && n==found)delayValue.setTextColor(delay.orangeColor());
            else if(n==10)delayValue.setTextColor(delay.blueColor());
            else delayValue.setTextColor(dark?0xfff5f6fa:0xff15171c);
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
            heroStatus.setText("자동 전환 꺼짐");
            heroSub.setText("켜두면 일반 충전으로 잡힐 때 고속으로 다시 연결해요");
            return;
        }

        if(!allowed){
            dial.setVisualState(ScanDial.MUTED, false, 0, 0);
            heroStatus.setText("Shizuku 연결 필요");
            heroSub.setText("Shizuku가 실행 중이어야 무선충전을 다시 연결할 수 있어요");
            return;
        }

        if(activeScan){
            int phase=p.getInt("phase",0);
            int step=Math.max(1, p.getInt("step",1));
            long clock=p.getLong("clock",0);
            boolean attached=p.getBoolean("attached",false);
            boolean fast=p.getBoolean("fast",false);
            if(phase==0){
                dial.setVisualState(ScanDial.IDLE, false, 0, 0);
                heroStatus.setText("일반 무선충전 대기 중");
                heroSub.setText(fastNow
                    ?"충전기 전원을 뺐다 다시 연결해 일반 충전으로 시작해 주세요"
                    :"충전기에 올리면 1초부터 차례로 테스트해 최적 시간을 찾아요");
            }else if(phase==1){
                long left=Math.max(0, clock+6000L-now);
                dial.setVisualState(ScanDial.DETECT, true, clock, 6000L);
                heroStatus.setText("일반 충전 확인 중 · "+((left+999)/1000)+"초");
                heroSub.setText("고속으로 저절로 안 바뀌면 1초부터 테스트를 시작해요");
            }else{
                long dur=step*1000L;
                long left=clock+dur-now;
                if(!attached && left>0){
                    dial.setVisualState(ScanDial.PAUSE, true, clock, dur);
                    heroStatus.setText(step+"초 테스트 · "+((left+999)/1000)+"초 일시정지");
                    heroSub.setText(step+"초 쉬었다 다시 연결해 고속 전환이 되는지 시험 중이에요");
                }else if(attached && fast){
                    dial.setVisualState(ScanDial.FAST, false, 0, 0);
                    heroStatus.setText(step+"초 테스트 · 고속 충전 감지됨");
                    heroSub.setText("고속 무선충전이 안정적으로 유지되는지 확인하고 있어요");
                }else{
                    dial.setVisualState(ScanDial.DETECT, false, 0, 0);
                    heroStatus.setText(step+"초 테스트 · 고속 전환 확인 중");
                    heroSub.setText("다시 연결된 뒤 고속 무선충전으로 바뀌는지 확인하고 있어요");
                }
            }
            return;
        }

        Monitor m=Monitor.current;
        if(m!=null && m.cycling){
            long dur=Math.max(1, m.seconds)*1000L;
            long left=m.liveClock+dur-now;
            if(!m.returned && left>0){
                dial.setVisualState(ScanDial.PAUSE, true, m.liveClock, dur);
                heroStatus.setText("충전 일시정지 중 · "+((left+999)/1000)+"초");
                heroSub.setText("잠시 멈췄다가 고속 무선충전으로 다시 연결해요");
            }else{
                dial.setVisualState(ScanDial.DETECT, false, 0, 0);
                heroStatus.setText("고속 충전 다시 연결 중");
                heroSub.setText("고속 무선충전으로 전환되는지 확인하고 있어요");
            }
            return;
        }

        if(m!=null && m.waiting){
            long left=Math.max(0, m.liveClock+6000L-now);
            dial.setVisualState(ScanDial.DETECT, true, m.liveClock, 6000L);
            heroStatus.setText("일반 충전 감지 · "+((left+999)/1000)+"초 후 재시도");
            heroSub.setText("고속 충전으로 저절로 바뀌는지 잠시 확인하고 있어요");
            return;
        }

        if(fastNow){
            dial.setVisualState(ScanDial.FAST, false, 0, 0);
            heroStatus.setText("Qi2 고속 무선충전 중");
            heroSub.setText("고속 무선충전이 정상적으로 유지되고 있어요");
            return;
        }

        if(normalNow){
            boolean fastSetting=Settings.System.getInt(getContentResolver(),"wireless_fast_charging",0)==1;
            if(!fastSetting){
                dial.setVisualState(ScanDial.MUTED, false, 0, 0);
                heroStatus.setText("고속 무선충전 설정 꺼짐");
                heroSub.setText("휴대폰 배터리 설정에서 고속 무선충전을 켜 주세요");
            }else if(p.getBoolean("used",false)){
                dial.setVisualState(ScanDial.MUTED, false, 0, 0);
                heroStatus.setText("일반 무선충전 유지 중");
                heroSub.setText("이번 연결에서 한 번 재시도해 추가 중단 없이 유지해요");
            }else{
                dial.setVisualState(ScanDial.DETECT, false, 0, 0);
                heroStatus.setText("일반 무선충전 감지됨");
                heroSub.setText("잠시 후 고속 무선충전으로 다시 연결을 시도해요");
            }
            return;
        }

        dial.setVisualState(ScanDial.IDLE, false, 0, 0);
        heroStatus.setText("무선충전 대기 중");
        heroSub.setText("일반 충전으로 잡히면 "+savedSec+"초 쉬었다 고속으로 다시 연결해요");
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

        delayHint.setText(active
            ?"1초부터 늘려가며 고속 충전이 되는 최소 시간을 찾고 있어요"
            :"고속 충전 재연결을 위해 충전을 멈춰두는 시간이에요");

        styleScanButton(active);
        scan.setEnabled(Monitor.enabled(this));
        scan.setAlpha(scan.isEnabled()?1f:0.45f);

        if(!active){
            String msg=pref.getString("result","");
            if(!msg.isEmpty()){
                pref.edit().remove("result").apply();
                if(!msg.equals("일반 무선 충전 대기 중"))
                    Toast.makeText(this,msg,Toast.LENGTH_SHORT).show();
            }
        }
        ui.removeCallbacks(tick);
        tick.run();
    }

    void refresh(){
        boolean on=Monitor.prefs(this).getBoolean("on",false);
        boolean ready=Monitor.allowed();
        toggle.setChecked(on);
        String status=on?"사용 중":"사용 안 함";
        String sub=on
            ?(ready?"고속 무선충전 자동 전환 · Shizuku 연결됨":"Shizuku 실행 필요 · 앱을 먼저 켜 주세요")
            :"고속 무선충전 자동 전환 · Shizuku 필요";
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
                Toast.makeText(this,"무선 충전 제어 권한을 확인해 주세요.",Toast.LENGTH_LONG).show();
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
