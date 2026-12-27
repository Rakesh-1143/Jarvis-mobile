package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.UiAutomation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.AfterClass;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;

/**
 * Live typing in the text boxes of another app (ScreenBasicsActivity): the words are in the box while they are being said,
 * "new line", "delete that" and "send it" are done and not typed, what the owner changes by hand stays, it goes with the
 * cursor to another box but never into one for a password, and a tap on its pill ends it. What Jarvis hears is made up, in
 * the way the phone's own recognizer reports it. A picture is kept in files/look.
 */
@RunWith(AndroidJUnit4.class)
public class LiveTypingOnPhoneTest {
    private static final Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();
    /** So long after one another the words of a sentence are heard. */
    private static final long WORDS_MS = 1000;
    private static final List<String> spoken = new CopyOnWriteArrayList<>();

    /** What the owner says in one go: the words heard so far, again and again, then all of them. */
    private static final class Said {
        final String all; final String[] soFar;
        Said(String all, String... soFar) { this.all = all; this.soFar = soFar; }
    }

    private static final Queue<Said> next = new ConcurrentLinkedQueue<>();
    private static volatile long heardAt;

    private static UiAutomation ua() {
        return InstrumentationRegistry.getInstrumentation().getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
    }

    private static void shell(String cmd) {
        try (android.os.ParcelFileDescriptor out = ua().executeShellCommand(cmd);
             java.io.InputStream in = new android.os.ParcelFileDescriptor.AutoCloseInputStream(out)) {
            byte[] buf = new byte[4096];
            while (in.read(buf) >= 0) { /* wait for the command to end */ }
        } catch (java.io.IOException e) { ErrorLog.ignored("LiveTypingOnPhoneTest.shell", e); }
    }

    private static boolean until(BooleanSupplier ok, long ms) {
        long end = SystemClock.elapsedRealtime() + ms;
        while (!ok.getAsBoolean()) { if (SystemClock.elapsedRealtime() > end) return false; SystemClock.sleep(20); }
        return true;
    }

    private static void main(Runnable r) { InstrumentationRegistry.getInstrumentation().runOnMainSync(r); }

    @BeforeClass public static void startJarvis() {
        if (!WhatsAppSender.running()) {
            shell("settings put secure enabled_accessibility_services null");
            SystemClock.sleep(1000);
            shell("settings put secure enabled_accessibility_services " + ctx.getPackageName() + "/" + WhatsAppSender.class.getName());
            shell("settings put secure accessibility_enabled 1");
        }
        until(WhatsAppSender::running, 20_000);
        GeminiClient.removeKeyInSetup(ctx); // no key: the words come one listen after another
        TestHooks.said = spoken::add;
        TestHooks.answer = () -> {
            Said n = next.poll();
            TestHooks.answerMs = n == null ? 500 : WORDS_MS * (n.soFar.length + 1);
            for (int i = 0; n != null && i < n.soFar.length; i++) {
                String words = n.soFar[i];
                WakeWordService.running().main.postDelayed(() -> { heardAt = SystemClock.elapsedRealtime(); VoiceBus.partial(words); }, WORDS_MS * (i + 1));
            }
            return Collections.singletonList(n == null ? "" : n.all);
        };
        WakeWordService.prefs(ctx).edit().putBoolean(WakeWordService.KEY_ENABLED, true).putLong(WakeWordService.KEY_PAUSED_UNTIL, 0).commit();
        WakeWordService.start(ctx, null);
        until(() -> WakeWordService.running() != null && WakeWordService.running, 15_000);
    }

    @AfterClass public static void stopJarvis() {
        TestHooks.said = null;
        TestHooks.answer = null;
        TestHooks.answerMs = 300;
        WakeWordService.setEnabled(ctx, false);
        shell("input keyevent KEYCODE_HOME");
    }

    @Before public void ready() {
        assertTrue("Jarvis control didn't start", WhatsAppSender.running());
        assertTrue("the Jarvis service didn't start", WakeWordService.running() != null && WakeWordService.running);
        spoken.clear();
    }

    /** No conversation goes on into the next test. */
    @After public void waiting() {
        next.clear();
        main(() -> WakeWordService.running().session.end());
        until(() -> WakeWordService.running().mode != WakeWordService.Mode.RESPONDING, 15_000);
    }

