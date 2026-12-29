package tv.orbit.launcher;

import static android.graphics.drawable.GradientDrawable.Orientation.*;
import static tv.orbit.launcher.Stage.*;
import android.graphics.Color;
import tv.orbit.launcher.data.Channel;
import tv.orbit.launcher.data.Program;
import tv.orbit.launcher.data.TvApp;
import tv.orbit.launcher.domain.Film;

/** The four pinned positions and the fixed feature above the first cinema shelf. */
final class FeatureHome {
    private static final int WIDTH=422, HEIGHT=187;

    static void large(HomeRenderer h) {
        boolean hasPlayNext=h.rows.size()>3 && h.rows.get(3).key.equals(Home.PLAY_NEXT);
        int tileHeight=hasPlayNext?126:HEIGHT;
        int rowStep=hasPlayNext?146:204;
        for(int i=0;i<4;i++) {
            Home.Row row=h.rows.get(1+i/2);
            int column=i%2, x=48+442*column, y=76+rowStep*(i/2);
            Layout.Style style=h.style(row,column);
            int width=style.extent(WIDTH,8),height=style.extent(tileHeight,6);
            x+=(WIDTH-width)/2;y+=(tileHeight-height)/2;
            boolean focused=h.focused(row,column);
            tile(h,row.ids.get(column),x,y,width,height,style,focused&&h.styledFocus());
            if(focused)h.frame(style,x,y,width,height,h.radius());
            h.hit(row,column,x,y,width,height);
        }
        if(hasPlayNext)h.cards(h.rows.get(3),366,4,h.rows.get(3).name);
    }

    static void tile(HomeRenderer h,String id,int x,int y,int width,int height,Layout.Style v,boolean selected) {
        Stage s=h.s;
        Film film=h.model.film(id);
        Program program=h.model.program(id);
        String title=h.label(id);
        float size=h.fit(title,width-42,27+h.extra+(v.size-1)*3,21+h.extra);
        h.measure.setTextSize(size);
        boolean wrap=h.measure.measureText(title)>width-40;
        boolean compact=height<160;
        int iconLimit=compact?height-(wrap?90:72):Integer.MAX_VALUE;
        String path=film!=null?film.backdrop:program!=null?program.artUri:null;
        TvApp app=program==null?h.model.app(id):publisher(h,program);
        boolean appTile=film==null && program==null && (id.equals("all") || app!=null && !app.input);
        int transparency=appTile && !(selected && v.frame==1)?h.layout.appTransparency:CellAppearance.DEFAULT;
        s.box(x,y,width,height,h.radius(),CellAppearance.fill(h.fill(v,selected,CellAppearance.APP_GRID),transparency));
        if(!s.art(path,x,y,width,height,h.radius())) {
            if(id.equals("all") && !h.model.apps.isEmpty()) {
                int count=Math.min(5,h.model.apps.size());
                int left=x+(width-76*count+12)/2;
                int side=Math.min(64,iconLimit);
                int top=y+(compact?12:37);
                for(int j=0;j<count;j++)h.shortcut(h.model.apps.get(j),left+j*76+(64-side)/2,top,side);
            } else {
                int side=Math.min((wrap?86:100)+(v.size-1)*8,iconLimit), left=x+(width-side)/2;
                if(app!=null)h.shortcut(app,left,y+14,side);
                else s.icon(new HomeRenderer.Mark(id,FG),left,y+14,side);
            }
        }
        int shadow=Math.min(wrap?123:96,height);
        if(transparency!=100)s.shade(x,y+height-shadow,width,shadow,TOP_BOTTOM,
            0x0006090e,CellAppearance.fade(0x3506090e,transparency),CellAppearance.fade(0xa906090e,transparency),
            CellAppearance.fade(0xdc06090e,transparency),CellAppearance.fade(0xf6090e15,transparency));
        int edge=v.fill==0?0x26ffffff:HomeRenderer.COLORS[v.fill];
        if(selected&&v.frame==1)edge=h.focusColor(v);
        s.shape(x,y,width,height,h.radius(),0,edge,edge==0x26ffffff?1:5);
        if(wrap)s.label(title,x+18,y+height-75,width-36,66,size,Color.WHITE,true,2,false);
        else s.text(title,x+18,y+height-54,width-36,41,size,Color.WHITE,true);
        s.font(v.font);
        if(transparency!=CellAppearance.DEFAULT)s.textShadow(1.2f,0f,Color.BLACK);
    }

