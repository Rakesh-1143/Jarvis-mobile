package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.json.JSONObject;
import org.junit.Test;

/** Round five review: typed calls, app pages, sensitive apps, wake switch, reminder stop/delete answers, rebinds. */
public class RoundFiveReviewTest {
    private static String source(String rel) throws Exception {
        for (String root : new String[]{"src/main/", "app/src/main/", "android/app/src/main/"}) {
            File f = new File(root + rel);
            if (f.exists()) return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
        }
        throw new AssertionError("not found: " + rel);
    }

    private static final List<AppMatcher.App> PEOPLE = Arrays.asList(
            new AppMatcher.App("Ravi Kumar", "919000000001", "mobile", true, null),
            new AppMatcher.App("Amma", "919000000008"),
            new AppMatcher.App("Priya Sharma", "919000000003"),
            new AppMatcher.App("Duty Manager", "919000000004"),
            new AppMatcher.App("Bella", "919000000005"));

    private static String[] plan(String typed, boolean contacts, List<AppMatcher.App> people) {
        VoiceCommand c = TypedCommands.allowed(typed);
        if (c == null) return null; // e.g. "call ravi tomorrow" is now a reminder, which typed chat leaves to the chat
        assertEquals(typed, VoiceCommand.Type.CALL, c.type);
        return TypedCommands.callPlan(c.target, contacts, () -> people);
    }

    // ---------- 1. a typed "call ..." is a call only for a number or a contact's whole name ----------

    @Test public void chatAboutCallsIsNotACall() {
        for (String t : new String[]{"Call of Duty tips", "call stack overflow", "call the police", "ring a bell", "call ravi tomorrow",
                "call priya later", "call ravi kumar tips"})
            assertNull(t, plan(t, true, PEOPLE));
    }

    @Test public void realCallsStillDial() {
        assertEquals("919000000008", plan("call amma", true, PEOPLE)[0]);
        assertEquals("919000000001", plan("dial ravi", true, PEOPLE)[0]);
        assertEquals("919000000001", plan("call ravi kumar", true, PEOPLE)[0]);
        assertEquals("919000000003", plan("call priya", true, PEOPLE)[0]);
        assertEquals("9876543210", plan("call 9876543210", false, PEOPLE)[0]);
    }

    @Test public void noContactsPermissionAsksForContactsForNames() {
        // Round 7: a name typed before Contacts is allowed asks for Contacts (then runs again) instead of going to the AI.
        assertArrayEquals(new String[]{null, TypedCommands.NEEDS_CONTACTS}, plan("call amma", false, PEOPLE));
        assertNull(plan("call ravi tomorrow", false, PEOPLE));
        assertNull(plan("call ravi", true, Collections.emptyList()));
    }

    @Test public void sharedNamesAskWhichOnlyForWholeNames() {
        List<AppMatcher.App> two = Arrays.asList(new AppMatcher.App("Ravi Kumar", "1"), new AppMatcher.App("Ravi Teja", "2"));
        String[] p = plan("call ravi", true, two);
        assertNull(p[0]);
        assertTrue(p[1], p[1].contains("Ravi Kumar") && p[1].contains("Ravi Teja"));
        assertNull(plan("call ravi tomorrow", true, two));
    }

    @Test public void wholeNameNeedsEveryWord() {
        AppMatcher.App ravi = PEOPLE.get(0);
        assertTrue(TypedCommands.wholeName("ravi", ravi));
        assertTrue(TypedCommands.wholeName("Ravi Kumar", ravi));
        assertTrue(TypedCommands.wholeName("ravi's mobile number", ravi));
        assertFalse(TypedCommands.wholeName("ravi tomorrow", ravi));
        assertFalse(TypedCommands.wholeName("raavi", ravi));
        assertFalse(TypedCommands.wholeName("ravi", null));
    }

    // ---------- 3. only KALKI's own folder on the host is the app ----------

