package tv.orbit.launcher;

import static android.view.KeyEvent.*;

public class RemoteTest {
    public static void main(String[] args) {
        assert Remote.action(KEYCODE_DEL,false)==Remote.BACKSPACE;
        assert Remote.action(KEYCODE_BACK,false)==Remote.SYSTEM;
        assert Remote.action(KEYCODE_FORWARD_DEL,false)==Remote.SYSTEM;
        assert Remote.action(KEYCODE_DPAD_CENTER,false)==Remote.OK;
        assert Remote.action(KEYCODE_ENTER,false)==Remote.OK;
        assert Remote.action(KEYCODE_NUMPAD_ENTER,false)==Remote.OK;
        assert Remote.action(KEYCODE_DPAD_UP,false)==Remote.UP;
        assert Remote.action(KEYCODE_DPAD_DOWN,false)==Remote.DOWN;
        assert Remote.action(KEYCODE_DPAD_LEFT,false)==Remote.LEFT;
        assert Remote.action(KEYCODE_DPAD_RIGHT,false)==Remote.RIGHT;
        for(int key:new int[]{KEYCODE_DEL,KEYCODE_ENTER,KEYCODE_DPAD_UP,KEYCODE_DPAD_LEFT,KEYCODE_BACK}) {
            assert Remote.action(key,true)==Remote.SYSTEM;
        }
        System.out.println("RemoteTest passed");
    }
}
