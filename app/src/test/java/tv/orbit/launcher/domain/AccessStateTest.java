package tv.orbit.launcher.domain;

public final class AccessStateTest {
    public static void main(String[] args) {
        long now=1_800_000_000_000L;
        String key=AccessState.key("vremya-pervyh",ServiceLink.Provider.START);
        check(!key.equals(AccessState.key("holop",ServiceLink.Provider.START)),"film isolation");
        check(!key.equals(AccessState.key("vremya-pervyh",ServiceLink.Provider.IVI)),"service isolation");
        String stored=AccessState.encode(AccessState.Mark.SUBSCRIPTION,now);
        check(AccessState.decode(stored,now)==AccessState.Mark.SUBSCRIPTION,"fresh");
        check(AccessState.decode(stored,now+AccessState.TTL-1)==AccessState.Mark.SUBSCRIPTION,"last millisecond");
        check(AccessState.decode(stored,now+AccessState.TTL)==null,"expired");
        check(AccessState.decode(stored,now-1)==null,"future timestamp");
        check(AccessState.decode("broken",now)==null,"invalid");
        check(AccessState.decode(null,now)==null,"missing");
        for(AccessState.Mark mark:AccessState.Mark.values())
            check(AccessState.decode(AccessState.encode(mark,now),now)==mark,"round trip");
        AccessState.Journey j=new AccessState.Journey();
        check(!j.resumed()&&!j.canAsk(key),"no launch");
        j.launched(key);
        check(!j.resumed()&&!j.canAsk(key),"launch alone is not return");
        j.stopped();
        check(j.resumed()&&j.canAsk(key),"return after stop");
        check(!j.canAsk(AccessState.key("holop",ServiceLink.Provider.START)),"different offer");
        j.clear();
        check(!j.canAsk(key),"clear");
        System.out.println("Access state OK");
    }
    private static void check(boolean value,String message) {
        if(!value) throw new AssertionError(message);
    }
}
