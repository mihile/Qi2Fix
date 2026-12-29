package kr.mihile.qiauto;
import android.content.*;
public class Restore extends BroadcastReceiver {
    public void onReceive(Context c,Intent i){
        if(Intent.ACTION_BOOT_COMPLETED.equals(i.getAction()) && Monitor.enabled(c)){
            Monitor.prefs(c).edit().putBoolean("used",false).apply();
            c.startForegroundService(new Intent(c,Monitor.class));
        }
    }
}
