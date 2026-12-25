package org.widelogic.droidtask;

import android.app.ActivityManager;
import android.app.AppOpsManager;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.*;
import android.content.pm.*;
import android.os.*;
import android.net.TrafficStats;
import java.io.*;
import java.util.*;

final class DeviceMonitor {
    // Keep unavailable values distinct from measured zero values.
    record Row(int pid,int uid,long rss,double cpu,long start,String name,String pkg,int importance) {}
    record App(String name,String pkg,boolean system,long last,long foreground) {}
    record Sample(long ram,long available,long storage,long free,int battery,double temp,String power,double cpu,double rx,double tx,long uptime,int cores,long selfPss,List<Row> rows,String source) {}
    private final Context c; private final ActivityManager am; private final PackageManager pm;
    private Metrics.Cpu lastCpu; private Map<Integer,Metrics.Ticks> lastTicks=new HashMap<>();
    private long lastRx=-1,lastTx=-1,lastTime=-1; private boolean lastRoot;
    DeviceMonitor(Context c){this.c=c.getApplicationContext();am=(ActivityManager)c.getSystemService(Context.ACTIVITY_SERVICE);pm=c.getPackageManager();}
    boolean usageAllowed(){try{AppOpsManager a=(AppOpsManager)c.getSystemService(Context.APP_OPS_SERVICE);return a.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,android.os.Process.myUid(),c.getPackageName())==AppOpsManager.MODE_ALLOWED;}catch(Exception e){return false;}}
    private String cpuLine(){try(BufferedReader r=new BufferedReader(new FileReader("/proc/stat"))){return r.readLine();}catch(Exception e){return null;}}
    // Collect one snapshot; deltas use monotonic elapsed time.
    Sample sample(boolean root){
        ActivityManager.MemoryInfo m=new ActivityManager.MemoryInfo();am.getMemoryInfo(m);
        StatFs fs=new StatFs(Environment.getDataDirectory().getPath());
        Intent b=c.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        int level=b==null?-1:b.getIntExtra(BatteryManager.EXTRA_LEVEL,-1),scale=b==null?-1:b.getIntExtra(BatteryManager.EXTRA_SCALE,-1);
        int battery=level<0||scale<=0?-1:Math.round(100f*level/scale);
        int t=b==null?Integer.MIN_VALUE:b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE,Integer.MIN_VALUE);
        int status=b==null?0:b.getIntExtra(BatteryManager.EXTRA_STATUS,0);
        String power=status==BatteryManager.BATTERY_STATUS_CHARGING?"Charging":status==BatteryManager.BATTERY_STATUS_FULL?"Full":status==BatteryManager.BATTERY_STATUS_DISCHARGING?"Discharging":"Unknown";
        long now=SystemClock.elapsedRealtime(), rx=TrafficStats.getTotalRxBytes(), tx=TrafficStats.getTotalTxBytes();
        double down=Metrics.rate(lastRx,rx,now-lastTime),up=Metrics.rate(lastTx,tx,now-lastTime);lastRx=rx;lastTx=tx;lastTime=now;
        if(root!=lastRoot){lastCpu=null;lastTicks.clear();lastRoot=root;}
        Metrics.Cpu current=Metrics.cpu(cpuLine()); List<Row> rows=new ArrayList<>();String source="Android API · limited visibility";
        // ROOT is explicitly enabled by the user; fall back to Android APIs on failure.
        if(root){
            String command="id -u; head -n 1 /proc/stat; echo __PS__; ps -A -o PID,UID,RSS,NAME; echo __STAT__; for f in /proc/[0-9]*/stat; do if read -r line < \"$f\" 2>/dev/null; then printf '%s\\n' \"$line\"; fi; done";
            RootShell.Result result=RootShell.run(command,8);
            String[] parts=result.text().split("(?m)^__PS__\\s*$|^__STAT__\\s*$",-1);
            if(result.ok()&&parts.length==3&&parts[0].trim().startsWith("0\n")){
                String[] header=parts[0].trim().split("\\R");if(header.length>1)current=Metrics.cpu(header[1]);
                Map<Integer,Metrics.Ticks> ticks=new HashMap<>();for(String line:parts[2].split("\\R")){Metrics.Ticks k=Metrics.stat(line);if(k!=null)ticks.put(k.pid(),k);}
                Map<Integer,String[]> packages=new HashMap<>();
                for(Metrics.Proc p:Metrics.ps(parts[1])){
                    Metrics.Ticks k=ticks.get(p.pid());String pkg=null;String base=p.name().split(":",2)[0];
                    if(p.uid()>=10000){String[] names=packages.computeIfAbsent(p.uid(),uid->{String[] n=pm.getPackagesForUid(uid);return n==null?new String[0]:n;});for(String n:names)if(n.equals(base)){pkg=n;break;}if(pkg==null&&names.length==1)pkg=names[0];}
                    rows.add(new Row(p.pid(),p.uid(),p.rssKb(),Metrics.processPercent(lastTicks.get(p.pid()),k,lastCpu,current),k==null?-1:k.start(),p.name(),pkg,-1));
                }
                lastTicks=ticks;if(!rows.isEmpty())source="ROOT · ps + /proc (RSS, CPU share)";
            }
            if(rows.isEmpty()){source="ROOT unavailable · Android API fallback";lastTicks.clear();}
        }
        if(rows.isEmpty()){
            List<ActivityManager.RunningAppProcessInfo> running=am.getRunningAppProcesses();
            if(running!=null)for(ActivityManager.RunningAppProcessInfo p:running){
                long rss=-1;if(p.uid==android.os.Process.myUid())try{android.os.Debug.MemoryInfo[] info=am.getProcessMemoryInfo(new int[]{p.pid});if(info.length>0&&info[0].getTotalPss()>0)rss=info[0].getTotalPss();}catch(Exception ignored){}
                String pkg=p.pkgList!=null&&p.pkgList.length>0?p.pkgList[0]:null;
                rows.add(new Row(p.pid,p.uid,rss,Double.NaN,-1,p.processName,pkg,p.importance));
            }
        }
        double cpu=Metrics.cpuPercent(lastCpu,current);lastCpu=current;
        android.os.Debug.MemoryInfo own=new android.os.Debug.MemoryInfo();android.os.Debug.getMemoryInfo(own);
        return new Sample(m.totalMem,m.availMem,fs.getTotalBytes(),fs.getAvailableBytes(),battery,t==Integer.MIN_VALUE?Double.NaN:t/10.0,power,cpu,down,up,now,Runtime.getRuntime().availableProcessors(),own.getTotalPss()*1024L,rows,source);
    }
    // Usage statistics require separate user authorization.
    List<App> apps(){
        Map<String,UsageStats> stats=new HashMap<>();boolean allowed=usageAllowed();long end=System.currentTimeMillis();
        if(allowed)try{UsageStatsManager us=(UsageStatsManager)c.getSystemService(Context.USAGE_STATS_SERVICE);stats=us.queryAndAggregateUsageStats(end-86400000L,end);if(stats==null)stats=new HashMap<>();}catch(Exception ignored){}
        List<App> result=new ArrayList<>();for(ApplicationInfo a:pm.getInstalledApplications(0)){
            UsageStats s=stats.get(a.packageName);result.add(new App(a.loadLabel(pm).toString(),a.packageName,(a.flags&ApplicationInfo.FLAG_SYSTEM)!=0,s==null?-1:s.getLastTimeUsed(),s==null?-1:s.getTotalTimeInForeground()));
        }return result;
    }
    static RootShell.Result stop(String pkg,int user){if(!Metrics.validPackage(pkg)||user<0)return new RootShell.Result(-1,"Invalid package/user");return RootShell.run("am force-stop --user "+user+" "+pkg,8);}
    static RootShell.Result terminate(Row r){
        if(r.pid<=1||r.uid<10000||r.start<0||r.uid==android.os.Process.myUid())return new RootShell.Result(-1,"Protected or unverified process");
        // Re-check UID and starttime before signalling, to reduce PID reuse risk.
        String command="read -r s < /proc/"+r.pid+"/stat || exit 4; s=${s##*) }; set -- $s; [ \"${20}\" = "+r.start+" ] || exit 5; u=$(awk '/^Uid:/ {print $2}' /proc/"+r.pid+"/status); [ \"$u\" = "+r.uid+" ] || exit 6; kill -TERM "+r.pid;
        return RootShell.run(command,5);
    }
}
