package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

/**
 * More everyday sentences the owner says, through the same steps {@link IndianPhrasingsProbeTest#route} takes (the steps
 * {@link Conversation} takes): filler before several jobs, a bare "make call" or "navigate", corrections said mid-sentence,
 * long polite forms, questions, relative times, Hindi numbers, and jobs for the screen agent.
 * <p>
 * An expectation is written as in {@link IndianPhrasingsProbeTest} ("TYPE" or "TYPE:target", steps joined by " + ", other
 * right answers after " | "), plus:
 * <ul>
 * <li>"ASK:WHO": a call with nobody named, so Jarvis asks "Who should I call?" ({@link PeopleActions#noOneNamed}).</li>
 * <li>"ASK:PLACE" (any {@link AskMissing.Kind}): nothing understood yet, and Jarvis asks for the missing part.</li>
 * <li>"AGENT": the screen agent takes the job when it can run (Jarvis control on and an AI key), the way
 * {@code ScreenAgent.onCommand} picks it before Jarvis's own commands; the agent asks before any tap that books or pays.</li>
 * </ul>
 */
public class VoiceAccuracy4ProbeTest {

    static final String[][] SAID = {
            // filler before several jobs
            {"yaar turn on wifi and bluetooth", "TOGGLE:wifi + TOGGLE:bluetooth"},
            {"bhai open youtube and play lofi", "OPEN_APP:youtube + SEARCH:youtube | SEARCH:youtube"},
            {"arre turn off wifi and bluetooth", "TOGGLE:wifi + TOGGLE:bluetooth"},
            {"please turn on wifi and bluetooth", "TOGGLE:wifi + TOGGLE:bluetooth"},
            {"jarvis please turn on wifi and bluetooth", "TOGGLE:wifi + TOGGLE:bluetooth"},
            {"okay turn on wifi and bluetooth", "TOGGLE:wifi + TOGGLE:bluetooth"},
            {"yaar wifi aur bluetooth on karo", "TOGGLE:wifi + TOGGLE:bluetooth"},
            {"yaar torch on and volume full", "TORCH:on + VOLUME:max"},
            {"bhai set alarm for 6 and turn on dnd", "ALARM:06:00 + DND:on"},
            {"bhai turn off the wifi and turn on mobile data", "TOGGLE:wifi + TOGGLE:mobile data"},
            {"arre open youtube and search arijit singh", "OPEN_APP:youtube + SEARCH | SEARCH:youtube"},
            {"please lock the phone and turn off torch", "LOCK + TORCH:off"},
            {"suno torch on karo aur volume full karo", "TORCH:on + VOLUME:max"},
            {"yaar set alarm for 6 and timer for 10 minutes", "ALARM:06:00 + TIMER:600"},
            {"bhai call papa and then message mummy i am coming", "CALL:papa + SEND_MESSAGE:mummy"},
            // no person or place said: Jarvis asks
            {"make call", "ASK:WHO"},
            {"make a call", "ASK:WHO"},
            {"call", "ASK:WHO"},
            {"i need to make a call", "ASK:WHO"},
            {"can you make a call", "ASK:WHO"},
            {"call karo", "ASK:WHO"},
            {"phone lagao", "ASK:WHO"},
            {"show me the way", "ASK:PLACE"},
            {"navigate", "ASK:PLACE"},
            {"start navigation", "ASK:PLACE"},
            {"navigation start karo", "ASK:PLACE"},
            {"directions", "ASK:PLACE"},
            {"get directions", "ASK:PLACE"},
            {"directions please", "ASK:PLACE"},
            {"rasta dikhao", "ASK:PLACE"},
            {"take me there", "ASK:PLACE"},
            // corrections said mid-sentence: the last one counts
            {"set alarm for 6, no 7", "ALARM:07:00"},
            {"set alarm for 6 no sorry 7", "ALARM:07:00"},
            {"set an alarm for 5 actually 5 30", "ALARM:05:30"},
            {"set alarm for 7 i mean 8", "ALARM:08:00"},
            {"set an alarm for 6 i mean 6 30", "ALARM:06:30"},
            {"alarm at 5 30 no wait 6", "ALARM:06:00"},
            {"set timer for 5 minutes no 10 minutes", "TIMER:600"},
            {"set timer for 10 minutes sorry 15 minutes", "TIMER:900"},
            {"volume 30 no 40", "VOLUME_SET:40"},
            {"set brightness to 40 no 60", "BRIGHTNESS:set:60"},
            {"remind me at 7 no 8 to call papa", "REMINDER:20:00 | REMINDER:08:00"},
            {"remind me at 9 actually 10 to take medicine", "REMINDER:10:00 | REMINDER:22:00"},
            {"call rahul no call priya", "CALL:priya"},
            {"call papa sorry call mummy", "CALL:mummy"},
            // long polite forms
            {"could you please set a reminder to call mom at 8 tonight", "REMINDER:20:00"},
            {"would you mind setting an alarm for 6 tomorrow morning", "ALARM:06:00"},
            {"can you please turn on the flashlight for me", "TORCH:on"},
            {"could you kindly increase the volume a bit", "VOLUME:up"},
            {"i would like you to open youtube", "OPEN_APP:youtube"},
            {"jarvis can you please send a message to rahul saying i will be late", "SEND_MESSAGE:rahul"},
            {"hey could you please call mummy for me", "CALL:mummy"},
            {"would you please set a timer for 20 minutes", "TIMER:1200"},
            {"could you please take a screenshot", "SCREENSHOT"},
            {"can you please lower the brightness a little", "BRIGHTNESS:down"},
            {"i want you to play arijit singh songs on youtube", "SEARCH:youtube"},
            {"would you be able to call papa", "CALL:papa"},
            {"i was wondering if you could set an alarm for 7", "ALARM:07:00"},
            {"kindly switch on the torch", "TORCH:on"},
            {"please could you set a timer for 3 minutes", "TIMER:180"},
            {"can you do me a favour and turn on the hotspot", "TOGGLE:hotspot"},
            {"do me a favour and switch off the wifi", "TOGGLE:wifi"},
            {"could you please remind me to drink water in one hour", "REMINDER"},
            {"could you tell me the battery percentage", "BATTERY"},
            {"would you mind turning off the wifi", "TOGGLE:wifi"},
            {"would you mind calling papa", "CALL:papa"},
            // questions
            {"what's on my screen", "READ_SCREEN"},
            {"what is there on the screen", "READ_SCREEN"},
            {"what's showing on the screen", "READ_SCREEN"},
            {"who called me", "MISSED_CALLS"},
            {"who called me just now", "MISSED_CALLS"},
            {"who all called me today", "MISSED_CALLS"},
            {"who was calling me", "MISSED_CALLS"},
            {"can you tell me who called me", "MISSED_CALLS"},
            {"any calls i missed", "MISSED_CALLS"},
            {"did anyone call me", "MISSED_CALLS"},
            {"any missed calls", "MISSED_CALLS"},
            {"can you check what time it is", "TIME"},
            {"what's the time now", "TIME"},
            {"how much battery is left", "BATTERY"},
            {"how much charge is left", "BATTERY"},
            {"what's my battery", "BATTERY"},
            {"when is my next alarm", "NEXT_ALARM"},
            {"what's my next alarm", "NEXT_ALARM"},
            {"what's the date today", "DATE"},
            {"which day is it today", "DATE"},
            {"what day is today", "DATE"},
            {"what's the weather like tomorrow", "WEATHER"},
            {"is it going to rain today", "WEATHER"},
            {"what's the temperature today", "WEATHER"},
            {"what notifications do i have", "READ_NOTIFICATIONS"},
            {"do i have any notifications", "READ_NOTIFICATIONS"},
            {"any new messages", "READ_NOTIFICATIONS"},
            {"what reminders do i have", "REMINDER_LIST"},
            // relative times
            {"remind me in half an hour to check the oven", "REMINDER:+1800"},
            {"remind me in an hour to call rahul", "REMINDER:+3600"},
            {"remind me after 2 hours to switch off the geyser", "REMINDER:+7200"},
            {"set a reminder for 15 minutes from now", "REMINDER:+900"},
            {"remind me in 10 minutes from now to take out the clothes", "REMINDER:+600"},
            {"remind me day after tomorrow at 5 to pay rent", "REMINDER_PLAN:in:2 17:00"},
            {"remind me in 2 days to renew insurance", "REMINDER_PLAN"},
            {"remind me tomorrow at 9 am to call the bank", "REMINDER_PLAN:tomorrow 09:00"},
            {"remind me next monday to submit the report", "REMINDER_PLAN"},
            {"remind me on sunday at 11 to call nani", "REMINDER_PLAN"},
            {"remind me at 6 in the evening to go for a walk", "REMINDER:18:00"},
            {"remind me tonight at 10 to lock the door", "REMINDER:22:00"},
            {"remind me this evening at 7 to buy milk", "REMINDER:19:00"},
            {"set a timer for half an hour", "TIMER:1800"},
            {"set a timer for an hour and a half", "TIMER:5400"},
            {"set a timer for 90 seconds", "TIMER:90"},
            {"wake me up in 20 minutes", "TIMER:1200"},
            {"wake me up after one hour", "TIMER:3600"},
            {"set an alarm 45 minutes from now", "TIMER:2700"},
            {"set alarm for tomorrow 5 am", "ALARM:05:00"},
            {"set an alarm for quarter past 7", "ALARM:07:15"},
            {"set alarm for quarter to 8", "ALARM:07:45"},
            // Hindi numbers
            {"saat baje alarm", "ALARM:07:00"},
            {"subah paanch baje alarm", "ALARM:05:00"},
            {"sava saat baje alarm", "ALARM:07:15"},
            {"chaar baje ka alarm", "ALARM:04:00"},
            {"das baje alarm laga do", "ALARM:10:00"},
            {"paune aath baje ka alarm", "ALARM:07:45"},
            {"dhai baje alarm laga do", "ALARM:02:30"},
            {"saade chhe baje ka alarm", "ALARM:06:30"},
            {"paanch minute ka timer", "TIMER:300"},
            {"teen minute ka timer", "TIMER:180"},
            {"dedh ghante ka timer", "TIMER:5400"},
            {"do ghante ka timer", "TIMER:7200"},
            {"aadha ghanta timer lagao", "TIMER:1800"},
            {"pandrah minute ka timer laga do", "TIMER:900"},
            {"aath baje yaad dilana dawai lene ka", "REMINDER:08:00 | REMINDER:20:00"},
            {"shaam saat baje yaad dilana gym jaana hai", "REMINDER:19:00"},
            {"bees minute baad yaad dilana chai banani hai", "REMINDER:+1200"},
            {"volume ekdum kam karo", "VOLUME:down"},
            {"screen ki brightness badhao", "BRIGHTNESS:up"},
            {"lofi chalao youtube pe", "SEARCH:youtube"},
            {"kitne baje hain", "TIME"},
            // jobs for the screen agent (it asks before the tap that books or pays)
            {"book an uber to the airport", "AGENT"},
            {"book an uber for the airport", "AGENT"},
            {"get me an ola to the airport", "AGENT"},
            {"book an ola to office", "AGENT"},
            {"book a rapido to the metro station", "AGENT"},
            {"call an uber to the office", "AGENT"},
            {"uber se airport jana hai", "AGENT"},
            {"order a pizza on dominos", "AGENT"},
            {"order paneer butter masala on zomato", "AGENT"},
            {"buy a phone cover on amazon", "AGENT"},
            {"reorder my last order on swiggy", "AGENT"},
            {"book train ticket to chennai", "AGENT"},
            // everyday, other ways
            {"go back to home screen", "HOME"},
            {"take me home please", "NAVIGATE:home"},
            {"navigate to my office", "NAVIGATE:my office"},
            {"close all apps", "PHONE_ACTION"},
            {"take a selfie", "PHOTO:selfie"},
            {"open camera and take a photo", "OPEN_APP:camera + PHOTO"},
            {"turn on wifi, bluetooth and hotspot", "TOGGLE:wifi + TOGGLE:bluetooth + TOGGLE:hotspot"},
            {"set alarm for 6 am tomorrow and remind me to call papa at 9", "ALARM:06:00 + REMINDER:09:00"},
            {"phone ko vibrate pe dalo", "RINGER:vibrate"},
            {"gaana badlo", "MEDIA:next"},
    };

