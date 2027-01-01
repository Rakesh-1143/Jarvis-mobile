package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.UiAutomation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * The live translator's screen on Android itself: it takes the microphone, says so when Google can't be reached (here an
 * address where nobody answers), shows both people the same talk, each in their own language and the right way up for
 * them, and gives the microphone back when it closes. A picture is kept in files/look.
 */
@RunWith(AndroidJUnit4.class)
public class InterpreterOnPhoneTest {
    private static final Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private static final String KEY = "AIza" + "SyMadeUpForThePhoneTest000000000000", TELUGU = "\u0C38\u0C4D\u0C1F\u0C47\u0C37\u0C28\u0C4D \u0C0E\u0C15\u0C4D\u0C15\u0C21 \u0C09\u0C02\u0C26\u0C3F?";
    private static String google;

    private static boolean until(BooleanSupplier ok, long ms) {
        long end = SystemClock.elapsedRealtime() + ms;
        while (!ok.getAsBoolean()) { if (SystemClock.elapsedRealtime() > end) return false; SystemClock.sleep(50); }
        return true;
    }

    private static void main(Runnable r) { InstrumentationRegistry.getInstrumentation().runOnMainSync(r); }

    @BeforeClass public static void startJarvis() {
        google = LiveSocket.address;
        LiveSocket.address = "https://127.0.0.1:9/live";
        GeminiClient.removeKeyInSetup(ctx);
        AiProvider.choose(ctx, AiProvider.GEMINI, KEY);
        GeminiClient.saveKeyInSetup(ctx, KEY);
        AiProvider.forget();
        WakeWordService.prefs(ctx).edit().putBoolean(WakeWordService.KEY_ENABLED, true).putLong(WakeWordService.KEY_PAUSED_UNTIL, 0).commit();
        WakeWordService.start(ctx, null);
        until(() -> WakeWordService.running() != null && WakeWordService.running, 15_000);
        Interpreter.languages(ctx, "en", "te");
    }

    @AfterClass public static void stopJarvis() {
        LiveSocket.address = google;
        GeminiClient.removeKeyInSetup(ctx);
        WakeWordService.setEnabled(ctx, false);
    }

    private static List<TextView> texts(View v, List<TextView> all) {
        if (v instanceof TextView) all.add((TextView) v);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) texts(((ViewGroup) v).getChildAt(i), all);
        return all;
    }

    /** The text on the screen that begins like this, or null. */
    private static TextView text(Activity a, String begins) {
        TextView[] found = new TextView[1];
        main(() -> { for (TextView t : texts(a.getWindow().getDecorView(), new ArrayList<>())) if (t.getText().toString().startsWith(begins)) found[0] = t; });
        return found[0];
    }

    /** How far a view is turned on the screen. */
    private static float turned(View v) {
        float by = 0;
        for (Object at = v; at instanceof View; at = ((View) at).getParent()) by += ((View) at).getRotation();
        return by;
    }

    private static Activity open() { return InstrumentationRegistry.getInstrumentation().startActivitySync(new Intent(ctx, InterpreterActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }

    /** It had the microphone, and tried to reach Google. */
    private static boolean tried(Activity a) { return until(() -> text(a, "Translation stopped: no connection to Google. Tap to go on.") != null, 30_000); }

    private static void close(Activity a) {
        main(a::finish);
        assertTrue(until(() -> !Interpreter.on(), 5_000));
    }

    /** Who opens it wants to be heard, also in the hour for which they paused "Hey Jarvis". */
    @Test public void itWorksWhileJarvisIsPaused() {
        WakeWordService s = WakeWordService.running();
        assertNotNull("the Jarvis service didn't start", s);
        WakeWordService.start(ctx, WakeWordService.ACTION_PAUSE);
        assertTrue(until(() -> s.mode == WakeWordService.Mode.PAUSED, 10_000));
        try {
            Activity a = open();
            assertTrue("it has to get the microphone", tried(a));
            assertTrue("then Jarvis is paused again", until(() -> s.mode == WakeWordService.Mode.PAUSED, 30_000));
            close(a);
        } finally {
            WakeWordService.start(ctx, WakeWordService.ACTION_RESUME);
            assertTrue(until(() -> s.mode == WakeWordService.Mode.WAITING, 10_000));
        }
    }

    /** With "Hey Jarvis" off the service runs only for the translator, and Android stops it a moment after the screen closes. */
    @Test public void itWorksWithHeyJarvisOff() {
        WakeWordService.setEnabled(ctx, false);
        try {
            assertTrue(until(() -> WakeWordService.running() == null, 10_000));
            for (int i = 0; i < 2; i++) { // the second time right after the first
                Activity a = open();
                assertTrue("time " + (i + 1), tried(a));
                close(a);
            }
        } finally {
            WakeWordService.setEnabled(ctx, true);
            WakeWordService.start(ctx, null);
            assertTrue(until(() -> WakeWordService.running() != null && WakeWordService.running().mode == WakeWordService.Mode.WAITING, 15_000));
        }
    }

    @Test public void eachReadsTheTalkInTheirOwnLanguage() throws Exception {
        WakeWordService s = WakeWordService.running();
        assertNotNull("the Jarvis service didn't start", s);
        Activity a = open();
        assertTrue("it says what is wrong and how to go on", tried(a));
        assertTrue("the microphone waits for \"Hey Jarvis\" again", until(() -> s.mode == WakeWordService.Mode.WAITING, 30_000));

        main(() -> ((Interpreter.Screen) a).words("Where is the station?", TELUGU, false));
        TextView mine = text(a, "Where is the station?"), theirs = text(a, TELUGU);
        assertNotNull(mine);
        assertNotNull(theirs);
        assertEquals("the other one's words small below", "Where is the station?\n" + TELUGU, mine.getText().toString());
        assertEquals(0, turned(mine), 0.1f);
        assertEquals("the right way up for the person opposite", 180, turned(theirs), 0.1f);
        SystemClock.sleep(500);
        Bitmap screen = InstrumentationRegistry.getInstrumentation().getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).takeScreenshot();
        File dir = new File(ctx.getFilesDir(), "look");
        dir.mkdirs();
        try (FileOutputStream o = new FileOutputStream(new File(dir, "translator.png"))) { screen.compress(Bitmap.CompressFormat.PNG, 100, o); }

        close(a);
        assertEquals(WakeWordService.Mode.WAITING, s.mode);
    }
}