    private static void open(boolean form) {
        boxes.clear();
        String pkg = InstrumentationRegistry.getInstrumentation().getContext().getPackageName();
        ctx.startActivity(new Intent().setClassName(pkg, ScreenBasicsActivity.class.getName()).putExtra("form", form)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        assertTrue("the test screen didn't open", until(() -> box("Message") != null && "".equals(holds("Message")), 15_000));
        SystemClock.sleep(500);
    }

    private static AccessibilityNodeInfo find(AccessibilityNodeInfo n, java.util.function.Predicate<AccessibilityNodeInfo> is) {
        if (n == null || is.test(n)) return n;
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo f = find(n.getChild(i), is);
            if (f != null) return f;
        }
        return null;
    }

    private static final Map<String, AccessibilityNodeInfo> boxes = new HashMap<>();

    /** The text box with this hint, as it is on the screen now. It is searched for once: that takes long among all the rows. */
    private static AccessibilityNodeInfo box(String hint) {
        AccessibilityNodeInfo b = boxes.get(hint);
        if (b != null && b.refresh()) return b;
        b = find(ua().getRootInActiveWindow(), n -> n.isEditable() && n.getHintText() != null && hint.contentEquals(n.getHintText()));
        boxes.put(hint, b);
        return b != null && b.refresh() ? b : null;
    }

    private static String holds(String hint) {
        AccessibilityNodeInfo b = box(hint);
        return b == null ? null : b.isShowingHintText() || b.getText() == null ? "" : b.getText().toString();
    }

    private static boolean holds(String hint, String text, long ms) { return until(() -> text.equals(holds(hint)), ms); }

    private static boolean shows(String text, long ms) {
        return until(() -> find(ua().getRootInActiveWindow(), n -> n.getText() != null && text.contentEquals(n.getText())) != null, ms);
    }

    /** A finger on the box or button. */
    private static void tap(AccessibilityNodeInfo n) {
        assertNotNull(n);
        assertTrue(n.performAction(AccessibilityNodeInfo.ACTION_CLICK));
    }

