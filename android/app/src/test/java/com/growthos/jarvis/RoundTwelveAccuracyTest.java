package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import org.junit.Test;

/**
 * Round 12: everyday commands as a phone in India hears them (Indian English, Hinglish, Telugu-English). Each row is
 * {said, type, target, message}; "" means that slot is empty. The first table used to fail (not understood, or a junk
 * slot such as the contact "papa's number"); the second already worked and must keep working.
 */
public class RoundTwelveAccuracyTest {

    private static final String[][] FIXED = {
            {"dial papa's number", "CALL", "papa", ""},
            {"give a call to suresh", "CALL", "suresh", ""},
            {"send whatsapp to ravi I am coming", "SEND_MESSAGE", "ravi", "i am coming"},
            {"send sms to priya call me back", "SMS", "priya", "call me back"},
            {"whatsapp karo amma ko ki khana kha liya", "SEND_MESSAGE", "amma", "khana kha liya"},
            {"timer 5 minute ka lagao", "TIMER", "300", ""},
            {"yaad dilana kal 10 baje meeting hai", "REMINDER_PLAN", "tomorrow 10:00", "meeting"},
            {"mujhe 5 baje yaad dilana doodh lana hai", "REMINDER", "05:00", "doodh lana"},
            {"petrol pump kahan hai", "MAP_SEARCH", "petrol pump", ""},
            {"make a note to call the plumber", "NOTE", "", "call the plumber"},
            {"call mom's mobile", "CALL", "mom", ""},
            {"dial amma's number", "CALL", "amma", ""},
            {"put a call to ravi", "CALL", "ravi", ""},
            {"whatsapp message to ravi I'm late", "SEND_MESSAGE", "ravi", "i'm late"},
            {"send message to amma I'm on the way", "SEND_MESSAGE", "amma", "i'm on the way"},
            {"sms papa reached safely", "SMS", "papa", "reached safely"},
            {"message ravi", "SEND_MESSAGE", "ravi", ""},
            {"reminder for tomorrow 10 am meeting", "REMINDER_PLAN", "tomorrow 10:00", "meeting"},
            {"sound badhao", "VOLUME", "up", ""},
            {"on the wifi", "TOGGLE", "wifi", "on"},
            {"off the bluetooth", "TOGGLE", "bluetooth", "off"},
            {"on the torch", "TORCH", "on", ""},
            {"off the torch", "TORCH", "off", ""},
            {"brightness full karo", "BRIGHTNESS", "max", ""},
            {"home ki taraf navigate karo", "NAVIGATE", "home", ""},
            {"hospital kahan hai", "MAP_SEARCH", "hospital", ""},
            {"atm kahan hai", "MAP_SEARCH", "atm", ""},
            {"time batao", "TIME", "", ""},
            {"date batao", "DATE", "", ""},
            {"note this down buy vegetables", "NOTE", "", "buy vegetables"},
            {"missed calls dikhao", "MISSED_CALLS", "", ""},
            {"whatsapp to amma reached home", "SEND_MESSAGE", "amma", "reached home"},
            {"alarm set for 6 o'clock", "ALARM", "06:00", ""},
            {"show my alarms", "NEXT_ALARM", "", ""},
            {"show nearby atms", "MAP_SEARCH", "atms", ""},
            {"traffic to office", "MAP_SEARCH", "dir:office", ""},
            {"is there traffic on the way home", "MAP_SEARCH", "dir:home", ""},
            {"weather kaisa hai kal", "WEATHER", "", "tomorrow"},
            {"kal barish hogi kya", "WEATHER", "", "tomorrow"},
            {"humidity today", "WEATHER", "", ""},
            {"phone charge kitna hai", "BATTERY", "", ""},
            {"today is which day", "DATE", "", ""},
            {"restart the phone", "PHONE_ACTION", "power_menu", ""},
            {"switch off the phone", "PHONE_ACTION", "power_menu", ""},
            {"call amma garu", "CALL", "amma", ""},
            {"nannaku phone chey", "CALL", "nanna", ""},
            {"ravi ki whatsapp lo hi ani pampu", "SEND_MESSAGE", "ravi", "hi"},
            {"torch veyyi", "TORCH", "on", ""},
            {"torch aarpu", "TORCH", "off", ""},
            {"wifi aan cheyyi", "TOGGLE", "wifi", "on"},
            {"bluetooth aapu", "TOGGLE", "bluetooth", "off"},
            {"volume taggiyyi", "VOLUME", "down", ""},
            {"kindly call ravi", "CALL", "ravi", ""},
            {"do one thing call amma", "CALL", "amma", ""},
            {"call amma's phone", "CALL", "amma", ""},
            {"whatsapp to ravi", "SEND_MESSAGE", "ravi", ""},
            {"whatsapp ravi", "SEND_MESSAGE", "ravi", ""},
            {"send whatsapp amma i reached", "SEND_MESSAGE", "amma", "i reached"},
            {"message to ravi", "SEND_MESSAGE", "ravi", ""},
            {"message to ravi i am late", "SEND_MESSAGE", "ravi", "i am late"},
            {"text to ravi", "SEND_MESSAGE", "ravi", ""},
            {"on torch", "TORCH", "on", ""},
            {"off wifi", "TOGGLE", "wifi", "off"},
            {"on bluetooth", "TOGGLE", "bluetooth", "on"},
            {"on data", "TOGGLE", "mobile data", "on"},
            {"off the data", "TOGGLE", "mobile data", "off"},
            {"on the location", "TOGGLE", "location", "on"},
            {"volume increase", "VOLUME", "up", ""},
            {"volume decrease", "VOLUME", "down", ""},
            {"play next", "MEDIA", "next", ""},
            {"play previous", "MEDIA", "previous", ""},
            {"timer of 15 minutes", "TIMER", "900", ""},
            {"reminder at 9 pm take tablets", "REMINDER", "21:00", "take tablets"},
            {"today date", "DATE", "", ""},
            {"whatsapp pe ravi ko message bhejo ki main late hoon", "SEND_MESSAGE", "ravi", "main late hoon"},
            {"amma ko sms karo", "SMS", "amma", ""},
            {"ringer on karo", "RINGER", "normal", ""},
            {"brightness thoda badhao", "BRIGHTNESS", "up", ""},
            {"nearest hospital dikhao", "MAP_SEARCH", "hospital", ""},
            {"paas mein petrol pump", "MAP_SEARCH", "petrol pump", ""},
            {"aaj barish hogi kya", "WEATHER", "", ""},
            {"2 ghante ka timer", "TIMER", "7200", ""},
            {"saare alarm delete karo", "ALARM_CONTROL", "all", ""},
            {"note karo doodh lana hai", "NOTE", "", "doodh lana hai"},
    };

