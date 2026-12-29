package tv.orbit.launcher;
import java.util.*;

public final class GroupEditTest {
    public static void main(String[] args) {
        Layout original=new Layout();
        Layout draft=original.copy();
        Layout.Mode mode=draft.here();
        String key=GroupEdit.create(mode," Игры ");
        String other=GroupEdit.create(mode,"Эфир и входы");
        assert !key.equals(other);
        assert mode.names.get(key).equals("Игры");
        assert mode.rows.contains(key);
        List<String> first=mode.groups.get(key),second=mode.groups.get(other);
        first.add("app");
        GroupEdit.put(mode,key,first,other,second,"app",false);
        assert first.size()==1 && second.size()==1;
        mode.start="app";
        mode.startRow=key;
        GroupEdit.put(mode,key,first,other,second,"app",true);
        assert first.isEmpty() && second.size()==1;
        assert mode.start.equals("app") && mode.startRow.equals(other);
        int position=mode.rows.indexOf(key);
        GroupEdit.hide(mode,key);
        assert !mode.rows.contains(key);
        GroupEdit.show(mode,key);
        assert mode.rows.indexOf(key)==position && mode.hiddenRows.isEmpty();
        draft.wallpaper=4;
        draft.photo="photo-12345678-9abc-4def-babc-123456789abc.jpg";
        Layout profile=LayoutProfile.capture(draft);
        assert profile.photo.isEmpty() && profile.wallpaper==3;
        assert draft.photo.equals("photo-12345678-9abc-4def-babc-123456789abc.jpg") && draft.wallpaper==4;
        mode.sizes.put(other,2);
        Layout saved=draft.copy();
        GroupEdit.delete(mode,other);
        assert !mode.rows.contains(other) && !mode.names.containsKey(other);
        assert !mode.groups.containsKey(other) && !mode.sizes.containsKey(other);
        assert mode.startRow.isEmpty() && mode.start.isEmpty();
        assert saved.here().groups.get(other).equals(Arrays.asList("app"));
        assert original.here().groups.isEmpty();
        System.out.println("GroupEditTest passed");
    }
}
