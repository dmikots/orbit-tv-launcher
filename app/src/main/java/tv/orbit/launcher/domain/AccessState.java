package tv.orbit.launcher.domain;

/** Explicit household answers for one film and one service. No playback inference. */
public final class AccessState {
    private AccessState() {}
    public static final long TTL=30L*24*60*60*1000;

    public enum Mark {
        SUBSCRIPTION("По подписке"), FREE("Бесплатно"),
        EXTRA("Отдельная плата"), LOGIN("Нужен вход");
        public final String label;
        Mark(String label) { this.label=label; }
    }

    public static String key(String film,ServiceLink.Provider provider) {
        return "access:"+film+":"+provider.name();
    }
    public static String encode(Mark mark,long now) {
        if(mark==null || now<0) throw new IllegalArgumentException();
        return mark.name()+":"+now;
    }
    public static Mark decode(String value,long now) {
        if(value==null) return null;
        try {
            String[] parts=value.split(":",-1);
            if(parts.length!=2) return null;
            long time=Long.parseLong(parts[1]);
            if(time<0 || now<time || now-time>=TTL) return null;
            return Mark.valueOf(parts[0]);
        } catch(IllegalArgumentException ex) { return null; }
    }

    /** Lives only in the Activity. Returning never creates an answer. */
    public static final class Journey {
        private String key;
        private boolean stopped, returned;
        public void launched(String key) {
            this.key=key;
            stopped=false; returned=false;
        }
        public void stopped() { if(key!=null) stopped=true; }
        public boolean resumed() {
            if(stopped && key!=null) { returned=true; stopped=false; return true; }
            return false;
        }
        public boolean canAsk(String key) { return returned && this.key!=null && this.key.equals(key); }
        public void clear() { key=null; stopped=false; returned=false; }
    }
}
