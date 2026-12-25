package org.widelogic.droidtask;

import java.util.*;
import java.util.regex.*;

/** Parsers for actual counters and Android's cached diagnostic CPU window. */
final class CpuDiagnostics {
    record Dump(double total, String window, Map<Integer, Entry> processes) {}
    record Entry(int pid, String name, double share) {}
    record Core(int id, double load, long khz) {}
    private static final Pattern TOTAL=Pattern.compile("^\\s*([0-9]+(?:\\.[0-9]+)?)%\\s+TOTAL:.*$");
    private static final Pattern PROC=Pattern.compile("^ {1,2}[+]?([0-9]+(?:\\.[0-9]+)?)%\\s+(\\d+)/(.+?):\\s.*$");
    static Dump dump(String raw,int cores){
        double total=Double.NaN; String window="Android cached sampling window"; Map<Integer,Entry> rows=new HashMap<>();
        if(raw==null||raw.contains("Permission Denial")||raw.contains("Permission denied"))return new Dump(total,window,rows);
        for(String line:raw.split("\\R")){
            if(line.startsWith("CPU usage from "))window=line.trim();
            Matcher t=TOTAL.matcher(line); if(t.matches()){double n=Double.parseDouble(t.group(1));if(n<=100)total=n;continue;}
            Matcher m=PROC.matcher(line);if(m.matches())try{int pid=Integer.parseInt(m.group(2));double v=Double.parseDouble(m.group(1));if(pid>0&&cores>0&&Double.isFinite(v))rows.put(pid,new Entry(pid,m.group(3),Math.min(100,v/cores)));}catch(NumberFormatException ignored){}
        }
        if(!Double.isFinite(total))rows.clear();
        return new Dump(total,window,rows);
    }
    static Map<Integer,Metrics.Cpu> cores(String raw){Map<Integer,Metrics.Cpu> out=new TreeMap<>();if(raw==null)return out;for(String line:raw.split("\\R")){String[] v=line.trim().split("\\s+",2);if(v.length!=2||!v[0].matches("cpu[0-9]+"))continue;try{int id=Integer.parseInt(v[0].substring(3));Metrics.Cpu cpu=Metrics.cpu("cpu "+v[1]);if(cpu!=null&&id<256)out.put(id,cpu);}catch(NumberFormatException ignored){}}return out;}
    static Map<Integer,Long> frequencies(String raw){Map<Integer,Long> out=new TreeMap<>();if(raw==null)return out;for(String line:raw.split("\\R")){String[] v=line.trim().split("\\s+");if(v.length!=2)continue;try{int id=Integer.parseInt(v[0]);long f=Long.parseLong(v[1]);if(id>=0&&id<256&&f>0)out.put(id,f);}catch(NumberFormatException ignored){}}return out;}
    static double ownPercent(long previous,long current,long millis,int cores){return previous<0||current<previous||millis<=0||cores<=0?Double.NaN:Math.min(100,100.0*(current-previous)/millis/cores);}

    static double relative(long current,long peak){return current<=0||peak<=0?Double.NaN:Math.max(0,Math.min(100,100.0*current/peak));}
    // Real elapsed timestamps; missing periods stay gaps rather than zero.
    static final class History {
        private final TreeMap<Long,Double> values=new TreeMap<>();
        void clear(){values.clear();}
        void add(long time,double value){values.put(time,value);values.headMap(time-3600000L,false).clear();while(values.size()>4000)values.pollFirstEntry();}
        List<Double> window(long now,long duration,int interval){int buckets=(int)Math.max(2,Math.min(120,duration/Math.max(1000L,interval*2L)));Double[] out=new Double[buckets];Arrays.fill(out,Double.NaN);long start=now-duration;for(Map.Entry<Long,Double> e:values.tailMap(start,true).entrySet()){if(e.getKey()>now)break;int i=(int)Math.min(buckets-1,(e.getKey()-start)*buckets/duration);out[i]=e.getValue();}return Arrays.asList(out);}
    }
}
