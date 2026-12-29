package tv.orbit.launcher;

import java.util.HashSet;
import java.util.Set;

public final class LoopScenesTest {
    public static void main(String[] args) {
        keepsLegacyWallpaperIndices();
        roundTripsIdleAndLiveWallpaperWithExistingStyle();
        cyclesScenesWithoutChangingWallpaper();
        keepsVideoChoicesFromOlderVersions();
        stepsFiveInLongPickerWithoutWrapping();
        respectsIdleBoundaryAndDisabledSetting();
        System.out.println("LoopScenesTest passed");
    }

    private static void keepsLegacyWallpaperIndices() {
        Layout layout = new Layout();
        layout.wallpaper = 4;
        layout.photo = "photo-12345678-4321-1234-4321-123456789012.jpg";
        assert layout.copy().wallpaper == 4;
        assert layout.copy().photo.equals(layout.photo);
        assert layout.copy().screensaverMinutes == 0;
        assert !LoopScenes.isVideo(3);
        assert !LoopScenes.isVideo(4);
        assert Layout.decode(layout.encodeLegacy()).screensaverMinutes == 0;
    }

    private static void roundTripsIdleAndLiveWallpaperWithExistingStyle() {
        Layout layout = new Layout();
        layout.wallpaper = LoopScenes.FIRST + 1;
        layout.screensaverMinutes = 3;
        layout.motion = false;
        layout.accent = 4;
        Layout.Style style = new Layout.Style();
        style.buttonSize = 2;
        layout.styles.put("top|timer", style);
        Layout restored = layout.copy();
        assert restored.wallpaper == 6;
        assert restored.screensaverMinutes == 3;
        assert !restored.motion;
        assert restored.accent == 4;
        assert restored.styles.get("top|timer").buttonSize == 2;
        layout.screensaverMinutes = 2;
        assert layout.copy().screensaverMinutes == 0;
        layout.wallpaper = 25;
        assert layout.copy().wallpaper == 0;
    }

    private static void cyclesScenesWithoutChangingWallpaper() {
        assert LoopScenes.firstFor(1) == 5;
        assert LoopScenes.firstFor(6) == 6;
        assert LoopScenes.next(5) == 6;
        assert LoopScenes.next(6) == 7;
        assert LoopScenes.next(7) == 8;
        assert LoopScenes.next(24) == 5;
        assert LoopScenes.key(5).equals("winter");
        assert LoopScenes.key(6).equals("aurora");
        assert LoopScenes.key(7).equals("coast");
    }

    private static void keepsVideoChoicesFromOlderVersions() {
        assert LoopScenes.COUNT == 20;
        Set<String> keys = new HashSet<>();
        for(int id=5;id<=24;id++) {
            Layout older = new Layout();
            older.wallpaper = id;
            assert older.copy().wallpaper == id;
            assert keys.add(LoopScenes.key(id));
            assert LoopScenes.number(id) == id-4;
            assert !LoopScenes.name(id).isEmpty();
        }
        assert LoopScenes.key(5).equals("winter");
        assert LoopScenes.key(6).equals("aurora");
        assert LoopScenes.key(7).equals("coast");
        assert LoopScenes.key(24).equals("fire");
    }

    private static void stepsFiveInLongPickerWithoutWrapping() {
        assert LoopScenes.pickerPosition(7,24,1,0) == 12;
        assert LoopScenes.pickerPosition(7,24,-1,0) == 2;
        assert LoopScenes.pickerPosition(2,24,-1,0) == 0;
        assert LoopScenes.pickerPosition(23,24,1,0) == 24;
        assert LoopScenes.pickerPosition(23,24,0,-1) == 22;
        assert LoopScenes.pickerPosition(24,24,0,1) == 24;
    }

    private static void respectsIdleBoundaryAndDisabledSetting() {
        assert LoopScenes.remaining(0, 100, 8_000_000) == -1;
        assert LoopScenes.remaining(3, 10_000, 10_000) == 180_000;
        assert LoopScenes.remaining(3, 10_000, 189_999) == 1;
        assert LoopScenes.remaining(3, 10_000, 190_000) == 0;
        assert LoopScenes.remaining(3, 10_000, 400_000) == 0;
    }
}
