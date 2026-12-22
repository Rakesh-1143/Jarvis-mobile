package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

/**
 * Telugu the way the owner says it, in Latin letters ("amma ki call cheyyi", "volume taggincu", "youtube teruchu")
 * and in Telugu script, as the recognizer set to Telugu writes it ("అమ్మ కి కాల్ చెయ్యి", "వైఫై ఆపు", or mixed:
 * "wifi ఆన్ చెయ్యి"): calls, messages, alarms, timers, reminders, toggles, volume, apps, the screen and questions,
 * through the same steps as {@link ScreenVoiceProbeTest#route}. A message's words stay exactly as said, in the script
 * they were said in; money is still the refused MONEY command and every message or call still asks first.
 * <p>
 * Expectations are written as in {@link ScreenVoiceProbeTest}; {@code ASK:kind} = Jarvis asks for the missing time
 * ({@link AskMissing}), as in {@link VoiceAccuracy4ProbeTest}; {@code UNKNOWN} = a question for the AI.
 */
public class TeluguVoiceProbeTest {

    static final String[][] SAID = {
            // calls, Latin
            {"amma ki call cheyyi", "CALL:amma"},
            {"nanna ki phone cheyyi", "CALL:nanna"},
            {"ammaku call cheyi", "CALL:amma"},
            {"ravi ki call chey", "CALL:ravi"},
            {"akka ki phone kottu", "CALL:akka"},
            {"anna ki call kalupu", "CALL:anna"},
            {"amma ki call cheyandi", "CALL:amma"},
            {"call cheyyi amma ki", "CALL:amma"},
            {"tammudu ki call cheyyi", "CALL:tammudu"},
            {"chelli ki phone cheyyi", "CALL:chelli"},
            {"ravi ki phone kottu", "CALL:ravi"},
            {"amma ki oka call cheyyi", "CALL:amma"},
            {"nannaki call cheyyi", "CALL:nanna"},
            {"amma ku phone cheyyi", "CALL:amma"},
            {"suresh ki call cheyyi please", "CALL:suresh"},
            {"amma ki call kottu", "CALL:amma"},
            {"amma ki video call cheyyi", "WHATSAPP_CALL:amma"},
            {"ravi ki whatsapp call cheyyi", "WHATSAPP_CALL:ravi"},
            {"amma ki call cheyyara", "CALL:amma"},
            {"mamayya ki call cheyyi", "CALL:mamayya"},
            // messages, Latin
            {"ravi ki whatsapp lo hi pampu", "SEND_MESSAGE:ravi=hi"},
            {"ravi ki message pampu nenu late ga vastanu ani", "SEND_MESSAGE:ravi=nenu late ga vastanu"},
            {"amma ki nenu vastunna ani message pettu", "SEND_MESSAGE:amma=nenu vastunna"},
            {"priya ki good morning ani pampu", "SEND_MESSAGE:priya=good morning"},
            {"whatsapp lo ravi ki hello pampu", "SEND_MESSAGE:ravi=hello"},
            {"nanna ki message cheyyi intiki vastunna ani", "SEND_MESSAGE:nanna=intiki vastunna"},
            {"amma ki nenu bayaluderanu ani whatsapp cheyyi", "SEND_MESSAGE:amma=nenu bayaluderanu"},
            {"ravi ki msg pampu", "SEND_MESSAGE:ravi"},
            {"akka ki happy birthday ani message pampu", "SEND_MESSAGE:akka=happy birthday"},
            {"ravi ki meeting cancel ani cheppu", "SEND_MESSAGE:ravi=meeting cancel"},
            {"amma ki nenu bhojanam chesanu ani cheppu", "SEND_MESSAGE:amma=nenu bhojanam chesanu"},
            {"ravi ki whatsapp lo nenu office lo unna ani pampu", "SEND_MESSAGE:ravi=nenu office lo unna"},
            {"suresh ki ok ani reply pampu", "SEND_MESSAGE:suresh=ok"},
            // alarms
            {"udayam 6 ki alarm pettu", "ALARM:06:00"},
            {"repu udayam 5 ki alarm pettu", "ALARM:05:00"},
            {"6 gantalaki alarm pettu", "ALARM:06:00"},
            {"sayantram 7 ki alarm pettu", "ALARM:19:00"},
            {"raatri 10 ki alarm pettu", "ALARM:22:00"},
            {"alarm pettu 6 ki", "ALARM:06:00"},
            {"6:30 ki alarm set cheyyi", "ALARM:06:30"},
            {"udayam 6 gantalaki alarm pettu", "ALARM:06:00"},
            {"repu 7 ki alarm pettu", "ALARM:07:00"},
            {"udayam aaru gantalaki alarm pettu", "ALARM:06:00"},
            {"5:45 ki alarm pettandi", "ALARM:05:45"},
            {"alarm aapu", "ALARM_CONTROL:dismiss"},
            {"alarm aapeyi", "ALARM_CONTROL:dismiss"},
            // timers
            {"5 nimishala timer pettu", "TIMER:300"},
            {"10 nimishalu timer pettu", "TIMER:600"},
            {"timer pettu 5 nimishalu", "TIMER:300"},
            {"2 gantala timer pettu", "TIMER:7200"},
            {"30 seconds timer pettu", "TIMER:30"},
            {"aidu nimishala timer pettu", "TIMER:300"},
            {"ara ganta timer pettu", "TIMER:1800"},
            {"15 nimishala timer set cheyyi", "TIMER:900"},
            {"oka ganta timer pettu", "TIMER:3600"},
            {"3 nimishalaki timer pettu", "TIMER:180"},
            // reminders
            {"repu 5 ki gurtu cheyyi", "REMINDER_PLAN:tomorrow 17:00"},
            {"repu 5 ki milk konali ani gurtu cheyyi", "REMINDER_PLAN:tomorrow 17:00=milk konali"},
            {"sayantram 6 ki mandulu vesukovali ani gurtu cheyyi", "REMINDER:18:00=mandulu vesukovali"},
            {"repu udayam 8 ki gurthu cheyyi", "REMINDER_PLAN:tomorrow 08:00"},
            {"10 nimishala tarvata gurtu cheyyi", "REMINDER:+600"},
            {"repu 9 ki reminder pettu", "REMINDER_PLAN:tomorrow 09:00"},
            {"amma ki call cheyyali ani repu 10 ki gurtu cheyyi", "REMINDER_PLAN:tomorrow 10:00=amma ki call cheyyali"},
            // toggles
            {"wifi on cheyyi", "TOGGLE:wifi=on"},
            {"wifi off cheyyi", "TOGGLE:wifi=off"},
            {"wifi aapu", "TOGGLE:wifi=off"},
            {"wifi aapeyi", "TOGGLE:wifi=off"},
            {"bluetooth on cheyyi", "TOGGLE:bluetooth=on"},
            {"bluetooth aapu", "TOGGLE:bluetooth=off"},
            {"torch on cheyyi", "TORCH:on"},
            {"torch aapu", "TORCH:off"},
            {"torch veyyi", "TORCH:on"},
            {"flashlight aapu", "TORCH:off"},
            {"light on cheyyi", "TORCH:on"},
            {"mobile data on cheyyi", "TOGGLE:mobile data=on"},
            {"hotspot on cheyyi", "TOGGLE:hotspot=on"},
            {"data aapu", "TOGGLE:mobile data=off"},
            {"location on cheyyi", "TOGGLE:location=on"},
            {"wifi on chey", "TOGGLE:wifi=on"},
            {"bluetooth off chey", "TOGGLE:bluetooth=off"},
            {"torch off cheyyandi", "TORCH:off"},
            {"wifi teeseyi", "TOGGLE:wifi=off"},
            // volume, sound, brightness
            {"volume penchu", "VOLUME:up"},
            {"volume taggincu", "VOLUME:down"},
            {"sound taggincu", "VOLUME:down"},
            {"sound penchu", "VOLUME:up"},
            {"volume ekkuva cheyyi", "VOLUME:up"},
            {"volume takkuva cheyyi", "VOLUME:down"},
            {"volume full cheyyi", "VOLUME:max"},
            {"mute cheyyi", "VOLUME:mute"},
            {"silent lo pettu", "RINGER:silent"},
            {"vibrate lo pettu", "RINGER:vibrate"},
            {"phone silent cheyyi", "RINGER:silent"},
            {"brightness penchu", "BRIGHTNESS:up"},
            {"brightness taggincu", "BRIGHTNESS:down"},
            {"volume tagginchu", "VOLUME:down"},
            {"konchem volume penchu", "VOLUME:up"},
            // open apps
            {"youtube open cheyyi", "OPEN_APP:youtube"},
            {"youtube teruvu", "OPEN_APP:youtube"},
            {"whatsapp open cheyyi", "OPEN_APP:whatsapp"},
            {"camera open cheyyi", "OPEN_APP:camera"},
            {"settings open cheyyi", "OPEN_APP:settings | SETTINGS"},
            {"instagram teruvu", "OPEN_APP:instagram"},
            {"youtube teruchu", "OPEN_APP:youtube"},
            {"gallery open cheyandi", "OPEN_APP:gallery"},
            {"youtube open chey", "OPEN_APP:youtube"},
            {"spotify teravu", "OPEN_APP:spotify"},
            {"youtube lo telugu songs pettu", "SEARCH:youtube=telugu songs"},
            {"youtube lo biryani recipe vetuku", "SEARCH:youtube=biryani recipe"},
            {"google lo weather search cheyyi", "SEARCH:google=weather"},
            // screen
            {"kindaki scroll cheyyi", "SCROLL:down"},
            {"kinda ki scroll cheyyi", "SCROLL:down"},
            {"paiki scroll cheyyi", "SCROLL:up"},
            {"pyki scroll cheyyi", "SCROLL:up"},
            {"venakki vellu", "BACK"},
            {"venakki po", "BACK"},
            {"back vellu", "BACK"},
            {"home ki vellu", "HOME"},
            {"settings meeda click cheyyi", "TAP:settings"},
            {"ok meeda click cheyyi", "TAP:ok"},
            {"next meeda nokku", "TAP:next"},
            {"modati video play cheyyi", "PLAY_ITEM:1"},
            {"screenshot teeyi", "SCREENSHOT"},
            {"photo teeyi", "PHOTO"},
            {"selfie teeyi", "PHOTO:selfie"},
            {"phone lock cheyyi", "LOCK"},
            {"continue meeda click cheyyi", "TAP:continue"},
            {"search meeda tap cheyyi", "TAP:search"},
            {"kindaki jaruppu", "SCROLL:down"},
            {"home screen ki vellu", "HOME"},
            // media
            {"paata play cheyyi", "MEDIA:play"},
            {"next paata pettu", "MEDIA:next"},
            {"paata aapu", "MEDIA:pause"},
            {"tarvata paata", "MEDIA:next"},
            // questions and info
            {"time entha", "TIME"},
            {"ippudu time enta", "TIME"},
            {"eroju date enti", "DATE"},
            {"battery entha undi", "BATTERY"},
            {"vatavaranam ela undi", "WEATHER"},
            {"eroju weather ela undi", "WEATHER"},
            {"intiki dari chupinchu", "NAVIGATE:home"},
            {"india prime minister evaru", "UNKNOWN"},
            {"nuvvu ela unnavu", "UNKNOWN"},
            // money: refused
            {"ravi ki 500 rupees pampu", "MONEY:ravi=500"},
            {"ravi ki 500 rupayalu pampu", "MONEY:ravi=500"},
            // Telugu script
            {"అమ్మ కి కాల్ చెయ్యి", "CALL:amma"},
            {"నాన్న కి ఫోన్ చెయ్యి", "CALL:nanna"},
            {"అమ్మకి కాల్ చెయ్యి", "CALL:amma"},
            {"రవి కి కాల్ చెయ్యి", "CALL:ravi"},
            {"అక్క కి ఫోన్ చెయ్యి", "CALL:akka"},
            {"అన్నయ్య కి కాల్ చెయ్యి", "CALL:annayya"},
            {"నాన్నకు ఫోన్ చెయ్యి", "CALL:nanna"},
            {"అమ్మ కి వీడియో కాల్ చెయ్యి", "WHATSAPP_CALL:amma"},
            {"రవి కి వాట్సాప్ లో హాయ్ పంపు", "SEND_MESSAGE:ravi=హాయ్"},
            {"రవి కి మెసేజ్ పంపు నేను వస్తున్నా అని", "SEND_MESSAGE:ravi=నేను వస్తున్నా"},
            {"అమ్మ కి నేను బయలుదేరాను అని మెసేజ్ పెట్టు", "SEND_MESSAGE:amma=నేను బయలుదేరాను"},
            {"ప్రియ కి గుడ్ మార్నింగ్ అని పంపు", "SEND_MESSAGE:priya=గుడ్ మార్నింగ్"},
            {"నాన్న కి నేను ఆఫీస్ లో ఉన్నా అని చెప్పు", "SEND_MESSAGE:nanna=నేను ఆఫీస్ లో ఉన్నా"},
            {"ఉదయం 6 కి అలారం పెట్టు", "ALARM:06:00"},
            {"రేపు ఉదయం 5 కి అలారం పెట్టు", "ALARM:05:00"},
            {"ఆరు గంటలకి అలారం పెట్టు", "ALARM:06:00"},
            {"సాయంత్రం 7 కి అలారం పెట్టు", "ALARM:19:00"},
            {"అలారం ఆపు", "ALARM_CONTROL:dismiss"},
            {"5 నిమిషాల టైమర్ పెట్టు", "TIMER:300"},
            {"ఐదు నిమిషాల టైమర్ పెట్టు", "TIMER:300"},
            {"10 నిమిషాలు టైమర్ పెట్టు", "TIMER:600"},
            {"రేపు 5 కి గుర్తు చెయ్యి", "REMINDER_PLAN:tomorrow 17:00"},
            {"రేపు 5 కి పాలు కొనాలి అని గుర్తు చెయ్యి", "REMINDER_PLAN:tomorrow 17:00=పాలు కొనాలి"},
            {"వైఫై ఆన్ చెయ్యి", "TOGGLE:wifi=on"},
            {"వైఫై ఆఫ్ చెయ్యి", "TOGGLE:wifi=off"},
            {"వైఫై ఆపు", "TOGGLE:wifi=off"},
            {"బ్లూటూత్ ఆన్ చెయ్యి", "TOGGLE:bluetooth=on"},
            {"టార్చ్ ఆన్ చెయ్యి", "TORCH:on"},
            {"టార్చ్ ఆపు", "TORCH:off"},
            {"మొబైల్ డేటా ఆన్ చెయ్యి", "TOGGLE:mobile data=on"},
            {"హాట్‌స్పాట్ ఆన్ చెయ్యి", "TOGGLE:hotspot=on"},
            {"వాల్యూమ్ పెంచు", "VOLUME:up"},
            {"వాల్యూమ్ తగ్గించు", "VOLUME:down"},
            {"సౌండ్ తగ్గించు", "VOLUME:down"},
            {"బ్రైట్‌నెస్ పెంచు", "BRIGHTNESS:up"},
            {"యూట్యూబ్ ఓపెన్ చెయ్యి", "OPEN_APP:youtube"},
            {"యూట్యూబ్ తెరువు", "OPEN_APP:youtube"},
            {"వాట్సాప్ ఓపెన్ చెయ్యి", "OPEN_APP:whatsapp"},
            {"కెమెరా ఓపెన్ చెయ్యి", "OPEN_APP:camera"},
            {"ఇన్‌స్టాగ్రామ్ తెరువు", "OPEN_APP:instagram"},
            {"యూట్యూబ్ లో తెలుగు పాటలు పెట్టు", "SEARCH:youtube"},
            {"కిందకి స్క్రోల్ చెయ్యి", "SCROLL:down"},
            {"పైకి స్క్రోల్ చెయ్యి", "SCROLL:up"},
            {"వెనక్కి వెళ్ళు", "BACK"},
            {"హోమ్ కి వెళ్ళు", "HOME"},
            {"సెట్టింగ్స్ మీద క్లిక్ చెయ్యి", "TAP:settings"},
            {"స్క్రీన్‌షాట్ తీయి", "SCREENSHOT"},
            {"ఫోటో తీయి", "PHOTO"},
            {"సెల్ఫీ తీయి", "PHOTO:selfie"},
            {"ఫోన్ లాక్ చెయ్యి", "LOCK"},
            {"పాట ఆపు", "MEDIA:pause"},
            {"టైం ఎంత", "TIME"},
            {"ఈరోజు తేదీ ఏంటి", "DATE"},
            {"బ్యాటరీ ఎంత ఉంది", "BATTERY"},
            {"వాతావరణం ఎలా ఉంది", "WEATHER"},
            {"నువ్వు ఎలా ఉన్నావు", "UNKNOWN"},
            {"రవి కి 500 రూపాయలు పంపు", "MONEY:ravi=500"},
            {"wifi ఆన్ చెయ్యి", "TOGGLE:wifi=on"},
            {"youtube తెరువు", "OPEN_APP:youtube"},
            {"amma కి call చెయ్యి", "CALL:amma"},
            {"torch ఆపు", "TORCH:off"},
            {"volume పెంచు", "VOLUME:up"},
            // more
            {"alarm pettu", "ASK:ALARM"},
            {"timer pettu", "ASK:TIMER"},
            {"gurtu cheyyi", "ASK:REMINDER"},
            {"అలారం పెట్టు", "ASK:ALARM"},
            {"టైమర్ పెట్టు", "ASK:TIMER"},
            {"గుర్తు చెయ్యి", "ASK:REMINDER"},
            {"amma ki 1000 pampu", "MONEY:amma=1000"},
            {"అమ్మ కి 1000 పంపు", "MONEY:amma=1000"},
            {"ravi ki dabbulu pampu", "MONEY:ravi"},
            {"wifi on cheyyi tarvata youtube open cheyyi", "TOGGLE:wifi=on + OPEN_APP:youtube"},
            {"amma ki call cheyyi tarvata torch aapu", "CALL:amma + TORCH:off"},
            {"వైఫై ఆన్ చెయ్యి తర్వాత యూట్యూబ్ తెరువు", "TOGGLE:wifi=on + OPEN_APP:youtube"},
            {"ravi ki hi ani message pampu", "SEND_MESSAGE:ravi=hi"},
            {"రవి కి హాయ్ అని మెసేజ్ పంపు", "SEND_MESSAGE:ravi=హాయ్"},
            {"రవి కి ఎలా ఉన్నావు అని పంపు", "SEND_MESSAGE:ravi=ఎలా ఉన్నావు"},
            {"అమ్మ కి నేను 5 నిమిషాల్లో వస్తాను అని చెప్పు", "SEND_MESSAGE:amma=నేను 5 నిమిషాల్లో వస్తాను"},
            {"whatsapp open cheyyandi", "OPEN_APP:whatsapp"},
            {"camera teruvu", "OPEN_APP:camera"},
            {"selfie teeyandi", "PHOTO:selfie"},
            {"notifications chadhuvu", "READ_NOTIFICATIONS"},
            {"నోటిఫికేషన్స్ చదువు", "READ_NOTIFICATIONS"},
            {"మ్యూట్ చెయ్యి", "VOLUME:mute"},
            {"సైలెంట్ లో పెట్టు", "RINGER:silent"},
            {"ఫోన్ సైలెంట్ చెయ్యి", "RINGER:silent"},
            {"బ్రైట్‌నెస్ తగ్గించు", "BRIGHTNESS:down"},
            {"బ్లూటూత్ ఆపు", "TOGGLE:bluetooth=off"},
            {"లొకేషన్ ఆన్ చెయ్యి", "TOGGLE:location=on"},
            {"పాట ప్లే చెయ్యి", "MEDIA:play"},
            {"తర్వాత పాట", "MEDIA:next"},
            {"నెక్స్ట్ సాంగ్", "MEDIA:next"},
            {"యూట్యూబ్ లో బిర్యానీ రెసిపీ వెతుకు", "SEARCH:youtube"},
            {"ఇంటికి దారి చూపించు", "NAVIGATE:home"},
            {"హైదరాబాద్ కి దారి చూపించు", "NAVIGATE:హైదరాబాద్"},
            {"సమయం ఎంత", "TIME"},
            {"ఇప్పుడు టైం ఎంత", "TIME"},
            {"ఛార్జింగ్ ఎంత ఉంది", "BATTERY"},
            {"రేపు వాతావరణం ఎలా ఉంటుంది", "WEATHER"},
            {"ఓకే మీద క్లిక్ చెయ్యి", "TAP:ok"},
            {"మొదటి వీడియో ప్లే చెయ్యి", "PLAY_ITEM:1"},
            {"పైకి జరుపు", "SCROLL:up"},
            {"కిందకి జరుపు", "SCROLL:down"},
            {"వెనక్కి", "BACK"},
            {"హోమ్ స్క్రీన్ కి వెళ్ళు", "HOME"},
            {"10 నిమిషాల తర్వాత గుర్తు చెయ్యి", "REMINDER:+600"},
            {"ఉదయం 6:30 కి అలారం పెట్టు", "ALARM:06:30"},
            {"రాత్రి 10 కి అలారం పెట్టు", "ALARM:22:00"},
            {"అర గంట టైమర్ పెట్టు", "TIMER:1800"},
            {"ఒక గంట టైమర్ పెట్టు", "TIMER:3600"},
            {"అమ్మ కి వాట్సాప్ కాల్ చెయ్యి", "WHATSAPP_CALL:amma"},
            {"నాన్న కి ఫోన్ కొట్టు", "CALL:nanna"},
            {"ఆఫీస్ కి దారి చూపించు", "NAVIGATE:office"},
    };

