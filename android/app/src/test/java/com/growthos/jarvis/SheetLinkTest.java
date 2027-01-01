package com.growthos.jarvis;

import static org.junit.Assert.*;

import java.io.IOException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** The way to the sheet helper: Google's redirect after the job, addresses that aren't Google's, and what each failure is called. */
public class SheetLinkTest {
    private static final String KEY = "0123456789abcdef0123456789abcdef";
    private final MockWebServer web = new MockWebServer();
    private String address;

    @Before public void start() throws IOException { web.start(); address = "http://localhost:" + web.getPort() + "/macros/s/x/exec"; }
    @After public void stop() throws IOException { web.shutdown(); SheetLink.test = null; }

    private JSONObject send() throws Exception { return SheetLink.send(address, KEY, new JSONObject().put("do", "fill").put("values", new JSONObject().put("Notes", "తెలుగు ok"))); }
    private String wrong() throws Exception { try { send(); return "no failure"; } catch (SheetLink.Wrong e) { assertFalse(SheetLink.later(e)); return e.code; } }

    @Test public void theAnswerComesFromTheSecondAddress() throws Exception {
        web.enqueue(new MockResponse().setResponseCode(302).setHeader("Location", "http://localhost:" + web.getPort() + "/macros/echo?user_content_key=abc"));
        web.enqueue(new MockResponse().setBody("{\"ok\":true,\"row\":7}"));
        assertEquals(7, send().getInt("row"));
        RecordedRequest post = web.takeRequest(), get = web.takeRequest();
        assertEquals("POST", post.getMethod());
        JSONObject sent = new JSONObject(post.getBody().readUtf8());
        assertEquals(KEY, sent.getString("key"));
        assertEquals("తెలుగు ok", sent.getJSONObject("values").getString("Notes"));
        assertEquals("GET", get.getMethod());
        assertEquals("the words and the key don't go along", 0, get.getBodySize());
        assertTrue(get.getPath().endsWith("user_content_key=abc"));
    }

    @Test public void onlyGoogleIsFollowed() throws Exception {
        URL g = new URL("https://script.google.com/macros/s/x/exec");
        assertTrue(SheetLink.trusted(new URL("https://script.googleusercontent.com/macros/echo?x=1"), g));
        for (String u : new String[]{"http://script.googleusercontent.com/macros/echo", "https://script.googleusercontent.com.evil.example/", "https://evil.example/", "https://localhost/", "https://accounts.google.com/ServiceLogin"}) assertFalse(u, SheetLink.trusted(new URL(u), g));
        web.enqueue(new MockResponse().setResponseCode(302).setHeader("Location", "https://evil.example/x"));
        assertEquals("page", wrong());
    }

    @Test public void failuresHaveNames() throws Exception {
        web.enqueue(new MockResponse().setResponseCode(302).setHeader("Location", "https://accounts.google.com/ServiceLogin?x"));
        assertEquals("signin", wrong());
        web.enqueue(new MockResponse().setResponseCode(401));
        assertEquals("signin", wrong());
        web.enqueue(new MockResponse().setResponseCode(404));
        assertEquals("gone", wrong());
        web.enqueue(new MockResponse().setBody("<!doctype html><title>Error</title>"));
        assertEquals("page", wrong());
        web.enqueue(new MockResponse().setResponseCode(302).setHeader("Location", address));
        for (int i = 0; i < 6; i++) web.enqueue(new MockResponse().setResponseCode(302).setHeader("Location", address));
        assertEquals("a circle ends", "page", wrong());
    }

    @Test public void aBusyGoogleIsTriedAgainLater() throws Exception {
        web.enqueue(new MockResponse().setResponseCode(503));
        try { send(); fail(); } catch (IOException e) { assertTrue(SheetLink.later(e)); }
        web.shutdown();
        try { send(); fail(); } catch (IOException e) { assertTrue(SheetLink.later(e)); }
        assertEquals(5 * 60_000L, SheetOutbox.waitMs(0));
        assertEquals(60 * 60_000L, SheetOutbox.waitMs(9));
    }

    @Test public void everyRefusalHasWords() throws Exception {
        for (String code : new String[]{"key", "no_access", "not_sheet", "no_tab", "empty", "no_column", "choice", "conflict", "no_row", "protected", "nothing", "changed", "busy", "google", "request", ""}) {
            String w = SheetLink.refused(new JSONObject().put("error", code), "sales sheet");
            assertTrue(code + ": " + w, w.startsWith("Boss, ") && w.endsWith(".") && !w.contains("null") && !w.contains("  "));
        }
        assertEquals("Boss, Status only takes Present and Absent. I wrote nothing.", SheetLink.refused(new JSONObject("{\"error\":\"choice\",\"column\":\"Status\",\"choices\":[\"Present\",\"Absent\"]}"), "sales sheet"));
    }

    @Test public void theTestHookIsNeverSetInTheApp() throws IOException {
        try (Stream<Path> files = Files.walk(Paths.get("src/main/java"))) {
            List<Path> bad = files.filter(f -> f.toString().endsWith(".java")).filter(f -> { try { return new String(Files.readAllBytes(f), "UTF-8").contains("SheetLink.test"); } catch (IOException e) { return true; } }).collect(Collectors.toList());
            assertTrue(bad.toString(), bad.isEmpty());
        }
    }
}
