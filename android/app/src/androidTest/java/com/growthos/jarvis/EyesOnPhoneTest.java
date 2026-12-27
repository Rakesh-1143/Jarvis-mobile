package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.hardware.camera2.CameraManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Base64;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Jarvis's eyes with the virtual phone's own camera (a moving test picture): how soon he sees, that what he sees is upright
 * and follows the camera, a question that an AI (made up, on a fake web) answers from that very picture, and that the camera
 * is free again when the eyes are closed. Pictures are kept in files/look.
 */
@RunWith(AndroidJUnit4.class)
public class EyesOnPhoneTest {
    private static final Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private static final String KEY = "AIza" + "SyMadeUpForThePhoneTest000000000000";
    private static final List<String> spoken = new CopyOnWriteArrayList<>(), sent = new CopyOnWriteArrayList<>();
    /** What the owner says the next time Jarvis listens. */
    private static final AtomicReference<String> next = new AtomicReference<>("");
    private static final Set<String> camerasInUse = ConcurrentHashMap.newKeySet();
    private static final CameraManager.AvailabilityCallback cameras = new CameraManager.AvailabilityCallback() {
        @Override public void onCameraAvailable(String id) { camerasInUse.remove(id); }
        @Override public void onCameraUnavailable(String id) { camerasInUse.add(id); }
    };

    private static boolean until(BooleanSupplier ok, long ms) {
        long end = SystemClock.elapsedRealtime() + ms;
        while (!ok.getAsBoolean()) { if (SystemClock.elapsedRealtime() > end) return false; SystemClock.sleep(20); }
        return true;
    }

    private static void report(String key, long value) {
        Bundle b = new Bundle();
        b.putString("jarvis-perf", key + "=" + value);
        InstrumentationRegistry.getInstrumentation().sendStatus(0, b);
    }

    @BeforeClass public static void startJarvis() {
        FakeWeb.install();
        FakeWeb.all(FakeWeb.Site.unreachable());
        FakeWeb.answer("generativelanguage.googleapis.com", body -> {
            sent.add(body);
            return FakeWeb.Site.ok("{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"It is a chessboard, Boss.\"}]}}]}");
        });
        GeminiClient.removeKeyInSetup(ctx);
        AiProvider.choose(ctx, AiProvider.GEMINI, KEY);
        GeminiClient.saveKeyInSetup(ctx, KEY);
        AiProvider.forget();
        LiveTalk.setOn(ctx, false); // no real connection to Google: one question after another
        LiveEars.setOn(ctx, false);
        TestHooks.said = spoken::add;
        TestHooks.answer = () -> Collections.singletonList(next.getAndSet(""));
        WakeWordService.prefs(ctx).edit().putBoolean(WakeWordService.KEY_ENABLED, true).putLong(WakeWordService.KEY_PAUSED_UNTIL, 0).commit();
        WakeWordService.start(ctx, null);
        until(() -> WakeWordService.running() != null && WakeWordService.running, 15_000);
        ((CameraManager) ctx.getSystemService(Context.CAMERA_SERVICE)).registerAvailabilityCallback(cameras, new Handler(Looper.getMainLooper()));
    }

    @AfterClass public static void stopJarvis() {
        ((CameraManager) ctx.getSystemService(Context.CAMERA_SERVICE)).unregisterAvailabilityCallback(cameras);
        TestHooks.said = null;
        TestHooks.answer = null;
        LiveTalk.setOn(ctx, true);
        LiveEars.setOn(ctx, true);
        GeminiClient.removeKeyInSetup(ctx);
        WakeWordService.setEnabled(ctx, false);
    }

