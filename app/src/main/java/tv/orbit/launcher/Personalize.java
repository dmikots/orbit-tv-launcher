package tv.orbit.launcher;

import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.provider.Settings;
import java.util.*;
import tv.orbit.launcher.MainActivity.Page;

final class Personalize {
    private static final String HOME_DIM="Затемнение главной";
    static final String APP_CELLS="Фон приложений";
    private final Editor e;
    private final MainActivity a;
    private final Layout l;
    Personalize(Editor editor) { e=editor; a=e.a; l=e.draft; }
    interface Pick { void set(int index); }
    private void choice(Page page,String title,String[] names,int current,Pick pick) {
        choice(page,title,names,current,pick,null);
    }
    private void choice(Page page,String title,String[] names,int current,Pick pick,int[] cellLevels) {
        boolean wallpaper=title.equals("Обои");
        boolean motion=title.equals("Движение");
        String displayedValue=cellLevels!=null && current==0?names[current].substring(names[current].lastIndexOf(' ')+1):names[current];
        page.add(title+"   ·   "+displayedValue,()->{
            Page options=new Page(title,"",p->{
                if(wallpaper) {
                    p.hint=wallpaperHint();
                } else if(title.equals(HOME_DIM)) {
                    p.hint="Затемнение действует только на фон главной. Яркость заставки сохраняется.";
                } else if(motion && !LoopScenes.isVideo(l.wallpaper)) {
                    p.hint=l.mode==1?"В сетке обычные обои неподвижны."
                        :"Обычные обои начинают двигаться после паузы на главной.";
                } else if(title.equals("Автозапуск")) {
                    p.hint=p.position==0
                        ?"Заставка запускается вручную. Нажмите ОК, чтобы сохранить."
                        :"Заставка включится после паузы на главной. Нажмите ОК, чтобы сохранить.";
                } else if(cellLevels!=null) {
                    p.hint="ОК сохраняет выбор. Назад отменяет предпросмотр.";
                } else {
                    p.hint="Стрелки меняют предпросмотр. Нажмите ОК, чтобы сохранить.";
                }
                for(int i=0;i<names.length;i++){
                    int option=i;
                    p.add(e.check(option==current)+names[i],()->{pick.set(option);a.pop();});
                }
            });
            options.preview=true;
            options.previewChoice=true;
            options.cellLevels=cellLevels;
            options.wallpaperLoopPreview=wallpaper || (motion && LoopScenes.isVideo(l.wallpaper));
            options.position=current;
            options.step=(x,y)->{
                int value=wallpaper?LoopScenes.pickerPosition(options.position,names.length-1,x,y)
                    :Math.max(0,Math.min(names.length-1,options.position+x+y));
                options.position=value;
                pick.set(value);
            };
            options.cancel=()->{pick.set(current);a.pop();};
            a.push(options);
        });
    }
    private String wallpaperHint(){
        String steps="←/→ — на пять пунктов. ОК — выбрать.";
        if(!LoopScenes.isVideo(l.wallpaper))return steps;
        String number="Видео "+LoopScenes.number(l.wallpaper)+" из "+LoopScenes.COUNT+". ";
        if(LoopVideo.resource(a,LoopScenes.key(l.wallpaper))==0)
            return number+"Ролик недоступен. "+steps;
        if(!l.motion)return number+"Движение выключено. "+steps;
        return number+steps;
    }
    private void toggle(Page p,String name,boolean enabled,Runnable change) {
        p.add(e.check(enabled)+name,()->{change.run();a.draw();});
    }
    void appearance(){
        e.show("Оформление","",p->{
            p.add("Обои и движение",this::wall);
            p.add("Плитки и подписи",this::tiles);
            transparency(p);
            p.add("Верхнее меню",()->Widgets.navigation(e));
            p.add("Часы и погода",this::header);
        });
    }
    private void transparency(Page page) {
        int base=l.mode==1?CellAppearance.APP_GRID:CellAppearance.APP_SHELF;
        int current=l.appTransparency;
        int[] values=CellAppearance.OPTIONS;
        if(current!=CellAppearance.DEFAULT && Arrays.binarySearch(values,current)<0) {
            values=Arrays.copyOf(values,values.length+1);
            values[values.length-1]=current;
            Arrays.sort(values);
        }
        final int[] levels=values;
        String[] names=new String[levels.length];
        names[0]="По умолчанию   ·   "+CellAppearance.percent(base)+"%";
        for(int i=1;i<levels.length;i++)names[i]=levels[i]+"%";
        choice(page,APP_CELLS,names,Arrays.binarySearch(levels,current),
            i->l.appTransparency=levels[i],levels);
    }
    private void header() {
        e.show("Часы и погода","",p->{
            toggle(p,"Часы",l.clock,()->l.clock=!l.clock);
            toggle(p,"Дата",l.date,()->l.date=!l.date);
            p.add("Погода",this::weather);
        });
    }
    private void weather(){
        OrbitMetrics.report(a,OrbitMetrics.Event.WEATHER_SETTINGS_OPENED);
        e.show("Погода","",p->{
            WeatherReading reading=a.weather.current(l.weatherCity);
            String status;
            if(!l.weatherEnabled)status="Погода скрыта.";
            else if(reading!=null) {
                status=l.weatherCity.name+" · "+reading.temperature();
                if(!reading.type.label.isEmpty())status+=" · "+reading.type.label;
                status+=".";
            } else if(a.weather.loading(l.weatherCity))status="Загрузка погоды…";
            else status="Погода пока недоступна.";
            p.hint=status+" Данные Open-Meteo.com.";
            toggle(p,"Показывать на главной",l.weatherEnabled,()->l.weatherEnabled=!l.weatherEnabled);
            p.add("Город   ·   "+l.weatherCity.name,this::weatherCities);
            p.add("Источник   ·   Open-Meteo.com",()->weatherLink("https://open-meteo.com/"));
            p.add("Лицензия   ·   CC BY 4.0",()->weatherLink("https://creativecommons.org/licenses/by/4.0/"));
        });
    }
    private void weatherLink(String url) {
        try {
            Intent view=new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE);
            ResolveInfo target=a.getPackageManager().resolveActivity(view,android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
            if(target==null || target.activityInfo==null ||
                    "com.android.tv.frameworkpackagestubs".equals(target.activityInfo.packageName)) {
                a.notice("Откройте ссылку на телефоне. На телевизоре нет браузера.");
                return;
            }
            a.startActivity(view);
        } catch(RuntimeException unavailable) {
            a.notice("Нет браузера. Откройте на телефоне "+url);
        }
    }
    private void weatherCities(){
        e.show("Город для погоды","Выберите город или найдите его по названию.",p->{
            p.add("Найти город",this::weatherSearch);
            if(!l.weatherCity.isPreset())
                p.add(e.check(true)+l.weatherCity.label(),a::pop);
            for(WeatherCity city:WeatherCity.PRESETS) p.add(e.check(city.sameLocation(l.weatherCity))
                +city.name,()->{l.weatherCity=city;a.pop();});
        });
    }
    private void weatherSearch(){
        e.dialog=new OrbitNameDialog(a,"Название города","",query->{
            if(e.draft!=l)return;
            if(query.codePointCount(0,query.length())<2){
                a.notice("Введите не меньше двух букв.");
                return;
            }
            cityResults(query);
        });
        OrbitNameDialog dialog=e.dialog;
        dialog.dialog.setOnDismissListener(ignored->{if(e.dialog==dialog)e.dialog=null;});
    }
    private void cityResults(String query){
        List<WeatherCity> results=new ArrayList<>();
        Page page=e.show("Поиск города","Ищем «"+query+"»…",p->{
            for(WeatherCity city:results)p.add(city.label(),()->{
                l.weatherCity=city;
                a.pages.pop();
                a.pop();
            });
            p.add("Назад",a::pop);
        });
        a.weather.search(query,cities->{
            if(e.draft!=l || !a.pages.contains(page))return;
            if(cities==null)page.hint="Поиск городов недоступен. Попробуйте позже или выберите город из списка.";
            else if(cities.isEmpty())page.hint="По запросу «"+query+"» ничего не найдено.";
            else {
                results.addAll(cities);
                page.hint="Выберите город по названию, региону и стране.";
            }
            page.position=0;
            a.draw();
        });
    }
    private void wall(){
        e.show("Обои и движение","Заставка включается на главном экране.",p->{
            p.wallpaperLoopPreview=p.position==0 || (p.position==1 && LoopScenes.isVideo(l.wallpaper));
            List<String> backgrounds=new ArrayList<>(Arrays.asList("На закате","Орбита",a.getString(R.string.wallpaper_planet_title),"Тёмный","Моя фотография"));
            for(int id=LoopScenes.FIRST;id<=LoopScenes.LAST;id++)backgrounds.add(LoopScenes.name(id));
            boolean photo=!l.photo.isEmpty();
            if(!photo)backgrounds.remove(4);
            int current=!photo && l.wallpaper>=LoopScenes.FIRST?l.wallpaper-1:l.wallpaper;
            choice(p,"Обои",backgrounds.toArray(new String[0]),current,v->l.wallpaper=!photo && v>=4?v+1:v);
            if(LoopScenes.isVideo(l.wallpaper))
                choice(p,"Движение",new String[]{"Выкл.","Вкл."},l.motion?1:0,v->l.motion=v==1);
            else
                choice(p,"Движение",new String[]{"Выкл.","Лёгкое","Плавное"},!l.motion?0:l.strongMotion?2:1,
                    v->{l.motion=v!=0;l.strongMotion=v==2;});
            choice(p,HOME_DIM,new String[]{"Лёгкое","Среднее","Сильное"},l.dim,v->l.dim=v);
            choice(p,"Автозапуск",new String[]{"Выкл.","Через 1 мин","Через 3 мин","Через 5 мин","Через 10 мин"},
                LoopScenes.idleIndex(l.screensaverMinutes),v->l.screensaverMinutes=LoopScenes.IDLE_MINUTES[v]);
            p.add("Запустить заставку",()->WallpaperSaver.open(a,l));
            if(PhotoPicker.available(a))p.add("Выбрать фотографию",()->PhotoPicker.open(a));
            else p.add("Своя фотография",()->a.notice("На телевизоре нет приложения для выбора фото."));
        });
    }
    private void tiles(){
        e.show("Плитки и подписи","Размер отдельного ряда можно изменить в разделе «Ряды и источники».",p->{
            choice(p,"Размер плиток",new String[]{"Мелкие","Обычные","Крупные"},l.size,v->l.size=v);
            choice(p,"Углы",new String[]{"Прямые","Мягкие","Круглые"},l.shape,v->l.shape=v);
            choice(p,"Интервал",new String[]{"Узкий","Средний","Широкий"},l.gap,v->l.gap=v);
            choice(p,"Рамка",new String[]{"Белая","Мята","Небо","Янтарь","Сирень"},l.accent,v->l.accent=v);
            toggle(p,"Подписи",l.labels,()->l.labels=!l.labels);
            toggle(p,"Названия рядов",l.titles,()->l.titles=!l.titles);
            toggle(p,"Крупный текст",l.largeText,()->l.largeText=!l.largeText);
        });
    }
    static boolean defaultHome(MainActivity a) {
        if(!Variant.HOME)return false;
        try{
            Intent home=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            ResolveInfo target=a.getPackageManager().resolveActivity(home,0);
            return target!=null && target.activityInfo!=null &&
                a.getPackageName().equals(target.activityInfo.packageName);
        }catch(RuntimeException ignored){return false;}
    }
    static Intent homeSettingsIntent(MainActivity a) {
        if(!Variant.HOME)return null;
        try {
            Intent settings=new Intent(Settings.ACTION_HOME_SETTINGS);
            return settings.resolveActivity(a.getPackageManager())!=null?settings:null;
        } catch(RuntimeException ignored) {
            return null;
        }
    }
    void remote(){
        e.show("Пульт и запуск","Цветные кнопки работают на главной, если телевизор передаёт их Orbit.",p->{
            p.add("Главный экран",this::homeSettings);
            p.add("Назначения кнопок",this::keys);
            p.add("Стартовая плитка",this::startTile);
            toggle(p,"Аэромышь",l.airMouse,()->l.airMouse=!l.airMouse);
            toggle(p,"Запоминать фокус",l.restore,()->l.restore=!l.restore);
            toggle(p,"Переход по кругу",l.wrap,()->l.wrap=!l.wrap);
        });
    }
    static final String[] ACTIONS={"В начало","Все приложения","Поиск","Моё","Настройки","Входы","Где смотреть","Действия плитки"};
    private void homeSettings(){
        e.show("Главный экран","",p->{
            boolean current=defaultHome(a);
            p.hint=!Variant.HOME?"Чтобы сменить главный экран, установите Orbit TV Home.":
                current?"Home открывает Orbit. В настройках Android можно вернуть прежний экран.":
                "Чтобы при нажатии Home открывался Orbit, выберите его в настройках телевизора.";
            Intent settings=homeSettingsIntent(a);
            if(settings!=null)
                p.add("Открыть настройки ТВ",()->{
                    try{e.checkpoint();a.startActivity(settings);}
                    catch(RuntimeException ignored){a.notice("Не удалось открыть выбор главного экрана.");}
                });
            else if(Variant.HOME)p.hint=current?"Home открывает Orbit.":"На этом телевизоре нельзя сменить главный экран из Orbit.";
            choice(p,"Повторное нажатие Home",ACTIONS,l.homeAction,v->l.homeAction=v);
            p.add("Назад",a::pop);
        });
    }
    private void keys(){
        e.show("Назначения кнопок","На главной удерживайте ОК, чтобы открыть меню плитки.",p->{
            String[] keys=ACTIONS.clone();keys[0]="Как обычно";
            choice(p,"Меню",keys,l.menuAction,v->l.menuAction=v);
            choice(p,"Красная",keys,l.redAction,v->l.redAction=v);
            choice(p,"Зелёная",keys,l.greenAction,v->l.greenAction=v);
            choice(p,"Жёлтая",keys,l.yellowAction,v->l.yellowAction=v);
            choice(p,"Синяя",keys,l.blueAction,v->l.blueAction=v);
        });
    }
    private void startTile(){
        e.show("Стартовая плитка","Эта плитка выделяется при запуске. Нажмите ОК, чтобы открыть её.",p->{
            Layout.Mode m=l.here();
            p.add(e.check(m.start.isEmpty()&&!l.restore)+"Первая плитка",()->{m.start=m.startRow="";l.restore=false;a.pop();});
            for(Home.Row row:a.home.build(l)) {
                if(row.key.equals("top")||row.key.equals("footer"))continue;
                for(String id:row.ids) {
                    if(id.equals("edit"))continue;
                    boolean on=!l.restore&&id.equals(m.start)&&row.key.equals(m.startRow);
                    p.add(e.check(on)+a.home.label(m,id)+(row.name.isEmpty()?"":"   ·   "+row.name),()->{
                        m.start=id;m.startRow=row.key;l.restore=false;a.pop();
                    });
                }
            }
        });
    }
}
