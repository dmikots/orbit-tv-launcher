package tv.orbit.launcher;

final class OrbitGuide {
    enum Step {
        WELCOME("Добро пожаловать!"), HOME("Главный экран"), PLAY_NEXT("Продолжить просмотр");

        final String title;
        Step(String title) { this.title=title; }

        Step next() {
            switch(this) {
                case WELCOME:return HOME;
                case HOME:return PLAY_NEXT;
                default:return null;
            }
        }
    }

    enum HomeAccess { APP_ONLY, SELECTED, CHOOSER, MANUAL }
    enum PlayNext { UNSUPPORTED, HIDDEN, EMPTY, VISIBLE }

    static boolean shouldOpenAutomatically(boolean seen,boolean atHome) {
        return atHome && !seen;
    }

    static Step resumeStep(String stored,boolean returningFromHomeChooser) {
        if(returningFromHomeChooser)return Step.HOME;
        for(Step step:Step.values())if(step.name().equals(stored))return step;
        return Step.WELCOME;
    }

    static HomeAccess homeAccess(boolean candidate,boolean selected,boolean chooserAvailable) {
        if(!candidate)return HomeAccess.APP_ONLY;
        if(selected)return HomeAccess.SELECTED;
        return chooserAvailable?HomeAccess.CHOOSER:HomeAccess.MANUAL;
    }

    static int focusAfterHomeChooser(HomeAccess access) {
        return access==HomeAccess.CHOOSER?1:0;
    }

    static PlayNext playNext(boolean supported,boolean enabled,boolean hasEntries) {
        if(!supported)return PlayNext.UNSUPPORTED;
        if(!enabled)return PlayNext.HIDDEN;
        return hasEntries?PlayNext.VISIBLE:PlayNext.EMPTY;
    }

    static boolean playNextActive(boolean selected,boolean allowed) {
        return selected && allowed;
    }
    static String playNextAccessHint(boolean denied,boolean settings) {
        if(settings)return "Доступ закрыт. Нажмите ОК, чтобы открыть настройки Orbit и разрешить чтение списка телепрограмм.";
        if(denied)return "Доступ не предоставлен. Нажмите ОК, чтобы повторить запрос.";
        return "Чтобы показать недосмотренные фильмы и сериалы, Orbit запросит доступ к списку телепрограмм.";
    }
    static String playNextStatus(boolean enabled,boolean loaded,boolean failed,boolean hasItems) {
        if(!enabled)return "Включите, чтобы видеть на главной недосмотренные фильмы и сериалы.";
        if(!loaded)return "Проверяем список на телевизоре…";
        if(failed)return "Телевизор не передал список. Попробуйте позже.";
        return hasItems?"Выберите фильм или серию на главной, чтобы вернуться к просмотру."
            :"Пока нечего продолжать. Здесь появятся фильмы и сериалы из приложений с поддержкой Play Next.";
    }

    static String playNextDescription(PlayNext state) {
        return state==PlayNext.UNSUPPORTED
            ?"На этой версии Android TV список недосмотренных фильмов и сериалов недоступен."
            :"Показывать на главной фильмы и сериалы, которые вы не досмотрели?";
    }

    static String playNextHint(PlayNext state) {
        return state==PlayNext.UNSUPPORTED ? ""
            : "Список обновляют приложения с поддержкой Play Next.";
    }

    static int playNextFocus(PlayNext state) {
        return state==PlayNext.HIDDEN ? 1 : 0;
    }

    static String playNextAction(boolean show) {
        return show?"Показывать на главной":"Не показывать";
    }
}
