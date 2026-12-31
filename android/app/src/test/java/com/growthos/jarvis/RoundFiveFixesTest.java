package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.content.pm.PackageManager;
import android.speech.SpeechRecognizer;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.json.JSONObject;
import org.junit.Test;

/** Round five: the reminder that just rang, notification reconnects, listening errors, "reply to NAME words". */
public class RoundFiveFixesTest {
    private static String said(String text) {
        VoiceCommand c = VoiceCommand.parse(text);
        return c.type + " [" + c.target + "] [" + c.message + "]";
    }

    private static String source(String rel) throws Exception {
        for (String root : new String[]{"src/main/", "app/src/main/", "android/app/src/main/"}) {
            File f = new File(root + rel);
            if (f.exists()) return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
        }
        throw new AssertionError("not found: " + rel);
    }

    private static JSONObject reminder(String id, String text, long at, String repeat) throws Exception {
        return new JSONObject().put("id", id).put("text", text).put("at", at).put("repeat", repeat);
    }

    // ---------- 1. "stop / dismiss / snooze the reminder" ----------

    @Test public void stopDismissSnoozeMeanTheReminderThatRang() {
        for (String t : new String[]{"stop the reminder", "stop reminder", "dismiss the reminder", "stop my reminder", "silence the reminder", "turn off the reminder"})
            assertEquals(t, "REMINDER_DELETE [] [rang:dismiss]", said(t));
        int snooze = (int) (ReminderReceiver.SNOOZE_MS / 60_000L);
        assertEquals("REMINDER_DELETE [] [rang:snooze:" + snooze + "]", said("snooze the reminder"));
        assertEquals("REMINDER_DELETE [] [rang:snooze:" + snooze + "]", said("snooze reminder"));
        assertEquals("REMINDER_DELETE [] [rang:snooze:5]", said("snooze the reminder for 5 minutes"));
        assertEquals("REMINDER_DELETE [] [rang:delete]", said("delete the reminder"));
        assertEquals("REMINDER_DELETE [] [rang:delete]", said("cancel that reminder"));
    }

    @Test public void plainStopAndStopRemindersAreUnchanged() {
        assertEquals("CANCEL [] []", said("stop"));
        // "stop reminders" only silences one that is ringing; it never deletes.
        assertEquals("REMINDER_DELETE [] [rang:quiet]", said("stop reminders"));
        assertEquals("REMINDER_DELETE [] [rang:quiet]", said("stop the reminders"));
        assertFalse(said("stop all reminders").contains("delete"));
        assertFalse(said("stop all reminders").endsWith("[all]"));
        assertEquals("REMINDER_DELETE [] [all]", said("delete all reminders"));
        assertNull(Reminders.thisOne("snooze the reminder for 500 minutes"));
        assertNull(Reminders.thisOne("delete the reminders"));
    }

    @Test public void vagueTargetsNameNoReminder() {
        for (String t : new String[]{"", "the", "my", "this", "that", "it", "this one", "the reminder"}) assertTrue(t, Reminders.vague(t));
        assertTrue(Reminders.vague(null));
        assertFalse(Reminders.vague("call ravi"));
    }

    @Test public void theOneThatRangIsTheNewestShownInFifteenMinutes() {
        long now = 100_000_000L;
        assertEquals(1, Reminders.justRang(new long[]{now - 10 * 60_000L, now - 2 * 60_000L}, now));
        assertEquals(-1, Reminders.justRang(new long[]{now - 16 * 60_000L}, now));
        assertEquals(-1, Reminders.justRang(new long[0], now));
        assertEquals("call ravi", Reminders.shownText("call ravi (This was due at 9:00 AM but couldn't be shown on time.)"));
        assertEquals("", Reminders.shownText(null));
    }

