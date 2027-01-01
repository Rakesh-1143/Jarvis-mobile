package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.UiAutomation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.service.notification.StatusBarNotification;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.AfterClass;
import org.junit.Assume;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.FixMethodOrder;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.MethodSorters;

/**
 * "Open the sheet", "fill the sheet" and the sheet reminder inside the real Jarvis service on the (virtual) phone, with a made-up
 * sheet in place of Google: the words go in as from the microphone, and the test answers Jarvis's questions. The script at Google's
 * side has its own tests (tests/sheet-script.test.cjs).
 */
@RunWith(AndroidJUnit4.class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
public class SheetsOnPhoneTest {
    private static final Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private static final String ID = "1TestSheetTestSheetTestSheetTestSheetTest012", URL = "https://docs.google.com/spreadsheets/d/" + ID + "/edit?usp=sharing";
    private static final List<String> spoken = Collections.synchronizedList(new ArrayList<>());
    private static final ArrayDeque<String> answers = new ArrayDeque<>();
    /** Today's row of the made-up sheet. */
    private static final Map<String, String> today = Collections.synchronizedMap(new TreeMap<>());
    private static final List<String> jobs = Collections.synchronizedList(new ArrayList<>());
    private static volatile boolean offline;
    private final List<String> failures = new ArrayList<>();

    private static UiAutomation ua() { return InstrumentationRegistry.getInstrumentation().getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES); }

    private static String shell(String cmd) {
        StringBuilder b = new StringBuilder();
        try (android.os.ParcelFileDescriptor out = ua().executeShellCommand(cmd); java.io.InputStream in = new android.os.ParcelFileDescriptor.AutoCloseInputStream(out)) {
            byte[] buf = new byte[4096];
            for (int n; (n = in.read(buf)) >= 0; ) b.append(new String(buf, 0, n));
        } catch (java.io.IOException e) { ErrorLog.ignored("SheetsOnPhoneTest.shell", e); }
        return b.toString();
    }

    private static void report(String line) {
        Bundle b = new Bundle();
        b.putString("jarvis-e2e", line);
        InstrumentationRegistry.getInstrumentation().sendStatus(0, b);
    }

    /** The made-up sheet: Date, Sales, Expenses, Notes. */
    private static String helper(String body) {
        if (offline) return null;
        try {
            JSONObject q = new JSONObject(body), r = new JSONObject().put("ok", true);
            String what = q.getString("do");
            jobs.add(what);
            assertEquals(64, q.getString("key").length());
            if (what.equals("hello")) return r.put("v", 1).toString();
            if (!ID.equals(q.getString("sheet"))) return "{\"ok\":false,\"error\":\"no_access\"}";
            if (what.equals("info")) {
                JSONArray c = new JSONArray();
                for (String n : new String[]{"Date", "Sales", "Expenses", "Notes"}) c.put(new JSONObject().put("name", n).put("kind", n.equals("Date") ? "date" : "text"));
                return r.put("title", "Practice").put("tab", "Sheet1").put("tabs", new JSONArray().put("Sheet1")).put("columns", c).toString();
            }
            if (what.equals("read")) return today.isEmpty() ? "{\"ok\":false,\"error\":\"no_row\"}" : r.put("values", new JSONObject(today)).toString();
            if (what.equals("undo")) { JSONObject u = new JSONObject(today); today.clear(); return r.put("undone", u).toString(); }
            JSONObject v = q.getJSONObject("values"), old = new JSONObject(), wrote = new JSONObject();
            for (java.util.Iterator<String> it = v.keys(); it.hasNext(); ) { String k = it.next(); if (today.containsKey(k) && !today.get(k).equals(v.getString(k))) old.put(k, today.get(k)); wrote.put(k, v.getString(k)); }
            if (what.equals("fill") && old.length() > 0 && !q.getBoolean("replace")) return new JSONObject().put("ok", false).put("error", "conflict").put("old", old).toString();
            for (java.util.Iterator<String> it = v.keys(); it.hasNext(); ) { String k = it.next(); today.put(k, v.getString(k)); }
            return r.put("row", 4).put("wrote", wrote).put("old", old).put("left", new JSONArray()).toString();
        } catch (JSONException e) { return "{\"ok\":false,\"error\":\"request\"}"; }
    }

    @BeforeClass public static void startJarvis() {
        WakeWordService.prefs(ctx).edit().putBoolean(WakeWordService.KEY_ENABLED, true).putLong(WakeWordService.KEY_PAUSED_UNTIL, System.currentTimeMillis() + 3600_000L).commit();
        WakeWordService.start(ctx, null);
        long end = SystemClock.elapsedRealtime() + 15000;
        while ((WakeWordService.running() == null || !WakeWordService.running) && SystemClock.elapsedRealtime() < end) SystemClock.sleep(250);
        TestHooks.said = spoken::add;
        TestHooks.answer = () -> { String a; synchronized (answers) { a = answers.poll(); } return a == null ? Collections.emptyList() : Collections.singletonList(a); };
        SheetLink.test = SheetsOnPhoneTest::helper;
        SheetBook.Sheet s = new SheetBook.Sheet(ID);
        s.name = "Practice";
        SheetBook.put(ctx, s);
    }

    @AfterClass public static void stopJarvis() {
        TestHooks.said = null;
        TestHooks.answer = null;
        SheetLink.test = null;
        SheetBook.remove(ctx, ID);
        SheetBook.disconnect(ctx);
        AutomationStore.remove(ctx, SheetOutbox.ID);
        WakeWordService.setEnabled(ctx, false);
        shell("input keyevent KEYCODE_HOME");
    }

    @Before public void ready() {
        shell("input keyevent KEYCODE_WAKEUP");
        shell("wm dismiss-keyguard");
        Assume.assumeTrue("the Jarvis service didn't start on this phone", WakeWordService.running() != null && WakeWordService.running);
        SheetBook.connect(ctx, "https://script.google.com/macros/s/AKfycbxTESTTESTTESTTEST/exec", new String(new char[64]).replace('\0', 'a'));
        offline = false;
        today.clear();
        jobs.clear();
        synchronized (answers) { answers.clear(); }
    }

    private static boolean ended(long ms) {
        WakeWordService s = WakeWordService.running();
        long end = SystemClock.elapsedRealtime() + ms;
        while (s.mode == WakeWordService.Mode.RESPONDING && SystemClock.elapsedRealtime() < end) SystemClock.sleep(100);
        return s.mode != WakeWordService.Mode.RESPONDING;
    }

    /** Says the sentence as the microphone hands it over, answers what Jarvis asks, and returns all he said. */
    private static String say(String sentence, String... replies) {
        WakeWordService s = WakeWordService.running();
        spoken.clear();
        synchronized (answers) { answers.clear(); answers.addAll(java.util.Arrays.asList(replies)); }
        java.util.concurrent.CountDownLatch begun = new java.util.concurrent.CountDownLatch(1);
        s.main.post(() -> {
            s.mode = WakeWordService.Mode.RESPONDING;
            s.sessionListen = false; s.softWake = false;
            s.pending.clear();
            s.turn++;
            s.main.removeCallbacks(s.watchdog);
            s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS);
            try { s.talk.handleCommand(Collections.singletonList(sentence)); } finally { begun.countDown(); }
        });
        try { begun.await(20, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } // a phone still busy starting Jarvis begins later
        SystemClock.sleep(300);
        boolean done = ended(60_000);
        SystemClock.sleep(200);
        String all = String.join(" | ", new ArrayList<>(spoken)) + (done ? "" : " (still running)");
        report("\"" + sentence + "\" " + java.util.Arrays.toString(replies) + ": " + all);
        return all;
    }

    private void check(String what, boolean ok, String got) { report((ok ? "PASS " : "FAIL ") + what + (ok ? "" : ": " + got)); if (!ok) failures.add(what + ": " + got); }
    private void done() { assertTrue(String.join("\n", failures), failures.isEmpty()); }

    @Test public void a_fillTheSheet() {
        String r = say("fill the sheet", "sales 5000 and expenses 1200");
        check("fill the sheet asks and writes", r.contains("What should I write? Sales, Expenses and Notes.") && r.contains("Done Boss.") && "{Expenses=1200, Sales=5000}".equals(today.toString()), r + " " + today);
        r = say("change sales to 6000 in the sheet");
        check("change sales", r.contains("Before, it was sales 5000") && "6000".equals(today.get("Sales")), r + " " + today);
        r = say("add sales 7000 to my sheet", "no");
        check("never over an old value without a yes", r.contains("already has sales 6000") && r.contains("left the sheet as it was") && "6000".equals(today.get("Sales")), r + " " + today);
        r = say("add sales 7000 to my sheet", "yes change it");
        check("after a yes it is changed", "7000".equals(today.get("Sales")), r + " " + today);
        r = say("what's in my sheet today");
        check("reads today's row", r.contains("sales 7000"), r);
        r = say("undo that");
        r += say("undo the sheet");
        check("undo", r.contains("I took back") && today.isEmpty(), r + " " + today);
        r = say("sheet lo sales aidu velu rayi");
        check("Telugu", "{Sales=5000}".equals(today.toString()), r + " " + today);
        today.clear();
        r = say("sheet mein sales 5000 aur expenses 200 likho");
        check("Hindi", "{Expenses=200, Sales=5000}".equals(today.toString()), r + " " + today);
        done();
    }

    @Test public void b_unclearWordsAreAskedOneByOne() {
        String r = say("fill the sheet", "it was a fine day for everybody", "4500", "skip", "good day");
        check("one by one", r.contains("one by one") && "{Notes=Good day, Sales=4500}".equals(today.toString()), r + " " + today);
        r = say("fill the sheet", "stop");
        check("stop writes nothing", r.contains("nothing written"), r);
        done();
    }

    /** What Android says it opened for the sheet's link, and what it refused to open. */
    private static java.util.List<String> opened() {
        java.util.List<String> out = new ArrayList<>();
        for (String line : shell("logcat -d -v brief ActivityTaskManager:V ActivityManager:V *:S").split("\n"))
            if (line.contains("docs.google.com") || line.toLowerCase(java.util.Locale.ROOT).contains("background activity") && !line.contains("allowed")) out.add(line.trim());
        return out;
    }

    /** This phone has no Google account, so its Drive or Sheets app may close again at once: what counts is that Android opened the link there. */
    @Test public void c_openTheSheet() {
        shell("input keyevent KEYCODE_HOME");
        SystemClock.sleep(800);
        int before = opened().size();
        String r = say("open the sheet");
        check("open the sheet", r.contains("Opening the Practice sheet"), r);
        long end = SystemClock.elapsedRealtime() + 10_000;
        java.util.List<String> now = opened();
        while (SystemClock.elapsedRealtime() < end && now.size() <= before) { SystemClock.sleep(500); now = opened(); }
        now = now.subList(Math.min(before, now.size()), now.size());
        report("NOTE the link: " + now);
        boolean started = false, refused = false;
        for (String line : now) { started |= line.contains("START") && line.contains("android.intent.action.VIEW") && line.contains("docs.google.com"); refused |= !line.contains("START") && !line.contains("docs.google.com"); }
        check("its link opens in the phone's browser or Sheets", started && !refused, now.toString());
        done();
    }

    @Test public void d_withoutInternetItIsKeptAndWrittenLater() {
        offline = true;
        String r = say("add sales 3000 to my sheet");
        check("kept", r.contains("I've kept sales 3,000") && SheetOutbox.waiting(ctx) == 1 && AutomationStore.find(ctx, SheetOutbox.ID) != null, r);
        check("still offline: stays", !SheetOutbox.flush(ctx) && SheetOutbox.waiting(ctx) == 1, "lost");
        offline = false;
        check("written once the internet is back", SheetOutbox.flush(ctx) && SheetOutbox.waiting(ctx) == 0 && "{Sales=3000}".equals(today.toString()), today.toString());
        done();
    }

    private static boolean shown(String words) {
        android.app.NotificationManager nm = (android.app.NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        for (StatusBarNotification n : nm.getActiveNotifications()) if (String.valueOf(n.getNotification().extras.getCharSequence(android.app.Notification.EXTRA_TITLE)).contains(words)) return true;
        return false;
    }

    @Test public void e_theReminderAsksAndFills() {
        String r = say("remind me to fill the sheet every day", "9 pm");
        check("asks the time and sets it", r.contains("What time") && r.contains("every day at 9:00 PM"), r);
        JSONObject item = AutomationStore.find(ctx, "sheet-" + ID);
        assertNotNull(item);
        check("rings daily at 21:00", "daily".equals(item.optString("repeat")) && "21:00".equals(item.optString("clock")), item.toString());
        r = say("when is my sheet reminder");
        check("says when", r.contains("9:00 PM"), r);
        // its alarm rings
        spoken.clear();
        synchronized (answers) { answers.clear(); answers.add("sales 800 expenses 100 notes rainy day"); }
        new ReminderReceiver().onReceive(ctx, new Intent(AutomationStore.ACTION_FIRE).putExtra("id", "sheet-" + ID));
        SystemClock.sleep(600);
        boolean there = shown("Time to fill the Practice sheet");
        if (!DailyBriefing.quietToSpeak(ctx)) { // a silent virtual phone: the tap on the notification asks instead
            check("the notification waits", there, "no notification");
            WakeWordService s = WakeWordService.running();
            s.main.post(() -> s.automations.runNow(new VoiceCommand(VoiceCommand.Type.INFO, SheetWords.TARGET, "due|#" + ID + "|"), 0, false));
            SystemClock.sleep(400);
        }
        ended(60_000);
        r = String.join(" | ", new ArrayList<>(spoken));
        report("reminder: " + r);
        check("the reminder asks and writes", r.contains("time to fill the Practice sheet") && "{Expenses=100, Notes=Rainy day, Sales=800}".equals(today.toString()), r + " " + today);
        SystemClock.sleep(500);
        check("the notification goes when it is filled", !shown("Time to fill the Practice sheet"), "still there");
        check("tomorrow again", AutomationStore.find(ctx, "sheet-" + ID) != null, "gone");
        r = say("stop the sheet reminder");
        check("stops", r.contains("no more sheet reminders") && AutomationStore.find(ctx, "sheet-" + ID) == null, r);
        done();
    }

    @Test public void f_aSharedLinkIsTaken() {
        SheetBook.remove(ctx, ID);
        ctx.startActivity(new Intent(ctx, MainActivity.class).setAction(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, URL).putExtra(Intent.EXTRA_SUBJECT, "Practice").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        long end = SystemClock.elapsedRealtime() + 15000;
        while (SystemClock.elapsedRealtime() < end && (SheetBook.byId(ctx, ID) == null || SheetBook.byId(ctx, ID).columns.isEmpty())) SystemClock.sleep(250);
        SheetBook.Sheet s = SheetBook.byId(ctx, ID);
        check("the sheet is kept with its columns", s != null && s.columns.size() == 4 && "Practice".equals(s.name), s == null ? "no sheet" : s.name + " " + s.columns.size());
        check("the Google Sheets page shows", shell("dumpsys activity activities").contains("SheetSetupActivity"), "not shown");
        shell("input keyevent KEYCODE_HOME");
        done();
    }

    @Test public void g_notConnectedYet() {
        SheetBook.disconnect(ctx);
        String r = say("fill the sheet");
        check("says what is needed once", r.contains("Google sheet helper once") && jobs.isEmpty(), r);
        shell("input keyevent KEYCODE_HOME");
        done();
    }
}
