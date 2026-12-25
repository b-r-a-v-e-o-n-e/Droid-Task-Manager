package org.widelogic.droidtask;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/** Fixed, read-only commands. No arbitrary command is exposed over Binder. */
final class DiagnosticCommands {
    static final String FREQUENCIES="for d in /sys/devices/system/cpu/cpu[0-9]*; do n=${d##*cpu}; if read -r f < \"$d/cpufreq/scaling_cur_freq\" 2>/dev/null; then printf '%s %s\\n' \"$n\" \"$f\"; fi; done";
    static final String SNAPSHOT="cat /proc/stat 2>/dev/null; echo __FREQ__; "+FREQUENCIES+"; echo __PS__; ps -A -o PID,UID,RSS,NAME 2>/dev/null; echo __STAT__; for f in /proc/[0-9]*/stat; do if read -r line < \"$f\" 2>/dev/null; then printf '%s\\n' \"$line\"; fi; done 2>/dev/null; true";
    static String run(String... args){
        Process p=null;
        try{
            p=new ProcessBuilder(args).redirectErrorStream(true).start(); final InputStream in=p.getInputStream(); ByteArrayOutputStream data=new ByteArrayOutputStream(); final boolean[] overflow={false};
            Thread reader=new Thread(()->{try(InputStream s=in){byte[] b=new byte[4096];int n;while((n=s.read(b))!=-1){if(data.size()+n<=350000)data.write(b,0,n);else overflow[0]=true;}}catch(IOException ignored){}},"diagnostic-output");reader.setDaemon(true);reader.start();
            if(!p.waitFor(5,TimeUnit.SECONDS)){p.destroyForcibly();return "";}reader.join(1000);if(reader.isAlive()||overflow[0]||p.exitValue()!=0)return "";
            return new String(data.toByteArray(),StandardCharsets.UTF_8);
        }catch(Exception e){if(e instanceof InterruptedException)Thread.currentThread().interrupt();return "";}finally{if(p!=null&&p.isAlive())p.destroyForcibly();}
    }
    static String dump(){return run("/system/bin/dumpsys","-t","3","cpuinfo");}
}
