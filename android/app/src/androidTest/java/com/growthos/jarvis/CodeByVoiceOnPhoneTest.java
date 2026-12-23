package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.UiAutomation;
import android.content.Context;
import android.os.Bundle;
import android.os.SystemClock;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.json.JSONObject;
import org.junit.AfterClass;
import org.junit.Assume;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * Code written and changed by talking, inside the real Jarvis service with its code screen. The AI is {@link FakeWeb}: no
 * request leaves the phone and the keys are made up.
 */
@RunWith(AndroidJUnit4.class)
public class CodeByVoiceOnPhoneTest {
    private static final Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private static final List<String> spoken = Collections.synchronizedList(new ArrayList<>());
    private static final List<String> sent = Collections.synchronizedList(new ArrayList<>());

    private static final String GEMINI = "generativelanguage.googleapis.com", OPENAI = "api.openai.com", CLAUDE = "api.anthropic.com";
    private static final String ASK = "write a python program that counts to three";
    private static final String CODE = "def go():\n    for i in range(3):\n        print(i + 1)\n\ngo()", TEN = CODE.replace("3", "10");
    private static final String BAD_KEY = "{\"error\":{\"code\":400,\"message\":\"API key not valid.\",\"details\":[{\"reason\":\"API_KEY_INVALID\"}]}}";

    private static UiAutomation ua() {
        return InstrumentationRegistry.getInstrumentation().getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
    }

    private static void shell(String cmd) {
        try (android.os.ParcelFileDescriptor out = ua().executeShellCommand(cmd);
             java.io.InputStream in = new android.os.ParcelFileDescriptor.AutoCloseInputStream(out)) {
            byte[] buf = new byte[4096];
            while (in.read(buf) >= 0) SystemClock.sleep(1);
        } catch (java.io.IOException e) { ErrorLog.ignored("CodeByVoiceOnPhoneTest.shell", e); }
    }

    private interface Until { boolean ok(); }

    private static boolean wait(long ms, Until u) {
        long end = SystemClock.elapsedRealtime() + ms;
        while (!u.ok()) { if (SystemClock.elapsedRealtime() > end) return false; SystemClock.sleep(100); }
        return true;
    }

    private static void main(Runnable r) { InstrumentationRegistry.getInstrumentation().runOnMainSync(r); }

    @BeforeClass public static void startJarvis() {
        FakeWeb.install();
        shell("settings put secure enabled_accessibility_services " + ctx.getPackageName() + "/" + WhatsAppSender.class.getName()); // may open screens from the background
        shell("settings put secure accessibility_enabled 1");
        wait(15000, WhatsAppSender::running);
        WakeWordService.prefs(ctx).edit().putBoolean(WakeWordService.KEY_ENABLED, true)
                .putLong(WakeWordService.KEY_PAUSED_UNTIL, System.currentTimeMillis() + 3600_000L).commit();
        WakeWordService.start(ctx, null);
        wait(15000, () -> WakeWordService.running() != null && WakeWordService.running);
        TestHooks.said = spoken::add;
        TestHooks.answer = () -> Collections.singletonList("no");
    }

    @AfterClass public static void stopJarvis() {
        TestHooks.said = null;
        TestHooks.answer = null;
        main(CodeActivity::close);
        GeminiClient.removeKeyInSetup(ctx);
        WakeWordService.setEnabled(ctx, false);
        shell("input keyevent KEYCODE_HOME");
    }

    @Before public void emptyDesk() {
        Assume.assumeTrue("the Jarvis service didn't start on this phone", WakeWordService.running() != null && WakeWordService.running);
        main(() -> { CodeDesk d = CodeDesk.get(ctx); d.now = null; d.before.clear(); d.turns.clear(); CodeActivity.close(); });
        wait(5000, () -> !CodeActivity.showing());
    }