    @Test public void appPagesAreTheStartFolderOnly() {
        String base = "/Jarvis-mobile/frontend/";
        for (String p : new String[]{"/Jarvis-mobile/frontend/", "/Jarvis-mobile/frontend/index.html", "/Jarvis-mobile/frontend/connectors.html",
                "/Jarvis-mobile/frontend/settings.html", "/Jarvis-mobile/frontend", "/jarvis-mobile/frontend/admin.html"})
            assertTrue(p, MainActivity.inAppPath(base, p));
        for (String p : new String[]{"/other-repo/", "/other-repo/frontend/index.html", "/Jarvis-mobile/beta.html", "/", "/Jarvis-mobile/frontend/../../evil/", null})
            assertFalse(String.valueOf(p), MainActivity.inAppPath(base, p));
        assertTrue(MainActivity.inAppPath("/", "/anything"));
        assertTrue(MainActivity.inAppPath("/index.html", "/settings.html"));
        assertTrue(MainActivity.inAppPath("/Jarvis-mobile", "/Jarvis-mobile/settings.html"));
        assertFalse(MainActivity.inAppPath("/Jarvis-mobile", "/other/"));
    }

    @Test public void bridgesAndLinksUseTheAppPageCheck() throws Exception {
        String m = source("java/com/growthos/jarvis/MainActivity.java");
        assertTrue(m.contains("onAppPage=u!=null&&isAppPage(Uri.parse(u))"));
        assertTrue(m.contains("onAppPage=!mainFrameFailed&&u!=null&&isAppPage(Uri.parse(u))"));
        assertTrue(m.contains("\"https\".equalsIgnoreCase(scheme))&&isAppPage(u))return false;"));
        assertTrue(m.contains("isAppHost(u)&&inAppPath("));
    }

    // ---------- 2. reconnecting switches back to the network and retries once ----------

    @Test public void onlineMeansValidated() throws Exception {
        assertTrue(OfflineView.online(true, true));
        assertFalse(OfflineView.online(true, false));
        assertFalse(OfflineView.online(false, true));
        String m = source("java/com/growthos/jarvis/MainActivity.java");
        assertTrue(m.contains("registerDefaultNetworkCallback"));
        assertTrue(m.contains("unregisterNetworkCallback(netWatch)"));
        assertTrue(m.contains("NET_CAPABILITY_VALIDATED"));
        assertTrue(m.contains("!autoRetried){autoRetried=true;retryLoad();}"));
    }

    // ---------- 4. money and password apps are not opened from the typed chat; one action a second ----------

    @Test public void sensitiveAppsAreRefused() throws Exception {
        // The list itself (PhonePe, Paytm, GPay, banks, trading, password managers) is SafetyRulesTest's: WhatsAppSender
        // needs Android's main looper to load, so here only the wiring is checked.
        assertTrue(TypedCommands.sensitiveApp(null));
        String t = source("java/com/growthos/jarvis/TypedCommands.java");
        assertTrue(t.contains("return pkg == null || WhatsAppSender.blocked(pkg) || WhatsAppSender.payApp(pkg);"));
    }

    @Test public void oneTypedActionPerSecond() throws Exception {
        assertTrue(TypedCommands.turnDue(-TypedCommands.TURN_MS, 0));
        assertFalse(TypedCommands.turnDue(5_000, 5_400));
        assertTrue(TypedCommands.turnDue(5_000, 6_000));
        assertTrue(TypedCommands.turnDue(9_000, 1_000));
        String t = source("java/com/growthos/jarvis/TypedCommands.java");
        assertTrue(t.contains("if (app != null && sensitiveApp(app.packageName)) return handled(\"Open that app yourself, Boss.\");"));
        assertTrue(t.indexOf("sensitiveApp(app.packageName)") < t.indexOf("getLaunchIntentForPackage"));
        assertTrue(t.contains("if (!takeTurn("));
    }

    // ---------- 5. the wake switch shows On only with the microphone allowed ----------

    @Test public void wakeSwitchNeedsTheMic() throws Exception {
        String m = source("java/com/growthos/jarvis/MainActivity.java");
        assertTrue(m.contains("private boolean wakeOn(){return WakeWordService.isEnabled(this)&&hasRecordAudioPermission();}"));
        assertTrue(m.contains("public boolean isWakeWordEnabled(){if(!onAppPage)return false;return wakeOn();}"));
        assertTrue(m.contains("put(\"enabled\",wakeOn())"));
    }