    @Test public void aGuessIsTheOneDueNearNowOrTheOnlyOne() throws Exception {
        long now = 100_000_000L;
        JSONObject soon = reminder("a", "call ravi", now + 5 * 60_000L, "none"), later = reminder("b", "pay rent", now + 5 * 3_600_000L, "none"),
                past = reminder("c", "take pills", now - 3 * 60_000L, "daily");
        assertSame(soon, Reminders.guess(Arrays.asList(later, soon), now));
        assertSame(past, Reminders.guess(Arrays.asList(later, soon, past), now));
        assertSame(later, Reminders.guess(Arrays.asList(later), now)); // only one: still asked about by name
        assertNull(Reminders.guess(Arrays.asList(later, reminder("d", "gym", now + 9 * 3_600_000L, "none")), now));
        String ask = Reminders.askWhich(Arrays.asList(later, reminder("d", "gym", now + 9 * 3_600_000L, "none")), now);
        assertTrue(ask, ask.startsWith("Boss, you have 2 reminders: pay rent"));
        assertTrue(ask, ask.endsWith("Which one should I delete?"));
    }

    @Test public void aGuessIsNamedAndOnlyDeletedOnYes() throws Exception {
        String org = source("java/com/growthos/jarvis/OrganizerCommands.java");
        int at = org.indexOf("private void confirmDelete(");
        String confirm = org.substring(at, org.indexOf("\n    }\n", at));
        assertTrue(confirm.contains("\"Delete your reminder \" + Reminders.about(o.optString(\"text\"))"));
        assertTrue(confirm.indexOf("s.listen(") < confirm.indexOf("deleteOne("));
        assertTrue(confirm.contains("if (yes(r)) deleteOne("));
        int one = org.indexOf("private void thisOne(");
        String body = org.substring(one, org.indexOf("\n    }\n", one));
        // With nothing ringing, the guess goes through confirmDelete and never straight to deleteOne.
        String guessed = body.substring(body.indexOf("Reminders.guess("));
        assertTrue(guessed.contains("confirmDelete(")); // the "which one?" answer goes through deletePicked, never straight to deleteOne
        assertFalse(guessed.contains("deleteOne("));
        assertTrue(body.contains("ReminderReceiver.snoozed("));
    }

    // ---------- 2. notification access on, listener not connected ----------

    @Test public void notificationWordsDontContradictSetup() throws Exception {
        assertEquals("Boss, turn on notification reading under Basics to get started in Jarvis setup first.", JarvisNotifications.unavailableWords(false, false, false));
        assertEquals("Boss, reconnecting to your notifications, ask me again in a moment.", JarvisNotifications.unavailableWords(true, false, true));
        assertFalse(JarvisNotifications.unavailableWords(true, false, false).contains("turn on notification reading"));
        assertFalse(JarvisNotifications.unavailableWords(true, true, false).contains("turn on notification reading"));
        String runner = source("java/com/growthos/jarvis/CommandRunner.java");
        assertFalse(runner.contains("\"Boss, turn on notification reading in Jarvis setup first.\""));
        String notes = source("java/com/growthos/jarvis/JarvisNotifications.java");
        assertTrue(notes.contains("requestRebind("));
        assertTrue(source("java/com/growthos/jarvis/Readiness.java").contains("announcing calls"));
    }

    /** Android gave up on the listener: the reconnect has to change something about it without ever switching it off. */
    @Test public void aDroppedNotificationListenerIsWokenWithoutSwitchingItOff() throws Exception {
        int state = PackageManager.COMPONENT_ENABLED_STATE_DEFAULT;
        for (int i = 0; i < 4; i++) {
            int next = JarvisNotifications.otherOn(state);
            assertNotEquals("no change, so Android would not look again", state, next);
            assertTrue(next == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT || next == PackageManager.COMPONENT_ENABLED_STATE_ENABLED);
            state = next;
        }
        String manifest = source("AndroidManifest.xml"), entry = manifest.substring(manifest.indexOf("android:name=\".JarvisNotifications\""));
        assertFalse("\"as installed\" must mean on", entry.substring(0, entry.indexOf('>')).contains("android:enabled"));
        assertTrue(source("java/com/growthos/jarvis/KeepAlive.java").contains("JarvisNotifications.ensureConnected(c)"));
    }

    // ---------- 3. listening errors ----------

