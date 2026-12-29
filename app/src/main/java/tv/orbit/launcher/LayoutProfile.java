package tv.orbit.launcher;

/** A local preset stores only the display configuration, without the private wallpaper. */
final class LayoutProfile {
    static Layout capture(Layout draft){
        Layout profile=draft.copy();
        profile.photo="";
        if(profile.wallpaper==4)profile.wallpaper=3;
        return profile;
    }
}
