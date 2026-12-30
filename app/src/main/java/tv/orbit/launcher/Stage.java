package tv.orbit.launcher;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.text.TextUtils;
import android.util.*;
import android.view.*;
import android.widget.*;
import java.io.IOException;
import java.io.InputStream;
import java.util.*;
import java.util.concurrent.*;

/** Only the visible controls are bound. All geometry is in 960 × 540 TV units. */
final class Stage extends FrameLayout {
    static final int BG = 0xff090c10, PANEL = 0xff141820, TILE = 0xff1a2029;
    static final int FG = 0xfff6f7fa, SUB = 0xffc7cfda, DIM = 0xffa4afbe, ON = 0xff9de8db;
    private static final Typeface BOLD = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private final LruCache<String,Bitmap> images = new LruCache<String,Bitmap>(14<<20) {
        @Override protected int sizeOf(String key, Bitmap b) { return b.getAllocationByteCount(); }
    };
    private final Set<String> missing = new HashSet<>(), queued = new HashSet<>();
    private final ExecutorService loader = Executors.newSingleThreadExecutor();
    private final ExecutorService posterLoader = Executors.newSingleThreadExecutor();
    private final ArrayList<TextView> labels = new ArrayList<>();
    private final ArrayList<ImageView> pictures = new ArrayList<>();
    private final ArrayList<View> panels = new ArrayList<>();
    private final ArrayList<Target> targets = new ArrayList<>();
    private int nLabels,nImages,nPanels,nTargets,z;
    private View target;
    private final Runnable render;
    private float scale,x0,y0;
    private LoopVideo video;
    private Bitmap lastLoopPoster,leftShade,backdrop;
    final CoverLoader covers;
    private final GlassSurface glassSurface=new GlassSurface();
    private boolean videoActive,videoUsed,loopSceneUsed;
    boolean preview;

