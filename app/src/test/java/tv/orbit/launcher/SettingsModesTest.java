package tv.orbit.launcher;

public final class SettingsModesTest {
    public static void main(String[] args) {
        Layout layout = new Layout();
        assert Layout.NAMES[0].equals("Ряды");
        assert Layout.NAMES[1].equals("Сетка 2 × 2");
        assert Layout.NAMES[2].equals("Кино");
        assert layout.modeDescription(false).equals("Приложения и входы в отдельных рядах");
        layout.mode = 1;
        assert layout.copy().mode == 1;
        assert layout.modeDescription(false).equals("Четыре крупные плитки с выбранными ярлыками");
        layout.mode = 2;
        assert layout.copy().mode == 2;
        assert layout.modeDescription(true).equals("Фильм и подборки на главном экране");
        assert layout.modeDescription(false).contains("Пока нет");
        layout.content = false;
        assert layout.modeDescription(false).contains("Кино скрыто");
        System.out.println("SettingsModesTest passed");
    }
}
