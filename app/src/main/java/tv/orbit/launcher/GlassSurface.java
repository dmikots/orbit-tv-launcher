package tv.orbit.launcher;

import android.graphics.*;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.content.res.Resources;
import android.util.LruCache;

/** One blurred backdrop shared across the shelf. Video uses its own poster, never a screen grab. */
final class GlassSurface {
    private static final int COLS=96, ROWS=54, STEP=10;
    private static final Shader.TileMode CLAMP=Shader.TileMode.CLAMP;
    private int sourceId,shade;
    private Bitmap frost;

    // Video refreshes the window on every frame. Composite the bevel once per visible style.
    private final LruCache<String,Bitmap> tiles=new LruCache<String,Bitmap>(6<<20) {
        @Override protected int sizeOf(String key,Bitmap value) { return value.getAllocationByteCount(); }
    };

    void clear() { frost=null; sourceId=0; tiles.evictAll(); }

    Drawable tile(Resources resources,Bitmap scene,int x,int y,int w,int h,int radius,int color,int transparency,int dim,boolean focused) {
        boolean tinted=scene!=null && transparency!=0 &&
            (color==CellAppearance.APP_GRID || color==CellAppearance.APP_SHELF);
        if(tinted && (frost==null || sourceId!=scene.getGenerationId() || shade!=dim)) {
            tiles.evictAll();
            frost=blur(scene,dim);
            sourceId=scene.getGenerationId();
            shade=dim;
        }
        int fill=CellAppearance.fill(color,transparency);
        int alpha=tinted && transparency==CellAppearance.DEFAULT?241:Color.alpha(fill);
        String key=(tinted?x+","+y:"flat")+":"+w+","+h+","+radius+","+fill+","+transparency+","+focused;
        Bitmap cached=tiles.get(key);
        if(cached==null) {
            Tile tile=new Tile(tinted?frost:null,x,y,w,h,radius,fill,alpha,transparency,focused);
            // Bound the allocation even for custom large widgets. Keep the direct draw fallback.
            if(w<=0 || h<=0 || (long)w*h>80000)return tile;
            try {
                cached=Bitmap.createBitmap(w*2,h*2,Bitmap.Config.ARGB_8888);
                tile.setBounds(0,0,cached.getWidth(),cached.getHeight());
                tile.draw(new Canvas(cached));
                tiles.put(key,cached);
            } catch(OutOfMemoryError unavailable) {
                tiles.evictAll();
                return tile;
            }
        }
        BitmapDrawable result=new BitmapDrawable(resources,cached);
        result.setFilterBitmap(true);
        return result;
    }

    private static Bitmap blur(Bitmap scene,int dim) {
        // Match the wallpaper's CENTER_CROP. A small separable blur runs only on scene/dim changes.
        Bitmap small=Bitmap.createBitmap(COLS,ROWS,Bitmap.Config.ARGB_8888);
        float scale=Math.max(COLS/(float)scene.getWidth(),ROWS/(float)scene.getHeight());
        float dx=(COLS-scene.getWidth()*scale)/2,dy=(ROWS-scene.getHeight()*scale)/2;
        new Canvas(small).drawBitmap(scene,null,new RectF(dx,dy,COLS-dx,ROWS-dy),new Paint(Paint.FILTER_BITMAP_FLAG));
        int[] pixels=new int[COLS*ROWS],line=new int[pixels.length];
        small.getPixels(pixels,0,COLS,0,0,COLS,ROWS);
        for(int y=0;y<ROWS;y++)for(int x=0;x<COLS;x++)
            line[y*COLS+x]=average(pixels,y*COLS,x,COLS,1);
        for(int y=0;y<ROWS;y++)for(int x=0;x<COLS;x++)
            pixels[y*COLS+x]=average(line,x,y,ROWS,COLS);
        for(int i=0;i<pixels.length;i++)
            pixels[i]=CellAppearance.frost(pixels[i],CellAppearance.APP_SHELF,CellAppearance.DEFAULT,dim)|0xff000000;
        small.setPixels(pixels,0,COLS,0,0,COLS,ROWS);
        return small;
    }

