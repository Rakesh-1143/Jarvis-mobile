package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

/**
 * Reading messages and notifications, controlling songs, questions about the phone, settings switches and longer
 * three-step chains, plus reminders, timers and alarms said without their time (Jarvis asks "When should I remind
 * you, Boss?" and finishes with the answer), through the same steps as {@link IndianPhrasingsProbeTest#route}.
 * <p>
 * Expectations are written as in {@link VoiceAccuracy5ProbeTest}; "ASK:REMINDER_WHEN" means Jarvis asks when.
 */
public class VoiceAccuracy7ProbeTest {

    static final String[][] SAID = {
            // a reminder with what but no when: ask when, never guess a time
            {"remind me to buy milk", "ASK:REMINDER_WHEN"},
            {"remind me about the meeting", "ASK:REMINDER_WHEN"},
            {"remind me to call mom", "ASK:REMINDER_WHEN"},
            {"remind me to take my medicine", "ASK:REMINDER_WHEN"},
            {"set a reminder to pay the bill", "ASK:REMINDER_WHEN"},
            {"set a reminder for the dentist", "ASK:REMINDER_WHEN"},
            {"remind me to water the plants", "ASK:REMINDER_WHEN"},
            {"please remind me to book the tickets", "ASK:REMINDER_WHEN"},
            {"can you remind me to submit the form", "ASK:REMINDER_WHEN"},
            {"don't let me forget to buy eggs", "ASK:REMINDER_WHEN"},
            {"remind me of the meeting", "ASK:REMINDER_WHEN"},
            {"mujhe yaad dilana ki doodh lana hai", "ASK:REMINDER_WHEN"},
            {"yaad dilana ki dawai leni hai", "ASK:REMINDER_WHEN"},
            {"doodh lana hai yaad dila dena", "ASK:REMINDER_WHEN"},
            {"mujhe bill bharna yaad dilana", "ASK:REMINDER_WHEN"},
            {"yaad dila dena ki mummy ko call karna hai", "ASK:REMINDER_WHEN"},
            // a timer, alarm or reminder with nothing said yet: ask
            {"set a timer for", "ASK:TIMER"},
            {"set an alarm for", "ASK:ALARM"},
            {"remind me to", "ASK:REMINDER"},
            {"i need a timer", "ASK:TIMER"},
            {"set a countdown timer", "ASK:TIMER"},
            {"can you set an alarm for me", "ASK:ALARM"},
            {"mujhe ek alarm lagana hai", "ASK:ALARM"},
            {"mujhe yaad dila dena", "ASK:REMINDER"},
            {"timer chalu karo", "ASK:TIMER"},
            {"alarm set karo", "ASK:ALARM"},
            // the time said: done at once
            {"remind me at 5 pm to buy milk", "REMINDER:17:00"},
            {"remind me tonight to call mom", "REMINDER:20:00"},
            {"remind me to buy milk in 10 minutes", "REMINDER:+600"},
            // messages and notifications
            {"read my last whatsapp message", "READ_NOTIFICATIONS:whatsapp"},
            {"read the last message", "READ_NOTIFICATIONS"},
            {"read my latest message", "READ_NOTIFICATIONS"},
            {"what was the last message", "READ_NOTIFICATIONS"},
            {"who messaged me", "READ_NOTIFICATIONS"},
            {"who texted me", "READ_NOTIFICATIONS"},
            {"any new whatsapp messages", "READ_NOTIFICATIONS:whatsapp"},
            {"did anyone message me", "READ_NOTIFICATIONS"},
            {"has anyone messaged me", "READ_NOTIFICATIONS"},
            {"did i get any messages", "READ_NOTIFICATIONS"},
            {"what messages did i get", "READ_NOTIFICATIONS"},
            {"read my sms", "READ_NOTIFICATIONS:sms"},
            {"read my unread messages", "READ_NOTIFICATIONS"},
            {"what did papa say", "MESSAGES_FROM:papa"},
            {"what did priya send", "MESSAGES_FROM:priya"},
            {"did mom reply", "MESSAGES_FROM:mom"},
            {"has rahul replied", "MESSAGES_FROM:rahul"},
            {"has priya messaged", "MESSAGES_FROM:priya"},
            {"did papa text me", "MESSAGES_FROM:papa"},
            {"what did amma text me", "MESSAGES_FROM:amma"},
            {"what did the last notification say", "READ_NOTIFICATIONS"},
            {"read my latest notification", "READ_NOTIFICATIONS"},
            {"read out my notifications", "READ_NOTIFICATIONS"},
            {"what's new on my phone", "READ_NOTIFICATIONS"},
            {"mummy ka message padho", "MESSAGES_FROM:mummy"},
            {"naye messages batao", "READ_NOTIFICATIONS"},
            {"kisne message kiya", "READ_NOTIFICATIONS"},
            {"kiska message aaya", "READ_NOTIFICATIONS"},
            {"papa ne kya likha", "MESSAGES_FROM:papa"},
            // songs and videos
            {"pause it", "MEDIA:pause"},
            {"pause the video", "MEDIA:pause"},
            {"hold the music", "MEDIA:pause"},
            {"continue playing", "MEDIA:play"},
            {"play the next song", "MEDIA:next"},
            {"skip to the next track", "MEDIA:next"},
            {"previous track", "MEDIA:previous"},
            {"go back a song", "MEDIA:previous"},
            {"last song", "MEDIA:previous"},
            {"turn it up", "VOLUME:up"},
            {"make it quieter", "VOLUME:down"},
            {"bit softer", "VOLUME:down"},
            {"a bit louder", "VOLUME:up"},
            {"set the volume to 30 percent", "VOLUME_SET:30"},
            {"play that again", "INFO:repeat_song:one"},
            {"replay that song", "INFO:repeat_song:one | MEDIA:restart"},
            {"start the song again", "INFO:repeat_song:one | MEDIA:restart"},
            {"gaana dobara chalao", "INFO:repeat_song:one | MEDIA:restart"},
            {"song dobara lagao", "INFO:repeat_song:one | MEDIA:restart"},
            {"restart the song", "MEDIA:restart"},
            {"stop playing", "MEDIA:pause"},
            {"music roko", "MEDIA:pause"},
            {"agla gaana", "MEDIA:next"},
            {"pichla gaana", "MEDIA:previous"},
            {"volume thoda aur badhao", "VOLUME:up"},
            // questions about the phone
            {"battery kitna bacha hai", "BATTERY"},
            {"how much charge do i have", "BATTERY"},
            {"phone charge ho raha hai kya", "BATTERY"},
            {"am i connected to the internet", "INFO:moto14:status"},
            {"am i on mobile data", "INFO:moto14:status"},
            {"am i on wifi or data", "INFO:moto14:status"},
            {"which wifi am i on", "INFO:moto14:status"},
            {"network kaisa hai", "INFO:moto14:status"},
            {"is my bluetooth on", "INFO:moto14:status"},
            {"is do not disturb on", "INFO:moto14:status"},
            {"what time is my next alarm", "NEXT_ALARM | INFO:daily12:alarm_in"},
            {"when will my alarm go off", "NEXT_ALARM | INFO:daily12:alarm_in"},
            {"kal ka alarm kitne baje hai", "NEXT_ALARM | INFO:daily12:alarm_in"},
            {"did i set an alarm", "NEXT_ALARM | INFO:daily12:alarm_in"},
            {"koi alarm laga hai kya", "NEXT_ALARM | INFO:daily12:alarm_in"},
            {"is there an alarm set", "NEXT_ALARM | INFO:daily12:alarm_in"},
            {"kitna storage bacha hai", "INFO:storage"},
            // settings: a switch the app can't flip itself opens its page (Toggles), never flips it unseen
            {"switch on dark mode", "TOGGLE:dark mode"},
            {"switch to dark mode", "TOGGLE:dark mode"},
            {"make it dark mode", "TOGGLE:dark mode"},
            {"switch to light mode", "TOGGLE:dark mode"},
            {"auto rotate band karo", "ROTATE:off"},
            {"rotation lock karo", "ROTATE:off"},
            {"rotation lock on", "ROTATE:off"},
            {"rotation lock off", "ROTATE:on"},
            {"lock the rotation", "ROTATE:off"},
            {"switch on mobile hotspot", "TOGGLE:hotspot"},
            {"turn off mobile hotspot", "TOGGLE:hotspot"},
            {"share my internet", "TOGGLE:hotspot"},
            {"hotspot band karo", "TOGGLE:hotspot"},
            {"put the phone in airplane mode", "TOGGLE:airplane mode"},
            {"go into airplane mode", "TOGGLE:airplane mode"},
            {"turn on airplane", "TOGGLE:airplane mode"},
            {"airplane mode", "SETTINGS:airplane mode"},
            {"flight mode", "SETTINGS:airplane mode"},
            {"flight mode band karo", "TOGGLE:airplane mode"},
            {"do not disturb for 2 hours", "QUIET_FOR:dnd"},
            {"don't disturb me for an hour", "QUIET_FOR:dnd"},
            {"dnd 1 ghante ke liye", "QUIET_FOR:dnd"},
            {"1 ghante ke liye dnd laga do", "QUIET_FOR:dnd"},
            {"aadhe ghante ke liye dnd on karo", "QUIET_FOR:dnd"},
            {"2 ghante ke liye phone silent kar do", "QUIET_FOR:silent"},
            {"disable do not disturb", "DND:off"},
            {"put it on vibrate", "RINGER:vibrate"},
            {"vibrate on", "RINGER:vibrate"},
            {"sound on karo", "RINGER:normal"},
            {"battery saver band karo", "TOGGLE:battery saver"},
            {"gps on karo", "TOGGLE:location"},
            {"turn on blue light filter", "TOGGLE:night light"},
            {"dim the screen", "BRIGHTNESS:down"},
            {"brightness to half", "BRIGHTNESS:set:50"},
            // three steps and more
            {"turn off wifi, turn on bluetooth and set volume to 50", "TOGGLE:wifi + TOGGLE:bluetooth + VOLUME_SET:50"},
            {"turn on wifi, open youtube and play lofi", "TOGGLE:wifi + OPEN_APP:youtube + SEARCH:youtube | TOGGLE:wifi + SEARCH:youtube"},
            {"turn off bluetooth, turn on torch and set brightness to 30", "TOGGLE:bluetooth + TORCH:on + BRIGHTNESS:set:30"},
            {"wifi band karo, bluetooth chalu karo aur volume 50 karo", "TOGGLE:wifi + TOGGLE:bluetooth + VOLUME_SET:50"},
            {"mute the phone, turn on dnd and set an alarm for 6 am", "RINGER:silent + DND:on + ALARM:06:00"},
            {"turn on hotspot, turn off wifi and lock the phone", "TOGGLE:hotspot + TOGGLE:wifi + LOCK"},
            {"set volume to 30, brightness to 70 and turn on dark mode", "VOLUME_SET:30 + BRIGHTNESS:set:70 + TOGGLE:dark mode"},
            {"turn off torch and bluetooth and wifi", "TORCH:off + TOGGLE:bluetooth + TOGGLE:wifi"},
            {"call mom then message dad i am coming and then set a timer for 5 minutes", "CALL:mom + SEND_MESSAGE:dad + TIMER:300"},
            {"turn on wifi, message rahul i will be late and lock the phone", "TOGGLE:wifi + SEND_MESSAGE:rahul + LOCK"},
            {"turn off wifi then turn on bluetooth then set volume to 50", "TOGGLE:wifi + TOGGLE:bluetooth + VOLUME_SET:50"},
            {"wifi on karo phir bluetooth off karo aur brightness 50 karo", "TOGGLE:wifi + TOGGLE:bluetooth + BRIGHTNESS:set:50"},
            {"volume 50 kar do, brightness kam kar do aur dark mode on kar do", "VOLUME_SET:50 + BRIGHTNESS:down + TOGGLE:dark mode"},
            {"turn off wifi and bluetooth and turn on airplane mode", "TOGGLE:wifi + TOGGLE:bluetooth + TOGGLE:airplane mode"},
            {"turn on hotspot, then turn off bluetooth and after that lock the phone", "TOGGLE:hotspot + TOGGLE:bluetooth + LOCK"},
            {"turn on wifi and after that open youtube", "TOGGLE:wifi + OPEN_APP:youtube"},
            {"call papa, then turn on dnd and then set a timer for 10 minutes", "CALL:papa + DND:on + TIMER:600"},
            {"turn on dark mode and auto rotate off and brightness to 30", "TOGGLE:dark mode + ROTATE:off + BRIGHTNESS:set:30"},
            {"pause the music and turn off bluetooth and set an alarm for 7", "MEDIA:pause + TOGGLE:bluetooth + ALARM:07:00"},
            {"next song and volume up and turn on torch", "MEDIA:next + VOLUME:up + TORCH:on"},
            {"battery kitni hai aur wifi on hai kya", "BATTERY + INFO:moto14:status"},
            {"message mom good night, set an alarm for 6 and turn on dnd", "SEND_MESSAGE:mom + ALARM:06:00 + DND:on"},
            {"turn on location, open uber and book a ride to office", "TOGGLE:location + OPEN_APP:uber + RIDE"},
            {"increase brightness, decrease volume and turn on night light", "BRIGHTNESS:up + VOLUME:down + TOGGLE:night light"},
            {"take a screenshot, go home and turn off wifi", "SCREENSHOT + HOME + TOGGLE:wifi"},
            {"set an alarm for 7 am, turn on dnd and lock the phone", "ALARM:07:00 + DND:on + LOCK"},
            {"torch on karo, volume full karo aur wifi band karo", "TORCH:on + VOLUME:max + TOGGLE:wifi"},
            {"turn on wifi, bluetooth and airplane mode", "TOGGLE:wifi + TOGGLE:bluetooth + TOGGLE:airplane mode"},
            {"turn on bluetooth and airplane mode", "TOGGLE:bluetooth + TOGGLE:airplane mode"},
    };

