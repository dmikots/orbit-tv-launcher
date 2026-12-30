package tv.orbit.launcher;

import static tv.orbit.launcher.Stage.*;
import static android.graphics.drawable.GradientDrawable.Orientation.*;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import java.util.ArrayList;
import java.util.List;
import tv.orbit.launcher.domain.*;
import tv.orbit.launcher.data.*;

final class HomeRenderer {
    final MainActivity host;
    final Home model;
    final Stage s;
    Layout layout;
    int index;
    List<Home.Row> rows;
    Home.Row row;
    float extra;
    final Paint measure=new Paint(Paint.ANTI_ALIAS_FLAG);
    static final int MARGIN=48, INK=0xff0a0b0c;
    static final int PLAY_NEXT_CAPACITY=3, PLAY_NEXT_GAP=15, PLAY_NEXT_HEIGHT=114;
    static final int PLAY_NEXT_WIDTH=(960-2*MARGIN-(PLAY_NEXT_CAPACITY-1)*PLAY_NEXT_GAP)/PLAY_NEXT_CAPACITY;
    static final int[] ACCENT={Color.WHITE,0xff85f6ce,0xff87d8ff,0xffffca65,0xffd9adff};
    static final int[] COLORS={0,0xff212631,0xff125c82,0xff5442ae,0xff82edc4,0xffffbd53,0xffffa7be,Color.WHITE};
    static final Layout.Style PLAIN=new Layout.Style();
    final Mark antenna=new Mark("watch",FG), input=new Mark("input",FG), source=new Mark("sources",FG);
    final Mark fallback=new Mark("app",FG);
    private final TileIcons tileIcons=new TileIcons();
    MainActivity.Page edit;
    boolean demoFocus;
    boolean backdrop;
    int anchorCenter,anchorBottom,anchorSize;
    HomeRenderer(MainActivity host,Home model,Stage stage) {
        this.host=host; this.model=model; this.s=stage;
        measure.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
    }
    void render(Layout l, MainActivity.Page page) {
        render(l,page,false);
    }
    void renderBackdrop(Layout l) { render(l,null,true); }
    private void render(Layout l,MainActivity.Page page,boolean backdrop) {
        this.backdrop=backdrop;
        if(backdrop){anchorCenter=480;anchorBottom=264;anchorSize=88;}
        layout=l; edit=page; extra=l.largeText ? 2 : 0;
        s.focusColor=ACCENT[l.accent];
        rows=edit!=null ? model.build(l) : model.rows;
        index=edit!=null ? 1 : model.index;
        demoFocus=edit!=null && (!page.widgetRow.isEmpty() || page.name.equals("Рамка") || page.name.startsWith("Перемещ"));
        if(edit!=null) {
            String key=edit.widgetRow.isEmpty()?edit.previewKey:edit.widgetRow;
            if(l.mode==2 && key.isEmpty() && edit.showsHomeLayout())key="hero";
            for(int i=0;i<rows.size();i++)if(rows.get(i).key.equals(key))index=i;
        }
        row=rows.get(index);
        int anchor=Math.max(1,index);
        if(l.mode==1 && !row.key.equals(Home.PLAY_NEXT)) {wallpaper(null);FeatureHome.large(this);}
        else if(l.mode==2 && !row.key.equals(Home.PLAY_NEXT) && (rows.get(anchor).key.equals("hero") ||
                anchor>1 && rows.get(anchor-1).key.equals("hero") && !Home.shortcuts(row.key))) {
            FeatureHome.cinema(this,rows.get(anchor).key.equals("hero")?anchor:anchor-1);
        } else shelves();
        header();
    }
    int column(Home.Row r) {
        if(edit==null)return model.column(r);
        if(r==row && !edit.widgetRow.isEmpty())return r.key.startsWith("slot")
            ?WidgetOrder.gridColumn(edit.widgetCol):Layout.choose(edit.widgetId,r.ids,edit.widgetCol);
        if(r==row && edit.name.equals("Перемещение") && edit.entry().name.endsWith("↔"))return Math.min(edit.position,r.ids.size()-1);
        return 0;
    }
    boolean focused(Home.Row r,int j) {
        boolean selected=row==r && j==column(r);
        return selected && (edit==null || demoFocus);
    }
    boolean styledFocus(){return edit==null||s.preview&&(edit.widgetRow.isEmpty()||Widgets.previewsStyle(edit));}
    String label(String id){return model.label(layout.here(),id);}
    void hit(Home.Row r,int j,int x,int y,int w,int h) {
        if(edit!=null)return;
        if(backdrop && row==r && j==column(r)) {
            anchorCenter=x+w/2;
            anchorBottom=y+h;
            anchorSize=Math.min(w,h);
        }
        String id=r.ids.get(j), name=label(id);
        ContinueWatching next=model.continuation(id);
        if(next!=null)name+=" · "+next.source+" · "+next.percent+"%";
        s.action(name,x,y,w,h,row==r&&j==column(r),
            ()->model.select(r,j),host::open,host::context);
    }
    float fit(String text,float width,float desired,float min) {
        measure.setTextSize(desired);
        float measured=measure.measureText(text);
        return measured<=width ? desired : Math.max(min,desired*width/measured);
    }
    Layout.Style style(Home.Row r,int i) {
        String key=r.key.startsWith("slot")?Layout.styleKey(r.key,i):Layout.styleKey(r.key,r.ids.get(i));
        Layout.Style v=layout.styles.get(key);
        return v==null?PLAIN:v;
    }
    int focusColor(Layout.Style v){return v.focus==0?s.focusColor:COLORS[v.focus];}
    int foreground(int bg){return (Color.red(bg)*299+Color.green(bg)*587+Color.blue(bg)*114)>155000?INK:Color.WHITE;}
    int fill(Layout.Style v,boolean selected,int normal) {
        if(selected && v.frame==1)return focusColor(v);
        return v.fill==0?normal:COLORS[v.fill];
    }
    void glassCell(int x,int y,int w,int h,int radius,int color,int transparency) {
        int base=CellAppearance.fill(color,transparency);
        if((base>>>24)==0)return;
        s.roundedShade(x,y,w,h,radius,TOP_BOTTOM,
            CellAppearance.lightened(base,42),CellAppearance.lightened(base,12),base,
            CellAppearance.lightened(base,5),CellAppearance.lightened(base,23));
        s.shape(x,y,w,h,radius,0,CellAppearance.fade(0x43f4ebdc,transparency),.85f);
    }
    void frame(Layout.Style v,int x,int y,int w,int h,int radius){
        int c=focusColor(v);
        if(v.focus==1)c=0xff8e9db5;
        if(styledFocus()) {
            s.shape(x-3,y-3,w+6,h+6,radius+3,0,0xdd090c10,3);
            s.shape(x-5,y-5,w+10,h+10,radius+5,0,v.frame==0||v.frame==2?c:0xddffffff,v.frame==0?3:1.6f);
            if(v.frame==2)s.shape(x-1,y-1,w+2,h+2,radius+1,0,c,1.4f);
            if(v.frame==3)s.box(x+w*.16f,y+h+3,w*.68f,5,2,c);
            if(v.frame==4)corners(x,y,w,h,7,16,c);
        }
        if(edit!=null&&(!edit.widgetRow.isEmpty()||!s.preview))corners(x,y,w,h,10,19,0xffffc354);
    }
    private void corners(int x,int y,int w,int h,int inset,int arm,int color){
        for(int side=0;side<2;side++)for(int end=0;end<2;end++){
            int left=side==0?x-inset:x+w+inset-4;
            int top=end==0?y-inset:y+h+inset-4;
            s.box(side==0?left:left+4-arm,top,arm,4,2,color);
            s.box(left,end==0?top:top+4-arm,4,arm,2,color);
        }
    }
    void header() {
        Home.Row nav=rows.get(0);
        int end=nav.ids.indexOf("timer");
        if(end<0)end=nav.ids.size()-1;
        int max=WeatherHeader.MAX_TABS, from=Math.max(0,Math.min(column(nav)-max+1,end-max)),x=WeatherHeader.NAV_START;
        int count=Math.min(end-from,max);
        boolean compact=end>=4;
        int icon=compact?16:18,labelStart=compact?28:34,padding=labelStart+7;
        int[] widths=new int[count],readableWidths=new int[count];
        String[] names=new String[count];
        for(int j=0;j<count;j++){
            int i=from+j; String id=nav.ids.get(i);
            Layout.Style v=style(nav,i);
            String name=model.navLabel(layout,id);
            if(id.equals("all") && !layout.navNames.containsKey(id))name="Приложения";
            names[j]=name;
            measure.setTextSize(15+extra+(v.size-1)*2);
            int ideal=(int)Math.ceil(measure.measureText(name))+padding+2;
            widths[j]=Math.min(139,v.extent(Math.max(compact?70:84,ideal),8));
            boolean core=id.equals("home")||id.equals("search")||id.equals("all");
            measure.setTextSize(core && !layout.navNames.containsKey(id)?13+extra:12);
            readableWidths[j]=Math.min(widths[j],(int)Math.ceil(measure.measureText(name))+padding+2);
            if(!core || layout.navNames.containsKey(id))readableWidths[j]=Math.min(readableWidths[j],70);
        }
        WeatherHeader.fitTabs(end,widths,readableWidths);
        for(int j=0;j<count;j++){
            int i=from+j;
            String id=nav.ids.get(i);
            Layout.Style v=style(nav,i);
            boolean on=focused(nav,i);
            boolean styled=on&&styledFocus();
            String name=names[j];
            float fs=15+extra+(v.size-1)*2;
            int w=widths[j];
            int height=v.extent(34,5),y=38-height/2;
            int bg=fill(v,styled,styled?Color.WHITE:0);
            int color=bg==0?0xfff0f3f8:foreground(bg);
            if(bg!=0)s.box(x,y,w,height,height/2,bg);
            TvApp app=model.app(id);
            if(app!=null&&app.icon!=null)s.icon(app.icon,x+(compact?7:10),38-icon/2,icon);
            else s.icon(new Mark(id,color),x+(compact?7:10),38-icon/2,icon);
            s.text(name,x+labelStart,y,w-padding,height,fit(name,w-padding-1,fs,12),color,styled);
            s.font(v.font);
            if(on && (v!=PLAIN || edit!=null))frame(v,x,y,w,height,height/2);
            hit(nav,i,x,y,w,height);x+=w+WeatherHeader.NAV_GAP;
        }
        if(end>max)s.text(from>0?"‹":"›",from>0?24:x,20,WeatherHeader.MORE_WIDTH,35,22,FG,true);
        int navRight=x+(end>max && from==0?WeatherHeader.MORE_WIDTH:0);
        int last=nav.ids.size()-1;
        Layout.Style settings=style(nav,last);
        boolean active=focused(nav,last);
        boolean styled=active&&styledFocus();
        int bg=fill(settings,styled,styled?FG:0x660d141c);
        int d=settings.extent(34+(settings.size-1)*4,6);
        s.box(896-d/2,38-d/2,d,d,d/2,bg);
        s.icon(new Mark("settings",foreground(bg)),896-d/2+7,38-d/2+7,d-14);
        if(active)frame(settings,896-d/2,38-d/2,d,d,d/2);
        hit(nav,last,876,18,40,40);
        if(end==last)return;
        Layout.Style v=style(nav,end);
        boolean on=focused(nav,end);
        styled=on&&styledFocus();
        String badge=TimerClock.badge(host);
        String clock=layout.clock?android.text.format.DateFormat.format("HH:mm",System.currentTimeMillis()).toString():"";
        String note=badge.isEmpty()?(layout.date?new java.text.SimpleDateFormat("EEE, d MMM",new java.util.Locale("ru")).format(new java.util.Date()):""):badge;
        measure.setTextSize(14+(v.size-1));
        int noteWidth=note.isEmpty()?0:badge.isEmpty()?Math.min(92,(int)Math.ceil(measure.measureText(note))+7):92;
        int width=34+(clock.isEmpty()?0:72)+noteWidth;
        int left=WeatherHeader.TIMER_RIGHT-width;
        weather(navRight,left);
        int height=v.extent(38,5),y=38-height/2;
        int paint=fill(v,styled,styled?FG:0);
        int fg=paint==0?FG:foreground(paint);
        if(paint!=0)s.box(left,y,width,height,height/2,paint);
        if(!note.isEmpty()){s.label(note,left,y,noteWidth,height,14+(v.size-1),badge.isEmpty()?fg:paint==0?0xffffd09b:fg,false,1,true);s.font(v.font);}
        int bell=left+(note.isEmpty()?8:noteWidth+4);
        s.icon(new Mark("timer",fg),bell,29,18);
        if(!clock.isEmpty()){s.text(clock,bell+25,y,73,height,22+(v.size-1)*2,fg,true);s.font(v.font);}
        if(on)frame(v,left,y,width,height,height/2);
        hit(nav,end,left,y,width,height);
    }
    private void weather(int navRight,int timerLeft) {
        if(!layout.weatherEnabled)return;
        WeatherReading reading=host.weather.current(layout.weatherCity);
        if(reading==null)return;
        String temperature=reading.temperature(),city=layout.weatherCity.name,condition=reading.type.label;
        float tempSize=20+extra, textSize=16+extra;
        measure.setTextSize(tempSize);
        int tempWidth=(int)Math.ceil(measure.measureText(temperature))+3;
        Typeface medium=measure.getTypeface();
        measure.setTypeface(Typeface.DEFAULT);
        measure.setTextSize(textSize);
        int cityWidth=(int)Math.ceil(measure.measureText(city))+3;
        int conditionWidth=condition.isEmpty()?0:(int)Math.ceil(measure.measureText(condition))+3;
        measure.setTypeface(medium);
        WeatherHeader fit=WeatherHeader.fit(navRight,timerLeft,tempWidth,cityWidth,conditionWidth);
        if(fit==null)return;
        float citySize=textSize*fit.cityWidth/cityWidth;
        if(citySize<14+extra)fit=WeatherHeader.fit(navRight,timerLeft,tempWidth,0,0);
        float creditWidth=Math.max(112+extra*9,timerLeft-12-fit.left);
        s.label("Open-Meteo.com",timerLeft-12-creditWidth,53,creditWidth,19,13+extra,SUB,false,1,true);
        s.textShadow(3f,0xdd000000);
        s.icon(new WeatherMark(reading.type,FG),fit.left,28,WeatherHeader.ICON);
        int x=fit.left+WeatherHeader.ICON+WeatherHeader.GAP;
        s.text(temperature,x,19,tempWidth,38,tempSize,FG,true);
        s.textShadow(3f,0xdd000000);
        if(fit.cityWidth>0) {
            x+=tempWidth+WeatherHeader.GAP;
            s.text(city,x,19,fit.cityWidth,38,citySize,FG,false);
            s.textShadow(3f,0xdd000000);
        }
        if(fit.conditionWidth>0) {
            s.text(condition,x+fit.cityWidth+WeatherHeader.GAP,19,fit.conditionWidth,38,textSize,SUB,false);
            s.textShadow(3f,0xdd000000);
        }
    }
    boolean wallpaper(String art){
        boolean sample=edit!=null && edit.wallpaperLoopPreview;
        boolean drawn;
        if(art!=null && !art.isEmpty() && !sample) {
            drawn=s.scene(layout,art,540);
            if(!drawn)s.shade(0,0,960,540,TR_BL,0xff293a4c,0xff192233,BG);
        } else if(LoopScenes.isVideo(layout.wallpaper)) {
            s.videoScene(layout,layout.wallpaper,edit==null || s.preview);
            drawn=true;
        } else {
            String path=null;
            switch(layout.wallpaper){
                case 1:path=host.getString(R.string.wallpaper_orbit_path);break;
                case 2:path=host.getString(R.string.wallpaper_planet_path);break;
                case 3:break;
                case 4:path=layout.photo;break;
                default:path=host.getString(R.string.wallpaper_landscape_path);
            }
            drawn=path!=null && s.scene(layout,path,540);
        }
        s.box(0,0,960,540,0,WallpaperLighting.homeDim(layout.dim));
        s.shade(0,0,960,112,TOP_BOTTOM,0x99000000,0x82000000,0x58000000,0x2f000000,0x0c000000,0);
        return drawn;
    }
    void shelves() {
        int first=Math.max(1,index);
        Home.Row main=rows.get(first);
        String id=main.ids.get(column(main));
        Film film=model.film(id);Program program=model.program(id);
        wallpaper(film!=null?film.backdrop:program!=null?program.artUri:null);
        String title=label(id);
        ContinueWatching resume=model.continuation(id);
        boolean cinema=film!=null||program!=null;
        s.shadeAtLeft(cinema?36:78,cinema?568:530,cinema?187:184,.62f);
        if(resume!=null) {
            s.text(main.name,48,83,645,27,17+extra,0xffd8e2ef,true);
            s.textShadow(3.2f,0xe8000000);
            s.label(title,46,116,755,74,29+extra,Color.WHITE,true,2,false);
            s.textShadow(4f,0xc8000000);
            s.text(resume.source+"   ·   "+resume.percent+"%",49,194,665,25,17+extra,FG,false);
            s.textShadow(3.2f,0xe8000000);
        } else {
            if(layout.titles){
                s.text(main.name,48,cinema?92:125,645,27,17+extra,0xffd8e2ef,true);
                s.textShadow(3.2f,0xe0000000);
            }
            int y=cinema?118:151;
            float fs=fit(title,644,42+extra,25);
            s.text(title,46,y,661,56,fs,Color.WHITE,true);
            s.textShadow(4f,0xc8000000);
            if(cinema){
                s.text(film!=null?providers(film,main.key):main.name,49,177,665,25,16+extra,FG,false);
                s.textShadow(3.2f,0xe0000000);
            }
        }
        int top=226;
        Home.Row focused=rows.get(first);
        if(focused.key.equals(Home.PLAY_NEXT))drawPlayNext(focused,top);
        else drawRow(focused,top,0);
        if(first+1<rows.size()) {
            Home.Row next=rows.get(first+1);
            if(!next.key.equals("hero") || first+2>=rows.size()){
                cards(next,358,5,next.name);
            }else cards(next,358,5,Layout.NAMES[2]);
        }
    }
    void cards(Home.Row r,int top,int count,String heading) {
        if((layout.titles || r.key.equals(Home.PLAY_NEXT)) && !heading.isEmpty()){
            s.text(heading,48,top,842,26,18+extra,FG,true);
            s.textShadow(3.4f,0xe8000000);
        }
        if(r.key.equals(Home.PLAY_NEXT))drawPlayNext(r,top+31);
        else drawRow(r,top+(layout.titles?36:20),count);
    }

