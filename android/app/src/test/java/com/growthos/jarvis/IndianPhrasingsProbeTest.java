package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import org.junit.Test;

/**
 * Everyday phone jobs said the way the owner says them: Indian English with Hindi mixed in, through phone speech
 * recognition (fillers like "yaar", "bhai", "na", missing words, "remainder" for "reminder", "you tube"). Each one goes
 * through the same steps {@link Conversation} takes (parse, the mishearing fix, the contacts split for a message, then
 * {@link VoiceCommand#stepTexts} / {@link MultiTask#parts} for several jobs) and must land on the right command.
 * An expectation is "TYPE" or "TYPE:target" for each step, steps joined by " + ", other right answers after " | ".
 */
public class IndianPhrasingsProbeTest {

    /** Saved names the contacts split may use (Conversation uses the phone's contacts). */
    private static final List<String> CONTACTS = Arrays.asList("rahul", "mummy", "papa", "priya", "amit", "rohit", "didi", "ravi", "mom", "suresh", "bhaiya");

    static final String[][] SAID = {
            // calls
            {"jarvis call mummy", "CALL:mummy"},
            {"please call papa na", "CALL:papa"},
            {"call to rahul", "CALL:rahul"},
            {"can you call amma please", "CALL:amma"},
            {"make a call to ravi", "CALL:ravi"},
            {"bhai call karo rohit ko", "CALL:rohit"},
            {"just call didi", "CALL:didi"},
            {"call mom on speaker", "CALL:mom"},
            {"dial 9876543210", "CALL:9876543210"},
            {"call rahul on whatsapp", "WHATSAPP_CALL:rahul"},
            {"whatsapp call to priya", "WHATSAPP_CALL:priya"},
            {"video call papa on whatsapp", "WHATSAPP_CALL:papa"},
            {"give a call to suresh", "CALL:suresh"},
            {"please make call to office", "CALL:office"},
            {"call back the last number", "CALL_BACK"},
            {"ring to bhaiya", "CALL:bhaiya"},
            {"yaar call rahul", "CALL:rahul"},
            {"call rahul yaar", "CALL:rahul"},
            {"jarvis please can you call mummy", "CALL:mummy"},
            {"call mummy ko", "CALL:mummy"},
            {"papa ko call karo", "CALL:papa"},
            {"priya ko whatsapp call karo", "WHATSAPP_CALL:priya"},
            {"rahul ko video call karo", "WHATSAPP_CALL:rahul"},
            {"call rahul on speaker", "CALL:rahul"},
            {"arre call papa jaldi", "CALL:papa"},
            {"please do a call to mummy", "CALL:mummy"},
            {"phone karo didi ko", "CALL:didi"},
            // messages
            {"send message to rahul i am coming", "SEND_MESSAGE:rahul"},
            {"whatsapp to mummy that i will be late", "SEND_MESSAGE:mummy"},
            {"message priya saying reached home", "SEND_MESSAGE:priya"},
            {"send whatsapp to ravi call me", "SEND_MESSAGE:ravi"},
            {"text papa i am in meeting", "SEND_MESSAGE:papa"},
            {"tell rahul i will call him later", "SEND_MESSAGE:rahul"},
            {"send a message to didi on whatsapp saying happy birthday", "SEND_MESSAGE:didi"},
            {"jarvis message to amit bring milk", "SEND_MESSAGE:amit"},
            {"send msg to rohit where are you", "SEND_MESSAGE:rohit"},
            {"please send whatsapp message to mom saying lunch ho gaya", "SEND_MESSAGE:mom"},
            {"rahul ko message karo ki main aa raha hoon", "SEND_MESSAGE:rahul"},
            {"mummy ko bolo main late hoon", "SEND_MESSAGE:mummy"},
            {"massage rahul i am coming", "SEND_MESSAGE:rahul"},
            {"send massage to mummy reached", "SEND_MESSAGE:mummy"},
            {"whatsapp message to rahul hello", "SEND_MESSAGE:rahul"},
            {"send hello to mummy on whatsapp", "SEND_MESSAGE:mummy"},
            {"bhai rahul ko message bhejo ki kal milte hain", "SEND_MESSAGE:rahul"},
            {"msg priya good night", "SEND_MESSAGE:priya"},
            {"reply ok", "REPLY"},
            // alarms, timers, reminders
            {"set alarm for 6 am", "ALARM:06:00"},
            {"jarvis set an alarm at 5:30 in the morning", "ALARM:05:30"},
            {"alarm laga do 7 baje", "ALARM:07:00"},
            {"wake me up at 6 tomorrow", "ALARM:06:00"},
            {"set alarm 6 o clock", "ALARM:06:00"},
            {"put alarm for 7 30 am", "ALARM:07:30"},
            {"keep an alarm for 5 am please", "ALARM:05:00"},
            {"set allarm for 6 am", "ALARM:06:00"},
            {"set an alaram for 5 am", "ALARM:05:00"},
            {"alarm for six thirty", "ALARM:06:30"},
            {"set an alarm for 6 in the evening", "ALARM:18:00"},
            {"alarm kal subah 6 baje", "ALARM:06:00"},
            {"set timer for 10 minutes", "TIMER:600"},
            {"timer 5 minute", "TIMER:300"},
            {"start a timer of 2 minutes", "TIMER:120"},
            {"start timer for 3 minutes", "TIMER:180"},
            {"put timer for 30 seconds", "TIMER:30"},
            {"10 minute ka timer lagao", "TIMER:600"},
            {"set a 15 minute timer", "TIMER:900"},
            {"timer for 5 mins", "TIMER:300"},
            {"put a timer for 1 hour", "TIMER:3600"},
            {"set timer 2 minute na", "TIMER:120"},
            {"remind me to call mom at 7 pm", "REMINDER"},
            {"remind me in 10 minutes to check the oven", "REMINDER"},
            {"set reminder for 8 pm take medicine", "REMINDER"},
            {"remind me tomorrow morning to pay electricity bill", "REMINDER_PLAN"},
            {"yaad dilana kal subah doctor appointment", "REMINDER_PLAN"},
            {"set a remainder for 5 pm to call papa", "REMINDER"},
            {"remainder at 9 pm take tablet", "REMINDER"},
            {"set remainder to drink water in 30 minutes", "REMINDER"},
            // volume, brightness, switches
            {"volume up", "VOLUME:up"},
            {"increase the volume", "VOLUME:up"},
            {"volume badha do", "VOLUME:up"},
            {"volume kam karo", "VOLUME:down"},
            {"make volume full", "VOLUME:max"},
            {"set volume to 50", "VOLUME_SET:50"},
            {"volume thoda badhao", "VOLUME:up"},
            {"volume full kar do", "VOLUME:max"},
            {"reduce volume", "VOLUME:down"},
            {"turn the volume down", "VOLUME:down"},
            {"sound kam karo", "VOLUME:down"},
            {"mute the phone", "RINGER:silent"},
            {"put phone on silent", "RINGER:silent"},
            {"phone silent karo", "RINGER:silent"},
            {"silent mode on", "RINGER:silent"},
            {"vibrate mode", "RINGER:vibrate"},
            {"ringer on", "RINGER:normal"},
            {"brightness up", "BRIGHTNESS:up"},
            {"increase brightness", "BRIGHTNESS:up"},
            {"brightness kam karo", "BRIGHTNESS:down"},
            {"set brightness 30 percent", "BRIGHTNESS:set:30"},
            {"make brightness full", "BRIGHTNESS:max"},
            {"make the brightness low", "BRIGHTNESS:min"},
            {"decrease the brightness", "BRIGHTNESS:down"},
            {"brightness 50", "BRIGHTNESS:set:50"},
            {"brightness half", "BRIGHTNESS:set:50"},
            {"low brightness", "BRIGHTNESS:min"},
            {"full brightness", "BRIGHTNESS:max"},
            {"turn on wifi", "TOGGLE:wifi"},
            {"wifi on karo", "TOGGLE:wifi"},
            {"switch off the wifi", "TOGGLE:wifi"},
            {"turn on wi-fi", "TOGGLE:wifi"},
            {"turn on wi fi", "TOGGLE:wifi"},
            {"wifi off", "TOGGLE:wifi"},
            {"wifi band kar do", "TOGGLE:wifi"},
            {"on the bluetooth", "TOGGLE:bluetooth"},
            {"bluetooth band karo", "TOGGLE:bluetooth"},
            {"turn on bluetooth please", "TOGGLE:bluetooth"},
            {"turn on blue tooth", "TOGGLE:bluetooth"},
            {"bluetooth on kar do", "TOGGLE:bluetooth"},
            {"bluetooth chalu karo", "TOGGLE:bluetooth"},
            {"torch on", "TORCH:on"},
            {"switch on the flashlight", "TORCH:on"},
            {"torch jala do", "TORCH:on"},
            {"flash light off", "TORCH:off"},
            {"turn off torch", "TORCH:off"},
            {"on the torch", "TORCH:on"},
            {"torch band karo", "TORCH:off"},
            {"flashlight on karo", "TORCH:on"},
            {"turn the torch on", "TORCH:on"},
            {"turn on the flash", "TORCH:on"},
            {"torch on karo yaar", "TORCH:on"},
            {"mobile data on", "TOGGLE:mobile data"},
            {"turn on hotspot", "TOGGLE:hotspot"},
            {"switch on hotspot please", "TOGGLE:hotspot"},
            {"airplane mode on", "TOGGLE:airplane mode"},
            {"do not disturb on", "DND:on"},
            {"turn on dnd", "DND:on"},
            // apps
            {"open whatsapp", "OPEN_APP:whatsapp"},
            {"open youtube na", "OPEN_APP:youtube"},
            {"jarvis open instagram", "OPEN_APP:instagram"},
            {"open camera", "OPEN_APP:camera"},
            {"launch google maps", "OPEN_APP:google maps"},
            {"start spotify", "OPEN_APP:spotify"},
            {"whatsapp kholo", "OPEN_APP:whatsapp"},
            {"open play store", "OPEN_APP:play store"},
            {"close youtube", "CLOSE_APP:youtube"},
            {"bhai open youtube", "OPEN_APP:youtube"},
            {"can you just open whatsapp", "OPEN_APP:whatsapp"},
            {"open whats app", "OPEN_APP:whatsapp"},
            {"youtube kholo", "OPEN_APP:youtube"},
            {"instagram open karo", "OPEN_APP:instagram"},
            {"open camera yaar", "OPEN_APP:camera"},
            {"open calculator please", "OPEN_APP:calculator"},
            {"please open settings jarvis", "OPEN_APP:settings"},
            {"open the gallery", "OPEN_APP"},
            // music and YouTube
            {"play arijit singh songs", "SEARCH:youtube"},
            {"play kesariya song", "SEARCH:youtube"},
            {"play lofi on youtube", "SEARCH:youtube"},
            {"play believer on spotify", "SEARCH:spotify"},
            {"search lofi music on youtube", "SEARCH:youtube"},
            {"youtube pe kesariya chalao", "SEARCH:youtube"},
            {"play hindi songs on youtube", "SEARCH:youtube"},
            {"pause the song", "MEDIA:pause"},
            {"next song", "MEDIA:next"},
            {"play next", "MEDIA:next"},
            {"stop music", "MEDIA:pause"},
            {"resume the music", "MEDIA:play"},
            {"gaana band karo", "MEDIA:pause"},
            {"play some music", "MEDIA:play"},
            {"play the first video", "PLAY_ITEM"},
            {"play second video", "PLAY_ITEM"},
            {"skip this song", "MEDIA:next"},
            {"next video", "MEDIA:next"},
            {"previous song", "MEDIA:previous"},
            {"song change karo", "MEDIA:next"},
            {"pause karo na", "MEDIA:pause"},
            // search and navigation
            {"search for pizza near me", "SEARCH"},
            {"google how to make tea", "SEARCH"},
            {"search on google weather tomorrow", "SEARCH:google"},
            {"navigate to connaught place", "NAVIGATE:connaught place"},
            {"take me to home", "NAVIGATE:home"},
            {"directions to airport", "NAVIGATE:airport"},
            {"how to go to railway station", "NAVIGATE:railway station"},
            {"navigate to office", "NAVIGATE:office"},
            {"show route to mg road", "NAVIGATE:mg road"},
            {"show me the way to the airport", "NAVIGATE:the airport"},
            {"nearest petrol pump", "MAP_SEARCH"},
            {"directions to the nearest hospital", "NAVIGATE"},
            {"navigate home", "NAVIGATE:home"},
            {"ghar ka rasta dikhao", "NAVIGATE:home"},
            {"maps open karo", "OPEN_APP:maps"},
            // the screen
            {"scroll down", "SCROLL:down"},
            {"scroll up a little", "SCROLL:up"},
            {"scroll down please", "SCROLL:down"},
            {"neeche scroll karo", "SCROLL:down"},
            {"upar scroll karo", "SCROLL:up"},
            {"swipe down", "SCROLL:down"},
            {"go back", "BACK"},
            {"go back na", "BACK"},
            {"back jao", "BACK"},
            {"peeche jao", "BACK"},
            {"press the back button", "BACK"},
            {"go back two times", "BACK + BACK"},
            {"go to home screen", "HOME"},
            {"home", "HOME"},
            {"go to home", "HOME"},
            {"home screen pe jao", "HOME"},
            {"open recent apps", "RECENTS"},
            {"tap on send", "TAP:send"},
            {"click on the search", "TAP:search"},
            {"tap on the like button", "TAP:like"},
            {"click send", "TAP:send"},
            {"press enter", "SCREEN_CMD"},
            {"tap on first video", "PLAY_ITEM"},
            {"open the first chat", "PLAY_ITEM"},
            {"take a screenshot", "SCREENSHOT"},
            {"take screenshot na", "SCREENSHOT"},
            {"screenshot lo", "SCREENSHOT"},
            {"read the screen", "READ_SCREEN"},
            {"what is on my screen", "READ_SCREEN"},
            {"read this screen", "READ_SCREEN"},
            {"read what's on screen", "READ_SCREEN"},
            {"screen padho", "READ_SCREEN"},
            {"read my notifications", "READ_NOTIFICATIONS"},
            {"notifications padho", "READ_NOTIFICATIONS"},
            {"open notifications", "NOTIFICATIONS"},
            {"lock the phone", "LOCK"},
            {"lock the screen", "LOCK"},
            // several jobs in one sentence
            {"open youtube and search lofi", "SEARCH:youtube | OPEN_APP:youtube + SEARCH"},
            {"open youtube and search lofi and play the first video", "SEARCH:youtube + PLAY_ITEM"},
            {"open youtube then search arijit singh songs", "SEARCH:youtube | OPEN_APP:youtube + SEARCH"},
            {"open youtube and then search lofi", "SEARCH:youtube | OPEN_APP:youtube + SEARCH"},
            {"turn on wifi and bluetooth", "TOGGLE:wifi + TOGGLE:bluetooth"},
            {"turn off bluetooth and wifi", "TOGGLE:bluetooth + TOGGLE:wifi"},
            {"turn off wifi and turn on mobile data", "TOGGLE:wifi + TOGGLE:mobile data"},
            {"set alarm for 6 am and turn on dnd", "ALARM:06:00 + DND:on"},
            {"open whatsapp and message rahul hi", "OPEN_APP:whatsapp + SEND_MESSAGE:rahul"},
            {"open whatsapp and send hi to rahul", "SEND_MESSAGE:rahul | OPEN_APP:whatsapp + SEND_MESSAGE:rahul"},
            {"torch on and volume full", "TORCH:on + VOLUME:max"},
            {"torch on kar do aur volume full", "TORCH:on + VOLUME:max"},
            {"open chrome and search weather today", "SEARCH:chrome | OPEN_APP:chrome + SEARCH"},
            {"volume down and brightness down", "VOLUME:down + BRIGHTNESS:down"},
            {"turn on bluetooth then play music", "TOGGLE:bluetooth + MEDIA:play"},
            {"open spotify and play arijit singh", "SEARCH:spotify | OPEN_APP:spotify + SEARCH:spotify"},
            {"lock the phone and turn off torch", "LOCK + TORCH:off"},
            {"open instagram and scroll down", "OPEN_APP:instagram + SCROLL:down"},
            {"turn on wifi and then open youtube", "TOGGLE:wifi + OPEN_APP:youtube"},
            {"set alarm for 7 and timer for 10 minutes", "ALARM:07:00 + TIMER:600"},
            {"go back and scroll down", "BACK + SCROLL:down"},
            {"open settings and turn on bluetooth", "OPEN_APP:settings + TOGGLE:bluetooth"},
            {"call papa and then message mummy i am coming", "CALL:papa + SEND_MESSAGE:mummy"},
            {"call rahul and turn on speaker", "CALL:rahul + CALL_CONTROL:speaker_on"},
            // information
            {"what time is it", "TIME"},
            {"time kya hua", "TIME"},
            {"battery kitni hai", "BATTERY"},
            {"what is the battery percentage", "BATTERY"},
            {"today date", "DATE"},
            {"weather today", "WEATHER"},
            {"what's the weather in delhi", "WEATHER:delhi"},
            {"aaj mausam kaisa hai", "WEATHER"},
    };

