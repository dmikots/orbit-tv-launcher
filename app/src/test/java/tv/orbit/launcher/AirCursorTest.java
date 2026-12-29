package tv.orbit.launcher;

public class AirCursorTest {
    public static void main(String[] args) {
        AirCursor cursor=new AirCursor();
        assert !cursor.visible();
        assert cursor.move(100,50,8);
        cursor.hide();
        assert !cursor.move(104,53,8);
        assert !cursor.move(106,54,8);
        assert cursor.move(107,55,8);
        cursor.hide();
        assert !cursor.move(108,55,8);
        cursor.show(108,55);
        assert cursor.visible();
        cursor.hide();
        assert !cursor.move(108,55,8);
        assert cursor.move(108,63,8);
        System.out.println("AirCursorTest passed");
    }
}