    private static final String[][] STILL_RIGHT = {
            {"ring amma", "CALL", "amma", ""},
            {"phone karo bhaiya ko", "CALL", "bhaiya", ""},
            {"whatsapp video call to priya", "WHATSAPP_CALL", "priya", "video"},
            {"call 9876543210", "CALL", "9876543210", ""},
            {"message amma that I reached home", "SEND_MESSAGE", "amma", "i reached home"},
            {"whatsapp mom good night", "SEND_MESSAGE", "mom", "good night"},
            {"set alarm for 5:30", "ALARM", "05:30", ""},
            {"alarm pettu 6 ki", "ALARM", "06:00", ""},
            {"turn off the alarm", "ALARM_CONTROL", "dismiss", ""},
            {"play arijit singh songs on youtube", "SEARCH", "youtube", "arijit singh songs"},
            {"next song", "MEDIA", "next", ""},
            {"stop the music", "MEDIA", "pause", ""},
            {"play the news on youtube", "SEARCH", "youtube", "the news"},
            {"awaaz kam karo", "VOLUME", "down", ""},
            {"turn on wifi", "TOGGLE", "wifi", "on"},
            {"bluetooth off", "TOGGLE", "bluetooth", "off"},
            {"flashlight off", "TORCH", "off", ""},
            {"reduce brightness", "BRIGHTNESS", "down", ""},
            {"hotspot on karo", "TOGGLE", "hotspot", "on"},
            {"flight mode band karo", "TOGGLE", "airplane mode", "off"},
            {"open google pay", "OPEN_APP", "google pay", ""},
            {"open instagram", "OPEN_APP", "instagram", ""},
            {"open play store", "OPEN_APP", "play store", ""},
            {"take a selfie", "PHOTO", "selfie", ""},
            {"directions to charminar", "NAVIGATE", "charminar", ""},
            {"show me the route to work", "NAVIGATE", "work", ""},
            {"weather in hyderabad tomorrow", "WEATHER", "hyderabad", "tomorrow"},
            {"what time is it", "TIME", "", ""},
            {"take a note buy milk and eggs", "NOTE", "", "buy milk and eggs"},
            {"take a screenshot", "SCREENSHOT", "", ""},
            {"call amma now", "CALL", "amma", ""},
            {"dial amma", "CALL", "amma", ""},
            {"stop the alarm", "ALARM_CONTROL", "dismiss", ""},
            {"timer for 5 minutes", "TIMER", "300", ""},
            {"play songs", "MEDIA", "play", ""},
            {"gaana chalao", "MEDIA", "play", ""},
            {"volume kam karo", "VOLUME", "down", ""},
            {"turn wifi off", "TOGGLE", "wifi", "off"},
            {"brightness badhao", "BRIGHTNESS", "up", ""},
            {"turn off hotspot", "TOGGLE", "hotspot", "off"},
            {"gps on", "TOGGLE", "location", "on"},
            {"open whatsapp", "OPEN_APP", "whatsapp", ""},
            {"open maps", "OPEN_APP", "maps", ""},
            {"open spotify", "OPEN_APP", "spotify", ""},
            {"how do i get to the railway station", "NAVIGATE", "the railway station", ""},
            {"what's the temperature", "WEATHER", "", ""},
            {"charging kitni hai", "BATTERY", "", ""},
            {"call amma on whatsapp", "WHATSAPP_CALL", "amma", "voice"},
            {"phone ravi", "CALL", "ravi", ""},
            {"whatsapp ravi that I will be late", "SEND_MESSAGE", "ravi", "i will be late"},
            {"alarm for 5 30 am", "ALARM", "05:30", ""},
            {"play hanuman chalisa", "SEARCH", "youtube", "hanuman chalisa"},
            {"play lofi music", "SEARCH", "youtube", "lofi music"},
            {"volume thagginchu", "VOLUME", "down", ""},
            {"silent lo pettu", "RINGER", "silent", ""},
            {"open google", "OPEN_APP", "google", ""},
            {"book an uber", "RIDE", "uber", ""},
            {"battery kitna hai", "BATTERY", "", ""},
            {"what's the time now", "TIME", "", ""},
            {"what's on my shopping list", "LIST_READ", "shopping", ""},
            {"take a screenshot please", "SCREENSHOT", "", ""},
            {"repu 6 ki alarm pettu", "ALARM", "06:00", ""},
            {"battery entha undi", "BATTERY", "", ""},
            {"call papa mobile", "CALL", "papa mobile", ""},
            {"send text to priya ok", "SEND_MESSAGE", "priya ok", ""},
            {"on dnd", "DND", "on", ""},
            {"full brightness", "BRIGHTNESS", "max", ""},
            {"resume the song", "MEDIA", "play", ""},
            {"set the alarm for 4:45 am", "ALARM", "04:45", ""},
            {"remind me after 1 hour to check the oven", "REMINDER", "+3600", "check the oven"},
            {"directions to home", "NAVIGATE", "home", ""},
            {"weather report", "WEATHER", "", ""},
            {"how much battery", "BATTERY", "", ""},
            {"what's today", "DATE", "", ""},
            {"torch chalu karo", "TORCH", "on", ""},
            {"data band karo", "TOGGLE", "mobile data", "off"},
            {"vibrate pe daalo", "RINGER", "vibrate", ""},
            {"photo lo", "PHOTO", "photo", ""},
            {"ghar ka rasta dikhao", "NAVIGATE", "ghar", ""},
            {"kal ka mausam", "WEATHER", "", "tomorrow"},
            {"pichla gaana", "MEDIA", "previous", ""},
    };