    /** The command(s) Conversation ends up with for these words (no phone, so no lessons, routines or plug-ins). */
    static List<VoiceCommand> route(String text) {
        VoiceCommand c = VoiceCommand.parse(text);
        if (c.type == VoiceCommand.Type.UNKNOWN) {
            String fixed = Heard.fix(text);
            VoiceCommand fc = fixed.equals(text.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim()) ? null : VoiceCommand.parse(fixed);
            if (fc != null && fc.type != VoiceCommand.Type.UNKNOWN) { c = fc; text = fixed; }
        }
        if (c.type == VoiceCommand.Type.UNKNOWN) {
            String rest = Follow12.afterLead(text);
            if (rest != null) { text = rest; c = VoiceCommand.parse(rest); }
        }
        boolean runOn = c.type == VoiceCommand.Type.SEND_MESSAGE && c.message.isEmpty() && c.target.trim().contains(" ");
        if (c.type == VoiceCommand.Type.UNKNOWN || runOn) {
            List<String[]> splits = Everyday.messageSplits(runOn ? "message " + c.target.trim().toLowerCase(Locale.ROOT) : text.toLowerCase(Locale.ROOT));
            if (runOn && CONTACTS.contains(c.target.trim())) splits.clear();
            for (int i = splits.size() - 1; i >= 0; i--) if (CONTACTS.contains(splits.get(i)[0])) { c = VoiceCommand.message(splits.get(i)[0], splits.get(i)[1]); break; }
        }
        List<VoiceCommand> out = new ArrayList<>();
        if (!VoiceCommand.runsAsSteps(text) && VoiceCommand.steps(text).size() < 2) {
            List<String> jobs = MultiTask.parts(text);
            if (jobs.size() >= 2) { for (String j : jobs) out.add(VoiceCommand.parse(j)); return out; }
        }
        if (c.type == VoiceCommand.Type.UNKNOWN || c.type == VoiceCommand.Type.OPEN_APP && c.target.contains(" and ") || VoiceCommand.runsAsSteps(text)) {
            List<VoiceCommand> steps = VoiceCommand.steps(text);
            if (steps.size() >= 2) return steps;
        }
        out.add(c);
        return out;
    }

