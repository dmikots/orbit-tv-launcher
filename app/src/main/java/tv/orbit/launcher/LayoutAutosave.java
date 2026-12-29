package tv.orbit.launcher;

/** Publishes a detached snapshot of an accepted edit. */
final class LayoutAutosave {
    static Layout accepted(Layout saved,Layout working,boolean temporary) {
        if(temporary || working==null || saved.encode().equals(working.encode()))return null;
        return working.copy();
    }
}
