package kr.mihile.qiauto;
import android.os.Build;
import java.io.*;
import java.nio.charset.StandardCharsets;

final class ReceiverCycle {
    private static String run(String... args) throws Exception {
        Process p=new ProcessBuilder(args).redirectErrorStream(true).start();
        String text=new String(p.getInputStream().readAllBytes(),StandardCharsets.UTF_8);
        if(p.waitFor()!=0) throw new IOException(text);
        return text;
    }
    static boolean available() throws Exception {
        return "S937NKSUCDZL8".equals(Build.VERSION.INCREMENTAL)
            && "SM-S937N".equals(Build.MODEL)
            && run("/system/bin/service","list").contains("samsungnfc: [com.samsung.android.nfc.adapter.ISamsungNfcAdapter]");
    }
    static boolean resume() throws Exception {
        return run("/system/bin/service","call","samsungnfc","7","i32","1").contains("00000000 00000001");
    }
    static boolean cycle(int seconds) throws Exception {
        if(seconds<1 || seconds>12 || !available())return false;
        // The restore job is scheduled on the phone before the receiver is turned off.
        String result=run("/system/bin/sh","-c","(sleep "+seconds+"; /system/bin/service call samsungnfc 7 i32 1) & /system/bin/service call samsungnfc 7 i32 0; wait");
        int first=result.indexOf("00000000 00000001");
        if(first<0 || first==result.lastIndexOf("00000000 00000001")){
            resume(); return false;
        }
        return true;
    }
}