    @Test public void listeningErrorsSayWhatToFix() {
        assertEquals("Boss, the microphone is busy with another app.", PhoneRecognizer.errorWords(SpeechRecognizer.ERROR_RECOGNIZER_BUSY, false));
        assertEquals("Boss, I need microphone permission. Open Jarvis setup and allow it under Basics to get started.", PhoneRecognizer.errorWords(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS, true));
        for (int e : new int[]{SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER}) {
            assertTrue(PhoneRecognizer.errorWords(e, true).contains("Use fast listening in Jarvis setup"));
            assertTrue(PhoneRecognizer.errorWords(e, false).contains("Download fast listening in Jarvis setup"));
        }
        assertEquals("Sorry Boss, I didn't catch that.", PhoneRecognizer.errorWords(SpeechRecognizer.ERROR_NO_MATCH, false));
        assertEquals("Sorry Boss, I couldn't listen just now.", PhoneRecognizer.errorWords(SpeechRecognizer.ERROR_CLIENT, false));
    }

    /** Jarvis has the permission, but the recognizer's app has not, or Android keeps the microphone from Jarvis: setup would only say "Allowed". */
    @Test public void aMicrophoneThatIsAllowedInSetupIsNotAskedForAgain() {
        String missing = PhoneRecognizer.errorWords(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS, true);
        assertEquals(missing, PhoneRecognizer.errorWords(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS, true, false));
        String kept = PhoneRecognizer.errorWords(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS, true, true);
        assertFalse(kept, kept.contains("Jarvis setup"));
        assertTrue(kept, kept.contains("Open Jarvis once") && kept.contains("the Google app"));
        assertEquals("Sorry Boss, I didn't catch that.", PhoneRecognizer.errorWords(SpeechRecognizer.ERROR_NO_MATCH, false, true));
        assertEquals("Boss, the microphone is busy with another app.", PhoneRecognizer.errorWords(SpeechRecognizer.ERROR_RECOGNIZER_BUSY, false, true));
    }

    @Test public void theSetupButtonsNamedReallyExist() throws Exception {
        String setup = source("java/com/growthos/jarvis/AssistantSetupActivity.java");
        assertTrue(setup.contains("\"Use fast listening\""));
        assertTrue(setup.contains("\"Download fast listening ("));
    }

    // ---------- 4. "reply to NAME words" ----------

    @Test public void replyToANameThenTheWords() {
        assertEquals("SEND_MESSAGE [ravi] [ok]", said("reply to ravi ok"));
        assertEquals("SEND_MESSAGE [ravi] [i'm coming]", said("reply to ravi I'm coming"));
        assertEquals("SEND_MESSAGE [ravi kumar] [i'm coming]", said("reply to ravi kumar I'm coming"));
        assertEquals("SEND_MESSAGE [amma] [reached home]", said("reply to amma reached home"));
        assertEquals("SEND_MESSAGE [my wife] [ok]", said("reply to my wife ok"));
        assertEquals("SEND_MESSAGE [ravi] [ok]", said("reply to ravi saying ok"));
    }

    @Test public void repliesToTheLastPersonStillWork() {
        assertEquals("REPLY [] [ok]", said("reply to that saying ok"));
        assertEquals("REPLY [] [ok]", said("reply saying ok"));
        assertEquals("REPLY [] [i'll call you later]", said("reply to him saying I'll call you later"));
        assertEquals("REPLY [] [ok see you at 6]", said("reply ok see you at 6"));
        assertEquals("REPLY [] []", said("reply"));
        assertFalse(said("reply to whatsapp").startsWith("SEND_MESSAGE [whatsapp]"));
        assertFalse(said("reply to the last message ok").startsWith("SEND_MESSAGE"));
    }

    @Test public void aNamedReplyIsStillConfirmedBeforeSending() throws Exception {
        String runner = source("java/com/growthos/jarvis/CommandRunner.java");
        int at = runner.indexOf("case SEND_MESSAGE:");
        String branch = runner.substring(at, runner.indexOf("return;\n", runner.indexOf("sendMessage(", at)));
        // still PeopleActions.sendMessage (reads back, "Send it, Boss?"), with the contact the owner said they meant
        assertTrue(branch.contains("s.people.sendMessage(heard, c, guesses)") || branch.contains("s.people.sendMessage(heard, FixLast.preferred(s, c), guesses)"));
    }
}