    static List<String> wrong() {
        List<String> wrong = new ArrayList<>();
        for (String[] s : SAID) {
            if (fits(s[0], s[1])) continue;
            wrong.add(s[0] + "  =>  " + IndianPhrasingsProbeTest.shown(IndianPhrasingsProbeTest.route(s[0])) + "  ask=" + AskMissing.bare(s[0]) + "   (want " + s[1] + ")");
        }
        return wrong;
    }

    /** Like {@link VoiceAccuracy5ProbeTest#fits}; a value after "INFO:" may itself hold a colon ("INFO:repeat_song:one"). */
    static boolean fits(String said, String expected) {
        for (String one : expected.split(" \\| ")) {
            if (one.startsWith("INFO:") && !one.contains(" + ")) {
                List<VoiceCommand> got = IndianPhrasingsProbeTest.route(said);
                if (VoiceAccuracy4ProbeTest.agentGoal(said) == null && got.size() == 1 && got.get(0).type == VoiceCommand.Type.INFO
                        && (got.get(0).target + ":").startsWith(one.substring(5) + ":")) return true;
                continue;
            }
            if (VoiceAccuracy5ProbeTest.fits(said, one)) return true;
        }
        return false;
    }

    @Test
    public void everyPhrasingLandsOnTheRightCommand() {
        assertTrue("at least 120 phrasings", SAID.length >= 120);
        List<String> wrong = wrong();
        assertEquals(wrong.size() + " of " + SAID.length + " routed wrong:\n" + String.join("\n", wrong), 0, wrong.size());
    }