    /** "Start typing", the way the microphone hands it over after "Hey Jarvis". */
    private static void startTyping() {
        WakeWordService s = WakeWordService.running();
        main(() -> {
            s.mode = WakeWordService.Mode.RESPONDING;
            s.sessionListen = false;
            s.softWake = false;
            s.pending.clear();
            s.turn++;
            s.main.removeCallbacks(s.watchdog);
            s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS);
            s.talk.handleCommand(Collections.singletonList("start typing"));
        });
    }

    private static void report(String key, long value) {
        Bundle b = new Bundle();
        b.putString("jarvis-perf", key + "=" + value);
        InstrumentationRegistry.getInstrumentation().sendStatus(0, b);
    }

    @Test public void theWordsAreInTheBoxWhileTheyAreSaid() throws Exception {
        WakeWordService.prefs(ctx).edit().remove(LiveTyping.KEY_KNOWN).commit();
        open(false);
        startTyping();
        assertTrue("he said " + spoken, until(LiveTyping::on, 10_000));
        assertEquals("[Go ahead, Boss. I type what you say. Say stop typing when you are done.]", spoken.toString());

        next.add(new Said("hello ravi how are you", "hello", "hello ravi", "hello ravi how are"));
        assertTrue("the first word: " + holds("Message"), holds("Message", "hello", 30_000));
        report("typing_shown_ms", SystemClock.elapsedRealtime() - heardAt);
        assertTrue("the next one: " + holds("Message"), holds("Message", "hello ravi", 5000));
        report("typing_shown_next_ms", SystemClock.elapsedRealtime() - heardAt);
        File dir = new File(ctx.getFilesDir(), "look");
        dir.mkdirs();
        try (FileOutputStream o = new FileOutputStream(new File(dir, "typing.png"))) { ua().takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, o); }
        assertTrue("the sentence: " + holds("Message"), holds("Message", "hello ravi how are you", 10_000));

        next.add(new Said("new line"));
        next.add(new Said("i am on the way", "i am", "i am on the"));
        assertTrue("a new line: " + holds("Message"), holds("Message", "hello ravi how are you\ni am on the way", 15_000));
        next.add(new Said("delete that"));
        assertTrue("deleted: " + holds("Message"), holds("Message", "hello ravi how are you\n", 10_000));

        Bundle own = new Bundle(); // the owner changes it by hand
        own.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "hello ravi and amma.");
        SystemClock.sleep(1200);
        assertTrue(box("Message").performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, own));
        next.add(new Said("see you at 6 pm", "see you"));
        assertTrue("after the owner's change: " + holds("Message"), holds("Message", "hello ravi and amma. see you at 6 pm", 15_000));

        spoken.clear();
        next.add(new Said("send it"));
        next.add(new Said("yes"));
        assertTrue("sent after a yes; he said " + spoken, shows("Sent: hello ravi and amma. see you at 6 pm", 30_000));
        assertTrue("he asked first: " + spoken, spoken.contains("Send \"hello ravi and amma. see you at 6 pm\", Boss?"));
        assertTrue(spoken.toString(), until(() -> spoken.contains("Sent, Boss."), 10_000));
        assertFalse("it is over", LiveTyping.on());
        assertEquals("", holds("Message"));
    }

    @Test public void itGoesWithTheCursorButNeverIntoAPasswordBox() {
        WakeWordService.prefs(ctx).edit().putBoolean(LiveTyping.KEY_KNOWN, true).commit();
        open(true);
        tap(box("City"));
        startTyping();
        assertTrue("he said " + spoken, until(LiveTyping::on, 10_000));
        next.add(new Said("hyderabad", "hyder"));
        assertTrue("where the cursor is: " + holds("City"), holds("City", "hyderabad", 30_000));
        assertEquals("he knows how it works: only a beep", "[]", spoken.toString());

        tap(box("Name"));
        SystemClock.sleep(1500);
        next.add(new Said("ravi"));
        assertTrue("the other box: " + holds("Name"), holds("Name", "ravi", 15_000));
        assertEquals("the first one stays as it is", "hyderabad", holds("City"));

        tap(box("Password"));
        SystemClock.sleep(1500);
        next.add(new Said("my secret words", "my secret"));
        assertTrue("he said " + spoken, until(() -> spoken.contains("Boss, I don't see a text box any more, so I stopped typing."), 30_000));
        assertFalse(LiveTyping.on());
        startTyping();
        assertTrue("he said " + spoken, until(() -> spoken.contains("Boss, I don't type into password or code boxes."), 10_000));
        assertFalse(LiveTyping.on());
        tap(find(ua().getRootInActiveWindow(), n -> n.getText() != null && "submit".equalsIgnoreCase(n.getText().toString())));
        assertTrue("nothing is in the password box", shows("Submitted: ravi, hyderabad", 5000));
    }

    @Test public void aTapOnThePillEndsIt() {
        WakeWordService.prefs(ctx).edit().putBoolean(LiveTyping.KEY_KNOWN, true).commit();
        open(false);
        startTyping(); // no cursor anywhere: it takes the box on the screen
        assertTrue("he said " + spoken, until(LiveTyping::on, 10_000));
        next.add(new Said("this stays here", "this stays"));
        assertTrue(holds("Message"), holds("Message", "this stays here", 30_000));
        View pill = pill();
        assertNotNull("the pill isn't on the screen", pill);
        int[] at = new int[2];
        main(() -> pill.getLocationOnScreen(at));
        shell("input tap " + (at[0] + pill.getWidth() / 2) + " " + (at[1] + pill.getHeight() / 2));
        assertTrue("still typing", until(() -> !LiveTyping.on(), 10_000));
        assertTrue("the pill is gone", until(() -> pill() == null, 5000));
        next.add(new Said("nobody types this"));
        SystemClock.sleep(3000);
        assertEquals("this stays here", holds("Message"));
    }

    private static View pill() {
        View[] found = new View[1];
        main(() -> {
            for (View v : WindowInspector.getGlobalWindowViews())
                if (v instanceof TextView && ((TextView) v).getText().toString().contains("TYPING")) found[0] = v;
        });
        return found[0];
    }
}
