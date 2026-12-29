package tv.orbit.launcher;

final class OrbitSupport {
    static final String EMAIL = "orbitlauncher@agentmail.to";

    static String ideaEmail() {
        return "mailto:" + EMAIL + "?subject=Orbit%20TV%20feedback";
    }

    static String ideaTarget() {
        return "https://forms.yandex.ru/u/6b32ff321f1eb51fc2de910f/";
    }

    private OrbitSupport() {}
}
