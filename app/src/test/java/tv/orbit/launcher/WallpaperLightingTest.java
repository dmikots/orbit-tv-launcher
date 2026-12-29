package tv.orbit.launcher;

public final class WallpaperLightingTest {
    public static void main(String[] args) {
        Layout layout=new Layout();
        int[] alphas={10,54,97};
        for(int level=0;level<alphas.length;level++) {
            layout.dim=level;
            int color=WallpaperLighting.homeDim(layout.copy().dim);
            assert (color&0xffffff)==0;
            assert color>>>24==alphas[level];
        }
        assert WallpaperLighting.captionOpacity(1_000)==1f;
        assert WallpaperLighting.captionOpacity(320)==1f;
        assert WallpaperLighting.captionOpacity(160)==.5f;
        assert WallpaperLighting.captionOpacity(80)<.5f;
        assert WallpaperLighting.captionOpacity(0)==0f;
        assert WallpaperLighting.captionOpacity(-1)==0f;
        assert WallpaperLighting.leftShadeOpacity(0f,.5f)==1f;
        assert WallpaperLighting.leftShadeOpacity(.5f,.5f)==.5f;
        assert WallpaperLighting.leftShadeOpacity(.8f,.5f)<.2f;
        assert WallpaperLighting.leftShadeOpacity(1f,.5f)==0f;
        assert WallpaperLighting.leftShadeOpacity(0f,0f)==0f;
        assert WallpaperLighting.leftShadeOpacity(0f,1f)==0f;
        System.out.println("WallpaperLightingTest passed");
    }
}
