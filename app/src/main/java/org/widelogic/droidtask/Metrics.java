package org.widelogic.droidtask;

import java.util.*;

/** Pure Java parsers and delta calculations; no fabricated measurements. */
public final class Metrics {
    private Metrics() {}
    public record Cpu(long total, long idle) {}
    public record Proc(int pid, int uid, long rssKb, String name) {}
    public record Ticks(int pid, long ticks, long start) {}
    // Ignore guest time because it is already included in user/nice counters.
    public static Cpu cpu(String line) {
        if (line == null) return null;
        String[] x = line.trim().split("\\s+");
        if (x.length < 5 || !x[0].equals("cpu")) return null;
        try {
            long total=0,idle=0;
            for(int i=1;i<Math.min(x.length,9);i++) {
                long n=Long.parseLong(x[i]); if(n<0)return null;
                total=Math.addExact(total,n); if(i==4||i==5)idle=Math.addExact(idle,n);
            }
            return new Cpu(total,idle);
        } catch(RuntimeException e){return null;}
    }
    public static double cpuPercent(Cpu a,Cpu b){
        if(a==null||b==null||b.total<=a.total||b.idle<a.idle)return Double.NaN;
        long t=b.total-a.total,i=b.idle-a.idle;
        if(i>t)return Double.NaN;
        return 100.0*(t-i)/t;
    }
    public static double percent(long used,long total){return total<=0||used<0?Double.NaN:Math.min(100,100.0*used/total);}
    public static double rate(long old,long now,long millis){return old<0||now<old||millis<=0?Double.NaN:(now-old)*1000.0/millis;}
    public static List<Proc> ps(String data){
        List<Proc> out=new ArrayList<>(); if(data==null)return out;
        for(String line:data.split("\\R")){
            String[] x=line.trim().split("\\s+",4); if(x.length!=4)continue;
            try{int pid=Integer.parseInt(x[0]),uid=Integer.parseInt(x[1]);long rss=x[2].equals("-")?-1:Long.parseLong(x[2]);if(pid>0&&uid>=0)out.add(new Proc(pid,uid,rss,x[3]));}catch(NumberFormatException ignored){}
        } return out;
    }
    // Process names may contain spaces or parentheses; split after the final parenthesis.
    public static Ticks stat(String line){
        if(line==null)return null; int l=line.indexOf('('),r=line.lastIndexOf(')'); if(l<1||r<l)return null;
        try{int pid=Integer.parseInt(line.substring(0,l).trim());String[] f=line.substring(r+1).trim().split("\\s+");long ticks=Math.addExact(Long.parseLong(f[11]),Long.parseLong(f[12]));return new Ticks(pid,ticks,Long.parseLong(f[19]));}catch(RuntimeException e){return null;}
    }
    public static double processPercent(Ticks a,Ticks b,Cpu ca,Cpu cb){
        if(a==null||b==null||ca==null||cb==null||a.pid!=b.pid||a.start!=b.start||b.ticks<a.ticks||cb.total<=ca.total)return Double.NaN;
        return Math.min(100,100.0*(b.ticks-a.ticks)/(cb.total-ca.total));
    }
    public static boolean validPackage(String s){return s!=null&&s.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+");}
}
