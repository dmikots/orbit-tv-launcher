package tv.orbit.launcher;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Build;
import java.io.*;
import java.util.*;
import java.util.regex.Pattern;

/** Imports a private wallpaper copy. No storage permission or persistent URI grant is needed. */
final class PhotoPicker {
    private static final int REQUEST=7142, MAX=1920;
    private static final Pattern NAME=Pattern.compile("photo-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.jpg");
    private static final Map<MainActivity,Layout> drafts=new WeakHashMap<>();
    private PhotoPicker() {}
    private static Intent document() {
        return new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
    }
    private static Intent content() {
        return new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
    }
    private static boolean canPick(MainActivity a,Intent intent) {
        android.content.ComponentName target=intent.resolveActivity(a.getPackageManager());
        // Android TV may route documents to a placeholder even when Photos works.
        return target!=null && !"com.android.tv.frameworkpackagestubs".equals(target.getPackageName());
    }
    static boolean available(MainActivity a) {
        return canPick(a,document()) || canPick(a,content());
    }
    static void open(MainActivity a) {
        if(a.editor==null || a.editor.draft==null)return;
        for(Intent picker:new Intent[]{document(),content()}) {
            if(!canPick(a,picker))continue;
            try {
                drafts.put(a,a.editor.draft);
                a.startActivityForResult(picker,REQUEST);
                return;
            } catch(ActivityNotFoundException | SecurityException unavailable) {
                drafts.remove(a);
            }
        }
        a.notice("Не удалось открыть выбор фото.");
    }
    private static File folder(MainActivity a) {return new File(a.getFilesDir(),"photos");}
    static void result(MainActivity a,int request,int result,Intent data) {
        if(request!=REQUEST) return;
        Layout draft=drafts.remove(a);
        if(result!=Activity.RESULT_OK || data==null || data.getData()==null || draft==null) return;
        Uri uri=data.getData();
        a.worker.execute(()->{
            String name=null;
            try {
                BitmapFactory.Options bounds=new BitmapFactory.Options();
                bounds.inJustDecodeBounds=true;
                try(InputStream in=a.getContentResolver().openInputStream(uri)) {
                    if(in==null) throw new IOException("No image");
                    BitmapFactory.decodeStream(in,null,bounds);
                }
                if(bounds.outWidth<=0 || bounds.outHeight<=0) throw new IOException("Invalid image");
                BitmapFactory.Options options=new BitmapFactory.Options();
                options.inSampleSize=1;
                int longest=Math.max(bounds.outWidth,bounds.outHeight);
                while(longest/options.inSampleSize>MAX*2) options.inSampleSize*=2;
                Bitmap bitmap;
                try(InputStream in=a.getContentResolver().openInputStream(uri)) {
                    if(in==null) throw new IOException("No image");
                    bitmap=BitmapFactory.decodeStream(in,null,options);
                }
                if(bitmap==null) throw new IOException("Decode failed");
                if(Build.VERSION.SDK_INT>=24) {
                    int orientation=ExifInterface.ORIENTATION_NORMAL;
                    try(InputStream in=a.getContentResolver().openInputStream(uri)) {
                        if(in!=null) orientation=new ExifInterface(in).getAttributeInt(
                                ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL);
                    } catch(IOException ignored) {}
                    Matrix matrix=new Matrix();
                    switch(orientation) {
                        case ExifInterface.ORIENTATION_FLIP_HORIZONTAL: matrix.setScale(-1,1);break;
                        case ExifInterface.ORIENTATION_ROTATE_180: matrix.setRotate(180);break;
                        case ExifInterface.ORIENTATION_FLIP_VERTICAL: matrix.setScale(1,-1);break;
                        case ExifInterface.ORIENTATION_TRANSPOSE: matrix.setRotate(90);matrix.postScale(-1,1);break;
                        case ExifInterface.ORIENTATION_ROTATE_90: matrix.setRotate(90);break;
                        case ExifInterface.ORIENTATION_TRANSVERSE: matrix.setRotate(270);matrix.postScale(-1,1);break;
                        case ExifInterface.ORIENTATION_ROTATE_270: matrix.setRotate(270);break;
                    }
                    if(!matrix.isIdentity()) {
                        Bitmap rotated=Bitmap.createBitmap(bitmap,0,0,bitmap.getWidth(),bitmap.getHeight(),matrix,true);
                        if(rotated!=bitmap) bitmap.recycle();
                        bitmap=rotated;
                    }
                }
                int w=bitmap.getWidth(),h=bitmap.getHeight();
                if(Math.max(w,h)>MAX) {
                    float scale=(float)MAX/Math.max(w,h);
                    Bitmap scaled=Bitmap.createScaledBitmap(bitmap,Math.max(1,Math.round(w*scale)),
                            Math.max(1,Math.round(h*scale)),true);
                    if(scaled!=bitmap) bitmap.recycle();
                    bitmap=scaled;
                }
                File dir=folder(a);
                if(!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Cannot create folder");
                String filename="photo-"+UUID.randomUUID()+".jpg";
                File temp=new File(dir,filename+".tmp"), dest=new File(dir,filename);
                try {
                    try(OutputStream out=new FileOutputStream(temp)) {
                        if(!bitmap.compress(Bitmap.CompressFormat.JPEG,88,out)) throw new IOException("Encode failed");
                    } finally {bitmap.recycle();}
                    if(!temp.renameTo(dest)) throw new IOException("Cannot save image");
                } finally {if(temp.exists()) temp.delete();}
                name=filename;
            } catch(IOException | RuntimeException | OutOfMemoryError ignored) {}
            final String saved=name;
            a.runOnUiThread(()->{
                if(a.isDestroyed() || a.isFinishing()) return;
                if(saved==null) {a.notice("Не удалось сохранить фото.");return;}
                if(a.editor==null || a.editor.draft!=draft) {
                    new File(folder(a),saved).delete();return;
                }
                draft.photo=saved;draft.wallpaper=4;a.draw();
            });
        });
    }
    /** Call once on cold start, after preferences and any persisted drafts are available. */
    static void prune(MainActivity a) {
        if(a.prefs==null) return;
        List<String> values=new ArrayList<>();
        for(Object value:a.prefs.getAll().values()) {
            if(value instanceof String) values.add((String)value);
            else if(value instanceof Set<?>) for(Object item:(Set<?>)value)
                if(item instanceof String) values.add((String)item);
        }
        if(a.layout!=null) values.add(a.layout.encode());
        if(a.editor!=null && a.editor.draft!=null) values.add(a.editor.draft.encode());
        a.worker.execute(()->{
            File[] files=folder(a).listFiles();
            if(files==null) return;
            for(File file:files) {
                String name=file.getName();
                if(!file.isFile() || !NAME.matcher(name).matches()) continue;
                boolean used=false;
                for(String value:values) if(value.contains(name)) {used=true;break;}
                if(!used) file.delete();
            }
        });
    }
}
