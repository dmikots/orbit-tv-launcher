package tv.orbit.launcher;

import static android.view.KeyEvent.*;

/** Native Android Back and any text editing remain with Android. */
enum Remote {
    SYSTEM, BACKSPACE, OK, UP, DOWN, LEFT, RIGHT, MENU, COLOR;
    static Remote action(int key, boolean editing) {
        if(editing) return SYSTEM;
        switch(key) {
            case KEYCODE_DEL: return BACKSPACE;
            case KEYCODE_DPAD_CENTER:
            case KEYCODE_NUMPAD_ENTER:
            case KEYCODE_ENTER: return OK;
            case KEYCODE_DPAD_UP: return UP;
            case KEYCODE_DPAD_DOWN: return DOWN;
            case KEYCODE_DPAD_LEFT: return LEFT;
            case KEYCODE_DPAD_RIGHT: return RIGHT;
            case KEYCODE_PROG_RED: case KEYCODE_PROG_GREEN: case KEYCODE_PROG_YELLOW: case KEYCODE_PROG_BLUE: return COLOR;
            case KEYCODE_MENU: return MENU;
            default: return SYSTEM;
        }
    }
}
