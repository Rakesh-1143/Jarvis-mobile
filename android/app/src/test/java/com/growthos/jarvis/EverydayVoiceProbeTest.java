package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

/**
 * An ordinary day said the way an Indian owner says it, in English, Hinglish and with the slips speech recognition
 * makes: the morning ("good morning jarvis, what's the weather and my first meeting"), the commute ("navigate to office
 * avoiding tolls", "how long to reach airport", "book an ola to the airport"), work ("join my next meeting", "reply to
 * the last email saying I'll call back"), messages with marks said aloud ("tell rahul ok thumbs up"), media ("play the
 * next episode", "pause in 10 minutes"), reminders tied to a place, calls ("redial", "call the last missed call"),
 * phone state ("how much storage is left") and the evening ("set an alarm for 6 tomorrow and turn on dnd"), through the
 * same steps as {@link IndianPhrasingsProbeTest#route}.
 * <p>
 * Expectations are written as in {@link VoiceAccuracy4ProbeTest}; SCREEN_TASK is a job handed to the screen agent.
 */
public class EverydayVoiceProbeTest {

    static final String[][] SAID = {
            {"good morning jarvis what's the weather and my first meeting", "BRIEFING"},
            {"good morning jarvis", "BRIEFING"},
            {"good morning, how's the weather today", "BRIEFING + WEATHER"},
            {"what's the weather like in bangalore today", "WEATHER:bangalore"},
            {"will it rain today in hyderabad", "WEATHER:hyderabad"},
            {"is it going to rain in the evening", "WEATHER"},
            {"what's my first meeting today", "CALENDAR:next"},
            {"what meetings do i have today", "CALENDAR:today"},
            {"what's on my calendar tomorrow", "CALENDAR:tomorrow"},
            {"do i have any meetings after lunch", "CALENDAR:today"},
            {"give me my morning briefing", "BRIEFING"},
            {"read my morning briefing please", "BRIEFING"},
            {"what's the temperature outside", "WEATHER"},
            {"navigate to office avoiding tolls", "NAVIGATE:office avoiding tolls"},
            {"navigate to the office", "NAVIGATE:the office"},
            {"take me to office avoid tolls", "NAVIGATE:office avoid tolls"},
            {"directions to the airport", "NAVIGATE:the airport"},
            {"how long to reach airport", "MAP_SEARCH:dir:airport"},
            {"how long will it take to reach office", "MAP_SEARCH:dir:office"},
            {"how far is the airport from here", "MAP_SEARCH:dir:the airport"},
            {"take me home jarvis", "NAVIGATE:home"},
            {"navigate to nearest petrol pump", "NAVIGATE:nearest petrol pump"},
            {"find a petrol pump near me", "MAP_SEARCH:petrol pump"},
            {"show me atms nearby", "MAP_SEARCH:atms"},
            {"find a good restaurant near me", "MAP_SEARCH:good restaurant"},
            {"book an ola to the airport", "AGENT"},
            {"book an uber to office", "AGENT"},
            {"get me an uber home", "RIDE:uber"},
            {"book a cab to the railway station", "RIDE"},
            {"book a rapido to office", "AGENT"},
            {"how much is an uber to the airport", "RIDE:uber"},
            {"join my next meeting", "SCREEN_TASK"},
            {"open my next meeting", "CALENDAR:next"},
            {"join the zoom call", "SCREEN_TASK"},
            {"read my last email", "MAIL:open:1"},
            {"read my latest email", "MAIL:open:1"},
            {"check my email", "MAIL:list"},
            {"any new emails", "MAIL:list"},
            {"do i have any new emails from my boss", "MAIL:from:my boss"},
            {"reply to the last email saying I'll call back", "SCREEN_TASK"},
            {"reply to the last email saying ok noted", "SCREEN_TASK"},
            {"reply to this email saying thanks", "SCREEN_TASK"},
            {"send mom a heart", "SEND_MESSAGE:mom"},
            {"send mom a heart emoji", "SEND_MESSAGE:mom"},
            {"tell rahul ok thumbs up", "SEND_MESSAGE:rahul"},
            {"message priya good night smiley face", "SEND_MESSAGE:priya"},
            {"text papa reached exclamation mark", "SEND_MESSAGE:papa"},
            {"send rahul a thumbs up", "SEND_MESSAGE:rahul"},
            {"tell didi happy birthday with a cake emoji", "SEND_MESSAGE:didi"},
            {"message mom i'm on my way question mark", "SEND_MESSAGE:mom"},
            {"whatsapp rahul where are you question mark", "SEND_MESSAGE:rahul"},
            {"reply ok to rahul", "SEND_MESSAGE:rahul"},
            {"reply to priya saying i'll be there in 5 minutes", "SEND_MESSAGE:priya"},
            {"reply to the last message saying on my way", "REPLY"},
            {"read my last message", "READ_NOTIFICATIONS"},
            {"read my whatsapp messages", "READ_NOTIFICATIONS:whatsapp"},
            {"what did rahul say", "MESSAGES_FROM:rahul"},
            {"any messages from mom", "MESSAGES_FROM:mom"},
            {"play arijit singh on spotify", "SEARCH:spotify"},
            {"play some old hindi songs", "SEARCH:youtube"},
            {"play lofi on youtube music", "SEARCH:youtube music"},
            {"play the next episode", "MEDIA:next"},
            {"next episode", "MEDIA:next"},
            {"play next song", "MEDIA:next"},
            {"pause in 10 minutes", "AUTOMATION_SAVE:once:in:600"},
            {"stop the music in 30 minutes", "AUTOMATION_SAVE:once:in:1800"},
            {"pause the music", "MEDIA:pause"},
            {"play my liked songs on spotify", "SEARCH:spotify"},
            {"play a podcast", "SEARCH:youtube"},
            {"play kishore kumar songs on youtube", "SEARCH:youtube"},
            {"volume up a little", "VOLUME:up"},
            {"set volume to 50 percent", "VOLUME_SET:50"},
            {"remind me to buy milk when I reach home", "INFO:moto14:place"},
            {"remind me to call mom when i get to office", "INFO:moto14:place"},
            {"remind me when i leave office to buy vegetables", "INFO:moto14:place"},
            {"remind me to buy milk at 7 pm", "REMINDER:19:00"},
            {"remind me tomorrow at 9 to pay the electricity bill", "REMINDER_PLAN:tomorrow 09:00"},
            {"remind me in 20 minutes to check the oven", "REMINDER:+1200"},
            {"remind me every day at 8 to take my medicine", "REMINDER_PLAN:daily 08:00"},
            {"remind me at 5 pm to call the plumber", "REMINDER:17:00"},
            {"set a reminder for 6 pm to go to the gym", "REMINDER:18:00"},
            {"what are my reminders for today", "REMINDER_LIST"},
            {"cancel my last reminder", "REMINDER_DELETE:last"},
            {"call the last missed call", "CALL_BACK"},
            {"call back", "CALL_BACK"},
            {"redial", "CALL_BACK"},
            {"call the last number", "CALL_BACK"},
            {"call back the last missed call", "CALL_BACK"},
            {"video call priya on whatsapp", "WHATSAPP_CALL:priya"},
            {"call papa", "CALL:papa"},
            {"end the call", "CALL_CONTROL:end"},
            {"how much storage is left", "INFO:storage"},
            {"how much storage do i have", "INFO:storage"},
            {"what's my data usage", "INFO:moto14:data"},
            {"how much data have i used today", "INFO:moto14:data"},
            {"what's my battery percentage", "BATTERY"},
            {"is my phone charging", "BATTERY"},
            {"turn off bluetooth", "TOGGLE:bluetooth"},
            {"turn on mobile data", "TOGGLE:mobile data"},
            {"turn on battery saver", "TOGGLE:battery saver"},
            {"set an alarm for 6 tomorrow and turn on dnd", "ALARM:06:00 + DND:on"},
            {"set an alarm for 6 am tomorrow", "ALARM:06:00"},
            {"wake me up at 5:30 tomorrow", "ALARM:05:30"},
            {"turn on dnd until 7 am", "QUIET_FOR:dnd"},
            {"turn off dnd", "DND:off"},
            {"set alarm for 6 and switch on silent mode", "ALARM:06:00 + RINGER:silent"},
            {"what time is my alarm", "INFO:daily12:alarm_in"},
            {"set a timer for 15 minutes", "TIMER:900"},
            {"set a timer for 10 minutes for the rice", "INFO:fun:timer:600"},
            {"good night jarvis", "INFO:daily12:night"},
            {"turn off the torch", "TORCH:off"},
            {"turn on the flashlight", "TORCH:on"},
            {"reduce the brightness", "BRIGHTNESS:down"},
            {"turn on night light", "TOGGLE:night light"},
            {"what's the time", "TIME"},
            {"what's today's date", "DATE"},
            {"open youtube", "OPEN_APP:youtube"},
            {"add milk to my shopping list", "LIST_ADD:shopping"},
            {"what's on my shopping list", "LIST_READ:shopping"},
            {"add eggs and bread to the grocery list", "LIST_ADD:shopping"},
            {"note down that the car parking is at b2", "NOTE"},
            {"what are my notes", "READ_NOTES"},
            {"i spent 200 on auto", "EXPENSE_ADD:200"},
            {"how much did i spend today", "EXPENSE_TOTAL:today"},
            {"convert 100 dollars to rupees", "INFO:moto14:free"},
            {"what is 18 percent of 2500", "CALCULATE"},
            {"how many days until diwali", "INFO:moto14:fest"},
            {"what's the news today", "NEWS"},
            {"tell me the cricket score", "SEARCH"},
            {"who won the match yesterday", "SEARCH"},
            {"pay 500 to rahul on gpay", "MONEY:rahul"},
            {"send 200 rupees to mom on phonepe", "MONEY:mom"},
            {"check my bank balance", "MONEY"},
            {"recharge my phone with 299", "MONEY"},
            {"open settings", "OPEN_APP:settings"},
            {"open wifi settings", "SETTINGS:wifi"},
            {"call amma", "CALL:amma"},
            {"message amma i'm coming late for dinner", "SEND_MESSAGE:amma"},
            {"tell rahul i'm stuck in traffic, will be 10 minutes late", "SEND_MESSAGE:rahul"},
            {"message priya see you at 6 at the cafe", "SEND_MESSAGE:priya"},
            {"send a message to mom saying i have reached office", "SEND_MESSAGE:mom"},
            {"whatsapp papa please call me when free", "SEND_MESSAGE:papa"},
            {"text rohit don't forget the tickets", "SEND_MESSAGE:rohit"},
            {"tell amit the meeting is postponed to monday", "SEND_MESSAGE:amit"},
            {"message didi can you pick up the kids today", "SEND_MESSAGE:didi"},
            {"jarvis what's the weather in mumbai", "WEATHER:mumbai"},
            {"jarvis remind me at 8 pm to call bhaiya", "REMINDER:20:00"},
            {"ok jarvis set an alarm for 5 am", "ALARM:05:00"},
            {"hey jarvis play arijit singh", "SEARCH:youtube"},
            {"jarvis navigate to koramangala", "NAVIGATE:koramangala"},
            {"navigate to mg road via the outer ring road", "NAVIGATE:mg road via the outer ring road"},
            {"how is the traffic to office", "MAP_SEARCH:dir:office"},
            {"is there traffic on the way to office", "MAP_SEARCH:dir:office"},
            {"open google maps", "OPEN_APP:google maps"},
            {"share my location with mom", "OPEN_CHAT:mom"},
            {"send my live location to rahul", "OPEN_CHAT:rahul"},
            {"where am i", "MAP_SEARCH:here"},
            {"find the nearest hospital", "MAP_SEARCH:hospital"},
            {"call an ambulance", "INFO:moto14:sos"},
            {"order food from swiggy", "AGENT"},
            {"order biryani from zomato", "AGENT"},
            {"track my swiggy order", "AGENT"},
            {"book a movie ticket for tonight", "AGENT"},
            {"what's my next appointment", "CALENDAR:next"},
            {"add a meeting tomorrow at 11 with the team", "CAL_ADD:tomorrow 11:00"},
            {"schedule a meeting with rahul at 4 pm", "CAL_ADD:today 16:00"},
            {"open gmail", "OPEN_APP:gmail"},
            {"compose an email to my boss", "EMAIL:my boss"},
            {"send an email to hr saying i'm on leave today", "EMAIL:hr"},
            {"weather tomorrow morning", "WEATHER"},
            {"do i need an umbrella today", "WEATHER"},
            {"wake me up in 30 minutes", "TIMER:1800"},
            {"alarm for 7 tomorrow morning", "ALARM:07:00"},
            {"turn on silent mode", "RINGER:silent"},
            {"put the phone on vibrate", "RINGER:vibrate"},
            {"increase the font size", "OPEN_SCREEN:font"},
            {"clear all notifications", "NOTIF_CLEAR"},
            {"re dial", "CALL_BACK"},
            {"re-dial the last number", "CALL_BACK"},
            {"wether today in pune", "WEATHER:pune"},
            {"set an alarm for 6 tomorrow and turn on d n d", "ALARM:06:00 + DND:on"},
            {"play arjit singh on spotify", "SEARCH:spotify"},
            {"play arijit sing on spotify", "SEARCH:spotify"},
            {"how much storage is lift", "INFO:storage"},
            {"what's my data uses", "INFO:moto14:data"},
            {"red my last email", "MAIL:open:1"},
            {"reed my last email", "MAIL:open:1"},
            {"office ka rasta dikhao toll avoid karke", "NAVIGATE:office avoiding tolls"},
            {"airport pahunchne mein kitna time lagega", "MAP_SEARCH:dir:airport"},
            {"office pahunchne mein kitna time lagega", "MAP_SEARCH:dir:office"},
            {"ola book karo airport ke liye", "RIDE:ola"},
            {"airport ke liye uber book karo", "RIDE:uber"},
            {"mummy ko heart bhejo", "SEND_MESSAGE:mummy"},
            {"rahul ko bolo ok", "SEND_MESSAGE:rahul"},
            {"arijit singh ke gaane chalao spotify pe", "SEARCH:spotify"},
            {"agla episode chalao", "MEDIA:next"},
            {"10 minute baad gaana band kar do", "AUTOMATION_SAVE:once:in:600"},
            {"ghar pahunch ke doodh lene ki yaad dilana", "INFO:moto14:place"},
            {"last missed call pe call karo", "CALL_BACK"},
            {"wapas call karo", "CALL_BACK"},
            {"kitna data use hua aaj", "INFO:moto14:data"},
            {"kal subah 6 baje ka alarm lagao aur dnd on karo", "ALARM:06:00 + DND:on"},
            {"aaj ka mausam kaisa hai", "WEATHER"},
            {"meri pehli meeting kab hai", "CALENDAR:next"},
            {"agli meeting join karo", "SCREEN_TASK"},
            {"last email padh ke sunao", "MAIL:open:1"},
            {"what's the weather and what's my first meeting", "WEATHER + CALENDAR:next"},
            {"weather and calendar for today", "WEATHER + CALENDAR:today"},
            {"what's the weather today and any meetings", "WEATHER + CALENDAR:today"},
            {"tell me the weather and read my notifications", "WEATHER + READ_NOTIFICATIONS"},
            {"call back and put it on speaker", "CALL_BACK + CALL_CONTROL:speaker_on"},
            {"navigate to the airport and play music", "NAVIGATE:the airport + MEDIA:play"},
            {"play music and navigate to office", "SEARCH:youtube + NAVIGATE:office"},
            {"set an alarm for 6 am and remind me to pack bags at 10 pm", "ALARM:06:00 + REMINDER:22:00"},
            {"turn on dnd and set alarm for 5:30", "DND:on + ALARM:05:30"},
            {"switch on bluetooth and play my playlist on spotify", "TOGGLE:bluetooth + SEARCH:spotify"},
            {"read my last email and reply saying will check", "SCREEN_TASK"},
            {"message mom reached office and call papa", "SEND_MESSAGE:mom + CALL:papa"},
            {"how much time to reach home", "MAP_SEARCH:dir:home"},
            {"how much time will it take to airport", "MAP_SEARCH:dir:airport"},
            {"eta to office", "MAP_SEARCH:dir:office"},
            {"what's the eta to home", "MAP_SEARCH:dir:home"},
            {"how long is the drive to mysore", "MAP_SEARCH:dir:mysore"},
            {"book ola auto to office", "AGENT"},
            {"book an ola mini to the airport", "AGENT"},
            {"call an uber", "RIDE:uber"},
            {"i need a cab to the airport", "RIDE"},
            {"get me a cab to office", "RIDE"},
            {"show my next meeting", "CALENDAR:next"},
            {"when is my next meeting", "CALENDAR:next"},
            {"what time is my next meeting", "CALENDAR:next"},
            {"do i have a meeting at 3", "CALENDAR:today"},
            {"am i free at 4 pm today", "CALENDAR:today"},
            {"is my evening free", "CALENDAR:today"},
            {"join the google meet", "SCREEN_TASK"},
            {"join the teams meeting", "SCREEN_TASK"},
            {"start the meeting", "SCREEN_TASK"},
            {"read my emails", "MAIL:list"},
            {"read the email from hdfc", "MAIL:from:hdfc"},
            {"read unread emails", "MAIL:list"},
            {"reply to the email from rahul saying i'll send it tomorrow", "SCREEN_TASK"},
            {"send priya a kiss emoji", "SEND_MESSAGE:priya"},
            {"send didi a smiley", "SEND_MESSAGE:didi"},
            {"send rahul a laughing emoji", "SEND_MESSAGE:rahul"},
            {"tell rahul ok thumbs up emoji", "SEND_MESSAGE:rahul"},
            {"message mom love you heart emoji", "SEND_MESSAGE:mom"},
            {"tell priya congratulations party popper", "SEND_MESSAGE:priya"},
            {"message rahul are you coming question mark", "SEND_MESSAGE:rahul"},
            {"text didi happy birthday exclamation mark", "SEND_MESSAGE:didi"},
            {"tell papa i reached full stop", "SEND_MESSAGE:papa"},
            {"message priya thank you so much smiley", "SEND_MESSAGE:priya"},
            {"send a heart to my wife", "SEND_MESSAGE:my wife"},
            {"send mom a good morning message", "SEND_MESSAGE:mom"},
            {"wish rahul happy birthday", "SEND_MESSAGE:rahul"},
            {"play the next video", "MEDIA:next"},
            {"play previous episode", "MEDIA:previous"},
            {"play the last song again", "MEDIA:previous"},
            {"repeat this song", "INFO:repeat_song:one"},
            {"stop playing after 20 minutes", "AUTOMATION_SAVE:once:in:1200"},
            {"turn off music after 15 minutes", "AUTOMATION_SAVE:once:in:900"},
            {"sleep timer 30 minutes", "AUTOMATION_SAVE:once:in:1800"},
            {"play arijit singh on youtube music", "SEARCH:youtube music"},
            {"play shreya ghoshal on jiosaavn", "SEARCH:jiosaavn"},
            {"play bollywood hits on gaana", "SEARCH:gaana"},
            {"play the latest episode of the ranveer show", "SEARCH:youtube"},
            {"play some devotional songs", "SEARCH:youtube"},
            {"play hanuman chalisa", "SEARCH:youtube"},
            {"play the news", "NEWS"},
            {"remind me to take an umbrella when i leave home", "INFO:moto14:place"},
            {"remind me to call rahul when i reach the station", "INFO:moto14:place"},
            {"remind me at the office to submit the report", "INFO:moto14:place"},
            {"remind me to buy milk on the way home", "INFO:moto14:place"},
            {"remind me to buy milk tonight", "REMINDER:20:00"},
            {"remind me to buy milk after office", "INFO:moto14:place"},
            {"remind me to buy milk this evening", "REMINDER:18:00"},
            {"remind me in an hour to drink water", "REMINDER:+3600"},
            {"remind me to drink water every 2 hours", "INFO:handy:every:2 hours"},
            {"call the last person who called", "CALL_BACK"},
            {"call back rahul", "CALL:rahul"},
            {"call the number that just called", "CALL_BACK"},
            {"call my last missed call", "CALL_BACK"},
            {"who was the last missed call", "MISSED_CALLS"},
            {"call him back", "CALL_BACK"},
            {"dial the last number again", "CALL_BACK"},
            {"how much space is left on my phone", "INFO:storage"},
            {"is my storage full", "INFO:storage"},
            {"how much memory is free", "INFO:moto14:status"},
            {"how much ram is free", "INFO:moto14:status"},
            {"how much mobile data is left", "INFO:moto14:data"},
            {"how much internet have i used this month", "INFO:moto14:data"},
            {"check my data balance", "INFO:moto14:data"},
            {"is wifi on", "INFO:moto14:status"},
            {"set an alarm for 6 tomorrow morning and switch on do not disturb", "ALARM:06:00 + DND:on"},
            {"alarm at 6 and dnd on", "ALARM:06:00 + DND:on"},
            {"set alarm for 5 30 am", "ALARM:05:30"},
            {"set an alarm for half past six", "ALARM:06:30"},
            {"set an alarm for quarter to seven", "ALARM:06:45"},
            {"set an alarm at 6:15 tomorrow", "ALARM:06:15"},
            {"snooze the alarm", "ALARM_CONTROL:snooze"},
            {"turn off all alarms", "ALARM_CONTROL:all"},
            {"delete the 6 am alarm", "ALARM_CONTROL:cancel:06:00"},
            {"switch off dnd at 7 am", "AUTOMATION_SAVE:once:at:07:00"},
            {"turn on bedtime mode", "DND:on"},
            {"put my phone on silent till morning", "QUIET_FOR:silent"},
            {"silence the phone for an hour", "QUIET_FOR:silent"},
    };