    private static void check(String[][] rows) {
        for (String[] r : rows) {
            VoiceCommand c = VoiceCommand.parse(r[0]);
            assertEquals(r[0], r[1], c.type.name());
            assertEquals(r[0] + " (target)", r[2], c.target.trim());
            assertEquals(r[0] + " (message)", r[3], c.message.trim());
        }
    }

    @Test public void fixedPhrasesAreUnderstood() { check(FIXED); }

    @Test public void phrasesThatWorkedStillWork() { check(STILL_RIGHT); }

    @Test public void appWordsAfterWhatsappAreNotContacts() {
        for (String s : new String[]{"whatsapp open", "whatsapp close", "message sent", "message delivered", "whatsapp status",
                "whatsapp backup", "whatsapp mute", "message karo", "whatsapp karo", "message bhejo", "text size", "whatsapp launch", "text to speech", "whatsapp download"})
            assertNotEquals(s, VoiceCommand.Type.SEND_MESSAGE, VoiceCommand.parse(s).type);
        assertEquals(VoiceCommand.Type.OPEN_APP, VoiceCommand.parse("whatsapp open").type);
        assertEquals("whatsapp", VoiceCommand.parse("whatsapp open").target);
    }

    @Test public void cancellingAnAlarmWithNoTimeStillAsksWhich() {
        for (String s : new String[]{"cancel my alarm", "cancel the alarm", "cancel alarm"})
            assertEquals(s, VoiceCommand.Type.UNKNOWN, VoiceCommand.parse(s).type);
    }

