# Exercise the actual completion branch with synthetic battery samples, no device writes.
from pathlib import Path
from tempfile import TemporaryDirectory
import subprocess
src=(Path(__file__).parent/'src/main/java/kr/mihile/qiauto/Monitor.java').read_text(encoding='utf8')
complete=src[src.index('    void completeCycle()'):src.index('    void evaluate(')]
code="""
class Check {
    static final String TAG="";
    static class Log { static void i(String tag,String msg){} }
    static class BatteryManager { static final int BATTERY_STATUS_CHARGING=2; }
    static class QiWorker { static final int RESTORE=3; }
    class Intent { int getIntExtra(String key,int def){return key.equals("online")?mode:2;} }
    boolean cycling=true,test=true,detached=true,returned=true,scan=true;
    int seconds=1,mode=10,saved=10,found=7;
    Intent battery(){return new Intent();}
    boolean wireless(Intent i){return mode!=1;}
    boolean permitted(){return true;}
    boolean normal(Intent i){return mode==10;}
    boolean searching(){return scan;}
    void release(){} void call(int code){} void mark(boolean v){}
    void beginCycle(){cycling=true;}
    void result(String m){scan=false;}
    Check prefs(Check c){return c;} Check edit(){return this;}
    Check putInt(String k,int n){if(k.equals("found"))found=n;else saved=n;return this;}
    Check putBoolean(String k,boolean b){scan=b;return this;}
    Check putString(String k,String s){return this;} void apply(){}
"""+complete+"""
    public static void main(String[] args) {
        for(int first=1;first<=13;first++){
            Check c=new Check();
            for(int n=1;n<=Math.min(first,12);n++){
                assert c.cycling && c.seconds==n && c.scan;
                c.mode=n==first?100:10;
                c.completeCycle();
            }
            assert !c.cycling && !c.scan && c.saved==(first==13?10:first) && c.found==(first==13?7:first);
        }
        for(int first=8;first<=13;first++){
            Check c=new Check();c.seconds=8;
            for(int n=8;n<=Math.min(first,12);n++){
                assert c.cycling && c.seconds==n && c.scan;
                c.mode=n==first?100:10;
                c.completeCycle();
            }
            assert !c.cycling && !c.scan && c.saved==(first==13?10:first) && c.found==(first==13?7:first);
        }
        Check c=new Check();c.mode=1;c.completeCycle();assert !c.scan && !c.cycling && c.saved==10;
        c=new Check();c.mode=100;c.scan=false;c.completeCycle();assert c.saved==10 && c.found==7 && !c.cycling;
        System.out.println("PASS: 1..12, 8..12, no success, disconnect, cancellation");
    }
}
"""
with TemporaryDirectory() as d:
 p=Path(d)/'Check.java'
 p.write_text(code,encoding='utf8')
 subprocess.run(['java','-ea','-Dfile.encoding=UTF-8',str(p)],check=True)

