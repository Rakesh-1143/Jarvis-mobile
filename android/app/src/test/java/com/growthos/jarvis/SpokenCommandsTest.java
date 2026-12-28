package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/**
 * How people really talk to Jarvis: Telugu-English, numbers as words, everyday English.
 * Each row: what was said, the command type, and (when not "*") the target and message.
 * Questions must stay UNKNOWN so Gemini answers them.
 */
public class SpokenCommandsTest {
    private static final String[][] CASES = {
            // Everyday English (Indian English, as the Google recognizer writes it)
            {"open whatsapp", "OPEN_APP", "*", "*"},
            {"open camera", "OPEN_APP", "*", "*"},
            {"call amma", "CALL", "*", "*"},
            {"call mom on speaker", "CALL", "*", "*"},
            {"send a message to ravi saying i'm on the way", "SEND_MESSAGE", "*", "*"},
            {"what's the time", "TIME", "*", "*"},
            {"what time is it now", "TIME", "*", "*"},
            {"what's today's date", "DATE", "*", "*"},
            {"how much battery do i have", "BATTERY", "*", "*"},
            {"battery percentage", "BATTERY", "*", "*"},
            {"increase the volume", "VOLUME", "*", "*"},
            {"volume down", "VOLUME", "*", "*"},
            {"mute", "VOLUME", "*", "*"},
            {"turn on the flashlight", "TORCH", "*", "*"},
            {"torch off", "TORCH", "*", "*"},
            {"set an alarm for 6 am", "ALARM", "*", "*"},
            {"wake me up at 6:30 am", "ALARM", "*", "*"},
            {"wake me up at six thirty", "ALARM", "*", "*"},
            {"set alarm for half past six", "ALARM", "*", "*"},
            {"set a timer for 10 minutes", "TIMER", "*", "*"},
            {"set a timer for five minutes", "TIMER", "*", "*"},
            {"timer for one hour", "TIMER", "*", "*"},
            {"start a 2 minute timer", "TIMER", "*", "*"},
            {"remind me to call ravi at 5 pm", "REMINDER", "*", "*"},
            {"remind me to take medicine in 30 minutes", "REMINDER", "*", "*"},
            {"remind me to take medicine in half an hour", "REMINDER", "*", "*"},
            {"remind me in ten minutes to check the oven", "REMINDER", "*", "*"},
            {"what's the weather", "WEATHER", "*", "*"},
            {"will it rain today", "WEATHER", "*", "*"},
            {"weather in vizag", "WEATHER", "*", "*"},
            {"is it hot outside", "WEATHER", "*", "*"},
            {"play some music", "MEDIA", "*", "*"},
            {"next song", "MEDIA", "*", "*"},
            {"pause the music", "MEDIA", "*", "*"},
            {"navigate to charminar", "NAVIGATE", "*", "*"},
            {"take me home", "NAVIGATE", "*", "*"},
            {"take a selfie", "PHOTO", "*", "*"},
            {"take a note buy milk", "NOTE", "*", "*"},
            {"read my notes", "READ_NOTES", "*", "*"},
            {"read my notifications", "READ_NOTIFICATIONS", "*", "*"},
            {"any new messages", "READ_NOTIFICATIONS", "*", "*"},
            {"who called me", "MISSED_CALLS", "*", "*"},
            {"call him back", "CALL_BACK", "*", "*"},
            {"turn on do not disturb", "DND", "*", "*"},
            {"put my phone on silent", "RINGER", "*", "*"},
            {"what is 25 times 4", "CALCULATE", "*", "*"},
            {"what's 15 percent of 2000", "CALCULATE", "*", "*"},
            {"open wifi settings", "SETTINGS", "*", "*"},
            {"turn on bluetooth", "TOGGLE", "bluetooth", "on"},
            {"lock my phone", "LOCK", "*", "*"},
            {"take a screenshot", "SCREENSHOT", "*", "*"},
            {"go back", "BACK", "*", "*"},
            {"go home", "HOME", "*", "*"},
            {"scroll down", "SCROLL", "*", "*"},
            {"what can you do", "HELP", "*", "*"},
            {"stop listening", "END_SESSION", "*", "*"},
            {"thank you", "CANCEL", "*", "*"},
            {"thanks jarvis", "CANCEL", "*", "*"},
            {"never mind", "CANCEL", "*", "*"},
            {"good morning", "BRIEFING", "*", "*"},
            {"search for biryani near me", "SEARCH", "*", "*"},
            {"play leo songs on youtube", "SEARCH", "*", "*"},
            // Telugu-English mix (romanised, as the recognizer often writes it)
            {"whatsapp open cheyyi", "OPEN_APP", "*", "*"},
            {"youtube open chey", "OPEN_APP", "*", "*"},
            {"amma ki call cheyyi", "CALL", "*", "*"},
            {"ravi ki call chey", "CALL", "*", "*"},
            {"time entha", "TIME", "*", "*"},
            {"time enta ayyindi", "TIME", "*", "*"},
            {"battery entha undi", "BATTERY", "*", "*"},
            {"volume penchu", "VOLUME", "*", "*"},
            {"volume thagginchu", "VOLUME", "*", "*"},
            {"torch on cheyyi", "TORCH", "*", "*"},
            {"torch off chey", "TORCH", "*", "*"},
            {"weather ela undi", "WEATHER", "*", "*"},
            {"alarm pettu 6 ki", "ALARM", "*", "*"},
            {"music aapu", "MEDIA", "*", "*"},
            {"song aapu", "MEDIA", "*", "*"},
            {"next song pettu", "MEDIA", "*", "*"},
            {"ravi ki message pampu hi", "SEND_MESSAGE", "*", "*"},
            {"photo theeyi", "PHOTO", "*", "*"},
            {"selfie theeyi", "PHOTO", "*", "*"},
            {"screenshot theeyi", "SCREENSHOT", "*", "*"},
            {"notes chadhuvu", "READ_NOTES", "*", "*"},
            {"phone lock cheyyi", "LOCK", "*", "*"},
            {"venakki vellu", "BACK", "*", "*"},
            {"vinadam aapu", "END_SESSION", "*", "*"},
            // Telugu-English, new wordings
            {"nanna ki call cheyyi", "CALL", "nanna", "*"},
            {"sita ki phone chey", "CALL", "sita", "*"},
            {"ravi ki video call cheyyi", "WHATSAPP_CALL", "ravi", "video"},
            {"amma ki nenu vastunna ani message pampu", "SEND_MESSAGE", "amma", "nenu vastunna"},
            {"kiran ki message pettu late avtundi", "SEND_MESSAGE", "kiran", "late avtundi"},
            {"ippudu time entha", "TIME", "*", "*"},
            {"time entha ayyindi", "TIME", "*", "*"},
            {"charge entha", "BATTERY", "*", "*"},
            {"hyderabad lo weather ela undi", "WEATHER", "hyderabad", "*"},
            {"varsham padutunda", "WEATHER", "*", "*"},
            {"poddunna 6 ki alarm pettu", "ALARM", "06:00", "*"},
            {"sayantram 7 ki alarm pettu", "ALARM", "19:00", "*"},
            {"aaru gantalaki alarm pettu", "ALARM", "06:00", "*"},
            {"5 nimishalu timer pettu", "TIMER", "300", "*"},
            {"timer pettu 10 nimishalu", "TIMER", "600", "*"},
            {"rendu nimishalu timer pettu", "TIMER", "120", "*"},
            {"bluetooth on cheyyi", "TOGGLE", "bluetooth", "on"},
            {"wifi off chey", "TOGGLE", "wifi", "off"},
            {"dnd on cheyyi", "DND", "on", "*"},
            {"sound full cheyyi", "VOLUME", "max", "*"},
            {"pata pettu", "MEDIA", "play", "*"},
            {"taruvati pata pettu", "MEDIA", "next", "*"},
            {"oka selfie theeyi", "PHOTO", "selfie", "*"},
            {"notifications chadhuvu", "READ_NOTIFICATIONS", "*", "*"},
            {"charminar ki dari chupinchu", "NAVIGATE", "charminar", "*"},
            {"biryani gurinchi vetuku", "SEARCH", "*", "biryani"},
            {"youtube lo leo songs pettu", "SEARCH", "youtube", "leo songs"},
            {"camera terichu", "OPEN_APP", "camera", "*"},
            {"home ki vellu", "HOME", "*", "*"},
            {"dhanyavadalu", "CANCEL", "thanks", "*"},
            {"medicine veskovali ani 9 pm ki gurtu cheyyi", "REMINDER", "21:00", "medicine veskovali"},
            {"25 into 4 entha", "CALCULATE", "*", "*"},
            // Numbers as words, new wordings
            {"set an alarm for seven forty five am", "ALARM", "07:45", "*"},
            {"wake me up at quarter to seven", "ALARM", "06:45", "*"},
            {"wake me up at 6 o'clock", "ALARM", "06:00", "*"},
            {"set a timer for twenty minutes", "TIMER", "1200", "*"},
            {"set a timer for an hour and a half", "TIMER", "5400", "*"},
            {"start a timer for a couple of minutes", "TIMER", "120", "*"},
            // Mixed lengths fold into one unit
            {"set a timer for 1 hour 30 minutes", "TIMER", "5400", "*"},
            {"set a timer for one hour and thirty minutes", "TIMER", "5400", "*"},
            {"timer for 2 hours 15 mins", "TIMER", "8100", "*"},
            {"set a timer for 2 minutes 30 seconds", "TIMER", "150", "*"},
            {"start a timer for two minutes and thirty seconds", "TIMER", "150", "*"},
            {"timer for 1 min 5 secs", "TIMER", "65", "*"},
            {"set a 5-minute timer", "TIMER", "300", "*"},
            {"remind me to stretch in fifteen minutes", "REMINDER", "+900", "stretch"},
            {"remind me to call dad at eight thirty pm", "REMINDER", "20:30", "call dad"},
            // English that must stay as it was
            {"send message to ravi saying i will come at five", "SEND_MESSAGE", "ravi", "i will come at five"},
            {"call mom on speaker", "CALL", "mom", "*"},
            {"call ravi now", "CALL", "ravi", "*"},
            {"thanks jarvis", "CANCEL", "thanks", "*"},
            {"ok that's all", "CANCEL", "thanks", "*"},
            {"no", "CANCEL", "", "*"},
            {"how hot is it outside", "WEATHER", "*", "*"},
            {"what's the temperature", "WEATHER", "*", "*"},
            {"play some music", "MEDIA", "play", "*"},
            {"open one plus store", "OPEN_APP", "one plus store", "*"},
            {"remind me to buy two kilos of rice at 6 pm", "REMINDER", "18:00", "buy two kilos of rice"},
            // Questions: must go to Gemini (UNKNOWN), not be grabbed by a rule
            {"who is the prime minister of india", "UNKNOWN", "*", "*"},
            {"tell me about telugu cinema", "UNKNOWN", "*", "*"},
            {"what is love", "UNKNOWN", "*", "*"},
            {"how are you", "UNKNOWN", "*", "*"},
            {"explain quantum computing in simple words", "UNKNOWN", "*", "*"},
            {"nuvvu evaru", "INFO", "moto14:about", "*"},
            {"naku oka joke cheppu", "INFO", "moto14:joke", "*"},
            {"what is the capital of france", "UNKNOWN", "*", "*"},
    };