    static String shown(List<VoiceCommand> cs) {
        StringBuilder b = new StringBuilder();
        for (VoiceCommand c : cs) b.append(b.length() == 0 ? "" : " + ").append(c.type).append(':').append(c.target).append(c.message.isEmpty() ? "" : " \"" + c.message + "\"");
        return b.toString();
    }

    static boolean fits(List<VoiceCommand> got, String expected) {
        for (String one : expected.split(" \\| ")) if (fitsOne(got, one)) return true;
        return false;
    }

    /** One way of doing it: a search in the app, or opening the app then searching in it (the app on screen), both work. */
    private static boolean fitsOne(List<VoiceCommand> got, String expected) {
        String[] want = expected.split(" \\+ ");
        if (want.length != got.size()) return false;
        for (int i = 0; i < want.length; i++) {
            int colon = want[i].indexOf(':');
            String type = colon < 0 ? want[i] : want[i].substring(0, colon);
            if (!got.get(i).type.name().equals(type)) return false;
            if (colon >= 0 && !got.get(i).target.trim().equals(want[i].substring(colon + 1))) return false;
        }
        return true;
    }

    @Test
    public void everyPhrasingLandsOnTheRightCommand() {
        assertTrue("at least 120 phrasings", SAID.length >= 120);
        List<String> wrong = new ArrayList<>();
        for (String[] s : SAID) {
            List<VoiceCommand> got = route(s[0]);
            if (!fits(got, s[1])) wrong.add(s[0] + "  =>  " + shown(got) + "   (want " + s[1] + ")");
        }
        assertEquals(wrong.size() + " of " + SAID.length + " routed wrong:\n" + String.join("\n", wrong), 0, wrong.size());
    }