    /** Asks "When should I remind you, Boss?" and the answer finishes the reminder with the owner's own words for what. */
    @Test
    public void aReminderWithoutATimeAsksWhenAndFinishesWithTheAnswer() {
        assertEquals("When should I remind you, Boss?", AskMissing.question(AskMissing.Kind.REMINDER_WHEN));
        assertReminder("remind me to buy milk", "at 5 pm", VoiceCommand.Type.REMINDER, "17:00", "buy milk");
        assertReminder("remind me to buy milk", "in 10 minutes", VoiceCommand.Type.REMINDER, "+600", "buy milk");
        assertReminder("remind me to buy milk", "tomorrow morning", VoiceCommand.Type.REMINDER_PLAN, "tomorrow 08:00", "buy milk");
        assertReminder("remind me about the meeting", "at 3 pm", VoiceCommand.Type.REMINDER, "15:00", "the meeting");
        assertReminder("don't let me forget to buy eggs", "in an hour", VoiceCommand.Type.REMINDER, "+3600", "buy eggs");
        assertReminder("remind me to take my medicine", "every day at 9 pm", VoiceCommand.Type.REMINDER_PLAN, "daily 21:00", "take my medicine");
        assertReminder("mujhe yaad dilana ki doodh lana hai", "shaam 6 baje", VoiceCommand.Type.REMINDER, "18:00", "doodh lana hai");
        assertReminder("doodh lana hai yaad dila dena", "kal subah 8 baje", VoiceCommand.Type.REMINDER_PLAN, "tomorrow 08:00", "doodh lana hai");
        assertReminder("yaad dila dena ki mummy ko call karna hai", "2 ghante baad", VoiceCommand.Type.REMINDER, "+7200", "mummy ko call karna hai");
        // The owner says it all again: used as said.
        assertEquals("remind me at 6 pm to call mom", AskMissing.complete(AskMissing.Kind.REMINDER_WHEN, "remind me to call mom", "remind me at 6 pm to call mom"));
        // No, silence, a sound: nothing is set (Conversation asks once more or ends).
        for (String no : new String[]{"no", "never mind", "hmm", "", null})
            assertNull(no, AskMissing.complete(AskMissing.Kind.REMINDER_WHEN, "remind me to call mom", no));
        // A time already said, or nothing to be reminded of: not this question.
        for (String not : new String[]{"remind me at 7 to call amma", "remind me to buy milk at 5 pm", "remind me later", "remind me about it", "kal 5 baje meeting yaad dilana", "what is a reminder"})
            assertTrue(not, AskMissing.bare(not) != AskMissing.Kind.REMINDER_WHEN);
        // A timer or alarm with nothing said yet asks, and the answer finishes it.
        assertEquals(AskMissing.Kind.TIMER, AskMissing.bare("set a timer for"));
        assertEquals("set a timer for 5 minutes", AskMissing.complete(AskMissing.Kind.TIMER, "set a timer for", "5 minutes"));
        assertEquals(VoiceCommand.Type.TIMER, VoiceCommand.parse(AskMissing.complete(AskMissing.Kind.TIMER, "i need a timer", "10 minutes")).type);
        assertEquals(VoiceCommand.Type.ALARM, VoiceCommand.parse(AskMissing.complete(AskMissing.Kind.ALARM, "can you set an alarm for me", "6 30 am")).type);
    }

