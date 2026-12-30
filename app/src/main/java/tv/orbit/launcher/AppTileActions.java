package tv.orbit.launcher;

import static tv.orbit.launcher.OrbitMetrics.Event.APP_TILE_ACTION;
import static tv.orbit.launcher.OrbitMetrics.Event.APP_UNINSTALL_RESULT;
import static tv.orbit.launcher.OrbitMetrics.Value.*;

import android.app.Activity;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.PackageInstaller;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Bundle;
import android.os.UserManager;
import android.provider.Settings;
import java.util.ArrayList;
import java.util.List;
import tv.orbit.launcher.AppActionModel.Deletion;
import tv.orbit.launcher.MainActivity.Page;
import tv.orbit.launcher.data.TvApp;

final class AppTileActions {
    private static final int REQUEST_DELETE=7143, REQUEST_DETAILS=7144;
    private static final String PENDING="appTileUninstall";
    private static final int SYSTEM=ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP;
    private static final String MOVE="Переместить", DELETE="Удалить с ТВ", MORE="Ещё";
    private final MainActivity host;
    private Selection uninstalling;

    AppTileActions(MainActivity host){this.host=host;}

    private static final class Selection {
        final String packageName, row;
        final int column;
        Selection(String packageName,String row,int column){
            this.packageName=packageName;
            this.row=row;
            this.column=column;
        }
    }

    private static final class Removal {
        final Deletion status;
        final Intent intent;
        Removal(Deletion status,Intent intent){this.status=status;this.intent=intent;}
    }

    static final class Panel extends Page {
        final boolean movable;
        final Deletion deletion;
        Panel(AppTileActions actions,String label,Selection selected,String id,boolean movable,Deletion deletion){
            super(label,"",p->{
                if(movable)p.add(MOVE,()->actions.move(selected,id));
                p.add(MORE,()->actions.more(selected,id));
                if(deletion==Deletion.AVAILABLE)p.add(DELETE,()->actions.manage(selected,deletion));
                else if(deletion==Deletion.DETAILS)p.add("Сведения в Android",()->actions.manage(selected,deletion));
            });
            this.movable=movable;
            this.deletion=deletion;
            step=(x,y)->position=AppActionModel.popupPosition(position,x,y,entries.size());
        }
    }

    boolean open(){
        if(!host.pages.isEmpty() || host.home.rows.isEmpty())return false;
        String id=host.home.id();
        TvApp app=host.home.app(id);
        if(app==null || app.input)return false;
        Home.Row row=host.home.row();
        Selection selected=new Selection(app.packageName,row.key,host.home.column(row));
        String label=row.key.equals("top")?host.home.navLabel(host.layout,id):host.home.label(host.layout.here(),id);
        host.push(new Panel(this,label,selected,id,Widgets.canMoveHomeApp(host,row.key,id),removal(app.packageName).status));
        return true;
    }

    private void move(Selection selected,String id) {
        OrbitMetrics.report(host,APP_TILE_ACTION,APP_ACTION_MOVE);
        host.pages.pop();
        Widgets.moveHomeApp(host,selected.row,id,selected.column);
        if(host.pages.isEmpty())host.draw();
    }

    private void more(Selection selected,String id) {
        OrbitMetrics.report(host,APP_TILE_ACTION,APP_ACTION_MORE);
        host.pages.pop();
        for(Home.Row row:host.home.rows)if(row.key.equals(selected.row) && row.ids.contains(id)) {
            host.home.select(row,Layout.choose(id,row.ids,selected.column));
            Widgets.open(host);
            return;
        }
        host.draw();
    }

