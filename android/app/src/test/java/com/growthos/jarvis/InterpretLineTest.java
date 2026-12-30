package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Base64;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okio.ByteString;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** The translator's connection against a pretend Google on this computer: what is asked for, and what each message means. */
public class InterpretLineTest {
    private final MockWebServer server = new MockWebServer();
    private final BlockingQueue<String> got = new LinkedBlockingQueue<>();
    private final BlockingQueue<WebSocket> open = new LinkedBlockingQueue<>();
    private String before;

    @Before public void start() throws Exception {
        server.start();
        before = LiveSocket.address;
        LiveSocket.address = server.url("/translate").toString();
        server.enqueue(new MockResponse().withWebSocketUpgrade(new WebSocketListener() {
            @Override public void onOpen(WebSocket s, Response r) { open.add(s); }
            @Override public void onMessage(WebSocket s, String text) { got.add(text); }
            @Override public void onClosing(WebSocket s, int code, String reason) { s.close(code, null); }
        }));
    }

    @After public void stop() throws Exception {
        LiveSocket.address = before;
        server.shutdown();
    }

    private static Interpret.News wait(InterpretLine l) throws InterruptedException {
        for (int i = 0; i < 500; i++) { Interpret.News n = l.next(); if (n != null) return n; Thread.sleep(10); }
        throw new AssertionError("no news");
    }

    @Test public void oneLanguageIsAskedFor() throws Exception {
        JSONObject setup = new JSONObject(InterpretLine.translate(InterpretLine.MODELS[0], Interpret.OTHER, "hi", false)).getJSONObject("setup");
        assertEquals("models/gemini-4-live-translate", setup.getString("model"));
        JSONObject config = setup.getJSONObject("generationConfig");
        assertEquals("{\"targetLanguageCode\":\"hi\"}", config.getJSONObject("translationConfig").toString());
        assertEquals("[\"AUDIO\"]", config.getJSONArray("responseModalities").toString());
        assertEquals("Kore", config.getJSONObject("speechConfig").getJSONObject("voiceConfig").getJSONObject("prebuiltVoiceConfig").getString("voiceName"));
        assertTrue("the words are shown, too", setup.has("inputAudioTranscription") && setup.has("outputAudioTranscription"));
        assertFalse("this model takes no instructions and no tools", setup.has("systemInstruction") || setup.has("tools"));
        JSONObject plain = new JSONObject(InterpretLine.translate(InterpretLine.MODELS[1], Interpret.OWNER, "te", true)).getJSONObject("setup");
        assertFalse("only what is needed", plain.getJSONObject("generationConfig").has("speechConfig"));
        assertEquals("te", plain.getJSONObject("generationConfig").getJSONObject("translationConfig").getString("targetLanguageCode"));
    }

    @Test public void oneConnectionForBothOnlyTranslates() throws Exception {
        JSONObject setup = new JSONObject(InterpretLine.both("te", "hi", false)).getJSONObject("setup");
        assertEquals("models/gemini-4-live", setup.getString("model"));
        assertFalse("it can do nothing on the phone", setup.has("tools"));
        String rules = setup.getJSONObject("systemInstruction").getJSONArray("parts").getJSONObject(0).getString("text");
        for (String s : new String[]{"in Telugu, say in Hindi", "in Hindi, or in any other language, say in Telugu", "never answer it"}) assertTrue(s, rules.contains(s));
        assertFalse(setup.getJSONObject("generationConfig").has("translationConfig"));
    }

    @Test public void wordsAndVoiceComeBack() throws Exception {
        InterpretLine l = new InterpretLine("AIza-secret", InterpretLine.translate(InterpretLine.MODELS[0], Interpret.OWNER, "te", false));
        WebSocket google = open.poll(5, TimeUnit.SECONDS);
        assertTrue(got.poll(5, TimeUnit.SECONDS).contains("translationConfig"));
        assertEquals("the key goes in a header", "AIza-secret", server.takeRequest(5, TimeUnit.SECONDS).getHeader("x-goog-api-key"));
        google.send(ByteString.encodeUtf8("{\"setupComplete\":{}}"));
        assertEquals(Interpret.News.Kind.READY, wait(l).kind);
        l.sound(new short[]{1, -2});
        assertEquals("AQD+/w==", new JSONObject(got.poll(5, TimeUnit.SECONDS)).getJSONObject("realtimeInput").getJSONObject("audio").getString("data"));
        google.send("{\"serverContent\":{\"inputTranscription\":{\"text\":\"आप कैसे\",\"languageCode\":\"hi\"}}}");
        Interpret.News n = wait(l);
        assertEquals(Interpret.News.Kind.HEARD, n.kind);
        assertEquals("आप कैसे", n.text);
        byte[] pcm = {1, 2, 3, 4, 5, 6};
        google.send("{\"serverContent\":{\"outputTranscription\":{\"text\":\"మీరు ఎలా\"},\"modelTurn\":{\"parts\":[{\"inlineData\":{\"mimeType\":\"audio/pcm;rate=24000\",\"data\":\"" + Base64.getEncoder().encodeToString(pcm) + "\"}}]}}}");
        n = wait(l);
        assertEquals(Interpret.News.Kind.SAID, n.kind);
        assertEquals("మీరు ఎలా", n.text);
        assertArrayEquals(pcm, wait(l).sound);
        google.send("{\"serverContent\":{\"turnComplete\":true}}");
        google.send("{\"goAway\":{\"timeLeft\":\"50s\"}}");
        assertEquals(Interpret.News.Kind.LEAVING, wait(l).kind);
        google.close(1011, "You exceeded your current quota, please check your plan and billing details.");
        n = wait(l);
        assertEquals(Interpret.News.Kind.LOST, n.kind);
        assertEquals(LiveHearing.Why.LIMIT, n.why);
        l.sound(new short[]{1}); // nothing happens any more
        assertNull(l.next());
    }
}