    @Test
    public void messagesKeepTheirWordsWithoutTheFiller() {
        assertEquals("i am coming", route("massage rahul i am coming").get(0).message);
        assertEquals("kal milte hain", route("bhai rahul ko message bhejo ki kal milte hain").get(0).message);
        // A filler word at the end of a message is the owner's own words: it stays.
        assertEquals("call me yaar", VoiceCommand.parse("message rahul saying call me yaar").message);
        assertEquals("i am coming", route("call papa and then message mummy i am coming").get(1).message);
    }

    @Test
    public void fillerNeverEatsPartOfANameOrInventsAnApp() {
        // "bhai", "ji" are part of how people save names; "haan" answers a question.
        assertEquals("bhai", route("bhai ko call karo").get(0).target);
        assertEquals("rahul bhai", route("call rahul bhai").get(0).target);
        assertEquals("papa ji", route("papa ji ko call karo").get(0).target);
        assertTrue(!"karo".equals(route("haan call karo").get(0).target));
        assertEquals("9876543210", route("call 9876543210 ko").get(0).target);
        // maths keeps its "remainder"
        assertTrue(route("what is the remainder of 10 divided by 3").get(0).type != VoiceCommand.Type.REMINDER);
        // "start a timer" is no app: Jarvis asks how long
        assertEquals(VoiceCommand.Type.UNKNOWN, route("start a timer").get(0).type);
        assertEquals(AskMissing.Kind.TIMER, AskMissing.bare("start a timer"));
    }

