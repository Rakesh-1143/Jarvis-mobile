package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.Switch;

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

/**
 * Pictures of Jarvis setup, the AI key boxes, the code screen and the voice screens at a normal phone size, with normal, large
 * and the largest text, kept with the run (files/look, copied out by scripts/android-phone-tests.sh). The keys are made up,
 * nothing is recorded and nothing is sent.
 */
@RunWith(AndroidJUnit4.class)
public class ScreensLookOnPhoneTest {
    private static final Instrumentation in = InstrumentationRegistry.getInstrumentation();
    private static final Context ctx = in.getTargetContext();
    private static final String GEMINI_KEY = "AQ.MadeUpKeyForPicturesOnly" + "-not-real-1234", CLAUDE_KEY = "sk-ant-" + "made-up-key-for-pictures-only-5678";

    private static UiAutomation ua() { return in.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES); }

    private static String shell(String cmd) {
        StringBuilder said = new StringBuilder();
        try (android.os.ParcelFileDescriptor out = ua().executeShellCommand(cmd);
             java.io.InputStream is = new android.os.ParcelFileDescriptor.AutoCloseInputStream(out)) {
            byte[] buf = new byte[4096];
            for (int n; (n = is.read(buf)) >= 0; ) said.append(new String(buf, 0, n, java.nio.charset.StandardCharsets.UTF_8));
        } catch (java.io.IOException e) { ErrorLog.ignored("ScreensLookOnPhoneTest.shell", e); }
        return said.toString();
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

    private static AccessibilityNodeInfo find(String words) {
        AccessibilityNodeInfo root = ua().getRootInActiveWindow();
        List<AccessibilityNodeInfo> l = root == null ? null : root.findAccessibilityNodeInfosByText(words);
        return l == null || l.isEmpty() ? null : l.get(0);
    }

    private interface Yes { boolean ok(); }

    private static boolean soon(Yes y) {
        for (int i = 0; i < 20; i++) { if (y.ok()) return true; SystemClock.sleep(400); }
        return false;
    }

    /** What is on the screen, for the failure message. */
    private static String seen() {
        StringBuilder b = new StringBuilder();
        list(ua().getRootInActiveWindow(), b);
        return b.toString();
    }

    private static void list(AccessibilityNodeInfo n, StringBuilder b) {
        if (n == null) return;
        if (b.length() == 0) b.append(n.getPackageName()).append(": ");
        if (n.getText() != null) b.append('[').append(n.getText()).append(n.isVisibleToUser() ? "] " : " (hidden)] ");
        for (int i = 0; i < n.getChildCount(); i++) list(n.getChild(i), b);
    }

    private static boolean tap(String button) {
        AccessibilityNodeInfo root = ua().getRootInActiveWindow();
        if (root == null) return false;
        for (AccessibilityNodeInfo n : root.findAccessibilityNodeInfosByText(button))
            if (button.equalsIgnoreCase(String.valueOf(n.getText())) && n.isClickable() && n.isVisibleToUser()) return n.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        return false;
    }

    /** Every button's words on one line. */
    private static void fits(View v, List<String> broken) {
        if (v instanceof Button && ((Button) v).getLineCount() > 1) broken.add(((Button) v).getText().toString());
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) fits(((ViewGroup) v).getChildAt(i), broken);
    }

    @BeforeClass public static void phoneSize() {
        TestHooks.pictures = true;
        shell("wm size 1080x2400");
        // 393 dp wide, like most phones today. GitHub's virtual phone (320x640) allows only twice its own size, so there it
        // becomes 233 dp, tighter than any real phone.
        shell("wm density 440");
        shell("settings put secure show_ime_with_hard_keyboard 1");
        SystemClock.sleep(3000);
    }

    @AfterClass public static void back() {
        TestHooks.pictures = false;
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
        for (String group : new String[]{"basics", "voice", "always"}) {
            Activity a = setup(group);
            shot("30-setup-" + group);
            close(a);
        }
        screen("31-train-my-voice", VoiceTrainingActivity.class);
        screen("32-voice-id", OwnerVoiceActivity.class);
        screen("33-record-my-voice", VoiceRecordActivity.class);
        screen("34-voices", VoicesActivity.class);
        screen("35-lights-and-fans", HomeActivity.class);
        screen("36-copy-my-voice", VoiceCopyActivity.class);
    }

    private void screen(String name, Class<? extends Activity> which) throws Exception {
        Activity a = in.startActivitySync(new Intent(ctx, which).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        shot(name);
        close(a);
    }

    /** The switches of Jarvis setup turn with a tap, and with a push of the knob. */
    @Test public void switchesTurnByTapAndByPush() {
        SharedPreferences p = WakeWordService.prefs(ctx);
        boolean was = p.getBoolean(WakeWordService.KEY_GREET, true);
        Activity a = setup("basics");
        try {
            in.runOnMainSync(() -> greeting(a).performClick());
            assertTrue("a tap turns it", soon(() -> p.getBoolean(WakeWordService.KEY_GREET, true) == !was));
            in.waitForIdleSync();
            push(a, was);
            assertTrue("a push turns it back", soon(() -> p.getBoolean(WakeWordService.KEY_GREET, true) == was));
        } finally {
            p.edit().putBoolean(WakeWordService.KEY_GREET, was).apply();
            close(a);
        }
    }

    private static Switch greeting(Activity a) { return switchOf(a.getWindow().getDecorView(), "\"Hello Boss!\""); }

    private static Switch switchOf(View v, String name) {
        if (v instanceof Switch && ((Switch) v).getText().toString().startsWith(name)) return (Switch) v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
            Switch s = switchOf(((ViewGroup) v).getChildAt(i), name);
            if (s != null) return s;
        }
        return null;
    }

    /**
     * A finger takes the knob to the other side and a little past it, as a real one does. One knob's width is too little: on a
     * slow virtual phone that ends at half the way, where Android's switch goes back.
     */
    private static void push(Activity a, boolean on) {
        Rect knob = new Rect();
        in.runOnMainSync(() -> { Switch s = greeting(a); s.requestRectangleOnScreen(new Rect(0, 0, s.getWidth(), s.getHeight()), true); });
        SystemClock.sleep(900);
        in.runOnMainSync(() -> {
            Switch s = greeting(a);
            int[] at = new int[2];
            s.getLocationOnScreen(at);
            knob.set(s.getThumbDrawable().getBounds());
            knob.offset(at[0], at[1]);
        });
        long t = SystemClock.uptimeMillis();
        for (int i = 0; i <= 10; i++) {
            float x = knob.centerX() + (on ? 2 : -2) * knob.width() * i / 10f;
            MotionEvent e = MotionEvent.obtain(t, SystemClock.uptimeMillis(), i == 0 ? MotionEvent.ACTION_DOWN : i == 10 ? MotionEvent.ACTION_UP : MotionEvent.ACTION_MOVE, x, knob.centerY(), 0);
            in.sendPointerSync(e);
            e.recycle();
            if (i == 5) in.runOnMainSync(((AssistantSetupActivity) a)::render); // the list may draw itself anew at any time
            SystemClock.sleep(30);
        }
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
        AccessibilityNodeInfo root = ua().getRootInActiveWindow();
        AccessibilityNodeInfo field = root == null ? null : root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        assertTrue("the field is ready to type in: " + seen(), field != null && field.isEditable() && field.performAction(AccessibilityNodeInfo.ACTION_CLICK));
        assertTrue("the keyboard opens", soon(() -> shell("dumpsys input_method").contains("mInputShown=true")));
        in.sendStringSync("not a key");
        shot("05-gemini-key-typed");
        assertTrue("Save can be tapped with the keyboard open: " + seen(), soon(() -> tap("Save")));
        shot("05b-gemini-key-wrong");
        assertTrue("the box stays open and says what is wrong: " + seen(), soon(() -> find("That isn't a whole Gemini key") != null));
        close(a);
        box("06-own-address", x -> AiSetupDialogs.askBaseUrl(x, base -> { }));
        box("07-own-address-key", x -> AiSetupDialogs.askKey(x, AiProvider.CUSTOM, "https://api.example.com/v1", () -> { }));
        key(AiProvider.CLAUDE, CLAUDE_KEY);
        geminiBesideTheAiInUse();
        key(AiProvider.GEMINI, GEMINI_KEY);
        a = setup("ai");
        shot("08-ai-with-key");
        close(a);
        box("09-gemini-key-saved", x -> AiSetupDialogs.askKey(x, AiProvider.GEMINI, () -> { }));
        box("10-model", x -> AiSetupDialogs.chooseModel(x, AiProvider.OPENROUTER, () -> { }));
        box("11-switch", x -> AiSetupDialogs.switchSaved(x, () -> { }));
    }

    /** "Add a free Gemini key", which everything live needs: it is saved, and the AI in use goes on answering. */
    private void geminiBesideTheAiInUse() throws Exception {
        Activity a = setup("ai");
        in.runOnMainSync(() -> KeyPaste.askGemini(a, () -> { }));
        shot("12-free-gemini-key");
        AccessibilityNodeInfo root = ua().getRootInActiveWindow(), field = root == null ? null : root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        Bundle typed = new Bundle();
        typed.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, GEMINI_KEY);
        assertTrue("the key can be put in: " + seen(), field != null && field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, typed));
        assertTrue("Save can be tapped: " + seen(), soon(() -> tap("Save")));
        assertTrue("the Gemini key is saved", soon(() -> GEMINI_KEY.equals(LiveEars.key(ctx))));
        assertEquals("the AI in use stays", AiProvider.CLAUDE, AiProvider.currentProvider(ctx));
        close(a);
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
        List<String> broken = new ArrayList<>();
        in.runOnMainSync(() -> fits(CodeActivity.root(), broken));
        assertTrue("buttons on two lines with text " + size + ", " + a.getResources().getConfiguration().screenWidthDp + " dp wide: " + broken, broken.isEmpty());
        close(a);
    }
}
