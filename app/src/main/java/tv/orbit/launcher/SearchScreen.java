package tv.orbit.launcher;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.KeyEvent;
import java.util.ArrayList;
import java.util.List;
import tv.orbit.launcher.data.TvApp;
import tv.orbit.launcher.domain.Film;
import static tv.orbit.launcher.Stage.*;

/** Full-screen remote search. State remains on the page while a result is open. */
final class SearchScreen {
    static final String RU="АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯ";
    static final String EN="ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    static final String DIGITS="1234567890";
    static final int CONTROLS=36;
    static final class Navigation {
        int keyboard, result=-1, limit=RU.length();
        void move(int x,int y,int count) {
            if(result>=0) {
                if(x<0 && result%2==0) { result=-1;return; }
                int next=result+x+2*y;
                if(y>0 && next==count && count%2==1) next=count-1;
                if(next>=0 && next<count && (x==0 || next/2==result/2)) result=next;
                return;
            }
            if(keyboard>=CONTROLS) {
                int col=keyboard-CONTROLS;
                if(x>0 && col==3 && count>0) {result=0;return;}
                if(x!=0) keyboard=CONTROLS+Math.max(0,Math.min(3,col+x));
                if(y>0) keyboard=Math.min(limit-1,col*6/4);
                return;
            }
            int col=keyboard%6;
            if(y<0 && keyboard<6) {keyboard=CONTROLS+Math.min(3,col*4/6);return;}
            int next=keyboard+x+6*y;
            if(x>0 && (col==5 || next>=limit)) {if(count>0) result=0;return;}
            if(x<0 && col==0) return;
            if(next>=0 && next<limit) keyboard=next;
        }
        int firstRow() { return result<0?0:Math.max(0,result/2-1); }
    }
    private final MainActivity a;
    private final Navigation nav=new Navigation();
    private final StringBuilder query=new StringBuilder();
    private final List<Object> results=new ArrayList<>();
    private boolean english, numbers, deletePressed, deleteHeld;
    private final Drawable magnifier=new Symbol(false), inputIcon=new Symbol(true);
    SearchScreen(MainActivity a) { this.a=a; }
    String letters() { return numbers?DIGITS:english?EN:RU; }
    void update() {
        nav.limit=letters().length();
        results.clear();
        String term=a.norm(query.toString().trim());
        for(Film f:a.home.films)
            if(a.norm(f.title+" "+f.genre).contains(term)) results.add(f);
        for(TvApp app:a.home.apps)
            if(a.norm(app.label).contains(term)) results.add(app);
        if(nav.result>=results.size()) nav.result=-1;
    }
    private void change(int key) {
        if(key==CONTROLS) query.append(' ');
        else if(key==CONTROLS+1) erase(false);
        else if(key==CONTROLS+2) {
            if(numbers) {numbers=false;english=true;}
            else english=!english;
            nav.keyboard=0;
        } else if(key==CONTROLS+3) {
            if(numbers) {numbers=false;english=false;} else numbers=true;
            nav.keyboard=0;
        }
        else if(key>=0 && key<letters().length()) query.append(letters().charAt(key));
        update(); a.draw();
    }
    private void erase(boolean all) {
        if(all) query.setLength(0);
        else if(query.length()>0) query.deleteCharAt(query.length()-1);
    }
    private void open(int index) {
        if(index<0 || index>=results.size()) return;
        Object item=results.get(index);
        OrbitMetrics.report(a,OrbitMetrics.Event.SEARCH_RESULT_OPENED,
            item instanceof Film?OrbitMetrics.Value.TARGET_CONTENT:OrbitMetrics.Value.TARGET_APP);
        if(item instanceof Film) a.details((Film)item);
        else a.launch((TvApp)item);
    }
    boolean scroll(float x,int dx,int dy) {
        if(x<350 || results.isEmpty())return false;
        int previous=nav.result;
        if(nav.result<0)nav.result=0;
        for(int i=0;i<Math.max(Math.abs(dx),Math.abs(dy));i++)
            nav.move(Integer.signum(dx),Integer.signum(dy),results.size());
        return previous!=nav.result;
    }
    boolean key(KeyEvent event) {
        int code=event.getKeyCode();
        int x=code==KeyEvent.KEYCODE_DPAD_LEFT?-1:code==KeyEvent.KEYCODE_DPAD_RIGHT?1:0;
        int y=code==KeyEvent.KEYCODE_DPAD_UP?-1:code==KeyEvent.KEYCODE_DPAD_DOWN?1:0;
        boolean ok=code==KeyEvent.KEYCODE_DPAD_CENTER||code==KeyEvent.KEYCODE_ENTER||code==KeyEvent.KEYCODE_NUMPAD_ENTER;
        boolean del=code==KeyEvent.KEYCODE_DEL;
        int unicode=event.getUnicodeChar();
        if(x==0 && y==0 && !ok && !del && (unicode==0 || Character.isISOControl(unicode))) return false;
        if(ok && nav.result<0 && nav.keyboard==CONTROLS+1) {
            if(event.getAction()==KeyEvent.ACTION_DOWN) {
                if(event.getRepeatCount()==0) { deletePressed=true;deleteHeld=false; }
                else if(deletePressed && !deleteHeld) {deleteHeld=true;erase(true);update();a.draw();}
            } else if(event.getAction()==KeyEvent.ACTION_UP) {
                if(deletePressed && !deleteHeld && !event.isCanceled()) {erase(false);update();a.draw();}
                deletePressed=false;deleteHeld=false;
            }
            return true;
        }
        if(del && event.getAction()==KeyEvent.ACTION_UP && event.isLongPress()) return true;
        if(event.getAction()!=KeyEvent.ACTION_DOWN || event.isCanceled()) return true;
        update();
        if(x!=0 || y!=0) {nav.move(x,y,results.size());a.draw();}
        else if(del) {erase(event.getRepeatCount()>0 || event.isLongPress());update();a.draw();}
        else if(ok) {
            if(event.getRepeatCount()==0) {
                if(nav.result>=0) open(nav.result);
                else change(nav.keyboard);
            }
        } else if(!event.isCtrlPressed()) {query.appendCodePoint(unicode);update();a.draw();}
        return true;
    }
    void render(Stage s) {
        update();
        s.box(0,0,960,540,0,0xff000000);
        s.icon(magnifier,350,28,30);
        s.text(query.length()==0?"Фильм, сериал или приложение":query.toString(),390,27,530,42,24,query.length()==0?SUB:FG,true);
        s.shade(322,24,1,492,android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,0xff343b45,0xff171b21);
        String[] controls={"Пробел","⌫",numbers?"EN":english?"RU":"EN",numbers?"АБВ":"123"};
        for(int i=0;i<4;i++) {
            int x=32+i*70;
            boolean selected=nav.result<0 && nav.keyboard==CONTROLS+i;
            final int key=CONTROLS+i;
            String target="search-key:"+key;
            boolean on=s.actionFocused(target,selected);
            s.shape(x,86,67,42,6,on?FG:TILE,on?FG:0xff343b45,1);
            s.label(controls[i],x,86,67,42,15,on?BG:FG,true,1,true);
            s.action(target,controls[i],x,86,67,42,selected,()->{nav.result=-1;nav.keyboard=key;},()->change(key),
                    i==1?()->{erase(true);update();a.draw();}:null);
        }
        String letters=letters();
        for(int i=0;i<letters.length();i++) {
            int x=32+(i%6)*47,y=140+(i/6)*46;
            boolean selected=nav.result<0 && nav.keyboard==i;
            String key=String.valueOf(letters.charAt(i));
            String target="search-key:"+i+":"+key;
            boolean on=s.actionFocused(target,selected);
            s.shape(x,y,42,40,5,on?FG:TILE,on?FG:0xff343b45,1);
            s.label(key,x,y,42,40,19,on?BG:FG,true,1,true);
            final int index=i;
            s.action(target,key,x,y,42,40,selected,()->{nav.result=-1;nav.keyboard=index;},()->change(index),null);
        }
        s.label("Удерживайте ОК на клавише ⌫, чтобы очистить запрос",32,437,278,56,14,SUB,false,3,false);
        if(results.isEmpty()) {
            s.label("Ничего не найдено. Попробуйте другое название.",350,140,560,64,22,SUB,false,2,false);
            return;
        }
        int first=nav.firstRow()*2;
        for(int i=first;i<Math.min(results.size(),first+4);i++) {
            int x=350+((i-first)%2)*290,y=112+((i-first)/2)*204;
            boolean selected=nav.result==i;
            Object item=results.get(i);
            String target="search-result:"+i+":"+(item instanceof Film?((Film)item).id:((TvApp)item).id);
            boolean on=s.actionFocused(target,selected);
            if(on) s.shape(x-4,y-4,282,162,8,0,FG,2);
            s.box(x,y,274,154,5,TILE);
            String name=item instanceof Film?((Film)item).title:((TvApp)item).label;
            if(item instanceof Film) s.art(((Film)item).poster,x,y,274,154,5);
            else {
                TvApp app=(TvApp)item;
                if(app.input || app.icon==null) s.icon(inputIcon,x+105,y+45,64);
                else s.icon(app.icon,x+105,y+45,64);
            }
            s.text(name,x,y+159,274,23,16,on?FG:SUB,on);
            final int index=i;
            s.action(target,name,x,y,274,182,selected,()->nav.result=index,()->open(index),null);
        }
    }
    /** Antialiased vector symbols at any TV density. */
    private static final class Symbol extends Drawable {
        final boolean input;
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        Symbol(boolean input) {this.input=input;}
        @Override public void draw(Canvas canvas) {
            Rect r=getBounds();
            canvas.save();canvas.translate(r.left,r.top);canvas.scale(r.width()/32f,r.height()/32f);
            paint.setColor(0xfff6f7fa);paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2.2f);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
            if(input) {
                canvas.drawRoundRect(3,5,29,25,3,3,paint);
                canvas.drawLine(12,29,20,29,paint);
                canvas.drawLine(16,25,16,29,paint);
                canvas.drawLine(9,15,22,15,paint);
                Path arrow=new Path();arrow.moveTo(18,11);arrow.lineTo(22,15);arrow.lineTo(18,19);canvas.drawPath(arrow,paint);
            } else {
                canvas.drawCircle(13,13,8,paint);
                canvas.drawLine(19,19,27,27,paint);
            }
            canvas.restore();
        }
        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter filter) {}
        @Override public int getOpacity() {return PixelFormat.TRANSLUCENT;}
    }
}