    /** The screen agent's goal for these words, as ScreenAgent.onCommand finds it when the agent can run; null otherwise. */
    static String agentGoal(String text) {
        String g = AgentRules.goal(text);
        if (g == null) g = ScreenSteps.goal(text);
        if (g == null) g = AgentRules.appTask(text);
        return g;
    }

    static boolean fits(String said, String expected) {
        for (String one : expected.split(" \\| ")) {
            if (one.equals("AGENT")) { if (agentGoal(said) != null) return true; continue; }
            if (agentGoal(said) != null) continue; // the agent would take it before Jarvis's own command
            List<VoiceCommand> got = IndianPhrasingsProbeTest.route(said);
            if (one.equals("ASK:WHO")) {
                if (got.size() == 1 && got.get(0).type == VoiceCommand.Type.CALL && PeopleActions.noOneNamed(got.get(0).target)) return true;
                continue;
            }
            if (one.startsWith("ASK:")) {
                AskMissing.Kind k = AskMissing.bare(said);
                if (got.size() == 1 && got.get(0).type == VoiceCommand.Type.UNKNOWN && k != null && k.name().equals(one.substring(4))) return true;
                continue;
            }
            if (IndianPhrasingsProbeTest.fits(got, one)) return true;
        }
        return false;
    }

    static List<String> wrong() {
        List<String> wrong = new ArrayList<>();
        for (String[] s : SAID) {
            if (fits(s[0], s[1])) continue;
            String goal = agentGoal(s[0]);
            wrong.add(s[0] + "  =>  " + IndianPhrasingsProbeTest.shown(IndianPhrasingsProbeTest.route(s[0])) + (goal == null ? "" : "  [agent: " + goal + "]") + "   (want " + s[1] + ")");
        }
        return wrong;
    }

