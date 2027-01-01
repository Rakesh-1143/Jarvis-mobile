package com.growthos.jarvis;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * One web request for the smart home brands, with the owner's key in a header. An https address goes the usual way. A plain http
 * address (most Home Assistant boxes answer only on one) is spoken to directly, and only when it is inside the home: its name is
 * looked up once, and the connection goes to exactly the address that was checked, so a key never crosses the internet in the
 * clear. No redirect is followed, so a key never reaches another place. Everything that comes back is capped in size and time, and
 * no error says an address or a key. Plain Java (HomeHttpTest).
 */
final class HomeHttp {
    static final int CONNECT_MS = 8000, READ_MS = 10_000, MAX_BYTES = 2 * 1024 * 1024;
    private static final Pattern STATUS = Pattern.compile("HTTP/1\\.[01] (\\d{3})(?: .*)?");

    /** What went wrong, in words of our own. Java's own messages often hold the address, so those are never passed on. */
    private static final class Odd extends IOException { Odd(String why) { super(why); } }

    static final class Reply {
        final int code; final String body;
        Reply(int code, String body) { this.code = code; this.body = body; }

        JSONObject object() throws IOException {
            try { return new JSONObject(body); } catch (Exception | StackOverflowError e) { throw new Odd("the answer made no sense"); }
        }
        JSONArray list() throws IOException {
            try { return new JSONArray(body); } catch (Exception | StackOverflowError e) { throw new Odd("the answer made no sense"); }
        }
    }

    /** Only tests may use plain http to this very machine. */
    private final boolean loopback;
    HomeHttp() { this(false); }
    HomeHttp(boolean loopback) { this.loopback = loopback; }

    /** Sends it and gives the whole answer, whatever its number. headers are name, value, name, value. body null = nothing to send. ms = the most to wait for the answer. */
    Reply ask(HomeLink link, String method, String url, String body, int ms, String... headers) throws IOException {
        for (String h : headers) if (!h.matches("[\\x20-\\x7e]+")) throw new HomeBrand.Refused("the saved key has an odd character in it");
        if (!url.matches("https?://[\\x21-\\x7e]+")) throw new HomeBrand.Refused("that address isn't right");
        try {
            URL u = new URL(url);
            return u.getProtocol().equals("https") ? web(u, method, body, ms, headers) : plain(link, u, method, body, ms, headers);
        } catch (HomeBrand.Refused | Odd e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            throw new IOException("no answer (" + e.getClass().getSimpleName() + ")");
        }
    }

    static Reply web(URL u, String method, String body, int ms, String... headers) throws IOException {
        long end = System.nanoTime() + (Math.min(ms, CONNECT_MS) + (long) ms) * 1_000_000L;
        HttpURLConnection c = (HttpURLConnection) u.openConnection();
        try {
            c.setInstanceFollowRedirects(false);
            c.setUseCaches(false);
            c.setConnectTimeout(Math.min(ms, CONNECT_MS)); c.setReadTimeout(Math.min(ms, READ_MS));
            c.setRequestMethod(method);
            c.setRequestProperty("Accept", "application/json");
            c.setRequestProperty("Connection", "close"); // a new connection each time: an old one that died would send an order twice
            for (int i = 0; i + 1 < headers.length; i += 2) c.setRequestProperty(headers[i], headers[i + 1]);
            if (body != null) {
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                try (OutputStream out = c.getOutputStream()) { out.write(body.getBytes("UTF-8")); }
            }
            int code = c.getResponseCode();
            if (code < 100) throw new Odd("the answer made no sense");
            InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            ByteArrayOutputStream all = new ByteArrayOutputStream();
            if (in != null) rest(in, all, end);
            return new Reply(code, all.toString("UTF-8"));
        } finally { c.disconnect(); }
    }

    private Reply plain(HomeLink link, URL u, String method, String body, int ms, String... headers) throws IOException {
        InetAddress at = inside(u.getHost());
        byte[] data = body == null ? new byte[0] : body.getBytes("UTF-8");
        StringBuilder head = new StringBuilder(method + " " + (u.getFile().isEmpty() ? "/" : u.getFile()) + " HTTP/1.1\r\nHost: " + u.getAuthority()
                + "\r\nConnection: close\r\nAccept: application/json\r\nAccept-Encoding: identity\r\n");
        for (int i = 0; i + 1 < headers.length; i += 2) head.append(headers[i]).append(": ").append(headers[i + 1]).append("\r\n");
        if (body != null) head.append("Content-Type: application/json\r\nContent-Length: ").append(data.length).append("\r\n");
        try (Socket s = link.tcp(new InetSocketAddress(at, u.getPort() < 0 ? 80 : u.getPort()), Math.min(ms, CONNECT_MS))) {
            long end = System.nanoTime() + ms * 1_000_000L;
            OutputStream out = s.getOutputStream();
            out.write(head.append("\r\n").toString().getBytes("UTF-8"));
            out.write(data);
            out.flush();
            // The time left is for the whole answer: one that drips in byte by byte can't hold the order up for ever.
            return read(new BufferedInputStream(new FilterInputStream(s.getInputStream()) {
                @Override public int read(byte[] b, int off, int len) throws IOException { s.setSoTimeout(left(end)); return super.read(b, off, len); }
            }), end);
        }
    }