    static int playNextStart(int column,int count) {
        return Math.max(0,Math.min(column,count-1)-PLAY_NEXT_CAPACITY+1);
    }

    private String playNextTitle(String title,int width,float size) {
        // Some TV fonts split a compound word in the middle even when both halves fit.
        int split=title.indexOf('-')+1;
        if(split<2 || split>=title.length() || title.indexOf(' ')>=0)return title;
        measure.setTextSize(size);
        if(measure.measureText(title)<=width || measure.measureText(title,0,split)>width ||
                measure.measureText(title,split,title.length())>width)return title;
        return title.substring(0,split)+"\n"+title.substring(split);
    }

    private void drawPlayNext(Home.Row row,int top) {
        int width=PLAY_NEXT_WIDTH,height=PLAY_NEXT_HEIGHT,step=width+PLAY_NEXT_GAP;
        int start=playNextStart(column(row),row.ids.size());
        int end=Math.min(start+PLAY_NEXT_CAPACITY,row.ids.size());
        for(int i=start;i<end;i++) {
            ContinueWatching item=model.continuation(row.ids.get(i));
            int x=MARGIN+(i-start)*step,rad=radius()+4;
            Layout.Style v=style(row,i);
            boolean on=focused(row,i);
            glassCell(x,top,width,height,rad,fill(v,on&&styledFocus(),CellAppearance.APP_SHELF),layout.appTransparency);
            s.roundedShade(x,top,width,height,rad,TOP_BOTTOM,0x7507090c,0x6507090c,0x9207090c);
            s.shape(x,top,width,height,rad,0,0x52ffffff,1);
            Drawable icon=null;
            for(TvApp app:model.apps)if(!app.input && item.publishedBy(app.packageName)) {
                icon=app.icon;
                if(icon!=null)break;
            }
            int pad=9, cover=height-2*pad;
            if(!s.art(item.artUri,x+pad,top+pad,cover,cover,12)) {
                if(icon!=null)s.icon(icon,x+pad+2,top+pad+2,cover-4);
                else s.icon(fallback,x+pad+24,top+pad+24,cover-48);
            }
            int left=x+pad+cover+14, room=x+width-13-left;
            int sourceLeft=left;
            if(icon!=null) {
                s.icon(icon,left,top+12,22);
                sourceLeft+=28;
            }
            String source=item.source;
            int separator=source.indexOf(" · ");
            if(separator>0)source=source.substring(0,separator);
            int sourceRoom=room-(sourceLeft-left);
            s.text(source,sourceLeft,top+11,sourceRoom,24,fit(source,sourceRoom,14+extra,12+extra),FG,true);
            s.textShadow(2.5f,0xee000000);
            s.label(playNextTitle(item.title,room,18+extra),left,top+41,room,50,18+extra,Color.WHITE,true,2,false);
            s.textShadow(2.5f,0xdd000000);
            s.box(left,top+height-17,room,5,2.5f,0x5cffffff);
            s.box(left,top+height-17,item.progressWidth(room),5,2.5f,0xfffffbf4);
            if(on)frame(v,x,top,width,height,rad);
            hit(row,i,x,top,width,height);
        }
        if(start>0)rowArrow(row,start-1,22,top,height,false);
        if(end<row.ids.size())rowArrow(row,end,920,top,height,true);
    }
    int radius(){return new int[]{3,12,24}[layout.shape];}
    void sampleAppCells(Layout layout,MainActivity.Page page) {
        this.layout=layout;
        edit=page;
        extra=layout.largeText?2:0;
        demoFocus=false;
        wallpaper(null);
        ArrayList<String> ids=new ArrayList<>();
        for(String id:model.items(layout.here(),"apps")) {
            TvApp app=model.app(id);
            if(app!=null && !app.input)ids.add(id);
        }
        if(ids.isEmpty())for(TvApp app:model.apps)if(!app.input)ids.add(app.id);
        if(ids.isEmpty())ids.add("all");
        if(layout.mode==1) {
            for(int i=0;i<Math.min(2,ids.size());i++)FeatureHome.tile(this,ids.get(i),48+i*442,174,422,187,PLAIN,false);
        } else {
            drawRow(new Home.Row("apps","Приложения",ids),210,0);
        }
    }
    void drawRow(Home.Row r,int y,int count) {
        boolean apps=Home.shortcuts(r.key);
        boolean inputs=r.key.equals("inputs");
        Integer override=layout.here().sizes.get(r.key);
        int scale=override==null?layout.size:override;
        int gap=12+layout.gap*4;
        int n=apps?(inputs?6-scale:10-2*scale):count==4?4:6-scale;
        int step=(864+gap)/n,width=step-gap;
        int height=apps?(inputs?68+10*scale:Math.min(width,76+12*scale)):Math.min(96,width*9/16);
        int col=column(r);
        int start=Math.max(0,Math.min(col-n+2,r.ids.size()-n));
        for(int i=start;i<Math.min(start+n,r.ids.size());i++) {
            String id=r.ids.get(i),title=label(id);
            Layout.Style v=style(r,i);
            boolean on=focused(r,i);
            boolean styled=on&&styledFocus();
            int h=v.extent(height,6),w=apps&&!inputs?h:v.extent(width,6);
            int x=MARGIN+(i-start)*step+(width-w)/2,top=y+(height-h)/2,rad=radius();
            TvApp app=apps?model.app(id):null;
            int bg=fill(v,styled,apps?CellAppearance.APP_SHELF:TILE);
            int transparency=apps && (id.equals("all") || app!=null && !app.input) && !(styled && v.frame==1)
                ?layout.appTransparency:CellAppearance.DEFAULT;
            if(apps)glassCell(x,top,w,h,rad,bg,transparency);
            else s.box(x,top,w,h,rad,bg);
            if(apps){
                Integer chosen=layout.here().sizes.get(id);
                int icon=chosen==null?1:chosen;
                int side=Math.round(h*(app==null||app.input?.46f+(icon-1)*.09f:icon==0?.62f:icon==1?.84f:.98f));
                if(v.fill!=0 || v.frame==1 && styled)side=Math.min(side,h-12);
                int ix=x+(w-side)/2,iy=top+(h-side)/2;
                if(app!=null && app.icon!=null && !app.input)s.icon(tileIcons.get(app.icon),ix,iy,side);
                else {
                    String mark=app==null?"all":id.equals("input/sources")?"sources":"input";
                    s.icon(new Mark(mark,foreground(bg)),ix,iy,side);
                }
            }else{
                Film f=model.film(id);Program p=model.program(id);
                String art=f!=null?f.poster:p!=null?p.artUri:null;
                if(!s.art(art,x,top,w,h,rad) && art==null)s.icon(fallback,x+w/2f-18,top+h/2f-18,36);
                if(v.fill!=0 || styled && v.frame==1)s.shape(x,top,w,h,rad,0,bg,6);
            }
            if(on)frame(v,x,top,w,h,rad);
            if(layout.labels && !(on && backdrop)){
                String caption=id.equals("all")?"Все":title;
                float size=fit(caption,width+3,15.5f+extra+(v.size-1)*2,13+(v.size-1));
                s.label(caption,MARGIN+(i-start)*step-4,y+height+9,width+8,26,size,styled?Color.WHITE:0xffe6ebf4,styled,1,apps);
                s.font(v.font);
                s.textShadow(1.2f,0f,Color.BLACK);
            }
            hit(r,i,x,top,w,h);
        }
        if(start>0)rowArrow(r,start-1,22,y,height,false);
        if(start+n<r.ids.size())rowArrow(r,start+n,920,y,height,true);
    }
    private void rowArrow(Home.Row row,int column,int x,int y,int height,boolean next) {
        s.text(next?"›":"‹",x,y,18,height,23,FG,true);
        if(edit==null)s.action(next?"Следующие карточки":"Предыдущие карточки",x-5,y+height/2-28,28,56,
            false,()->model.select(row,column),host::draw,null);
    }
    String providers(Film f,String key) {
        StringBuilder text=new StringBuilder();
        for(ServiceLink link:f.services){
            if(key!=null&&!key.equals("hero")&&!model.matches(layout.here(),key,f,link))continue;
            if(text.length()>0)text.append("   ·   ");
            text.append(link.provider.name);
        }
        return text.toString();
    }
    final Mark prefs=new Mark("settings",FG);
    void shortcut(TvApp app,int x,int y,int size){
        if(!app.input && app.icon!=null){
            s.icon(tileIcons.get(app.icon),x,y,size);return;
        }
        Mark graphic=app.id.equals("input/sources")?source:
            app.input?input:fallback;
        float inset=size*.18f;
        s.icon(graphic,x+inset,y+inset,size-2*inset);
    }

