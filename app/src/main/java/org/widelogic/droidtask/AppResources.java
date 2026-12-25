package org.widelogic.droidtask;

import java.util.*;

/** UID-based aggregation and ordering, independent of Android APIs. */
final class AppResources {
    record Usage(double cpu, long memoryKb) {}
    record Traffic(long rx, long tx) {
        long total() { return add(rx, tx); }
    }
    private AppResources() {}
    static long add(long a, long b) {
        if (a < 0 || b < 0) return -1;
        return a > Long.MAX_VALUE - b ? Long.MAX_VALUE : a + b;
    }
    static void mergeUsage(Map<Integer, Usage> values, int uid, double cpu, long memoryKb) {
        Usage next = new Usage(Double.isFinite(cpu) && cpu >= 0 ? cpu : Double.NaN, memoryKb < 0 ? -1 : memoryKb);
        values.merge(uid, next, (a,b) -> new Usage(
            Double.isFinite(a.cpu()) && Double.isFinite(b.cpu()) ? Math.min(100, a.cpu()+b.cpu()) : Double.NaN,
            add(a.memoryKb(), b.memoryKb())));
    }
    static void mergeTraffic(Map<Integer, Traffic> values, int uid, long rx, long tx) {
        if (uid < 0 || rx < 0 || tx < 0) return;
        values.merge(uid, new Traffic(rx,tx), (a,b) -> new Traffic(add(a.rx(),b.rx()),add(a.tx(),b.tx())));
    }
    static double cpu(Map<Integer, Usage> values, int uid) {
        Usage u=values.get(uid); return u==null?Double.NaN:u.cpu();
    }
    static long memory(Map<Integer, Usage> values, int uid) {
        Usage u=values.get(uid); return u==null?-1:u.memoryKb();
    }
    static long traffic(Map<Integer, Traffic> values, int uid) {
        Traffic t=values.get(uid); return t==null?-1:t.total();
    }
    // Unknown values follow all measured values, including zero.
    static int compareCpu(double a,double b) {
        return Double.compare(Double.isFinite(b)&&b>=0?b:-1, Double.isFinite(a)&&a>=0?a:-1);
    }
    static int compareLong(long a,long b) { return Long.compare(b<0?-1:b,a<0?-1:a); }
}
