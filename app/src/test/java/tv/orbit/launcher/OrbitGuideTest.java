package tv.orbit.launcher;

import static tv.orbit.launcher.OrbitGuide.Step.*;
import static tv.orbit.launcher.OrbitGuide.HomeAccess.*;
import static tv.orbit.launcher.OrbitGuide.PlayNext.*;

public final class OrbitGuideTest {
    public static void main(String[] args) {
        assert OrbitGuide.shouldOpenAutomatically(false,true);
        assert !OrbitGuide.shouldOpenAutomatically(true,true);
        assert !OrbitGuide.shouldOpenAutomatically(false,false);
        assert WELCOME.next()==HOME && HOME.next()==PLAY_NEXT && PLAY_NEXT.next()==null;
        assert OrbitGuide.Step.values().length==3;
        assert OrbitGuide.resumeStep(null,false)==WELCOME;
        assert OrbitGuide.resumeStep("PLAY_NEXT",false)==PLAY_NEXT;
        assert OrbitGuide.resumeStep("PLAY_NEXT",true)==HOME;
        assert OrbitGuide.resumeStep("unknown",false)==WELCOME;
        assert OrbitGuide.homeAccess(false,false,true)==APP_ONLY;
        assert OrbitGuide.homeAccess(true,true,false)==SELECTED;
        assert OrbitGuide.homeAccess(true,false,true)==CHOOSER;
        assert OrbitGuide.homeAccess(true,false,false)==MANUAL;
        assert OrbitGuide.focusAfterHomeChooser(CHOOSER)==1;
        assert OrbitGuide.focusAfterHomeChooser(SELECTED)==0;
        assert OrbitGuide.focusAfterHomeChooser(MANUAL)==0;
        assert OrbitGuide.playNext(false,true,true)==UNSUPPORTED;
        assert OrbitGuide.playNext(true,false,true)==HIDDEN;
        assert OrbitGuide.playNext(true,true,false)==EMPTY;
        assert OrbitGuide.playNext(true,true,true)==VISIBLE;
        assert OrbitGuide.playNextHint(EMPTY).equals("Пока список пуст.");
        assert OrbitGuide.playNextHint(HIDDEN).equals("Ряд скрыт.");
        assert OrbitGuide.playNextDescription(HIDDEN)
            .equals("Здесь можно показывать фильмы и сериалы, которые вы не досмотрели.");
        assert OrbitGuide.playNextDescription(VISIBLE).startsWith("На главной появятся");
        assert OrbitGuide.playNextAction(true).equals("Скрыть ряд");
        assert OrbitGuide.playNextAction(false).equals("Показывать ряд");
        Layout layout=new Layout();
        layout.content=false;
        assert layout.copy().playNext;
        assert !Layout.decode(layout.encodeLegacy()).playNext;
        layout.playNext=false;
        assert !layout.copy().playNext;
        layout.content=true;
        assert !layout.copy().playNext;
        layout.appTransparency=25;
        layout.channelTransparency=50;
        Layout restored=layout.copy();
        assert !restored.playNext && restored.appTransparency==25 && restored.channelTransparency==50;
        System.out.println("OrbitGuideTest passed");
    }
}
