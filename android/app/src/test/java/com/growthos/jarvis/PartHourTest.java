package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Times said the Indian way ("tomorrow morning 5"), and everyday words that used to wait for the online AI. */
public class PartHourTest {
    private static void is(String said, VoiceCommand.Type type, String target, String message) {
        VoiceCommand c = VoiceCommand.parse(said);
        assertEquals(said, type + " | " + target + " | " + message, c.type + " | " + c.target + " | " + c.message);
    }

    private static void is(String said, VoiceCommand.Type type, String target) { is(said, type, target, ""); }

    @Test public void anAlarmRingsAtTheHourThatWasSaid() {
        for (String s : new String[]{"wake me up tomorrow morning 5", "wake me tomorrow morning 5", "wake me up at morning 5", "wake me up by morning 5", "get me up at morning 5",
                "set alarm tomorrow morning 5", "set an alarm for morning 5", "alarm tomorrow morning 5", "tomorrow morning 5 alarm", "morning 5 o'clock alarm", "tomorrow 5 am alarm",
                "kal subah 5 alarm", "repu poddunna 5 alarm", "udayam 5 alarm pettu"}) is(s, VoiceCommand.Type.ALARM, "05:00");
        for (String s : new String[]{"set alarm for tomorrow morning 5 30", "set alarm tomorrow morning at 5 30", "wake me up at 5 30 tomorrow morning"}) is(s, VoiceCommand.Type.ALARM, "05:30");
        is("alarm evening 6", VoiceCommand.Type.ALARM, "18:00");
        is("wake me up at night 2", VoiceCommand.Type.ALARM, "02:00");
        is("set alarm for today night 11 30", VoiceCommand.Type.ALARM, "23:30");
        is("wake me up today evening 5", VoiceCommand.Type.ALARM, "17:00");
        is("wake me up after one and half hour", VoiceCommand.Type.TIMER, "5400");
        is("timer one and half hour", VoiceCommand.Type.TIMER, "5400");
        assertEquals("06:00", VoiceCommand.parse("set alarm for monday morning 6").target);
    }

    @Test public void aReminderKeepsItsHour() {
        is("remind me to call ravi today evening at 6", VoiceCommand.Type.REMINDER, "18:00", "call ravi"); // was 6 in the morning
        is("remind me to call ravi today evening 6", VoiceCommand.Type.REMINDER, "18:00", "call ravi");
        is("remind me to take medicine tomorrow morning 8", VoiceCommand.Type.REMINDER_PLAN, "tomorrow 08:00", "take medicine");
        is("remind me to pay rent monday morning 9", VoiceCommand.Type.REMINDER_PLAN, "dow:1 09:00", "pay rent"); // was 8, "pay rent 9"
        is("remind me at evening 6 to call amma", VoiceCommand.Type.REMINDER, "18:00", "call amma");
        is("remind me every morning 5 to drink water", VoiceCommand.Type.REMINDER_PLAN, "daily 05:00", "drink water"); // was once, "every to drink water"
        is("call ravi tomorrow morning 9", VoiceCommand.Type.REMINDER_PLAN, "tomorrow 09:00", "call ravi"); // was 8, "9 to call ravi"
        is("call ravi today evening 6", VoiceCommand.Type.REMINDER, "18:00", "call ravi"); // was a call to "ravi today evening 6"
        is("remind me tonight 11 30 to lock the door", VoiceCommand.Type.REMINDER, "23:30", "lock the door"); // was 8 pm, "11 30 to lock the door"
        is("remind me today night 9 to lock the door", VoiceCommand.Type.REMINDER, "21:00", "lock the door");
        is("remind me 2 hours later to eat", VoiceCommand.Type.REMINDER, "+7200", "eat");
        is("remind me half an hour later to call amma", VoiceCommand.Type.REMINDER, "+1800", "call amma");
        is("schedule a meeting today evening 5", VoiceCommand.Type.CAL_ADD, "today 17:00", "Meeting");
        is("add meeting tomorrow evening 4", VoiceCommand.Type.CAL_ADD, "tomorrow 16:00", "Meeting"); // was 6 pm, "Meeting 4"
    }

    @Test public void aCountIsNoTimeAndAMessageKeepsItsWords() {
        is("remind me every morning 5 minutes to meditate", VoiceCommand.Type.REMINDER_PLAN, "daily 08:00", "5 minutes to meditate");
        is("remind me tomorrow morning 2 tablets", VoiceCommand.Type.REMINDER_PLAN, "tomorrow 08:00", "2 tablets");
        is("remind me about the morning 5 km run at 6", VoiceCommand.Type.REMINDER, "06:00", "the morning 5 km run");
        is("tell ravi i will come tomorrow morning 9", VoiceCommand.Type.SEND_MESSAGE, "ravi", "i will come tomorrow morning 9");
        is("message ravi tomorrow morning 9 saying see you tomorrow morning 10", VoiceCommand.Type.SEND_LATER, "ravi", "see you tomorrow morning 10");
        for (String s : new String[]{"what is on tv tomorrow night 9", "morning 12 alarm", "remind me to take tablets morning 8 and night 9", "good morning", ""}) assertEquals(s, PartHour.fix(s));
        assertEquals(null, PartHour.fix(null));
    }

    @Test public void clickAPhotoIsAPhoto() {
        for (String s : new String[]{"click a photo of me", "click a picture of this", "click one photo", "click our photo", "take a photo of me", "take a picture of my dog"}) is(s, VoiceCommand.Type.PHOTO, "photo");
        is("take a selfie with my friend", VoiceCommand.Type.PHOTO, "selfie");
        is("click the photo", VoiceCommand.Type.TAP, "photo"); // one that is on the screen
    }

    @Test public void everydayWordsNeedNoOnlineAi() {
        is("cut the phone", VoiceCommand.Type.CALL_CONTROL, "end");
        assertEquals("left to ring, not refused", VoiceCommand.Type.CANCEL, VoiceCommand.parse("don't pick the call").type);
        is("keep silent mode", VoiceCommand.Type.RINGER, "silent");
        is("keep silent", VoiceCommand.Type.UNKNOWN, "keep silent"); // said to Jarvis: the phone still rings
        is("increase the light", VoiceCommand.Type.BRIGHTNESS, "up");
        is("kitna time hua", VoiceCommand.Type.TIME, "");
        is("how much charging is there", VoiceCommand.Type.BATTERY, "");
        is("kindaki", VoiceCommand.Type.SCROLL, "down");
        is("paiki", VoiceCommand.Type.SCROLL, "up");
        is("lock chey", VoiceCommand.Type.LOCK, "");
        is("kya barish hogi", VoiceCommand.Type.WEATHER, "");
        is("vaartalu cheppu", VoiceCommand.Type.NEWS, "");
        is("india ka score", VoiceCommand.Type.SEARCH, "", "india score today");
        is("charminar ela vellali", VoiceCommand.Type.NAVIGATE, "charminar");
        is("go back to youtube", VoiceCommand.Type.OPEN_APP, "youtube");
        assertEquals(VoiceCommand.Type.UNKNOWN, VoiceCommand.parse("go back to school").type);
        is("play it at double speed", VoiceCommand.Type.UNKNOWN, "play it at double speed"); // was a search for "at double speed"
        is("raasuko paalu teesukuravali", VoiceCommand.Type.NOTE, "", "paalu teesukuravali");
    }
}
