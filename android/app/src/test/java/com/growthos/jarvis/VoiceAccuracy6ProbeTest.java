package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

/**
 * Fuller Hindi and Hinglish sentences, as the speech recognizer writes them in Latin letters and in Devanagari
 * ("मम्मी को कॉल करो", "वाईफाई बंद करो", or mixed: "wifi बंद करो"), and searches where the words after "in" are a place,
 * not an app ("search weather in delhi"), through the same steps as {@link IndianPhrasingsProbeTest#route}.
 * <p>
 * Expectations are written as in {@link VoiceAccuracy5ProbeTest}.
 */
public class VoiceAccuracy6ProbeTest {

    static final String[][] SAID = {
            // "in <place>" stays in the search; only an app's name after "in" / "on" is the app
            {"search weather in delhi", "SEARCH:"},
            {"search restaurants in mumbai", "SEARCH:"},
            {"search news in hindi", "SEARCH:"},
            {"search best schools in pune", "SEARCH:"},
            {"search flats for rent in bangalore", "SEARCH:"},
            {"find pg in noida", "SEARCH:"},
            {"search petrol price in chennai", "SEARCH:"},
            {"look up train timings in kolkata", "SEARCH:"},
            {"search lofi on youtube", "SEARCH:youtube"},
            {"search shoes on flipkart", "SEARCH:flipkart"},
            {"search biryani on swiggy", "SEARCH:swiggy"},
            {"search headphones on amazon", "SEARCH:amazon"},
            {"search ravi in whatsapp", "SEARCH:whatsapp"},
            {"search jobs in hyderabad on google", "SEARCH:google"},
            {"search weather in delhi on chrome", "SEARCH:chrome"},
            {"play songs in hindi", "SEARCH:youtube"},
            // calls and messages in Hinglish
            {"mummy ko call karo", "CALL:mummy"},
            {"jaldi se mummy ko phone lagao", "CALL:mummy"},
            {"didi ko call kar do na", "CALL:didi"},
            {"papa ko phone karo abhi", "CALL:papa"},
            {"mummy ko phone laga do jaldi", "CALL:mummy"},
            {"mere papa ko call karo", "CALL>Papa"},
            {"amit ko video call lagao", "WHATSAPP_CALL:amit"},
            {"bhaiya ko whatsapp video call karo", "WHATSAPP_CALL:bhaiya"},
            {"papa ko whatsapp pe bolo main late hoon", "SEND_MESSAGE:papa"},
            {"rahul ko whatsapp pe bolo kal milte hain", "SEND_MESSAGE:rahul"},
            {"bhaiya ko message bhejo ki main ghar aa raha hoon", "SEND_MESSAGE:bhaiya"},
            {"priya ko bol do ki khana kha liya", "SEND_MESSAGE:priya"},
            {"mummy ko bolo ki main 10 minute mein pahunch raha hoon", "SEND_MESSAGE:mummy"},
            {"papa ko message kar do ki aaj der ho jayegi", "SEND_MESSAGE:papa"},
            {"rahul ko whatsapp karo ki meeting cancel ho gayi", "SEND_MESSAGE:rahul"},
            {"didi ko msg bhej do happy birthday", "SEND_MESSAGE:didi"},
            // alarms, timers, reminders
            {"subah 6 baje ka alarm laga do", "ALARM:06:00"},
            {"subah saat baje ka alarm lagao", "ALARM:07:00"},
            {"raat 10 baje ka alarm set karo", "ALARM:22:00"},
            {"kal subah 6 baje uthana mujhe", "ALARM:06:00"},
            {"mujhe subah 5 baje utha dena", "ALARM:05:00"},
            {"alarm 6 baje ka laga do kal ke liye", "ALARM:06:00"},
            {"das minute ka timer lagao", "TIMER:600"},
            {"aadhe ghante ka timer laga do", "TIMER:1800"},
            {"15 minute ka timer start karo", "TIMER:900"},
            {"kal 5 baje meeting yaad dilana", "REMINDER_PLAN:tomorrow 17:00"},
            {"kal 11 baje meeting hai yaad dila dena", "REMINDER_PLAN:tomorrow 11:00"},
            {"parso 4 baje bank jaana hai yaad dilana", "REMINDER_PLAN:in:2 16:00"},
            {"parso subah 10 baje meeting hai yaad dilana", "REMINDER_PLAN:in:2 10:00"},
            {"har roz subah 8 baje dawai yaad dilana", "REMINDER_PLAN"},
            {"shaam 6 baje dawai yaad dilana", "REMINDER:18:00"},
            {"1 ghante baad yaad dilana gas band karni hai", "REMINDER:+3600"},
            // switches, volume, brightness, torch
            {"wifi band karo", "TOGGLE:wifi"},
            {"wifi ko band kar do", "TOGGLE:wifi"},
            {"wifi chalu karo", "TOGGLE:wifi"},
            {"bluetooth bandh karo", "TOGGLE:bluetooth"},
            {"hotspot chalu kar do", "TOGGLE:hotspot"},
            {"internet band kar do", "TOGGLE:mobile data"},
            {"flight mode chalu karo", "TOGGLE:airplane mode"},
            {"bluetooth chalu kar do aur wifi band kar do", "TOGGLE:bluetooth + TOGGLE:wifi"},
            {"awaaz kam karo", "VOLUME:down"},
            {"awaaz badhao", "VOLUME:up"},
            {"awaaz badha do thodi", "VOLUME:up"},
            {"awaaz puri kar do", "VOLUME:max"},
            {"awaaz bilkul band kar do", "VOLUME:mute"},
            {"phone ki awaaz kam karo", "VOLUME:down"},
            {"roshni badhao", "BRIGHTNESS:up"},
            {"screen ki roshni kam karo", "BRIGHTNESS:down"},
            {"torch jalao", "TORCH:on"},
            {"flashlight bujha do", "TORCH:off"},
            {"batti jala do", "TORCH:on"},
            {"torch chalu karo", "TORCH:on"},
            // songs
            {"youtube pe arijit ke gaane chalao", "SEARCH:youtube"},
            {"youtube par arijit singh ka gaana chalao", "SEARCH:youtube"},
            {"spotify pe arijit singh chalao", "SEARCH:spotify"},
            {"arijit singh ke gaane bajao", "SEARCH:youtube"},
            {"youtube mein kesariya search karo", "SEARCH:youtube"},
            {"agla gaana chalao", "MEDIA:next"},
            {"gaana agla lagao", "MEDIA:next"},
            {"ye gaana skip karo", "MEDIA:next"},
            {"gaana rok do", "MEDIA:pause"},
            // the screen, notifications, calls
            {"screen pe kya likha hai padho", "READ_SCREEN"},
            {"screen pe jo likha hai wo padho", "READ_SCREEN"},
            {"ye kya likha hai padh ke batao", "READ_SCREEN"},
            {"screen pe kya hai batao", "READ_SCREEN"},
            {"ye screen padh ke sunao", "READ_SCREEN"},
            {"mera notification padho", "READ_NOTIFICATIONS"},
            {"naye message padho", "READ_NOTIFICATIONS"},
            {"missed call kiska tha", "MISSED_CALLS"},
            {"thoda neeche scroll karo", "SCROLL:down"},
            {"neeche ki taraf scroll karo", "SCROLL:down"},
            {"peeche chalo", "BACK"},
            {"wapas jao", "BACK"},
            {"home screen pe le chalo", "HOME"},
            {"phone ko lock karo", "LOCK"},
            {"kya aaj baarish hogi", "WEATHER"},
            {"delhi ka mausam batao", "WEATHER:delhi"},
            {"office jane ka rasta dikhao", "NAVIGATE:office"},
            // Devanagari
            {"मम्मी को कॉल करो", "CALL:mummy"},
            {"पापा को फोन करो", "CALL:papa"},
            {"दीदी को कॉल कर दो", "CALL:didi"},
            {"मेरे पापा को कॉल करो", "CALL>Papa"},
            {"पापा को फोन करो अभी", "CALL:papa"},
            {"राहुल को वीडियो कॉल करो", "WHATSAPP_CALL:rahul"},
            {"राहुल को व्हाट्सएप पे बोलो मैं लेट हूँ", "SEND_MESSAGE:rahul"},
            {"पापा को बोलो मैं घर आ रहा हूँ", "SEND_MESSAGE:papa"},
            {"प्रिया को मैसेज भेजो कि कल मिलते हैं", "SEND_MESSAGE:priya"},
            {"मम्मी को व्हाट्सएप पर बोलो खाना खा लिया", "SEND_MESSAGE:mummy"},
            {"भैया को मैसेज करो कि मैं पहुँच गया", "SEND_MESSAGE:bhaiya"},
            {"पापा को कहो कि दवाई ले लो", "SEND_MESSAGE:papa"},
            {"दीदी को हैप्पी बर्थडे भेजो", "SEND_MESSAGE:didi"},
            {"सुबह 6 बजे का अलार्म लगा दो", "ALARM:06:00"},
            {"सुबह छह बजे का अलार्म लगाओ", "ALARM:06:00"},
            {"रात दस बजे का अलार्म लगाओ", "ALARM:22:00"},
            {"साढ़े सात बजे का अलार्म लगाओ", "ALARM:07:30"},
            {"कल सुबह छह बजे उठा देना", "ALARM:06:00"},
            {"अलार्म 6 बजे का लगा दो कल के लिए", "ALARM:06:00"},
            {"पांच मिनट का टाइमर लगा दो", "TIMER:300"},
            {"आधे घंटे का टाइमर लगाओ", "TIMER:1800"},
            {"कल 5 बजे मीटिंग याद दिलाना", "REMINDER_PLAN:tomorrow 17:00"},
            {"परसों 4 बजे बैंक जाना है याद दिलाना", "REMINDER_PLAN:in:2 16:00"},
            {"दो घंटे बाद याद दिलाना कि गैस बंद करनी है", "REMINDER:+7200"},
            {"वाईफाई बंद करो", "TOGGLE:wifi"},
            {"वाईफाई को बंद कर दो", "TOGGLE:wifi"},
            {"ब्लूटूथ ऑन करो", "TOGGLE:bluetooth"},
            {"मोबाइल डेटा बंद करो", "TOGGLE:mobile data"},
            {"फ्लाइट मोड ऑन करो", "TOGGLE:airplane mode"},
            {"वाईफाई और ब्लूटूथ चालू करो", "TOGGLE:wifi + TOGGLE:bluetooth"},
            {"आवाज़ कम करो", "VOLUME:down"},
            {"आवाज़ थोड़ी कम करो", "VOLUME:down"},
            {"आवाज़ पूरी कर दो", "VOLUME:max"},
            {"वॉल्यूम फुल करो", "VOLUME:max"},
            {"स्क्रीन की ब्राइटनेस बढ़ाओ", "BRIGHTNESS:up"},
            {"टॉर्च जला दो", "TORCH:on"},
            {"टॉर्च बंद करो", "TORCH:off"},
            {"टॉर्च जलाओ और आवाज़ कम करो", "TORCH:on + VOLUME:down"},
            {"यूट्यूब पे अरिजीत के गाने चलाओ", "SEARCH:youtube"},
            {"यूट्यूब पर लोफी सर्च करो", "SEARCH:youtube"},
            {"अगला गाना चलाओ", "MEDIA:next"},
            {"ये गाना बदलो", "MEDIA:next"},
            {"गाना रोको", "MEDIA:pause"},
            {"स्क्रीन पे क्या लिखा है पढ़ो", "READ_SCREEN"},
            {"स्क्रीन पर क्या है बताओ", "READ_SCREEN"},
            {"मेरे नोटिफिकेशन पढ़ो", "READ_NOTIFICATIONS"},
            {"किसने कॉल किया", "MISSED_CALLS"},
            {"मिस्ड कॉल किसका था", "MISSED_CALLS"},
            {"पीछे जाओ", "BACK"},
            {"थोड़ा नीचे स्क्रॉल करो", "SCROLL:down"},
            {"ऊपर स्क्रॉल करो", "SCROLL:up"},
            {"होम स्क्रीन पे ले चलो", "HOME"},
            {"फोन को लॉक करो", "LOCK"},
            {"स्क्रीनशॉट ले लो", "SCREENSHOT"},
            {"बैटरी कितनी है", "BATTERY"},
            {"कितने बजे हैं", "TIME"},
            {"आज कौन सा दिन है", "DATE"},
            {"क्या आज बारिश होगी", "WEATHER"},
            {"दिल्ली का मौसम बताओ", "WEATHER:delhi"},
            {"घर का रास्ता दिखाओ", "NAVIGATE:home"},
            {"व्हाट्सएप खोलो", "APP:WhatsApp"},
            {"इंस्टाग्राम खोलो", "APP:Instagram"},
            {"यूट्यूब बंद करो", "CLOSE_APP:youtube"},
            {"फोन साइलेंट करो", "RINGER:silent"},
            {"सेल्फी लो", "PHOTO:selfie"},
            // Hindi words in Devanagari mixed with English ones
            {"wifi बंद करो", "TOGGLE:wifi"},
            {"mummy को call करो", "CALL:mummy"},
            {"torch जला दो", "TORCH:on"},
            {"youtube पे गाने चलाओ", "SEARCH:youtube"},
            {"alarm लगा दो सुबह 6 बजे", "ALARM:06:00"},
            {"mummy को whatsapp पे बोलो main late hoon", "SEND_MESSAGE:mummy"},
    };