    @Test public void understandsHowPeopleSpeak() {
        StringBuilder wrong = new StringBuilder();
        for (String[] c : CASES) {
            VoiceCommand v = VoiceCommand.parse(c[0]);
            boolean ok = v.type.name().equals(c[1]) && (c[2].equals("*") || v.target.equals(c[2])) && (c[3].equals("*") || v.message.equals(c[3]));
            if (!ok) wrong.append("\n  ").append(c[0]).append(" -> ").append(v.type).append(" [").append(v.target).append("] [").append(v.message).append("]");
        }
        assertEquals("misunderstood:" + wrong, 0, wrong.length());
    }

    private static String steps(String said) {
        StringBuilder b = new StringBuilder();
        for (VoiceCommand c : VoiceCommand.steps(said)) b.append(b.length() > 0 ? " + " : "").append(c.type).append(c.target.isEmpty() ? "" : ":" + c.target);
        return b.toString();
    }

    @Test public void severalCommandsInOneSentence() {
        assertEquals("TORCH:on + TIMER:300", steps("turn on the torch and set a timer for 5 minutes"));
        assertEquals("VOLUME:mute + DND:on", steps("hey jarvis mute and then turn on do not disturb"));
        assertEquals("ALARM:06:00 + TORCH:off + LOCK", steps("set an alarm for 6 am, turn off the torch and lock the phone"));
        assertEquals("TIME + TORCH:on", steps("time entha tarvata torch on cheyyi"));
        // One command, even with "and" inside: not split.
        assertEquals("", steps("send message to ravi saying bread and milk"));
        assertEquals("", steps("open youtube and search leo songs"));
        // An unclear part, a pronoun, or more than 3 steps: left to Gemini.
        assertEquals("", steps("turn on the torch and tell me a story"));
        assertEquals("", steps("call ravi and message him"));
        assertEquals("", steps("mute and torch on and lock the phone and go home"));
    }