    @Test public void thisNumberIsNotAPossessive() {
        assertEquals("call this number", Phrasings.rewrite("call this number"));
        assertEquals("call papa", Phrasings.rewrite("dial papa's number"));
        assertEquals("call amma", Phrasings.rewrite("call amma's mobile number"));
    }

    @Test public void onAndOffOnlyForSwitches() {
        assertEquals("turn on the wifi", Phrasings.rewrite("on the wifi"));
        assertEquals("on the way", Phrasings.rewrite("on the way"));
        assertEquals("off the record", Phrasings.rewrite("off the record"));
    }

    @Test public void hindiReminderInSpokenOrder() {
        assertEquals("yaad dilana", SaidInIndia.reminder("yaad dilana"));
        assertEquals("yaad dila dena 5 baje", SaidInIndia.reminder("yaad dila dena 5 baje"));
        assertEquals("kal 10 baje meeting", SaidInIndia.reminder("kal 10 baje meeting"));
        VoiceCommand c = VoiceCommand.parse("mujhe shaam 6 baje yaad dila dena ki ravi ko call karna hai");
        assertEquals(VoiceCommand.Type.REMINDER, c.type);
        assertEquals("18:00", c.target);
        assertEquals("ravi ko call karna", c.message);
    }

    @Test public void teluguMessageLosesWhatsappLo() {
        assertEquals("ravi ki hi ani message pampu", HeardGaps.fix("ravi ki whatsapp lo hi ani pampu"));
        assertEquals("amma ki nenu vastunna ani message pampu", HeardGaps.fix("amma ki whatsapp lo nenu vastunna ani message pampu"));
        assertEquals("ravi ko message bhejo ki hi", HeardGaps.fix("whatsapp pe ravi ko message bhejo ki hi"));
    }

    @Test public void kindlyAndDoOneThingAreDropped() {
        assertEquals("call ravi", HeardCleanup.tidy("Kindly call Ravi"));
        assertEquals("call amma", HeardCleanup.tidy("do one thing, call amma"));
    }
}
