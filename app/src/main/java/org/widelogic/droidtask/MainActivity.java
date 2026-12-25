package org.widelogic.droidtask;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

public final class MainActivity extends Activity {
    // The main thread owns the UI; a single worker serializes monitoring and ROOT requests.
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private DeviceMonitor monitor; private ShizukuAccess shizuku; private int mode=0,historyMinutes=1; private android.content.SharedPreferences prefs;
    private boolean dark,root=false,active,busy,showSystem=false; private int tab=0,interval=2000,sort=0; private String query="";
    private int bg,card,fg,muted,accent,blue,outline,mint,pink,gold,lavender,peach,sky; private LinearLayout base,nav,body,toolbar; private ScrollView scroll; private TextView status; private EditText search;
    private DeviceMonitor.Sample sample; private List<DeviceMonitor.App> apps=new ArrayList<>(); private boolean appsLoaded=false; private long appsAt=0, networkAt=0;
    private DeviceMonitor.NetworkUsage networkUsage;
    private StartupAudit startupAudit; private StartupAudit.Result startupResult;
    private boolean startupBusy,startupSystem,startupAll; private long startupAt=-1;
    private int startupGeneration=0;
    private final CpuDiagnostics.History cpuHistory=new CpuDiagnostics.History(),ownHistory=new CpuDiagnostics.History(); private final Map<Integer,CpuDiagnostics.History> coreHistory=new TreeMap<>(),coreActivityHistory=new TreeMap<>(); private final Map<Integer,Long> corePeakKhz=new TreeMap<>(); private String historySource="";
    private final List<Double> ramHistory=new ArrayList<>(),rxHistory=new ArrayList<>(),txHistory=new ArrayList<>(),freqActivityHistory=new ArrayList<>();
    private final Runnable ticker=this::poll;
    @Override public void onCreate(Bundle b){super.onCreate(b);prefs=getSharedPreferences("settings",MODE_PRIVATE);interval=prefs.getInt("interval",2000);showSystem=prefs.getBoolean("systemApps",false);monitor=new DeviceMonitor(this);startupAudit=new StartupAudit(this);startupSystem=prefs.getBoolean("startupSystem",false);startupAll=prefs.getBoolean("startupAll",false);mode=Math.max(0,Math.min(2,prefs.getInt("cpuMode",0)));historyMinutes=prefs.getInt("historyMinutes",1);if(historyMinutes!=1&&historyMinutes!=5&&historyMinutes!=15&&historyMinutes!=60)historyMinutes=1;shizuku=new ShizukuAccess(this,()->{if(active){updateStatus();refresh();}});build();}
    @Override protected void onResume(){super.onResume();active=true;if(mode==2&&!root)shizuku.connect(false);appsAt=0;networkAt=0;networkUsage=null;handler.removeCallbacks(ticker);if(tab==3)refreshStartup();poll();}
    @Override protected void onPause(){active=false;handler.removeCallbacks(ticker);super.onPause();}
    @Override protected void onDestroy(){active=false;handler.removeCallbacksAndMessages(null);worker.shutdownNow();shizuku.close();super.onDestroy();}
    @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);build();}
    // Stop polling in the background and avoid overlapping snapshots.
    private void poll(){
        if(!active||busy||worker.isShutdown())return;busy=true;boolean selectedRoot=root;int selectedMode=mode;boolean loadApps=!appsLoaded||(tab==2&&SystemClock.elapsedRealtime()-appsAt>20000);
        boolean loadNetwork=tab==2&&(networkAt==0||SystemClock.elapsedRealtime()-networkAt>=30000);
        worker.execute(()->{DeviceMonitor.Sample s=null;List<DeviceMonitor.App> a=null;DeviceMonitor.NetworkUsage n=null;String error=null;try{s=monitor.sample(selectedRoot,selectedMode,shizuku);if(loadApps)a=monitor.apps();if(loadNetwork)n=monitor.networkUsage();}catch(Exception e){error=e.getClass().getSimpleName()+": "+e.getMessage();}final DeviceMonitor.Sample result=s;final List<DeviceMonitor.App> newApps=a;final DeviceMonitor.NetworkUsage newNetwork=n;final String err=error;
            handler.post(()->{busy=false;if(isDestroyed())return;if(newNetwork!=null){networkUsage=newNetwork;networkAt=SystemClock.elapsedRealtime();}if(newApps!=null){apps=newApps;appsLoaded=true;appsAt=SystemClock.elapsedRealtime();}if(selectedRoot==root&&selectedMode==mode&&result!=null){sample=result;if(!historySource.equals(result.cpuSource())){cpuHistory.clear();coreHistory.clear();coreActivityHistory.clear();corePeakKhz.clear();freqActivityHistory.clear();historySource=result.cpuSource();}cpuHistory.add(result.uptime(),result.cpu());ownHistory.add(result.uptime(),result.ownCpu());Set<Integer> visible=new HashSet<>();for(CpuDiagnostics.Core core:result.coreStats()){visible.add(core.id());coreHistory.computeIfAbsent(core.id(),k->new CpuDiagnostics.History()).add(result.uptime(),core.load());double activity=coreActivity(core);coreActivityHistory.computeIfAbsent(core.id(),k->new CpuDiagnostics.History()).add(result.uptime(),activity);}for(Map.Entry<Integer,CpuDiagnostics.History> e:coreHistory.entrySet())if(!visible.contains(e.getKey()))e.getValue().add(result.uptime(),Double.NaN);for(Map.Entry<Integer,CpuDiagnostics.History> e:coreActivityHistory.entrySet())if(!visible.contains(e.getKey()))e.getValue().add(result.uptime(),Double.NaN);push(freqActivityHistory,averageActivity(result.coreStats()));push(ramHistory,Metrics.percent(result.ram()-result.available(),result.ram()));push(rxHistory,result.rx());push(txHistory,result.tx());}if(err!=null)status.setText("Sampling error: "+err);else updateStatus();if(active){if(err==null&&tab!=3)render(false);handler.removeCallbacks(ticker);handler.postDelayed(ticker,selectedRoot==root&&selectedMode==mode?interval:0);}});
        });
    }
    // Keep a bounded history for each chart.
    private static void push(List<Double> l,double v){l.add(v);if(l.size()>60)l.remove(0);}
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private int color(String s){return Color.parseColor(s);}
    private void palette(){String mode=prefs.getString("theme","System");dark=mode.equals("Dark")||(mode.equals("System")&&(getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES);bg=color(dark?"#10151F":"#F1F4F9");card=color(dark?"#192433":"#FFFFFF");fg=color(dark?"#EDF4FF":"#172337");muted=color(dark?"#9EAFC6":"#52647D");accent=color(dark?"#55E6C8":"#12A693");blue=color(dark?"#9DB6FF":"#4A68D8");outline=color(dark?"#344358":"#DCE3EF");mint=color(dark?"#67EFD1":"#10A37F");pink=color(dark?"#FF8FD1":"#D54C9C");gold=color(dark?"#FFD37A":"#D98A00");lavender=color(dark?"#B9A7FF":"#6E57D8");peach=color(dark?"#FFAA8A":"#D56A3C");sky=color(dark?"#7ED4FF":"#2D8DCC");}
    private GradientDrawable shape(int fill,int radius,int border){GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(radius));if(border!=0)d.setStroke(dp(1),border);return d;}
    private TextView text(String s,int size,int ink,boolean bold){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(ink);if(bold)v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return v;}
    private LinearLayout vertical(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout horizontal(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private void pad(View v,int n){v.setPadding(dp(n),dp(n),dp(n),dp(n));}
    private TextView button(String title,Runnable run){TextView v=text(title,13,accent,true);v.setGravity(Gravity.CENTER);v.setMinHeight(dp(44));v.setPadding(dp(9),dp(8),dp(9),dp(8));v.setBackground(shape(card,12,outline));v.setFocusable(true);v.setOnFocusChangeListener((w,f)->w.setBackground(shape(f?outline:card,12,f?accent:outline)));v.setOnClickListener(w->run.run());return v;}
    private void gap(LinearLayout l,int n){View v=new View(this);l.addView(v,new LinearLayout.LayoutParams(1,dp(n)));}
    private void build(){
        palette();getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);getWindow().getDecorView().setSystemUiVisibility(dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        base=vertical();base.setBackgroundColor(bg);pad(base,14);setContentView(base);
        LinearLayout header=horizontal();LinearLayout names=vertical();names.addView(text("Droid Task Manager",23,fg,true));status=text("Initializing…",12,muted,false);names.addView(status);header.addView(names,new LinearLayout.LayoutParams(0,-2,1));header.addView(button("Settings",this::settings));base.addView(header);gap(base,12);
        nav=horizontal();String[] labels={"Overview","Tasks","Apps","Startup"};for(int i=0;i<labels.length;i++){final int index=i;TextView v=button(labels[i],()->{tab=index;query="";sort=index==1?prefs.getInt("processSort",2):index==2?prefs.getInt("appSort",3):0;build();if(tab==2){appsAt=0;networkAt=0;refresh();}if(tab==3)refreshStartup();});v.setSingleLine(true);v.setPadding(dp(3),dp(5),dp(3),dp(5));v.setAutoSizeTextTypeUniformWithConfiguration(9,13,1,android.util.TypedValue.COMPLEX_UNIT_SP);v.setTextColor(i==tab?bg:fg);v.setBackground(shape(i==tab?accent:card,12,outline));v.setOnFocusChangeListener((w,f)->w.setBackground(shape(index==tab?accent:(f?outline:card),12,f?blue:outline)));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(46),1);p.setMargins(0,0,dp(i==labels.length-1?0:4),0);nav.addView(v,p);}base.addView(nav);gap(base,10);
        toolbar=horizontal();if(tab!=0){search=new EditText(this);search.setSingleLine(true);search.setTextColor(fg);search.setHintTextColor(muted);search.setTextSize(14);search.setHint(tab==1?"Search PID / name…":"Search applications…");search.setText(query);pad(search,10);search.setBackground(shape(card,12,outline));toolbar.addView(search,new LinearLayout.LayoutParams(0,dp(46),1));search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int count){query=s.toString();render(true);}public void afterTextChanged(Editable e){}});toolbar.addView(tab==3?button("Filter",this::startupFilter):button("Sort",this::sortDialog));base.addView(toolbar);gap(base,8);}
        scroll=new ScrollView(this);scroll.setFillViewport(false);body=vertical();scroll.addView(body);base.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));base.setFocusableInTouchMode(true);base.requestFocus();updateStatus();render(true);
    }
    private void updateStatus(){status.setText(sample==null?"Waiting for first sample":sample.source()+" · "+interval/1000+"s");}
    private void refresh(){handler.removeCallbacks(ticker);if(!busy)poll();}
    private LinearLayout panel(){LinearLayout l=vertical();pad(l,14);l.setBackground(shape(card,16,outline));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,0,0,dp(10));body.addView(l,p);return l;}
    private void render(boolean reset){if(body==null)return;int y=reset?0:scroll.getScrollY();View focus=getCurrentFocus();Object focusedTag=!reset&&focus!=null&&isWithin(focus,body)?focus.getTag():null;if(!reset&&(tab==1||tab==2)&&focus!=null&&isWithin(focus,body)&&focusedTag==null)return;body.removeAllViews();if(tab==0)overview();else if(tab==1)processes();else if(tab==2)applications();else startup();if(focusedTag!=null){View restored=body.findViewWithTag(focusedTag);if(restored!=null)restored.requestFocus();}final ScrollView target=scroll;target.post(()->target.scrollTo(0,y));}
    private boolean isWithin(View child,View parent){android.view.ViewParent p=child.getParent();while(p instanceof View){if(p==parent)return true;p=p.getParent();}return false;}
    private String pct(double d){return Double.isFinite(d)?String.format(Locale.US,"%.1f%%",d):"N/A";}
    private String bytes(long n){if(n<0)return "N/A";return format(n);}
    private String format(double n){if(!Double.isFinite(n)||n<0)return "N/A";String[] u={"B","KiB","MiB","GiB","TiB"};int i=0;while(n>=1024&&i<u.length-1){n/=1024;i++;}return String.format(Locale.US,i==0?"%.0f %s":"%.1f %s",n,u[i]);}
    private String speed(double n){return Double.isFinite(n)?format(n)+"/s":"N/A";}
    private int pastel(int index){int[] colors={mint,sky,pink,gold,lavender,peach,blue,accent};return colors[Math.floorMod(index,colors.length)];}
    private double coreActivity(CpuDiagnostics.Core core){if(core==null||core.khz()<=0)return Double.NaN;long peak=Math.max(corePeakKhz.getOrDefault(core.id(),0L),core.khz());corePeakKhz.put(core.id(),peak);return CpuDiagnostics.relative(core.khz(),peak);}
    private double averageActivity(List<CpuDiagnostics.Core> cores){double sum=0;int count=0;for(CpuDiagnostics.Core core:cores){double value=coreActivity(core);if(Double.isFinite(value)){sum+=value;count++;}}return count==0?Double.NaN:sum/count;}
    private String coreMetric(CpuDiagnostics.Core core){double load=core.load();if(Double.isFinite(load))return pct(load);double activity=coreActivity(core);return Double.isFinite(activity)?"Activity "+pct(activity):"Activity N/A";}
    private void graph(String title,String value,String info,List<Double> history,int ink,double max){LinearLayout l=panel();l.addView(text(title.toUpperCase(Locale.ROOT),12,muted,true));l.addView(text(value,29,ink,true));l.addView(text(info,13,muted,false));gap(l,8);l.addView(new Spark(this,new ArrayList<>(history),ink,outline,max),new LinearLayout.LayoutParams(-1,dp(64)));}
    private void meter(String title,String value,String info,double ratio){LinearLayout l=panel();l.addView(text(title,14,muted,true));l.addView(text(value,24,fg,true));l.addView(text(info,13,muted,false));if(Double.isFinite(ratio)){gap(l,8);LinearLayout track=horizontal();track.setBackground(shape(outline,5,0));View bar=new View(this);bar.setBackground(shape(accent,5,0));float f=(float)Math.max(0,Math.min(1,ratio/100));track.addView(bar,new LinearLayout.LayoutParams(0,dp(8),f));if(f<1)track.addView(new View(this),new LinearLayout.LayoutParams(0,dp(8),1-f));l.addView(track,new LinearLayout.LayoutParams(-1,dp(8)));}}
    private void overview(){if(sample==null){panel().addView(text("Collecting device metrics…",16,muted,false));return;}DeviceMonitor.Sample s=sample;double mem=Metrics.percent(s.ram()-s.available(),s.ram());LinearLayout cpuPanel=panel();cpuPanel.addView(text("CPU monitoring · "+(root?"ROOT":modeName()),17,fg,true));cpuPanel.addView(button("CPU access / setup",this::chooseMode));cpuPanel.addView(button("History: "+historyMinutes+" min",this::chooseHistory));if(mode==2&&!root)cpuPanel.addView(text(shizuku.status(),13,muted,false));if(mode==1&&!root)cpuPanel.addView(text(monitor.dumpAllowed()?"ADB DUMP permission granted":"ADB DUMP permission required",13,muted,false));
        long window=historyMinutes*60000L;double activity=averageActivity(s.coreStats());if(Double.isFinite(s.cpu()))graph("System CPU load",pct(s.cpu()),s.cores()+" available logical cores · "+s.cpuSource()+"\n"+s.cpuWindow()+" · last "+historyMinutes+" min",cpuHistory.window(s.uptime(),window,interval),lavender,100);else if(Double.isFinite(activity))graph("CPU activity estimate",pct(activity),s.cores()+" available logical cores · based on current / observed peak frequency\nThis is a live activity estimate, not true CPU utilization · last "+historyMinutes+" min",freqActivityHistory,peach,100);else graph("System CPU load","N/A",s.cores()+" available logical cores · "+s.cpuSource()+"\n"+s.cpuWindow()+" · last "+historyMinutes+" min",cpuHistory.window(s.uptime(),window,interval),lavender,100);
        graph("This app CPU load",pct(s.ownCpu()),"Process CPU time / elapsed time / available logical cores (approx. capacity share) · last "+historyMinutes+" min",ownHistory.window(s.uptime(),window,interval),mint,100);
        LinearLayout cp=panel();cp.addView(text("CPU cores",17,fg,true));cp.addView(text("Counter-based load is shown when available. Otherwise the graph shows current / observed peak frequency activity.",12,muted,false));if(s.coreStats().isEmpty())cp.addView(text("Per-core counters and frequencies are restricted on this device.",13,muted,false));for(CpuDiagnostics.Core core:s.coreStats()){int ink=pastel(core.id());cp.addView(text("Core "+core.id()+"   ·   "+coreMetric(core)+"   ·   "+(core.khz()>0?String.format(Locale.US,"%.0f MHz",core.khz()/1000.0):"N/A MHz"),14,ink,true));CpuDiagnostics.History h=Double.isFinite(core.load())?coreHistory.get(core.id()):coreActivityHistory.get(core.id());if(h!=null)cp.addView(new Spark(this,h.window(s.uptime(),window,interval),ink,outline,100),new LinearLayout.LayoutParams(-1,dp(34)));gap(cp,5);}
        LinearLayout top=panel();top.addView(text("Top observed CPU processes",17,fg,true));List<DeviceMonitor.Row> ranked=new ArrayList<>(s.rows());ranked.removeIf(r->!Double.isFinite(r.cpu()));ranked.sort(Comparator.comparingDouble(DeviceMonitor.Row::cpu).reversed());if(ranked.isEmpty())top.addView(text("No accessible process CPU samples",13,muted,false));for(int i=0;i<Math.min(5,ranked.size());i++){DeviceMonitor.Row r=ranked.get(i);top.addView(text(r.name()+" · "+pct(r.cpu()),13,pastel(i),false));}top.addView(button("CPU process list",()->{tab=1;query="";sort=2;prefs.edit().putInt("processSort",2).apply();build();}));graph("Memory",pct(mem),bytes(s.ram()-s.available())+" used / "+bytes(s.ram())+" · available "+bytes(s.available()),ramHistory,mint,100);graph("Network download",speed(s.rx()),"All interfaces · where Android exposes counters",rxHistory,sky,0);graph("Network upload",speed(s.tx()),"All interfaces · independently scaled",txHistory,pink,0);meter("Internal storage",bytes(s.storage()-s.free())+" / "+bytes(s.storage()),bytes(s.free())+" available",Metrics.percent(s.storage()-s.free(),s.storage()));meter("Battery",s.battery()<0?"N/A":s.battery()+"%",s.power()+" · "+(Double.isFinite(s.temp())?String.format(Locale.US,"%.1f °C",s.temp()):"Temperature N/A"),s.battery()<0?Double.NaN:s.battery());LinearLayout p=panel();p.addView(text(android.os.Build.MANUFACTURER+" "+android.os.Build.MODEL,19,fg,true));long min=s.uptime()/60000;p.addView(text("Android "+Build.VERSION.RELEASE+" · API "+Build.VERSION.SDK_INT+"\nUptime: "+min/60+"h "+min%60+"m\nMonitor PSS: "+bytes(s.selfPss())+"\nVisible processes: "+s.rows().size(),14,muted,false));p.addView(button("System battery settings",()->launch(new Intent("android.intent.action.POWER_USAGE_SUMMARY"))));p.addView(button("Refresh now",this::refresh));}
    private void refreshStartup(){
        if(worker.isShutdown())return;
        startupGeneration++;
        if(startupBusy)return;
        runStartupScan();
    }
    private void runStartupScan(){
        startupBusy=true;final int request=startupGeneration;
        if(tab==3)render(false);
        worker.execute(()->{StartupAudit.Result result=startupAudit.scan();handler.post(()->{
            if(isDestroyed())return;startupBusy=false;
            if(request!=startupGeneration){if(active&&tab==3)runStartupScan();return;}
            startupResult=result;startupAt=System.currentTimeMillis();if(active&&tab==3)render(false);
        });});
    }
    private void startupFilter(){
        String[] names={"Include system apps","Show apps without a visible boot receiver"};
        dialog("Startup filters").setMultiChoiceItems(names,new boolean[]{startupSystem,startupAll},(d,i,checked)->{
            if(i==0)startupSystem=checked;else startupAll=checked;
            prefs.edit().putBoolean("startupSystem",startupSystem).putBoolean("startupAll",startupAll).apply();
        }).setPositiveButton("Apply",(d,w)->render(true)).show();
    }
    private void startup(){
        LinearLayout info=panel();info.addView(text("Startup Manager",18,fg,true));
        info.addView(text("No special access required. Boot receiver matches are candidates, not a record of actual startup. Android may hide components; jobs and services can start by other routes.",12,muted,false));
        info.addView(button("Battery optimization settings",()->launch(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))));
        info.addView(button("How to restrict startup",this::startupHelp));
        TextView scan=button(startupBusy?"Scanning…":"Refresh startup list",this::refreshStartup);scan.setTag("startupRefresh");info.addView(scan);
        if(startupResult==null){info.addView(text("Waiting for scan…",13,muted,false));return;}
        if(startupResult.error()!=null){info.addView(text("Scan unavailable: "+startupResult.error(),13,peach,true));return;}
        List<StartupAudit.Entry> list=new ArrayList<>(startupResult.apps());
        list.removeIf(a->!StartupPolicy.visible(a.system(),startupSystem,a.receivers().size(),startupAll)||!matches(a.name()+" "+a.pkg()+" "+a.state().label));
        list.sort(Comparator.comparing((StartupAudit.Entry a)->a.state()!=StartupPolicy.State.CANDIDATE).thenComparing(StartupAudit.Entry::name,String.CASE_INSENSITIVE_ORDER));
        info.addView(text(list.size()+" matching apps · "+(startupSystem?"All app types":"User apps")+" · "+(startupAll?"All visible apps":"Boot receivers only"),13,accent,true));
        if(startupAt>=0)info.addView(text("Scanned: "+android.text.format.DateFormat.format("HH:mm:ss",startupAt),11,muted,false));
        for(StartupAudit.Entry a:list){
            LinearLayout row=panel();row.setTag("startup:"+a.pkg());row.setFocusable(true);row.setOnClickListener(v->startupDetails(a));
            row.setOnFocusChangeListener((v,f)->v.setBackground(shape(card,16,f?accent:outline)));
            row.addView(text(a.name()+(a.system()?" · System":""),16,fg,true));row.addView(text(a.pkg(),12,muted,false));
            row.addView(text(a.state().label,a.state()==StartupPolicy.State.CANDIDATE?15:13,a.state()==StartupPolicy.State.CANDIDATE?mint:gold,true));
            row.addView(text(a.receivers().size()+" visible boot receiver(s) · "+a.enabledCount()+" enabled match(es)",12,muted,false));
            row.addView(text("Battery exemption: "+(a.batteryExempt()==null?"Unknown":a.batteryExempt()?"Yes":"No")+" · App: "+(a.enabled()?"Enabled":"Disabled"),12,sky,false));
        }
        if(list.isEmpty())info.addView(text("No matching apps. Try the filters; a missing receiver does not prove startup is blocked.",13,muted,false));
    }
    private void startupHelp(){
        dialog("Restrict app startup").setMessage("Open an app's Android settings, then look for Battery / App battery usage and choose Restricted if available. Some manufacturers offer a separate Autostart switch. These are device-specific settings, not a universal startup toggle. Restricted apps targeting Android 13+ may not receive boot broadcasts until started for another reason. Restrictions can delay notifications, alarms and syncing. Battery optimization is not the same as Autostart. To undo, restore the previous system setting.").setPositiveButton("OK",null).show();
    }
    private void startupDetails(StartupAudit.Entry a){
        StringBuilder details=new StringBuilder(a.pkg()).append("\n").append(a.state().label).append("\nTarget API: ").append(a.targetSdk()).append("\nBoot permission: ").append(a.permission()?"Granted":"Not granted").append("\nStopped flag: ").append(a.stopped()?"Yes":"No");
        for(StartupAudit.Receiver r:a.receivers())details.append("\n\n").append(r.name()).append("\n").append(r.locked()?"Before unlock ":"").append(r.unlocked()?"After unlock ":"").append(r.enabledMatch()?"· Enabled match":"· No enabled match");
        details.append("\n\nAndroid controls delivery. No automatic changes are made. Disabling an entire app is not a startup-only action.");
        dialog(a.name()).setMessage(details.toString()).setPositiveButton("App settings",(d,w)->launch(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+a.pkg())))).setNeutralButton("Help",(d,w)->startupHelp()).setNegativeButton("Close",null).show();
    }
    private boolean matches(String s){return s.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT).trim());}
    private void processes(){LinearLayout info=panel();boolean rootData=sample!=null&&sample.source().contains("ps (RSS;");info.addView(text(rootData?"Extended process table":"Visible / diagnostic processes",16,fg,true));info.addView(text(rootData?"CPU = share of total system capacity; RAM = RSS. Tap a process for actions.":"Android may expose only this app. Diagnostic CPU is a cached approximate share. RAM is visible PSS; UID may be unknown. N/A means restricted or not sampled.",13,muted,false));if(sample==null)return;List<DeviceMonitor.Row> rows=new ArrayList<>(sample.rows());rows.removeIf(r->!matches(r.name()+" "+r.pid()+" "+r.uid()+" "+r.pkg()));Comparator<DeviceMonitor.Row> order=switch(sort){case 1->Comparator.comparingLong(DeviceMonitor.Row::rss).reversed();case 2->Comparator.comparingDouble((DeviceMonitor.Row r)->Double.isFinite(r.cpu())?r.cpu():-1).reversed();case 3->Comparator.comparingInt(DeviceMonitor.Row::pid);default->Comparator.comparing(DeviceMonitor.Row::name,String.CASE_INSENSITIVE_ORDER);};rows.sort(order);info.addView(text(rows.size()+" matching processes",13,accent,true));if(rows.isEmpty())panel().addView(text("No matching processes",15,muted,false));for(DeviceMonitor.Row r:rows){LinearLayout l=panel();l.setTag("pid:"+r.pid()+":"+r.start());l.setFocusable(true);l.setOnClickListener(v->processDialog(r));l.setOnFocusChangeListener((v,f)->v.setBackground(shape(card,16,f?accent:outline)));l.addView(text(r.name(),15,fg,true));l.addView(text("PID "+r.pid()+"  ·  UID "+(r.uid()<0?"N/A":r.uid())+"  ·  "+(r.importance()<0?"":importance(r.importance())),12,muted,false));l.addView(text("CPU "+pct(r.cpu())+"   |   RAM "+(r.rss()<0?"N/A":bytes(r.rss()*1024)),14,accent,true));}}
    private String importance(int i){if(i<=100)return "Foreground";if(i<=200)return "Visible";if(i<=300)return "Service";return "Background / cached";}
    private String[] sortChoices(){return tab==1?new String[]{"Name","RAM descending","CPU descending","PID"}:new String[]{"Name","Last used","Foreground time","CPU descending","RAM descending","Network total (24h)","Download (24h)","Upload (24h)"};}
    private void applications(){
        LinearLayout info=panel();info.addView(text("Installed applications",16,fg,true));
        boolean allowed=monitor.usageAllowed();
        boolean rootData=sample!=null&&sample.source().contains("ps (RSS;");
        info.addView(text("CPU: "+(rootData?"share of total CPU capacity":"limited or cached diagnostic values")+" · RAM: "+(rootData?"sum of process RSS":"visible PSS only"),13,muted,false));
        info.addView(text("UID totals; shared UIDs repeat the same totals. RSS can count shared pages more than once. N/A = not observed or restricted.",12,muted,false));
        info.addView(text("Usage statistics: "+(allowed?"enabled · last 24h (Android estimates)":"not granted"),13,muted,false));
        if(!allowed)info.addView(button("Grant usage access",()->launch(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))));
        if(!root)info.addView(button("CPU access / setup",this::chooseMode));
        DeviceMonitor.NetworkUsage net=allowed?networkUsage:null;
        Map<Integer,AppResources.Traffic> traffic=net==null?Collections.emptyMap():net.totals();
        info.addView(text("Network (last 24h): "+(!allowed?"Usage access required":net==null?"Loading…":net.scope())+". Historical Android counters, not live speed.",13,muted,false));
        if(net!=null&&net.measuredAt()>0)info.addView(text("Network checked: "+android.text.format.DateFormat.format("HH:mm:ss",net.measuredAt()),12,muted,false));
        info.addView(button(showSystem?"Hide system apps":"Show system apps",()->{showSystem=!showSystem;prefs.edit().putBoolean("systemApps",showSystem).apply();render(true);}));
        if(!appsLoaded){info.addView(text("Loading applications…",14,muted,false));return;}
        Map<Integer,AppResources.Usage> usage=new HashMap<>();
        if(sample!=null)for(DeviceMonitor.Row r:sample.rows())if(r.uid()>=0)AppResources.mergeUsage(usage,r.uid(),r.cpu(),r.rss());
        List<DeviceMonitor.App> list=new ArrayList<>(apps);list.removeIf(a->(!showSystem&&a.system())||!matches(a.name()+" "+a.pkg()+" "+a.uid()));
        Comparator<DeviceMonitor.App> name=Comparator.comparing(DeviceMonitor.App::name,String.CASE_INSENSITIVE_ORDER).thenComparing(DeviceMonitor.App::pkg);
        Comparator<DeviceMonitor.App> order=switch(sort){
            case 1->(a,b)->AppResources.compareLong(a.last(),b.last());
            case 2->(a,b)->AppResources.compareLong(a.foreground(),b.foreground());
            case 3->(a,b)->AppResources.compareCpu(AppResources.cpu(usage,a.uid()),AppResources.cpu(usage,b.uid()));
            case 4->(a,b)->AppResources.compareLong(AppResources.memory(usage,a.uid()),AppResources.memory(usage,b.uid()));
            case 5->(a,b)->AppResources.compareLong(AppResources.traffic(traffic,a.uid()),AppResources.traffic(traffic,b.uid()));
            case 6->(a,b)->AppResources.compareLong(networkValue(traffic,a.uid(),true),networkValue(traffic,b.uid(),true));
            case 7->(a,b)->AppResources.compareLong(networkValue(traffic,a.uid(),false),networkValue(traffic,b.uid(),false));
            default->name;
        };
        list.sort(order.thenComparing(name));
        info.addView(text(list.size()+" matching applications · Sort: "+sortChoices()[Math.max(0,Math.min(sort,sortChoices().length-1))],13,accent,true));
        for(DeviceMonitor.App a:list){
            LinearLayout l=panel();l.setTag("app:"+a.pkg());l.setFocusable(true);l.setOnFocusChangeListener((v,f)->v.setBackground(shape(card,16,f?accent:outline)));l.setOnClickListener(v->appDialog(a.name(),a.pkg()));
            l.addView(text(a.name()+(a.system()?"  · System":""),16,fg,true));
            l.addView(text(a.pkg()+" · UID "+a.uid()+(a.sharedUid()?" (shared)":""),12,muted,false));
            long memory=AppResources.memory(usage,a.uid());
            l.addView(text("CPU "+pct(AppResources.cpu(usage,a.uid()))+"   |   RAM "+(memory<0?"N/A":format(memory*1024.0)),14,accent,true));
            l.addView(text("Network 24h: "+bytes(AppResources.traffic(traffic,a.uid()))+"   ·   RX "+bytes(networkValue(traffic,a.uid(),true))+"   TX "+bytes(networkValue(traffic,a.uid(),false)),12,blue,false));
            if(allowed&&a.last()>0)l.addView(text("Last used: "+android.text.format.DateFormat.format("dd MMM HH:mm",a.last())+"  ·  Foreground: "+a.foreground()/60000+" min",12,muted,false));
        }
    }
    private long networkValue(Map<Integer,AppResources.Traffic> values,int uid,boolean rx){AppResources.Traffic t=values.get(uid);return t==null?-1:rx?t.rx():t.tx();}
    private void sortDialog(){String[] choices=sortChoices();dialog("Sort by").setSingleChoiceItems(choices,sort,(d,i)->{sort=i;prefs.edit().putInt(tab==1?"processSort":"appSort",i).apply();d.dismiss();render(true);}).setNegativeButton("Cancel",null).show();}
    private AlertDialog.Builder dialog(String title){return new AlertDialog.Builder(new ContextThemeWrapper(this,dark?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert)).setTitle(title);}
    private String modeName(){return new String[]{"Standard","ADB diagnostics","Shizuku (ADB)"}[mode];}
    private void resetCpu(){sample=null;cpuHistory.clear();coreHistory.clear();coreActivityHistory.clear();corePeakKhz.clear();freqActivityHistory.clear();historySource="";updateStatus();render(true);refresh();}
    private void chooseMode(){String[] a={"Standard — no extra permission","ADB diagnostics — DUMP permission","Shizuku — ADB shell access"};dialog("CPU access").setSingleChoiceItems(a,root?-1:mode,(d,i)->{root=false;mode=i;prefs.edit().putInt("cpuMode",i).apply();d.dismiss();if(i!=2)shizuku.disconnect();else shizuku.connect(false);resetCpu();if(i==1)adbHelp();if(i==2)shizukuHelp();}).setNegativeButton("Cancel",null).show();}
    private void adbHelp(){String command="adb shell pm grant org.widelogic.droidtask android.permission.DUMP";dialog("ADB diagnostics").setMessage((monitor.dumpAllowed()?"Permission granted.\n\n":"Enable Developer options and USB debugging; connect to a trusted computer and run:\n\n")+command+"\n\nThis grants diagnostic access, not root. CPU info depends on Android and may be cached. Revoke with pm revoke instead of pm grant.").setNeutralButton("Copy command",(d,w)->{android.content.ClipboardManager cb=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);cb.setPrimaryClip(ClipData.newPlainText("ADB command",command));toast("Command copied");}).setPositiveButton("Refresh",(d,w)->refresh()).show();}
    private void shizukuHelp(){dialog("Shizuku (no ROOT)").setMessage(shizuku.status()+"\n\nInstall Shizuku, start it using Wireless debugging (Android 11+) or ADB from a computer, then grant Droid Task Manager access. Only shell UID 2000 is accepted. Device restrictions still apply. Monitoring only; app management uses Android settings.").setNeutralButton("Open Shizuku",(d,w)->{Intent i=getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api");if(i!=null)launch(i);else toast("Install Shizuku from its official GitHub releases");}).setPositiveButton("Connect / authorize",(d,w)->{shizuku.connect(true);refresh();}).setNegativeButton("Close",null).show();}
    private void chooseHistory(){int[] values={1,5,15,60};String[] a={"1 minute","5 minutes","15 minutes","60 minutes"};int checked=0;for(int i=0;i<values.length;i++)if(values[i]==historyMinutes)checked=i;dialog("CPU history").setSingleChoiceItems(a,checked,(d,i)->{historyMinutes=values[i];prefs.edit().putInt("historyMinutes",historyMinutes).apply();d.dismiss();render(true);}).setNegativeButton("Cancel",null).show();}
    private void settings(){String[] opts={"Theme: "+prefs.getString("theme","System"),"Refresh: "+interval/1000+" seconds","CPU access: "+(root?"ROOT":modeName()),"CPU history: "+historyMinutes+" min", "Usage access",root?"Disable legacy ROOT mode":"Legacy ROOT mode (optional)","About"};dialog("Settings").setItems(opts,(d,i)->{switch(i){case 0->chooseTheme();case 1->chooseInterval();case 2->chooseMode();case 3->chooseHistory();case 4->launch(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));case 5->toggleRoot();case 6->dialog("Droid Task Manager 1.4.0").setMessage("Local system monitor. No Internet permission, analytics or remote services.\n\nStandard, ADB diagnostics and Shizuku shell monitoring; legacy ROOT remains optional. N/A indicates inaccessible measurements. CPU frequency is not load. Diagnostic process CPU is approximate.\n\nAndroid 8.0+ · Java 17 · WideLogic namespace").setPositiveButton("OK",null).show();}}).show();}
    private void chooseTheme(){String[] a={"System","Light","Dark"};dialog("Appearance").setSingleChoiceItems(a,Arrays.asList(a).indexOf(prefs.getString("theme","System")),(d,i)->{prefs.edit().putString("theme",a[i]).apply();d.dismiss();build();}).setNegativeButton("Cancel",null).show();}
    private void chooseInterval(){int[] values={1000,2000,5000,10000};String[] a={"1 second","2 seconds","5 seconds","10 seconds (low resource)"};int n=0;for(int i=0;i<values.length;i++)if(values[i]==interval)n=i;dialog("Sampling interval").setSingleChoiceItems(a,n,(d,i)->{interval=values[i];prefs.edit().putInt("interval",interval).apply();d.dismiss();updateStatus();refresh();}).setNegativeButton("Cancel",null).show();}
    private void toggleRoot(){if(root){root=false;if(mode==2)shizuku.connect(false);sample=null;cpuHistory.clear();coreHistory.clear();coreActivityHistory.clear();corePeakKhz.clear();freqActivityHistory.clear();render(true);updateStatus();refresh();return;}dialog("Enable ROOT mode?").setMessage("Uses the existing su service to read system processes and, after separate confirmation, stop selected apps. System UID processes are protected. Grant Superuser access in your ROOT manager first (Magisk / KernelSU). Grant only if you trust this application. Root mode resets when the app is restarted.").setNegativeButton("Cancel",null).setPositiveButton("Check root",(d,w)->{status.setText("Checking root…");worker.execute(()->{RootShell.Result r=RootShell.run("id -u",15);handler.post(()->{if(isDestroyed())return;root=r.ok()&&r.text().trim().equals("0");if(root)shizuku.disconnect();sample=null;cpuHistory.clear();coreHistory.clear();coreActivityHistory.clear();corePeakKhz.clear();freqActivityHistory.clear();toast(root?"ROOT enabled":"ROOT unavailable or denied. Check Superuser permission in your ROOT manager.");updateStatus();render(true);refresh();});});}).show();}
    private void processDialog(DeviceMonitor.Row r){List<String> items=new ArrayList<>();if(r.pkg()!=null&&r.uid()>=0&&r.uid()/100000==android.os.Process.myUid()/100000)items.add("Application info / Force stop");if(root&&r.start()>=0&&r.uid()>=10000&&r.uid()!=android.os.Process.myUid()&&r.uid()/100000==android.os.Process.myUid()/100000&&isUserApp(r.pkg()))items.add("Terminate process (SIGTERM)");if(items.isEmpty()){dialog(r.name()).setMessage("PID "+r.pid()+"\nUID "+r.uid()+"\nNo permitted management actions.").setPositiveButton("OK",null).show();return;}dialog(r.name()).setItems(items.toArray(new String[0]),(d,i)->{if(items.get(i).startsWith("Application"))appDialog(r.name(),r.pkg());else confirm("Terminate PID "+r.pid()+"?",()->{if(root)rootAction(()->DeviceMonitor.terminate(r));});}).setNegativeButton("Cancel",null).show();}
    private boolean isUserApp(String pkg){if(pkg==null)return false;try{return (getPackageManager().getApplicationInfo(pkg,0).flags&android.content.pm.ApplicationInfo.FLAG_SYSTEM)==0;}catch(Exception e){return false;}}
    private void appDialog(String name,String pkg){List<String> choices=new ArrayList<>(Arrays.asList("Open application","Android application info / Force stop"));boolean self=pkg.equals(getPackageName());boolean system=true;try{system=(getPackageManager().getApplicationInfo(pkg,0).flags&android.content.pm.ApplicationInfo.FLAG_SYSTEM)!=0;}catch(Exception ignored){}if(root&&!self&&!system)choices.add("ROOT force stop");if(!root&&!self&&Build.VERSION.SDK_INT<34)choices.add("Request background stop (legacy)");dialog(name).setItems(choices.toArray(new String[0]),(d,i)->{switch(i){case 0->{Intent intent=getPackageManager().getLaunchIntentForPackage(pkg);if(intent==null)toast("No launcher activity");else launch(intent);}case 1->launch(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+pkg)));default->{String choice=choices.get(i);confirm(choice+"?",()->{if(choice.startsWith("ROOT")){if(root)rootAction(()->DeviceMonitor.stop(pkg,android.os.Process.myUid()/100000));}else{try{((ActivityManager)getSystemService(ACTIVITY_SERVICE)).killBackgroundProcesses(pkg);toast("Request sent; Android decides whether to stop it.");}catch(Exception e){toast("Not allowed");}refresh();}});}}}).setNegativeButton("Cancel",null).show();}
    private void confirm(String title,Runnable action){dialog(title).setMessage("Unsaved work may be lost. The application may restart automatically.").setNegativeButton("Cancel",null).setPositiveButton("Stop",(d,w)->action.run()).show();}
    private void rootAction(Callable<RootShell.Result> task){worker.execute(()->{RootShell.Result r;try{r=task.call();}catch(Exception e){r=new RootShell.Result(-1,e.toString());}final RootShell.Result result=r;handler.post(()->{if(!isDestroyed()){toast(result.ok()?"Command accepted; refreshing":"Failed: "+result.code()+" "+result.text());refresh();}});});}
    private void launch(Intent i){try{startActivity(i);}catch(Exception e){toast("This setting is unavailable on your device");}}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
}