    private static void start(String sentence) {
        WakeWordService s = WakeWordService.running();
        spoken.clear();
        main(() -> {
            s.mode = WakeWordService.Mode.RESPONDING;
            s.sessionListen = false; s.softWake = false;
            s.lastAction = null;
            s.pending.clear();
            s.turn++;
            s.main.removeCallbacks(s.watchdog);
            s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS);
            s.talk.handleCommand(Collections.singletonList(sentence));
        });
    }

    /** Says the sentence the way the microphone hands it over, and checks what Jarvis said by the end of the turn. */
    private static void hear(String sentence, String mustSay) {
        start(sentence);
        long began = SystemClock.elapsedRealtime();
        Function<String, Boolean> fits = all -> all.toLowerCase(Locale.ROOT).matches("(?s).*(?:" + mustSay + ").*");
        boolean ok = wait(60000, () -> fits.apply(String.join(" | ", new ArrayList<>(spoken))));
        String said = String.join(" | ", new ArrayList<>(spoken));
        String line = (ok ? "PASS " : "FAIL ") + "\"" + sentence + "\" said \"" + said + "\" after " + (SystemClock.elapsedRealtime() - began) + " ms";
        android.util.Log.i("jarvis-e2e", line);
        Bundle b = new Bundle();
        b.putString("jarvis-e2e", line);
        InstrumentationRegistry.getInstrumentation().sendStatus(0, b);
        assertTrue(line + "; wanted " + mustSay, ok);
        main(() -> { WakeWordService s = WakeWordService.running(); s.speech.stopTalking(); s.turn++; s.session.end(); });
    }

    private static void key(AiProvider p, String key) {
        GeminiClient.removeKeyInSetup(ctx);
        AiProvider.choose(ctx, p, key);
        GeminiClient.saveKeyInSetup(ctx, key);
        AiProvider.forget();
        assertEquals(p, AiProvider.currentProvider(ctx));
    }

    private static void ai(String host, Function<String, String> reply) {
        FakeWeb.all(FakeWeb.Site.unreachable());
        sent.clear();
        FakeWeb.answer(host, body -> { sent.add(body); return FakeWeb.Site.ok(reply.apply(body)); });
    }

    private static String whole(String say, String code) { return "SAY: " + say + "\nFILE: count.py\n```python\n" + code + "\n```\n===END==="; }

    /** A streamed reply in this service's own form, a few characters at a time. */
    private static String stream(AiProvider p, String text) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < text.length(); i += 9) {
            String t = JSONObject.quote(text.substring(i, Math.min(text.length(), i + 9)));
            b.append("data: ").append(p == AiProvider.GEMINI ? "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":" + t + "}]}}]}"
                    : p == AiProvider.CLAUDE ? "{\"type\":\"content_block_delta\",\"index\":0,\"delta\":{\"type\":\"text_delta\",\"text\":" + t + "}}"
                    : "{\"choices\":[{\"delta\":{\"content\":" + t + "}}]}").append("\n\n");
        }
        return b.append(p == AiProvider.OPENAI ? "data: [DONE]\n\n" : "").toString();
    }

    private static CodeDesk.Version now() {
        final CodeDesk.Version[] v = {null};
        main(() -> v[0] = CodeDesk.get(ctx).now);
        return v[0];
    }

    private static void writeFirst() {
        key(AiProvider.GEMINI, "test-key-not-real");
        ai(GEMINI, body -> stream(AiProvider.GEMINI, whole("I wrote a small counter, Boss.", CODE)));
        hear(ASK, "i wrote a small counter");
        assertEquals(CODE, now().code);
        assertEquals("count.py", now().name);
        assertTrue("the code screen is open", wait(8000, CodeActivity::showing));
    }

    @Test public void writesThenChangesByTalking() {
        writeFirst();
        ai(GEMINI, body -> stream(AiProvider.GEMINI, whole("It counts to ten now.", TEN)));
        hear("make it count to ten", "it counts to ten now");
        assertEquals(TEN, now().code);
        String request = sent.get(sent.size() - 1); // the fake web also asks its rule once before the request is written
        assertTrue("the change goes out with the code: " + request, request.contains("range(3)") && request.contains("make it count to ten") && request.contains("I wrote a small counter"));
        hear("undo", "earlier version is back");
        assertEquals(CODE, now().code);
        hear("copy it", "copied");
        ai(GEMINI, body -> stream(AiProvider.GEMINI, "SAY: It prints one, two and three.\n===END==="));
        hear("idi em chestundi explain cheyyi", "it prints one, two and three");
        assertEquals("a question changes nothing", CODE, now().code);
        hear("save it", "saved in downloads as count");
        hear("what time is it", "am|pm");
        hear("close the code", "okay");
        assertTrue(wait(5000, () -> !CodeActivity.showing()));
        hear("show my code", "here is your code");
        assertTrue(wait(8000, CodeActivity::showing));
    }

    @Test public void aCutOffAnswerIsFinished() {
        key(AiProvider.GEMINI, "test-key-not-real");
        String all = whole("I wrote a small counter, Boss.", CODE);
        int cut = all.indexOf("range(") + 3;
        String rest = all.substring(all.lastIndexOf('\n', cut) + 1);
        ai(GEMINI, body -> stream(AiProvider.GEMINI, body.contains("Your reply was cut off") ? rest : all.substring(0, cut)));
        hear(ASK, "i wrote a small counter");
        assertEquals(CODE, now().code);
        assertTrue(now().complete);

        main(() -> CodeDesk.get(ctx).now = null);
        ai(GEMINI, body -> stream(AiProvider.GEMINI, body.contains("Your reply was cut off") ? "x = 1\ny" : all.substring(0, cut))); // never ends
        hear(ASK, "cut off before the end. say continue the code");
        assertFalse(now().complete);
        ai(GEMINI, body -> stream(AiProvider.GEMINI, "z = 3\n```\n===END==="));
        hear("continue the code", "the code is complete now");
        assertTrue(now().complete);
        assertTrue(now().code, now().code.startsWith("def go():\nx = 1\n") && now().code.endsWith("z = 3"));
    }

    @Test public void saysWhatIsWrongAndKeepsTheCode() {
        writeFirst();
        FakeWeb.all(FakeWeb.Site.code(400, BAD_KEY));
        hear("make it count to ten", "key isn't working.*your code is unchanged");
        FakeWeb.all(FakeWeb.Site.unreachable());
        hear("make it count to ten", "(?:internet|couldn't reach).*your code is unchanged");
        GeminiClient.removeKeyInSetup(ctx);
        hear("make it count to ten", "ai key.*your code is unchanged");
        hear("write a java program to add two numbers", "ai key");
        assertEquals(CODE, now().code);
    }

    @Test public void stopsWhenTold() {
        writeFirst();
        FakeWeb.all(FakeWeb.Site.slow(4000, stream(AiProvider.GEMINI, whole("Too late.", TEN))));
        start("make it count to ten");
        SystemClock.sleep(1500);
        VoiceBus.interrupt();
        SystemClock.sleep(5000);
        assertEquals(CODE, now().code);
        assertFalse(String.join(" ", new ArrayList<>(spoken)).contains("Too late"));
    }

    @Test public void worksWithTheOtherServicesToo() {
        key(AiProvider.OPENAI, "sk-proj-test-not-real");
        ai(OPENAI, body -> stream(AiProvider.OPENAI, whole("I wrote it with ChatGPT.", CODE)));
        hear(ASK, "with chatgpt");
        assertEquals(CODE, now().code);
        main(() -> CodeDesk.get(ctx).now = null);
        key(AiProvider.CLAUDE, "sk-ant-test-not-real");
        ai(CLAUDE, body -> stream(AiProvider.CLAUDE, whole("I wrote it with Claude.", CODE)));
        hear(ASK, "with claude");
        assertNotNull(now());
        assertEquals(CODE, now().code);
    }

    @Test public void theButtonsFit() {
        writeFirst();
        final List<String> tooLong = new ArrayList<>();
        main(() -> look(CodeActivity.root(), tooLong));
        assertTrue("cut-off buttons: " + tooLong, tooLong.isEmpty());
    }

    private static void look(android.view.View v, List<String> tooLong) {
        if (v instanceof android.widget.Button && ((android.widget.Button) v).getLineCount() > 1) tooLong.add(((android.widget.Button) v).getText().toString());
        if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) look(((android.view.ViewGroup) v).getChildAt(i), tooLong);
    }
}
