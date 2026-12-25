package org.widelogic.droidtask;
import java.util.*;
public final class AppResourcesTest {
    private static int n;
    private static void check(boolean b){n++;if(!b)throw new AssertionError("Assertion "+n);}
    public static void main(String[] args){
        Map<Integer,AppResources.Usage> u=new HashMap<>();
        AppResources.mergeUsage(u,10001,12.5,1024);
        AppResources.mergeUsage(u,10001,7.5,2048);
        AppResources.mergeUsage(u,10002,0,0);
        AppResources.mergeUsage(u,10003,Double.NaN,-1);
        check(AppResources.cpu(u,10001)==20);
        check(AppResources.memory(u,10001)==3072);
        check(AppResources.cpu(u,10002)==0);
        check(Double.isNaN(AppResources.cpu(u,10003)));
        check(Double.isNaN(AppResources.cpu(u,10004)));
        check(AppResources.memory(u,10004)==-1);
        check(AppResources.memory(u,10002)==0);
        AppResources.mergeUsage(u,10001,Double.NaN,512);
        check(Double.isNaN(AppResources.cpu(u,10001)));
        check(AppResources.memory(u,10001)==3584);
        AppResources.mergeUsage(u,10002,1,-1);
        check(AppResources.memory(u,10002)==-1);
        AppResources.mergeUsage(u,10005,80,10);
        AppResources.mergeUsage(u,10005,30,20);
        check(AppResources.cpu(u,10005)==100);
        Map<Integer,AppResources.Traffic> t=new HashMap<>();
        AppResources.mergeTraffic(t,10001,100,200);
        AppResources.mergeTraffic(t,10001,300,50);
        AppResources.mergeTraffic(t,10002,0,0);
        AppResources.mergeTraffic(t,-1,999,999);
        AppResources.mergeTraffic(t,10003,-1,5);
        check(t.get(10001).rx()==400);
        check(t.get(10001).tx()==250);
        check(AppResources.traffic(t,10001)==650);
        check(AppResources.traffic(t,10002)==0);
        check(AppResources.traffic(t,10003)==-1);
        check(!t.containsKey(-1));
        check(AppResources.traffic(t,10004)==-1);
        check(AppResources.add(Long.MAX_VALUE,1)==Long.MAX_VALUE);
        check(AppResources.add(-1,5)==-1);
        List<Integer> ids=new ArrayList<>(Arrays.asList(10003,10002,10001));
        ids.sort((a,b)->AppResources.compareLong(AppResources.traffic(t,a),AppResources.traffic(t,b)));
        check(ids.equals(Arrays.asList(10001,10002,10003)));
        List<Double> cpu=new ArrayList<>(Arrays.asList(Double.NaN,0.0,12.0,4.0));
        cpu.sort(AppResources::compareCpu);
        check(cpu.equals(Arrays.asList(12.0,4.0,0.0,Double.NaN)));
        check(AppResources.compareCpu(Double.POSITIVE_INFINITY,0)>0);
        check(AppResources.compareLong(-1,0)>0);
        check(AppResources.compareLong(5,5)==0);
        check(AppResources.compareLong(Long.MAX_VALUE,1)<0);
        System.out.println("PASS: "+n+" UID resource assertions");
    }
}
