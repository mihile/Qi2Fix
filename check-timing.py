"""Exercise the receiver return timer against synthetic Android battery events."""
from pathlib import Path
from tempfile import TemporaryDirectory
import subprocess

src=(Path(__file__).parent/'src/main/java/kr/mihile/qiauto/Monitor.java').read_text(encoding='utf8')
logic=src[src.index('    private final Runnable finish'):src.index('    static final String SEARCH')]
code="""
class Timing {
    static class SystemClock {
        static long ms;
        static long elapsedRealtime(){return ms;}
    }
    static class BatteryManager {static final int BATTERY_STATUS_CHARGING=2;}
    class Intent {int getIntExtra(String key,int d){return key.equals("online")?mode:2;}}
    long due;
    boolean test,returned;
    int mode;
    Timing h=this;
    Timing prefs(Timing t){return this;}
    Timing edit(){return this;}
    Timing putBoolean(String k, boolean v){return this;}
    Timing putString(String k, String v){return this;}
    Timing putLong(String k,long v){return this;}
    void apply(){}
    boolean searching(){return true;}
    void completeCycle(){}
    void removeCallbacks(Runnable r){due=-1;}
    void postDelayed(Runnable r,long ms){due=SystemClock.ms+ms;}
    void event(long at,int value){SystemClock.ms=at;mode=value;observeReturn(new Intent());}
"""+logic+"""
    public static void main(String[] args){
        Timing t=new Timing();
        t.event(0,10);t.event(2200,10);assert t.due==3000;
        t=new Timing();t.event(0,10);t.event(161,100);assert t.due==661;
        t=new Timing();t.event(0,10);t.event(2085,100);t.event(2300,100);assert t.due==2585;
        t.event(2400,10);assert t.due==3000;
        t.event(2900,100);assert t.due==3400;
        t=new Timing();t.event(0,100);assert t.due==500;
        System.out.println("PASS: normal, early and late fast, repeated events, fallback, immediate fast");
    }
}
"""
with TemporaryDirectory() as d:
    p=Path(d)/'Timing.java'
    p.write_text(code,encoding='utf8')
    subprocess.run(['java','-ea','-Dfile.encoding=UTF-8',str(p)],check=True)
