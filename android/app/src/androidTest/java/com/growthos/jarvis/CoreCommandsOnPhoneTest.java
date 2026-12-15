package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * On a (virtual) phone, with Android's own regular-expression engine (it is not the one the plain-Java tests use):
 * everyday commands are understood the same way, and the phone has an app for each of them.
 */
@RunWith(AndroidJUnit4.class)
public class CoreCommandsOnPhoneTest {
    private final Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();

    private static String said(String s) { VoiceCommand c = VoiceCommand.parse(s); return c.type + " " + c.target + " " + c.message; }

    @Test public void everydayCommandsAreUnderstood() {
        assertEquals("ALARM 06:00 ", said("set an alarm for 6 am"));
        assertEquals("TORCH on ", said("turn on the torch"));
        assertEquals("OPEN_APP settings ", said("open settings"));
        assertEquals("TAP sign in ", said("click on sign in"));
        assertEquals("CLOSE_APP whatsapp ", said("whatsapp band karo"));
        assertEquals("CLOSE_APP whatsapp ", said("close whatsapp"));
        assertEquals("CALL_CONTROL end ", said("call cut karo"));
        assertEquals("TOGGLE wifi off", said("wifi band karo"));
        assertEquals("REMINDER +600 call mom", said("remind me in 10 minutes to call mom"));
        assertEquals("INFO voice13:aloud_on ", said("read my messages aloud"));
        assertEquals("CALL ravi ", said("ravi ko call karo"));
        assertEquals("ALARM 06:00 daily", said("set an alarm for 6 every day"));
        assertEquals("MEDIA pause ", said("pause karo"));
        assertEquals("REMINDER +600 reminder", said("remind me in 10 minutes"));
        assertEquals("SEND_MESSAGE someone ", said("send a message"));
        assertEquals("TYPE  hello", said("hello likho"));
        assertEquals("INFO moto14:busy " + BusyReply.DEFAULT, said("busy hoon bolo"));
        assertEquals("INFO moto14:lang hi", said("speak in hindi"));
    }

    @Test public void thePhoneHasAnAppForEachJob() {
        PackageManager pm = ctx.getPackageManager();
        assertNotNull("no clock app takes alarms", PhoneActions.alarm(6, 0).resolveActivity(pm));
        Intent daily = PhoneActions.alarm(6, 0, "daily");
        assertNotNull("no clock app takes repeating alarms", daily.resolveActivity(pm));
        assertEquals(7, daily.getIntegerArrayListExtra(android.provider.AlarmClock.EXTRA_DAYS).size());
        assertEquals(5, PhoneActions.alarm(7, 0, "weekdays").getIntegerArrayListExtra(android.provider.AlarmClock.EXTRA_DAYS).size());
        assertNotNull("no settings app", new Intent(android.provider.Settings.ACTION_SETTINGS).resolveActivity(pm));
    }

    @Test public void quickPhoneQuestionsAreAnsweredFromThePhone() {
        assertTrue(PhoneStatus14.answer(ctx, "ram"), PhoneStatus14.answer(ctx, "ram").contains("GB of"));
        assertTrue(PhoneStatus14.answer(ctx, "version").startsWith("Boss, this phone runs Android "));
        assertTrue(PhoneStatus14.answer(ctx, "model").startsWith("Boss, this is a "));
        assertTrue(PhoneStatus14.answer(ctx, "net").startsWith("Boss, "));
        for (String w : new String[] {"sound", "dnd", "brightness", "chargetime", "slow", "heat", "bluetooth", "location"}) assertTrue(w, PhoneStatus14.answer(ctx, w).startsWith("Boss, "));
        assertTrue(ContactNumber.answer(ctx, "zzqx nobody").startsWith("Boss, ")); // reads contacts on the phone without crashing
        FlipToSilence.ringing(ctx); // the motion sensor turns on for a ringing call and off again cleanly
        FlipToSilence.stopped(ctx);
        ChopTorch.set(ctx, true); // the chop watch starts and stops cleanly (no torch needed on a virtual phone)
        ChopTorch.set(ctx, false);
        TwistCamera.set(ctx, true); // the twist watch starts and stops cleanly, or says the phone has no turning sensor
        TwistCamera.set(ctx, false);
        assertTrue(MotoGestures.words(WakeWordService.prefs(ctx)).contains("chop for torch is off"));
        FlipForDnd.set(ctx, true); assertTrue(WakeWordService.prefs(ctx).getBoolean(FlipForDnd.KEY, false));
        FlipForDnd.set(ctx, false); assertTrue(MotoGestures.words(WakeWordService.prefs(ctx)).contains("flip for do not disturb is off"));
        String next = Extras.nextAlarmClock(ctx); // the phone's next alarm, or none
        assertTrue(next == null || next.matches("\\d{1,2}:\\d{2} [ap]m"));
        assertTrue(PhoneActions.torchLevel(ctx, false).startsWith("Boss") || PhoneActions.torchLevel(ctx, false).startsWith("Torch"));
        PhoneActions.torch(ctx, false);
    }

