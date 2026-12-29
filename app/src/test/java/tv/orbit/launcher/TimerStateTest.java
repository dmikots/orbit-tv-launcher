package tv.orbit.launcher;

public final class TimerStateTest {
    static void check(boolean b,String msg) {if(!b) throw new AssertionError(msg);}
    public static void main(String[] args) {
        long now=123456;
        long end=TimerState.deadline(now,1);
        check(end==now+60000,"one minute");
        check(TimerState.badge(0,now).isEmpty(),"no timer");
        check(TimerState.badge(end,now).equals("1 мин"),"initial");
        check(TimerState.badge(end,end-1).equals("1 мин"),"round up");
        check(TimerState.badge(end,end).equals("Время вышло"),"expired");
        check(TimerState.remaining(end,end+1)==0,"late delivery");
        check(TimerState.extend(end,now)==end+5*TimerState.MINUTE,"extend active");
        check(TimerState.extend(end,end+1000)==end+1000+5*TimerState.MINUTE,"extend expired");
        check(TimerState.badge(TimerState.deadline(now,20),now).equals("20 мин"),"twenty");
        check(TimerState.shouldSignal(end,end,end,false),"signal on the deadline");
        check(TimerState.shouldSignal(end,end,end+1000,false),"signal on returning after expiry");
        check(!TimerState.shouldSignal(end,end,end+1000,true),"do not repeat a delivered signal");
        check(!TimerState.shouldSignal(end,end,end-1,false),"do not signal before expiry");
        check(!TimerState.shouldSignal(TimerState.extend(end,now),end,end+600000,false),
                "an alarm for an old deadline must not consume the new signal");
        check(!TimerState.shouldSignal(0,end,end+1000,false),"cancelled timer cannot signal");
        for(int seconds:new int[]{5,10,15,30,60}) {
            check(TimerState.popupSeconds(seconds)==seconds,"configured dismissal interval");
            long closesAt=end+seconds*1000L;
            check(TimerState.countdown(closesAt,end)==seconds,"initial popup count");
            check(TimerState.countdown(closesAt,closesAt-1)==1,"last popup second rounds up");
            check(TimerState.countdown(closesAt,closesAt)==0,"hide popup at its deadline");
            check(TimerState.countdown(closesAt,closesAt+1000)==0,"hide even after a delayed tick");
        }
        check(TimerState.popupSeconds(0)==10 && TimerState.popupSeconds(65)==10,"popup defaults");
        check(TimerState.intervalMinutes(now,TimerState.deadline(now,20))==20,"show chosen timer duration");
        try {TimerState.deadline(now,0);throw new AssertionError("zero");}
        catch(IllegalArgumentException expected) {}
        System.out.println("Timer state OK");
    }
}
