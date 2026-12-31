package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The same request with its words in another order. */
public class WordOrderTest {
    private static String read(String t) {
        VoiceCommand c = VoiceCommand.parse(t);
        return c.type + "|" + c.target + "|" + c.message;
    }

    private static void all(String... pairs) {
        StringBuilder wrong = new StringBuilder();
        for (String p : pairs) {
            String[] w = p.split(" => ");
            if (!read(w[0]).equals(w[1])) wrong.append("\n").append(w[0]).append(" => ").append(read(w[0])).append(", not ").append(w[1]);
        }
        assertEquals("", wrong.toString());
    }

    @Test public void hindiWithTheDetailLast() {
        all("weather batao hyderabad ka => WEATHER|hyderabad|", "mausam kaisa hai mumbai mein => WEATHER|mumbai|", "alarm band karo subah 6 baje ka => ALARM_CONTROL|cancel:06:00|", "alarm band karo saare => ALARM_CONTROL|all|",
                "gaana chalao arijit singh ka => SEARCH|youtube|arijit singh", "volume karo 50 percent => VOLUME_SET|50|", "brightness karo full => BRIGHTNESS|max|", "rasta batao charminar ka => NAVIGATE|charminar|",
                "news sunao telugu mein => NEWS|telugu|", "news sunao cricket ki => NEWS|cricket|", "time batao london ka => WORLD_TIME|london|", "phone silent karo 10 minute ke liye => QUIET_FOR|silent|+10", "matlab batao serendipity ka => INFO|moto14:free|meaning|serendipity");
    }

    @Test public void hindiWithTheVerbFirst() {
        all("kaato call => CALL_CONTROL|end|", "uthao call => CALL_CONTROL|answer|", "batao time => TIME||", "sunao news => NEWS||", "jao peeche => BACK||", "silent karo phone => RINGER|silent|", "like karo is video ko => TAP|like|",
                "bolo ravi ko ki main late hoon => SEND_MESSAGE|ravi|main late hoon", "share karo location ravi ko => OPEN_CHAT|ravi|location", "daalo doodh list mein => LIST_ADD|shopping|doodh", "calculate karo 25 plus 30 => CALCULATE||25 plus 30");
    }

    @Test public void teluguInAnyOrder() {
        all("message pampu ravi ki nenu vastunna ani => SEND_MESSAGE|ravi|nenu vastunna", "cheppu ravi ki nenu vastunna => SEND_MESSAGE|ravi|nenu vastunna", "phone chey amma ki => CALL|amma|", "pettu alarm 6 gantalaku => ALARM|06:00|",
                "alarm teeseyi 6 gantaladi => ALARM_CONTROL|cancel:06:00|", "weather ela undi hyderabad lo => WEATHER|hyderabad|", "varsham padutunda repu => WEATHER||tomorrow", "paatalu pettu sid sriram vi => SEARCH|youtube|sid sriram",
                "chaduvu whatsapp messages => READ_NOTIFICATIONS|whatsapp|", "vellali charminar ki => NAVIGATE|charminar|", "ettu call => CALL_CONTROL|answer|", "cheppu time entha => TIME||", "add chey paalu shopping list lo => LIST_ADD|shopping|paalu", "news cheppu telugu lo => NEWS|telugu|");
        for (String t : new String[]{"వాతావరణం చెప్పు హైదరాబాద్ లో", "वेदर बताओ हैदराबाद का"}) assertEquals(t, "hyderabad", CityNames.english(VoiceCommand.parse(t).target));
    }

    @Test public void aVerbIsNobodysName() {
        all("video call karo ravi ko => WHATSAPP_CALL|ravi|video", "directions batao airport ke => NAVIGATE|airport|", "search karo youtube pe believer => SEARCH|youtube|believer", "play chey believer youtube lo => SEARCH|youtube|believer",
                "reply ivvu ravi ki ok ani => SEND_MESSAGE|ravi|ok", "kholo mera whatsapp => OPEN_APP|whatsapp|", "sunao mujhe arijit singh ke gaane => SEARCH|youtube|arijit singh", "naaku chupinchu hyderabad weather => WEATHER|hyderabad|");
    }

    @Test public void forTheOneWhoAsks() {
        all("mere liye alarm lagao 6 baje ka => ALARM|06:00|", "naa kosam alarm pettu 6 ki => ALARM|06:00|", "mujhe weather dikhao => WEATHER||", "kitne baje hain batao => TIME||");
    }

    /** Questions for the AI stay as they were said. */
    @Test public void questionsStay() {
        for (String t : new String[]{"batao pyaar kya hota hai", "mujhe batao biryani kaise banate hain", "difference batao java aur python mein", "capital batao france ki", "cheppu modi evaru", "vellali ani undi naaku goa ki", "essay likho cow par", "story likho ek raja ki", "kal kya karna chahiye mujhe batao"})
            assertEquals(t, VoiceCommand.Type.UNKNOWN, VoiceCommand.parse(t).type);
    }

    @Test public void onlyAWrongPlaceIsRead() {
        assertTrue(WordOrder.wrong("sunao news", new VoiceCommand(VoiceCommand.Type.NEWS, "sunao")));
        assertFalse(WordOrder.wrong("news about karol bagh", new VoiceCommand(VoiceCommand.Type.NEWS, "karol bagh")));
        assertFalse(WordOrder.wrong("call ravi", new VoiceCommand(VoiceCommand.Type.CALL, "ravi")));
        assertTrue(WordOrder.orders("weather").isEmpty());
        assertTrue(WordOrder.orders("what is the capital of france").isEmpty());
        assertEquals("[hyderabad ka weather batao]", WordOrder.orders("weather batao hyderabad ka").toString());
    }
}
