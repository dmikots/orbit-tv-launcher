package tv.orbit.launcher;

import android.graphics.Paint;
import android.graphics.Typeface;
import android.net.Uri;

import static android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT;
import static android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM;
import static tv.orbit.launcher.Stage.*;

import tv.orbit.launcher.MainActivity.Entry;
import tv.orbit.launcher.MainActivity.Page;
import tv.orbit.launcher.data.PublishedOffer;
import tv.orbit.launcher.data.TvApp;
import tv.orbit.launcher.domain.AccessState;
import tv.orbit.launcher.domain.Film;
import tv.orbit.launcher.domain.ServiceLink;

/** One scene across provider selection, handoff and household access notes. */
final class CinemaRenderer {
    private static final int LEFT=48, PAPER=0xffffffff;
    private static final Paint TITLE=new Paint(Paint.ANTI_ALIAS_FLAG);
    static { TITLE.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL)); }

    private CinemaRenderer() {}

    static void render(MainActivity a, Stage s, Page p, Film film) {
        boolean phone=p.service!=null && !p.markMenu && (p.phoneOnly || p.entry().phone);
        int extra=a.layout.largeText?2:0;
        // The text overlaps the soft edge only. The right of the still keeps its original light.
        s.art(film.backdrop,238,0,722,484,0);
        s.shade(237,0,460,485,LEFT_RIGHT,BG,0xf6090c10,0xdb090c10,0x64090c10,0x00090c10);
        s.shade(237,278,723,208,TOP_BOTTOM,0x00090c10,0x46090c10,0xce090c10,BG);
        heading(s,film,p.service==null,p.markMenu,extra);
        if(p.service==null) providers(a,s,p,film,extra);
        else if(p.markMenu) access(a,s,p,film,extra);
        else {
            handoff(a,s,p,film,extra);
            if(phone) phone(s,p);
        }
    }

    private static void heading(Stage s,Film film,boolean selecting,boolean marking,int extra) {
        int bottom=selecting?125:114;
        float size=selecting?48:42;
        TITLE.setTextSize(size);
        float width=TITLE.measureText(film.title);
        boolean wrap=width>635;
        if(wrap) {
            size=Math.min(34,Math.max(26,size*885/width));
            int height=(int)Math.ceil(size*2.52);
            s.label(film.title,LEFT-2,bottom-height,510,height,size,FG,true,2,false);
        } else {
            size=Math.min(size,size*493/Math.max(1,width));
            s.text(film.title,LEFT-2,bottom-62,510,62,size,FG,true);
        }
        s.text(film.metadata,LEFT,bottom+1,489,27,16+extra,SUB,true);
        if(!marking) s.label(film.description,LEFT,bottom+38,451,77,18+extra,FG,false,3,false);
    }

    private static void providers(MainActivity a,Stage s,Page p,Film film,int extra) {
        int count=0;
        while(count<p.entries.size() && p.entries.get(count).service!=null) count++;
        int active=p.position<count?p.position:p.servicePosition;
        active=Math.max(0,Math.min(active,count-1));
        int first=Math.max(0,active-4);
        s.text(count==0?"Пока нет доступных сервисов":"Где смотреть",LEFT,242,454,31,20+extra,FG,true);
        for(int i=first;i<Math.min(count,first+5);i++) {
            Entry entry=p.entries.get(i);
            int position=i;
            String key=pointerKey(entry,i);
            boolean focused=s.actionFocused(key,i==p.position);
            int x=LEFT+(i-first)*100;
            logo(a,s,entry.service,x+10,288,59);
            if(focused) s.focus(x+10,288,59,59,11);
            s.label(entry.name,x-10,352,99,26,14+extra,focused?PAPER:SUB,focused,1,true);
            s.action(key,entry.name,x-6,283,92,95,i==p.position,()->p.select(position),entry.run,entry.hold);
        }
        if(first>0) s.text("‹",30,289,20,58,27,SUB,true);
        if(first+5<count) s.text("›",535,289,20,58,27,SUB,true);
        if(count>0) {
            ServiceLink link=p.entries.get(active).service;
            String name=link.provider.name;
            String action;
            if(a.canOpen(link)) action=link.provider==ServiceLink.Provider.START
                    ?"Открыть ссылку в START":"Открыть карточку в "+name;
            else if(a.home.installed(link)!=null) action="Открыть приложение "+name;
            else action="Показать QR-код для телефона";
            s.text(action,LEFT,388,505,32,21+extra,FG,true);
            String status=status(a,film,link);
            if(status!=null) s.text(status,LEFT,422,503,24,16+extra,ON,true);
        }
        int x=LEFT;
        for(int i=count;i<p.entries.size();i++) {
            int width=i==count?211:107;
            button(s,p,i,x,465,width,43,17+extra);
            x+=width+12;
        }
    }

    private static void logo(MainActivity a,Stage s,ServiceLink link,int x,int y,int size) {
        TvApp app=a.home.installed(link);
        if(app!=null && app.icon!=null) {
            s.icon(app.icon,x,y,size);
            return;
        }
        if(s.art("services/"+link.provider.name()+".png",x,y,size,size,10)) return;
        s.box(x,y,size,size,10,TILE);
        String word=link.provider.name;
        if(word.length()>6) word=word.substring(0,1);
        s.label(word,x+1,y,size-2,size,Math.min(18,size*1.35f/word.length()),FG,true,1,true);
    }

    private static String status(MainActivity a,Film film,ServiceLink link) {
        String personal=a.markLabel(film,link);
        if(personal!=null) return personal;
        String published=PublishedOffer.label(a.home.channels,link);
        return published==null?null:link.provider.name+"  ·  "+published;
    }

    private static void handoff(MainActivity a,Stage s,Page p,Film film,int extra) {
        logo(a,s,p.service,LEFT,234,37);
        String name=p.service.provider.name;
        s.text(name,LEFT+49,231,369,41,23+extra,FG,true);
        String note=status(a,film,p.service);
        if(note!=null) s.text(note,LEFT,277,501,24,16+extra,ON,true);
        else if(a.journey.canAsk(a.accessKey(film,p.service)))
            s.text("Можно отметить доступ для всех на этом ТВ",LEFT,277,500,24,16+extra,SUB,false);
        int top=p.entries.size()>4?307:317;
        int pitch=p.entries.size()>4?42:48;
        for(int i=0;i<p.entries.size();i++) {
            button(s,p,i,LEFT,top+i*pitch,361,pitch-4,17+extra);
        }
    }

    private static void access(MainActivity a,Stage s,Page p,Film film,int extra) {
        String title=film.series?"Как доступен сериал в ":"Как доступен фильм в ";
        s.text(title+p.service.provider.name+"?",LEFT,165,492,36,23+extra,FG,true);
        AccessState.Mark mark=a.mark(film,p.service);
        s.text(mark==null?"Пока нет отметки":"Вы отметили · "+mark.label,
                LEFT,205,474,26,16+extra,mark==null?SUB:ON,true);
        s.text("Отметку видят все на этом ТВ в течение 30 дней.",LEFT,232,498,25,16+extra,SUB,false);
        for(int i=0;i<p.entries.size();i++)
            button(s,p,i,LEFT,270+i*41,331,38,17+extra);
    }

    private static String pointerKey(Entry entry,int position) {
        return "cinema:"+position+":"+entry.name;
    }
    private static void button(Stage s,Page page,int position,int x,int y,int w,int h,int size) {
        Entry entry=page.entries.get(position);
        String key=pointerKey(entry,position);
        boolean selected=position==page.position;
        boolean on=s.actionFocused(key,selected);
        if(on) s.box(x,y,w,h,7,PAPER);
        s.text(entry.name,x+15,y,w-27,h,size,on?BG:FG,on);
        s.action(key,entry.name,x,y,w,h,selected,()->page.select(position),entry.run,entry.hold);
    }

    private static void phone(Stage s,Page p) {
        int side=p.largeQr?272:196;
        int center=729, bottom=387;
        s.shade(478,0,482,540,LEFT_RIGHT,0x00090c10,0xba090c10,0xbe090c10);
        s.label("Откройте на телефоне",553,bottom-side-50,352,35,22,FG,true,1,true);
        if(p.qr!=null && !p.qr.isEmpty()) {
            s.art("qr:"+p.qr,center-side/2,bottom-side,side,side,4);
            s.label(Uri.parse(p.qr).getHost(),553,bottom+9,352,29,17,FG,true,1,true);
            String instruction=p.phoneOnly?"Наведите камеру на QR-код":
                    p.largeQr?"ОК уменьшит код":"ОК увеличит код";
            s.label(instruction,553,bottom+39,352,30,16,SUB,false,1,true);
        } else s.label("Ссылка недоступна",553,247,352,39,18,SUB,false,1,true);
    }
}
