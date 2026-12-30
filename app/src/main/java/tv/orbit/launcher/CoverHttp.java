package tv.orbit.launcher;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/** A bounded HTTPS GET for publisher artwork, with the verified DNS result used by the socket. */
final class CoverHttp {
    static final int MAX_BYTES = 2 * 1024 * 1024;
    static final int TIMEOUT = 4_000;
    private static final int MAX_HEADERS = 16_384;

    static final class Failure extends IOException {
        final String category;
        Failure(String category) { this.category = category; }
    }

    static byte[] read(String address, Socket raw) throws IOException {
        if (android.os.Build.VERSION.SDK_INT < 26) throw new Failure("unsupported");
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(TIMEOUT);
        URI uri = URI.create(address);
        String host = uri.getHost();
        InetAddress destination = null;
        for (InetAddress ip : InetAddress.getAllByName(host)) {
            if (publicAddress(ip.getAddress())) { destination = ip; break; }
        }
        if (destination == null) throw new Failure("address_blocked");
        // Connect to the checked address, with the original host retained for SNI and verification.
        raw.connect(new InetSocketAddress(destination, 443), remaining(deadline));
        SSLSocketFactory factory = (SSLSocketFactory) SSLSocketFactory.getDefault();
        try (SSLSocket tls = (SSLSocket) factory.createSocket(raw, host, 443, true)) {
            SSLParameters parameters = tls.getSSLParameters();
            parameters.setEndpointIdentificationAlgorithm("HTTPS");
            parameters.setServerNames(Collections.singletonList(new SNIHostName(host)));
            tls.setSSLParameters(parameters);
            tls.setSoTimeout(remaining(deadline));
            tls.startHandshake();
            String target = uri.getRawPath();
            if (uri.getRawQuery() != null) target += "?" + uri.getRawQuery();
            String request = "GET " + target + " HTTP/1.1\r\nHost: " + host
                + "\r\nAccept: image/jpeg, image/png, image/webp\r\nAccept-Encoding: identity\r\nConnection: close\r\n\r\n";
            tls.getOutputStream().write(request.getBytes(StandardCharsets.US_ASCII));
            tls.getOutputStream().flush();
            InputStream network = tls.getInputStream();
            return response(new BufferedInputStream(new InputStream() {
                @Override public int read(byte[] b, int offset, int length) throws IOException {
                    tls.setSoTimeout(remaining(deadline));
                    return network.read(b, offset, length);
                }
                @Override public int read() throws IOException {
                    tls.setSoTimeout(remaining(deadline));
                    return network.read();
                }
            }));
        }
    }

    private static int remaining(long deadline) throws SocketTimeoutException {
        long nanos = deadline - System.nanoTime();
        if (nanos <= 0) throw new SocketTimeoutException();
        return (int) Math.max(1, TimeUnit.NANOSECONDS.toMillis(nanos));
    }

    // Restrict the transport to globally routed IPv4. An IPv6-only source falls back to local art.
    static boolean publicAddress(byte[] ip) {
        if (ip.length != 4) return false;
        int a = ip[0] & 255, b = ip[1] & 255, c = ip[2] & 255;
        if (a == 0 || a == 10 || a == 127 || a >= 224) return false;
        if ((a == 100 && b >= 64 && b < 128) || (a == 169 && b == 254)
                || (a == 172 && b >= 16 && b < 32) || (a == 192 && b == 168)) return false;
        return !(a == 192 && (b == 0 && (c == 0 || c == 2) || b == 88 && c == 99)
            || a == 198 && (b == 18 || b == 19 || b == 51 && c == 100)
            || a == 203 && b == 0 && c == 113);
    }

    static byte[] response(InputStream input) throws IOException {
        String status = line(input, 256);
        if (!status.matches("HTTP/1\\.[01] [0-9]{3}( .*)?")) throw new Failure("bad_response");
        int code = Integer.parseInt(status.substring(9, 12));
        if (code != 200) throw new Failure(code >= 300 && code < 400 ? "redirect_blocked"
            : code == 401 || code == 403 ? "refused" : code == 404 || code == 410 ? "not_found" : "http_error");
        int budget = MAX_HEADERS, length = -1;
        boolean chunked = false;
        String type = "";
        while (true) {
            String header = line(input, budget);
            budget -= header.length() + 2;
            if (header.isEmpty()) break;
            int colon = header.indexOf(':');
            if (colon < 1) throw new Failure("bad_response");
            String name = header.substring(0, colon).toLowerCase(Locale.ROOT);
            String value = header.substring(colon + 1).trim().toLowerCase(Locale.ROOT);
            switch (name) {
                case "content-length":
                    if (length != -1) throw new Failure("bad_response");
                    length = boundedLength(value, 10);
                    break;
                case "transfer-encoding":
                    if (chunked || !value.equals("chunked")) throw new Failure("bad_response");
                    chunked = true;
                    break;
                case "content-encoding":
                    if (!value.equals("identity")) throw new Failure("bad_response");
                    break;
                case "content-type":
                    type = value.split(";", 2)[0].trim();
                    break;
                default:
            }
        }
        if (!type.isEmpty() && !type.equals("image/jpeg") && !type.equals("image/png")
                && !type.equals("image/webp") && !type.equals("application/octet-stream"))
            throw new Failure("invalid_image");
        if (chunked && length != -1) throw new Failure("bad_response");
        if (!chunked) return body(input, length);
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        while (true) {
            String chunk = line(input, 256).split(";", 2)[0];
            int count = boundedLength(chunk, 16);
            if (count == 0) {
                int trailers = MAX_HEADERS;
                while (true) {
                    String trailer = line(input, trailers);
                    if (trailer.isEmpty()) return result.toByteArray();
                    trailers -= trailer.length() + 2;
                }
            }
            if (count > MAX_BYTES - result.size()) throw new Failure("too_large");
            copy(input, result, buffer, count);
            if (input.read() != '\r' || input.read() != '\n') throw new Failure("bad_response");
        }
    }

    static byte[] body(InputStream input, int length) throws IOException {
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        if (length >= 0) {
            if (length > MAX_BYTES) throw new Failure("too_large");
            copy(input, result, buffer, length);
        } else {
            for (int count; (count = input.read(buffer)) != -1;) {
                if (count > MAX_BYTES - result.size()) throw new Failure("too_large");
                result.write(buffer, 0, count);
            }
        }
        return result.toByteArray();
    }

    private static void copy(InputStream input, ByteArrayOutputStream out, byte[] buffer, int remaining) throws IOException {
        while (remaining > 0) {
            int count = input.read(buffer, 0, Math.min(buffer.length, remaining));
            if (count == -1) throw new EOFException();
            out.write(buffer, 0, count);
            remaining -= count;
        }
    }

    private static int boundedLength(String value, int radix) throws Failure {
        if (!value.matches(radix == 10 ? "[0-9]+" : "[0-9a-fA-F]+")) throw new Failure("bad_response");
        try {
            int length = Integer.parseInt(value, radix);
            if (length <= MAX_BYTES) return length;
        } catch (NumberFormatException large) {
            // A syntactically valid integer that does not fit is also over the limit.
        }
        throw new Failure("too_large");
    }

    private static String line(InputStream input, int limit) throws IOException {
        StringBuilder text = new StringBuilder();
        while (text.length() + 2 <= limit) {
            int value = input.read();
            if (value == '\r' && input.read() == '\n') return text.toString();
            if (value < 32 && value != '\t' || value > 126) throw new Failure("bad_response");
            text.append((char) value);
        }
        throw new Failure("bad_response");
    }
}
