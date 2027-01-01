package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Base64;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import okio.ByteString;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** The real connection code against a pretend live service on this computer: what is sent, and what each answer means. */
public class LiveLineTest {
    private final MockWebServer server = new MockWebServer();
    private final BlockingQueue<String> got = new LinkedBlockingQueue<>();
    private final BlockingQueue<Integer> closed = new LinkedBlockingQueue<>();
    private final BlockingQueue<WebSocket> open = new LinkedBlockingQueue<>();
    private String before;

    @Before public void start() throws Exception {
        server.start();
        before = LiveSocket.address;
        LiveSocket.address = server.url("/live").toString();
    }

    @After public void stop() throws Exception {
        LiveSocket.address = before;
        server.shutdown();
    }

    private void answerCalls() {
        server.enqueue(new MockResponse().withWebSocketUpgrade(new WebSocketListener() {
            @Override public void onOpen(WebSocket s, Response r) { open.add(s); }
            @Override public void onMessage(WebSocket s, String text) { got.add(text); }
            @Override public void onClosing(WebSocket s, int code, String reason) { closed.add(code); s.close(code, null); }
        }));
    }

    private static LiveHearing.News wait(LiveLine l) throws InterruptedException {
        for (int i = 0; i < 500; i++) { LiveHearing.News n = l.next(); if (n != null) return n; Thread.sleep(10); }
        return null;
    }

    private String next() throws InterruptedException { return got.poll(5, TimeUnit.SECONDS); }

    @Test public void soundGoesOutAndWordsComeBack() throws Exception {
        answerCalls();
        LiveLine l = new LiveLine("AIza-secret", LiveLine.MODELS[0], Arrays.asList("Jarvis", "WhatsApp"));
        JSONObject setup = new JSONObject(next()).getJSONObject("setup");
        assertEquals("models/gemini-transcribe-live-1", setup.getString("model"));
        assertEquals("TEXT", setup.getJSONObject("generationConfig").getJSONArray("responseModalities").getString(0));
        JSONObject hear = setup.getJSONObject("inputAudioTranscription");
        assertEquals("[\"en-IN\",\"hi-IN\",\"te-IN\"]", hear.getJSONArray("languageCodes").toString());
        assertEquals("[\"Jarvis\",\"WhatsApp\"]", hear.getJSONArray("customVocabulary").toString());
        RecordedRequest r = server.takeRequest(5, TimeUnit.SECONDS);
        assertEquals("the key goes in a header", "AIza-secret", r.getHeader("x-goog-api-key"));
        assertFalse("never in the address", r.getPath().contains("secret"));

        WebSocket s = open.poll(5, TimeUnit.SECONDS);
        s.send(ByteString.encodeUtf8("{\"setupComplete\":{}}")); // Google sends JSON as binary messages
        assertEquals(LiveHearing.News.Kind.READY, wait(l).kind);

        l.sound(new short[]{1, -2, 32767, -32768});
        JSONObject audio = new JSONObject(next()).getJSONObject("realtimeInput").getJSONObject("audio");
        assertEquals("audio/pcm;rate=16000", audio.getString("mimeType"));
        assertArrayEquals("16-bit, low byte first", new byte[]{1, 0, -2, -1, -1, 127, 0, -128}, Base64.getDecoder().decode(audio.getString("data")));
        l.finish();
        assertTrue(new JSONObject(next()).getJSONObject("realtimeInput").getBoolean("audioStreamEnd"));

        s.send(ByteString.encodeUtf8("{\"serverContent\":{\"interimInputTranscription\":{\"text\":\"open you\"}}}"));
        LiveHearing.News n = wait(l);
        assertEquals(LiveHearing.News.Kind.GUESS, n.kind);
        assertEquals("open you", n.text);
        s.send("{\"serverContent\":{\"inputTranscription\":{\"text\":\"Open YouTube.\",\"languageCode\":\"en-IN\"},\"turnComplete\":true}}");
        n = wait(l);
        assertEquals(LiveHearing.News.Kind.WORDS, n.kind);
        assertEquals("Open YouTube.", n.text);
        assertEquals(LiveHearing.News.Kind.END, wait(l).kind);
        s.send("not json at all");
        s.send("{\"usageMetadata\":{\"totalTokenCount\":12}}");
        l.close();
        assertEquals(1000, (int) closed.poll(5, TimeUnit.SECONDS));
        assertNull("closing it is no failure", l.next());
    }

    @Test public void withoutExtrasOnlyWhatIsNeededIsSent() throws Exception {
        answerCalls();
        LiveLine l = new LiveLine("k", LiveLine.MODELS[1], null);
        JSONObject setup = new JSONObject(next()).getJSONObject("setup");
        assertEquals("models/gemini-3.5-transcribe-live", setup.getString("model"));
        assertEquals(0, setup.getJSONObject("inputAudioTranscription").length());
        l.close();
    }

    private LiveHearing.Why closedWith(int code, String reason) throws Exception {
        answerCalls();
        LiveLine l = new LiveLine("k", LiveLine.MODELS[0], null);
        open.poll(5, TimeUnit.SECONDS).close(code, reason);
        LiveHearing.News n = wait(l);
        assertEquals(LiveHearing.News.Kind.LOST, n.kind);
        assertNull("told once", l.next());
        l.sound(new short[4]); // nothing happens on a lost line
        return n.why;
    }