    @Test
    public void sensitiveStepsStillAskFirst() {
        // Calls and messages always ask in CommandRunner; these must still be calls and messages, never something that runs at once.
        for (String s : new String[]{"bhai call karo rohit ko", "please make call to office", "yaar call rahul", "massage rahul i am coming"}) {
            VoiceCommand.Type t = route(s).get(0).type;
            assertTrue(s + " -> " + t, t == VoiceCommand.Type.CALL || t == VoiceCommand.Type.SEND_MESSAGE);
        }
        // A tap on delete / send / pay asks "Tap delete, Boss?" first.
        VoiceCommand del = route("delete this message").get(0);
        assertEquals(VoiceCommand.Type.TAP, del.type);
        assertTrue(AgentRules.sensitive(del.target));
        assertTrue(AgentRules.sensitive(route("tap on send").get(0).target));
        // Chains that send stay steps whose message step still goes through the message confirmation.
        assertEquals(VoiceCommand.Type.SEND_MESSAGE, route("open whatsapp and message rahul hi").get(1).type);
        // Fillers never turn something into a payment or a purchase.
        for (String s : new String[]{"bhai pay karo", "yaar send kar do", "delete karo na"})
            assertTrue(s, route(s).get(0).type != VoiceCommand.Type.MONEY || Lessons.needsYes(route(s).get(0)));
    }
}
