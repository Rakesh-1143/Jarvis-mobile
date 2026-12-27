package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.UiAutomation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.SystemClock;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/**
 * The live words over a real app (Settings): each moment of a conversation as the voice pipeline reports it, with a picture
 * of the screen (files/look). Jarvis's own screenshots must not have them.
 */
@RunWith(AndroidJUnit4.class)
public class LiveCaptionOnPhoneTest {
    private static final Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();

    private static UiAutomation ua() {
        return InstrumentationRegistry.getInstrumentation().getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
    }

    private static void shell(String cmd) {
        try (android.os.ParcelFileDescriptor out = ua().executeShellCommand(cmd);
             java.io.InputStream in = new android.os.ParcelFileDescriptor.AutoCloseInputStream(out)) {
            byte[] buf = new byte[4096];
            while (in.read(buf) >= 0) { /* wait for the command to end */ }
        } catch (java.io.IOException e) { ErrorLog.ignored("LiveCaptionOnPhoneTest.shell", e); }
    }

    private static boolean until(BooleanSupplier ok, long ms) {
        long end = SystemClock.elapsedRealtime() + ms;
        while (!ok.getAsBoolean()) { if (SystemClock.elapsedRealtime() > end) return false; SystemClock.sleep(50); }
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
        WakeWordService.prefs(ctx).edit().putBoolean(WakeWordService.KEY_ENABLED, true)
                .putLong(WakeWordService.KEY_PAUSED_UNTIL, System.currentTimeMillis() + 3600_000L).commit(); // the microphone stays off
        WakeWordService.start(ctx, null);
        until(() -> WakeWordService.running() != null && WakeWordService.running, 15_000);
        ctx.startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        SystemClock.sleep(3000);
    }

    @AfterClass public static void stopJarvis() {
        WakeWordService.setEnabled(ctx, false);
        shell("input keyevent KEYCODE_HOME");
    }

