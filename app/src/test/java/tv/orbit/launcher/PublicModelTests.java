package tv.orbit.launcher;

public final class PublicModelTests {
    public static void main(String[] args) throws Exception {
        assert !LiveChannels.ALL.isEmpty();
        for (LiveChannels.Channel channel : LiveChannels.ALL) {
            assert channel.stream == null;
            assert channel.website.startsWith("https://");
        }
        assert LiveChannels.isPublicHls("https://example.org/live/index.m3u8");
        assert !LiveChannels.isPublicHls("http://example.org/live/index.m3u8");
        assert !LiveChannels.isPublicHls("https://example.org/live/index.m3u8?temporary=1");
        tv.orbit.launcher.AirCursorTest.main(args);
        tv.orbit.launcher.AirPointerTest.main(args);
        tv.orbit.launcher.AppTileActionsTest.main(args);
        tv.orbit.launcher.CellAppearanceTest.main(args);
        tv.orbit.launcher.GroupEditTest.main(args);
        tv.orbit.launcher.HeroShelfTest.main(args);
        tv.orbit.launcher.HomeLoadingTest.main(args);
        tv.orbit.launcher.HomeNavigationTest.main(args);
        tv.orbit.launcher.HomeTest.main(args);
        tv.orbit.launcher.LayoutAutosaveTest.main(args);
        tv.orbit.launcher.LayoutModelTest.main(args);
        tv.orbit.launcher.LayoutTest.main(args);
        tv.orbit.launcher.LiveGuideTest.main(args);
        tv.orbit.launcher.LiveTvLayoutTest.main(args);
        tv.orbit.launcher.LoopPreviewTimingTest.main(args);
        tv.orbit.launcher.LoopScenesTest.main(args);
        tv.orbit.launcher.MotionTest.main(args);
        tv.orbit.launcher.OrbitGuideTest.main(args);
        tv.orbit.launcher.OrbitMetricsTest.main(args);
        tv.orbit.launcher.OrbitWelcomeTest.main(args);
        tv.orbit.launcher.PlayNextTest.main(args);
        tv.orbit.launcher.RemoteTest.main(args);
        tv.orbit.launcher.SearchNavigationTest.main(args);
        tv.orbit.launcher.SettingsModesTest.main(args);
        tv.orbit.launcher.SettingsPageIdentityTest.main(args);
        tv.orbit.launcher.StyleModelTest.main(args);
        tv.orbit.launcher.TimerStateTest.main(args);
        tv.orbit.launcher.WallpaperLightingTest.main(args);
        tv.orbit.launcher.WeatherTest.main(args);
        tv.orbit.launcher.WidgetOrderTest.main(args);
        tv.orbit.launcher.data.PublishedOfferTest.main(args);
        tv.orbit.launcher.domain.AccessStateTest.main(args);
        tv.orbit.launcher.domain.PublicCatalogTest.main(args);
    }
}