    private static int average(int[] src,int start,int pos,int count,int step) {
        int r=0,g=0,b=0;
        for(int i=-2;i<=2;i++) {
            int pixel=src[start+Math.max(0,Math.min(count-1,pos+i))*step];
            r+=Color.red(pixel);g+=Color.green(pixel);b+=Color.blue(pixel);
        }
        return Color.rgb(r/5,g/5,b/5);
    }

    private static final class Tile extends Drawable {
        private final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        private final Shader surface,light,sides,rim,corner,edgeLight;
        private final int fill,opacity,w,h,radius;
        private int alpha=255;

        Tile(Bitmap frost,int x,int y,int w,int h,int radius,int fill,int opacity,int transparency,boolean focused) {
            this.w=w;this.h=h;this.radius=radius;this.fill=fill;this.opacity=opacity;
            int center=fill;
            if(frost!=null) {
                Matrix matrix=new Matrix();
                matrix.setScale(STEP,STEP);
                matrix.postTranslate(-x,-y);
                // Bend the backdrop toward the centre while the video underneath stays at 1:1.
                matrix.postScale(1.13f,1.13f,w*.5f,h*.5f);
                surface=new BitmapShader(frost,CLAMP,CLAMP);
                surface.setLocalMatrix(matrix);
                center=frost.getPixel(Math.max(0,Math.min(COLS-1,(x+w/2)/STEP)),
                    Math.max(0,Math.min(ROWS-1,(y+h/2)/STEP)));
            } else surface=null;
            int glint=CellAppearance.highlight(center);
            int strength=CellAppearance.fade(focused?0xc9000000:0xff000000,transparency)>>>24;
            light=new LinearGradient(0,0,0,h,tones(glint,strength,97,62,37,17,0,0,8,19,45),
                new float[]{0,.035f,.09f,.16f,.29f,.69f,.83f,.95f,1},CLAMP);
            float edge=Math.min(.25f,16f/w);
            sides=new LinearGradient(0,0,w,0,tones(glint,strength,28,10,0,0,10,28),
                new float[]{0,edge*.4f,edge,1-edge,1-edge*.4f,1},CLAMP);
            corner=new RadialGradient(0,0,Math.min(w,h)*.52f,tones(glint,strength,47,10,0),
                new float[]{0,.47f,1},CLAMP);
            rim=new LinearGradient(0,0,0,h,tones(glint,strength,191,85,24,10,12,39,89),
                new float[]{0,.035f,.13f,.32f,.7f,.92f,1},CLAMP);
            edgeLight=new LinearGradient(0,0,w,h,tones(glint,strength,198,66,0,0,42,162),
                new float[]{0,.13f,.36f,.61f,.87f,1},CLAMP);
        }
        private static int[] tones(int color,int strength,int... levels) {
            for(int i=0;i<levels.length;i++)
                levels[i]=(color&0xffffff)|(levels[i]*strength/255<<24);
            return levels;
        }

        @Override public void draw(Canvas c) {
            Rect b=getBounds();
            int state=c.save();
            c.translate(b.left,b.top);
            c.scale(b.width()/(float)w,b.height()/(float)h);
            brush.setStyle(Paint.Style.FILL);
            brush.setColor(fill);
            brush.setShader(surface);
            brush.setAlpha(opacity*alpha/255);
            c.drawRoundRect(0,0,w,h,radius,radius,brush);
            brush.setAlpha(alpha);
            brush.setShader(light);
            c.drawRoundRect(0,0,w,h,radius,radius,brush);
            brush.setShader(sides);
            c.drawRoundRect(0,0,w,h,radius,radius,brush);
            brush.setShader(corner);
            c.drawRoundRect(0,0,w,h,radius,radius,brush);
            c.save();
            c.rotate(180,w*.5f,h*.5f);
            c.drawRoundRect(0,0,w,h,radius,radius,brush);
            c.restore();
            brush.setShader(rim);
            brush.setStrokeWidth(1);
            brush.setStyle(Paint.Style.STROKE);
            c.drawRoundRect(.5f,.5f,w-.5f,h-.5f,radius-.5f,radius-.5f,brush);
            brush.setShader(edgeLight);
            c.drawRoundRect(.5f,.5f,w-.5f,h-.5f,radius-.5f,radius-.5f,brush);
            c.restoreToCount(state);
        }
        @Override public void setAlpha(int value) { alpha=value;invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter filter) { brush.setColorFilter(filter);invalidateSelf(); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
