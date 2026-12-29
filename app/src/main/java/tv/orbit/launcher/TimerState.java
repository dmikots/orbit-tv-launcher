package tv.orbit.launcher;

/** Monotonic deadline arithmetic, independent of Android. */
final class TimerState {
    static final long MINUTE=60_000L;
    static final int DEFAULT_POPUP_SECONDS=10;
    static long deadline(long now,int minutes) {
        if(minutes<1 || minutes>1440 || now<0) throw new IllegalArgumentException();
        return now+minutes*MINUTE;
    }
    static long extend(long end,long now) {
        long base=Math.max(end,now);
        return Math.min(base+5*MINUTE,now+1440*MINUTE);
    }
    static long remaining(long end,long now) {return Math.max(0,end-now);}
    static boolean shouldSignal(long end,long expectedEnd,long now,boolean notified) {
        return end>0 && end==expectedEnd && now>=end && !notified;
    }
    static int popupSeconds(int seconds) {
        switch(seconds) {
            case 5: case 10: case 15: case 30: case 60: return seconds;
            default: return DEFAULT_POPUP_SECONDS;
        }
    }
    static int countdown(long deadline,long now) {
        return (int)((remaining(deadline,now)+999)/1000);
    }
    static int intervalMinutes(long start,long deadline) {
        return (int)Math.max(1,Math.min(1440,(remaining(deadline,start)+MINUTE-1)/MINUTE));
    }
    static String badge(long end,long now) {
        if(end<=0) return "";
        long remaining=remaining(end,now);
        if(remaining==0) return "Время вышло";
        return ((remaining+MINUTE-1)/MINUTE)+" мин";
    }
    private TimerState() {}
}
