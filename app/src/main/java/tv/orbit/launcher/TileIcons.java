package tv.orbit.launcher;

import android.annotation.TargetApi;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import java.util.Map;
import java.util.WeakHashMap;

/** Keeps branded backgrounds unless a usable foreground can be isolated. */
final class TileIcons {
    private final Map<Drawable,Drawable> foregrounds=new WeakHashMap<>();

    Drawable get(Drawable original) {
        if(!foregrounds.containsKey(original)) {
            Drawable foreground=Build.VERSION.SDK_INT>=26?Adaptive.foreground(original):null;
            foregrounds.put(original,foreground!=null?foreground:Legacy.foreground(original));
        }
        Drawable foreground=foregrounds.get(original);
        return foreground==null?original:foreground;
    }

    static final class Legacy {
        static final int SIZE=192;

        static Drawable foreground(Drawable original) {
            Drawable.ConstantState state=original.getConstantState();
            if(state==null)return null;
            Bitmap bitmap=Bitmap.createBitmap(SIZE,SIZE,Bitmap.Config.ARGB_8888);
            boolean retained=false;
            try {
                Drawable copy=state.newDrawable().mutate();
                int width=copy.getIntrinsicWidth(),height=copy.getIntrinsicHeight();
                if(width<=0 || height<=0)return null;
                float scale=SIZE/(float)Math.max(width,height);
                int w=Math.round(width*scale),h=Math.round(height*scale);
                copy.setBounds((SIZE-w)/2,(SIZE-h)/2,(SIZE-w)/2+w,(SIZE-h)/2+h);
                copy.draw(new Canvas(bitmap));
                int[] pixels=new int[SIZE*SIZE];
                bitmap.getPixels(pixels,0,SIZE,0,0,SIZE,SIZE);
                if(!stripWhiteMatte(pixels))return null;
                bitmap.setPixels(pixels,0,SIZE,0,0,SIZE,SIZE);
                Drawable foreground=new BitmapDrawable(null,bitmap);
                retained=true;
                return foreground;
            } catch(RuntimeException unavailable) {
                return null;
            } finally {
                if(!retained)bitmap.recycle();
            }
        }

        static boolean stripWhiteMatte(int[] pixels) {
            // A plain white surround must reach all four sides, allowing transparent padding.
            int sides[]={0,SIZE-1,0,SIZE*(SIZE-1)};
            int inward[]={1,-1,SIZE,-SIZE};
            int along[]={SIZE,SIZE,1,1};
            for(int side=0;side<sides.length;side++) {
                int white=0,samples=0;
                for(int offset=SIZE/6;offset<SIZE*5/6;offset+=4) {
                    int index=sides[side]+offset*along[side];
                    for(int depth=0;depth<SIZE/3;depth++,index+=inward[side]) {
                        if((pixels[index]>>>24)<96)continue;
                        if(isWhite(pixels[index]))white++;
                        break;
                    }
                    samples++;
                }
                if(white*5<samples*4)return false;
            }

            boolean[] exterior=new boolean[pixels.length];
            int[] queue=new int[pixels.length];
            int tail=0;
            for(int i=0;i<SIZE;i++) {
                tail=visit(pixels,exterior,queue,tail,i);
                tail=visit(pixels,exterior,queue,tail,pixels.length-SIZE+i);
                tail=visit(pixels,exterior,queue,tail,i*SIZE);
                tail=visit(pixels,exterior,queue,tail,i*SIZE+SIZE-1);
            }
            // Only 4-connected exterior pixels are removed. A white mark within a colored
            // logo, such as a play triangle, is separated by the surrounding artwork.
            for(int head=0;head<tail;head++) {
                int index=queue[head],x=index%SIZE;
                if(x>0)tail=visit(pixels,exterior,queue,tail,index-1);
                if(x<SIZE-1)tail=visit(pixels,exterior,queue,tail,index+1);
                if(index>=SIZE)tail=visit(pixels,exterior,queue,tail,index-SIZE);
                if(index<pixels.length-SIZE)tail=visit(pixels,exterior,queue,tail,index+SIZE);
            }
            int white=0,painted=0,dark=0,chromatic=0;
            for(int i=0;i<pixels.length;i++) {
                int pixel=pixels[i];
                if((pixel>>>24)<160)continue;
                if(exterior[i]) {
                    white++;
                    continue;
                }
                painted++;
                int r=(pixel>>>16)&255,g=(pixel>>>8)&255,b=pixel&255;
                int most=Math.max(r,Math.max(g,b)),least=Math.min(r,Math.min(g,b));
                if(most<120)dark++;
                if(most>=120 && most-least>=35)chromatic++;
            }
            if(white<pixels.length/4 || painted<pixels.length/40 || painted>pixels.length*2/3 ||
                dark*5>painted || chromatic*3<painted)return false;
            for(int i=0;i<tail;i++)pixels[queue[i]]=0;
            return true;
        }

        private static int visit(int[] pixels,boolean[] exterior,int[] queue,int tail,int index) {
            if(exterior[index] || ((pixels[index]>>>24)>=32 && !isWhite(pixels[index])))return tail;
            exterior[index]=true;
            queue[tail]=index;
            return tail+1;
        }

        private static boolean isWhite(int pixel) {
            int r=(pixel>>>16)&255,g=(pixel>>>8)&255,b=pixel&255;
            return Math.min(r,Math.min(g,b))>=236;
        }
    }

    @TargetApi(26)
    private static final class Adaptive {
        private static final int SIZE=32;

        static Drawable foreground(Drawable original) {
            if(!(original instanceof AdaptiveIconDrawable))return null;
            AdaptiveIconDrawable adaptive=(AdaptiveIconDrawable)original;
            Drawable background=adaptive.getBackground();
            if(!(background instanceof ColorDrawable))return null;
            int color=((ColorDrawable)background).getColor();
            if(Color.alpha(color)!=255 || Color.red(color)<239 || Color.green(color)<239 || Color.blue(color)<239)
                return null;
            Drawable foreground=adaptive.getForeground();
            Drawable.ConstantState state=foreground==null?null:foreground.getConstantState();
            if(state==null)return null;
            Drawable copy=state.newDrawable().mutate();
            return visibleOnGlass(copy)?copy:null;
        }

        private static boolean visibleOnGlass(Drawable foreground) {
            // Inspect the disposable drawable once. Keep the original frame for dark
            // logos, mostly opaque layers and layers with no recognizable foreground.
            Bitmap bitmap=Bitmap.createBitmap(SIZE,SIZE,Bitmap.Config.ARGB_8888);
            try {
                foreground.setBounds(0,0,SIZE,SIZE);
                foreground.draw(new Canvas(bitmap));
                int[] pixels=new int[SIZE*SIZE];
                bitmap.getPixels(pixels,0,SIZE,0,0,SIZE,SIZE);
                int painted=0,dark=0;
                for(int pixel:pixels) {
                    if(Color.alpha(pixel)<160)continue;
                    painted++;
                    if(Math.max(Color.red(pixel),Math.max(Color.green(pixel),Color.blue(pixel)))<120)dark++;
                }
                return painted>=24 && painted<=SIZE*SIZE*3/5 && dark*5<=painted;
            } catch(RuntimeException unavailable) {
                return false;
            } finally {
                bitmap.recycle();
            }
        }
    }
}