    @Test public void eachRefusalIsUnderstood() throws Exception {
        assertEquals(LiveHearing.Why.BAD_KEY, closedWith(1007, "API key not valid. Please pass a valid API key.")); // Google's own words
        assertEquals(LiveHearing.Why.BAD_KEY, closedWith(1008, "Your project has been denied access. Please contact support.")); // many free keys in the second half of 2026
        assertEquals(LiveHearing.Why.NOT_SERVED, closedWith(1008, "The Gemini API free tier is not available for this project. To use the Gemini API, please set up billing to upgrade to the")); // cut off: 123 bytes are all it can send
        assertEquals(LiveHearing.Why.UNVERIFIED, closedWith(1008, "Project 123456789 must be verified before it can use the Gemini API Free tier. Permission denied."));
        assertEquals(LiveHearing.Why.LIMIT, closedWith(1011, "You exceeded your current quota, please check your plan and billing details."));
        assertEquals(LiveHearing.Why.NOT_SERVED, closedWith(1008, "models/gemini-transcribe-live-1 is not found for API version v1beta, or is not supported for bidiGenerateContent."));
        assertEquals(LiveHearing.Why.NOT_SERVED, closedWith(1007, "User location is not supported for the API use."));
        assertEquals(LiveHearing.Why.REFUSED, closedWith(1007, "Invalid JSON payload received. Unknown name \"customVocabulary\""));
        assertEquals(LiveHearing.Why.DROPPED, closedWith(1011, "Internal error encountered."));
        assertEquals(LiveHearing.Why.DROPPED, closedWith(1000, ""));
    }

    @Test public void soundThatWasNotSentYetNeverGoesOut() throws Exception {
        CountDownLatch slow = new CountDownLatch(1), gone = new CountDownLatch(1);
        AtomicInteger arrived = new AtomicInteger();
        server.enqueue(new MockResponse().withWebSocketUpgrade(new WebSocketListener() {
            @Override public void onMessage(WebSocket s, String text) {
                try { slow.await(5, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                arrived.incrementAndGet();
            }
            @Override public void onClosing(WebSocket s, int code, String reason) { s.close(code, null); gone.countDown(); }
            @Override public void onFailure(WebSocket s, Throwable t, Response r) { gone.countDown(); }
        }));
        LiveLine l = new LiveLine("k", LiveLine.MODELS[0], null);
        for (int i = 0; i < 14; i++) l.sound(new short[400_000]); // 15 MB: more than the network in between holds
        assertTrue(l.waiting() > 1_000_000);
        l.close();
        slow.countDown();
        assertTrue(gone.await(10, TimeUnit.SECONDS));
        assertTrue("only what was on its way arrives: " + arrived.get(), arrived.get() < 14);
    }

    @Test public void aPlainNoComesFromTheNetworkInBetween() throws Exception {
        for (int[] c : new int[][]{{403, LiveHearing.Why.NO_CONNECTION.ordinal()}, {502, LiveHearing.Why.NO_CONNECTION.ordinal()}, {503, LiveHearing.Why.DROPPED.ordinal()}, {409, LiveHearing.Why.DROPPED.ordinal()}, {429, LiveHearing.Why.LIMIT.ordinal()}, {404, LiveHearing.Why.NOT_SERVED.ordinal()}}) {
            server.enqueue(new MockResponse().setResponseCode(c[0]));
            LiveHearing.News n = wait(new LiveLine("k", LiveLine.MODELS[0], null));
            assertEquals("HTTP " + c[0], c[1], n.why.ordinal());
        }
    }

    @Test public void aProjectToVerifyIsNoWrongKey() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(403).setBody("{\"error\":{\"code\":403,\"status\":\"PERMISSION_DENIED\",\"details\":[{\"reason\":\"FREE_TIER_VERIFICATION_REQUIRED\"}]}}"));
        assertEquals(LiveHearing.Why.UNVERIFIED, wait(new LiveLine("k", LiveLine.MODELS[0], null)).why);
        server.enqueue(new MockResponse().setResponseCode(403).setBody("<html>Log in to use this Wi-Fi</html>"));
        assertEquals(LiveHearing.Why.NO_CONNECTION, wait(new LiveLine("k", LiveLine.MODELS[0], null)).why);
    }

    @Test public void noServerAtAllIsNoConnection() throws Exception {
        LiveSocket.address = "http://127.0.0.1:1/live";
        assertEquals(LiveHearing.Why.NO_CONNECTION, wait(new LiveLine("k", LiveLine.MODELS[0], null)).why);
    }

    /** An odd letter in a key (pasted with an invisible one) is an error whose text holds the key, and the listening loop would log it. */
    @Test public void aKeyThatCantBeSentIsNeverTried() throws Exception {
        for (String odd : new String[]{"AIzaSyFakeFakeFakeFakeFake\u200bFakeFake", "AIzaSyFakeFakeFakeFakeFake\nFakeFake", ""}) assertFalse(AiKeys.looksValid(odd));
        String ears = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("src/main/java/com/growthos/jarvis/LiveEars.java")), java.nio.charset.StandardCharsets.UTF_8);
        int read = ears.indexOf("key = inUse ?"), checked = ears.indexOf("if (!AiKeys.looksValid(key)) key = \"\";"), used = ears.indexOf("print = AiKeys.fingerprint(key)");
        assertTrue(read > 0 && checked > read && used > checked);
    }

    @Test public void theRealAddressIsGooglesOwnAndEncrypted() {
        assertTrue(before.startsWith("https://generativelanguage.googleapis.com/"));
    }
}