    @Test
    public void everyPhrasingLandsOnTheRightCommand() {
        assertTrue("at least 100 phrasings", SAID.length >= 100);
        List<String> wrong = wrong();
        assertEquals(wrong.size() + " of " + SAID.length + " routed wrong:\n" + String.join("\n", wrong), 0, wrong.size());
    }

    @Test
    public void noneRepeatsTheFirstProbe() {
        java.util.Set<String> first = new java.util.HashSet<>();
        for (String[] s : IndianPhrasingsProbeTest.SAID) first.add(s[0]);
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String[] s : SAID) {
            assertTrue("already in IndianPhrasingsProbeTest: " + s[0], !first.contains(s[0]));
            assertTrue("said twice: " + s[0], seen.add(s[0]));
        }
    }

    @Test
    public void askingForTheMissingPlaceCompletesTheTrip() {
        assertEquals("navigate to the airport", AskMissing.complete(AskMissing.Kind.PLACE, "the airport"));
        assertEquals("navigate to mg road", AskMissing.complete(AskMissing.Kind.PLACE, "to mg road"));
        assertEquals("navigate to home", AskMissing.complete(AskMissing.Kind.PLACE, "ghar"));
        assertNull(AskMissing.complete(AskMissing.Kind.PLACE, "nahi"));
        assertNull(AskMissing.complete(AskMissing.Kind.PLACE, "never mind"));
        assertEquals("Where to, Boss?", AskMissing.question(AskMissing.Kind.PLACE));
        // A real trip is no bare command: it navigates at once.
        assertNull(AskMissing.bare("navigate to the airport"));
        assertNull(AskMissing.bare("show me the way to the airport"));
    }

    @Test
    public void correctionsNeverTouchAMessage() {
        // A message's words are the owner's; the parser's own dictation clean-up decides, never the command-level correction.
        VoiceCommand m = VoiceCommand.parse("message rahul saying no i will not come");
        assertEquals(VoiceCommand.Type.SEND_MESSAGE, m.type);
        assertEquals("no i will not come", m.message);
        assertEquals("rahul", VoiceCommand.parse("call rahul").target);
        assertEquals("set alarm for 7", Reword4.corrected("set alarm for 6 no 7"));
        assertEquals("set timer for 15 minutes", Reword4.corrected("set timer for 10 minutes sorry 15 minutes"));
        assertEquals("call mummy", Reword4.corrected("call papa sorry call mummy"));
        assertEquals("set alarm for 7", Reword4.corrected("set alarm for 7"));
    }

    @Test
    public void sensitiveStepsStillAskFirst() {
        // A bare call still becomes a call, which asks who and then asks before dialling.
        assertEquals(VoiceCommand.Type.CALL, IndianPhrasingsProbeTest.route("make call").get(0).type);
        // Corrected calls are still calls (asked first in CommandRunner).
        assertEquals(VoiceCommand.Type.CALL, IndianPhrasingsProbeTest.route("call papa sorry call mummy").get(0).type);
        // Without the agent, a named ride only opens the ride app (the owner books it); with it, the agent asks before booking or paying.
        assertEquals(VoiceCommand.Type.RIDE, IndianPhrasingsProbeTest.route("book an uber to the airport").get(0).type);
        assertNotNull(agentGoal("book an uber to the airport"));
        for (String b : new String[]{"Book Mini", "Request Uber Go", "Confirm booking", "Reserve", "Book Bike", "Place order", "Pay ₹250", "Book now"})
            assertTrue(b, AgentRules.sensitive(b));
        // Plain words on a ride screen don't ask: only the buttons that commit.
        for (String b : new String[]{"Where to?", "Facebook", "Notebook", "Search"}) assertTrue(b, !AgentRules.sensitive(b));
        // Filler never turns a chain into a payment or skips a message's confirmation.
        assertEquals(VoiceCommand.Type.SEND_MESSAGE, IndianPhrasingsProbeTest.route("bhai call papa and then message mummy i am coming").get(1).type);
    }
}
