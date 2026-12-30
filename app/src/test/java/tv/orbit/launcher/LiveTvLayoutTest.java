package tv.orbit.launcher;

import java.util.Arrays;
import java.util.Collections;

public final class LiveTvLayoutTest {
    private static final String V2_HEADER = "v2:1:15:false4:true5:false4:true1:31:21:11:11:11:01:21:01:01:01:01:0"
        + "4:true4:true5:false4:true4:true5:false0:";
    private static final String OLD_V2 = V2_HEADER
        + "1:74:home6:livetv5:saved10:input/live3:all5:timer8:settings"
        + "1:54:apps6:livetv6:inputs9:channel:77:group:21:410:input/live0:0:3:all1:210:input/live13:tv.demo/.Main1:13:IVI"
        + "1:418:group:2:input/live15:livetv:film-one20:channel:7:program:1412:mix:film-one1:211:livetv:film6:mix:tv"
        + "10:input/live6:inputs5:false4:true1:34:apps1:213:tv.demo/.Main6:livetv7:group:21:310:input/live11:input/hdmi210:program:14"
        + "6:livetv1:16:livetv1:46:livetv4:Эфир10:input/live11:Прямой эфир7:group:29:Избранное10:program:146:livetv"
        + "1:210:input/live1:211:input/hdmi21:11:26:livetv1:03:mix1:1"
        + "1:34:apps10:input/live6:inputs1:46:livetv11:input/hdmi210:input/live10:program:141:01:01:01:0"
        + "11:input/hdmi210:input/live4:true4:true1:01:01:01:0"
        + "1:33:mix4:apps6:inputs1:40:0:0:3:all1:01:01:01:010:program:149:channel:74:true4:true1:01:01:01:0"
        + "1:410:top|livetv1:01:11:01:01:124:input/live|tv.demo/.Main1:01:11:01:01:1"
        + "7:slot0|11:01:11:01:01:420:channel:7|program:141:01:11:01:01:3"
        + "1:35:saved3:Моё6:livetv4:Эфир10:input/live11:Прямой эфир"
        + "1:17:slot0|11:21:55:false5:false6:Казань0:5:55.795:49.122:752:254:true";
    private static final String EARLY_V2_MODE = "1:34:apps6:inputs3:mix1:40:0:0:3:all1:01:01:01:00:0:4:true4:true1:01:01:01:0";
    private static final String EARLY_V2 = V2_HEADER + "1:54:home5:saved3:all5:timer8:settings"
        + EARLY_V2_MODE + EARLY_V2_MODE
        + "1:33:mix4:apps6:inputs1:40:0:0:3:all1:01:01:01:00:0:4:true4:true1:01:01:01:0";
    private static final String OLD_V1 = String.join("␞", "v1", "0", "true", "false", "false", "true",
        "apps␟input/live␟inputs", "input/live␟input/sources␟~␟all", "input/live␟tv.demo/.Main", "IVI",
        "mix:film-one␟inputs:input/live", "mix:tv", "input/live", "false", "true",
        "apps␟inputs␟mix", "~␟~␟~␟all", "", "", "", "", "", "true", "true",
        "mix␟apps␟inputs", "~␟~␟~␟all", "", "", "", "", "", "true", "true");

    public static void main(String[] args) {
        loadsSavedLayout();
        loadsOlderFormats();
        ignoresLegacyPointerSwitch();
        blocksLegacyTabs();
        fitsWatchNextCardsAndKeepsSelectionVisible();
        System.out.println("LiveTvLayoutTest passed");
    }

