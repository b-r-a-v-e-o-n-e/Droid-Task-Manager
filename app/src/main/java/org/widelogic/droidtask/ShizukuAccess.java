package org.widelogic.droidtask;

import android.content.*;
import android.content.pm.PackageManager;
import android.os.IBinder;
import android.os.Handler;
import android.os.Looper;
import rikka.shizuku.Shizuku;

/** Explicit permission and non-daemon UserService lifecycle. All bind operations run on the UI thread. */
final class ShizukuAccess implements AutoCloseable {
    private final Shizuku.UserServiceArgs args;
    private final Runnable changed;
    private volatile ICpuService remote;
    private boolean wanted,binding,closed;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable timeout=()->{if(binding){binding=false;notifyChanged();}};
    private void notifyChanged(){changed.run();}
    private final ServiceConnection connection=new ServiceConnection(){
        public void onServiceConnected(ComponentName name,IBinder binder){if(closed||!wanted)return;remote=ICpuService.Stub.asInterface(binder);binding=false;handler.removeCallbacks(timeout);notifyChanged();}
        public void onServiceDisconnected(ComponentName name){remote=null;binding=false;if(!closed)notifyChanged();}
    };
    private final Shizuku.OnBinderReceivedListener received=()->{if(!closed&&wanted)connect(false);};
    private final Shizuku.OnBinderDeadListener dead=()->{remote=null;binding=false;if(!closed)notifyChanged();};
    private final Shizuku.OnRequestPermissionResultListener permission=(request,result)->{if(!closed&&wanted&&request==120&&result==PackageManager.PERMISSION_GRANTED)connect(false);else if(!closed)notifyChanged();};
    ShizukuAccess(Context c,Runnable changed){this.changed=changed;args=new Shizuku.UserServiceArgs(new ComponentName(c,CpuUserService.class)).processNameSuffix("cpu_monitor").daemon(false).version(7);Shizuku.addBinderReceivedListenerSticky(received);Shizuku.addBinderDeadListener(dead);Shizuku.addRequestPermissionResultListener(permission);}
    boolean ready(){ICpuService s=remote;return s!=null&&s.asBinder().isBinderAlive();}
    String status(){try{if(!Shizuku.pingBinder())return "Start Shizuku using Wireless debugging";if(Shizuku.getUid()!=2000)return "Shizuku must run in ADB mode (shell UID 2000)";if(Shizuku.checkSelfPermission()!=PackageManager.PERMISSION_GRANTED)return "Shizuku authorization required";return ready()?"Shizuku connected":binding?"Connecting to Shizuku…":"Shizuku service not connected";}catch(Exception e){return "Shizuku unavailable";}}
    void connect(boolean ask){wanted=true;if(closed)return;try{if(!Shizuku.pingBinder()||Shizuku.getVersion()<11||Shizuku.getUid()!=2000)return;if(Shizuku.checkSelfPermission()!=PackageManager.PERMISSION_GRANTED){if(ask&&!Shizuku.shouldShowRequestPermissionRationale())Shizuku.requestPermission(120);return;}if(ready()||binding)return;binding=true;Shizuku.bindUserService(args,connection);handler.removeCallbacks(timeout);handler.postDelayed(timeout,15000);}catch(Exception e){binding=false;}}
    void disconnect(){boolean wasWanted=wanted;wanted=false;remote=null;binding=false;handler.removeCallbacks(timeout);try{if(wasWanted&&Shizuku.pingBinder())Shizuku.unbindUserService(args,connection,true);}catch(Exception ignored){}}
    String snapshot(){ICpuService s=remote;try{return s==null?"":s.snapshot();}catch(Exception e){return "";}}
    String diagnostic(){ICpuService s=remote;try{return s==null?"":s.diagnostic();}catch(Exception e){return "";}}
    @Override public void close(){closed=true;disconnect();Shizuku.removeBinderReceivedListener(received);Shizuku.removeBinderDeadListener(dead);Shizuku.removeRequestPermissionResultListener(permission);}
}
