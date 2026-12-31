package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** Dec 14 voice additions: flip for Do Not Disturb, emoji, jokes, notes, live numbers, Telugu family words and more. */
public class RoundSixteenTest {
    private static VoiceCommand p(String s) { return VoiceCommand.parse(s); }

    @Test public void flipForDoNotDisturbTurnsOnAndOffByVoiceAndByLayingThePhoneDown() {
        for (String on : new String[]{"turn on flip for dnd", "enable flip to do not disturb", "flip for dnd on karo", "turn on face down for dnd"})
            assertEquals(on, "moto14:flipdnd|on", p(on).target + "|" + p(on).message);
        assertEquals("moto14:flipdnd|off", p("turn off flip for do not disturb").target + "|" + p("turn off flip for do not disturb").message);
        assertEquals("moto14:flipdnd|off", p("flip for dnd band karo").target + "|" + p("flip for dnd band karo").message);
        assertNull(FlipForDnd.parse("flip a coin"));
        FlipForDnd.Flips f = new FlipForDnd.Flips();
        assertEquals(0, f.feed(-9.6f, 0));
        assertEquals(0, f.feed(-9.6f, 1500)); // turned over in the hand: not yet
        assertEquals(1, f.feed(-9.7f, 2100)); // lying face down: Do Not Disturb on
        assertEquals(0, f.feed(-9.7f, 5000)); // only once
        assertEquals(0, f.feed(2f, 6000));
        assertEquals(-1, f.feed(5f, 6800)); // picked up: off again
        assertEquals(0, f.feed(9.8f, 9000));
        FlipForDnd.Flips g = new FlipForDnd.Flips();
        g.feed(-9.6f, 0); assertEquals(0, g.feed(-1f, 1900)); assertEquals(0, g.feed(-9.6f, 2100)); // lifted before 2 s: starts over
    }

    @Test public void aScreenshotSentToSomeoneAndNotificationsSilencedInHindiAndTelugu() {
        for (String x : new String[]{"screenshot chesi ravi ki pampu", "screenshot lekar ravi ko bhejo", "ek screenshot le ke ravi ko bhejo"})
            assertEquals(x, "SHARE_SCREEN|ravi", p(x).type + "|" + p(x).target);
        for (String x : new String[]{"notification band karo", "notifications off karo", "turn off all notifications"})
            assertEquals(x, "DND|on", p(x).type + "|" + p(x).target);
        assertEquals("DND|off", p("notifications on karo").type + "|" + p("notifications on karo").target);
        assertEquals("READ_NOTIFICATIONS", String.valueOf(p("read my notifications").type));
    }

    @Test public void shareMyLocationWithNobodyNamedAsksWhoThenSendsIt() {
        for (String x : new String[]{"share my location", "send my live location", "location bhejo", "mera location bhejo", "naa location pampu", "location share karo"}) {
            assertEquals(x, VoiceCommand.Type.UNKNOWN, p(x).type);
            assertEquals(x, AskMissing.Kind.LOCATION, AskMissing.bare(x));
        }
        assertEquals("send my location to ravi", AskMissing.complete(AskMissing.Kind.LOCATION, "Ravi"));
        assertEquals("send my location to amma", AskMissing.complete(AskMissing.Kind.LOCATION, "amma ko"));
        assertEquals("send my location to ravi kumar", AskMissing.complete(AskMissing.Kind.LOCATION, "to ravi kumar"));
        assertNull(AskMissing.complete(AskMissing.Kind.LOCATION, "nobody"));
        assertNull(AskMissing.complete(AskMissing.Kind.LOCATION, "i don't know who should get it"));
        assertEquals("OPEN_CHAT|ravi|location", p("send my location to ravi").type + "|" + p("send my location to ravi").target + "|" + p("send my location to ravi").message);
        assertNull(AskMissing.bare("share my location with ravi"));
    }

    @Test public void yeMessageBhejoKiAndEeMessagePampuAniSendTheWordsAfterIt() {
        assertEquals("SEND_MESSAGE|ravi|aa jao", p("ravi ko ye message bhejo ki aa jao").type + "|" + p("ravi ko ye message bhejo ki aa jao").target + "|" + p("ravi ko ye message bhejo ki aa jao").message);
        assertEquals("amma|main late hoon", p("amma ko ek message bhejo ki main late hoon").target + "|" + p("amma ko ek message bhejo ki main late hoon").message);
        assertEquals("ravi|aa jao", p("ravi ki ee message pampu aa jao ani").target + "|" + p("ravi ki ee message pampu aa jao ani").message);
    }