    static List<String> wrong() {
        List<String> wrong = new ArrayList<>();
        for (String[] s : SAID) {
            if (VoiceAccuracy4ProbeTest.fits(s[0], s[1])) continue;
            String goal = VoiceAccuracy4ProbeTest.agentGoal(s[0]);
            wrong.add(s[0] + "  =>  " + IndianPhrasingsProbeTest.shown(IndianPhrasingsProbeTest.route(s[0])) + (goal == null ? "" : "  [agent: " + goal + "]") + "   (want " + s[1] + ")");
        }
        return wrong;
    }

    @Test
    public void everyPhrasingLandsOnTheRightCommand() {
        assertTrue("at least 150 phrasings", SAID.length >= 150);
        List<String> wrong = wrong();
        assertEquals(wrong.size() + " of " + SAID.length + " routed wrong:\n" + String.join("\n", wrong), 0, wrong.size());
    }

    private static VoiceCommand one(String said) {
        List<VoiceCommand> got = IndianPhrasingsProbeTest.route(said);
        assertEquals(said, 1, got.size());
        return got.get(0);
    }

    /** A mark or an emoji said at the end is written as the mark; every other word of the message stays exactly as said. */
    @Test
    public void marksSaidAloudBecomeTheMarkAndTheWordsStay() {
        String[][] words = {
                {"tell rahul ok thumbs up", "rahul", "ok 👍"},
                {"tell rahul ok thumbs up emoji", "rahul", "ok 👍"},
                {"message priya good night smiley face", "priya", "good night 😊"},
                {"message priya thank you so much smiley", "priya", "thank you so much 😊"},
                {"text papa reached exclamation mark", "papa", "reached!"},
                {"text didi happy birthday exclamation mark", "didi", "happy birthday!"},
                {"message mom i'm on my way question mark", "mom", "i'm on my way?"},
                {"message rahul are you coming question mark", "rahul", "are you coming?"},
                {"tell papa i reached full stop", "papa", "i reached."},
                {"message mom love you heart emoji", "mom", "love you ❤️"},
                {"tell priya congratulations party popper", "priya", "congratulations 🎉"},
                {"tell didi happy birthday with a cake emoji", "didi", "happy birthday 🎂"},
                {"mummy ko heart bhejo", "mummy", "❤️"},
                {"send mom a heart", "mom", "❤️"},
                {"tell rahul i'm stuck in traffic, will be 10 minutes late", "rahul", "i'm stuck in traffic will be 10 minutes late"},
                {"message amma i'm coming late for dinner", "amma", "i'm coming late for dinner"},
                {"tell amit the meeting is postponed to monday", "amit", "the meeting is postponed to monday"},
                {"message didi can you pick up the kids today", "didi", "can you pick up the kids today"},
        };
        for (String[] w : words) {
            VoiceCommand c = one(w[0]);
            assertEquals(w[0], VoiceCommand.Type.SEND_MESSAGE, c.type);
            assertEquals(w[0], w[1], c.target.trim());
            assertEquals(w[0], w[2], c.message);
        }
        // The same words inside a sentence are the owner's words, not a mark.
        assertEquals("the bus came to a full stop", one("message rahul the bus came to a full stop").message);
        assertEquals("you broke my heart", VoiceCommand.parse("message priya you broke my heart").message);
        assertEquals("there is a question mark over it", one("tell rahul there is a question mark over it").message);
        // Sending still asks first.
        assertTrue(AgentRules.sensitive("send a message to rahul"));
    }

