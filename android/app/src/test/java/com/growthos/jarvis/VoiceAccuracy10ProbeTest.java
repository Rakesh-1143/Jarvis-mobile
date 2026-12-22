package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

/**
 * Short everyday commands said many times a day (quick device controls, quick info, quick media, quick calls and
 * messages, quick screen moves), in Hinglish and Telugu with speech-recognition slips, through the same steps as
 * {@link IndianPhrasingsProbeTest#route}. Expectations are written as in {@link VoiceAccuracy4ProbeTest}.
 */
public class VoiceAccuracy10ProbeTest {

    static final String[][] SAID = {
            {"silent kar do", "RINGER:silent"},
            {"phone silent pe daalo", "RINGER:silent"},
            {"silent mode on karo", "RINGER:silent"},
            {"silent cheyyi", "RINGER:silent"},
            {"vibrate mod pe karo", "RINGER:vibrate"},
            {"vibrate mode on kar do", "RINGER:vibrate"},
            {"vibration pe rakho", "RINGER:vibrate"},
            {"ringer wapas on karo", "RINGER:normal"},
            {"ring mode on kar do", "RINGER:normal"},
            {"silent hatao", "RINGER:normal"},
            {"silent mode band karo", "RINGER:normal"},
            {"general mode pe dalo", "RINGER:normal"},
            {"brightness kam", "BRIGHTNESS:down"},
            {"brightness thodi kam kar do", "BRIGHTNESS:down"},
            {"brightness thoda badha do", "BRIGHTNESS:up"},
            {"brightness thoda zyada karo", "BRIGHTNESS:up"},
            {"brightness puri kar do", "BRIGHTNESS:max"},
            {"brightness 50 karo", "BRIGHTNESS:set:50"},
            {"brightness tagginchu", "BRIGHTNESS:down"},
            {"britness kam karo", "BRIGHTNESS:down"},
            {"torch off karo", "TORCH:off"},
            {"torch band", "TORCH:off"},
            {"flash light on", "TORCH:on"},
            {"tourch on karo", "TORCH:on"},
            {"torch jala de", "TORCH:on"},
            {"torch bujhao", "TORCH:off"},
            {"torch aapeyi", "TORCH:off"},
            {"screen rotate band", "ROTATE:off"},
            {"auto rotate on karo", "ROTATE:on"},
            {"rotation band karo", "ROTATE:off"},
            {"hotspot band kar do yaar", "TOGGLE:hotspot"},
            {"hotspot on kar do", "TOGGLE:hotspot"},
            {"hot spot chalu karo", "TOGGLE:hotspot"},
            {"data on karo", "TOGGLE:mobile data"},
            {"mobile data band karo", "TOGGLE:mobile data"},
            {"net on karo", "TOGGLE:mobile data"},
            {"internet band karo", "TOGGLE:mobile data"},
            {"data on cheyyi", "TOGGLE:mobile data"},
            {"location on", "TOGGLE:location"},
            {"gps chalu kar do", "TOGGLE:location"},
            {"location band kar do", "TOGGLE:location"},
            {"location off cheyyi", "TOGGLE:location"},
            {"wifi band", "TOGGLE:wifi"},
            {"wifi on cheyyandi", "TOGGLE:wifi"},
            {"bluetooth band kar do", "TOGGLE:bluetooth"},
            {"blue tooth off", "TOGGLE:bluetooth"},
            {"aeroplane mode on karo", "TOGGLE:airplane mode"},
            {"flight mode band", "TOGGLE:airplane mode"},
            {"dnd on karo", "DND:on"},
            {"do not disturb band karo", "DND:off"},
            {"dark mode on karo", "TOGGLE:dark mode"},
            {"battery saver on karo", "TOGGLE:battery saver"},
            {"phone lock kar do jarvis", "LOCK"},
            {"screen lock kar do", "LOCK"},
            {"time kya ho gaya", "TIME"},
            {"kitne baje hai", "TIME"},
            {"abhi time kya hai", "TIME"},
            {"time bata do", "TIME"},
            {"taim kya hai", "TIME"},
            {"time enta ayindi ippudu", "TIME"},
            {"aaj ki date", "DATE"},
            {"aaj tareekh kya hai", "DATE"},
            {"date bata do", "DATE"},
            {"ivala date enti", "DATE"},
            {"battery kitne percent hai", "BATTERY"},
            {"kitni battery bachi hai", "BATTERY"},
            {"charge kitna hai", "BATTERY"},
            {"battery percentage batao", "BATTERY"},
            {"kal ka weather", "WEATHER"},
            {"mausam kaisa rahega kal", "WEATHER"},
            {"baarish hogi kya aaj", "WEATHER"},
            {"next alarm kab hai", "NEXT_ALARM | INFO:daily12:alarm_in"},
            {"mera alarm kitne baje hai", "NEXT_ALARM | INFO:daily12:alarm_in"},
            {"agla alarm kab bajega", "NEXT_ALARM | INFO:daily12:alarm_in"},
            {"gaana roko", "MEDIA:pause"},
            {"song band karo", "MEDIA:pause"},
            {"music pause", "MEDIA:pause"},
            {"gaana chala do", "MEDIA:play"},
            {"gaana resume karo", "MEDIA:play"},
            {"next", "MEDIA:next"},
            {"previous", "MEDIA:previous"},
            {"pichhla song lagao", "MEDIA:previous"},
            {"agla song lagao", "MEDIA:next"},
            {"next song lagao", "MEDIA:next"},
            {"gaana change kar do", "MEDIA:next"},
            {"volume 50", "VOLUME_SET:50"},
            {"volume 30 karo", "VOLUME_SET:30"},
            {"awaaz thodi badha do", "VOLUME:up"},
            {"awaaz thodi kam kar do", "VOLUME:down"},
            {"volume full", "VOLUME:max"},
            {"mute karo", "VOLUME:mute"},
            {"volume konchem penchu", "VOLUME:up"},
            {"sound tagginchu", "VOLUME:down"},
            {"mummy ko call", "CALL:mummy"},
            {"papa ko phone lagao", "CALL:papa"},
            {"didi ko call karo", "CALL:didi"},
            {"bhaiya ko phone karo", "CALL:bhaiya"},
            {"ammaki call cheyyi", "CALL:amma"},
            {"last caller ko call back", "CALL_BACK"},
            {"jisne abhi call kiya usko call karo", "CALL_BACK"},
            {"missed call wapas karo", "CALL_BACK"},
            {"call back karo", "CALL_BACK"},
            {"papa ko msg karo ghar aa raha hu", "SEND_MESSAGE:papa"},
            {"mummy ko msg karo khana bana do", "SEND_MESSAGE:mummy"},
            {"rahul ko bolo 5 minute mein aata hu", "SEND_MESSAGE:rahul"},
            {"priya ko whatsapp karo meeting late hai", "SEND_MESSAGE:priya"},
            {"missed call kiske hain", "MISSED_CALLS"},
            {"abhi kisne call kiya", "MISSED_CALLS | CALL_BACK"},
            {"call kaat do", "CALL_CONTROL"},
            {"call utha lo", "CALL_CONTROL"},
            {"upar jao", "SCROLL:up"},
            {"neeche jao", "SCROLL:down"},
            {"thoda neeche jao", "SCROLL:down"},
            {"neeche scroll kar do", "SCROLL:down"},
            {"upar scroll", "SCROLL:up"},
            {"kindiki vellu", "SCROLL:down"},
            {"paiki vellu", "SCROLL:up"},
            {"back karo", "BACK"},
            {"ek baar peeche", "BACK"},
            {"wapas jao jarvis", "BACK"},
            {"venakki vellandi", "BACK"},
            {"home pe le chalo", "HOME"},
            {"home screen dikhao", "HOME"},
            {"recent apps kholo", "RECENTS"},
            {"recents dikhao", "RECENTS"},
            {"screenshot le lo", "SCREENSHOT"},
            {"screen shot le lo", "SCREENSHOT"},
            {"notification dikhao", "NOTIFICATIONS | READ_NOTIFICATIONS"},
            {"sab notification clear karo", "NOTIF_CLEAR"},
            {"sabse upar jao", "SCREEN_CMD:scroll_top"},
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
        assertTrue("at least 100 phrasings", SAID.length >= 100);
        List<String> wrong = wrong();
        assertEquals(wrong.size() + " of " + SAID.length + " routed wrong:\n" + String.join("\n", wrong), 0, wrong.size());
    }

