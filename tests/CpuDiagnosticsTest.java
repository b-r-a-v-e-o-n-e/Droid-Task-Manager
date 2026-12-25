package org.widelogic.droidtask;
import java.util.*;
public final class CpuDiagnosticsTest {
    private static int n;
    private static void check(boolean ok){n++;if(!ok)throw new AssertionError("Assertion "+n);}
    public static void main(String[] args){
        String raw="Load: 0.1 / 0.2 / 0.3\nCPU usage from 2500ms to 1000ms ago:\n  125% 123/com.example.app: 100% user + 25% kernel\n +0.4% 456/com.example.app:worker: 0.4% user\n -3% 222/removed: 3% user\n    80% 555/thread: 80% user\n 0% 333/idle: 0% user\n20.5% TOTAL: 17% user + 3.5% kernel\n";
        CpuDiagnostics.Dump d=CpuDiagnostics.dump(raw,4);
        check(d.total()==20.5);check(d.window().contains("2500ms"));check(d.processes().size()==3);check(d.processes().get(123).share()==31.25);check(d.processes().get(456).name().equals("com.example.app:worker"));check(d.processes().get(456).share()==0.1);check(d.processes().get(333).share()==0);check(!d.processes().containsKey(222));check(!d.processes().containsKey(555));
        check(Double.isNaN(CpuDiagnostics.dump("Permission Denial",4).total()));check(CpuDiagnostics.dump("  10% 12/example: 10% user",4).processes().isEmpty());check(Double.isNaN(CpuDiagnostics.dump("101% TOTAL: 101% user",4).total()));check(CpuDiagnostics.dump(raw,0).processes().isEmpty());
        Map<Integer,Metrics.Cpu> a=CpuDiagnostics.cores("cpu 1 0 0 9\ncpu0 10 0 0 90\ncpu1 20 0 0 80\ncpu2 invalid\ncpu999 1 2 3 4\n");
        Map<Integer,Metrics.Cpu> b=CpuDiagnostics.cores("cpu0 40 0 0 160\ncpu1 70 0 0 130\n");
        check(a.size()==2);check(Metrics.cpuPercent(a.get(0),b.get(0))==30);check(Metrics.cpuPercent(a.get(1),b.get(1))==50);check(Double.isNaN(Metrics.cpuPercent(a.get(0),a.get(0))));
        Map<Integer,Long> f=CpuDiagnostics.frequencies("0 1200000\n1 800000\n2 -1\n3 not-readable\n-1 200\n999 50\n");check(f.size()==2);check(f.get(0)==1200000);check(f.get(1)==800000);check(!f.containsKey(2));
        check(Double.isNaN(CpuDiagnostics.ownPercent(-1,200,1000,4)));check(CpuDiagnostics.ownPercent(100,300,1000,4)==5);check(Double.isNaN(CpuDiagnostics.ownPercent(300,100,1000,4)));check(Double.isNaN(CpuDiagnostics.ownPercent(100,300,0,4)));check(Double.isNaN(CpuDiagnostics.ownPercent(100,300,1000,0)));check(CpuDiagnostics.ownPercent(0,10000,1000,4)==100);check(CpuDiagnostics.relative(500,1000)==50);check(CpuDiagnostics.relative(1200,1000)==100);check(Double.isNaN(CpuDiagnostics.relative(0,1000)));check(Double.isNaN(CpuDiagnostics.relative(1000,0)));
        CpuDiagnostics.History h=new CpuDiagnostics.History();h.add(100000,15);h.add(110000,25);h.add(120000,Double.NaN);List<Double> w=h.window(130000,60000,2000);check(w.size()==15);check(w.contains(15.0));check(w.contains(25.0));check(w.stream().filter(Double::isFinite).count()==2);check(Double.isNaN(w.get(w.size()-1)));h.add(4000000,40);check(!h.window(4000000,3600000,2000).contains(15.0));check(h.window(4000000,3600000,2000).contains(40.0));h.clear();check(h.window(4000000,60000,1000).stream().noneMatch(Double::isFinite));
        check(DiagnosticCommands.run("sh","-c","printf 'ok'").equals("ok"));check(DiagnosticCommands.run("sh","-c","echo denied; exit 1").isEmpty());check(DiagnosticCommands.run("sh","-c","head -c 360000 /dev/zero").isEmpty());
        System.out.println("PASS: "+n+" CPU diagnostic, history and subprocess assertions");
    }
}
