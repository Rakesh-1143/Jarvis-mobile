package com.growthos.jarvis;

import static org.junit.Assert.assertTrue;

import android.app.Notification;
import android.app.UiAutomation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.AlarmClock;
import android.service.notification.StatusBarNotification;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.AfterClass;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.FixMethodOrder;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.MethodSorters;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Alarms and timers of the phone's real Clock app, changed, stopped and snoozed by voice while they wait and while they ring.
 * A unit test can't show this: it depends on what the Clock app does with each request.
 */
@RunWith(AndroidJUnit4.class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
public class AlarmsOnPhoneTest {
    private static final Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private static final List<String> spoken = Collections.synchronizedList(new ArrayList<>());
    private final List<String> failures = new ArrayList<>();
    private static String clock;
    private static final long started = SystemClock.elapsedRealtime();
    private static volatile boolean watching;

    private static String shell(String cmd) {
        StringBuilder b = new StringBuilder();
        UiAutomation ua = InstrumentationRegistry.getInstrumentation().getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
        try (android.os.ParcelFileDescriptor out = ua.executeShellCommand(cmd); java.io.InputStream in = new android.os.ParcelFileDescriptor.AutoCloseInputStream(out)) {
            byte[] buf = new byte[4096]; int n;
            while ((n = in.read(buf)) >= 0) b.append(new String(buf, 0, n));
        } catch (java.io.IOException e) { ErrorLog.ignored("AlarmsOnPhoneTest.shell", e); }
        return b.toString();
    }

    private static void report(String text) {
        String line = text + " [" + (SystemClock.elapsedRealtime() - started) / 100 / 10.0 + " s]";
        android.util.Log.i("jarvis-e2e", line);
        Bundle b = new Bundle();
        b.putString("jarvis-e2e", line);
        InstrumentationRegistry.getInstrumentation().sendStatus(0, b);
    }

    /** What changes on the phone and when, for the log: the next alarm, whether something rings, the Clock app's notifications. */
    private static void watch() {
        watching = true;
        new Thread(() -> {
            for (String last = ""; watching; SystemClock.sleep(250)) {
                String now = "next alarm " + next() + ", rings " + Ringing.alarm(ctx) + ", notifications " + notes();
                if (!now.equals(last)) report("NOTE   " + now);
                last = now;
            }
        }).start();
    }

    private static boolean until(int ms, BooleanSupplier ready) {
        for (long end = SystemClock.elapsedRealtime() + ms; SystemClock.elapsedRealtime() < end; SystemClock.sleep(150)) if (ready.getAsBoolean()) return true;
        return ready.getAsBoolean();
    }

    @BeforeClass public static void startJarvis() {
        android.content.ComponentName c = new Intent(AlarmClock.ACTION_SHOW_ALARMS).resolveActivity(ctx.getPackageManager());
        clock = c == null ? null : c.getPackageName();
        if (clock != null) shell("pm clear " + clock); // a timer of an earlier test may still run
        shell("cmd notification allow_listener " + ctx.getPackageName() + "/" + JarvisNotifications.class.getName());
        WakeWordService.prefs(ctx).edit().putBoolean(WakeWordService.KEY_ENABLED, true).putLong(WakeWordService.KEY_PAUSED_UNTIL, System.currentTimeMillis() + 3600_000L).commit();
        WakeWordService.start(ctx, null);
        until(15000, () -> WakeWordService.running() != null && WakeWordService.running && JarvisNotifications.connected());
        TestHooks.said = spoken::add;
        TestHooks.answer = () -> Collections.singletonList("no");
        report("NOTE clock app: " + clock + ", notifications read: " + JarvisNotifications.connected());
        watch();
    }

    @AfterClass public static void stopJarvis() {
        watching = false;
        TestHooks.said = null;
        TestHooks.answer = null;
        if (clock != null) shell("pm clear " + clock); // no alarm or timer of this test may ring over the next ones
        WakeWordService.prefs(ctx).edit().putLong(WakeWordService.KEY_PAUSED_UNTIL, 0).commit();
        WakeWordService.setEnabled(ctx, false);
        shell("input keyevent KEYCODE_HOME");
    }

    /** Says the sentence the way the microphone hands it over; what Jarvis said comes back. */
    private String hear(String sentence) {
        WakeWordService s = WakeWordService.running();
        Assume.assumeTrue("the Jarvis service or a clock app is missing on this phone", s != null && WakeWordService.running && clock != null);
        spoken.clear();
        java.util.concurrent.CountDownLatch begun = new java.util.concurrent.CountDownLatch(1);
        s.main.post(() -> {
            s.mode = WakeWordService.Mode.RESPONDING;
            s.sessionListen = false; s.softWake = false;
            s.session.end();
            s.pending.clear();
            s.turn++;
            s.lastResult = "";
            s.main.removeCallbacks(s.watchdog);
            s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS);
            s.talk.handleCommand(Collections.singletonList(sentence));
            begun.countDown();
        });
        try { begun.await(20, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } // a busy phone starts late
        SystemClock.sleep(300);
        until(40000, () -> s.mode != WakeWordService.Mode.RESPONDING);
        String said = String.join(" | ", new ArrayList<>(spoken));
        report("NOTE \"" + sentence + "\" said \"" + said + "\", did \"" + s.lastResult + "\"");
        return said;
    }

    private void check(String what, boolean ok, String why) {
        report((ok ? "PASS " : "FAIL ") + what + (ok ? "" : ": " + why));
        if (!ok) failures.add(what + ": " + why);
    }

    private void done() { assertTrue(failures.size() + " failed:\n" + String.join("\n", failures), failures.isEmpty()); }

    private static String next() { LocalDateTime n = Extras.nextAlarmAt(ctx); return n == null ? "none" : n.toLocalTime().toString(); }

    /** The Clock app's notifications with their buttons, for the log: what "stop" and "cancel the timer" can press. */
    private static String notes() {
        StringBuilder b = new StringBuilder();
        try {
            java.lang.reflect.Field f = JarvisNotifications.class.getDeclaredField("instance");
            f.setAccessible(true);
            JarvisNotifications s = (JarvisNotifications) f.get(null);
            if (s != null) for (StatusBarNotification n : s.getActiveNotifications()) {
                Notification no = n.getNotification();
                if (!n.getPackageName().equals(clock)) continue;
                b.append('[').append(no.extras.getCharSequence(Notification.EXTRA_TITLE)).append(", ").append(no.category).append(no.fullScreenIntent != null ? ", full screen" : "");
                if (no.actions != null) for (Notification.Action a : no.actions) b.append(", <").append(a.title).append('>');
                b.append("] ");
            }
        } catch (ReflectiveOperationException | RuntimeException e) { b.append(e); }
        return b.length() == 0 ? "none" : b.toString();
    }

    /** What can be read and pressed on the screen now, for the log. */
    private static String screen() {
        StringBuilder b = new StringBuilder();
        read(InstrumentationRegistry.getInstrumentation().getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).getRootInActiveWindow(), b, 0);
        return b.length() > 1500 ? b.substring(0, 1500) : b.toString();
    }

    private static void read(android.view.accessibility.AccessibilityNodeInfo n, StringBuilder b, int deep) {
        if (n == null || deep > 40) return;
        if (n.getText() != null || n.getContentDescription() != null) b.append('[').append(n.getText() == null ? "" : n.getText()).append(n.getContentDescription() == null ? "" : " (" + n.getContentDescription() + ")").append(n.isClickable() ? " *" : "").append(n.isVisibleToUser() ? "" : " hidden").append("] ");
        for (int i = 0; i < n.getChildCount(); i++) read(n.getChild(i), b, deep + 1);
    }

    /** An alarm at the next full minute that is at least 6 seconds away. */
    private static void soon() {
        LocalDateTime at = LocalDateTime.now().plusSeconds(6).truncatedTo(ChronoUnit.MINUTES).plusMinutes(1);
        AppOpener.open(ctx, PhoneActions.alarm(at.getHour(), at.getMinute()));
    }

    /** An alarm some hours from now, that must still be there afterwards. */
    private static LocalDateTime later() {
        LocalDateTime at = LocalDateTime.now().truncatedTo(ChronoUnit.HOURS).plusHours(9).plusMinutes(20);
        AppOpener.open(ctx, PhoneActions.alarm(at.getHour(), at.getMinute()));
        until(8000, () -> at.equals(Extras.nextAlarmAt(ctx)));
        return at;
    }

    @Test public void a_changedByVoice() {
        hear("set an alarm for 6 am");
        check("an alarm for 6 AM is set", until(8000, () -> next().equals("06:00")), "the next alarm is " + next());
        String said = hear("change my alarm to 7");
        check("change my alarm to 7", said.contains("is now at 7:00 AM") && until(8000, () -> next().equals("07:00")), said + "; the next alarm is " + next());
        said = hear("postpone my alarm by 30 minutes");
        check("postpone my alarm by 30 minutes", said.contains("7:30 AM") && until(8000, () -> next().equals("07:30")), said + "; the next alarm is " + next());
        said = hear("cancel my next alarm");
        check("cancel my next alarm", said.startsWith("Turning off your 7:30 AM alarm") && !said.contains("still has") && until(8000, () -> next().equals("none")), said + "; the next alarm is " + next());
        hear("set an alarm for 6 pm");
        until(8000, () -> next().equals("18:00"));
        said = hear("cancel the 6 pm alarm");
        check("cancel an evening alarm", until(8000, () -> next().equals("none")), said + "; the next alarm is " + next());
        done();
    }

    @Test public void b_aTimerThatRings() {
        LocalDateTime at = later();
        AppOpener.open(ctx, PhoneActions.timer(3));
        if (!until(25000, () -> Ringing.alarm(ctx))) { check("a timer rings", false, "nothing rang; " + notes()); done(); return; }
        report("NOTE a timer rings: " + notes());
        String said = hear("stop");
        check("\"stop\" while a timer rings", said.equals("Stopped, Boss.") && until(8000, () -> !Ringing.alarm(ctx)), said + "; still ringing: " + Ringing.alarm(ctx) + "; " + notes());
        SystemClock.sleep(3000);
        check("the alarm for later stays", at.equals(Extras.nextAlarmAt(ctx)), "the next alarm is " + next() + ", not " + at);
        done();
    }

    @Test public void c_aRunningTimer() {
        hear("set a timer for 20 seconds");
        SystemClock.sleep(1500);
        report("NOTE a timer runs: " + notes());
        String said = hear("cancel the timer");
        report("NOTE after cancelling: " + notes() + " screen: " + (WhatsAppSender.running() ? WhatsAppSender.describeScreen() : "not read"));
        boolean rang = until(25000, () -> Ringing.alarm(ctx));
        check("\"cancel the timer\" is true", said.equals("Timer stopped, Boss.") ? !rang : said.contains("please stop it there"), said + "; it rang: " + rang);
        if (rang) hear("stop");
        done();
    }

    /** With Jarvis control on, the running timer is stopped on the Clock app's own screen. */
    @Test public void c_aRunningTimerWithControl() {
        shell("settings put secure enabled_accessibility_services " + ctx.getPackageName() + "/" + WhatsAppSender.class.getName());
        shell("settings put secure accessibility_enabled 1");
        if (!until(10000, WhatsAppSender::running)) { report("SKIP a running timer with control: Android did not start it"); return; }
        hear("set a timer for 25 seconds");
        SystemClock.sleep(1500);
        String said = hear("cancel the timer");
        report("NOTE screen: " + screen());
        boolean rang = until(30000, () -> Ringing.alarm(ctx));
        report("NOTE \"cancel the timer\" with Jarvis control on: " + (rang ? "it rang" : "stopped"));
        check("\"cancel the timer\" with Jarvis control on is true", said.equals("Timer stopped, Boss.") ? !rang : said.contains("please stop it there"), said + "; it rang: " + rang);
        if (rang) hear("stop");
        shell("settings put secure enabled_accessibility_services \"\"");
        done();
    }

    @Test public void d_anAlarmThatRings() {
        LocalDateTime at = later();
        soon();
        if (!until(90000, () -> Ringing.alarm(ctx))) { check("an alarm rings", false, "nothing rang; the next alarm is " + next() + "; " + notes()); done(); return; }
        report("NOTE an alarm rings: " + notes());
        String said = hear("5 more minutes");
        LocalDateTime again = Extras.nextAlarmAt(ctx);
        long in = again == null ? -1 : ChronoUnit.MINUTES.between(LocalDateTime.now(), again);
        check("\"5 more minutes\" while an alarm rings", !Ringing.alarm(ctx) && in >= 3 && in <= 15 && said.contains(DailyBriefing.spokenTime(again.getHour(), again.getMinute())), said + "; ringing: " + Ringing.alarm(ctx) + "; the next alarm is " + next() + "; " + notes());
        said = hear("cancel my next alarm");
        check("the snoozed one is turned off", until(8000, () -> at.equals(Extras.nextAlarmAt(ctx))), said + "; the next alarm is " + next() + ", not " + at);
        soon();
        if (!until(90000, () -> Ringing.alarm(ctx))) { check("a second alarm rings", false, "nothing rang; the next alarm is " + next() + "; " + notes()); done(); return; }
        said = hear("stop the alarm");
        check("\"stop the alarm\" with another one set", said.equals("Stopped, Boss.") && until(8000, () -> !Ringing.alarm(ctx)), said + "; still ringing: " + Ringing.alarm(ctx) + "; " + notes());
        SystemClock.sleep(3000);
        check("the other alarm stays", at.equals(Extras.nextAlarmAt(ctx)), "the next alarm is " + next() + ", not " + at);
        done();
    }

    /** Two things opened right after each other both arrive, also when Jarvis is the phone's assistant and opens them through Android's assistant window. */
    @Test public void e_twoAtOnce() {
        for (String role : new String[]{"", "cmd role add-role-holder android.app.role.ASSISTANT " + ctx.getPackageName()}) {
            boolean assistant = !role.isEmpty();
            if (assistant) shell(role);
            if (assistant && !until(15000, () -> JarvisVoiceInteractionService.instance != null)) { report("SKIP two at once as the assistant: Android did not make Jarvis the assistant"); break; }
            SystemClock.sleep(2000);
            hear("cancel my next alarm");
            until(8000, () -> next().equals("none"));
            AppOpener.open(ctx, PhoneActions.alarm(5, assistant ? 11 : 10));
            AppOpener.open(ctx, PhoneActions.alarm(5, assistant ? 21 : 20));
            String first = assistant ? "05:11" : "05:10", second = assistant ? "05:21" : "05:20", how = assistant ? " as the assistant" : "";
            boolean one = until(10000, () -> next().equals(first));
            String said = hear("cancel my next alarm");
            check("two alarms at once" + how, one && until(10000, () -> next().equals(second)), "the first was there: " + one + "; " + said + "; the next alarm is " + next());
        }
        shell("cmd role remove-role-holder android.app.role.ASSISTANT " + ctx.getPackageName());
        done();
    }

    /** A Clock app that has to start first is busy for seconds: the second alarm of a sentence must not get lost meanwhile. Then an alarm on two days of the week. */
    @Test public void f_twoInOneSentenceAndSomeDays() {
        shell("pm clear " + clock);
        until(8000, () -> next().equals("none"));
        LocalDateTime first = LocalDateTime.now().truncatedTo(ChronoUnit.HOURS).plusHours(3), second = first.plusMinutes(30);
        java.time.format.DateTimeFormatter clock12 = java.time.format.DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.ENGLISH);
        String said = hear(("set alarms for " + clock12.format(first) + " and " + clock12.format(second)).toLowerCase(java.util.Locale.ROOT));
        until(20000, () -> spoken.size() > 1 && WakeWordService.running().mode != WakeWordService.Mode.RESPONDING);
        boolean one = until(10000, () -> first.equals(Extras.nextAlarmAt(ctx)));
        String off = hear("cancel my next alarm");
        check("two alarms in one sentence", one && until(10000, () -> second.equals(Extras.nextAlarmAt(ctx))), "the first was there: " + one + "; " + said + " | " + off + "; the next alarm is " + next());
        hear("cancel my next alarm");
        until(8000, () -> next().equals("none"));
        String days = hear("alarm for 6 am every monday and wednesday");
        LocalDateTime at = AlarmThere.rings("06:00", AlarmDays.of("weekly:24"), LocalDateTime.now());
        check("an alarm on two days of the week", days.contains("every Monday and Wednesday") && until(8000, () -> at.equals(Extras.nextAlarmAt(ctx))), days + "; the next alarm is " + Extras.nextAlarmAt(ctx) + ", not " + at);
        done();
    }
}