    @Test public void aSongAskedForRightAfterOpeningYouTubePlaysThereNotAsAnAppName() {
        assertEquals("[youtube kholo, youtube pe kesariya chalao]", String.valueOf(MultiTask.parts("youtube kholo aur kesariya chalao")));
        assertEquals("[youtube open, youtube lo kesariya pettu]", String.valueOf(MultiTask.parts("youtube open chesi kesariya pettu")));
        assertEquals("[spotify open, spotify lo believer pettu]", String.valueOf(MultiTask.parts("spotify open chesi believer pettu")));
        assertEquals("[youtube kholo, torch on karo]", String.valueOf(MultiTask.parts("youtube kholo aur torch on karo")));
        assertEquals("SEARCH|youtube|kesariya", p("youtube pe kesariya chalao").type + "|" + p("youtube pe kesariya chalao").target + "|" + p("youtube pe kesariya chalao").message);
    }

    @Test public void aNamedEmojiIsSentAsTheEmojiAndANamelessOneIsNotGuessed() {
        for (String x : new String[]{"send ravi a heart emoji", "ravi ko heart emoji bhejo", "ravi ki heart emoji pampu", "send a heart emoji to ravi"})
            assertEquals(x, "SEND_MESSAGE|ravi|\u2764\uFE0F", p(x).type + "|" + p(x).target + "|" + p(x).message);
        assertEquals("\uD83D\uDC4D", p("ravi ko thumbs up emoji bhejo").message);
        assertEquals("\uD83D\uDE4F", p("amma ko namaste emoji bhejo").message);
        for (String x : new String[]{"ravi ki emoji pampu", "ravi ko emoji bhejo", "send an emoji to ravi"})
            assertEquals(x, VoiceCommand.Type.UNKNOWN, p(x).type);
    }

    @Test public void aJokeIsToldAtOnceWithoutTheInternetAndDoesNotRepeatTooSoon() {
        for (String x : new String[]{"tell me a joke", "ek joke sunao", "oka joke cheppu", "another joke", "make me laugh"})
            assertEquals(x, "moto14:joke", p(x).target);
        java.util.Set<String> heard = new java.util.HashSet<>();
        for (int i = 0; i < Jokes.count(); i++) assertTrue(heard.add(Jokes.next()));
        assertNull(Jokes.parse("send a joke to ravi"));
    }

    @Test public void liveNumbersLikeTheScoreOrGoldRateComeFromAGoogleSearch() {
        assertEquals("SEARCH|cricket score today", p("cricket score batao").type + "|" + p("cricket score batao").message);
        assertEquals("cricket score today", p("what's the cricket score").message);
        assertEquals("dollar rate today", p("dollar ka rate kya hai").message);
        assertEquals("gold rate today", p("sone ka bhav kya hai").message);
        assertEquals("gold rate today", p("bangaram rate entha").message);
        assertEquals("petrol price today", p("petrol price entha").message);
        assertEquals("PHONE_ACTION|power_menu", p("restart karo").type + "|" + p("restart karo").target);
        assertEquals("moto14:catchup", p("mere paas kitne messages hain").target);
    }

    @Test public void aNoteWithNothingToWriteAsksWhatNeverSavesTheWordBanao() {
        for (String x : new String[]{"note banao", "ek note banao", "take a note", "make a note", "note likho", "oka note raasko"}) {
            assertEquals(x, VoiceCommand.Type.UNKNOWN, p(x).type);
            assertEquals(x, AskMissing.Kind.NOTE, AskMissing.bare(x));
        }
        String whole = AskMissing.complete(AskMissing.Kind.NOTE, "doodh lana hai");
        assertEquals("NOTE|doodh lana hai", p(whole).type + "|" + p(whole).message);
        assertNull(AskMissing.complete(AskMissing.Kind.NOTE, "rehne do"));
        assertEquals("buy milk", p("take a note buy milk").message);
        assertEquals("doodh lana hai", p("note likho doodh lana hai").message);
    }

    @Test public void phoneRingKaroFindsThePhoneAndWifiPasswordOpensWifiSettings() {
        for (String x : new String[]{"phone ring karo", "mera phone dhundo", "naa phone ekkada undi"})
            assertEquals(x, VoiceCommand.Type.FIND_PHONE, p(x).type);
        for (String x : new String[]{"wifi password kya hai", "wifi ka password batao"})
            assertEquals(x, "SETTINGS|wifi", p(x).type + "|" + p(x).target);
        assertEquals(VoiceCommand.Type.RECALL, p("what's my wifi password").type);
    }

