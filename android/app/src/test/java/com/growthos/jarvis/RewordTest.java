package com.growthos.jarvis;

import static org.junit.Assert.*;

import java.util.List;
import org.junit.Test;

/**
 * Wordings found misread by running some 900 everyday English, Hinglish and Tenglish commands through the parser
 * ({@link Reword}, {@link Understand}, {@link Everyday#messageSplits}).
 */
public class RewordTest {
    private static String p(String s) { VoiceCommand c = VoiceCommand.parse(s); return c.type + "|" + c.target + "|" + (c.message == null ? "" : c.message); }

    @Test public void hindiTimersWithoutAVerb() {
        assertEquals("TIMER|120|", p("2 minute ka timer"));
        assertEquals("TIMER|1800|", p("30 minute ka timer"));
        assertEquals("TIMER|120|", p("do minute ka timer"));
        assertEquals("TIMER|1800|", p("aadha ghanta ka timer"));
        assertEquals("TIMER|1800|", p("aadhe ghante ka timer laga do"));
    }

    @Test public void hindiQuestions() {
        assertEquals("DATE||", p("aaj ki date"));
        assertEquals("DATE||", p("aaj ki tareekh"));
        assertEquals("RECALL|name|", p("mera naam kya hai"));
        assertEquals("READ_SCREEN||", p("screen pe kya likha hai"));
        assertEquals("READ_SCREEN||", p("screen pe kya hai"));
        assertEquals("WEATHER||", p("bahar kitni garmi hai"));
    }

    @Test public void hindiSongsRidesAndTheWayHome() {
        assertEquals("MEDIA|next|", p("agla wala gaana"));
        assertEquals("MEDIA|previous|", p("pichla wala gaana"));
        assertEquals("RIDE|uber|", p("uber bulao"));
        assertEquals("RIDE|ola|", p("ola bulao"));
        assertEquals("NAVIGATE|home|", p("ghar ka rasta"));
        assertEquals("NAVIGATE|home|", p("ghar jaane ka rasta"));
        assertEquals("BRIGHTNESS|down|", p("brightness thodi kam karo"));
    }

    @Test public void hindiRemindersWithYaadDilaoFirst() {
        assertEquals("REMINDER|+600|paani peena hai", p("yaad dilao 10 minute baad paani peena hai"));
        assertEquals("REMINDER|+600|paani peena hai", p("yaad dilao ki paani peena hai 10 minute baad"));
        assertEquals("REMINDER_PLAN|tomorrow 08:00|bill bharna hai", p("kal subah yaad dilana ki bill bharna hai"));
    }

    @Test public void teluguCallsMessagesAndAlarms() {
        assertEquals("CALL|anna|", p("anna ki call kalupu"));
        assertEquals("CALL|ravi|", p("ravi ki call kalupu"));
        assertEquals("SEND_MESSAGE|ravi|hello", p("ravi ki message cheyyi hello ani"));
        assertEquals("SEND_MESSAGE|ravi|hello", p("ravi ki hello ani message cheyyi"));
        assertEquals("ALARM|06:00|", p("repu 6 gantalaki alarm pettu"));
        assertEquals("NAVIGATE|home|", p("inti ki dari chupinchu"));
    }

    @Test public void messagesSaidOtherWays() {
        assertEquals("SEND_MESSAGE|mom|what's for dinner", p("ask mom what's for dinner"));
        assertEquals("SEND_MESSAGE|ravi|where are you", p("ask ravi where are you"));
        assertEquals("SEND_MESSAGE|ravi|the meeting is cancelled", p("inform ravi that the meeting is cancelled"));
        assertEquals("SEND_MESSAGE|ravi|hello", p("send ravi a whatsapp saying hello"));
        assertEquals("SEND_MESSAGE|ravi|", p("whatsapp message ravi"));
        assertEquals("SEND_MESSAGE|ravi|please call me", p("send a message to ravi telling him to call me"));
        assertEquals("SEND_MESSAGE|ravi hi|", p("send a message on whatsapp to ravi hi")); // the contacts split "ravi" / "hi"
    }