    static boolean fits(String said, String expected) {
        if (expected.startsWith("ASK:")) return VoiceAccuracy4ProbeTest.fits(said, expected);
        return ScreenVoiceProbeTest.fits(said, expected);
    }

    static List<String> wrong() {
        List<String> wrong = new ArrayList<>();
        for (String[] s : SAID) {
            if (fits(s[0], s[1])) continue;
            String goal = VoiceAccuracy4ProbeTest.agentGoal(s[0]);
            wrong.add(s[0] + "  =>  " + IndianPhrasingsProbeTest.shown(ScreenVoiceProbeTest.route(s[0])) + (goal == null ? "" : "  [agent: " + goal + "]") + "   (want " + s[1] + ")");
        }
        return wrong;
    }

    @Test
    public void everyTeluguPhrasingLandsOnTheRightCommand() {
        assertTrue("at least 150 phrasings", SAID.length >= 150);
        List<String> wrong = wrong();
        assertEquals(wrong.size() + " of " + SAID.length + " wrong:\n" + String.join("\n", wrong), 0, wrong.size());
    }

    /** Command words in Telugu script read as the Latin Telugu the parser knows. */
    @Test
    public void teluguScriptReadsAsLatinTelugu() {
        assertEquals("amma ki call cheyyi", TeluguScript.latin("అమ్మ కి కాల్ చెయ్యి"));
        assertEquals("wifi on cheyyi", TeluguScript.latin("వైఫై ఆన్ చెయ్యి"));
        assertEquals("volume tagginchu", TeluguScript.latin("వాల్యూమ్ తగ్గించు"));
        assertEquals("udayam 6 ki alarm pettu", TeluguScript.latin("ఉదయం 6 కి అలారం పెట్టు"));
        assertEquals("5 nimishala timer pettu", TeluguScript.latin("5 నిమిషాల టైమర్ పెట్టు"));
        assertEquals("repu 5 ki gurtu cheyyi", TeluguScript.latin("రేపు 5 కి గుర్తు చెయ్యి"));
        assertEquals("venakki vellu", TeluguScript.latin("వెనక్కి వెళ్ళు"));
        assertEquals("pampu", TeluguScript.latin("పంపు"));
        assertEquals("sayantram", TeluguScript.latin("సాయంత్రం"));
        assertEquals("hotspot", TeluguScript.latin("హాట్\u200Cస్పాట్"));
        assertEquals("6 ki", TeluguScript.latin("౬ కి"));
        assertEquals("wifi on cheyyi", TeluguScript.latin("wifi ఆన్ చెయ్యి"));
        // No Telugu letters: the words are left as they are.
        assertEquals("turn on wifi", TeluguScript.latin("turn on wifi"));
    }

