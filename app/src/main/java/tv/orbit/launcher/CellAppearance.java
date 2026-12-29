package tv.orbit.launcher;

/** Transparency changes only the alpha of decorative cell backgrounds. */
final class CellAppearance {
    static final int DEFAULT=-1;
    static final int APP_SHELF=0xc6212c3c, APP_GRID=0xba142030;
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
}
