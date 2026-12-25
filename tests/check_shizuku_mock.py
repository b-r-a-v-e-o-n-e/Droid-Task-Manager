"""Compile and exercise the new service controller against minimal test doubles.

This is not Android SDK/AIDL generation or a real Shizuku integration test.
"""
from pathlib import Path
import subprocess
import tempfile

root = Path(__file__).resolve().parents[1]
source = root / 'app/src/main/java/org/widelogic/droidtask'
stubs = {
    'android/content/Context.java': 'package android.content; public class Context {}',
    'android/content/ComponentName.java': 'package android.content; public class ComponentName { public ComponentName(Context c,Class<?> k) {} }',
    'android/content/ServiceConnection.java': 'package android.content; import android.os.IBinder; public interface ServiceConnection { void onServiceConnected(ComponentName n,IBinder b); void onServiceDisconnected(ComponentName n); }',
    'android/content/pm/PackageManager.java': 'package android.content.pm; public class PackageManager { public static final int PERMISSION_GRANTED=0; }',
    'android/os/IBinder.java': 'package android.os; public interface IBinder { boolean isBinderAlive(); }',
    'android/os/Looper.java': 'package android.os; public class Looper { public static Looper getMainLooper(){return new Looper();} }',
    'android/os/Handler.java': 'package android.os; public class Handler { public Handler(Looper l){} public void removeCallbacks(Runnable r){} public boolean postDelayed(Runnable r,long ms){return true;} }',
    'android/os/Process.java': 'package android.os; public class Process { public static int myUid(){return 10000;} }',
    'org/widelogic/droidtask/ICpuService.java': '''package org.widelogic.droidtask;
        import android.os.IBinder; public interface ICpuService { String snapshot() throws Exception; String diagnostic() throws Exception; void destroy() throws Exception; IBinder asBinder();
        abstract class Stub implements ICpuService, IBinder { public static ICpuService asInterface(IBinder b){return (ICpuService)b;} public IBinder asBinder(){return this;} public boolean isBinderAlive(){return true;} }}''',
    'rikka/shizuku/Shizuku.java': '''package rikka.shizuku;
        import android.content.*; import android.os.*;
        public class Shizuku {
          public static boolean alive,grant,rationale; public static int uid=2000,requests,binds,unbinds;
          public static OnBinderReceivedListener received; public static OnBinderDeadListener dead; public static OnRequestPermissionResultListener permission; public static ServiceConnection conn;
          public interface OnBinderReceivedListener {void onBinderReceived();} public interface OnBinderDeadListener {void onBinderDead();} public interface OnRequestPermissionResultListener {void onRequestPermissionResult(int requestCode,int grantResult);}
          public static class UserServiceArgs {public UserServiceArgs(ComponentName c){} public UserServiceArgs processNameSuffix(String n){return this;} public UserServiceArgs daemon(boolean b){return this;} public UserServiceArgs version(int v){return this;}}
          public static void addBinderReceivedListenerSticky(OnBinderReceivedListener l){received=l;if(alive)l.onBinderReceived();} public static void addBinderDeadListener(OnBinderDeadListener l){dead=l;} public static void addRequestPermissionResultListener(OnRequestPermissionResultListener l){permission=l;}
          public static boolean removeBinderReceivedListener(OnBinderReceivedListener l){received=null;return true;} public static boolean removeBinderDeadListener(OnBinderDeadListener l){dead=null;return true;} public static boolean removeRequestPermissionResultListener(OnRequestPermissionResultListener l){permission=null;return true;}
          public static boolean pingBinder(){return alive;} public static int getUid(){return uid;} public static int getVersion(){return 13;} public static int checkSelfPermission(){return grant?0:-1;} public static boolean shouldShowRequestPermissionRationale(){return rationale;} public static void requestPermission(int i){requests++;}
          public static void bindUserService(UserServiceArgs a,ServiceConnection c){binds++;conn=c;} public static void unbindUserService(UserServiceArgs a,ServiceConnection c,boolean remove){unbinds++;conn=null;}
        }''',
    'org/widelogic/droidtask/MockTest.java': '''package org.widelogic.droidtask;
        import android.content.*; import rikka.shizuku.Shizuku;
        public class MockTest { static int n; static void check(boolean b){n++;if(!b)throw new AssertionError("Assertion "+n);} public static void main(String[] args){
            ShizukuAccess a=new ShizukuAccess(new Context(),()->{});
            check(!a.ready()); check(a.snapshot().isEmpty()); a.connect(true);check(Shizuku.requests==0);
            Shizuku.alive=true; Shizuku.uid=0; a.connect(true);check(Shizuku.requests==0);check(a.status().contains("UID 2000"));
            Shizuku.uid=2000;a.connect(false);check(Shizuku.requests==0);a.connect(true);check(Shizuku.requests==1);check(!a.ready());
            Shizuku.grant=true;Shizuku.permission.onRequestPermissionResult(120,0);check(Shizuku.binds==1);a.connect(false);check(Shizuku.binds==1);
            Shizuku.conn.onServiceConnected(null,new ICpuService.Stub(){public String snapshot(){return "snapshot";} public String diagnostic(){return "diagnostic";} public void destroy(){}});
            check(a.ready());check(a.snapshot().equals("snapshot"));check(a.diagnostic().equals("diagnostic"));check(a.status().equals("Shizuku connected"));
            Shizuku.alive=false;Shizuku.dead.onBinderDead();check(!a.ready());check(a.diagnostic().isEmpty());
            Shizuku.alive=true;Shizuku.received.onBinderReceived();check(Shizuku.binds==2);a.disconnect();check(Shizuku.unbinds==1);check(!a.ready());
            a.close();check(Shizuku.received==null&&Shizuku.dead==null&&Shizuku.permission==null);check(Shizuku.unbinds==1);
            CpuUserService service=new CpuUserService();check(service.snapshot().isEmpty());check(service.diagnostic().isEmpty());
            System.out.println("PASS: "+n+" mocked Shizuku controller / service assertions (not real Binder)");
        }}'''
}
with tempfile.TemporaryDirectory() as work:
    work = Path(work)
    files = []
    for name, value in stubs.items():
        p = work / name
        p.parent.mkdir(parents=True, exist_ok=True)
        p.write_text(value)
        files.append(str(p))
    files += [str(source / f) for f in ('ShizukuAccess.java','CpuUserService.java','DiagnosticCommands.java')]
    subprocess.run(['javac','--release','17','-d',str(work/'classes'),*files],check=True)
    subprocess.run(['java','-cp',str(work/'classes'),'org.widelogic.droidtask.MockTest'],check=True)
