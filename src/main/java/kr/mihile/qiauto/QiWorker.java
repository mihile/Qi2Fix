package kr.mihile.qiauto;
import android.os.*;
import android.util.Log;
import java.util.concurrent.atomic.AtomicBoolean;

// Only an integer delay in the supported range is accepted from the client.
public final class QiWorker extends Binder {
    static final int PROBE=1, START=2, RESTORE=3;
    private final AtomicBoolean busy=new AtomicBoolean();
    public QiWorker(){}
    @Override protected boolean onTransact(int code,Parcel data,Parcel reply,int flags) throws RemoteException {
        if(code==16777115){System.exit(0);return true;}
        if(code<PROBE || code>RESTORE)return super.onTransact(code,data,reply,flags);
        data.enforceInterface("kr.mihile.qiauto.QiWorker");
        boolean ok=false;
        try{
            if(code==PROBE)ok=ReceiverCycle.available();
            if(code==RESTORE && ReceiverCycle.available())ok=ReceiverCycle.resume();
            int seconds=code==START?data.readInt():0;
            if(code==START && seconds>=1 && seconds<=12 && ReceiverCycle.available() && busy.compareAndSet(false,true)){
                new Thread(()->{
                    try{Log.i("QiWorker","cycle accepted="+ReceiverCycle.cycle(seconds));}
                    catch(Exception e){
                        Log.e("QiWorker","Receiver error",e);
                        try{ReceiverCycle.resume();}catch(Exception ignored){}
                    }finally{busy.set(false);}
                }).start();
                ok=true;
            }
        }catch(Exception e){Log.e("QiWorker","Command failed",e);}
        reply.writeNoException();reply.writeInt(ok?1:0);
        return true;
    }
}