    @Test public void teluguRewrites() {
        assertEquals("call amma", Spoken.telugu("amma ki call cheyyi"));
        assertEquals("send message to ravi saying hi", Spoken.telugu("ravi ki hi ani message pampu"));
        assertEquals("set alarm for 6 am", Spoken.telugu("poddunna aaru ki alarm pettu"));
        assertEquals("lock the phone", Spoken.telugu("phone lock cheyyi"));
        assertEquals("unchanged english", Spoken.telugu("unchanged english"));
    }

    @Test public void numberWords() {
        assertEquals("set a timer for 25 minutes", Spoken.numbers("set a timer for twenty five minutes"));
        assertEquals("remind me in 30 minutes", Spoken.numbers("remind me in half an hour"));
        assertEquals("wake me up at 6:30", Spoken.numbers("wake me up at half past six"));
        assertEquals("wake me up at 6:45", Spoken.numbers("wake me up at quarter to seven"));
        assertEquals("wake me up at 12:45", Spoken.numbers("wake me up at quarter to one"));
        assertEquals("alarm at 6:05", Spoken.numbers("alarm at six oh five"));
        assertEquals("timer 90 minutes", Spoken.numbers("timer an hour and a half"));
    }

    @Test public void teluguIsOnlyDetectedFromRealTeluguWords() {
        assertEquals(true, Spoken.hasTelugu("time entha"));
        assertEquals(false, Spoken.hasTelugu("open kindle"));
        assertEquals(false, Spoken.hasTelugu("call ravi on speaker"));
    }
}
