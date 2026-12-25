package org.widelogic.droidtask;

public final class StartupPolicyTest {
    private static int n;
    private static void check(boolean ok){n++;if(!ok)throw new AssertionError("Startup assertion "+n);}
    public static void main(String[] args){
        check(StartupPolicy.state(true,false,true,1,1)==StartupPolicy.State.CANDIDATE);
        check(StartupPolicy.state(true,true,true,1,1)==StartupPolicy.State.STOPPED);
        check(StartupPolicy.state(false,false,true,1,1)==StartupPolicy.State.DISABLED);
        check(StartupPolicy.state(true,false,false,1,1)==StartupPolicy.State.NO_PERMISSION);
        check(StartupPolicy.state(true,false,true,1,0)==StartupPolicy.State.NO_ENABLED_MATCH);
        check(StartupPolicy.state(true,false,true,0,0)==StartupPolicy.State.NO_MATCH);
        check(StartupPolicy.state(true,false,false,0,0)==StartupPolicy.State.NO_MATCH);
        check(StartupPolicy.state(false,true,false,0,0)==StartupPolicy.State.DISABLED);
        check(StartupPolicy.visible(false,false,1,false));
        check(!StartupPolicy.visible(false,false,0,false));
        check(StartupPolicy.visible(false,false,0,true));
        check(!StartupPolicy.visible(true,false,1,true));
        check(StartupPolicy.visible(true,true,1,false));
        check(!StartupPolicy.visible(true,true,0,false));
        check(StartupPolicy.visible(true,true,0,true));
        System.out.println("PASS: "+n+" startup state and filter assertions");
    }
}