    /** The one address to connect to: inside the home, or no connection at all. */
    private InetAddress inside(String host) throws IOException {
        InetAddress[] all;
        try { all = InetAddress.getAllByName(host); } catch (UnknownHostException e) { throw new Odd("that name wasn't found on the home Wi-Fi"); }
        InetAddress six = null;
        for (InetAddress a : all) {
            if (!home(a) && !(loopback && a.isLoopbackAddress())) continue;
            if (a instanceof Inet4Address) return a;
            if (six == null) six = a;
        }
        if (six == null) throw new HomeBrand.Refused("that address needs https");
        return six;
    }

    /** An address that only exists inside a house or office: never one on the internet. */
    static boolean home(InetAddress a) {
        byte[] b = a.getAddress();
        int x = b[0] & 255, y = b[1] & 255;
        if (b.length == 4) return x == 10 || x == 172 && y >= 16 && y < 32 || x == 192 && y == 168 || x == 169 && y == 254;
        return (x & 0xfe) == 0xfc || x == 0xfe && (y & 0xc0) == 0x80;
    }

    private static Reply read(InputStream in, long end) throws IOException {
        int code;
        long length = -1;
        boolean chunks = false;
        do { // "100 Continue" and the like come before the real answer
            Matcher m = STATUS.matcher(line(in));
            if (!m.matches()) throw new Odd("the answer made no sense");
            code = Integer.parseInt(m.group(1));
            int lines = 0;
            for (String h = line(in); !h.isEmpty(); h = line(in)) {
                if (++lines > 100) throw new Odd("the answer made no sense");
                String name = h.substring(0, Math.max(0, h.indexOf(':'))).toLowerCase(Locale.ROOT), value = h.substring(h.indexOf(':') + 1).trim();
                if (name.equals("transfer-encoding")) chunks = value.toLowerCase(Locale.ROOT).endsWith("chunked");
                if (name.equals("content-length")) length = number(value, 10);
            }
        } while (code < 200);
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        if (code == 204 || code == 304) return new Reply(code, "");
        if (chunks) {
            for (long n; (n = number(line(in).replaceAll("[ \\t]*(?:;.*)?$", ""), 16)) > 0; ) {
                exactly(in, all, n);
                if (!line(in).isEmpty()) throw new Odd("the answer made no sense");
            }
        } else if (length >= 0) exactly(in, all, length);
        else rest(in, all, end);
        return new Reply(code, all.toString("UTF-8"));
    }

    private static long number(String s, int base) throws IOException {
        if (!s.matches(base == 16 ? "[0-9a-fA-F]{1,15}" : "\\d{1,18}")) throw new Odd("the answer made no sense");
        return Long.parseLong(s, base);
    }

    private static String line(InputStream in) throws IOException {
        StringBuilder s = new StringBuilder();
        for (int c; (c = in.read()) != '\n'; s.append((char) c)) {
            if (c < 0) throw new Odd("the answer broke off");
            if (s.length() >= 8192) throw new Odd("the answer made no sense");
        }
        if (s.length() > 0 && s.charAt(s.length() - 1) == '\r') s.setLength(s.length() - 1);
        return s.toString();
    }

    private static void exactly(InputStream in, ByteArrayOutputStream to, long n) throws IOException {
        if (n > MAX_BYTES - to.size()) throw new Odd("the answer is too big");
        byte[] buf = new byte[8192];
        for (int got; n > 0; n -= got) {
            got = in.read(buf, 0, (int) Math.min(n, buf.length));
            if (got < 0) throw new Odd("the answer broke off");
            to.write(buf, 0, got);
        }
    }

    private static void rest(InputStream in, ByteArrayOutputStream to, long end) throws IOException {
        byte[] buf = new byte[8192];
        for (int got; (got = in.read(buf)) >= 0; left(end)) {
            if (got > MAX_BYTES - to.size()) throw new Odd("the answer is too big");
            to.write(buf, 0, got);
        }
    }

    private static int left(long end) throws IOException {
        long ms = (end - System.nanoTime()) / 1_000_000L;
        if (ms <= 0) throw new SocketTimeoutException();
        return (int) Math.min(ms, READ_MS);
    }

    /** A saved key without the spaces around it that copying adds; "" when there is none. whose = what the owner knows it as. */
    static String key(String saved, String whose) throws HomeBrand.Refused {
        String k = saved == null ? "" : saved.trim();
        if (!k.matches("[\\x21-\\x7e]*")) throw new HomeBrand.Refused(whose + " has a space or an odd character in it");
        return k;
    }

    /** A name from outside, fit to show and say: one line, no hidden characters that turn text around, 60 characters at most. */
    static String clean(String s) {
        String t = (s == null ? "" : s).replaceAll("[\\p{Cc}\\u2028-\\u202E\\u2066-\\u2069]+", " ").replaceAll(" {2,}", " ").trim();
        if (t.equals("null")) return ""; // Android's way to read a JSON null as text
        return t.codePointCount(0, t.length()) <= 60 ? t : t.substring(0, t.offsetByCodePoints(0, 60)).trim();
    }
}
