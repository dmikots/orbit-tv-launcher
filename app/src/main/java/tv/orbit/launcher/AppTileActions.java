package tv.orbit.launcher;

import static tv.orbit.launcher.OrbitMetrics.Event.APP_TILE_ACTION;
import static tv.orbit.launcher.OrbitMetrics.Event.APP_UNINSTALL_RESULT;
import static tv.orbit.launcher.OrbitMetrics.Value.*;
import static tv.orbit.launcher.Stage.FG;
import static tv.orbit.launcher.Stage.SUB;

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
    private static final int PANEL_Y=480;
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
                if(deletion==Deletion.AVAILABLE)p.add(DELETE,()->actions.manage(selected,deletion));
                else if(deletion==Deletion.DETAILS)p.add("Сведения в Android",()->actions.manage(selected,deletion));
                p.add(MORE,()->actions.more(selected,id));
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

    static void render(MainActivity host,Stage s,HomeRenderer renderer,Panel page) {
        s.previewViewport(0,0,960);
        renderer.renderBackdrop(host.layout);
        s.viewport(false);
        s.box(0,0,960,540,0,0x31050810);
        s.shape(46,PANEL_Y,868,42,12,0xfa151d2b,0x617c91aa,1);
        s.text(page.name,63,PANEL_Y+3,219,36,host.layout.largeText?19:17,FG,true);
        int index=0;
        if(page.movable)button(s,page,index++,286,171);
        else disabled(s,renderer,MOVE,"Некуда переместить",286,171);
        if(page.deletion==Deletion.AVAILABLE || page.deletion==Deletion.DETAILS)button(s,page,index++,467,234);
        else disabled(s,renderer,DELETE,page.deletion.note,467,234);
        button(s,page,index,711,190);
    }

    private static void disabled(Stage s,HomeRenderer renderer,String title,String note,int x,int width) {
        int content=width-26;
        s.text(title,x+13,PANEL_Y+2,content,18,16,Stage.DIM,true);
        s.text(note,x+13,PANEL_Y+20,content,20,renderer.fit(note,content-2,17,15),SUB,false);
    }

    private static void button(Stage s,Panel page,int index,int x,int width) {
        MainActivity.Entry entry=page.entries.get(index);
        String key="app-tile-action:"+index;
        boolean selected=index==page.position;
        boolean focused=s.actionFocused(key,selected);
        s.box(x,PANEL_Y+4,width,34,8,focused?FG:0xff222e41);
        s.label(entry.name,x+6,PANEL_Y+4,width-12,34,18,focused?0xff15202d:FG,focused,1,true);
        s.action(key,entry.name,x,PANEL_Y+2,width,38,selected,()->page.select(index),entry.run,null);
    }
}