    @Test public void manyPhrasesNeverCrash() {
        String[] all = {"hey jarvis what's the time", "volume full karo", "kal subah 7 baje alarm laga do", "ravi ko message karo ki main aa raha hoon",
            "repu udayam 7 ki alarm pettu", "remind me in an hour and a half to stretch", "emi for 5 lakh at 9 percent for 3 years",
            "copy this and paste it in whatsapp", "open youtube and search believer", "play believer on youtube", "book a cab to the airport on uber",
            "what's 15 percent of 2400", "how many days until christmas", "call 99999999999999999999", "", "   ", "😀", "स्टॉप"};
        for (String s : all) assertNotNull(s, VoiceCommand.parse(s));
        assertTrue(true);
    }

    @Test public void aOneTimeAutomationIsSavedOnTheAlarmAndCanBeRemoved() throws Exception {
        Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();
        org.json.JSONObject a = Automations.add(ctx, "once:in:3600", java.util.Collections.singletonList("turn off wifi"));
        assertNotNull(a);
        String id = a.getString("id");
        assertTrue(a.getString("trigger").startsWith("once:"));
        assertNotNull(Automations.find(ctx, id));
        assertNotNull(AutomationStore.find(ctx, "auto-" + id));
        assertTrue(Automations.describe(a.getString("trigger")).startsWith("once at "));
        Automations.remove(ctx, id);
        assertTrue(Automations.find(ctx, id) == null);
        assertTrue(AutomationStore.find(ctx, "auto-" + id) == null);
    }

    @Test public void aOneTimeAutomationAtAClockTimeIsSavedForTheNextTimeThatComes() throws Exception {
        Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();
        long before = System.currentTimeMillis();
        org.json.JSONObject a = Automations.add(ctx, "once:at:10:00:either", java.util.Collections.singletonList("turn on do not disturb"));
        assertNotNull(a);
        String id = a.getString("id");
        long at = Long.parseLong(a.getString("trigger").substring(5));
        assertTrue(at > before && at <= before + 12 * 3600_000L + 60_000L); // 10 AM or 10 PM, whichever comes first
        assertNotNull(AutomationStore.find(ctx, "auto-" + id));
        Automations.remove(ctx, id);
        assertTrue(Automations.find(ctx, id) == null);
    }

    @Test public void anHourlyReminderStepsOnAndSurvivesARestart() throws Exception {
        Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();
        long now = System.currentTimeMillis();
        String id = "test-every-" + now;
        long first = Intervals.next(now, 60, java.util.TimeZone.getDefault());
        AutomationStore.put(ctx, new org.json.JSONObject().put("id", id).put("text", "drink water").put("at", first).put("repeat", "every:60").put("createdAt", now));
        org.json.JSONObject saved = AutomationStore.find(ctx, id);
        assertNotNull(saved);
        assertEquals("every:60", saved.getString("repeat"));
        AutomationStore.afterFire(ctx, id); // as when it rings: it stays and moves on, never removed
        org.json.JSONObject after = AutomationStore.find(ctx, id);
        assertNotNull(after);
        assertTrue(after.getLong("at") > first);
        AutomationStore.rescheduleAll(ctx); // as after a restart: still there
        assertNotNull(AutomationStore.find(ctx, id));
        AutomationStore.remove(ctx, id);
        assertTrue(AutomationStore.find(ctx, id) == null);
    }
}
