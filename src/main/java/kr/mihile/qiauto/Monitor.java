package kr.mihile.qiauto;
import android.app.*;
import android.content.*;
import android.os.*;
import android.util.Log;
import rikka.shizuku.Shizuku;

public class Monitor extends Service {
    static volatile Monitor current;
    static volatile Runnable onStateChange;
    volatile long liveClock;
    private void notifyUi(){
        Runnable r=onStateChange;
        if(r!=null)h.post(r);
    }
    static final String TAG="QiAuto";
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("qi",MODE_PRIVATE);}
    static boolean allowed(){return Shizuku.pingBinder() && Shizuku.checkSelfPermission()==0;}
    static boolean enabled(Context c){return prefs(c).getBoolean("on",false);}
    private IBinder worker;
    private boolean binding;
    private Shizuku.UserServiceArgs args;
    private boolean call(int code){
        if(worker==null)return false;
        Parcel data=Parcel.obtain(),reply=Parcel.obtain();
        try{
            data.writeInterfaceToken("kr.mihile.qiauto.QiWorker");
            if(code==QiWorker.START)data.writeInt(seconds);
            if(!worker.transact(code,data,reply,0))return false;
            reply.readException();
            return reply.readInt()==1;
        }catch(Exception e){Log.e(TAG,"Worker unavailable",e);return false;}
        finally{data.recycle();reply.recycle();}
    }
    final ServiceConnection connection=new ServiceConnection(){
        public void onServiceConnected(ComponentName name,IBinder service){
            if(!binding)return;
            worker=service;
            boolean ok=call(QiWorker.PROBE);
            Log.i(TAG,"Receiver service accessible="+ok);
            if(!ok){worker=null;return;}
            evaluate(battery());
        }
        public void onServiceDisconnected(ComponentName name){worker=null;binding=false;}
    };
    final Shizuku.OnBinderReceivedListener ready=()->{
        if(!binding && enabled(this) && allowed()){
            binding=true;
            try{Shizuku.bindUserService(args,connection);}
            catch(Exception e){binding=false;Log.e(TAG,"Bind failed",e);}
        }
    };
    final Shizuku.OnBinderDeadListener lost=()->{worker=null;binding=false;};
    final Handler h=new Handler(Looper.getMainLooper());
    PowerManager.WakeLock lock;
    boolean registered,waiting,cycling,used;
    static boolean wireless(Intent i){return i!=null && i.getIntExtra("plugged",0)==BatteryManager.BATTERY_PLUGGED_WIRELESS;}
    static boolean normal(Intent i){
        return wireless(i) && i.getIntExtra("online",-1)==10
            && i.getIntExtra("status",0)==BatteryManager.BATTERY_STATUS_CHARGING
            && i.getIntExtra("health",0)==BatteryManager.BATTERY_HEALTH_GOOD;
    }
    Intent battery(){return registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));}
    void release(){if(lock!=null && lock.isHeld())lock.release();}
    private int lastPlug=-1, lastOnline=-2;
    void mark(boolean value){
        if(used==value)return;
        used=value;
        prefs(this).edit().putBoolean("used",value).apply();
    }
    int seconds;
    boolean test,detached,returned;
    private final Runnable finish=this::completeCycle;
    private long deadline;
    private boolean confirming;
    private void scheduleFinish(long ms){
        h.removeCallbacks(finish);
        h.postDelayed(finish,Math.max(0,ms));
    }
    private void observeReturn(Intent i){
        long now=SystemClock.elapsedRealtime();
        boolean fast=i.getIntExtra("online",-1)==100 &&
                i.getIntExtra("status",0)==BatteryManager.BATTERY_STATUS_CHARGING;
        if(!returned){
            returned=true;
            deadline=now+3000;
            scheduleFinish(3000);
        }
        if(fast!=confirming){
            confirming=fast;
            scheduleFinish(fast?500:deadline-now);
        }
        if(test && searching()){
            prefs(this).edit().putBoolean("attached",true).putBoolean("fast",fast)
                .putLong("return",deadline)
                .putString("result",fast?"고속 충전 감지":"충전 속도 확인 중").apply();
        }
    }
    static final String SEARCH="search", CANCEL="cancel";
    boolean searching(){return prefs(this).getBoolean("scan",false);}
    void result(String message){
        prefs(this).edit().putBoolean("scan",false).putString("result",message).apply();
    }
    void progress(String message){prefs(this).edit().putString("result",message).apply();}
    void phase(int phase, int step, String text){
        long now=SystemClock.elapsedRealtime();
        prefs(this).edit().putInt("phase",phase).putInt("step",step)
            .putLong("clock",now).putLong("return",0L)
            .putBoolean("attached",false).putBoolean("fast",false)
            .putString("result",text).apply();
    }
    boolean permitted(){
        return enabled(this) && worker!=null && allowed() &&
            android.provider.Settings.System.getInt(getContentResolver(),"wireless_fast_charging",0)==1;
    }
    final Runnable check=()->{
        waiting=false;
        if(!permitted()||!normal(battery())||(used&&!searching())){release();return;}
        test=searching();
        seconds=test?1:prefs(this).getInt("seconds",10);
        beginCycle();
    };
    void beginCycle(){
        detached=returned=confirming=false;
        if(!normal(battery())||!permitted()||!call(QiWorker.START)){
            if(test)result("충전 재시작을 시작할 수 없어요");
            release();return;
        }
        cycling=true;
        liveClock=SystemClock.elapsedRealtime();
        mark(true);
        release();
        lock.acquire((seconds+28)*1000L);
        if(test)phase(2,seconds,"충전 일시 정지");
        notifyUi();
        Log.i(TAG,"retry seconds="+seconds+" search="+test);
        // Fallback only if the phone never reports a new wireless connection.
        scheduleFinish((seconds+8)*1000L);
    }
    void completeCycle(){
        cycling=false;
        Intent now=battery();
        release();
        int mode=now==null?-1:now.getIntExtra("online",-1);
        Log.i(TAG,"result seconds="+seconds+" online="+mode+" detached="+detached+" returned="+returned);
        if(!wireless(now)){call(QiWorker.RESTORE);mark(false);}
        if(!test || !searching())return;
        if(!detached || !returned || !wireless(now) || !permitted()){
            result("충전기 연결이 끊겨 탐색을 멈췄어요");return;
        }
        if(mode==100 && now.getIntExtra("status",0)==BatteryManager.BATTERY_STATUS_CHARGING){
            prefs(this).edit().putInt("seconds",seconds).putInt("found",seconds).putBoolean("scan",false)
                .putString("result",seconds+"초에서 고속 무선충전을 확인했어요").apply();
        }else if(normal(now) && seconds<12){
            seconds++;
            beginCycle();
        }else result("12초까지 고속 충전이 확인되지 않았어요");
    }
    void evaluate(Intent i){
        if(i==null)return;
        if(cycling){
            if(!wireless(i)){
                if(returned && test && searching())result("충전기 연결이 해제됐어요");
                detached=true;
            }else if(detached){
                observeReturn(i);
            }
            return;
        }
        int plug=i.getIntExtra("plugged",0), mode=i.getIntExtra("online",-1);
        if(plug!=lastPlug || mode!=lastOnline){
            lastPlug=plug; lastOnline=mode;
            Log.i(TAG,"plug="+plug+" online="+mode+" used="+used);
        }
        if(!normal(i)){
            boolean wasWaiting=waiting;
            if(wasWaiting){h.removeCallbacks(check);waiting=false;release();}
            if(!wireless(i))mark(false);
            if(searching()){
                if(prefs(this).getInt("phase",0)!=0)phase(0,0,"일반 무선 충전 대기 중");
            }
            if(wasWaiting)notifyUi();
        }else if(worker!=null && (!used||searching()) && !waiting && permitted()){
            if(searching())phase(1,0,"일반 충전 확인 중");
            waiting=true;liveClock=SystemClock.elapsedRealtime();lock.acquire(30000);h.postDelayed(check,6000);
            notifyUi();
        }
    }
    final BroadcastReceiver receiver=new BroadcastReceiver(){
        public void onReceive(Context c,Intent i){evaluate(i);}
    };
    public int onStartCommand(Intent intent,int flags,int id){
        if(!enabled(this)){stopSelf();return START_NOT_STICKY;}
        current=this;
        NotificationManager nm=getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("qi","Qi2Fix",NotificationManager.IMPORTANCE_LOW));
        startForeground(1,new Notification.Builder(this,"qi").setSmallIcon(R.drawable.bolt)
            .setContentTitle("Qi2Fix").setOngoing(true)
            .setContentIntent(PendingIntent.getActivity(this,0,new Intent(this,Main.class),PendingIntent.FLAG_IMMUTABLE)).build());
        if(!registered){
            args=new Shizuku.UserServiceArgs(new ComponentName(this,QiWorker.class)).daemon(false).processNameSuffix("rx").version(3);
            lock=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"QiAuto:cycle");
            lock.setReferenceCounted(false);
            used=prefs(this).getBoolean("used",false);
            registerReceiver(receiver,new IntentFilter(Intent.ACTION_BATTERY_CHANGED),Context.RECEIVER_NOT_EXPORTED);
            registered=true;
            Shizuku.addBinderDeadListener(lost);
            Shizuku.addBinderReceivedListenerSticky(ready);
        }else ready.onBinderReceived();
        if(intent!=null && SEARCH.equals(intent.getAction())){
            if(cycling)progress("충전 재시작이 끝난 뒤 다시 눌러 주세요");
            else if(android.provider.Settings.System.getInt(getContentResolver(),"wireless_fast_charging",0)!=1)
                result("휴대폰 설정에서 고속 무선충전을 먼저 켜 주세요");
            else{
                h.removeCallbacks(check);waiting=false;release();
                phase(0,0,"일반 무선 충전 대기 중");
                prefs(this).edit().putBoolean("scan",true).apply();
                evaluate(battery());
            }
        }else if(intent!=null && CANCEL.equals(intent.getAction())){
            result("");
            if(cycling && test){
                call(QiWorker.RESTORE);
                test=false;
            }
            if(waiting){h.removeCallbacks(check);waiting=false;release();mark(true);}
        }
        notifyUi();
        return START_STICKY;
    }
    public void onDestroy(){
        if(current==this)current=null;
        h.removeCallbacksAndMessages(null);
        if(registered)unregisterReceiver(receiver);
        Shizuku.removeBinderReceivedListener(ready);
        Shizuku.removeBinderDeadListener(lost);
        if(cycling)call(QiWorker.RESTORE);
        if(binding && Shizuku.pingBinder())try{Shizuku.unbindUserService(args,connection,true);}catch(Exception ignored){}
        binding=false;release();
        notifyUi();
        super.onDestroy();
    }
    public IBinder onBind(Intent i){return null;}
}