    /** Monochrome pictograms for TV targets that do not supply a launcher icon. */
    static final class Mark extends Drawable {
        final String key;
        final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
        Mark(String key,int color){
            this.key=key;
            pen.setColor(color);
            pen.setStyle(Paint.Style.STROKE);
            pen.setStrokeCap(Paint.Cap.ROUND);
            pen.setStrokeJoin(Paint.Join.ROUND);
            pen.setStrokeWidth(1.75f);
        }
        @Override public int getIntrinsicWidth(){return 24;}
        @Override public int getIntrinsicHeight(){return 24;}
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
        @Override public void setAlpha(int a){pen.setAlpha(a);}
        @Override public void setColorFilter(ColorFilter f){pen.setColorFilter(f);}
        @Override public void draw(Canvas c) {
            Rect r=getBounds();
            c.save();
            c.translate(r.left,r.top);
            c.scale(r.width()/24f,r.height()/24f);
            switch(key){
                case "home":
                    c.drawLine(2,11,12,3,pen);c.drawLine(12,3,22,11,pen);
                    c.drawLine(5,9,5,21,pen);c.drawLine(19,9,19,21,pen);c.drawLine(5,21,19,21,pen);
                    c.drawLine(12,16,12,21,pen);break;
                case "timer":
                    c.drawCircle(12,13,8,pen);c.drawLine(9,2,15,2,pen);
                    c.drawLine(12,13,15,9,pen);c.drawLine(18,6,20,4,pen);break;
                case "saved":
                    Path b=new Path();b.moveTo(5,3);b.lineTo(19,3);b.lineTo(19,21);b.lineTo(12,16);b.lineTo(5,21);b.close();c.drawPath(b,pen);break;
                case "search":
                    c.drawCircle(10,10,7,pen);
                    c.drawLine(15,15,21,21,pen);break;
                case "watch":
                    c.drawRoundRect(2,5,22,18,3,3,pen);
                    c.drawLine(8,21,16,21,pen);
                    c.drawLine(10,9,10,14,pen);
                    c.drawLine(10,9,15,11.5f,pen);
                    c.drawLine(10,14,15,11.5f,pen);break;
                case "inputs": case "sources":
                    c.drawRoundRect(6,4,22,20,3,3,pen);
                    c.drawLine(2,12,16,12,pen);
                    c.drawLine(12,8,16,12,pen);
                    c.drawLine(12,16,16,12,pen);break;
                case "input":
                    c.drawRoundRect(5,6,19,16,3,3,pen);
                    c.drawLine(9,3,9,6,pen);
                    c.drawLine(15,3,15,6,pen);
                    c.drawLine(12,16,12,21,pen);break;
                case "settings":
                    c.drawLine(3,7,6,7,pen);c.drawLine(12,7,21,7,pen);c.drawCircle(9,7,3,pen);
                    c.drawLine(3,17,12,17,pen);c.drawLine(18,17,21,17,pen);c.drawCircle(15,17,3,pen);break;
                default:
                    for(int i=0;i<4;i++){
                        float x=3+(i%2)*10,y=3+(i/2)*10;
                        c.drawRoundRect(x,y,x+7,y+7,1.8f,1.8f,pen);
                    }
            }
            c.restore();
        }
    }
}