    Stage(MainActivity context,Runnable render) {
        super(context);
        this.render = render;
        covers=new CoverLoader(context,render);
        setBackgroundColor(BG);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    final ScenicMotion motion=new ScenicMotion();
    void close() {
        motion.clear();
        if(video!=null)video.hide();
        loader.shutdownNow();
        posterLoader.shutdownNow();
        trim();
        covers.close();
    }
    void trim() {
        images.evictAll();
        lastLoopPoster=backdrop=null;
        glassSurface.clear();
        covers.trim();
    }
    void glass(int x,int y,int width,int height,int radius,int color,int transparency,int dim,boolean focused) {
        if(transparency==100)return;
        panel(x,y,width,height).setBackground(glassSurface.tile(getResources(),backdrop,x,y,width,height,radius,color,transparency,dim,focused));
    }
    void videoActive(boolean active) {
        videoActive=active;
        if(video!=null)video.active(active);
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) {
        super.onSizeChanged(w,h,oldW,oldH);
        post(render);
    }
    void begin() {
        motion.begin(); focusColor=FG; backdrop=null;
        videoUsed=false;
        loopSceneUsed=false;
        nLabels = nImages = nPanels = nTargets = z = 0;
        target = null;
        viewport(false);
    }
    void viewport(boolean small) {
        if(small) {
            previewViewport(393,114,528);
            return;
        }
        preview = false;
        float unit = Math.min(getWidth()/960f,getHeight()/540f);
        scale = unit;
        x0 = (getWidth()-960*unit)/2;
        y0 = (getHeight()-540*unit)/2;
    }
    void previewViewport(float left,float top,float width) {
        viewport(false);
        preview = true;
        x0 += left*scale;
        y0 += top*scale;
        scale *= width/960f;
    }
    private void hide(ArrayList<? extends View> views,int from) {
        for(int i=from;i<views.size();i++) {
            View v = views.get(i);
            if(v.getVisibility() == GONE) break;
            v.setVisibility(GONE);
            if (v instanceof ImageView) ((ImageView)v).setImageDrawable(null);
            if (views==panels) v.setBackground(null);
        }
    }
    void end() {
        motion.end();
        if(video!=null && !videoUsed && video.view().getVisibility()!=GONE) {
            video.hide();
            video.view().setVisibility(GONE);
        }
        if(!loopSceneUsed)lastLoopPoster=null;
        hide(labels,nLabels); hide(pictures,nImages); hide(panels,nPanels); hide(targets,nTargets);
        if (target != null && !target.isFocused()) target.requestFocus();
    }
    private <T extends View> T place(T v,float x,float y,float w,float h) {
        int left = Math.round(x0+x*scale), top = Math.round(y0+y*scale);
        int width = Math.round(x0+(x+w)*scale)-left, height = Math.round(y0+(y+h)*scale)-top;
        if (v.getParent() == null) {
            v.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            addView(v,new LayoutParams(width,height));
        }
        LayoutParams p = (LayoutParams)v.getLayoutParams();
        if(p.width!=width || p.height!=height || p.topMargin!=top || p.leftMargin!=left) {
            p.width=width; p.height=height; p.topMargin=top; p.leftMargin=left;
            v.setLayoutParams(p);
        }
        v.setVisibility(VISIBLE);
        v.setTranslationZ(++z / 256f);
        return v;
    }
    void text(String label,float x,float y,float w,float h,float size,int color,boolean bold) {
        label(label,x,y,w,h,size,color,bold,1,false);
    }
    void label(String label,float x,float y,float w,float h,float size,int color,boolean bold,int lines,boolean center) {
        if (nLabels == labels.size()) {
            TextView v = new TextView(getContext());
            v.setIncludeFontPadding(false);
            v.setEllipsize(TextUtils.TruncateAt.END);
            v.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE);
            labels.add(v);
        }
        TextView v = place(labels.get(nLabels++),x,y,w,h);
        v.setGravity((center ? Gravity.CENTER_HORIZONTAL : Gravity.LEFT) | (lines>1 ? Gravity.TOP : Gravity.CENTER_VERTICAL));
        if (v.getMaxLines()!=lines) v.setMaxLines(lines);
        v.setTypeface(bold?BOLD:Typeface.DEFAULT);
        v.setTextSize(TypedValue.COMPLEX_UNIT_PX,size*scale);
        if(v.getShadowRadius()!=0f)v.setShadowLayer(0f,0f,0f,Color.TRANSPARENT);
        if(v.getCurrentTextColor()!=color) v.setTextColor(color);
        if(!TextUtils.equals(v.getText(),label)) v.setText(label);
    }
    void textShadow(float radius,int color) {
        textShadow(radius,1f,color);
    }
    void textShadow(float radius,float offsetY,int color) {
        TextView view=labels.get(nLabels-1);
        view.setShadowLayer(radius*scale,0f,offsetY*scale,color);
    }
    void font(int style){
        TextView v=labels.get(nLabels-1);
        switch(style) {
            case 1:v.setTypeface(Typeface.DEFAULT_BOLD);break;
            case 2:v.setTypeface(Typeface.create("sans-serif-condensed",Typeface.NORMAL));break;
            case 3:v.setTypeface(Typeface.SERIF);break;
            case 4:v.setTypeface(Typeface.MONOSPACE);break;
        }
    }
    private View panel(float x,float y,float w,float h) {
        if(nPanels == panels.size()) panels.add(new View(getContext()));
        return place(panels.get(nPanels++),x,y,w,h);
    }
    void box(float x,float y,float w,float h,float r,int color) {
        shape(x,y,w,h,r,color,0,0);
    }
    void shape(float x,float y,float w,float h,float r,int color,int stroke,float thickness) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(scale*r);
        d.setColor(color);
        if(thickness>0) d.setStroke(Math.max(1,Math.round(scale*thickness)),stroke);
        panel(x,y,w,h).setBackground(d);
    }
    void shadeAtLeft(float y,float width,float height,float strength) {
        if(leftShade==null) {
            int columns=128,rows=96;
            int[] pixels=new int[columns*rows];
            for(int row=0;row<rows;row++){
                for(int column=0;column<columns;column++){
                    float x=column/(float)(columns-1),v=row/(float)(rows-1);
                    pixels[row*columns+column]=Math.round(176*WallpaperLighting.leftShadeOpacity(x,v))<<24;
                }
            }
            leftShade=Bitmap.createBitmap(pixels,columns,rows,Bitmap.Config.ARGB_8888);
        }
        BitmapDrawable shade=new BitmapDrawable(getResources(),leftShade);
        shade.setFilterBitmap(true);
        shade.setAlpha(Math.round(255*strength));
        panel(0,y,width,height).setBackground(shade);
    }
    void shade(float x,float y,float w,float h,GradientDrawable.Orientation orientation,int... colors) {
        panel(x,y,w,h).setBackground(new GradientDrawable(orientation,colors));
    }
    void roundedShade(float x,float y,float w,float h,float radius,GradientDrawable.Orientation orientation,int... colors) {
        GradientDrawable shade=new GradientDrawable(orientation,colors);
        shade.setCornerRadius(scale*radius);
        panel(x,y,w,h).setBackground(shade);
    }
    int focusColor=FG;
    void focus(float x,float y,float w,float h,float r) {
        shape(x-3,y-3,w+6,h+6,r+3,0,BG,3);
        shape(x-4,y-4,w+8,h+8,r+4,0,focusColor,2.5f);
    }
    void action(String name,float x,float y,float w,float h,boolean selected,Runnable click,Runnable longer) {
        action(name,x,y,w,h,selected,null,click,longer);
    }
    void action(String name,float x,float y,float w,float h,boolean selected,
                Runnable focus,Runnable click,Runnable longer) {
        if(preview) return;
        if (nTargets == targets.size()) {
            Target v = new Target(getContext());
            v.setFocusable(true);
            v.setFocusableInTouchMode(true);
            if(android.os.Build.VERSION.SDK_INT>=26) v.setDefaultFocusHighlightEnabled(false);
            v.setOnClickListener(it -> v.activate(false));
            targets.add(v);
        }
        Target v = place(targets.get(nTargets++),x,y,w,h);
        v.focus=focus;
        v.click=click;
        v.longer=longer;
        v.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        v.setContentDescription(name);
        v.setOnLongClickListener(longer==null ? null : it -> {v.activate(true); return true;});
        v.setLongClickable(longer!=null);
        v.setSelected(selected);
        if (selected) target=v;
    }
    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        return event.isFromSource(InputDevice.SOURCE_MOUSE) || super.dispatchTouchEvent(event);
    }
    @Override protected boolean dispatchHoverEvent(MotionEvent event) {
        return event.isFromSource(InputDevice.SOURCE_MOUSE) || super.dispatchHoverEvent(event);
    }
    @Override public boolean dispatchGenericMotionEvent(MotionEvent event) {
        return event.isFromSource(InputDevice.SOURCE_MOUSE) || super.dispatchGenericMotionEvent(event);
    }
    private static final class Target extends View {
        Runnable focus,click,longer;
        Target(Context context) { super(context); }
        void activate(boolean held) {
            if(focus!=null)focus.run();
            (held?longer:click).run();
        }
    }
    private ImageView image(float x,float y,float w,float h,float radius,boolean fit) {
        if(nImages == pictures.size()) pictures.add(new ImageView(getContext()));
        ImageView v = place(pictures.get(nImages++),x,y,w,h);
        v.setScaleType(fit ? ImageView.ScaleType.FIT_CENTER : ImageView.ScaleType.CENTER_CROP);
        v.setClipToOutline(radius>0);
        if (radius>0) {
            float px=radius*scale;
            v.setOutlineProvider(new ViewOutlineProvider(){
                @Override public void getOutline(View view,Outline out) {
                    out.setRoundRect(0,0,view.getWidth(),view.getHeight(),px);
                }
            });
        }
        return v;
    }
    void panelArt(Drawable drawable,float x,float y,float w,float h) {
        panel(x,y,w,h).setBackground(drawable);
    }
    void icon(Drawable d,float x,float y,float size) {
        if(d==null) return;
        Drawable.ConstantState state=d.getConstantState();
        ImageView v=image(x,y,size,size,6,true);
        if (v.getTag()!=d || v.getDrawable()==null) {
            v.setImageDrawable(state==null ? d : state.newDrawable());
            v.setTag(d);
        }
    }
    boolean scene(Layout l,String path,int height) {
        if(!art(path,0,0,960,height,0)) return false;
        backdrop=images.get(path);
        if(!preview && l.motion && l.mode!=1 && (android.os.Build.VERSION.SDK_INT<26 || android.animation.ValueAnimator.areAnimatorsEnabled()))
            motion.bind(pictures.get(nImages-1),path,l.strongMotion);
        return true;
    }
    void videoScene(Layout layout,int scene,boolean animate) {
        String key=LoopScenes.key(scene);
        String path="loop-poster:"+key;
        loopSceneUsed=true;
        if(art(path,0,0,960,540,0)) {
            backdrop=lastLoopPoster=images.get(path);
        } else if(lastLoopPoster!=null && !missing.contains(path)) {
            backdrop=lastLoopPoster;
            showBitmap(lastLoopPoster,0,0,960,540,0,false);
        } else {
            shade(0,0,960,540,GradientDrawable.Orientation.TL_BR,0xff293a4c,0xff171c2d,0xff2e3b46);
        }
        if(!animate || !layout.motion ||
            (android.os.Build.VERSION.SDK_INT>=26 && !android.animation.ValueAnimator.areAnimatorsEnabled()))return;
        if(video==null) {
            video=new LoopVideo(getContext());
            video.active(videoActive);
        }
        videoUsed=true;
        place(video.view(),0,0,960,540);
        video.show(scene,preview);
    }
    boolean cover(tv.orbit.launcher.data.ContinueWatching item,int x,int y,int w,int h,int radius) {
        Bitmap bitmap=covers.get(item);
        if(bitmap==null)return false;
        showBitmap(bitmap,x,y,w,h,radius,false);
        return true;
    }
    boolean art(String path,float x,float y,float w,float h,float radius) {
        if(path==null || path.isEmpty() || missing.contains(path)) return false;
        Bitmap cached=images.get(path);
        if(cached!=null) {
            showBitmap(cached,x,y,w,h,radius,path.startsWith("qr:"));
            return true;
        }
        ExecutorService executor=path.startsWith("loop-poster:")?posterLoader:loader;
        if(!executor.isShutdown() && queued.add(path)) executor.execute(() -> {
            Bitmap loaded = decode(path);
            post(() -> {
                queued.remove(path);
                if(executor.isShutdown()) return;
                if(loaded == null) missing.add(path);
                else images.put(path,loaded);
                removeCallbacks(render);
                postOnAnimation(render);
            });
        });
        return false;
    }
    private void showBitmap(Bitmap bitmap,float x,float y,float w,float h,float radius,boolean fit) {
        ImageView view=image(x,y,w,h,radius,fit);
        view.setImageBitmap(bitmap);view.setTag(null);
    }
    private Bitmap decode(String path) {
        try {
            if(path.startsWith("loop-poster:"))return decodePoster(path.substring("loop-poster:".length()));
            if(path.startsWith("qr:"))return QrImage.encode(path.substring(3),512);
            boolean content=path.startsWith("content://");
            boolean local=path.matches("photo-[a-zA-Z0-9-]+[.]jpg");
            BitmapFactory.Options options=new BitmapFactory.Options();
            options.inPreferredConfig=Bitmap.Config.RGB_565;
            if(content) {
                options.inJustDecodeBounds=true;
                try(InputStream s=getContext().getContentResolver().openInputStream(Uri.parse(path))) {
                    BitmapFactory.decodeStream(s,null,options);
                }
                options.inSampleSize=1;
                while (options.outWidth/options.inSampleSize>640 || options.outHeight/options.inSampleSize>640)
                    options.inSampleSize*=2;
                options.inJustDecodeBounds=false;
            } else if (path.contains("://")) return null;
            try(InputStream s=local ? new java.io.FileInputStream(new java.io.File(getContext().getFilesDir(),"photos/"+path)) : content ? getContext().getContentResolver().openInputStream(Uri.parse(path)) : getContext().getAssets().open(path)) {
                return BitmapFactory.decodeStream(s,null,options);
            }
        } catch(Exception | OutOfMemoryError error) { return null; }
    }

    private Bitmap decodePoster(String key) throws IOException {
        try(InputStream input=getContext().getAssets().open("wallpaper/"+key+".jpg")) {
            BitmapFactory.Options options=new BitmapFactory.Options();
            options.inPreferredConfig=Bitmap.Config.RGB_565;
            Bitmap poster=BitmapFactory.decodeStream(input,null,options);
            if(poster!=null)return poster;
        } catch(IOException missingPoster) { /* Fall back to the clip's first keyframe. */ }
        int resource=LoopVideo.resource(getContext(),key);
        if(resource==0)return null;
        MediaMetadataRetriever metadata=new MediaMetadataRetriever();
        try(AssetFileDescriptor videoFile=getResources().openRawResourceFd(resource)) {
            metadata.setDataSource(videoFile.getFileDescriptor(),videoFile.getStartOffset(),videoFile.getLength());
            if(android.os.Build.VERSION.SDK_INT>=27)
                return metadata.getScaledFrameAtTime(0,MediaMetadataRetriever.OPTION_CLOSEST_SYNC,960,540);
            return metadata.getFrameAtTime(0,MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
        } finally {
            metadata.release();
        }
    }
}
