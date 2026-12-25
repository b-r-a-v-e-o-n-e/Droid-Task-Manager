package org.widelogic.droidtask;

import android.Manifest;
import android.content.*;
import android.content.pm.*;
import android.os.PowerManager;
import java.util.*;

/** Read-only PackageManager audit. Never sends boot broadcasts or changes other apps. */
final class StartupAudit {
    record Receiver(String name,boolean locked,boolean unlocked,boolean enabledMatch) {}
    record Entry(String name,String pkg,boolean system,boolean enabled,boolean stopped,
                 boolean permission,Boolean batteryExempt,int targetSdk,List<Receiver> receivers) {
        int enabledCount(){int n=0;for(Receiver r:receivers)if(r.enabledMatch())n++;return n;}
        StartupPolicy.State state(){return StartupPolicy.state(enabled,stopped,permission,receivers.size(),enabledCount());}
    }
    record Result(List<Entry> apps,String error) {}
    private static final int DIRECT=PackageManager.MATCH_DIRECT_BOOT_AWARE|PackageManager.MATCH_DIRECT_BOOT_UNAWARE;
    private final Context context;
    StartupAudit(Context c){context=c.getApplicationContext();}
    private static Map<String,Set<String>> query(PackageManager pm,String action,int flags,boolean locked){
        Map<String,Set<String>> result=new HashMap<>();
        for(ResolveInfo match:pm.queryBroadcastReceivers(new Intent(action),flags)){
            ActivityInfo info=match.activityInfo;
            if(info==null||info.packageName==null||info.name==null||(locked&&!info.directBootAware))continue;
            result.computeIfAbsent(info.packageName,k->new TreeSet<>()).add(info.name);
        }
        return result;
    }
    private static Set<String> names(Map<String,Set<String>> map,String pkg){return map.getOrDefault(pkg,Collections.emptySet());}
    Result scan(){
        try{
            PackageManager pm=context.getPackageManager();
            PowerManager power=(PowerManager)context.getSystemService(Context.POWER_SERVICE);
            int all=DIRECT|PackageManager.MATCH_DISABLED_COMPONENTS;
            Map<String,Set<String>> boot=query(pm,Intent.ACTION_BOOT_COMPLETED,all,false);
            Map<String,Set<String>> locked=query(pm,Intent.ACTION_LOCKED_BOOT_COMPLETED,all,true);
            Map<String,Set<String>> activeBoot=query(pm,Intent.ACTION_BOOT_COMPLETED,DIRECT,false);
            Map<String,Set<String>> activeLocked=query(pm,Intent.ACTION_LOCKED_BOOT_COMPLETED,DIRECT,true);
            List<Entry> entries=new ArrayList<>();
            for(ApplicationInfo a:pm.getInstalledApplications(all)){
                String pkg=a.packageName;
                Set<String> b=names(boot,pkg),l=names(locked,pkg),ab=names(activeBoot,pkg),al=names(activeLocked,pkg);
                Set<String> union=new TreeSet<>(b);union.addAll(l);union.addAll(ab);union.addAll(al);
                List<Receiver> receivers=new ArrayList<>();
                for(String name:union)receivers.add(new Receiver(name,l.contains(name)||al.contains(name),b.contains(name)||ab.contains(name),ab.contains(name)||al.contains(name)));
                Boolean exempt=null;
                if(power!=null)try{exempt=power.isIgnoringBatteryOptimizations(pkg);}catch(RuntimeException ignored){}
                String label=pkg;try{label=a.loadLabel(pm).toString();}catch(RuntimeException ignored){}
                boolean enabled=a.enabled;
                // The package-level override may differ from the manifest default.
                try{int state=pm.getApplicationEnabledSetting(pkg);if(state!=PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)enabled=state==PackageManager.COMPONENT_ENABLED_STATE_ENABLED;}catch(RuntimeException ignored){}
                boolean permission=pm.checkPermission(Manifest.permission.RECEIVE_BOOT_COMPLETED,pkg)==PackageManager.PERMISSION_GRANTED;
                entries.add(new Entry(label,pkg,(a.flags&ApplicationInfo.FLAG_SYSTEM)!=0,enabled,(a.flags&ApplicationInfo.FLAG_STOPPED)!=0,permission,exempt,a.targetSdkVersion,Collections.unmodifiableList(receivers)));
            }
            entries.sort(Comparator.comparing(Entry::name,String.CASE_INSENSITIVE_ORDER).thenComparing(Entry::pkg));
            return new Result(Collections.unmodifiableList(entries),null);
        }catch(RuntimeException e){return new Result(Collections.emptyList(),e.getClass().getSimpleName());}
    }
}
