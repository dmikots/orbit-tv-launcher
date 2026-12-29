package tv.orbit.launcher;

import java.util.*;

public class LayoutTest {
    public static void main(String[] args) {
        Layout original = new Layout();
        Layout draft = original.copy();
        draft.mode = 1;
        draft.here().slots.set(1, "app:com.vendor/Test");
        draft.mode = 0;
        draft.here().pins.add("com.music.Main");
        draft.here().hide.add("Сервис");
        draft.here().rows.add("ivi");
        assert Layout.move(draft.here().rows, "ivi", -1);
        assert Layout.move(draft.here().rows, "ivi", -1);
        assert !Layout.move(draft.here().rows, "apps", -1);
        assert draft.here().rows.get(1).equals("ivi");
        assert original.here().rows.equals(Arrays.asList("apps","inputs","mix"));
        assert original.here().pins.isEmpty();
        assert original.here().hide.isEmpty();
        assert original.modes[1].slots.get(1).equals("");
        String data = draft.encode();
        Layout saved = Layout.decode(data);
        assert data.equals(saved.encode());
        assert saved.modes[1].slots.get(1).equals("app:com.vendor/Test");
        assert saved.here().pins.contains("com.music.Main");
        assert saved.here().hide.contains("Сервис");
        assert saved.modes[2].hide.isEmpty();
        assert Layout.decode("broken").here().rows.equals(Arrays.asList("apps","inputs","mix"));
        assert Layout.choose("b", Arrays.asList("a","c","b"), 0) == 2;
        assert Layout.choose("b", Arrays.asList("a","c"), 2) == 1;
        assert Layout.choose(null, Arrays.asList("a","c"), -1) == 0;
        assert Layout.choose("c", Collections.emptyList(), 3) == -1;
        System.out.println("LayoutTest passed");
    }
}
