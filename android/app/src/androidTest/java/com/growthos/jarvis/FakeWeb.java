package com.growthos.jarvis;

import android.os.SystemClock;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Test only: a stand-in internet for Jarvis's own https requests, so weather, news, prices and the AI services can
 * answer, refuse, stall or vanish on demand. Once installed no https request of the app's process leaves the phone:
 * an address with no rule behaves like a phone without internet.
 */
final class FakeWeb {
    private FakeWeb() { }

    /** How an address behaves. */
    static final class Site {
        final int code; final String body; final long delayMs; final boolean offline, hangs, drips;
        private Site(int code, String body, long delayMs, boolean offline, boolean hangs, boolean drips) {
            this.code = code; this.body = body; this.delayMs = delayMs; this.offline = offline; this.hangs = hangs; this.drips = drips;
        }
        static Site ok(String body) { return new Site(200, body, 0, false, false, false); }
        static Site code(int code, String body) { return new Site(code, body, 0, false, false, false); }
        /** Answers, but only after this long. */
        static Site slow(long ms, String body) { return new Site(200, body, ms, false, false, false); }
        /** Connected to wifi or data, but nothing can be reached. */
        static Site unreachable() { return new Site(0, "", 0, true, false, false); }
        /** Takes the request and never answers: the app's own read timeout ends it. */
        static Site hangs() { return new Site(0, "", 0, false, true, false); }
        /** Very slow internet: a few bytes every two seconds, so no single read ever times out. */
        static Site drips(String body) { return new Site(200, body, 0, false, false, true); }
    }

    private static final Map<String, Site> SITES = new ConcurrentHashMap<>();
    private static volatile Site others = Site.unreachable();
    /** Every address asked (without its query), for the test's report. */
    static final List<String> asked = Collections.synchronizedList(new ArrayList<>());
    private static boolean installed;

    static synchronized void install() {
        if (installed) return;
        URL.setURLStreamHandlerFactory(protocol -> !"https".equals(protocol) ? null : new URLStreamHandler() {
            @Override protected URLConnection openConnection(URL u) { return new Fake(u); }
            @Override protected int getDefaultPort() { return 443; }
        });
        installed = true;
    }

    /** Forgets all rules; every address now behaves like this. */
    static void all(Site s) { SITES.clear(); BY_REQUEST.clear(); asked.clear(); others = s; }

    /** An address (host, or host and the start of its path) behaves like this. */
    static void site(String hostAndPath, Site s) { SITES.put(hostAndPath, s); }

    private static final Map<String, java.util.function.Function<String, Site>> BY_REQUEST = new ConcurrentHashMap<>();

    /** An address whose reply depends on what was sent to it. */
    static void answer(String host, java.util.function.Function<String, Site> rule) { BY_REQUEST.put(host, rule); }

    private static Site find(URL u) {
        String at = u.getHost() + u.getPath(), best = null;
        for (String k : SITES.keySet()) if (at.startsWith(k) && (best == null || k.length() > best.length())) best = k;
        return best == null ? others : SITES.get(best);
    }

    private static final class Fake extends HttpURLConnection {
        private Site site;
        private final ByteArrayOutputStream sent = new ByteArrayOutputStream();
        private boolean answered;
        private volatile boolean closed;

        Fake(URL u) { super(u); site = find(u); asked.add(u.getHost() + u.getPath()); }

        @Override public void connect() throws IOException {
            java.util.function.Function<String, Site> rule = BY_REQUEST.get(url.getHost());
            if (rule != null) { site = rule.apply(new String(sent.toByteArray(), StandardCharsets.UTF_8)); return; }
            if (site.offline) throw new UnknownHostException("Unable to resolve host \"" + url.getHost() + "\"");
            connected = true;
        }

        @Override public void disconnect() { closed = true; }
        @Override public boolean usingProxy() { return false; }

        @Override public OutputStream getOutputStream() throws IOException { connect(); return sent; }

        private void answer() throws IOException {
            if (answered) return;
            connect();
            long wait = site.hangs ? Math.max(1, getReadTimeout()) : site.delayMs;
            if (wait > 0) SystemClock.sleep(wait);
            if (site.hangs) throw new SocketTimeoutException("timeout");
            answered = true;
        }

        @Override public int getResponseCode() throws IOException { answer(); return site.code; }

        @Override public InputStream getInputStream() throws IOException {
            answer();
            if (site.code >= 400) throw new IOException("HTTP " + site.code);
            return site.drips ? dripping() : bytes();
        }

        @Override public InputStream getErrorStream() { return bytes(); }

        private InputStream bytes() { return new ByteArrayInputStream(site.body.getBytes(StandardCharsets.UTF_8)); }

        private InputStream dripping() {
            return new InputStream() {
                private final byte[] all = site.body.getBytes(StandardCharsets.UTF_8);
                private int at;
                @Override public int read() throws IOException { byte[] one = new byte[1]; return read(one, 0, 1) < 0 ? -1 : one[0] & 0xff; }
                @Override public int read(byte[] b, int off, int len) throws IOException {
                    if (closed) throw new IOException("closed");
                    if (at >= all.length) return -1;
                    SystemClock.sleep(2000);
                    int n = Math.min(Math.min(len, 3), all.length - at);
                    System.arraycopy(all, at, b, off, n);
                    at += n;
                    return n;
                }
            };
        }
    }
}
