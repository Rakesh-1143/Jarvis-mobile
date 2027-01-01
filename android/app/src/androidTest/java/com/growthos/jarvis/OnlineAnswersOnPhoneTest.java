package com.growthos.jarvis;

import static org.junit.Assert.assertTrue;

import android.app.UiAutomation;
import android.content.Context;
import android.os.Bundle;
import android.os.SystemClock;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.AfterClass;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.FixMethodOrder;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.MethodSorters;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Spoken commands that need the internet, an AI key or Jarvis control, inside the real Jarvis service, when each of
 * those works and when it doesn't. The web is {@link FakeWeb}: no request leaves the phone, and the AI keys are made up.
 * Every sentence must end with Jarvis saying something that fits, in the time an owner would wait.
 */
@RunWith(AndroidJUnit4.class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
public class OnlineAnswersOnPhoneTest {
    private static final Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private static final List<String> spoken = Collections.synchronizedList(new ArrayList<>());
    private final List<String> failures = new ArrayList<>();

    private static final String PLACE = "{\"results\":[{\"name\":\"Hyderabad\",\"latitude\":17.38,\"longitude\":78.46}]}";
    private static final String SKY = "{\"current\":{\"temperature_2m\":27.2,\"apparent_temperature\":28,\"weather_code\":0,\"relative_humidity_2m\":40},"
            + "\"daily\":{\"time\":[\"2026-12-24\",\"2026-12-25\"],\"weather_code\":[0,2],\"temperature_2m_max\":[31,30],\"temperature_2m_min\":[19,18],"
            + "\"precipitation_probability_max\":[10,40],\"sunrise\":[\"2026-12-24T06:40\",\"2026-12-25T06:41\"],\"sunset\":[\"2026-12-24T17:48\",\"2026-12-25T17:49\"]}}";
    private static final String AIR = "{\"current\":{\"us_aqi\":168,\"pm2_5\":80.0}}";
    private static final String NEWS = "<rss><channel><title>x</title><item><title>Rain in the city - The Paper</title></item><item><title>New train starts - Daily</title></item></channel></rss>";
    private static final String RATE = "{\"date\":\"2026-12-23\",\"base\":\"USD\",\"quote\":\"INR\",\"rate\":85.124}";
    private static final String COIN = "{\"bitcoin\":{\"inr\":8540000}}";
    private static final String WORD = "[{\"word\":\"brave\",\"meanings\":[{\"partOfSpeech\":\"adjective\",\"definitions\":[{\"definition\":\"Ready to face danger.\"}]}]}]";
    private static final String WIKI = "{\"type\":\"standard\",\"extract\":\"Anirudh Ravichander is an Indian composer. He works in Tamil films.\"}";
    /** Questions the phone has no answer to of its own: they need the web or an AI. */
    private static final String WHO = "who is anirudh ravichander", ASKED = "how tall is the cn tower";
    private static final String GEMINI = "generativelanguage.googleapis.com", OPENAI = "api.openai.com", CLAUDE = "api.anthropic.com";
    private static final String GEMINI_KEY = "test-key-not-real";

    private static UiAutomation ua() {
        return InstrumentationRegistry.getInstrumentation().getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
    }

    private static String shell(String cmd) {
        StringBuilder b = new StringBuilder();
        try (android.os.ParcelFileDescriptor out = ua().executeShellCommand(cmd);
             java.io.InputStream in = new android.os.ParcelFileDescriptor.AutoCloseInputStream(out)) {
            byte[] buf = new byte[4096]; int n;
            while ((n = in.read(buf)) >= 0) b.append(new String(buf, 0, n));
        } catch (java.io.IOException e) { ErrorLog.ignored("OnlineAnswersOnPhoneTest.shell", e); }
        return b.toString();
    }

    private static void report(String line) {
        android.util.Log.i("jarvis-e2e", line);
        Bundle b = new Bundle();
        b.putString("jarvis-e2e", line);
        InstrumentationRegistry.getInstrumentation().sendStatus(0, b);
    }

    private static void control(boolean on) {
        shell("settings put secure enabled_accessibility_services " + (on ? ctx.getPackageName() + "/" + WhatsAppSender.class.getName() : "null"));
        shell("settings put secure accessibility_enabled " + (on ? 1 : 0));
        long end = SystemClock.elapsedRealtime() + 15000;
        while (WhatsAppSender.running() != on && SystemClock.elapsedRealtime() < end) SystemClock.sleep(250);
    }

    /**
     * Only for lose_notifications in the test script: ends the app while Android connects the notification listener to it again, so that
     * Android gives up on the listener. The main thread is kept busy, so the listener can't be connected before the end.
     */
    private static void dropNotifications() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            SystemClock.sleep(14_000); // Android tries again 10 seconds after the start of this class stopped the app
            android.os.Process.killProcess(android.os.Process.myPid());
        });
    }

    @BeforeClass public static void startJarvis() {
        if (InstrumentationRegistry.getArguments().containsKey("drop")) dropNotifications();
        FakeWeb.install();
        control(false);
        WakeWordService.prefs(ctx).edit().putBoolean(WakeWordService.KEY_ENABLED, true)
                .putLong(WakeWordService.KEY_PAUSED_UNTIL, System.currentTimeMillis() + 3600_000L).commit();
        WakeWordService.start(ctx, null);
        long end = SystemClock.elapsedRealtime() + 15000;
        while ((WakeWordService.running() == null || !WakeWordService.running) && SystemClock.elapsedRealtime() < end) SystemClock.sleep(250);
        TestHooks.said = spoken::add;
        TestHooks.answer = () -> Collections.singletonList("no");
    }

    @AfterClass public static void stopJarvis() {
        TestHooks.said = null;
        TestHooks.answer = null;
        GeminiClient.removeKeyInSetup(ctx);
        WakeWordService.setEnabled(ctx, false);
        shell("svc wifi enable");
        shell("svc data enable");
        control(true);
        shell("input keyevent KEYCODE_HOME");
    }

    /** Says the sentence the way the microphone hands it over; the turn ends by itself or fails. */
    private void hear(String when, String sentence, int maxSeconds, String mustSay) {
        WakeWordService s = WakeWordService.running();
        Assume.assumeTrue("the Jarvis service didn't start on this phone", s != null && WakeWordService.running);
        spoken.clear();
        long start = SystemClock.elapsedRealtime();
        s.main.post(() -> {
            s.mode = WakeWordService.Mode.RESPONDING;
            s.sessionListen = false; s.softWake = false;
            s.session.end();
            s.lastAction = null;
            s.pending.clear();
            s.turn++;
            s.lastResult = "";
            s.main.removeCallbacks(s.watchdog);
            s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS);
            s.talk.handleCommand(Collections.singletonList(sentence));
        });
        SystemClock.sleep(300);
        long firstAt = 0, end = start + 90_000;
        while (s.mode == WakeWordService.Mode.RESPONDING && SystemClock.elapsedRealtime() < end) {
            if (firstAt == 0 && !spoken.isEmpty()) firstAt = SystemClock.elapsedRealtime();
            SystemClock.sleep(50);
        }
        boolean ended = s.mode != WakeWordService.Mode.RESPONDING;
        if (firstAt == 0) firstAt = SystemClock.elapsedRealtime();
        double took = (firstAt - start) / 1000.0;
        double turn = (SystemClock.elapsedRealtime() - start) / 1000.0;
        String said = String.join(" | ", new ArrayList<>(spoken));
        boolean ok = ended && took <= maxSeconds && turn <= maxSeconds + 25 && said.toLowerCase(Locale.ROOT).matches("(?s).*(?:" + mustSay.toLowerCase(Locale.ROOT) + ").*");
        String line = when + ": \"" + sentence + "\" said \"" + said + "\" after " + String.format(Locale.ROOT, "%.1f", took) + " s (turn " + String.format(Locale.ROOT, "%.1f", turn) + " s), did \"" + s.lastResult + "\"" + (ended ? "" : " (still running)");
        report((ok ? "PASS " : "FAIL ") + line);
        if (!ok) failures.add(line + "; wanted: " + mustSay + " within " + maxSeconds + " s");
        SystemClock.sleep(200);
    }

    private void done() { assertTrue(failures.size() + " sentence(s) failed:\n" + String.join("\n", failures), failures.isEmpty()); }

    private static void goodWeb() {
        FakeWeb.all(FakeWeb.Site.unreachable());
        FakeWeb.site("geocoding-api.open-meteo.com", FakeWeb.Site.ok(PLACE));
        FakeWeb.site("api.open-meteo.com", FakeWeb.Site.ok(SKY));
        FakeWeb.site("air-quality-api.open-meteo.com", FakeWeb.Site.ok(AIR));
        FakeWeb.site("news.google.com", FakeWeb.Site.ok(NEWS));
        FakeWeb.site("api.frankfurter.dev", FakeWeb.Site.ok(RATE));
        FakeWeb.site("api.coingecko.com", FakeWeb.Site.ok(COIN));
        FakeWeb.site("api.dictionaryapi.dev", FakeWeb.Site.ok(WORD));
        FakeWeb.site("en.wikipedia.org", FakeWeb.Site.ok(WIKI));
    }

    private static void noKey() { GeminiClient.removeKeyInSetup(ctx); }

    private static void key(AiProvider p, String key) {
        GeminiClient.removeKeyInSetup(ctx);
        AiProvider.choose(ctx, p, key);
        GeminiClient.saveKeyInSetup(ctx, key);
        AiProvider.forget();
        report("AI service now: " + AiProvider.currentProvider(ctx));
    }

    private static String gemini(String text) {
        return "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":" + org.json.JSONObject.quote(text) + "}]}}]}";
    }

    /** Different cities, because a city's place is remembered for the app's run. */
    private static final String[] CITIES = {"guntur", "nellore", "warangal", "kurnool", "tirupati", "vijayawada", "nizamabad"};

    private void lookups(String when, int city, int seconds, String bad) {
        hear(when, "what's the weather in " + CITIES[city], seconds, bad);
        hear(when, "when is sunset in " + CITIES[city], seconds, bad);
        hear(when, "read me the news", seconds, bad);
        hear(when, "what is the bitcoin price", seconds, bad);
        hear(when, "convert 100 dollars to rupees", seconds, bad);
        hear(when, "what is the meaning of brave", seconds, bad);
        hear(when, "wikipedia virat kohli", seconds, bad);
        hear(when, "give me my briefing", seconds, bad);
    }

    // ---------- free lookups, no AI key ----------

    @Test public void a_lookupsWithGoodInternet() {
        noKey(); goodWeb();
        hear("good web", "what's the weather", 10, "27 degrees");
        hear("good web", "will it rain tomorrow", 10, "40 percent");
        hear("good web", "when is sunset", 10, "5:48 pm");
        hear("good web", "what's the air quality", 10, "aqi 168");
        hear("good web", "read me the news", 10, "rain in the city");
        hear("good web", "what is the bitcoin price", 10, "85,40,000");
        hear("good web", "convert 100 dollars to rupees", 10, "8,512");
        hear("good web", "what is the meaning of brave", 10, "ready to face danger");
        hear("good web", WHO, 10, "indian composer");
        hear("good web, the phone's own fact", "who is virat kohli", 4, "batsmen");
        hear("good web, the phone's own fact", "opposite of hot", 4, "cold");
        done();
    }

    /** "Search …" and "google …" are answered aloud: no page opens, and neither the search nor the source is spoken of. Then the plan of the day, with the weather. */
    @Test public void a_searchesAreSaid() {
        noKey(); goodWeb();
        FakeWeb.site("news.google.com", FakeWeb.Site.ok(THIRD_T20));
        String app = WhatsAppSender.foregroundApp();
        hear("said, no page", "search who won the match yesterday", 10, "^india win the third t20 by six wickets\\.$");
        hear("said, no page", "check on google who won the match yesterday", 10, "^india win the third t20 by six wickets\\.$");
        hear("said, no page", "google weather in hyderabad", 10, "27 degrees");
        hear("said, no page", "search what is the capital of japan", 5, "tokyo");
        FakeWeb.site("news.google.com", FakeWeb.Site.ok("<rss><channel></channel></rss>"));
        hear("said that there is none", "search for gold rate in zzyzx", 12, "couldn't find that");
        key(AiProvider.GROQ, "gsk_not-a-real-key");
        FakeWeb.site("news.google.com", FakeWeb.Site.ok(THIRD_T20));
        FakeWeb.answer("api.groq.com", sent -> groq(sent, sent.contains("name no website, newspaper or source") && sent.contains("India win the third T20") ? "India won it by six wickets, Boss." : "nothing was looked up"));
        hear("said by the AI, no page", "google who won the match last night", 12, "^india won it by six wickets, boss");
        noKey();
        hear("the whole day", "what's my plan for today", 12, "(?:calendar|nothing is planned|you have).*27 degrees");
        hear("the whole day", "what's my plan for tomorrow", 12, "(?:calendar|nothing is planned|you have).*40 percent");
        SystemClock.sleep(1500);
        String now = WhatsAppSender.foregroundApp();
        if (!String.valueOf(app).equals(String.valueOf(now))) failures.add("something opened: " + app + " was in front, now " + now);
        String top = shell("dumpsys activity activities");
        if (top.contains("google.com/search")) failures.add("a Google page was opened");
        done();
    }

    private static final String TROUBLE = "internet|isn't answering|too slow|couldn't get|couldn't reach|can't reach";

    @Test public void b_lookupsConnectedButNoInternet() {
        noKey(); FakeWeb.all(FakeWeb.Site.unreachable());
        lookups("no web behind the wifi", 0, 8, TROUBLE);
        done();
    }

    @Test public void c_lookupsServerError() {
        noKey(); FakeWeb.all(FakeWeb.Site.code(503, "busy"));
        lookups("server error", 1, 10, TROUBLE);
        hear("server error", WHO, 10, "google");
        done();
    }

    @Test public void d_lookupsHang() {
        noKey(); FakeWeb.all(FakeWeb.Site.hangs());
        lookups("no reply", 2, 22, TROUBLE);
        hear("no reply", WHO, 22, "google");
        done();
    }

    @Test public void e_lookupsVerySlow() {
        noKey(); FakeWeb.all(FakeWeb.Site.drips(PLACE + PLACE + NEWS + NEWS + NEWS));
        lookups("very slow", 3, 22, TROUBLE);
        hear("very slow", WHO, 22, "google");
        done();
    }

    @Test public void f_offline() {
        shell("svc wifi disable");
        shell("svc data disable");
        long end = SystemClock.elapsedRealtime() + 15000;
        while (GeminiClient.online(ctx) && SystemClock.elapsedRealtime() < end) SystemClock.sleep(250);
        report("online after switching wifi and data off: " + GeminiClient.online(ctx));
        try {
            noKey(); FakeWeb.all(FakeWeb.Site.unreachable());
            lookups("offline", 4, 4, "internet|battery is"); // the briefing just leaves the weather out
            hear("offline, no key", WHO, 4, "internet");
            hear("offline, no key", ASKED, 4, "internet");
            hear("offline, no key", "how tall is mount everest", 4, "8,849");
            hear("offline, no key", "india capital enti", 4, "new delhi");
            hear("offline, no key", "who is the prime minister of india", 4, "as of december 2026");
            hear("offline, no key", "how do i add an ai key", 4, "paste all my ai keys");
            hear("offline, no key", "translate hello to hindi", 4, "internet");
            hear("offline, no key", "what time is it", 4, "am|pm");
            key(AiProvider.GEMINI, GEMINI_KEY);
            hear("offline, key", ASKED, 4, "internet");
            hear("offline, key", "how tall is mount everest", 4, "8,849");
            hear("offline, key", LIVE, 4, "internet");
            hear("offline, key", "who won the match today", 4, "internet");
            hear("offline, key", "set a timer for 1 minute", 6, "1 minute");
        } finally {
            shell("svc wifi enable");
            shell("svc data enable");
            end = SystemClock.elapsedRealtime() + 30000;
            while (!GeminiClient.online(ctx) && SystemClock.elapsedRealtime() < end) SystemClock.sleep(250);
        }
        report("online again: " + GeminiClient.online(ctx));
        done();
    }

    // ---------- questions for the AI ----------

    /** Needs fresh facts: Jarvis searches the web beside the brain. */
    private static final String LIVE = "is the petrol price going up this week";

    private void ai(String when, FakeWeb.Site s, int seconds, String mustSay) {
        FakeWeb.all(s);
        GeminiClient.saveKey(ctx, GEMINI_KEY + "-" + when.replace(' ', '-')); // a new key: limits learned in the last case are forgotten
        hear(when, ASKED, seconds, mustSay);
        hear(when, LIVE, seconds + 21, mustSay);
    }

    @Test public void g_geminiAnswersAndFails() {
        key(AiProvider.GEMINI, GEMINI_KEY);
        String brain = "{\"actions\":[],\"live\":false,\"question\":\"\",\"answer\":\"It is 553 metres tall, Boss.\",\"confidence\":0.9}";
        FakeWeb.all(FakeWeb.Site.ok(gemini(brain)));
        FakeWeb.site(GEMINI, FakeWeb.Site.ok(gemini(brain)));
        hear("good AI", ASKED, 15, "553");
        ai("refused key 400", FakeWeb.Site.code(400, "{\"error\":{\"code\":400,\"message\":\"API key not valid. Please pass a valid API key.\",\"status\":\"INVALID_ARGUMENT\",\"details\":[{\"reason\":\"API_KEY_INVALID\"}]}}"), 8, "key isn't working");
        ai("refused key 401", FakeWeb.Site.code(401, "{\"error\":{\"code\":401,\"message\":\"Request had invalid authentication credentials.\",\"status\":\"UNAUTHENTICATED\"}}"), 8, "key isn't working");
        ai("free limit full", FakeWeb.Site.code(429, "{\"error\":{\"code\":429,\"message\":\"quota\",\"details\":[{\"retryDelay\":\"40s\"}]}}"), 10, "free limit is full");
        ai("day limit full", FakeWeb.Site.code(429, "{\"error\":{\"code\":429,\"message\":\"GenerateRequestsPerDayPerProjectPerModel\"}}"), 10, "limit for today");
        ai("busy", FakeWeb.Site.code(503, "{\"error\":{\"code\":503,\"message\":\"overloaded\"}}"), 26, "couldn't reach gemini|busy");
        ai("no web behind the wifi", FakeWeb.Site.unreachable(), 26, "internet");
        ai("no reply", FakeWeb.Site.hangs(), 32, "too slow");
        ai("very slow", FakeWeb.Site.drips(gemini(brain)), 47, "too slow");
        ai("not JSON", FakeWeb.Site.ok("<html>login</html>"), 26, "no answer");
        done();
    }

    /** Google refuses the web search on a free key (429) but answers without it: the headlines help, and the key still works after. */
    @Test public void g_freeKeyWithoutWebSearch() {
        key(AiProvider.GEMINI, GEMINI_KEY + "-free");
        FakeWeb.all(FakeWeb.Site.unreachable());
        FakeWeb.site("news.google.com", FakeWeb.Site.ok(NEWS));
        FakeWeb.answer(GEMINI, sent -> sent.contains("google_search") ? FakeWeb.Site.code(429, "{\"error\":{\"code\":429,\"message\":\"You exceeded your current quota\",\"status\":\"RESOURCE_EXHAUSTED\"}}")
                : sent.contains("Rain in the city") ? FakeWeb.Site.ok(gemini("The news says there is rain in the city, Boss."))
                : sent.contains(LIVE) && !sent.contains(ASKED) ? FakeWeb.Site.ok(gemini("{\"actions\":[],\"live\":true,\"question\":\"\",\"answer\":\"\",\"confidence\":0.9}"))
                : FakeWeb.Site.ok(gemini("{\"actions\":[],\"live\":false,\"question\":\"\",\"answer\":\"It is 553 metres tall, Boss.\",\"confidence\":0.9}")));
        hear("free key", LIVE, 8, "rain in the city");
        hear("free key, again", LIVE, 8, "rain in the city");
        hear("free key, after a live question", ASKED, 15, "553");
        done();
    }

    private static final String THIRD_T20 = "<rss><channel><title>x</title><item><title>India win the third T20 by six wickets - Arab News</title></item></channel></rss>";

    /** What Groq answers, in the form the request asks for. */
    private static FakeWeb.Site groq(String sent, String text) {
        String words = org.json.JSONObject.quote(text);
        return FakeWeb.Site.ok(sent.contains("\"stream\":true") ? "data: {\"choices\":[{\"delta\":{\"content\":" + words + "}}]}\n\ndata: [DONE]\n\n" : "{\"choices\":[{\"message\":{\"content\":" + words + "}}]}");
    }

    /**
     * A free Groq key, which has no web search: what the phone knows is said without asking, the news goes along with a
     * question about today, a follow-up goes with the talk, and with the limit used up the news itself is the answer.
     */
    @Test public void g_groqKnowsWhatHappenedToday() {
        key(AiProvider.GROQ, "gsk_not-a-real-key");
        FakeWeb.all(FakeWeb.Site.unreachable());
        FakeWeb.answer("api.groq.com", sent -> FakeWeb.Site.code(500, "not to be asked"));
        hear("Groq, own fact", "what is the capital of japan", 4, "tokyo");
        hear("Groq, about itself", "do you work without internet", 4, "facts i carry");
        if (FakeWeb.asked.contains("api.groq.com/openai/v1/chat/completions")) failures.add("the AI was asked for what the phone knows");
        FakeWeb.site("news.google.com", FakeWeb.Site.ok(THIRD_T20));
        FakeWeb.site("en.wikipedia.org", FakeWeb.Site.ok("{\"query\":{\"pages\":[{\"title\":\"Allu Arjun\",\"index\":1,\"description\":\"Indian actor\",\"extract\":\"Allu Arjun is an Indian actor who works in Telugu cinema.\"}]}}"));
        FakeWeb.answer("api.groq.com", sent -> groq(sent, sent.contains("who works in Telugu cinema") ? "He acts in Telugu films, Boss." : "nothing was looked up"));
        hear("Groq, a person", "who is allu arjun", 10, "acts in telugu films");
        FakeWeb.answer("api.groq.com", sent -> groq(sent, sent.contains("and what about the second one") ? sent.contains("They won it by six wickets") ? "They won that too, Boss." : "Which one, Boss?"
                : sent.contains("India win the third T20") ? "They won it by six wickets, Boss." : "SEARCH: india third t20"));
        hear("Groq, today", "who won the match yesterday", 10, "by six wickets, boss");
        hear("Groq, a follow-up", "and what about the second one", 10, "won that too");
        FakeWeb.answer("api.groq.com", sent -> FakeWeb.Site.code(429, "{\"error\":{\"message\":\"Rate limit reached for model in organization on tokens per minute (TPM). Please try again in 40s.\",\"code\":\"rate_limit_exceeded\"}}"));
        hear("Groq, limit used up", "who won the match last night", 12, "^india win the third t20 by six wickets");
        // Google's news turns searches away when too many ask from one address: the day's headlines stand in, and only what fits.
        FakeWeb.site("news.google.com/rss/search", FakeWeb.Site.code(429, "<html>Sorry</html>"));
        FakeWeb.site("news.google.com/rss/headlines/section/topic/BUSINESS", FakeWeb.Site.ok("<rss><channel><item><title>Onion price falls in Hyderabad - Mint</title></item><item><title>Gold prices today: 24K at 12,710 rupees a gram - Mint</title></item></channel></rss>"));
        hear("Groq, news search turned away", "gold rate today", 12, "^gold prices today: 24k at 12,710 rupees");
        done();
    }

    @Test public void h_otherServicesFail() {
        key(AiProvider.OPENAI, "sk-proj-test-not-real");
        FakeWeb.all(FakeWeb.Site.code(401, "{\"error\":{\"message\":\"Incorrect API key provided\",\"code\":\"invalid_api_key\"}}"));
        hear("ChatGPT refused key", ASKED, 8, "chatgpt key isn't working|openai key isn't working");
        FakeWeb.all(FakeWeb.Site.code(429, "{\"error\":{\"message\":\"You exceeded your current quota\",\"code\":\"insufficient_quota\"}}"));
        hear("ChatGPT no credit", ASKED, 8, "out of credit");
        FakeWeb.all(FakeWeb.Site.unreachable());
        hear("ChatGPT no web", ASKED, 26, "internet");
        FakeWeb.all(FakeWeb.Site.hangs());
        hear("ChatGPT no reply", ASKED, 32, "too slow");
        key(AiProvider.CLAUDE, "sk-ant-test-not-real");
        FakeWeb.all(FakeWeb.Site.code(401, "{\"type\":\"error\",\"error\":{\"type\":\"authentication_error\",\"message\":\"invalid x-api-key\"}}"));
        hear("Claude refused key", ASKED, 8, "claude key isn't working");
        FakeWeb.all(FakeWeb.Site.unreachable());
        hear("Claude no web", ASKED, 26, "internet");
        FakeWeb.all(FakeWeb.Site.hangs());
        hear("Claude no reply", ASKED, 32, "too slow");
        done();
    }

    // ---------- Jarvis control ----------

    private static final String[] IN_APPS = {"scroll down", "go back", "tap login", "read the screen", "type hello", "take a screenshot", "show numbers",
            "like this video", "skip this ad", "what's on my screen", "open notifications", "zoom in", "copy the phone number", "select all",
            "turn off wifi", "close this app", "agent, open settings and find the android version", "search for shoes in this app",
            "summarize this page", "press enter", "swipe left", "lock the phone", "split screen", "call the number on the screen", "click the first result"};

    @Test public void i_controlOff() {
        control(false);
        noKey(); goodWeb();
        for (String c : IN_APPS) hear("control off", c, 12, "jarvis control");
        // Reading notifications needs notification access, not Jarvis control. The test script gives that access, and then makes Android give up
        // on the connection (lose_notifications). Jarvis must get it back when it is asked, as it says.
        boolean access = JarvisNotifications.isOn(ctx);
        if (access && !JarvisNotifications.connected()) {
            hear("notifications dropped", "read my last whatsapp message", 12, "reconnecting to your notifications");
            long end = SystemClock.elapsedRealtime() + 20000;
            while (!JarvisNotifications.connected() && SystemClock.elapsedRealtime() < end) SystemClock.sleep(250);
        } else if (access) report("SKIP notifications dropped: Android kept them connected");
        hear("control off", "read my last whatsapp message", 12, access ? "no new notifications" : "notification reading");
        done();
    }

    @Test public void j_controlOnAiFails() {
        control(true);
        Assume.assumeTrue("Jarvis control didn't start on this phone", WhatsAppSender.running());
        noKey(); FakeWeb.all(FakeWeb.Site.unreachable());
        String job = "agent, book a table for two near the station";
        hear("agent, no key", job, 8, "ai key");
        key(AiProvider.GEMINI, GEMINI_KEY);
        FakeWeb.all(FakeWeb.Site.code(400, "{\"error\":{\"message\":\"API key not valid.\",\"details\":[{\"reason\":\"API_KEY_INVALID\"}]}}"));
        hear("agent, refused key", job, 20, "key isn't working");
        hear("look, refused key", "what am i looking at", 20, "key isn't working");
        FakeWeb.all(FakeWeb.Site.unreachable());
        hear("agent, no web", job, 60, "internet");
        hear("look, no web", "what am i looking at", 45, "internet");
        FakeWeb.all(FakeWeb.Site.hangs());
        hear("agent, no reply", job, 75, "too slow");
        hear("look, no reply", "what am i looking at", 50, "too slow");
        done();
    }
}
