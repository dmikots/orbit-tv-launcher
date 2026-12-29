package tv.orbit.launcher;

/** Transparency changes only the alpha of decorative cell backgrounds. */
final class CellAppearance {
    static final int DEFAULT=-1;
    static final int APP_SHELF=0xc6212c3c, APP_GRID=0xba142030;
    static final int CHANNEL=0xff192534, CHANNEL_HOVER=0xff25384b, CHANNEL_FOCUS=0xff24434b;
    static final int CHANNEL_TOP=0xff0c121c, CHANNEL_CENTER=0xff111e2c, CHANNEL_BOTTOM=0xff1a2c39;
    static final int CHANNEL_TEXT=0xfff1f5fa, CHANNEL_NOTE=0xffbecbd8, CHANNEL_ACCENT=0xffa4efda;
    static final int[] OPTIONS={DEFAULT,0,25,50,75,100};

    enum Kind { APPS, CHANNELS }

    static int normalized(int percent) { return percent<0 || percent>100?DEFAULT:percent; }
    static int fill(int color,int percent) {
        if(normalized(percent)==DEFAULT)return color;
        return (color&0xffffff)|(Math.round(255*(100-percent)/100f)<<24);
    }
    static int fade(int color,int percent) {
        if(normalized(percent)==DEFAULT)return color;
        return (color&0xffffff)|(Math.round((color>>>24)*(100-percent)/100f)<<24);
    }
    static int percent(int defaultColor) { return Math.round((255-(defaultColor>>>24))*100f/255); }
}