    /** "reply to the last email saying ..." is a Gmail reply by the screen agent with the exact words; its Send asks first. */
    @Test
    public void anEmailReplyGoesToGmailWithTheExactWordsAndAsksFirst() {
        String[][] mails = {
                {"reply to the last email saying I'll call back", "i'll call back"},
                {"reply to the last email saying ok noted", "ok noted"},
                {"reply to the email from rahul saying i'll send it tomorrow", "i'll send it tomorrow"},
                {"read my last email and reply saying will check", "will check"},
        };
        for (String[] m : mails) {
            VoiceCommand c = one(m[0]);
            assertEquals(m[0], VoiceCommand.Type.SCREEN_TASK, c.type);
            assertTrue(m[0] + " -> " + c.message, c.message.contains("gmail") && c.message.contains("\"" + m[1] + "\""));
            assertTrue(m[0], AgentRules.sensitive(c.message));
        }
        assertTrue(one("reply to the email from rahul saying i'll send it tomorrow").message.contains("from rahul"));
        // Never a WhatsApp message to a person called "the last email".
        assertTrue(one("reply to this email saying thanks").type != VoiceCommand.Type.SEND_MESSAGE);
        // The agent's tap on the Send or Reply button asks first.
        assertTrue(AgentRules.sensitive("Send"));
        assertTrue(AgentRules.sensitive("Reply"));
    }