    @Test public void assistantsAreNotPeopleToMessage() {
        assertNotEquals(VoiceCommand.Type.SEND_MESSAGE, VoiceCommand.parse("ask google what is the weather").type);
        assertNotEquals(VoiceCommand.Type.SEND_MESSAGE, VoiceCommand.parse("ask perplexity who won").type);
        assertEquals("him is nobody's name: it stays him, for the person named last", "SEND_MESSAGE|him|where are you", p("ask him where he is"));
    }

    @Test public void contactSplitsDropTheAppAndMessageTo() {
        assertSplit("tell ravi good morning on whatsapp", "ravi", "good morning");
        assertSplit("send ravi hello on whatsapp", "ravi", "hello");
        assertSplit("message to ravi hello", "ravi", "hello");
        assertSplit("message ravi hello how are you", "ravi", "hello how are you");
        assertSplit("text ravi to pick up milk", "ravi", "please pick up milk");
        assertSplit("message ravi to call me back", "ravi", "please call me back");
    }

    private static void assertSplit(String said, String name, String words) {
        List<String[]> splits = Everyday.messageSplits(said);
        for (String[] s : splits) if (s[0].equals(name)) { assertEquals(words, s[1]); return; }
        fail("no split with the name " + name + " for: " + said);
    }

    @Test public void callTargetsWithoutExtraWords() {
        assertEquals("CALL|ravi|", p("call ravi again"));
        assertEquals("CALL|ravi|", p("call ravi back"));
        assertEquals("CALL|100|", p("call 100"));
    }

    @Test public void phoneWordings() {
        assertEquals("RINGER|normal|", p("turn on the ringer"));
        assertEquals("RINGER|normal|", p("turn on ringer"));
        assertEquals("TORCH|on|", p("turn on the torture"));
        assertEquals("BRIGHTNESS|set:30|", p("lower the brightness to 30"));
        assertEquals("VOLUME|up|", p("volume up a little"));
        assertEquals("VOLUME|up|", p("increase volume by 2"));
        assertEquals("BRIGHTNESS|down|", p("brightness down a bit"));
        assertEquals("TOGGLE|mobile data|on", p("turn on internet"));
        assertEquals("TOGGLE|mobile data|off", p("turn off the internet"));
        assertEquals("PHONE_ACTION|power_menu|", p("power off"));
        assertEquals("TEXT_EDIT|clear|", p("erase everything"));
    }

    @Test public void alarmSaidAsOneNumberIsNotTheAlarmVolume() {
        assertEquals("ALARM|06:30|", p("set alarm 630"));
        assertEquals("ALARM|19:15|", p("alarm 715 pm"));
        assertEquals("STREAM_VOLUME|alarm:50|", p("alarm volume 50"));
        assertEquals("STREAM_VOLUME|alarm:100|", p("set alarm volume to max"));
        assertEquals("STREAM_VOLUME|call:80|", p("set call volume to 80"));
    }

    @Test public void weeklyAlarms() {
        assertEquals("ALARM|08:00|weekly:2", p("set an alarm for 8 am every monday"));
        assertEquals("ALARM|06:00|weekly:1", p("alarm at 6 on sundays"));
        assertEquals("ALARM|19:30|weekly:6", p("set an alarm for every friday at 7:30 pm"));
        assertEquals("ALARM|09:00|weekly:2", p("set alarm for mondays at 9"));
        assertEquals(VoiceCommand.Type.UNKNOWN, VoiceCommand.parse("set an alarm for 8 am on monday").type); // next Monday only: not a weekly alarm
        assertEquals(" every Monday", PhoneActions.repeatWords("weekly:2"));
        assertEquals(2, PhoneActions.weekDay("weekly:2"));
        assertEquals(0, PhoneActions.weekDay("daily"));
    }

    @Test public void screenAndAppWordings() {
        assertEquals("TAP|like|", p("like the video"));
        assertEquals("OPEN_APP|whatsapp|", p("check whatsapp"));
        assertEquals("SEARCH|youtube|cat videos", p("youtube cat videos"));
        assertEquals("SEARCH|youtube|kesariya", p("kesariya search karo youtube pe"));
        assertEquals("SETTINGS|bluetooth|", p("take me to bluetooth settings"));
        assertEquals("OPEN_CHAT|amma|", p("open whatsapp chat of amma"));
        assertEquals("MAP_SEARCH|restaurant|", p("find me a good restaurant"));
        assertEquals("NAVIGATE|office|", p("directions from home to office"));
    }

