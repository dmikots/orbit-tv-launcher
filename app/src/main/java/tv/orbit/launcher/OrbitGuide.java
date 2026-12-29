package tv.orbit.launcher;

final class OrbitGuide {
    enum Step {
        WELCOME("Orbit TV"), HOME("Кнопка Home"), PLAY_NEXT("Продолжить просмотр");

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

    static String playNextDescription(PlayNext state) {
        return state==PlayNext.HIDDEN
            ?"Здесь можно показывать фильмы и сериалы, которые вы не досмотрели."
            :"На главной появятся фильмы и сериалы, которые вы не досмотрели. Список передают приложения.";
    }

    static String playNextHint(PlayNext state) {
        switch(state) {
            case UNSUPPORTED:return "Этот список недоступен на вашей версии Android TV.";
            case HIDDEN:return "Ряд скрыт.";
            case VISIBLE:return "Ряд включён.";
            default:return "Пока список пуст.";
        }
    }

    static String playNextAction(boolean enabled) {
        return enabled?"Скрыть ряд":"Показывать ряд";
    }
}
