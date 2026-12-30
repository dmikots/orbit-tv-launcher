package tv.orbit.launcher;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

public final class SettingsModesTest {
    public static void main(String[] args) throws Exception {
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
        assertRemoteSettingsHaveNoPointerMode();
        System.out.println("SettingsModesTest passed");
    }

    private static void assertRemoteSettingsHaveNoPointerMode() throws Exception {
        // These labels are bound directly when populating the Android settings menu.
        try (InputStream menu = SettingsModesTest.class.getResourceAsStream("Personalize.class")) {
            assert menu != null;
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            for(int count; (count = menu.read(buffer)) != -1;)bytes.write(buffer,0,count);
            String menuConstants = new String(bytes.toByteArray(),StandardCharsets.UTF_8);
            assert menuConstants.contains("Назначения кнопок");
            assert menuConstants.contains("Стартовая плитка");
            assert !menuConstants.contains("Аэромышь") : "The remote settings still offer air mouse";
        }
    }
}
