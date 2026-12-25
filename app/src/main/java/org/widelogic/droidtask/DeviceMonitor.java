package org.widelogic.droidtask;

import android.app.ActivityManager;
import android.app.AppOpsManager;
import android.app.usage.UsageStats;
import android.app.usage.NetworkStats;
import android.app.usage.NetworkStatsManager;
import android.net.ConnectivityManager;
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
    record App(String name,String pkg,int uid,boolean sharedUid,boolean system,long last,long foreground) {}
    record NetworkUsage(Map<Integer,AppResources.Traffic> totals, String scope, long measuredAt) {}
    record Sample(long ram,long available,long storage,long free,int battery,double temp,String power,double cpu,double rx,double tx,long uptime,int cores,long selfPss,List<Row> rows,String source,String cpuSource,String cpuWindow,double ownCpu,List<CpuDiagnostics.Core> coreStats) {}
    private final Context c; private final ActivityManager am; private final PackageManager pm;
    private Metrics.Cpu lastCpu; private Map<Integer,Metrics.Ticks> lastTicks=new HashMap<>();
    private long lastRx=-1,lastTx=-1,lastTime=-1; private String lastBackend=""; private Map<Integer,Metrics.Cpu> lastCores=new HashMap<>(); private long lastOwn=-1,lastOwnTime=-1;
    DeviceMonitor(Context c){this.c=c.getApplicationContext();am=(ActivityManager)c.getSystemService(Context.ACTIVITY_SERVICE);pm=c.getPackageManager();}
    boolean usageAllowed(){try{AppOpsManager a=(AppOpsManager)c.getSystemService(Context.APP_OPS_SERVICE);return a.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,android.os.Process.myUid(),c.getPackageName())==AppOpsManager.MODE_ALLOWED;}catch(Exception e){return false;}}
    private String readText(String path){try(BufferedReader r=new BufferedReader(new FileReader(path))){StringBuilder b=new StringBuilder();String line;while((line=r.readLine())!=null&&b.length()<350000)b.append(line).append('\n');return b.toString();}catch(Exception e){return "";}}
    private Map<Integer,Long> localFrequencies(){Map<Integer,Long> out=new TreeMap<>();File[] dirs=new File("/sys/devices/system/cpu").listFiles();if(dirs!=null)for(File d:dirs)if(d.getName().matches("cpu[0-9]+"))try{int id=Integer.parseInt(d.getName().substring(3));long f=Long.parseLong(readText(new File(d,"cpufreq/scaling_cur_freq").getPath()).trim());if(id<256&&f>0)out.put(id,f);}catch(Exception ignored){}return out;}
    boolean dumpAllowed(){return c.checkSelfPermission("android.permission.DUMP")==PackageManager.PERMISSION_GRANTED;}
    private String packageFor(int uid,String process){if(uid<10000)return null;String[] names=pm.getPackagesForUid(uid);if(names==null)return null;String base=process.split(":",2)[0];for(String n:names)if(n.equals(base))return n;return names.length==1?names[0]:null;}
    // Collect one snapshot; deltas use monotonic elapsed time.
    Sample sample(boolean root,int mode,ShizukuAccess shizuku){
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
        int cores=Runtime.getRuntime().availableProcessors();
        long ownTicks=android.os.Process.getElapsedCpuTime();double ownCpu=CpuDiagnostics.ownPercent(lastOwn,ownTicks,now-lastOwnTime,cores);lastOwn=ownTicks;lastOwnTime=now;
        String proc=readText("/proc/stat"), backend="Standard", source="Android API · limited visibility";
        String remote="";boolean shell=mode==2&&!root&&shizuku.ready();
        if(root){RootShell.Result r=RootShell.run("[ \"$(id -u)\" = 0 ] || exit 1; "+DiagnosticCommands.SNAPSHOT,8);if(r.ok())remote=r.text();}
        else if(shell)remote=shizuku.snapshot();
        String[] parts=remote.split("(?m)^__FREQ__\\s*$|^__PS__\\s*$|^__STAT__\\s*$",-1);
        Map<Integer,Long> frequencies=localFrequencies();List<Metrics.Proc> ps=Collections.emptyList();Map<Integer,Metrics.Ticks> ticks=new HashMap<>();
        if(parts.length==4){backend=root?"ROOT":"Shizuku";if(!parts[0].trim().isEmpty())proc=parts[0];frequencies.putAll(CpuDiagnostics.frequencies(parts[1]));ps=Metrics.ps(parts[2]);for(String line:parts[3].split("\\R")){Metrics.Ticks k=Metrics.stat(line);if(k!=null)ticks.put(k.pid(),k);}}
        String counterSource=parts.length==4&&!parts[0].trim().isEmpty()?backend:"Android API";
        String key=backend+":"+counterSource+":"+mode+":"+root;
        if(!key.equals(lastBackend)){lastCpu=null;lastTicks.clear();lastCores.clear();lastBackend=key;}
        Metrics.Cpu current=null;for(String line:proc.split("\\R")){current=Metrics.cpu(line);if(current!=null)break;}
        double cpu=Metrics.cpuPercent(lastCpu,current);String cpuSource=counterSource+" /proc/stat", window="Counter delta between samples; first sample is N/A";
        Map<Integer,Metrics.Cpu> currentCores=CpuDiagnostics.cores(proc);Set<Integer> ids=new TreeSet<>(currentCores.keySet());ids.addAll(frequencies.keySet());List<CpuDiagnostics.Core> coreStats=new ArrayList<>();for(int id:ids)coreStats.add(new CpuDiagnostics.Core(id,Metrics.cpuPercent(lastCores.get(id),currentCores.get(id)),frequencies.getOrDefault(id,-1L)));lastCores=currentCores;
        List<Row> rows=new ArrayList<>();
        for(Metrics.Proc p:ps){Metrics.Ticks k=ticks.get(p.pid());rows.add(new Row(p.pid(),p.uid(),p.rssKb(),Metrics.processPercent(lastTicks.get(p.pid()),k,lastCpu,current),k==null?-1:k.start(),p.name(),packageFor(p.uid(),p.name()),-1));}
        if(!rows.isEmpty())source=backend+" · ps (RSS; CPU where counters accessible)";
        lastTicks=ticks;lastCpu=current;
        if(rows.isEmpty()){
            List<ActivityManager.RunningAppProcessInfo> running=am.getRunningAppProcesses();
            if(running!=null)for(ActivityManager.RunningAppProcessInfo p:running){
                long rss=-1;if(p.uid==android.os.Process.myUid())try{android.os.Debug.MemoryInfo[] info=am.getProcessMemoryInfo(new int[]{p.pid});if(info.length>0&&info[0].getTotalPss()>0)rss=info[0].getTotalPss();}catch(Exception ignored){}
                String pkg=p.pkgList!=null&&p.pkgList.length>0?p.pkgList[0]:null;
                rows.add(new Row(p.pid,p.uid,rss,p.pid==android.os.Process.myPid()?ownCpu:Double.NaN,-1,p.processName,pkg,p.importance));
            }
        }
        // dumpsys reports an Android-managed cached window, not a fresh counter delta.
        if(!root&&(mode==1||mode==2)&&(current==null||rows.stream().noneMatch(r->Double.isFinite(r.cpu())&&r.pid()!=android.os.Process.myPid()))){
            String raw=shell?shizuku.diagnostic():"";String dumpSource="Shizuku";
            CpuDiagnostics.Dump dump=CpuDiagnostics.dump(raw,cores);
            if(!Double.isFinite(dump.total())&&dumpAllowed()){dump=CpuDiagnostics.dump(DiagnosticCommands.dump(),cores);dumpSource="ADB DUMP";}
            if(Double.isFinite(dump.total())){
                if(current==null){cpu=dump.total();cpuSource=dumpSource+" / dumpsys cpuinfo";window=dump.window();}
                Map<Integer,CpuDiagnostics.Entry> entries=new HashMap<>(dump.processes());List<Row> merged=new ArrayList<>();
                for(Row r:rows){CpuDiagnostics.Entry e=entries.remove(r.pid());if(e!=null&&e.name().equals(r.name())){merged.add(new Row(r.pid(),r.uid(),r.rss(),Double.isFinite(r.cpu())?r.cpu():e.share(),r.start(),r.name(),r.pkg(),r.importance()));}else merged.add(r);}
                for(CpuDiagnostics.Entry e:entries.values())merged.add(new Row(e.pid(),-1,-1,e.share(),-1,e.name(),null,-1));rows=merged;
                source+=" + "+dumpSource+" cached CPU (approx. capacity share)";
            }
        }
        if(current==null&&!Double.isFinite(cpu)){cpuSource="System CPU unavailable";window="Enable ADB diagnostics or Shizuku; device restrictions may still apply.";}
        if(root&&parts.length!=4)source="ROOT unavailable · "+source;
        else if(mode==2&&!root&&!shell)source="Shizuku not connected · "+source;
        else if(mode==1&&!dumpAllowed())source="ADB permission not granted · "+source;
        android.os.Debug.MemoryInfo own=new android.os.Debug.MemoryInfo();android.os.Debug.getMemoryInfo(own);
        return new Sample(m.totalMem,m.availMem,fs.getTotalBytes(),fs.getAvailableBytes(),battery,t==Integer.MIN_VALUE?Double.NaN:t/10.0,power,cpu,down,up,now,cores,own.getTotalPss()*1024L,rows,source,cpuSource,window,ownCpu,coreStats);
    }
    // Usage statistics require separate user authorization.
    List<App> apps(){
        Map<String,UsageStats> stats=new HashMap<>();boolean allowed=usageAllowed();long end=System.currentTimeMillis();
        if(allowed)try{UsageStatsManager us=(UsageStatsManager)c.getSystemService(Context.USAGE_STATS_SERVICE);stats=us.queryAndAggregateUsageStats(end-86400000L,end);if(stats==null)stats=new HashMap<>();}catch(Exception ignored){}
        List<App> result=new ArrayList<>();for(ApplicationInfo a:pm.getInstalledApplications(0)){
            UsageStats s=stats.get(a.packageName);String[] siblings=pm.getPackagesForUid(a.uid);result.add(new App(a.loadLabel(pm).toString(),a.packageName,a.uid,siblings!=null&&siblings.length>1,(a.flags&ApplicationInfo.FLAG_SYSTEM)!=0,s==null?-1:s.getLastTimeUsed(),s==null?-1:s.getTotalTimeInForeground()));
        }return result;
    }
    // NetworkStats is historical, not instantaneous. Query only on the worker.
    // On API 26-28 avoid mobile queries requiring a subscriber identifier.
    NetworkUsage networkUsage(){
        if(!usageAllowed())return new NetworkUsage(Collections.emptyMap(),"Usage access required",0);
        long end=System.currentTimeMillis(), start=end-86400000L;
        Map<Integer,AppResources.Traffic> totals=new HashMap<>();
        NetworkStatsManager manager=(NetworkStatsManager)c.getSystemService(Context.NETWORK_STATS_SERVICE);
        boolean wifi=readNetwork(manager,ConnectivityManager.TYPE_WIFI,start,end,totals);
        boolean mobile=Build.VERSION.SDK_INT>=29&&readNetwork(manager,ConnectivityManager.TYPE_MOBILE,start,end,totals);
        String scope=wifi&&mobile?"Wi-Fi + mobile":wifi?"Wi-Fi only (mobile unavailable)":mobile?"Mobile only (Wi-Fi unavailable)":"Unavailable";
        return new NetworkUsage(totals,scope,wifi||mobile?end:0);
    }
    private boolean readNetwork(NetworkStatsManager manager,int type,long start,long end,Map<Integer,AppResources.Traffic> totals){
        Map<Integer,AppResources.Traffic> part=new HashMap<>();
        try(NetworkStats stats=manager.querySummary(type,null,start,end)){
            if(stats==null)return false;
            NetworkStats.Bucket bucket=new NetworkStats.Bucket();
            while(stats.hasNextBucket()){
                if(!stats.getNextBucket(bucket))return false;
                // querySummary returns untagged aggregate buckets by UID.
                AppResources.mergeTraffic(part,bucket.getUid(),bucket.getRxBytes(),bucket.getTxBytes());
            }
        }catch(Exception e){return false;}
        part.forEach((uid,t)->AppResources.mergeTraffic(totals,uid,t.rx(),t.tx()));
        return true;
    }
    static RootShell.Result stop(String pkg,int user){if(!Metrics.validPackage(pkg)||user<0)return new RootShell.Result(-1,"Invalid package/user");return RootShell.run("am force-stop --user "+user+" "+pkg,8);}
    static RootShell.Result terminate(Row r){
        if(r.pid<=1||r.uid<10000||r.start<0||r.uid==android.os.Process.myUid())return new RootShell.Result(-1,"Protected or unverified process");
        // Re-check UID and starttime before signalling, to reduce PID reuse risk.
        String command="read -r s < /proc/"+r.pid+"/stat || exit 4; s=${s##*) }; set -- $s; [ \"${20}\" = "+r.start+" ] || exit 5; u=$(awk '/^Uid:/ {print $2}' /proc/"+r.pid+"/status); [ \"$u\" = "+r.uid+" ] || exit 6; kill -TERM "+r.pid;
        return RootShell.run(command,5);
    }
}
