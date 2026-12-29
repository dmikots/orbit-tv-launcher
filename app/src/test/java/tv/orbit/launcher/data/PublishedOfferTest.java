package tv.orbit.launcher.data;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import tv.orbit.launcher.domain.ServiceLink;

public final class PublishedOfferTest {
    private static final String IVI = "ru.ivi.client";
    private static final String URL = "https://www.ivi.ru/watch/100001";
    private static final ServiceLink LINK = new ServiceLink("Иви", URL);

    public static void main(String[] args) {
        String[] statuses = {"Сервис отметил доступ", "По подписке", "Покупка или аренда",
                "Сервис отметил покупку", "Бесплатно", "Бесплатно с рекламой"};
        for (int i = 0; i < statuses.length; i++) {
            equal(statuses[i], label(program(IVI, URL, i)));
        }
        equal(null, PublishedOffer.label(null, LINK));
        equal(null, PublishedOffer.label(Collections.emptyList(), LINK));
        equal(null, label(program(IVI, URL, null)));
        equal(null, label(program(IVI, URL, 99)));
        equal(null, label(program(IVI, URL, -1)));
        equal(null, label(program(IVI, null, 0)));
        equal(null, label(program(IVI, URL + "/", 1)));
        equal(null, label(program(IVI, URL + "?source=tv", 2)));
        equal(null, label(program(IVI, "https://www.ivi.ru/watch/167072", 2)));
        equal(null, label(program("ru.ivi.client.other", URL, 1)));
        equal(null, PublishedOffer.label(rows("other.publisher", program(IVI, URL, 0)), LINK));
        equal(null, label(program(IVI, URL, 0), program(IVI, URL, 1)));
        equal(null, label(program(IVI, URL, 1), program(IVI, URL, null)));
        equal("По подписке", label(program(IVI, URL, 1), program(IVI, URL, 1)));
        equal("Покупка или аренда", label(program(IVI, URL + "0", 1), program(IVI, URL, 2)));
        ServiceLink rutube = new ServiceLink("RUTUBE",
                "https://rutube.ru/video/74ef826bbe750918b3baac15c118f1a8/");
        String owner = "ru.rutube.app.tv";
        equal("Бесплатно", PublishedOffer.label(rows(owner, program(owner,
                "rutube://video/74ef826bbe750918b3baac15c118f1a8/", 4)), rutube));
        equal("Бесплатно с рекламой", PublishedOffer.label(rows(owner, program(owner, rutube.webUrl, 5)), rutube));
        equal(null, PublishedOffer.label(Collections.emptyList(), rutube));
        System.out.println("PublishedOfferTest passed");
    }

    private static String label(Program... programs) {
        return PublishedOffer.label(rows(IVI, programs), LINK);
    }

    private static List<Channel> rows(String owner, Program... programs) {
        return Collections.singletonList(new Channel(5, "Channel", owner, Arrays.asList(programs)));
    }

    private static Program program(String owner, String url, Integer availability) {
        return new Program(7, "Время первых", owner, null, null, url, availability);
    }

    private static void equal(String expected, String actual) {
        if (expected == null ? actual != null : !expected.equals(actual))
            throw new AssertionError("Expected " + expected + ", got " + actual);
    }
}