    private static Button button(View v, String label) {
        if (v instanceof Button && label.contentEquals(((Button) v).getText())) return (Button) v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
            Button b = button(((ViewGroup) v).getChildAt(i), label);
            if (b != null) return b;
        }
        return null;
    }

    private static void tap(Activity a, String label) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Button b = button(a.getWindow().getDecorView(), label);
            assertNotNull(label, b);
            b.performClick();
        });
    }

    /** The next new picture that Jarvis sees. */
    private static byte[] look(byte[] before, String what) {
        assertTrue(what, until(() -> Eyes.look() != null && !Arrays.equals(before, Eyes.look()), 15_000));
        return Eyes.look();
    }

    /** From 0 (one flat colour) to 255. */
    private static int contrast(Bitmap b) {
        int least = 255, most = 0;
        for (int y = 0; y < b.getHeight(); y += 7) for (int x = 0; x < b.getWidth(); x += 7) {
            int c = b.getPixel(x, y), light = (Color.red(c) + Color.green(c) + Color.blue(c)) / 3;
            least = Math.min(least, light);
            most = Math.max(most, light);
        }
        return most - least;
    }

    private static File look(String name) {
        File dir = new File(ctx.getFilesDir(), "look");
        dir.mkdirs();
        return new File(dir, name);
    }

    @Test public void heSeesAnswersAndLetsTheCameraGo() throws Exception {
        assertTrue("the Jarvis service didn't start", WakeWordService.running() != null && WakeWordService.running);
        assertNull("closed: he sees nothing", Eyes.look());
        long from = SystemClock.elapsedRealtime();
        Activity eyes = InstrumentationRegistry.getInstrumentation().startActivitySync(new Intent(ctx, EyesActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        byte[] first = look(null, "no picture came from the camera");
        report("eyes_first_picture_ms", SystemClock.elapsedRealtime() - from);
        assertTrue("live mode is on while they are open", LiveMode.isOn());
        assertFalse("the camera is in use", camerasInUse.isEmpty());

        SystemClock.sleep(1500); // the camera has got used to the light
        byte[] jpeg = look(first, "the picture stands still");
        report("eyes_picture_bytes", jpeg.length);
        try (FileOutputStream o = new FileOutputStream(look("eyes-sees.jpg"))) { o.write(jpeg); }
        Bitmap b = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length);
        assertNotNull("a real picture", b);
        assertTrue(b.getWidth() + "x" + b.getHeight(), Math.max(b.getWidth(), b.getHeight()) <= EyesActivity.LONG_SIDE && Math.min(b.getWidth(), b.getHeight()) >= 240);
        assertTrue("upright, as the phone is held", b.getHeight() > b.getWidth());
        assertTrue("something is in it: " + contrast(b), contrast(b) > 60);
        Bitmap screen = InstrumentationRegistry.getInstrumentation().getUiAutomation(android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).takeScreenshot();
        try (FileOutputStream o = new FileOutputStream(look("eyes-screen.png"))) { screen.compress(Bitmap.CompressFormat.PNG, 100, o); }

        next.set("what is this");
        assertTrue("he said " + spoken, until(() -> spoken.contains("It is a chessboard, Boss."), 30_000));
        Matcher data = Pattern.compile("\"data\":\"([A-Za-z0-9+/=\\\\]{1000,})\"").matcher(String.join("\n", sent));
        assertTrue("the AI got a picture", data.find());
        byte[] got = Base64.decode(data.group(1).replace("\\", ""), Base64.DEFAULT);
        Bitmap seen = BitmapFactory.decodeByteArray(got, 0, got.length);
        assertNotNull(seen);
        assertEquals("the one from the camera", b.getWidth() + "x" + b.getHeight(), seen.getWidth() + "x" + seen.getHeight());

        tap(eyes, "Light"); // with or without a light: nothing breaks
        look(Eyes.look(), "no picture after the light");
        String[] torch = new String[2];
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Button light = button(eyes.getWindow().getDecorView(), "Light off");
            if (light == null || !light.isEnabled()) return; // this virtual camera has no light
            torch[0] = PhoneActions.torch(ctx, false);
            torch[1] = light.getText().toString();
        });
        if (torch[0] != null) assertEquals("\"turn off the torch\" is the camera's light now", "Torch off, Boss. Light", torch[0] + " " + torch[1]);
        if (button(eyes.getWindow().getDecorView(), "Turn camera").isEnabled()) {
            tap(eyes, "Turn camera");
            SystemClock.sleep(3500); // older pictures don't count any more
            look(null, "no picture from the other camera");
        }

        next.set("close your eyes");
        assertTrue("still open; he said " + spoken, until(() -> !Eyes.open(), 15_000));
        assertNull(Eyes.look());
        assertTrue("the camera is free again", until(camerasInUse::isEmpty, 10_000));
        assertTrue("live mode began with them and ends with them", until(() -> !LiveMode.isOn(), 5_000));
        assertTrue(spoken.toString(), until(() -> spoken.contains("Okay Boss, my eyes are closed."), 10_000));
    }
}
