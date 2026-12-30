package tv.orbit.launcher;

/** Transparency changes only the alpha of decorative cell backgrounds. */
final class CellAppearance {
    static final int DEFAULT=-1;
    static final int APP_SHELF=0xc625272a, APP_GRID=0xba25272a;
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

    /** Tint the blurred wallpaper, leaving solid, explicitly coloured and invisible cells alone. */
    static int frost(int scene,int color,int percent,int dim) {
        int base=fill(color,percent);
        if((color!=APP_SHELF && color!=APP_GRID) || percent==0 || (base>>>24)==0)return base;
        int alpha=normalized(percent)==DEFAULT?241:base>>>24;
        int light=255-dim;
        int r=(scene>>16&255)*light/255,g=(scene>>8&255)*light/255,b=(scene&255)*light/255;
        // Limit glare on bright skies without turning shadows grey.
        int gain=Math.min(62,7900/Math.max(1,Math.max(r,Math.max(g,b))));
        int luma=(r+2*g+b)/4;
        r=(2*r+luma)/3;
        g=(2*g+luma)/3;
        b=(2*b+luma)/3;
        return alpha<<24 | (28+r*gain/100)<<16 | (28+g*gain/100)<<8 | (27+b*gain/100);
    }

    /** Near-white reflections. Keep every channel within a byte on saturated backgrounds. */
    static int highlight(int center) {
        int warmth=Math.max(-14,Math.min(14,(center>>16&255)-(center&255)));
        return 0xff000000 | ((241+warmth)<<16) | (241<<8) | (241-warmth);
    }
}
