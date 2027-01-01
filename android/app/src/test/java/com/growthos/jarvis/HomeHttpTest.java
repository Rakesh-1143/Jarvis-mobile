package com.growthos.jarvis;

import static org.junit.Assert.*;
import java.io.IOException;
import java.io.InputStream;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class HomeHttpTest {
    /** The way out, with the saved keys, and a note of every connection asked for. Also used by the brands' tests. */
    static final class Link implements HomeLink {
        final Map<String, String> secrets = new HashMap<>();
        final List<InetSocketAddress> asked = new ArrayList<>();
        /** Set: every connection ends here, whatever was asked for. */
        InetSocketAddress really;
        Link with(String name, String value) { secrets.put(name, value); return this; }
        @Override public DatagramSocket udp() throws IOException { throw new IOException("no UDP here"); }
        @Override public Socket tcp(InetSocketAddress to, int ms) throws IOException {
            asked.add(to);
            Socket s = new Socket();
            s.connect(really != null ? really : to, ms);
            s.setSoTimeout(ms);
            return s;
        }
        @Override public List<InetAddress> everyone() { return Collections.emptyList(); }
        @Override public String secret(String name) { return secrets.getOrDefault(name, ""); }
    }

    private final MockWebServer server = new MockWebServer();
    private final Link link = new Link();
    private final HomeHttp http = new HomeHttp(true);
    private String base;

    @Before public void up() throws Exception { server.start(); base = "http://127.0.0.1:" + server.getPort(); }
    @After public void down() throws Exception { server.shutdown(); }

    private static String why(org.junit.function.ThrowingRunnable r) {
        IOException e = assertThrows(IOException.class, r);
        assertFalse(e.getMessage(), e.getMessage().contains("127.0.0.1") || e.getMessage().contains("test-token"));
        return e.getMessage();
    }

    /** A server that says exactly these bytes, whatever it is asked, and then closes (or, with hold, goes quiet). */
    private String raw(String answer, boolean hold) throws Exception {
        ServerSocket s = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
        Thread t = new Thread(() -> {
            try (ServerSocket own = s; Socket c = own.accept()) {
                InputStream in = c.getInputStream();
                for (int last = 0, now; (now = in.read()) >= 0 && !(last == '\n' && now == '\r'); last = now) { /* up to the empty line that ends the request's head */ }
                in.read();
                c.getOutputStream().write(answer.getBytes("UTF-8"));
                c.getOutputStream().flush();
                if (hold) in.read();
            } catch (IOException e) { /* the test closed its side first */ }
        });
        t.setDaemon(true); t.start();
        return "http://127.0.0.1:" + s.getLocalPort();
    }

    @Test public void sendsAWholeRequestAndReadsTheAnswer() throws Exception {
        server.enqueue(new MockResponse().setBody("{\"a\":\"ఫ్యాన్\"}"));
        HomeHttp.Reply r = http.ask(link, "POST", base + "/x/y?z=1", "{\"n\":\"పంఖా\"}", 2000, "Authorization", "Bearer test-token");
        assertEquals(200, r.code);
        assertEquals("ఫ్యాన్", r.object().getString("a"));
        RecordedRequest q = server.takeRequest();
        assertEquals("POST /x/y?z=1 HTTP/1.1", q.getRequestLine());
        assertEquals("Bearer test-token", q.getHeader("Authorization"));
        assertEquals("application/json", q.getHeader("Content-Type"));
        assertEquals("close", q.getHeader("Connection"));
        assertEquals("127.0.0.1:" + server.getPort(), q.getHeader("Host"));
        assertEquals("{\"n\":\"పంఖా\"}", q.getBody().readUtf8());
        assertEquals("", http.ask(link, "GET", raw("HTTP/1.1 204 No Content\r\n\r\n", true), null, 2000).body);
    }

    @Test public void readsChunksAndAnswersThatEndWithTheConnection() throws Exception {
        server.enqueue(new MockResponse().setChunkedBody("[1,2,3,4,5,6,7,8]", 3));
        assertEquals(8, http.ask(link, "GET", base, null, 2000).list().length());
        assertEquals("abc", http.ask(link, "GET", raw("HTTP/1.1 200 OK\r\ntransfer-encoding: Chunked\r\n\r\n2;x=y\r\nab\r\n1 \r\nc\r\n0\r\n\r\n", true), null, 2000).body);
        assertEquals("abc", http.ask(link, "GET", raw("HTTP/1.0 200 OK\r\n\r\nabc", false), null, 2000).body);
        assertEquals("abc", http.ask(link, "GET", raw("HTTP/1.1 100 Continue\r\n\r\nHTTP/1.1 200\r\nContent-Length: 3\r\n\r\nabcdef", true), null, 2000).body);
    }

    @Test public void plainHttpOnlyGoesToTheHome() throws Exception {
        for (String s : new String[]{"10.0.0.5", "172.16.0.1", "172.31.9.9", "192.168.1.5", "169.254.3.4", "fd12::1", "fe80::1"}) assertTrue(s, HomeHttp.home(InetAddress.getByName(s)));
        for (String s : new String[]{"8.8.8.8", "172.15.0.1", "172.32.0.1", "192.169.1.1", "100.64.0.1", "127.0.0.1", "0.0.0.0", "::1", "::", "2001:4860:4860::8888", "::ffff:8.8.8.8", "fec0::1"}) assertFalse(s, HomeHttp.home(InetAddress.getByName(s)));
        for (String s : new String[]{"http://8.8.8.8:8123/", "http://[2001:4860:4860::8888]/", "http://134744072/"}) {
            HomeBrand.Refused e = assertThrows(HomeBrand.Refused.class, () -> http.ask(link, "GET", s, null, 2000, "Authorization", "Bearer test-token"));
            assertEquals("that address needs https", e.getMessage());
        }
        assertThrows("this phone itself is only for tests", HomeBrand.Refused.class, () -> new HomeHttp().ask(link, "GET", base, null, 2000));
        assertTrue("nothing was connected to", link.asked.isEmpty());
        link.really = new InetSocketAddress("127.0.0.1", server.getPort());
        server.enqueue(new MockResponse().setBody("hi"));
        assertEquals("hi", new HomeHttp().ask(link, "GET", "http://192.168.1.5:8123/", null, 2000).body);
        assertEquals("exactly the address that was checked", new InetSocketAddress(InetAddress.getByName("192.168.1.5"), 8123), link.asked.get(0));
        assertFalse(link.asked.get(0).isUnresolved());
    }

    @Test public void neverFollowsARedirect() throws Exception {
        try (MockWebServer other = new MockWebServer()) {
            other.start();
            MockResponse go = new MockResponse().setResponseCode(302).setHeader("Location", "http://127.0.0.1:" + other.getPort() + "/");
            server.enqueue(go); server.enqueue(go);
            assertEquals(302, http.ask(link, "GET", base, null, 2000, "Authorization", "Bearer test-token").code);
            assertEquals(302, HomeHttp.web(new URL(base), "GET", null, 2000, "Authorization", "Bearer test-token").code);
            assertNull(other.takeRequest(100, TimeUnit.MILLISECONDS));
        }
    }

    @Test public void theHttpsWaySendsAndReadsTheSame() throws Exception {
        server.enqueue(new MockResponse().setBody("{}"));
        server.enqueue(new MockResponse().setResponseCode(401).setBody("no"));
        server.enqueue(new MockResponse().setBody("x".repeat(HomeHttp.MAX_BYTES + 1)));
        assertEquals("{}", HomeHttp.web(new URL(base + "/a"), "POST", "{\"b\":1}", 2000, "x-api-key", "test-token").body);
        RecordedRequest q = server.takeRequest();
        assertEquals("test-token", q.getHeader("x-api-key"));
        assertEquals("{\"b\":1}", q.getBody().readUtf8());
        HomeHttp.Reply r = HomeHttp.web(new URL(base), "GET", null, 2000);
        assertEquals("401 no", r.code + " " + r.body);
        assertEquals("the answer is too big", why(() -> HomeHttp.web(new URL(base), "GET", null, 2000)));
    }

    @Test public void tooBigIsRefusedBeforeItIsRead() throws Exception {
        int big = HomeHttp.MAX_BYTES + 1;
        assertEquals("the answer is too big", why(() -> http.ask(link, "GET", raw("HTTP/1.1 200 OK\r\nContent-Length: " + big + "\r\n\r\n", true), null, 2000)));
        assertEquals("the answer is too big", why(() -> http.ask(link, "GET", raw("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n3\r\nabc\r\n" + Integer.toHexString(big) + "\r\n", true), null, 2000)));
        assertEquals("the answer is too big", why(() -> http.ask(link, "GET", raw("HTTP/1.1 200 OK\r\n\r\n" + "x".repeat(big), false), null, 2000)));
        assertEquals("the answer made no sense", why(() -> http.ask(link, "GET", raw("HTTP/1.1 200 OK\r\nX: " + "y".repeat(9000), true), null, 2000)));
    }

    @Test public void oddAnswersAreErrors() throws Exception {
        for (String s : new String[]{"SSH-2.0-OpenSSH_9\r\n", "HTTP/1.1 200 OK\r\nContent-Length: -5\r\n\r\n", "HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\nzz\r\n", "HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n1\r\nabc\r\n"})
            assertEquals(s, "the answer made no sense", why(() -> http.ask(link, "GET", raw(s, false), null, 2000)));
        for (String s : new String[]{"", "HTTP/1.1 200 OK\r\nContent-Length: 9\r\n\r\nabc", "HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n3\r\nabc\r\n"})
            assertEquals(s, "the answer broke off", why(() -> http.ask(link, "GET", raw(s, false), null, 2000)));
        for (String s : new String[]{"", "no", "{\"a\":"}) {
            assertEquals("the answer made no sense", why(() -> new HomeHttp.Reply(200, s).object()));
            assertEquals("the answer made no sense", why(() -> new HomeHttp.Reply(200, s).list()));
        }
    }

    @Test public void givesUpInTime() throws Exception {
        long start = System.nanoTime();
        assertTrue(why(() -> http.ask(link, "GET", raw("", true), null, 200)).startsWith("no answer"));
        server.enqueue(new MockResponse().setBody("x".repeat(100)).throttleBody(1, 50, TimeUnit.MILLISECONDS));
        assertTrue("a slow drip ends too", why(() -> http.ask(link, "GET", base, null, 300)).startsWith("no answer"));
        String quiet = raw("", true);
        assertThrows(java.net.SocketTimeoutException.class, () -> HomeHttp.web(new URL(quiet), "GET", null, 300));
        assertTrue((System.nanoTime() - start) / 1_000_000 < 2500);
        int closed;
        try (ServerSocket s = new ServerSocket(0)) { closed = s.getLocalPort(); }
        assertEquals("no answer (ConnectException)", why(() -> http.ask(link, "GET", "http://127.0.0.1:" + closed, null, 500)));
    }

    @Test public void nothingCanBeSlippedIntoTheRequest() {
        for (String s : new String[]{base + "/a b", base + "/a\r\nX: y", "ftp://192.168.1.5/", "file:///etc/passwd", "http://"}) assertThrows(s, IOException.class, () -> http.ask(link, "GET", s, null, 500));
        assertThrows(HomeBrand.Refused.class, () -> http.ask(link, "GET", base, null, 500, "Authorization", "Bearer a\r\nX: y"));
        assertThrows(HomeBrand.Refused.class, () -> HomeHttp.key("test\ntoken", "The token"));
        assertThrows(HomeBrand.Refused.class, () -> HomeHttp.key("test token", "The token"));
        assertTrue(link.asked.isEmpty());
    }

    @Test public void namesAreCleaned() {
        assertEquals("Hall fan", HomeHttp.clean("  Hall\n\u0000 fan\u202E "));
        assertEquals("", HomeHttp.clean(null));
        assertEquals("", HomeHttp.clean("null"));
        assertEquals(60, HomeHttp.clean("x".repeat(500)).length());
        assertEquals(60, HomeHttp.clean("💡".repeat(500)).codePointCount(0, 120));
        assertEquals("joined letters stay", "ఫ్యాన్\u200C", HomeHttp.clean("ఫ్యాన్\u200C"));
    }
}