    private static Bitmap picture(String name) throws java.io.IOException {
        SystemClock.sleep(300);
        Bitmap b = ua().takeScreenshot();
        File dir = new File(ctx.getFilesDir(), "look");
        dir.mkdirs();
        try (FileOutputStream o = new FileOutputStream(new File(dir, "caption-" + name + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
        return b.copy(Bitmap.Config.ARGB_8888, false);
    }

    /** How much of the strip where the live words stand is as dark as their background: 0 to 1. */
    private static float dark(Bitmap b) {
        float dp = b.getHeight() / (ctx.getResources().getDisplayMetrics().heightPixels / ctx.getResources().getDisplayMetrics().density);
        int y0 = (int) (b.getHeight() - 175 * dp), y1 = (int) (b.getHeight() - 116 * dp), n = 0, dark = 0;
        for (int y = y0; y < y1; y += 3) for (int x = b.getWidth() * 2 / 5; x < b.getWidth() * 3 / 5; x += 3) {
            int c = b.getPixel(x, y);
            n++;
            if (Color.red(c) < 40 && Color.green(c) < 45 && Color.blue(c) < 60) dark++;
        }
        return (float) dark / n;
    }

    private static boolean shows(String words, long ms) { return until(() -> words.equals(LiveCaption.showing()), ms); }

    @Test public void theConversationShowsOverAnyApp() throws Exception {
        assertTrue("Jarvis control didn't start", WhatsAppSender.running());
        assertNotNull("the Jarvis service didn't start", WakeWordService.running());
        shell("cmd uimode night no"); // a light page under the dark pill, for the pixel check
        SystemClock.sleep(1500);
        assertTrue("the page under it is light", dark(picture("before")) < 0.2f);

        main(() -> VoiceBus.state("Listening"));
        assertTrue("listening", shows("Listening…", 2000));
        picture("listening");

        main(() -> VoiceBus.partial("hey jarvis send a message to"));
        assertTrue("the first words", shows("Send a message to", 1000));
        main(() -> VoiceBus.partial("hey jarvis send a message to amma that i will be late by 20 minutes because of the rain"));
        assertTrue("all the words", shows("Send a message to amma that i will be late by 20 minutes because of the rain", 1000));
        assertTrue("the pill is drawn", dark(picture("words")) > 0.4f);

        main(() -> { VoiceBus.heard("send a message to amma"); VoiceBus.state("Thinking"); });
        assertTrue("thinking", shows("Send a message to amma\nThinking…", 2000));
        picture("thinking");

        main(() -> VoiceBus.saying("Message to Amma: I will be late by 20 minutes. Shall I send it, Boss?", 16));
        assertTrue("what Jarvis says", shows("Message to Amma: I will be late by 20 minutes. Shall I send it, Boss?", 1000));
        assertTrue("the pill is drawn", dark(picture("answer")) > 0.4f);

        // Jarvis's own screenshot, for the AI or to send to somebody, has the app only.
        CountDownLatch made = new CountDownLatch(1);
        byte[][] jpeg = new byte[1][];
        main(() -> ScreenGestures.screenshotFull(b -> { jpeg[0] = b; made.countDown(); }));
        assertTrue("a screenshot", made.await(10, TimeUnit.SECONDS));
        assertNotNull("a screenshot of Settings", jpeg[0]);
        assertTrue("without the words", dark(BitmapFactory.decodeByteArray(jpeg[0], 0, jpeg[0].length)) < 0.2f);

        SystemClock.sleep(1500);
        main(() -> VoiceBus.saying("Sent, Boss.", -1));
        assertTrue("shown again after the screenshot", shows("Sent, Boss.", 2000));
        main(() -> VoiceBus.state("Waiting"));
        assertTrue("gone soon after the turn", until(() -> LiveCaption.showing() == null, 4000));

        LiveCaption.setOn(ctx, false);
        try {
            main(() -> VoiceBus.state("Listening"));
            SystemClock.sleep(800);
            assertNull("switched off", LiveCaption.showing());
        } finally { LiveCaption.setOn(ctx, true); }
        main(() -> VoiceBus.state("Waiting"));
        assertEquals("nothing is left on the screen", null, LiveCaption.showing());
    }

    /** Jarvis's own page has the conversation in its chat, so the words aren't laid over it as well. */
    @Test public void jarvisOwnPageShowsItInTheChat() {
        List<String> sent = new CopyOnWriteArrayList<>();
        PageVoice[] page = new PageVoice[1];
        main(() -> { page[0] = new PageVoice(ctx, sent::add); page[0].shown(); VoiceBus.partial("turn on the"); });
        try {
            assertTrue("a page that can't show them", shows("Turn on the", 2000));
            assertTrue("it knows that live mode is off: " + sent, sent.get(0).contains("\"state\":\"Waiting\"") && sent.get(0).contains("\"talk\":false"));
            SystemClock.sleep(200);
            sent.clear();
            main(() -> {
                page[0].able(true);
                for (String words : new String[]{"turn on", "turn on the", "turn on the torch"}) VoiceBus.partial(words);
                VoiceBus.heard("turn on the torch");
                VoiceBus.state("Thinking");
                for (int to = 1; to < 10; to++) VoiceBus.saying("The torch is on, Boss.", to);
            });
            assertTrue("the answer: " + sent, until(() -> sent.size() >= 4 && sent.get(sent.size() - 1).contains("\"to\":9"), 2000));
            StringBuilder types = new StringBuilder();
            for (String s : sent) types.append(s.replaceAll(".*\"type\":\"(\\w+)\".*", "$1 "));
            assertEquals("in order, and not one by one", "words heard state saying ", types.toString());
            assertNull("not twice", LiveCaption.showing());
        } finally { main(() -> page[0].hidden()); }
        sent.clear();
        main(() -> VoiceBus.saying("Your battery is low, Boss.", -1));
        assertTrue("another app is on the screen", shows("Your battery is low, Boss.", 2000));
        assertTrue("nothing goes to a page that isn't on the screen: " + sent, sent.isEmpty());
        main(() -> VoiceBus.state("Waiting"));
        until(() -> LiveCaption.showing() == null, 4000);
    }
}