    @Test
    public void noneRepeatsAnEarlierProbe() {
        java.util.Set<String> earlier = new java.util.HashSet<>();
        for (String[][] list : Arrays.asList(IndianPhrasingsProbeTest.SAID, VoiceAccuracy4ProbeTest.SAID, VoiceAccuracy5ProbeTest.SAID,
                VoiceAccuracy6ProbeTest.SAID, VoiceAccuracy7ProbeTest.SAID, VoiceAccuracy8ProbeTest.SAID, VoiceAccuracy9ProbeTest.SAID,
                EverydayVoiceProbeTest.SAID, ScreenVoiceProbeTest.SAID, TeluguVoiceProbeTest.SAID, FollowUpProbeTest.SAID))
            for (String[] s : list) earlier.add(s[0]);
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String[] s : SAID) {
            assertTrue("already in an earlier probe: " + s[0], !earlier.contains(s[0]));
            assertTrue("said twice: " + s[0], seen.add(s[0]));
        }
    }

    /** Calls and messages still ask first; money is never paid. */
    @Test
    public void callsAndMessagesAskFirstAndMoneyIsRefused() {
        assertTrue(AgentRules.sensitive("call mummy"));
        assertTrue(AgentRules.sensitive("send a message to papa"));
        for (String said : new String[]{"send 500 to papa", "transfer 2000 rupees to rahul"})
            assertEquals(said, VoiceCommand.Type.MONEY, VoiceCommand.parse(said).type);
    }

    /** "karo" is only added after a switch, a sound or a call: an ordinary sentence ending in "on" or "band" stays as said. */
    @Test
    public void aMissingVerbIsOnlyAddedAfterASwitch() {
        for (String said : new String[]{"dukaan band", "school kal band", "the match is on", "baat khatam aur kaam band"})
            assertEquals(said, VoiceCommand.Type.UNKNOWN, VoiceCommand.parse(said).type);
        assertEquals(VoiceCommand.Type.CALL, VoiceCommand.parse("mummy ko call").type);
        assertTrue(AgentRules.sensitive("call mummy"));
    }
}