    // ---------- 6. "stop the reminder" with none ringing deletes nothing ----------

    @Test public void stopWithNothingRingingIsNotADeleteQuestion() throws Exception {
        assertEquals("rang:dismiss", Reminders.thisOne("stop the reminder")[1]);
        assertEquals("rang:delete", Reminders.thisOne("delete the reminder")[1]);
        String o = source("java/com/growthos/jarvis/OrganizerCommands.java");
        int stop = o.indexOf("if (!action.equals(\"delete\")) {"), guess = o.indexOf("Reminders.guess(mine, now)");
        assertTrue(stop > 0 && stop < guess);
    }

    // ---------- 7. "which one should I delete?" ----------

    private static JSONObject r(String id, String text) throws Exception { return new JSONObject().put("id", id).put("text", text).put("at", 1L).put("repeat", "none"); }

    @Test public void controlWordsKeepEveryReminder() throws Exception {
        List<JSONObject> rs = Arrays.asList(r("a", "stop by the shop"), r("b", "buy milk"), r("c", "call ravi about the cab"), r("d", "call amma"),
                r("e", "cancel the gym"), r("f", "keep the receipt"));
        for (String no : new String[]{"stop", "cancel", "keep", "keep them", "none", "no", "nothing", "never mind", "Cancel.", "none of them"})
            assertNull(no, Reminders.pick(rs, Collections.singletonList(no)));
        assertNull(Reminders.pick(rs, Arrays.asList("stop", "stop by the shop")));
        assertNull("fits two", Reminders.pick(rs, Collections.singletonList("call")));
        assertSame(rs.get(1), Reminders.pick(rs, Collections.singletonList("milk")));
        assertTrue(Reminders.oneWord("milk"));
        assertTrue(Reminders.oneWord("the milk one"));
        assertSame(rs.get(2), Reminders.pick(rs, Collections.singletonList("call ravi")));
        assertFalse(Reminders.oneWord("call ravi"));
        assertEquals("call ravi", Reminders.pickedBy(rs, Arrays.asList("call", "call ravi")));
        String o = source("java/com/growthos/jarvis/OrganizerCommands.java");
        assertTrue(o.contains("if (one != null && Reminders.oneWord(by)) { confirmDelete(heard, one, now); return; }"));
    }

    // ---------- 8. contacts and apps are read off the main thread ----------

    @Test public void cachesWarmInTheBackground() throws Exception {
        String m = source("java/com/growthos/jarvis/MainActivity.java");
        assertTrue(m.contains("super.onStart();syncAiKey();warmCaches();"));
        assertTrue(m.contains("new Thread(()->{try{LauncherApps.get(app);if(contacts)Contacts.withNumbers(app);}"));
    }

    // ---------- 9. notification listener reconnects at most every 30 seconds ----------

    @Test public void rebindIsThrottled() {
        assertTrue(JarvisNotifications.rebindDue(-JarvisNotifications.REBIND_GAP_MS, 0));
        assertFalse(JarvisNotifications.rebindDue(1_000, 1_000));
        assertFalse(JarvisNotifications.rebindDue(1_000, 30_999));
        assertTrue(JarvisNotifications.rebindDue(1_000, 31_000));
        assertTrue(JarvisNotifications.rebindDue(60_000, 5_000));
    }

    // ---------- 10. "close the reminder" ----------

    @Test public void closeTheReminderIsAReminder() {
        VoiceCommand c = VoiceCommand.parse("close the reminder");
        assertEquals(VoiceCommand.Type.REMINDER_DELETE, c.type);
        assertEquals("rang:dismiss", c.message);
        assertEquals(VoiceCommand.Type.REMINDER_DELETE, VoiceCommand.parse("close my reminder").type);
        VoiceCommand y = VoiceCommand.parse("close youtube");
        assertEquals(VoiceCommand.Type.CLOSE_APP, y.type);
        assertEquals("youtube", y.target);
        assertArrayEquals(new String[]{"CLOSE_APP", ""}, SystemControl.parse("close this app"));
    }
}