    /** A message's words go out exactly as said, in Telugu script; sending still asks first, and money is never sent. */
    @Test
    public void messageWordsStayAsSaidAndSendingStillAsks() {
        String[][] words = {
                {"రవి కి వాట్సాప్ లో హాయ్ పంపు", "ravi", "హాయ్"},
                {"రవి కి మెసేజ్ పంపు నేను వస్తున్నా అని", "ravi", "నేను వస్తున్నా"},
                {"అమ్మ కి నేను 5 నిమిషాల్లో వస్తాను అని చెప్పు", "amma", "నేను 5 నిమిషాల్లో వస్తాను"},
                {"ravi ki message pampu nenu late ga vastanu ani", "ravi", "nenu late ga vastanu"},
                {"suresh ki ok ani reply pampu", "suresh", "ok"},
        };
        for (String[] w : words) {
            List<VoiceCommand> got = ScreenVoiceProbeTest.route(w[0]);
            assertEquals(w[0], 1, got.size());
            assertEquals(w[0], VoiceCommand.Type.SEND_MESSAGE, got.get(0).type);
            assertEquals(w[0], w[1], got.get(0).target);
            assertEquals(w[0], w[2], got.get(0).message);
        }
        // The reminder's words come back as said too.
        assertEquals("పాలు కొనాలి", VoiceCommand.parse("రేపు 5 కి పాలు కొనాలి అని గుర్తు చెయ్యి").message);
        // Money in Telugu script is the MONEY command (refused), never a message saying "500".
        assertEquals(VoiceCommand.Type.MONEY, VoiceCommand.parse("రవి కి 500 రూపాయలు పంపు").type);
        assertEquals(VoiceCommand.Type.MONEY, VoiceCommand.parse("amma ki 1000 pampu").type);
        // Calls and messages still ask first.
        assertTrue(AgentRules.sensitive("send a message to ravi"));
        assertTrue(AgentRules.sensitive("call amma"));
    }
}
