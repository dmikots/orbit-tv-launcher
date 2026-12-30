package tv.orbit.launcher.data;

import java.net.URI;
import java.util.Locale;

/** A checked candidate from one Watch Next artwork field. */
public final class CoverReference {
    public final String scheme, host, uri;

    private CoverReference(String scheme, String host, String uri) {
        this.scheme = scheme;
        this.host = host;
        this.uri = uri;
    }

    public static CoverReference local(String uri) {
        String checked = uri != null && uri.length() <= 4096 && uri.startsWith("content://") ? uri : null;
        return new CoverReference("content", null, checked);
    }

    public static CoverReference network(String publisher, String raw) {
        if (raw == null || raw.isEmpty()) return new CoverReference("none", null, null);
        if (raw.length() > 4096) return new CoverReference("unsupported", null, null);
        try {
            URI parsed = URI.create(raw);
            String scheme = parsed.getScheme() == null ? "" : parsed.getScheme().toLowerCase(Locale.ROOT);
            if (!scheme.equals("http") && !scheme.equals("https"))
                return new CoverReference("unsupported", null, null);
            String host = parsed.getHost();
            if (host == null) return new CoverReference(scheme, null, null);
            host = host.toLowerCase(Locale.ROOT);
            String path = parsed.getPath();
            boolean hasPath = path != null && !path.isEmpty() && !path.equals("/");
            if (parsed.getRawUserInfo() != null || (parsed.getRawQuery() != null && !hasPath))
                return new CoverReference(scheme, null, null);
            if (!permittedHost(publisher, host))
                return new CoverReference(scheme, safeZone(host), null);
            int port = parsed.getPort();
            if (parsed.getRawFragment() != null || !hasPath
                    || (port != -1 && port != (scheme.equals("http") ? 80 : 443))
                    || !permittedPath(host, path))
                return new CoverReference(scheme, cdnZone(host), null);
            URI ascii = URI.create(parsed.toASCIIString());
            String address = "https://" + host + ascii.getRawPath();
            if (ascii.getRawQuery() != null) address += "?" + ascii.getRawQuery();
            return new CoverReference(scheme, cdnZone(host), address);
        } catch (IllegalArgumentException unsafe) {
            return new CoverReference("unsupported", null, null);
        }
    }

    private static boolean permittedHost(String publisher, String host) {
        if ("com.android.tv.reference".equals(publisher)) return host.equals("storage.googleapis.com");
        if ("ru.kinopoisk.tv".equals(publisher)) return host.endsWith(".yandex.net");
        if ("ru.ivi.client".equals(publisher)) return host.endsWith(".ivi.ru");
        return isRutube(publisher) && (host.equals("pic.rutube.ru") || host.endsWith(".rtbcdn.ru"));
    }

    private static boolean mediaHost(String host, String zone, String names) {
        String subdomain = host.substring(0, host.length() - zone.length() - 1);
        for (String label : subdomain.split("\\."))
            if (label.matches("(?:" + names + ")(?:[0-9]+|-[a-z0-9-]+)?")) return true;
        return false;
    }

    private static boolean isRutube(String publisher) {
        return "ru.rutube.app.tv".equals(publisher) || "ru.rutube.app".equals(publisher)
            || "rtb.mobile.android".equals(publisher);
    }

    private static String cdnZone(String host) {
        switch (host) {
            case "pic.rutube.ru":
            case "pic.rtbcdn.ru":
            case "avatars.mds.yandex.net":
            case "st.kp.yandex.net":
            case "thumbs.dfs.ivi.ru":
                return host;
            default:
                return safeZone(host);
        }
    }

    private static String safeZone(String host) {
        if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
        String[] parts = host.split("\\.");
        if (parts.length < 2) return null;
        String tld = parts[parts.length - 1];
        if (!tld.matches("[a-z]{2,24}") || tld.matches("local|localhost|home|lan|internal|test|invalid|example|onion|corp|arpa"))
            return null;
        String domain = parts[parts.length - 2];
        if (!domain.matches("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?")) return null;
        return domain + "." + tld;
    }

    private static boolean permittedPath(String host, String path) {
        if (path.startsWith("//") || path.indexOf('\\') >= 0 || path.indexOf('%') >= 0 || path.indexOf(';') >= 0)
            return false;
        for (int i = 0; i < path.length(); i++) if (Character.isISOControl(path.charAt(i))) return false;
        for (String segment : path.split("/")) if (segment.equals(".") || segment.equals("..")) return false;
        if (host.equals("storage.googleapis.com"))
            return (path.startsWith("/atv-reference-app-videos/")
                || path.startsWith("/androiddevelopers/samples_assets/atv-reference-app-videos/")) && imageFile(path);
        if (host.endsWith(".yandex.net")) {
            if (path.matches("/(?:get-ott[0-9]*(?:-[a-z0-9-]+)?|get-kinopoisk(?:-[a-z0-9-]+)?)/.+")) return true;
            if (imageFile(path) || host.equals("st.kp.yandex.net") && path.startsWith("/images/")) return true;
            return mediaHost(host, "yandex.net", "avatars|cdn|image|images|img|media|ott")
                && path.matches("/(?:get-[a-z0-9-]+|images?|covers?|posters?|thumbs?|artwork)/.+");
        }
        if (host.endsWith(".ivi.ru")) {
            if (imageFile(path)) return true;
            return mediaHost(host, "ivi.ru", "thumbs?|cdn|images?|img|static")
                && path.matches("/(?:storage[0-9]*|images?|covers?|posters?|thumbs?|artwork)/.+");
        }
        return path.startsWith("/video/") && path.length() > "/video/".length();
    }

    private static boolean imageFile(String path) {
        return path.toLowerCase(Locale.ROOT).matches(".+\\.(?:jpe?g|png|webp)(?:/[0-9]{1,5}x[0-9]{1,5})?/?");
    }
}
