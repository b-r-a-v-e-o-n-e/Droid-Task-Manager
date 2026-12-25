package org.widelogic.droidtask;

/** A manifest match is evidence of a candidate, not proof of actual boot execution. */
final class StartupPolicy {
    enum State {
        CANDIDATE("Boot candidate"), STOPPED("App stopped"), DISABLED("App disabled"),
        NO_PERMISSION("Boot permission not granted"), NO_ENABLED_MATCH("No enabled receiver match"),
        NO_MATCH("No visible boot receiver");
        final String label;
        State(String label){this.label=label;}
    }
    static State state(boolean enabled,boolean stopped,boolean permission,int declared,int runnable){
        if(!enabled)return State.DISABLED;
        if(declared<=0)return State.NO_MATCH;
        if(!permission)return State.NO_PERMISSION;
        if(runnable<=0)return State.NO_ENABLED_MATCH;
        if(stopped)return State.STOPPED;
        return State.CANDIDATE;
    }
    static boolean visible(boolean system,boolean showSystem,int declared,boolean showAll){
        return (!system||showSystem)&&(showAll||declared>0);
    }
}
