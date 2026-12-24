package com.growthos.jarvis;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.view.KeyEvent;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;

/**
 * Pictures of the AI key boxes and the code screen at a normal phone size, with normal, large and the largest text, kept
 * with the run (files/look, copied out by scripts/android-phone-tests.sh). The keys are made up and nothing is sent.
 */
@RunWith(AndroidJUnit4.class)
public class ScreensLookOnPhoneTest {
    private static final Instrumentation in = InstrumentationRegistry.getInstrumentation();
    private static final Context ctx = in.getTargetContext();
    private static final String GEMINI_KEY = "AIzaMadeUpKeyForPicturesOnly00000001234", CLAUDE_KEY = "sk-ant-made-up-key-for-pictures-only-5678";

    private static UiAutomation ua() { return in.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES); }

    private static void shell(String cmd) {
        try (android.os.ParcelFileDescriptor out = ua().executeShellCommand(cmd);
             java.io.InputStream is = new android.os.ParcelFileDescriptor.AutoCloseInputStream(out)) {
            byte[] buf = new byte[4096];
            while (is.read(buf) >= 0) SystemClock.sleep(1);
        } catch (java.io.IOException e) { ErrorLog.ignored("ScreensLookOnPhoneTest.shell", e); }
    }

    private String size = "";

    private void shot(String name) throws Exception {
        in.waitForIdleSync();
        SystemClock.sleep(900);
        File dir = new File(ctx.getFilesDir(), "look");
        dir.mkdirs();
        Bitmap b = ua().takeScreenshot();
        try (FileOutputStream o = new FileOutputStream(new File(dir, name + "-" + size + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }

    private interface Open { void on(Activity a); }

    private static Activity setup(String section) {
        Intent i = new Intent(ctx, AssistantSetupActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (section != null) i.putExtra(AssistantSetupActivity.EXTRA_SECTION, section);
        Activity a = in.startActivitySync(i);
        SystemClock.sleep(1200);
        return a;
    }

    private static void close(Activity a) { in.runOnMainSync(a::finish); SystemClock.sleep(500); }

    private void box(String name, Open open) throws Exception {
        Activity a = setup("ai");
        in.runOnMainSync(() -> open.on(a));
        shot(name);
        close(a);
    }

    private static void key(AiProvider p, String key) {
        AiProvider.choose(ctx, p, key);
        GeminiClient.saveKeyInSetup(ctx, key);
        GeminiClient.rememberKeyFor(ctx, p, key);
        AiProvider.forget();
    }

    @BeforeClass public static void phoneSize() {
        shell("wm size 1080x2400");
        shell("wm density 440"); // 393 dp wide, like most phones today
        shell("settings put secure show_ime_with_hard_keyboard 1");
        SystemClock.sleep(3000);
    }

    @AfterClass public static void back() {
        GeminiClient.removeKeyInSetup(ctx);
        in.runOnMainSync(() -> { CodeDesk d = CodeDesk.get(ctx); d.now = null; d.before.clear(); d.turns.clear(); CodeActivity.close(); });
        shell("settings put system font_scale 1.0");
        shell("wm size reset");
        shell("wm density reset");
        SystemClock.sleep(3000);
    }

    @Test public void normalText() throws Exception { all("1.0"); }
    @Test public void largeText() throws Exception { all("1.3"); }
    @Test public void largestText() throws Exception { all("2.0"); }

    private void all(String scale) throws Exception {
        size = scale;
        shell("settings put system font_scale " + scale);
        SystemClock.sleep(2000);
        setupBoxes();
        codeScreen();
    }

    private void setupBoxes() throws Exception {
        GeminiClient.removeKeyInSetup(ctx);
        Activity a = setup(null);
        shot("01-setup-top");
        close(a);
        a = setup("ai");
        shot("02-ai-no-key");
        close(a);
        box("03-choose-service", x -> AiSetupDialogs.chooseService(x, () -> { }));
        box("04-gemini-key", x -> AiSetupDialogs.askKey(x, AiProvider.GEMINI, () -> { }));
        a = setup("ai");
        final Activity typing = a;
        in.runOnMainSync(() -> AiSetupDialogs.askKey(typing, AiProvider.GEMINI, () -> { }));
        SystemClock.sleep(1000);
        in.sendStringSync("not a key");
        shot("05-gemini-key-typed");
        in.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK); // the keyboard away
        close(a);
        box("06-own-address", x -> AiSetupDialogs.askBaseUrl(x, base -> { }));
        box("07-own-address-key", x -> AiSetupDialogs.askKey(x, AiProvider.CUSTOM, "https://api.example.com/v1", () -> { }));
        key(AiProvider.CLAUDE, CLAUDE_KEY);
        key(AiProvider.GEMINI, GEMINI_KEY);
        a = setup("ai");
        shot("08-ai-with-key");
        close(a);
        box("09-gemini-key-saved", x -> AiSetupDialogs.askKey(x, AiProvider.GEMINI, () -> { }));
        box("10-model", x -> AiSetupDialogs.chooseModel(x, AiProvider.OPENROUTER, () -> { }));
        box("11-switch", x -> AiSetupDialogs.switchSaved(x, () -> { }));
    }

    private void codeScreen() throws Exception {
        StringBuilder page = new StringBuilder("<!DOCTYPE html>\n<html>\n<head>\n  <title>Calculator</title>\n  <style>\n");
        for (int i = 0; i < 30; i++) page.append("    .key").append(i).append(" { background: #0a84ff; color: white; border-radius: 12px; padding: 16px; }\n");
        page.append("  </style>\n</head>\n<body>\n  <h1>Calculator</h1>\n</body>\n</html>");
        CodeDesk d = CodeDesk.get(ctx);
        in.runOnMainSync(() -> { d.now = null; d.before.clear(); });
        Activity a = in.startActivitySync(new Intent(ctx, CodeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        shot("20-code-empty");
        in.runOnMainSync(() -> CodeActivity.writing(""));
        shot("21-code-thinking");
        in.runOnMainSync(() -> CodeActivity.writing("SAY: Here it is.\nFILE: calculator.html\n```html\n" + page.substring(0, 1800)));
        shot("22-code-writing");
        in.runOnMainSync(() -> {
            d.put(new CodeDesk.Version("simple-calculator-with-history.html", "html", page.toString(), true), true);
            d.put(new CodeDesk.Version("simple-calculator-with-history.html", "html", page.toString(), true), false);
            CodeActivity.writing(null);
        });
        shot("23-code-done");
        in.runOnMainSync(() -> { d.now = new CodeDesk.Version("count.py", "python", "def go():\n    for i in range(3):\n        print(", false); CodeActivity.refresh(); });
        shot("24-code-cut-off");
        close(a);
    }
}
