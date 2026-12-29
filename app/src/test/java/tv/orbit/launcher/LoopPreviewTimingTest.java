package tv.orbit.launcher;

public final class LoopPreviewTimingTest {
    public static void main(String[] args) {
        LoopPreviewTiming timing = new LoopPreviewTiming();
        assert timing.select(5,true,1_000);
        assert timing.remaining(1_000) == 240;
        assert timing.select(10,true,1_070);
        assert timing.select(15,true,1_130);
        assert timing.scene() == 15;
        assert !timing.select(15,true,1_200);
        assert timing.remaining(1_200) == 170;
        assert timing.remaining(1_370) == 0;
        timing.clear();
        assert timing.scene() == -1;
        assert timing.select(24,true,2_000);
        assert !timing.select(24,false,2_030);
        assert timing.remaining(2_030) == 0;
        assert timing.select(5,false,2_050);
        assert timing.remaining(2_050) == 0;
        System.out.println("LoopPreviewTimingTest passed");
    }
}
