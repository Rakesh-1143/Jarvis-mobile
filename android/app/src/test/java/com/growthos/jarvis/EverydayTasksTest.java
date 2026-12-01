package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class EverydayTasksTest {
    private static String said(String text) {
        VoiceCommand c = VoiceCommand.parse(text);
        return c.type + " [" + c.target + "]" + (c.message.isEmpty() ? "" : " [" + c.message + "]");
    }

    @Test public void understandsEverydayJobs() {
        assertEquals("INFO [storage]", said("how much storage is left"));
        assertEquals("INFO [storage]", said("is my phone full"));
        assertEquals("EMAIL [ravi]", said("send an email to ravi"));
        assertEquals("EMAIL [ravi] [the report is ready]", said("email ravi saying the report is ready"));
        assertEquals("EMAIL []", said("compose an email"));
        assertEquals("SEND_MESSAGE [ravi] [hi]", said("send a message to ravi saying hi")); // WhatsApp, as before
        assertEquals("READ_NOTIFICATIONS [gmail]", said("read my emails"));
        assertEquals("READ_NOTIFICATIONS [gmail]", said("any new emails"));
        assertEquals("MAP_SEARCH [petrol pump]", said("find a petrol pump near me"));
        assertEquals("MAP_SEARCH [hospital]", said("nearest hospital"));
        assertEquals("MAP_SEARCH [restaurants]", said("restaurants nearby"));
        assertEquals("MAP_SEARCH [dir:vizag]", said("how far is vizag"));
        assertEquals("MAP_SEARCH [dir:the airport]", said("how long to get to the airport"));
        assertEquals("NEWS []", said("what's the news"));
        assertEquals("NEWS []", said("latest headlines"));
        assertEquals("NEWS [cricket]", said("cricket news"));
        assertEquals("NEWS [the election]", said("news about the election"));
        assertEquals("CAL_ADD [tomorrow 10:00] [Meeting with ravi]", said("add a meeting with ravi tomorrow at 10 am"));
        assertEquals("CAL_ADD [today 15:00] [Meeting]", said("schedule a meeting at 3"));
        assertEquals("CAL_ADD [] [Dentist]", said("create an event called dentist"));
        assertEquals("RIDE [uber] [the airport]", said("book an uber to the airport"));
        assertEquals("RIDE [] [hitec city]", said("book a cab to hitec city"));
        assertEquals("RIDE [ola]", said("book an ola auto"));
        assertEquals("SEARCH [swiggy] [biryani]", said("order biryani from swiggy"));
        assertEquals("SEARCH [amazon] [phone cover]", said("buy a phone cover on amazon"));
        assertEquals("OPEN_SCREEN [recorder]", said("record audio"));
        assertEquals("OPEN_SCREEN [recorder]", said("start a voice recording"));
        assertEquals("OPEN_SCREEN [screen_record]", said("record my screen"));
        assertEquals("OPEN_SCREEN [screen_record]", said("start screen recording"));
        assertEquals("OPEN_SCREEN [wallpaper]", said("change the wallpaper"));
        assertEquals("OPEN_SCREEN [sound]", said("change my ringtone"));
        assertEquals("OPEN_SCREEN [font]", said("increase font size"));
        assertEquals("OPEN_SCREEN [qr]", said("scan a qr code"));
        assertEquals("OPEN_SCREEN [gallery]", said("show my last photo"));
        assertEquals("CONNECT [wifi] [home]", said("connect to home wifi"));
        assertEquals("CONNECT [wifi] [jio fiber 5g]", said("connect to wifi called jio fiber 5g"));
        assertEquals("CONNECT [bluetooth] [earbuds]", said("connect my earbuds"));
        assertEquals("CONNECT [bluetooth] [car]", said("connect to my car via bluetooth"));
        assertEquals("TOGGLE [night light] [on]", said("turn on night light"));
        assertEquals("TOGGLE [night light] [off]", said("turn off eye comfort"));
        assertEquals("TOGGLE [night light] [on]", said("enable reading mode"));
        assertEquals(true, Toggles.rowMatches("night light", "Eye Comfort"));
        // Unchanged
        assertEquals("TOGGLE [wifi] [on]", said("turn on wifi"));
        assertEquals("NAVIGATE", VoiceCommand.parse("navigate to the airport").type.name());
        assertEquals("FIND_PHONE", VoiceCommand.parse("where is my phone").type.name());
        assertEquals("OPEN_APP [photos]", said("open photos"));
    }

    @Test public void teluguEnglish() {
        assertEquals("INFO [storage]", said("storage entha undi"));
        assertEquals("NEWS []", said("news cheppu"));
        assertEquals("NEWS [cricket]", said("cricket varthalu cheppu"));
        assertEquals("MAP_SEARCH [petrol bunk]", said("daggaralo petrol bunk ekkada"));
        assertEquals("MAP_SEARCH [dir:vizag]", said("vizag ki entha dooram"));
        assertEquals("EMAIL [ravi]", said("ravi ki email pampu"));
        assertEquals("READ_NOTIFICATIONS [gmail]", said("emails chadhuvu"));
        assertEquals("RIDE [uber] [airport]", said("airport ki uber book cheyyi"));
        assertEquals("RIDE [] [hitec city]", said("hitec city ki auto book cheyyi"));
        assertEquals("SEARCH [swiggy] [biryani]", said("swiggy lo biryani order cheyyi"));
        assertEquals("CONNECT [wifi] [home]", said("home wifi connect cheyyi"));
        assertEquals("CONNECT [bluetooth] [earbuds]", said("naa earbuds connect cheyyi"));
        assertEquals("OPEN_SCREEN [screen_record]", said("screen record cheyyi"));
        assertEquals("OPEN_SCREEN [recorder]", said("voice record cheyyi"));
        // Unchanged Telugu
        assertEquals("CALL [amma]", said("amma ki call cheyyi"));
        assertEquals("SEND_MESSAGE [ravi]", said("ravi ki message pampu"));
    }

    @Test public void sendingThingsNotWords() {
        assertEquals("MONEY [ravi] [500]", said("send 500 to ravi"));
        assertEquals("MONEY [ravi] [500]", said("send ravi 500 rupees"));
        assertEquals("MONEY [amma]", said("send money to amma"));
        assertEquals("SHARE_SCREEN [ravi]", said("send this photo to ravi"));
        assertEquals("SHARE_SCREEN [ravi]", said("send it to ravi"));
        assertEquals("SHARE_SCREEN [amma]", said("send this to amma on whatsapp"));
        assertEquals("SHARE_LINK [ravi]", said("send this link to ravi"));
        assertEquals("SHARE_LINK [ravi]", said("send ravi the link"));
        assertEquals("OPEN_CHAT [amma] [location]", said("send my location to amma"));
        assertEquals("OPEN_CHAT [ravi] [voice]", said("send a voice note to ravi"));
        assertEquals("OPEN_CHAT [ravi] [sticker]", said("send a sticker to ravi"));
        assertEquals("Tap the clip, then Location, and send your current location, Boss.", Everyday.attachHint("location"));
        // Real text messages stay messages
        assertEquals("SEND_MESSAGE [ravi] [hi]", said("send hi to ravi"));
        assertEquals("SEND_MESSAGE [the family group] [hi]", said("send hi to the family group"));
        assertEquals("SEND_MESSAGE [ravi] [i'm coming]", said("send a message to ravi saying i'm coming"));
    }

    @Test public void teluguSending() {
        assertEquals("SHARE_SCREEN [ravi]", said("idi ravi ki pampu"));
        assertEquals("SHARE_SCREEN [amma]", said("ee photo amma ki pampu"));
        assertEquals("SHARE_LINK [ravi]", said("ee link ravi ki pampu"));
        assertEquals("OPEN_CHAT [ravi] [location]", said("ravi ki location pampu"));
        assertEquals("OPEN_CHAT [amma] [location]", said("naa location amma ki pampu"));
        assertEquals("OPEN_CHAT [ravi] [voice]", said("ravi ki voice message pampu"));
        assertEquals("MONEY [ravi] [500]", said("ravi ki 500 pampu"));
        assertEquals("MONEY [amma]", said("amma ki dabbulu pampu"));
        assertEquals("SEND_MESSAGE [ravi] [hi]", said("ravi ki hi pampu"));
        assertEquals("SEND_MESSAGE [ravi] [vastunna]", said("ravi ki vastunna ani cheppu"));
        // Unchanged
        assertEquals("SEND_MESSAGE [ravi] [hi]", said("ravi ki hi ani message pampu"));
        assertEquals("SEND_MESSAGE [ravi]", said("ravi ki message pampu"));
        assertEquals("ALARM", VoiceCommand.parse("6 ki alarm pettu").type.name());
        assertEquals("CALL [amma]", said("amma ki call cheyyi"));
    }

    @Test public void namesFoundWithContacts() {
        List<String[]> s = Everyday.messageSplits("message ravi kumar i'm on the way");
        assertEquals("ravi kumar i'm|on the way", s.get(0)[0] + "|" + s.get(0)[1]);
        assertEquals("ravi kumar|i'm on the way", s.get(1)[0] + "|" + s.get(1)[1]);
        assertEquals("ravi|kumar i'm on the way", s.get(2)[0] + "|" + s.get(2)[1]);
        List<String[]> t = Everyday.messageSplits("tell amma that i'll be late");
        assertEquals("amma|i'll be late", t.get(2)[0] + "|" + t.get(2)[1]);
        assertEquals("ravi|", Everyday.messageSplits("text ravi").get(0)[0] + "|" + Everyday.messageSplits("text ravi").get(0)[1]);
        assertEquals(0, Everyday.messageSplits("tell me a joke").stream().filter(x -> x[0].equals("me")).count());
        assertEquals(0, Everyday.messageSplits("open whatsapp").size());
    }

    @Test public void questionsAreLookedUp() {
        assertEquals(true, Everyday.isQuestion("who is the prime minister of india"));
        assertEquals(true, Everyday.isQuestion("what does serendipity mean"));
        assertEquals(true, Everyday.isQuestion("how to make biryani"));
        assertEquals(false, Everyday.isQuestion("hello there"));
        assertEquals(false, Everyday.isQuestion("why"));
        assertEquals(false, Everyday.isQuestion("blue sky"));
    }

    @Test public void wordsAndPicking() {
        long gb = 1024L * 1024 * 1024;
        assertEquals("Boss, 23 GB free of 128 GB. That's 18% free.", Everyday.storageWords(23 * gb, 128 * gb));
        assertEquals("Boss, 4.5 GB free of 64 GB. That's 7% free. It's almost full; clearing big videos or app caches helps.", Everyday.storageWords((long) (4.5 * gb), 64 * gb));
        String xml = "<rss><channel><title>Top stories</title><item><title>Rain likely in Hyderabad today - The Hindu</title></item>"
                + "<item><title><![CDATA[India win series 3&amp;1 - ESPNcricinfo]]></title></item><item><title>Markets open higher - Mint</title></item></channel></rss>";
        List<String> h = Everyday.headlines(xml, 2);
        assertEquals(Arrays.asList("Rain likely in Hyderabad today", "India win series 3&1"), h);
        assertEquals("Top news. 1. Rain likely in Hyderabad today. 2. India win series 3&1.", Everyday.newsWords("", h));
        assertEquals("Boss, I couldn't get the news right now.", Everyday.newsWords("", Arrays.asList()));
        List<String> wifi = Arrays.asList("Wi-Fi", "On", "Home_5G", "Saved", "JioFiber-2.4", "Cafe Guest");
        assertEquals("Home_5G", Everyday.pickRow(wifi, "home", false));
        assertEquals("Cafe Guest", Everyday.pickRow(wifi, "cafe guest", false));
        assertNull(Everyday.pickRow(wifi, "office", false));
        List<String> bt = Arrays.asList("Paired devices", "boAt Airdopes 141", "Connected", "Swift Dzire", "Pair new device");
        assertEquals("boAt Airdopes 141", Everyday.pickRow(bt, "earbuds", true));
        assertEquals("Swift Dzire", Everyday.pickRow(bt, "swift", true));
        assertEquals("The report is ready", Everyday.subject("the report is ready"));
        assertEquals("Please send the invoice for march", Everyday.subject("please send the invoice for march by friday evening"));
    }
}