    private Removal removal(String packageName) {
        PackageManager pm=host.getPackageManager();
        try {
            ApplicationInfo app=pm.getApplicationInfo(packageName,0);
            ResolveInfo home=pm.resolveActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),0);
            boolean owner=host.getPackageName().equals(packageName) ||
                home!=null && home.activityInfo!=null && packageName.equals(home.activityInfo.packageName);
            DevicePolicyManager policy=(DevicePolicyManager)host.getSystemService(Context.DEVICE_POLICY_SERVICE);
            if(policy!=null)owner|=policy.isDeviceOwnerApp(packageName) || policy.isProfileOwnerApp(packageName);
            UserManager users=(UserManager)host.getSystemService(Context.USER_SERVICE);
            boolean restricted=users!=null && (users.hasUserRestriction(UserManager.DISALLOW_UNINSTALL_APPS) ||
                users.hasUserRestriction(UserManager.DISALLOW_APPS_CONTROL));
            boolean system=(app.flags&SYSTEM)!=0;
            Intent delete=null, details=null;
            if(!owner && !restricted) {
                if(!system) {
                    delete=systemIntent(pm,packageName,Intent.ACTION_DELETE);
                    if(delete==null)delete=systemIntent(pm,packageName,Intent.ACTION_UNINSTALL_PACKAGE);
                }
                if(delete==null)details=systemIntent(pm,packageName,Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            }
            Deletion route=AppActionModel.deletion(owner,system,restricted,delete!=null,details!=null);
            return new Removal(route,delete!=null?delete:details);
        } catch(PackageManager.NameNotFoundException | RuntimeException unavailable) {
            return new Removal(Deletion.UNAVAILABLE,null);
        }
    }

    private static Intent systemIntent(PackageManager pm,String packageName,String action) {
        Intent intent=new Intent(action,Uri.fromParts("package",packageName,null));
        for(ResolveInfo match:pm.queryIntentActivities(intent,PackageManager.MATCH_DEFAULT_ONLY)) {
            ActivityInfo info=match.activityInfo;
            if(info!=null && info.exported && info.applicationInfo!=null && (info.applicationInfo.flags&SYSTEM)!=0) {
                return intent.setComponent(new ComponentName(info.packageName,info.name));
            }
        }
        return null;
    }

    private void manage(Selection selected,Deletion requested) {
        Removal removal=removal(selected.packageName);
        if(removal.status!=requested || removal.intent==null) {
            host.pop();
            host.notice("Доступные действия изменились. Откройте меню ещё раз.");
            return;
        }
        boolean details=requested==Deletion.DETAILS;
        if(!details) {
            removal.intent.putExtra(Intent.EXTRA_RETURN_RESULT,true);
            OrbitMetrics.report(host,APP_TILE_ACTION,APP_ACTION_REMOVE);
        }
        host.pop();
        uninstalling=selected;
        try {
            host.startActivityForResult(removal.intent,details?REQUEST_DETAILS:REQUEST_DELETE);
        } catch(RuntimeException failure) {
            uninstalling=null;
            if(!details)OrbitMetrics.report(host,APP_UNINSTALL_RESULT,OUTCOME_FAILED);
            host.notice(details?"Не удалось открыть настройки приложения.":"Не удалось открыть окно удаления.");
        }
    }

    boolean result(int request,int result,Intent data) {
        if(request!=REQUEST_DELETE && request!=REQUEST_DETAILS)return false;
        Selection selected=uninstalling;
        uninstalling=null;
        if(selected==null)return true;
        if(packageRemoved(selected.packageName)) {
            OrbitMetrics.report(host,APP_UNINSTALL_RESULT,OUTCOME_REMOVED);
            host.editor.forgetUninstalledApp(selected.packageName);
            List<TvApp> remaining=new ArrayList<>();
            for(TvApp app:host.home.apps)if(!selected.packageName.equals(app.packageName))remaining.add(app);
            host.home.apps=remaining;
            host.home.update(host.layout);
            focusNeighbor(selected);
            host.draw();
            host.refresh();
        } else if(request==REQUEST_DELETE) {
            // Some TV uninstallers return RESULT_FIRST_USER even for Cancel.
            // Report only an explicit outcome. Android already shows its own errors.
            int status=data==null?-1:data.getIntExtra(PackageInstaller.EXTRA_STATUS,-1);
            if(result==Activity.RESULT_CANCELED || status==PackageInstaller.STATUS_FAILURE_ABORTED)
                OrbitMetrics.report(host,APP_UNINSTALL_RESULT,OUTCOME_CANCELLED);
            else if(status>=PackageInstaller.STATUS_FAILURE)
                OrbitMetrics.report(host,APP_UNINSTALL_RESULT,OUTCOME_FAILED);
        }
        return true;
    }

    private boolean packageRemoved(String name) {
        try {
            host.getPackageManager().getApplicationInfo(name,0);
            return false;
        } catch(PackageManager.NameNotFoundException absent) {
            return true;
        } catch(RuntimeException unavailable) {
            return false;
        }
    }

    private void focusNeighbor(Selection selected) {
        Home home=host.home;
        for(Home.Row row:home.rows)if(row.key.equals(selected.row)){
            int column=AppActionModel.neighbor(selected.column,row.ids.size());
            if(row.key.startsWith("slot") && row.ids.get(column).equals("all")) {
                int peer=1-column;
                if(!row.ids.get(peer).equals("all"))column=peer;
                else for(Home.Row neighbor:home.rows) {
                    if(neighbor==row || !neighbor.key.startsWith("slot"))continue;
                    if(!neighbor.ids.get(column).equals("all")){home.select(neighbor,column);return;}
                    if(!neighbor.ids.get(peer).equals("all")){home.select(neighbor,peer);return;}
                }
            }
            home.select(row,column);
            return;
        }
        if(!home.rows.isEmpty())home.select(home.row(),home.column(home.row()));
    }

    void save(Bundle state) {
        if(uninstalling==null)return;
        Bundle pending=new Bundle();
        pending.putString("package",uninstalling.packageName);
        pending.putString("row",uninstalling.row);
        pending.putInt("column",uninstalling.column);
        state.putBundle(PENDING,pending);
    }

    void restore(Bundle state) {
        if(state==null)return;
        Bundle pending=state.getBundle(PENDING);
        if(pending==null)return;
        String name=pending.getString("package");
        String row=pending.getString("row");
        if(name!=null && row!=null)uninstalling=new Selection(name,row,pending.getInt("column"));
    }

    private static final int PAPER=0xfffffcf7, INK=0xff112039, DANGER=0xffa01321;
    static void render(MainActivity host,Stage s,HomeRenderer renderer,Panel page) {
        s.previewViewport(0,0,960);
        renderer.renderBackdrop(host.layout);
        s.viewport(false);
        boolean large=host.layout.largeText;
        int width=(page.deletion==Deletion.DETAILS?247:207)+(large?22:0);
        int row=large?47:42, height=row*3+23;
        int center=renderer.anchorCenter, bottom=renderer.anchorBottom;
        int x=AppActionModel.popupLeft(center,width);
        int tip=Math.max(11,Math.min(17,Math.round(renderer.anchorSize*.17f)));
        int y=Math.min(540-height-19,bottom+tip+16);
        // Keep the tip on the selected tile even when the body has to move inward.
        s.shape(x-2,y+2,width+4,height+2,17,0x31000000,0x16000000,2);
        s.panelArt(new Glyph("tip",PAPER),center-tip*.66f,y-tip,tip*1.32f,tip+1);
        s.box(x,y,width,height,15,PAPER);
        int at=y+9;
        int index=0;
        if(page.movable)button(s,page,index++,x,at,width,row,large);
        else unavailable(s,"Некуда переместить",x,at,width,row);
        button(s,page,index++,x,at+row,width,row,large);
        s.box(x+13,at+2*row+2,width-26,1,0,0xffd5d3d0);
        if(page.deletion==Deletion.AVAILABLE || page.deletion==Deletion.DETAILS)
            button(s,page,index,x,at+2*row+5,width,row,large);
        else unavailable(s,page.deletion.note,x,at+2*row+5,width,row);
    }

    private static void unavailable(Stage s,String note,int x,int y,int width,int row) {
        s.label(note,x+8,y,width-16,row,15,0xff626979,false,1,true);
    }
    private static void button(Stage s,Panel page,int index,int x,int y,int width,int row,boolean large) {
        MainActivity.Entry entry=page.entries.get(index);
        boolean focused=index==page.position;
        boolean remove=entry.name.equals(DELETE);
        int color=focused?PAPER:remove?DANGER:INK;
        if(focused)s.box(x+8,y+2,width-16,row-4,11,remove?DANGER:INK);
        int side=large?28:25;
        s.panelArt(new Glyph(entry.name,color),x+23,y+(row-side)*.5f,side,side);
        s.text(entry.name,x+side+34,y,width-side-46,row,large?21:19,color,true);
        s.action(entry.name,x+7,y,width-14,row,focused,()->page.select(index),entry.run,null);
    }

    /** The panel uses one scalable line weight for the four remote-control actions. */
    private static final class Glyph extends android.graphics.drawable.Drawable {
        private final String key;
        private final android.graphics.Paint pen=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        Glyph(String key,int color) {
            this.key=key;
            pen.setColor(color);
            pen.setStrokeWidth(1.9f);
            pen.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            pen.setStrokeJoin(android.graphics.Paint.Join.ROUND);
        }
        @Override public void draw(android.graphics.Canvas c) {
            android.graphics.Rect b=getBounds();
            c.save();
            c.translate(b.left,b.top);
            c.scale(b.width()/24f,b.height()/24f);
            pen.setStyle(android.graphics.Paint.Style.STROKE);
            if(key.equals("tip")) {
                pen.setStyle(android.graphics.Paint.Style.FILL);
                android.graphics.Path path=new android.graphics.Path();
                path.moveTo(0,24); path.lineTo(12,0); path.lineTo(24,24); path.close();
                c.drawPath(path,pen);
            } else if(key.equals(MOVE)) {
                for(int i=0;i<4;i++) {
                    c.drawLine(12,2,12,12,pen);
                    c.drawLine(8.5f,5.5f,12,2,pen);c.drawLine(12,2,15.5f,5.5f,pen);
                    c.rotate(90,12,12);
                }
            } else if(key.equals(MORE)) {
                pen.setStyle(android.graphics.Paint.Style.FILL);
                for(int i=4;i<=20;i+=8)c.drawCircle(i,12,2.1f,pen);
            } else if(key.equals(DELETE)) {
                c.drawLine(3,6,21,6,pen); c.drawRoundRect(5,6,19,22,1.6f,1.6f,pen);
                c.drawRoundRect(9,2,15,6,1,1,pen);
                c.drawLine(10,10,10,18,pen);c.drawLine(14,10,14,18,pen);
            } else {
                c.drawCircle(12,12,10,pen); c.drawLine(12,11,12,17,pen);
                c.drawPoint(12,7,pen);
            }
            c.restore();
        }
        @Override public void setAlpha(int alpha){pen.setAlpha(alpha);}
        @Override public void setColorFilter(android.graphics.ColorFilter f){pen.setColorFilter(f);}
        @Override public int getOpacity(){return android.graphics.PixelFormat.TRANSLUCENT;}
    }
}
