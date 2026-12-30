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
import okhttp3.mockwebserver.RecordedRequest;
import okio.ByteString;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** The real-time talk connection against a pretend Google on this computer: what is asked for, and what each message means. */
public class TalkLineTest {
    private final MockWebServer server = new MockWebServer();
    private final BlockingQueue<String> got = new LinkedBlockingQueue<>();
    private final BlockingQueue<WebSocket> open = new LinkedBlockingQueue<>();
    private String before;

    @Before public void start() throws Exception {
        server.start();
        before = LiveSocket.address;
        LiveSocket.address = server.url("/talk").toString();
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

    private static Talk.News wait(TalkLine l) throws InterruptedException {
        for (int i = 0; i < 500; i++) { Talk.News n = l.next(); if (n != null) return n; Thread.sleep(10); }
        throw new AssertionError("no news");
    }

    private JSONObject next() throws Exception { return new JSONObject(got.poll(5, TimeUnit.SECONDS)); }

    private static final String RULES = TalkLine.rules("Boss", "Sunday 27 December 2026, 7:30 PM", "Hyderabad", "Telugu", "- my wife is Priya\n", "Owner: hi\nJarvis: Hello Boss.");

    @Test public void itAsksForAVoiceWithTwoJobsAndNothingAFreeKeyCantHave() throws Exception {
        TalkLine l = new TalkLine("AIza-secret", RULES, false);
        JSONObject setup = next().getJSONObject("setup");
        RecordedRequest r = server.takeRequest(5, TimeUnit.SECONDS);
        assertEquals("the key goes in a header", "AIza-secret", r.getHeader("x-goog-api-key"));
        assertFalse("never in the address", r.getPath().contains("secret"));
        assertEquals("models/gemini-4-live", setup.getString("model"));
        JSONObject speak = setup.getJSONObject("generationConfig");
        assertEquals("[\"AUDIO\"]", speak.getJSONArray("responseModalities").toString());
        assertEquals("Charon", speak.getJSONObject("speechConfig").getJSONObject("voiceConfig").getJSONObject("prebuiltVoiceConfig").getString("voiceName"));
        assertTrue(setup.has("inputAudioTranscription") && setup.has("outputAudioTranscription"));
        JSONArray tools = setup.getJSONArray("tools");
        assertEquals("no Google Search: a free key is refused with it", 1, tools.length());
        JSONArray jobs = tools.getJSONObject(0).getJSONArray("functionDeclarations");
        assertEquals(2, jobs.length());
        assertEquals("phone_command", jobs.getJSONObject(0).getString("name"));
        assertEquals("NON_BLOCKING", jobs.getJSONObject(0).getString("behavior"));
        assertEquals("STRING", jobs.getJSONObject(0).getJSONObject("parameters").getJSONObject("properties").getJSONObject("words").getString("type"));
        assertEquals("look_at_screen", jobs.getJSONObject(1).getString("name"));
        String rules = setup.getJSONObject("systemInstruction").getJSONArray("parts").getJSONObject(0).getString("text");
        for (String s : new String[]{"Call them Boss", "answer in Telugu", "Sunday 27 December 2026, 7:30 PM", "in Hyderabad", "my wife is Priya", "Jarvis: Hello Boss.", "Never ask for passwords"})
            assertTrue(s, rules.contains(s));
        l.close();
    }

    @Test public void afterARefusalItAsksForLess() throws Exception {
        TalkLine l = new TalkLine("k", RULES, true);
        JSONObject setup = next().getJSONObject("setup");
        assertFalse(setup.getJSONObject("generationConfig").has("speechConfig"));
        assertFalse(setup.toString().contains("behavior"));
        assertFalse(setup.has("contextWindowCompression"));
        l.done(new Talk.Job("7", false, "torch on"), "Done.", false);
        assertFalse(next().toString().contains("scheduling"));
        l.close();
    }

    @Test public void soundAndWordsAndJobsComeBack() throws Exception {
        TalkLine l = new TalkLine("k", RULES, false);
        next();
        WebSocket s = open.poll(5, TimeUnit.SECONDS);
        s.send(ByteString.encodeUtf8("{\"setupComplete\":{}}"));
        assertEquals(Talk.News.Kind.READY, wait(l).kind);
        l.sound(new short[]{1, -2});
        assertEquals("audio/pcm;rate=16000", next().getJSONObject("realtimeInput").getJSONObject("audio").getString("mimeType"));
        l.finish();
        assertTrue(next().getJSONObject("realtimeInput").getBoolean("audioStreamEnd"));

        byte[] pcm = {1, 2, 3, 4, 5, 6}, more = {9, 8, 7, 6, 5, 4};
        String a = Base64.getEncoder().encodeToString(pcm), b = Base64.getEncoder().encodeToString(more), none = Base64.getEncoder().encodeToString(new byte[4]);
        s.send(ByteString.encodeUtf8("{\"serverContent\":{\"inputTranscription\":{\"text\":\"What time is it?\"}}}"));
        s.send(ByteString.encodeUtf8("{\"serverContent\":{\"modelTurn\":{\"role\":\"model\",\"parts\":[{\"inlineData\":{\"mimeType\":\"audio/pcm;rate=24000\",\"data\":\"" + none + "\"}},{\"inlineData\":{\"mimeType\":\"audio/pcm;rate=24000\",\"data\":\"" + a + "\"}},{\"inlineData\":{\"data\":\"" + b + "\"}}]},\"outputTranscription\":{\"text\":\"It is\"}}}"));
        s.send(ByteString.encodeUtf8("{\"serverContent\":{\"generationComplete\":true}}"));
        s.send(ByteString.encodeUtf8("{\"serverContent\":{\"turnComplete\":true},\"usageMetadata\":{\"totalTokenCount\":9}}"));
        Talk.News n = wait(l);
        assertEquals(Talk.News.Kind.OWNER, n.kind);
        assertEquals("What time is it?", n.text);
        n = wait(l);
        assertEquals("the empty first piece is left out", Talk.News.Kind.SOUND, n.kind);
        assertArrayEquals(pcm, n.sound);
        assertArrayEquals("every part of a message counts", more, wait(l).sound);
        n = wait(l);
        assertEquals(Talk.News.Kind.JARVIS, n.kind);
        assertEquals("It is", n.text);
        assertEquals(Talk.News.Kind.DONE, wait(l).kind);
        s.send("{\"serverContent\":{\"interrupted\":true}}");
        assertEquals(Talk.News.Kind.INTERRUPTED, wait(l).kind);
        s.send("{\"goAway\":{\"timeLeft\":\"50s\"}}");
        assertEquals(Talk.News.Kind.LEAVING, wait(l).kind);

        s.send("{\"toolCall\":{\"functionCalls\":[{\"id\":\"f1\",\"name\":\"phone_command\",\"args\":{\"words\":\" turn on the torch \"}},{\"id\":\"f2\",\"name\":\"look_at_screen\",\"args\":{\"question\":\"what is this\"}},{\"id\":\"f3\",\"name\":\"phone_command\"}]}}");
        Talk.Job job = wait(l).job;
        assertEquals("f1", job.id);
        assertEquals("turn on the torch", job.words);
        assertFalse(job.screen);
        job = wait(l).job;
        assertTrue(job.screen);
        assertEquals("what is this", job.words);
        assertEquals("no words: Talk refuses it", "", wait(l).job.words);
        l.done(job, "The phone told the owner: \"a \u0C2A\"", false);
        JSONObject f = next().getJSONObject("toolResponse").getJSONArray("functionResponses").getJSONObject(0);
        assertEquals("f2", f.getString("id"));
        assertEquals("look_at_screen", f.getString("name"));
        assertEquals("The phone told the owner: \"a \u0C2A\"", f.getJSONObject("response").getString("result"));
        assertEquals("the owner knows already", "SILENT", f.getString("scheduling"));

        s.close(1011, "You exceeded your current quota, please check your plan and billing details.");
        n = wait(l);
        assertEquals(Talk.News.Kind.LOST, n.kind);
        assertEquals(LiveHearing.Why.LIMIT, n.why);
        assertNull(l.next());
    }

    @Test public void whatTheOwnerShowsGoesAsAPictureAndTheTalkAnswersAboutIt() throws Exception {
        TalkLine l = new TalkLine("k", RULES, false);
        JSONObject setup = next().getJSONObject("setup");
        assertTrue("with pictures Google ends a talk after two minutes without this", setup.getJSONObject("contextWindowCompression").has("slidingWindow"));
        WebSocket s = open.poll(5, TimeUnit.SECONDS);
        s.send("{\"setupComplete\":{}}");
        assertEquals(Talk.News.Kind.READY, wait(l).kind);
        byte[] jpeg = {(byte) 0xff, (byte) 0xd8, 1, 2, 3};
        l.picture(jpeg);
        JSONObject in = next().getJSONObject("realtimeInput");
        assertFalse(in.has("audio"));
        assertEquals("image/jpeg", in.getJSONObject("video").getString("mimeType"));
        assertArrayEquals(jpeg, Base64.getDecoder().decode(in.getJSONObject("video").getString("data")));
        l.done(new Talk.Job("s1", true, "what is this"), "The picture is their screen now.", true);
        JSONObject f = next().getJSONObject("toolResponse").getJSONArray("functionResponses").getJSONObject(0);
        assertEquals("answer now, about the picture", "INTERRUPT", f.getString("scheduling"));
        assertFalse("beside the result, not in it", f.getJSONObject("response").has("scheduling"));
        l.close();
    }

    @Test public void withoutFactsOrACityNothingIsSaidAboutThem() {
        String rules = TalkLine.rules("Boss", "now", "", "", "", "");
        assertFalse(rules.contains("asked you to") || rules.contains("the owner is in") || rules.contains("until now"));
    }
}