    static List<String> wrong() {
        List<String> wrong = new ArrayList<>();
        for (String[] s : SAID) {
            if (VoiceAccuracy5ProbeTest.fits(s[0], s[1])) continue;
            wrong.add(s[0] + "  =>  " + IndianPhrasingsProbeTest.shown(IndianPhrasingsProbeTest.route(s[0])) + "   (want " + s[1] + ")");
        }
        return wrong;
    }

    @Test
    public void everyPhrasingLandsOnTheRightCommand() {
        assertTrue("at least 120 phrasings", SAID.length >= 120);
        List<String> wrong = wrong();
        assertEquals(wrong.size() + " of " + SAID.length + " routed wrong:\n" + String.join("\n", wrong), 0, wrong.size());
    }

    @Test
    public void noneRepeatsAnEarlierProbe() {
        java.util.Set<String> earlier = new java.util.HashSet<>();
        for (String[][] list : Arrays.asList(IndianPhrasingsProbeTest.SAID, VoiceAccuracy4ProbeTest.SAID, VoiceAccuracy5ProbeTest.SAID))
            for (String[] s : list) earlier.add(s[0]);
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String[] s : SAID) {
            assertTrue("already in an earlier probe: " + s[0], !earlier.contains(s[0]));
            assertTrue("said twice: " + s[0], seen.add(s[0]));
        }
    }

    @Test
    public void aPlaceStaysInTheSearch() {
        VoiceCommand c = VoiceCommand.parse("search weather in delhi");
        assertEquals("", c.target);
        assertEquals("weather in delhi", c.message);
        assertEquals("jobs in hyderabad", VoiceCommand.parse("search jobs in hyderabad on google").message);
        assertEquals("lofi", VoiceCommand.parse("search lofi on youtube").message);
        // On the phone, an installed app after "in" is the app; a place still isn't.
        List<AppMatcher.App> before = SearchPlace.installed;
        try {
            SearchPlace.installed = Arrays.asList(new AppMatcher.App("Meesho", "com.meesho.supply"), new AppMatcher.App("YouTube", "com.google.android.youtube"));
            assertEquals("meesho", VoiceCommand.parse("search sarees in meesho").target);
            assertEquals("", VoiceCommand.parse("search hotels in goa").target);
            // A word after "on" that is no installed app stays in the search too.
            assertEquals("", VoiceCommand.parse("search sarees on mystore").target);
        } finally {
            SearchPlace.installed = before;
        }
    }

    @Test
    public void devanagariBecomesTheHinglishTheParserReads() {
        assertEquals("mummy ko call karo", HindiScript.latin("मम्मी को कॉल करो"));
        assertEquals("wifi band karo", HindiScript.latin("वाईफाई बंद करो"));
        assertEquals("wifi band karo", HindiScript.latin("wifi बंद करो"));
        // Letter by letter, with the "a" Hindi leaves silent.
        assertEquals("badlo", HindiScript.spell("बदलो"));
        assertEquals("karna", HindiScript.spell("करना"));
        assertEquals("rahul", HindiScript.spell("राहुल"));
        assertEquals("priya", HindiScript.spell("प्रिया"));
        assertEquals("ki", HindiScript.spell("कि"));
        assertEquals("zyada", HindiScript.spell("ज़्यादा"));
        assertEquals("set alarm for 6", HindiScript.latin("set alarm for 6"));
        assertFalse(HindiScript.has("call mummy"));
        assertNull(HindiScript.latin(null));
    }

    @Test
    public void sensitiveStepsStillAskFirstAndMessagesKeepTheirWords() {
        // A message said in Devanagari is sent in Devanagari, word for word.
        VoiceCommand m = VoiceCommand.parse("राहुल को व्हाट्सएप पे बोलो मैं लेट हूँ");
        assertEquals(VoiceCommand.Type.SEND_MESSAGE, m.type);
        assertEquals("मैं लेट हूँ", m.message);
        assertEquals("खाना खा लिया", VoiceCommand.parse("मम्मी को व्हाट्सएप पर बोलो खाना खा लिया").message);
        assertEquals("main late hoon", IndianPhrasingsProbeTest.route("papa ko whatsapp pe bolo main late hoon").get(0).message);
        assertEquals("मैं आ रहा हूँ", IndianPhrasingsProbeTest.route("राहुल को कॉल करो और फिर मम्मी को मैसेज करो कि मैं आ रहा हूँ").get(1).message);
        // Calls and messages stay calls and messages, so they ask first.
        assertEquals(VoiceCommand.Type.CALL, VoiceCommand.parse("मम्मी को कॉल करो").type);
        assertEquals(VoiceCommand.Type.CALL, VoiceCommand.parse("papa ko phone karo abhi").type);
        // The extra word at the end is never cut from a message.
        assertEquals("main aa raha hoon abhi", VoiceCommand.parse("papa ko bolo main aa raha hoon abhi").message);
        // Money said in Devanagari is never turned into a message or a payment Jarvis makes by itself.
        for (String s : new String[]{"राहुल को 500 रुपये भेजो", "rahul ko 500 rupaye bhejo"}) {
            VoiceCommand pay = VoiceCommand.parse(s);
            assertTrue(s, pay.type != VoiceCommand.Type.SEND_MESSAGE || Lessons.needsYes(pay));
            assertTrue(s, pay.type != VoiceCommand.Type.MONEY || Lessons.needsYes(pay));
        }
        // "mere" only goes when it is "my": the person's own name stays.
        assertEquals("rahul bhai", VoiceCommand.parse("call rahul bhai").target);
    }
}