    private static void assertReminder(String said, String answer, VoiceCommand.Type type, String when, String what) {
        assertEquals(said, AskMissing.Kind.REMINDER_WHEN, AskMissing.bare(said));
        String whole = AskMissing.complete(AskMissing.Kind.REMINDER_WHEN, said, answer);
        VoiceCommand c = VoiceCommand.parse(whole);
        assertEquals(said + " / " + answer + " => " + whole, type, c.type);
        assertEquals(said + " / " + answer, when, c.target);
        assertEquals(said + " / " + answer, what, c.message);
    }

    /** A bare "airplane mode" opens its page; in a list it takes the verb said before it, never its page. */
    @Test
    public void aSwitchNamedAloneOpensItsPageButInAListSharesTheVerb() {
        assertEquals(VoiceCommand.Type.SETTINGS, VoiceCommand.parse("airplane mode").type);
        List<VoiceCommand> got = IndianPhrasingsProbeTest.route("turn off wifi, bluetooth and airplane mode");
        assertEquals(3, got.size());
        assertEquals("off", got.get(2).message);
        assertEquals("airplane mode", got.get(2).target);
    }

    /** Messages keep their words in a chain, and a call or message stays one (it still asks first). */
    @Test
    public void chainsKeepMessageWordsAndAskFirst() {
        List<VoiceCommand> got = IndianPhrasingsProbeTest.route("turn on wifi, message rahul i will be late and lock the phone");
        assertEquals(VoiceCommand.Type.SEND_MESSAGE, got.get(1).type);
        assertEquals("i will be late", got.get(1).message);
        assertTrue(AgentRules.sensitive("send a message to rahul"));
        // "messages from anyone" names nobody: it reads the notifications instead of looking for a contact "anyone".
        assertEquals(VoiceCommand.Type.READ_NOTIFICATIONS, VoiceCommand.parse("did anyone message me").type);
    }

    @Test
    public void noneRepeatsAnEarlierProbe() {
        java.util.Set<String> earlier = new java.util.HashSet<>();
        for (String[][] list : Arrays.asList(IndianPhrasingsProbeTest.SAID, VoiceAccuracy4ProbeTest.SAID, VoiceAccuracy5ProbeTest.SAID, VoiceAccuracy6ProbeTest.SAID))
            for (String[] s : list) earlier.add(s[0]);
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String[] s : SAID) {
            assertTrue("already in an earlier probe: " + s[0], !earlier.contains(s[0]));
            assertTrue("said twice: " + s[0], seen.add(s[0]));
        }
    }
}