    /** Joining a meeting is like a call: the screen agent does it, and its tap on Join asks first. */
    @Test
    public void joiningAMeetingAsksFirst() {
        for (String s : new String[]{"join my next meeting", "join the zoom call", "join the google meet", "agli meeting join karo"}) {
            VoiceCommand c = one(s);
            assertEquals(s, VoiceCommand.Type.SCREEN_TASK, c.type);
            assertTrue(s, AgentRules.sensitive(c.message));
        }
        assertTrue(AgentRules.sensitive("Join now"));
        assertTrue(AgentRules.sensitive("Join"));
        assertTrue(one("join the zoom call").message.contains("zoom"));
        // Asking about the meeting only reads it.
        assertEquals(VoiceCommand.Type.CALENDAR, one("show my next meeting").type);
    }

    /** A cab is never booked by Jarvis's own command: the agent's booking asks first, or the cab app just opens. */
    @Test
    public void cabsAskFirstAndMoneyIsRefused() {
        for (String s : new String[]{"book an ola to the airport", "book an uber to office", "book a rapido to office"}) {
            assertNotNull(s, VoiceAccuracy4ProbeTest.agentGoal(s));
            assertTrue(s, AgentRules.sensitive(VoiceAccuracy4ProbeTest.agentGoal(s)));
        }
        for (String s : new String[]{"pay 500 to rahul on gpay", "send 200 rupees to mom on phonepe", "check my bank balance", "recharge my phone with 299"})
            assertEquals(s, VoiceCommand.Type.MONEY, one(s).type);
    }

