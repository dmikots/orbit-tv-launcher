package tv.orbit.launcher;

import android.annotation.TargetApi;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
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
            Drawable prepared=Raster.prepare(foreground==null?original:foreground,foreground==null);
            foregrounds.put(original,prepared!=null?prepared:foreground);
        }
        Drawable foreground=foregrounds.get(original);
        return foreground==null?original:foreground;
    }

    static final class Raster {
        static final int SIZE=192;

        static Drawable prepare(Drawable original,boolean stripMatte) {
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
                boolean[] matte=stripMatte?findWhiteMatte(pixels):null;
                boolean inset=needsInset(pixels,matte);
                if(matte==null && !inset)return null;
                if(matte!=null) {
                    clearMatteAndSoftenEdge(pixels,matte);
                    bitmap.setPixels(pixels,0,SIZE,0,0,SIZE,SIZE);
                }
                if(inset) {
                    Bitmap centered=Bitmap.createBitmap(SIZE,SIZE,Bitmap.Config.ARGB_8888);
                    Canvas canvas=new Canvas(centered);
                    canvas.scale(.77f,.77f,SIZE/2f,SIZE/2f);
                    canvas.drawBitmap(bitmap,0,0,new Paint(Paint.FILTER_BITMAP_FLAG));
                    return new BitmapDrawable(null,centered);
                }
                retained=true;
                return new BitmapDrawable(null,bitmap);
            } catch(RuntimeException unavailable) {
                return null;
            } finally {
                if(!retained)bitmap.recycle();
            }
        }

        private static boolean needsInset(int[] pixels,boolean[] matte) {
            int left=SIZE, top=SIZE, right=-1, bottom=-1, painted=0;
            for(int y=0;y<SIZE;y++)for(int x=0;x<SIZE;x++) {
                int index=y*SIZE+x;
                if((matte!=null && matte[index]) || (pixels[index]>>>24)<128)continue;
                left=Math.min(left,x);
                top=Math.min(top,y);
                right=Math.max(right,x);
                bottom=Math.max(bottom,y);
                painted++;
            }
            int width=right-left+1,height=bottom-top+1;
            // Only artwork that occupies most of the icon canvas needs extra breathing room.
            // Small marks and sparse silhouettes retain their original bounds.
            return Math.max(width,height)>=SIZE*.82f && Math.min(width,height)>=SIZE*.60f
                && painted>=SIZE*SIZE*.25f;
        }

        private static boolean[] findWhiteMatte(int[] pixels) {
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
                if(white*5<samples*4)return null;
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
                dark*5>painted || chromatic*3<painted)return null;
            return exterior;
        }

        private static void clearMatteAndSoftenEdge(int[] pixels,boolean[] exterior) {
            int[] source=pixels.clone();
            for(int index=0;index<pixels.length;index++) {
                if(exterior[index]) {
                    pixels[index]=0;
                    continue;
                }
                int pixel=source[index],alpha=pixel>>>24;
                if(alpha<160 || isWhite(pixel))continue;
                int x=index%SIZE,y=index/SIZE;
                if(touchesMatte(exterior,x,y))pixels[index]=unblendWhite(source,exterior,x,y,pixel,alpha);
            }
        }

        private static boolean touchesMatte(boolean[] exterior,int x,int y) {
            // Only the two pixels next to the connected exterior can carry its white fringe.
            for(int i=Math.max(0,y-2);i<=Math.min(SIZE-1,y+2);i++) {
                for(int j=Math.max(0,x-2);j<=Math.min(SIZE-1,x+2);j++) {
                    if(exterior[i*SIZE+j])return true;
                }
            }
            return false;
        }

        private static int unblendWhite(int[] source,boolean[] exterior,int x,int y,int pixel,int alpha) {
            int red=255-((pixel>>>16)&255),green=255-((pixel>>>8)&255),blue=255-(pixel&255);
            int result=pixel,bestStrength=0;
            for(int i=Math.max(0,y-3);i<=Math.min(SIZE-1,y+3);i++) {
                for(int j=Math.max(0,x-3);j<=Math.min(SIZE-1,x+3);j++) {
                    int index=i*SIZE+j,solid=source[index];
                    if(exterior[index] || (solid>>>24)<245)continue;
                    int r=255-((solid>>>16)&255),g=255-((solid>>>8)&255),b=255-(solid&255);
                    int strength=r*r+g*g+b*b;
                    if(strength<=bestStrength)continue;
                    // The RGB difference from white must match a fractional coverage of the
                    // nearby ink. Move the white contribution from the color to transparency.
                    int coverage=(255*(red*r+green*g+blue*b)+strength/2)/strength;
                    if(coverage<=0 || coverage>=245)continue;
                    if(Math.abs(255*red-coverage*r)>18*255 ||
                       Math.abs(255*green-coverage*g)>18*255 ||
                       Math.abs(255*blue-coverage*b)>18*255)continue;
                    int opacity=(alpha*coverage+127)/255;
                    result=(opacity<<24)|(solid&0x00ffffff);
                    bestStrength=strength;
                }
            }
            return result;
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