    static void cinema(HomeRenderer h,int heroIndex) {
        Home.Row hero=h.rows.get(heroIndex);
        String id=hero.ids.get(0);
        Film film=h.model.film(id);
        Program program=h.model.program(id);
        panorama(h,film,program);
        String title=h.model.title(id);
        float size=h.fit(title,515,57+h.extra,35);
        h.measure.setTextSize(size);
        boolean wrap=h.measure.measureText(title)>520;
        int baseline=film==null?196:157;
        if(wrap)h.s.label(title,46,baseline-86,534,88,size,Color.WHITE,true,2,false);
        else h.s.text(title,46,baseline-75,534,75,size,Color.WHITE,true);
        h.s.textShadow(4f,0xc8000000);
        if(film!=null) {
            h.s.text(film.metadata,49,157,515,29,17+h.extra,SUB,false);
            h.s.textShadow(3.2f,0xe0000000);
            h.s.label(film.description,49,193,469,75,18+h.extra,FG,false,3,false);
            h.s.textShadow(3.2f,0xe0000000);
        }
        String sources=film!=null?h.providers(film,sourceKey(h,id)):publisherName(h,program);
        String action=film!=null?"Выбрать сервис":"Открыть в приложении";
        boolean active=h.focused(hero,0);
        boolean styled=active&&h.styledFocus();
        Layout.Style v=h.style(hero,0);
        int width=v.extent(film!=null?204:267,12),height=v.extent(46,6),y=298-height/2;
        int color=h.fill(v,styled,styled?Color.WHITE:0xff303641);
        h.s.box(48,y,width,height,9,color);
        if(active)h.frame(v,48,y,width,height,9);
        float textSize=h.fit(action,width-12,19+h.extra+(v.size-1)*2,16);
        h.s.label(action,48,y,width,height,textSize,h.foreground(color),true,1,true);
        h.s.font(v.font);
        h.s.text(sources,68+width,275,842-width,46,h.fit(sources,833-width,17+h.extra,15),FG,true);
        h.s.textShadow(3.2f,0xe0000000);
        if(h.edit==null)h.s.action(HomeRenderer.pointerKey(hero,0),action+" · "+title,48,y,width,height,h.row==hero,
            ()->h.model.select(hero,0),h.host::open,h.host::context);

        if(heroIndex+1<h.rows.size()) {
            Home.Row next=h.rows.get(heroIndex+1);
            h.cards(next,342,4,next.key.equals("mix")?"Ещё на вечер":next.name);
        }
    }

    private static void panorama(HomeRenderer h,Film film,Program program) {
        Stage s=h.s;
        String path=film!=null?film.backdrop:program!=null?program.artUri:null;
        if(!h.wallpaper(path) && program!=null) {
            TvApp app=publisher(h,program);
            s.icon(app!=null && app.icon!=null?app.icon:h.antenna,667,98,152);
        }
        s.shadeAtLeft(29,660,314,.8f);
    }

    private static String sourceKey(HomeRenderer h,String id) {
        // A shelf with a single title disappears when it becomes the feature.
        Layout.Mode mode=h.layout.here();
        for(String key:mode.rows)
            if(!key.equals("apps") && h.model.items(mode,key).contains(id))return key;
        return "mix";
    }

    private static TvApp publisher(HomeRenderer h,Program program) {
        for(TvApp app:h.model.apps)if(program.packageName.equals(app.packageName))return app;
        return null;
    }

    private static String publisherName(HomeRenderer h,Program program) {
        if(program==null)return "";
        TvApp app=publisher(h,program);
        if(app!=null)return app.label;
        for(Channel channel:h.model.channels)if(channel.programs.contains(program))return channel.title;
        return "";
    }
}