    @Test public void hindiRemindersToCallBirthdaysThingsToKeepAndEarphones() {
        assertEquals("REMINDER|+300|call ravi", p("ravi ko 5 minute baad call karna yaad dilana").type + "|" + p("ravi ko 5 minute baad call karna yaad dilana").target + "|" + p("ravi ko 5 minute baad call karna yaad dilana").message);
        assertEquals("+7200|message ravi", p("ravi ko 2 ghante baad message karna yaad dilana").target + "|" + p("ravi ko 2 ghante baad message karna yaad dilana").message);
        assertEquals("tomorrow 08:00|call amma", p("kal subah amma ko call karne ka reminder").target + "|" + p("kal subah amma ko call karne ka reminder").message);
        assertEquals("RECALL|ravi's birthday", p("ravi ka birthday kab hai").type + "|" + p("ravi ka birthday kab hai").target);
        assertEquals("RECALL|my birthday", p("mera birthday kab hai").type + "|" + p("mera birthday kab hai").target);
        assertEquals("ravi's birthday is 5 june", p("ravi ka birthday 5 june hai yaad rakhna").message);
        assertEquals("my locker code is 1234", p("mera locker code 1234 yaad rakhna").message);
        assertEquals("VOLUME|down", p("gaana thoda dheere").type + "|" + p("gaana thoda dheere").target);
        assertEquals("whatsapp status", p("whatsapp pe status dekho").target);
        assertEquals("CONNECT|earphones", p("earphones connect karo").type + "|" + p("earphones connect karo").message);
    }

    @Test public void teluguFamilyWordsHeardJoinedToKiAndTeluguWeatherQuestions() {
        assertEquals("CALL|amma", p("ammaki call cheyi").type + "|" + p("ammaki call cheyi").target);
        assertEquals("WHATSAPP_CALL|nanna", p("nannaki video call cheyi").type + "|" + p("nannaki video call cheyi").target);
        assertEquals("akka|hi", p("akkaki message pampu hi ani").target + "|" + p("akkaki message pampu hi ani").message);
        assertEquals("tammudu", p("tammudiki call cheyi").target);
        assertEquals("WEATHER||", p("weather enti").type + "|" + p("weather enti").target + "|" + p("weather enti").message);
        assertEquals("tomorrow", p("repu weather enti").message);
        assertEquals("WEATHER|hyderabad", p("hyderabad weather enti").type + "|" + p("hyderabad weather enti").target);
    }

    @Test public void snoozeTimerLeftAndAlarmListInHindiAndTelugu() {
        for (String x : new String[]{"5 minute aur sone do", "snooze cheyi", "aur sone do"})
            assertEquals(x, "ALARM_CONTROL|snooze", p(x).type + "|" + p(x).target);
        assertEquals("timer_left", p("kitna time bacha hai timer mein").target);
        for (String x : new String[]{"sabhi alarms dikhao", "naa alarms chupinchu"})
            assertEquals(x, VoiceCommand.Type.NEXT_ALARM, p(x).type);
    }

    @Test public void aNamedAlarmIsCancelledAWeekdayAlarmIsSetAndAnUnnamedOneAsksWhich() {
        assertEquals("ALARM_CONTROL|cancel:06:00", p("6 baje wala alarm hatao").type + "|" + p("6 baje wala alarm hatao").target);
        assertEquals("cancel:06:30", p("6:30 baje wala alarm cancel karo").target);
        assertEquals("cancel:22:00", p("raat 10 baje wala alarm hatao").target);
        assertEquals("ALARM|07:00|weekdays", p("weekdays pe 7 baje alarm").type + "|" + p("weekdays pe 7 baje alarm").target + "|" + p("weekdays pe 7 baje alarm").message);
        assertEquals(VoiceCommand.Type.PHOTO, p("camera se photo khicho").type);
        assertEquals("moto14:alarm|off|tomorrow|", p("kal ka alarm hatao").target + "|" + p("kal ka alarm hatao").message); // the next one, when it rings tomorrow
        assertEquals("moto14:alarm|off|morning|", p("subah wala alarm hatao").target + "|" + p("subah wala alarm hatao").message);
        assertEquals(VoiceCommand.Type.UNKNOWN, p("mera alarm hatao").type);
        assertEquals(AskMissing.Kind.CANCEL_ALARM, AskMissing.bare("mera alarm hatao"));
    }

    @Test public void isThePlaceOpenIsAQuestionForASearchNeverAnAppToOpen() {
        for (String x : new String[]{"is the metro open now", "is the bank open", "is dmart open now", "is apollo pharmacy open today"})
            assertEquals(x, VoiceCommand.Type.SEARCH, p(x).type);
        assertEquals("OPEN_APP|youtube", p("youtube open").type + "|" + p("youtube open").target);
        assertEquals("OPEN_APP|whatsapp", p("whatsapp open cheyi").type + "|" + p("whatsapp open cheyi").target);
    }
}