    /** A reminder tied to a place: Jarvis says plainly that it doesn't use the location, and sets no wrong time. */
    @Test
    public void placeRemindersAreExplainedNotSetAtAWrongTime() {
        String[][] places = {
                {"remind me to buy milk when I reach home", "buy milk"},
                {"remind me to buy milk on the way home", "buy milk"},
                {"remind me at the office to submit the report", "submit the report"},
                {"remind me to buy milk after office", "buy milk"},
                {"ghar pahunch ke doodh lene ki yaad dilana", "doodh lene"},
        };
        for (String[] p : places) {
            VoiceCommand c = one(p[0]);
            assertEquals(p[0], VoiceCommand.Type.INFO, c.type);
            assertEquals(p[0], "moto14:place", c.target);
            assertEquals(p[0], p[1], c.message);
            assertTrue(PlaceReminder.words(c.message).contains("I don't use your location"));
        }
        // A time of day is still a time.
        assertEquals(VoiceCommand.Type.REMINDER, one("remind me to buy milk this evening").type);
    }

    /** "navigate to office avoiding tolls": the route keeps away from tolls; the place is just "office". */
    @Test
    public void tollsAndHighwaysAreAvoided() {
        assertEquals("google.navigation:q=office&avoid=t", TravelMode.uri("office avoiding tolls"));
        assertEquals("google.navigation:q=office&avoid=t", TravelMode.uri("office avoid tolls"));
        assertEquals("google.navigation:q=airport&mode=l&avoid=h", TravelMode.uri("airport avoiding highways by bike"));
        assertEquals("google.navigation:q=home", TravelMode.uri("home"));
        assertEquals("google.navigation:q=office&avoid=t", TravelMode.uri(one("office ka rasta dikhao toll avoid karke").target));
        // "how long to boil an egg" is no route.
        assertTrue(VoiceCommand.parse("how long will it take to boil an egg").type != VoiceCommand.Type.MAP_SEARCH);
    }

    @Test
    public void noneRepeatsAnEarlierProbe() {
        java.util.Set<String> earlier = new java.util.HashSet<>();
        for (String[][] list : Arrays.asList(IndianPhrasingsProbeTest.SAID, VoiceAccuracy4ProbeTest.SAID, VoiceAccuracy5ProbeTest.SAID,
                VoiceAccuracy6ProbeTest.SAID, VoiceAccuracy7ProbeTest.SAID, VoiceAccuracy8ProbeTest.SAID, VoiceAccuracy9ProbeTest.SAID,
                ScreenVoiceProbeTest.SAID, TeluguVoiceProbeTest.SAID, FollowUpProbeTest.SAID))
            for (String[] s : list) earlier.add(s[0]);
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String[] s : SAID) {
            assertTrue("already in an earlier probe: " + s[0], !earlier.contains(s[0]));
            assertTrue("said twice: " + s[0], seen.add(s[0]));
        }
    }
}