    @Test public void songsOfAKind() {
        assertEquals("SEARCH|youtube|hindi songs", p("play hindi songs"));
        assertEquals("SEARCH|youtube|telugu songs", p("play telugu songs"));
        assertEquals("SEARCH|youtube|believer", p("play believer"));
    }

    @Test public void moreWordings() {
        assertEquals("INFO|moto14:free|money|1000|INR|USD", p("how many dollars is 1000 rupees"));
        assertEquals("ALARM|05:00|", p("wake me up early tomorrow at 5"));
    }

    @Test public void moreHindi() {
        assertEquals("CALL|ravi|", p("ravi ko ek call lagao"));
        assertEquals("SEND_MESSAGE|ravi|kab aa raha hai", p("ravi se pucho kab aa raha hai"));
        assertEquals("ALARM|06:00|", p("alarm 6 baje ka"));
        assertEquals("TIMER|300|", p("5 minute ke liye timer"));
        assertEquals("WEATHER||tomorrow", p("baarish hogi kya kal"));
        assertEquals("TIME||", p("kitna baja"));
        assertEquals("MEDIA|next|", p("koi aur gaana chalao"));
        assertEquals("INFO|moto14:food|pizza", p("pizza mangwao"));
        assertEquals("BRIEFING||", p("mera din kaisa hai"));
        assertEquals("CALENDAR|today|", p("calendar dikhao"));
        assertEquals("MAP_SEARCH|atm|", p("nearest atm kahan hai"));
        assertEquals("MAP_SEARCH|dir:station|", p("yahan se station kitna door hai"));
    }

    @Test public void moreTelugu() {
        assertEquals("CALL|amma|", p("call cheyyi amma ki"));
        assertEquals("VOLUME|down|", p("volume taggiinchu"));
        assertEquals("VOLUME|up|", p("sound peddadi cheyyi"));
        assertEquals("ALARM|07:00|", p("repu 7 ki alarm"));
        assertEquals("PHOTO|photo|", p("photo teeyandi"));
        assertEquals("HOME||", p("home screen ki vellu"));
        assertEquals("DATE||", p("eroju date enti"));
        assertEquals("WEATHER||", p("vaanalu padathaya"));
    }

    @Test public void screenAndPhoneExtras() {
        assertEquals("SCROLL|up|", p("go to the previous page"));
        assertEquals("REPLY||ok", p("reply to the notification saying ok"));
        assertEquals("SETTINGS|wifi|", p("what's the wifi password"));
        assertEquals("SEARCH|play store|instagram", p("download instagram"));
        assertEquals("MAP_SEARCH|dir:office|", p("any traffic on the way to office"));
        assertNotEquals(VoiceCommand.Type.SEARCH, VoiceCommand.parse("download the video").type); // no app: not the Play Store
        assertEquals(VoiceCommand.Type.UNKNOWN, VoiceCommand.parse("play at 2x speed").type); // no song called "at 2x speed"
        assertEquals("SEARCH|youtube|at my worst", p("play at my worst")); // a song that starts with "at"
        assertEquals(VoiceCommand.Type.UNKNOWN, VoiceCommand.parse("how far is the moon").type); // a question, not a trip
    }

    @Test public void callsAndMeetingsAskedAbout() {
        assertEquals("MISSED_CALLS||", p("did ravi call me"));
        assertEquals("MISSED_CALLS||", p("ravi ka call aaya tha kya"));
        assertEquals("CALENDAR|tomorrow|", p("kal ki meeting"));
        assertEquals("CALENDAR|today|", p("aaj ki meetings"));
    }

    @Test public void questionsStillGoToTheBrain() {
        assertEquals(VoiceCommand.Type.UNKNOWN, VoiceCommand.parse("who is the prime minister of india").type);
        assertEquals(VoiceCommand.Type.UNKNOWN, VoiceCommand.parse("what is the capital of france").type);
        assertEquals(VoiceCommand.Type.UNKNOWN, VoiceCommand.parse("write a poem about the rain").type);
    }
}
