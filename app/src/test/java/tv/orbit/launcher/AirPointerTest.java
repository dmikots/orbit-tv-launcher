package tv.orbit.launcher;

public class AirPointerTest {
    public static void main(String[] args) {
        AirPointer pointer = new AirPointer();
        assert pointer.hover("apps/one", 40, 50);
        assert !pointer.hover("apps/one", 41, 50);
        assert pointer.hovered().equals("apps/one");
        assert pointer.clearHover();
        assert !pointer.hover("menu/one", 41, 50);
        assert pointer.hovered() == null;
        assert pointer.hover("menu/one", 42, 50);

        pointer.press("apps/one");
        assert pointer.release("apps/one");
        assert !pointer.release("apps/one");
        pointer.press("apps/one");
        assert !pointer.release("apps/two");
        pointer.press("apps/one");
        pointer.movePress(null);
        assert !pointer.release("apps/one");
        pointer.press("apps/one");
        assert !pointer.hold("apps/two");
        assert !pointer.release("apps/one");
        pointer.press("apps/one");
        assert pointer.hold("apps/one");
        assert !pointer.hold("apps/one");
        assert !pointer.release("apps/one");

        assert pointer.wheel(.3f, true) == 0;
        assert pointer.wheel(.7f, true) == 1;
        assert pointer.wheel(.6f, false) == 0;
        assert pointer.wheel(-.6f, false) == 0;
        assert pointer.wheel(-.4f, false) == -1;
        assert pointer.wheel(.8f, true) == 0;
        assert pointer.wheel(.8f, true) == 1;
        pointer.clearHover();
        assert pointer.wheel(.5f, true) == 1;
        pointer.resetWheel();
        assert pointer.wheel(.95f, true) == 0;
        System.out.println("AirPointerTest passed");
    }
}