    private static void loadsSavedLayout() {
        Layout restored = Layout.decode(OLD_V2);
        assert restored.mode == 1 && restored.largeText && !restored.restore;
        assert restored.nav.equals(Arrays.asList("home", "saved", "all", "timer", "settings"));
        assert restored.navNames.equals(Collections.singletonMap("saved", "Моё"));
        Layout.Mode rows = restored.modes[0];
        assert rows.rows.equals(Arrays.asList("apps", "inputs", "channel:7", "group:2"));
        assert rows.groups.keySet().size() == 2;
        assert rows.groups.get("group:2").equals(Arrays.asList("input/hdmi2", "program:14"));
        assert rows.pins.equals(Collections.singletonList("tv.demo/.Main"));
        assert rows.names.size() == 2 && "Избранное".equals(rows.names.get("group:2"));
        assert "livetv".equals(rows.names.get("program:14"));
        assert rows.sizes.equals(Collections.singletonMap("input/hdmi2", 1));
        assert rows.hiddenRows.equals(Collections.singletonMap("mix", 1));
        assert rows.excluded.equals(Arrays.asList("channel:7:program:14", "mix:film-one"));
        assert rows.series.equals(Collections.singletonList("mix:tv"));
        assert rows.hide.equals(Collections.singletonList("IVI"));
        assert rows.start.isEmpty() && rows.startRow.isEmpty();
        assert restored.here().slots.equals(Arrays.asList("", "input/hdmi2", "", "program:14"));
        assert restored.here().start.equals("input/hdmi2") && restored.here().startRow.isEmpty();
        assert restored.modes[2].start.equals("program:14") && restored.modes[2].startRow.equals("channel:7");
        assert restored.styles.size() == 2 && restored.styles.get("slot0|1").buttonSize == 2;
        assert restored.styles.get("channel:7|program:14").frame == 3;
        assert restored.screensaverMinutes == 5 && !restored.weatherEnabled;
        assert restored.weatherCity.name.equals("Казань") && restored.homeAction == 2;
        assert restored.appTransparency == 75 && restored.channelTransparency == 25;
        assert restored.playNext && !restored.content;
        String cleaned = restored.encode();
        assert Layout.decode(cleaned).encode().equals(cleaned);
        assert LayoutProfile.capture(restored).encode().equals(cleaned);
    }

    private static void loadsOlderFormats() {
        Layout early = Layout.decode(EARLY_V2);
        assert early.mode == 1 && !early.playNext;
        assert early.nav.equals(Arrays.asList("home", "saved", "all", "timer", "settings"));
        Layout legacy = Layout.decode(OLD_V1);
        assert legacy.largeText && !legacy.clock && !legacy.restore;
        assert legacy.here().rows.equals(Arrays.asList("apps", "inputs"));
        assert legacy.here().slots.equals(Arrays.asList("", "input/sources", "", "all"));
        assert legacy.here().groups.get("apps").equals(Collections.singletonList("tv.demo/.Main"));
        assert legacy.here().excluded.equals(Collections.singletonList("mix:film-one"));
        assert legacy.here().start.isEmpty();
    }

    private static void ignoresLegacyPointerSwitch() {
        String enabled = OLD_V2.replace("1:55:false5:false6:Казань", "1:54:true5:false6:Казань");
        assert !enabled.equals(OLD_V2);
        Layout profile = Layout.decode(enabled);
        assert profile.screensaverMinutes == 5 && !profile.weatherEnabled;
        assert profile.weatherCity.name.equals("Казань");
        assert profile.appTransparency == 75 && profile.channelTransparency == 25;
        assert profile.playNext && !profile.content;
        assert LayoutProfile.capture(profile).encode().equals(LayoutProfile.capture(Layout.decode(OLD_V2)).encode())
            : "Changing the removed pointer switch must not change the loaded profile";
    }

    private static void blocksLegacyTabs() {
        Layout fresh = new Layout();
        assert fresh.nav.equals(Arrays.asList("home", "search", "all", "timer", "settings"));
        WidgetOrder.insert(fresh, "livetv");
        WidgetOrder.insert(fresh, "input/live");
        WidgetOrder.insert(fresh, "inputs");
        assert fresh.nav.equals(Arrays.asList("home", "search", "all", "inputs", "timer", "settings"));
    }

    private static void fitsWatchNextCardsAndKeepsSelectionVisible() {
        int capacity = HomeRenderer.PLAY_NEXT_CAPACITY;
        int width = HomeRenderer.PLAY_NEXT_WIDTH;
        int height = HomeRenderer.PLAY_NEXT_HEIGHT;
        int gap = HomeRenderer.PLAY_NEXT_GAP;
        assert capacity == 3;
        assert 2 * HomeRenderer.PLAY_NEXT_MARGIN + capacity * width + (capacity - 1) * gap == 960;
        assert width / (float) height > 2.4f && width / (float) height < 2.5f;
        assert gap >= 7 && gap <= 9 : "Allow the 5-unit focus ring and keep cards together";
        assert width == 284 && height == 116;
        assert 366 + 31 + height + 7 <= 520 : "Leave room under the focused card in the grid";
        assert HomeRenderer.playNextStart(0, 0) == 0;
        for (int count = 1; count <= 8; count++) {
            for (int column = 0; column < count; column++) {
                int start = HomeRenderer.playNextStart(column, count);
                assert start >= 0 && start <= Math.max(0, count - capacity);
                assert start <= column && column < start + capacity;
                assert start == Math.max(0, column - capacity + 1);
            }
        }
    }
}
