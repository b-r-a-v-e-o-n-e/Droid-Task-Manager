package org.widelogic.droidtask;

/** Shizuku creates this Binder in its shell process, not in the app sandbox. */
public final class CpuUserService extends ICpuService.Stub {
    public CpuUserService() {}
    @Override public String snapshot(){return android.os.Process.myUid()==2000?DiagnosticCommands.run("/system/bin/sh","-c",DiagnosticCommands.SNAPSHOT):"";}
    @Override public String diagnostic(){return android.os.Process.myUid()==2000?DiagnosticCommands.dump():"";}
    @Override public void destroy(){System.exit(0);}
}
