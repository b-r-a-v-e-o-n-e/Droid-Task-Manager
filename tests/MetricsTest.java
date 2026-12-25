import org.widelogic.droidtask.Metrics;
import java.util.*;
public class MetricsTest {
    static int checks;
    static void check(boolean b,String why){checks++;if(!b)throw new AssertionError(why);}
    static void eq(double a,double b,String why){check(Math.abs(a-b)<0.00001,why+": "+a+" != "+b);}
    public static void main(String[] args){
        var a=Metrics.cpu("cpu 100 20 30 400 50 10 5 5 0 0");var b=Metrics.cpu("cpu 130 20 40 440 60 15 10 5 5 5");
        check(a.total()==620,"CPU total");check(a.idle()==450,"idle + iowait");eq(Metrics.cpuPercent(a,b),50,"CPU delta ignores guest counters");
        check(Metrics.cpu("cpu0 1 2 3 4")==null,"aggregate only");check(Metrics.cpu("cpu 1 bad 3 4")==null,"invalid field");check(Metrics.cpu("cpu 1 -2 3 4")==null,"negative counter");check(Metrics.cpu("cpu 1 2")==null,"short data");check(Metrics.cpu(null)==null,"missing cpu");check(Double.isNaN(Metrics.cpuPercent(a,a)),"same tick");check(Double.isNaN(Metrics.cpuPercent(b,a)),"reset");check(Double.isNaN(Metrics.cpuPercent(null,b)),"first sample");check(Double.isNaN(Metrics.cpuPercent(new Metrics.Cpu(100,20),new Metrics.Cpu(110,40))),"impossible delta");
        eq(Metrics.rate(100,2100,2000),1000,"network delta");check(Double.isNaN(Metrics.rate(-1,2000,1000)),"unsupported counter");check(Double.isNaN(Metrics.rate(100,50,1000)),"counter reset");check(Double.isNaN(Metrics.rate(0,10,0)),"zero elapsed");eq(Metrics.rate(5,5,1000),0,"zero network traffic");eq(Metrics.percent(3,4),75,"ram");check(Double.isNaN(Metrics.percent(1,0)),"missing denominator");eq(Metrics.percent(120,100),100,"clamp");
        var rows=Metrics.ps("PID UID RSS NAME\n 1 0 128 init\n 45 10001 2048 com.example:worker\n 48 10002 - weird name\n bad 0 10 invalid\n 0 0 10 invalid\n");check(rows.size()==3,"ps rows");check(rows.get(1).rssKb()==2048,"ps rss");check(rows.get(2).rssKb()==-1,"unknown RSS");check(rows.get(2).name().equals("weird name"),"spaces in name");check(Metrics.ps(null).isEmpty(),"no ps data");
        String[] f=new String[23];Arrays.fill(f,"0");f[0]="S";f[11]="10";f[12]="20";f[19]="123";var t=Metrics.stat("45 (odd ) name) "+String.join(" ",f));check(t.pid()==45&&t.ticks()==30&&t.start()==123,"proc stat parentheses");check(Metrics.stat("45 (bad) S 1")==null,"truncated stat");check(Metrics.stat(null)==null,"missing stat");var next=new Metrics.Ticks(45,40,123);eq(Metrics.processPercent(t,next,a,b),10,"process system capacity");check(Double.isNaN(Metrics.processPercent(t,new Metrics.Ticks(45,40,999),a,b)),"PID reused");check(Double.isNaN(Metrics.processPercent(t,new Metrics.Ticks(46,40,123),a,b)),"wrong PID");check(Double.isNaN(Metrics.processPercent(t,new Metrics.Ticks(45,10,123),a,b)),"tick reset");check(Double.isNaN(Metrics.processPercent(t,next,a,a)),"zero total delta");
        check(Metrics.validPackage("org.example.app"),"package accepted");for(String x:new String[]{"a;id","a.b;id","a.b $(id)","../a","a..b","-a.b","a.b\n","","a.b/c"})check(!Metrics.validPackage(x),"reject unsafe pkg "+x);check(!Metrics.validPackage(null),"null package");
        System.out.println("PASS: "+checks+" core assertions");
    }
}
