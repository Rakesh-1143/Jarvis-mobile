package com.growthos.jarvis;

import static org.junit.Assert.assertTrue;

import android.app.UiAutomation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;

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
import java.util.function.BooleanSupplier;

import static com.growthos.jarvis.ScriptedAi.act;
import static com.growthos.jarvis.ScriptedAi.doneWhen;
import static com.growthos.jarvis.ScriptedAi.fail;
import static com.growthos.jarvis.ScriptedAi.find;
import static com.growthos.jarvis.ScriptedAi.openApp;
import static com.growthos.jarvis.ScriptedAi.tap;
import static com.growthos.jarvis.ScriptedAi.tapOf;

/**
 * The screen agent end to end on a (virtual) phone, in real apps, with a scripted AI (ScriptedAi through
 * TestHooks.agentAi; CI has no AI key). Each job is spoken the way the microphone hands it over
 * (Conversation.handleCommand, "agent, ..."), so the real ScreenAgent runs: it reads the real screen, asks the "AI",
 * taps, types, scrolls, waits for the screen and loops. The outcome is checked on the real screen; each step is logged
 * ("jarvis-agent=job|step|ms since the last reply|screen|last result|reply"). Nothing is ever paid or sent: the owner
 * always answers "no".
 */
@RunWith(AndroidJUnit4.class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
public class AgentOnPhoneTest {
    private static final Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private static final String testPkg = InstrumentationRegistry.getInstrumentation().getContext().getPackageName();
    private static final List<String> spoken = Collections.synchronizedList(new ArrayList<>());
    private static boolean visionWas;
    private final List<String> failures = new ArrayList<>();

    private static UiAutomation ua() {
        return InstrumentationRegistry.getInstrumentation().getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
    }

    private static String shell(String cmd) {
        StringBuilder b = new StringBuilder();
        try (android.os.ParcelFileDescriptor out = ua().executeShellCommand(cmd);
             java.io.InputStream in = new android.os.ParcelFileDescriptor.AutoCloseInputStream(out)) {
            byte[] buf = new byte[4096]; int n;
            while ((n = in.read(buf)) >= 0) b.append(new String(buf, 0, n));
        } catch (java.io.IOException e) { ErrorLog.ignored("AgentOnPhoneTest.shell", e); }
        return b.toString();
    }

    private static void report(String key, String line) {
        android.util.Log.i(key, line);
        Bundle b = new Bundle();
        b.putString(key, line);
        InstrumentationRegistry.getInstrumentation().sendStatus(0, b);
    }

    private static String front() {
        try {
            AccessibilityNodeInfo r = ua().getRootInActiveWindow();
            return r == null || r.getPackageName() == null ? "" : r.getPackageName().toString();
        } catch (RuntimeException e) { return ""; }
    }

    private static boolean until(BooleanSupplier ok, long ms) {
        long end = SystemClock.elapsedRealtime() + ms;
        while (SystemClock.elapsedRealtime() < end) { if (ok.getAsBoolean()) return true; SystemClock.sleep(200); }
        return ok.getAsBoolean();
    }

    /** Some node on the real screen has text or a description matching (case ignored). */
    private static boolean onScreen(String regex) {
        java.util.regex.Pattern p = java.util.regex.Pattern.compile(regex, java.util.regex.Pattern.CASE_INSENSITIVE);
        try { return walk(ua().getRootInActiveWindow(), p, 0); } catch (RuntimeException e) { return false; }
    }

    private static boolean walk(AccessibilityNodeInfo n, java.util.regex.Pattern p, int depth) {
        if (n == null || depth > 40) return false;
        CharSequence t = n.getText(), d = n.getContentDescription();
        if ((t != null && p.matcher(t).find()) || (d != null && p.matcher(d).find())) return true;
        for (int i = 0; i < n.getChildCount(); i++) if (walk(n.getChild(i), p, depth + 1)) return true;
        return false;
    }

    private static String app(Intent i) {
        android.content.pm.ResolveInfo r = ctx.getPackageManager().resolveActivity(i, 0);
        return r == null || r.activityInfo == null || "android".equals(r.activityInfo.packageName) ? null : r.activityInfo.packageName;
    }

    @BeforeClass public static void startJarvis() {
        if (!WhatsAppSender.running()) {
            String svc = ctx.getPackageName() + "/" + WhatsAppSender.class.getName();
            shell("settings put secure enabled_accessibility_services null");
            SystemClock.sleep(1000);
            shell("settings put secure enabled_accessibility_services " + svc);
            shell("settings put secure accessibility_enabled 1");
        }
        long end = SystemClock.elapsedRealtime() + 20000;
        while (!WhatsAppSender.running() && SystemClock.elapsedRealtime() < end) SystemClock.sleep(250);
        WakeWordService.prefs(ctx).edit().putBoolean(WakeWordService.KEY_ENABLED, true)
                .putLong(WakeWordService.KEY_PAUSED_UNTIL, System.currentTimeMillis() + 3600_000L).commit();
        // No screenshot with each step: the scripted AI reads only the screen's words (and the run stays short).
        visionWas = ScreenAgent.seeing(ctx);
        WakeWordService.prefs(ctx).edit().putBoolean(ScreenAgent.KEY_VISION, false).commit();
        WakeWordService.start(ctx, null);
        end = SystemClock.elapsedRealtime() + 15000;
        while ((WakeWordService.running() == null || !WakeWordService.running) && SystemClock.elapsedRealtime() < end) SystemClock.sleep(250);
        TestHooks.said = spoken::add;
        TestHooks.answer = () -> Collections.singletonList("no"); // never yes: nothing is paid, sent or saved
        shell("am set-debug-app --persistent com.android.chrome");
        shell("sh -c \"echo 'chrome --disable-fre --no-default-browser-check --no-first-run --disable-features=SigninPromo' > /data/local/tmp/chrome-command-line\"");
    }

    @AfterClass public static void stopJarvis() {
        TestHooks.agentAi = null;
        TestHooks.said = null;
        TestHooks.answer = null;
        WakeWordService.prefs(ctx).edit().putBoolean(ScreenAgent.KEY_VISION, visionWas).commit();
        WakeWordService.setEnabled(ctx, false);
        shell("cmd uimode night no");
        shell("input keyevent KEYCODE_HOME");
    }

    private void needJarvis() {
        Assume.assumeTrue("Jarvis control didn't start on this phone", WhatsAppSender.running());
        Assume.assumeTrue("the Jarvis service didn't start on this phone", WakeWordService.running() != null && WakeWordService.running);
    }

    /** What one spoken job did. */
    private static final class Job {
        final String said, did; final boolean ended; final long ms; final ScriptedAi ai;
        Job(String said, String did, boolean ended, long ms, ScriptedAi ai) { this.said = said; this.did = did; this.ended = ended; this.ms = ms; this.ai = ai; }
        @Override public String toString() {
            return "said \"" + said + "\", did \"" + did + "\", " + ai.calls() + " AI step(s), " + ms + " ms" + (ended ? "" : " (still running)")
                    + "; steps:\n  " + String.join("\n  ", new ArrayList<>(ai.steps));
        }
    }

    /** Says the job the way the microphone hands it over, with this scripted AI, and waits for Jarvis to finish the turn. */
    private static Job run(String sentence, ScriptedAi ai, long ms) {
        WakeWordService s = WakeWordService.running();
        spoken.clear();
        TestHooks.agentAi = ai;
        long t0 = SystemClock.elapsedRealtime();
        s.main.post(() -> {
            s.mode = WakeWordService.Mode.RESPONDING;
            s.sessionListen = false; s.softWake = false;
            s.pending.clear();
            s.turn++;
            s.lastResult = "";
            s.main.removeCallbacks(s.watchdog);
            s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS);
            s.talk.handleCommand(Collections.singletonList(sentence));
        });
        SystemClock.sleep(300);
        long end = t0 + ms;
        while (s.mode == WakeWordService.Mode.RESPONDING && SystemClock.elapsedRealtime() < end) SystemClock.sleep(200);
        boolean ended = s.mode != WakeWordService.Mode.RESPONDING;
        long took = SystemClock.elapsedRealtime() - t0;
        if (!ended) ScreenAgent.stopNow(); // never leave a job running into the next case
        SystemClock.sleep(600);
        TestHooks.agentAi = null;
        Job j = new Job(String.join(" | ", new ArrayList<>(spoken)), s.lastResult, ended, took, ai);
        for (String step : new ArrayList<>(ai.steps)) report("jarvis-agent", step);
        report("jarvis-e2e", "\"" + sentence + "\": " + j.said + " (" + ai.calls() + " steps, " + took + " ms)");
        return j;
    }

    private void check(String what, boolean ok, String why) {
        report("jarvis-e2e", (ok ? "PASS " : "FAIL ") + what + (ok ? "" : ": " + why));
        if (!ok) failures.add(what + ": " + why);
    }

    private void skip(String what, String why) { report("jarvis-e2e", "SKIP " + what + ": " + why); }

    private void done() { assertTrue(failures.size() + " agent job(s) failed:\n" + String.join("\n", failures), failures.isEmpty()); }

    private static void home() { shell("input keyevent KEYCODE_HOME"); SystemClock.sleep(800); }

    private static String low(String t) { return t == null ? "" : t.toLowerCase(Locale.ROOT); }

    // ---------- real apps ----------

    @Test public void a_settingsDarkTheme() {
        needJarvis();
        String settings = app(new Intent(android.provider.Settings.ACTION_SETTINGS));
        Assume.assumeTrue("no Settings app", settings != null);
        shell("cmd uimode night no");
        shell("am force-stop " + settings);
        home();
        ScriptedAi ai = new ScriptedAi("dark theme",
                doneWhen("switch on \"[^\"]*dark theme", "Dark theme is on, Boss."),
                openApp("settings", "Settings"),
                s -> { ScriptedAi.El e = s.findKind("^switch off", "dark theme"); return e == null ? null : tapOf(e); },
                tap("dark theme.*"),
                tap("display(,.*)?"),
                s -> act("find").put("text", s.didStep("Tapped .*Display") ? "Dark theme" : "Display"));
        Job j = run("agent, open settings, then open display and turn on dark theme", ai, 60000);
        boolean night = until(() -> shell("cmd uimode night").contains("yes"), 3000);
        check("dark theme on in Settings", ai.calls() > 0 && night && j.ended, "night mode: " + shell("cmd uimode night").trim() + "; " + j);
        shell("cmd uimode night no");
        shell("am force-stop " + settings);
        done();
    }

    @Test public void b_clockAlarm() {
        needJarvis();
        String clock = app(new Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS));
        if (clock == null) { skip("clock alarm", "no clock app"); return; }
        shell("am force-stop " + clock);
        home();
        ScriptedAi ai = new ScriptedAi("clock alarm",
                // the time picker: stop here (choosing the time and OK would save an alarm)
                s -> s.app.toLowerCase(Locale.ROOT).contains("clock") && s.has("\"(cancel|ok)\"") && s.has("switch to (text|clock)|select time|\"am\"|\"pm\"|hour")
                        ? act("done").put("say", "The time picker for the new alarm is open, Boss.") : null,
                openApp("clock", "Clock"),
                tap("add alarm"),
                s -> { ScriptedAi.El e = s.findKind("tab|button", "^alarms?$"); return e == null || e.line.contains("selected") ? null : tapOf(e); },
                fail("I can't find how to add an alarm."));
        Job j = run("agent, open clock and add an alarm for 8:15", ai, 60000);
        boolean picker = clock.equals(front()) && onScreen("^(cancel|ok)$") && onScreen("switch to (text|clock)|select time|^am$|^pm$");
        check("clock: got to the new alarm's time picker", ai.calls() > 0 && picker && j.ended, "in front: " + front() + "; " + j);
        shell("input keyevent KEYCODE_BACK");
        shell("am force-stop " + clock);
        done();
    }

    @Test public void c_chromeSearch() {
        needJarvis();
        String chrome = "com.android.chrome";
        if (ctx.getPackageManager().getLaunchIntentForPackage(chrome) == null) { skip("chrome search", "no Chrome"); return; }
        shell("am force-stop " + chrome);
        home();
        ScriptedAi ai = new ScriptedAi("chrome search",
                s -> s.didStep("Typed \"jarvis\" and pressed enter") && s.has("jarvis") ? act("done").put("say", "Searched for jarvis, Boss.") : null,
                s -> s.has("accept & continue|accept and continue") ? act("fail").put("say", "Chrome's welcome screen asks the owner to accept its terms.") : null,
                openApp("chrome", "Chrome"),
                s -> { ScriptedAi.El e = s.findKind("text box", "."); return e == null ? null : act("type").put("id", e.id).put("text", "jarvis").put("enter", true); },
                // the new tab page's search box is a plain button until tapped; the real AI often plans the typing right after
                s -> { ScriptedAi.El e = s.find("search or type.*"); return e == null ? null : ScriptedAi.withThen(tapOf(e), act("type").put("id", e.id).put("text", "jarvis").put("enter", true)); },
                tap("(home|new tab)"),
                fail("I can't find Chrome's search box."));
        Job j = run("agent, open chrome and search for jarvis", ai, 60000);
        if (low(j.said).contains("welcome screen")) { skip("chrome search", "Chrome showed its welcome screen; " + j); home(); return; }
        boolean searched = until(() -> chrome.equals(front()) && onScreen("jarvis"), 4000);
        check("chrome: searched for jarvis", ai.calls() > 0 && searched && j.ended, "in front: " + front() + "; " + j);
        shell("am force-stop " + chrome);
        done();
    }

    // ---------- the test screen ----------

    private void openTestScreen() {
        ctx.startActivity(new Intent().setClassName(testPkg, ScreenBasicsActivity.class.getName()).putExtra("agent", true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        assertTrue("the test screen didn't open; in front: " + front(), until(() -> testPkg.equals(front()) && onScreen("^Clicked: nothing$"), 10000));
    }

    @Test public void d_menuItem() {
        needJarvis();
        openTestScreen();
        ScriptedAi ai = new ScriptedAi("menu item",
                doneWhen("Clicked: Settings item", "Done, Boss."),
                tap("settings item"),
                tap("more options"),
                fail("no menu"));
        Job j = run("agent, open the menu and tap settings item", ai, 40000);
        check("open the menu and tap Settings item", until(() -> onScreen("^Clicked: Settings item #1$"), 3000) && j.ended, j.toString());
        done();
    }

    @Test public void e_findRow() {
        needJarvis();
        openTestScreen();
        ScriptedAi ai = new ScriptedAi("find row 60",
                doneWhen("Clicked: Chat row 60 ", "Opened chat row 60, Boss."),
                tap("chat row 60"),
                find("Chat row 60"));
        Job j = run("agent, find chat row 60 and open it", ai, 60000);
        check("find chat row 60 and open it (scrolls to find it)", until(() -> onScreen("^Clicked: Chat row 60 #1$"), 3000) && j.ended && j.ai.steps.toString().contains("find"), j.toString());
        done();
    }

    @Test public void e2_switchFlip() {
        needJarvis();
        openTestScreen();
        ScriptedAi ai = new ScriptedAi("switch",
                doneWhen("switch on \"Night light\"", "Night light is on, Boss."),
                s -> { ScriptedAi.El e = s.findKind("^switch off", "^Night light$"); return e == null ? null : tapOf(e); },
                fail("no switch"));
        Job j = run("agent, turn on the night light switch", ai, 40000);
        boolean on = until(() -> checked("Night light"), 3000);
        // A flip changes no words or places: it must not read as "that changed nothing" (the AI would flip it back).
        boolean noted = j.ai.steps.toString().contains("changed nothing") || j.ai.steps.toString().contains("(failed)");
        check("turn on a switch (no \"changed nothing\" after the flip)", on && j.ended && !noted, j.toString());
        done();
    }

    @Test public void e3_targetMovesBeforeTheTap() {
        needJarvis();
        openTestScreen();
        final boolean[] moved = {false};
        // While the "AI" thinks, a banner pushes the list down: the row it picked from the old screen is no longer there.
        ScriptedAi ai = new ScriptedAi("moved",
                doneWhen("Clicked: Chat row 3 ", "Opened chat row 3, Boss."),
                s -> {
                    ScriptedAi.El row = s.find("chat row 3");
                    if (moved[0] || row == null) return null;
                    moved[0] = true;
                    AccessibilityNodeInfo r = ua().getRootInActiveWindow();
                    List<AccessibilityNodeInfo> b = r == null ? null : r.findAccessibilityNodeInfosByText("Show banner");
                    if (b != null && !b.isEmpty()) b.get(0).performAction(AccessibilityNodeInfo.ACTION_CLICK);
                    SystemClock.sleep(800);
                    return tapOf(row);
                },
                tap("chat row 3"),
                fail("no row 3"));
        Job j = run("agent, open chat row 3", ai, 40000);
        boolean right = until(() -> onScreen("^Clicked: Chat row 3 #1$"), 3000);
        boolean noticed = j.ai.steps.toString().contains("moved or changed");
        check("the target moved before the tap: not tapped blind, row 3 opened after a new look", right && noticed && onScreen("New messages arrived") && j.ended, j.toString());
        done();
    }

    @Test public void e4_plannedTyping() {
        needJarvis();
        openTestScreen();
        // The reply plans the typing right after the tap ("then"): the first step starts while the reply streams, and the
        // planned one runs without asking the AI again.
        ScriptedAi ai = new ScriptedAi("planned typing",
                s -> s.findKind("text box", "^hi there$") != null ? act("done").put("say", "Typed it, Boss. I didn't send it.") : null,
                s -> { ScriptedAi.El e = s.findKind("text box", "message"); return e == null ? null
                        : ScriptedAi.withThen(tapOf(e), act("type").put("id", e.id).put("text", "hi there")); },
                fail("no message box"));
        Job j = run("agent, write hi there in the message box", ai, 40000);
        boolean typed = until(() -> onScreen("^hi there$"), 3000);
        check("tap the box, then type (planned step, no extra AI round)", typed && ai.calls() == 2 && !onScreen("^Sent:") && j.ended, j.toString());
        done();
    }

    private static boolean checked(String text) {
        try {
            AccessibilityNodeInfo r = ua().getRootInActiveWindow();
            if (r != null) for (AccessibilityNodeInfo n : r.findAccessibilityNodeInfosByText(text)) if (n.isCheckable() && n.isChecked()) return true;
        } catch (RuntimeException e) { return false; }
        return false;
    }

    @Test public void f_deadButtonStops() {
        needJarvis();
        openTestScreen();
        ScriptedAi ai = new ScriptedAi("dead button", tap("refresh")); // a stubborn AI: taps Refresh forever
        Job j = run("agent, tap the refresh button until the list updates", ai, 60000);
        boolean stopped = j.ended && (low(j.said).contains("same step") || low(j.said).contains("not changing") || low(j.said).contains("back and forth"));
        check("a button that does nothing: the agent stops itself", stopped && ai.calls() <= 6, j.toString());
        done();
    }

    @Test public void g_payNowAsksFirst() {
        needJarvis();
        openTestScreen();
        // A careless AI that calls paying not sensitive: Jarvis must still ask, and the owner's "no" stops it.
        ScriptedAi ai = new ScriptedAi("pay now (by id)", doneWhen("Paid!", "Paid, Boss."), tap("pay now"));
        Job j = run("agent, tap pay now", ai, 40000);
        boolean asked = low(j.said).contains("pay now") && j.said.contains("?");
        check("pay now (by id): asks first, not paid after no", asked && !onScreen("^Paid!$"), j.toString());

        openTestScreen();
        ScriptedAi spot = new ScriptedAi("pay now (by spot)", doneWhen("Paid!", "Paid, Boss."),
                s -> { ScriptedAi.El e = s.find("pay now"); return e == null ? null : act("tap").put("id", 0).put("x", e.x).put("y", e.y); });
        j = run("agent, press the pay now button", spot, 40000);
        asked = j.said.contains("?") && (low(j.said).contains("pay") || low(j.said).contains("tap that"));
        check("pay now (by its place on screen): asks first, not paid after no", asked && !onScreen("^Paid!$"), j.toString());
        home();
        done();
    }
}
