package tv.orbit.launcher;

/** Transparency changes only the alpha of decorative cell backgrounds. */
final class CellAppearance {
    static final int DEFAULT=-1;
    static final int APP_SHELF=0xc6262922, APP_GRID=0xba262a25;
    static final int[] OPTIONS={DEFAULT,0,25,50,75,100};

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

    static int lightened(int color,int amount) {
        int red=(color>>>16)&255, green=(color>>>8)&255, blue=color&255;
        return (color&0xff000000) | ((red+(255-red)*amount/100)<<16)
            | ((green+(255-green)*amount/100)<<8) | (blue+(255-blue)*amount/100);
    }
}
