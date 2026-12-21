package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

/**
 * Messages whose own words hold a command word ("message mom open the door", "tell rahul to call me after that",
 * "tell papa I sent 1,500 rupees"), group messages, family words, searches inside an app, and questions for the AI that
 * must never become commands, through the same steps as {@link IndianPhrasingsProbeTest#route}.
 * <p>
 * Expectations are written as in {@link VoiceAccuracy4ProbeTest}; "UNKNOWN" means the AI answers it, and "SEARCH:"
 * (no app) a web search.
 */
public class VoiceAccuracy8ProbeTest {

    static final String[][] SAID = {
            // a message whose own words hold send, pay, delete, call, open, search, "after that" or "and": a message, every word kept
            {"tell papa I sent 1,500 rupees", "SEND_MESSAGE:papa"},
            {"tell rahul to call me after that", "SEND_MESSAGE:rahul"},
            {"message mom open the door", "SEND_MESSAGE:mom"},
            {"whatsapp priya that I paid the bill", "SEND_MESSAGE:priya"},
            {"tell mom i will call her after that", "SEND_MESSAGE:mom"},
            {"message rahul send me the photos", "SEND_MESSAGE:rahul"},
            {"text priya delete that message", "SEND_MESSAGE:priya"},
            {"tell papa i paid the electricity bill", "SEND_MESSAGE:papa"},
            {"message amit pay me back tomorrow", "SEND_MESSAGE:amit"},
            {"tell rohit open the gate and wait", "SEND_MESSAGE:rohit"},
            {"message didi call me when you are free", "SEND_MESSAGE:didi"},
            {"whatsapp rahul i sent the money", "SEND_MESSAGE:rahul"},
            {"tell mummy i will pay the rent tomorrow", "SEND_MESSAGE:mummy"},
            {"message suresh send the documents and call me", "SEND_MESSAGE:suresh"},
            {"text ravi open the attachment", "SEND_MESSAGE:ravi"},
            {"tell priya to send me the address", "SEND_MESSAGE:priya"},
            {"message papa i transferred 2,000 rupees", "SEND_MESSAGE:papa"},
            {"tell rahul after that we will go home", "SEND_MESSAGE:rahul"},
            {"whatsapp amit delete the old group", "SEND_MESSAGE:amit"},
            {"message rohit can you call me back", "SEND_MESSAGE:rohit"},
            {"tell bhaiya to open the shop", "SEND_MESSAGE:bhaiya"},
            {"tell rahul i will be there at 5 and then we eat", "SEND_MESSAGE:rahul"},
            {"message priya search for the hotel", "SEND_MESSAGE:priya"},
            {"tell mom i reached and then i will call", "SEND_MESSAGE:mom"},
            {"message rahul play the song tonight", "SEND_MESSAGE:rahul"},
            {"whatsapp didi turn off the gas", "SEND_MESSAGE:didi"},
            {"tell ravi to book the tickets", "SEND_MESSAGE:ravi"},
            {"message amit send 500 to rohit", "SEND_MESSAGE:amit"},
            {"send a message to rahul saying call me after that", "SEND_MESSAGE:rahul"},
            {"send a whatsapp to mom saying open the door", "SEND_MESSAGE:mom"},
            {"tell rahul i will call him after that", "SEND_MESSAGE:rahul"},
            {"message rahul delete my number", "SEND_MESSAGE:rahul"},
            {"tell papa to pay the electricity bill", "SEND_MESSAGE:papa"},
            {"text mom send me 500 rupees", "SEND_MESSAGE:mom"},
            {"tell priya i have sent 2,500 rupees to your account", "SEND_MESSAGE:priya"},
            {"whatsapp ravi call me after the meeting", "SEND_MESSAGE:ravi"},
            {"message amit open the link i sent", "SEND_MESSAGE:amit"},
            {"message suresh i sent the file and then call me", "SEND_MESSAGE:suresh"},
            {"tell papa we will search for a flat tomorrow", "SEND_MESSAGE:papa"},
            {"message mom i opened the gift", "SEND_MESSAGE:mom"},
            {"tell didi the call got cut", "SEND_MESSAGE:didi"},
            {"whatsapp bhaiya i paid 3,200 for the tickets", "SEND_MESSAGE:bhaiya"},
            {"send a message to papa saying i sent 1,500 rupees", "SEND_MESSAGE:papa"},
            {"message papa that i transferred the money", "SEND_MESSAGE:papa"},
            {"tell rahul send money to priya", "SEND_MESSAGE:rahul"},
            {"message priya search my name on google", "SEND_MESSAGE:priya"},
            {"text rahul open youtube and watch my video", "SEND_MESSAGE:rahul"},
            // the same in Hindi
            {"rahul ko bolo mujhe call kare", "SEND_MESSAGE:rahul"},
            {"mummy ko message karo darwaza khol do", "SEND_MESSAGE:mummy"},
            {"priya ko whatsapp karo ki maine bill bhar diya", "SEND_MESSAGE:priya"},
            {"papa ko bolo maine 1500 rupaye bhej diye", "SEND_MESSAGE:papa"},
            // group messages
            {"message the family group good night", "SEND_MESSAGE:family group"},
            {"message the office group i am running late", "SEND_MESSAGE:office group"},
            {"whatsapp the college group happy diwali", "SEND_MESSAGE:college group"},
            {"tell the family group i reached safely", "SEND_MESSAGE:family group"},
            {"text the friends group party at 8", "SEND_MESSAGE:friends group"},
            {"message family group dinner is ready", "SEND_MESSAGE:family group"},
            {"message the cricket group match at 6", "SEND_MESSAGE:cricket group"},
            {"text the office group i am on leave today", "SEND_MESSAGE:office group"},
            {"message the society group water will be off tomorrow", "SEND_MESSAGE:society group"},
            {"message the school group", "SEND_MESSAGE:school group"},
            {"family group mein good night bhejo", "SEND_MESSAGE:family group"},
            {"family group ko message karo good night", "SEND_MESSAGE:family group"},
            // family words: the contact look-up knows "my wife", "my brother"
            {"call my wife", "CALL:my wife"},
            {"message my brother", "SEND_MESSAGE:my brother"},
            {"call didi", "CALL:didi"},
            {"call bhaiya", "CALL:bhaiya"},
            {"call my sister", "CALL:my sister"},
            {"message my wife i am on the way", "SEND_MESSAGE:my wife"},
            {"call my husband", "CALL:my husband"},
            {"text my mom i am fine", "SEND_MESSAGE:my mom"},
            {"call my dad", "CALL:my dad"},
            {"call my father", "CALL:my father"},
            {"message my mother good night", "SEND_MESSAGE:my mother"},
            {"call my son", "CALL:my son"},
            {"call my daughter", "CALL:my daughter"},
            {"call my brother", "CALL:my brother"},
            {"tell my wife i will be late", "SEND_MESSAGE:my wife"},
            {"call my bhai", "CALL:my bhai"},
            {"message my sister happy birthday", "SEND_MESSAGE:my sister"},
            {"message my mom happy birthday", "SEND_MESSAGE:my mom"},
            {"message my dad i reached", "SEND_MESSAGE:my dad"},
            {"tell my brother to call me", "SEND_MESSAGE:my brother"},
            {"text my sister i am coming", "SEND_MESSAGE:my sister"},
            {"whatsapp my wife good night", "SEND_MESSAGE:my wife"},
            {"message my boss i will be late", "SEND_MESSAGE:my boss"},
            {"call my grandma", "CALL:my grandma"},
            {"call nana", "CALL:nana"},
            {"call my uncle", "CALL:my uncle"},
            {"bhaiya ko call karo", "CALL:bhaiya"},
            {"didi ko call lagao", "CALL:didi"},
            {"meri wife ko call karo", "CALL:wife"},
            {"mere bhai ko message karo", "SEND_MESSAGE:bhai"},
            // searches in an app
            {"search biryani on zomato", "SEARCH:zomato"},
            {"find shoes on amazon", "SEARCH:amazon"},
            {"look up rahul on instagram", "SEARCH:instagram"},
            {"search kurta on myntra", "SEARCH:myntra"},
            {"find iphone on flipkart", "SEARCH:flipkart"},
            {"search pizza on swiggy", "SEARCH:swiggy"},
            {"look up cricket score on google", "SEARCH:google"},
            {"search arijit songs on spotify", "SEARCH:spotify"},
            {"search train on irctc", "SEARCH:irctc"},
            {"look up bus tickets on redbus", "SEARCH:redbus"},
            {"search rahul on facebook", "SEARCH:facebook"},
            {"find jobs on linkedin", "SEARCH:linkedin"},
            {"search groceries on blinkit", "SEARCH:blinkit"},
            {"look up recipes on youtube", "SEARCH:youtube"},
            {"search lipstick on nykaa", "SEARCH:nykaa"},
            {"search movies on netflix", "SEARCH:netflix"},
            {"search priya on whatsapp", "SEARCH:whatsapp"},
            {"find rahul on facebook", "SEARCH:facebook"},
            {"look up red shoes on myntra", "SEARCH:myntra"},
            {"search for biryani on zomato", "SEARCH:zomato"},
            {"search for headphones on flipkart", "SEARCH:flipkart"},
            {"find songs of arijit on spotify", "SEARCH:spotify"},
            {"search python course on youtube", "SEARCH:youtube"},
            {"look up flights on makemytrip", "SEARCH:makemytrip"},
            {"search my order on amazon", "SEARCH:amazon"},
            {"swiggy pe biryani search karo", "SEARCH:swiggy"},
            {"amazon pe shoes dhundo", "SEARCH:amazon"},
            {"instagram pe rahul ko search karo", "SEARCH:instagram"},
            // a search named in a payment app: the web, with every word; the payment app is never opened
            {"search recharge on paytm", "SEARCH:"},
            {"search shoes in paytm", "SEARCH:"},
            {"find movies on paytm", "SEARCH:"},
            {"search offers on phonepe", "SEARCH:"},
            {"look up my bank on google pay", "SEARCH:"},
            {"search cashback in gpay", "SEARCH:"},
            {"search coupons on phonepe", "SEARCH:"},
            {"find offers in paytm", "SEARCH:"},
            {"search bill payment on gpay", "SEARCH:"},
            {"look for cashback on cred", "SEARCH:"},
            {"paytm pe recharge search karo", "SEARCH:"},
            // questions for the AI never become a call, a message, a payment or a search in an app
            {"what is the call option in stocks", "UNKNOWN"},
            {"how do I open a bank account", "UNKNOWN"},
            {"why is my phone slow", "INFO:moto14:status | UNKNOWN"},
            {"what is a put option", "UNKNOWN"},
            {"how do I send money abroad", "UNKNOWN"},
            {"how to delete my instagram account", "UNKNOWN"},
            {"how do I call someone on whatsapp", "UNKNOWN"},
            {"what does pay later mean", "UNKNOWN"},
            {"how do I open a pdf", "UNKNOWN"},
            {"why does my phone call drop", "UNKNOWN"},
            {"how to send an email", "UNKNOWN"},
            {"what happens when i delete whatsapp", "UNKNOWN"},
            {"how do i transfer photos to my laptop", "UNKNOWN"},
            {"what is upi", "UNKNOWN"},
            {"how does google pay work", "UNKNOWN"},
            {"can you explain how to pay income tax", "UNKNOWN"},
            {"is it safe to send money on upi", "UNKNOWN"},
            {"what is the meaning of call it a day", "UNKNOWN"},
            {"how to open a demat account", "UNKNOWN"},
            {"why is my battery draining fast", "BATTERY | UNKNOWN"},
            {"how can i call international numbers cheaply", "UNKNOWN"},
            {"should i delete old messages", "UNKNOWN"},
            {"what is open source", "UNKNOWN"},
            {"how do i turn on developer options", "UNKNOWN"},
            {"who invented the telephone call", "UNKNOWN"},
            {"what's the best way to pay off a loan", "UNKNOWN"},
            {"how to message someone who blocked me", "UNKNOWN"},
            {"what is the difference between send and sent", "UNKNOWN"},
            {"what does after that mean", "UNKNOWN"},
            {"how to search on google", "UNKNOWN"},
            {"how do i search for a contact", "UNKNOWN"},
            {"what is call money in banking", "UNKNOWN"},
            {"how do i open an fd", "UNKNOWN"},
            {"what does delete account do", "UNKNOWN"},
            {"how can i send a large file", "UNKNOWN"},
            {"what is the best app to send money", "UNKNOWN"},
            {"why do people pay with upi", "UNKNOWN"},
            {"how to call a toll free number", "UNKNOWN"},
            {"what is an open market", "UNKNOWN"},
            {"how do i make a group call on whatsapp", "UNKNOWN"},
            {"what is a message queue", "UNKNOWN"},
            {"how to pay electricity bill online", "UNKNOWN"},
            {"can you tell me how to open a pdf on my phone", "UNKNOWN"},
            {"why does whatsapp delete messages", "UNKNOWN"},
            {"what is the call price of nifty", "UNKNOWN"},
            {"call option kya hota hai", "UNKNOWN"},
            {"bank account kaise khole", "UNKNOWN"},
            {"upi kaise kaam karta hai", "UNKNOWN"},
            {"how to open whatsapp web", "UNKNOWN"},
            {"how do i call an ambulance", "UNKNOWN"},
            {"what is open banking", "UNKNOWN"},
            // an actual request to send money is still refused (Jarvis never pays)
            {"send 500 rupees to rahul", "MONEY:rahul"},
    };

    static List<String> wrong() {
        List<String> wrong = new ArrayList<>();
        for (String[] s : SAID) {
            if (VoiceAccuracy4ProbeTest.fits(s[0], s[1])) continue;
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

    /** The message is sent with the owner's words, numbers with their commas too (the usual spoken confirm still comes first). */
    @Test
    public void messagesKeepEveryWordAndNumber() {
        String[][] words = {
                {"tell papa I sent 1,500 rupees", "i sent 1,500 rupees"},
                {"message papa i transferred 2,000 rupees", "i transferred 2,000 rupees"},
                {"send a message to papa saying i sent 1,500 rupees", "i sent 1,500 rupees"},
                {"whatsapp bhaiya i paid 3,200 for the tickets", "i paid 3,200 for the tickets"},
                {"tell priya i have sent 2,500 rupees to your account", "i have sent 2,500 rupees to your account"},
                {"text priya delete that message", "delete that message"},
                {"tell rahul after that we will go home", "after that we will go home"},
                {"message rohit can you call me back", "can you call me back"},
                {"message priya search for the hotel", "search for the hotel"},
                {"message mom open the door", "open the door"},
                {"message amit send 500 to rohit", "send 500 to rohit"},
                {"tell rahul i will be there at 5 and then we eat", "i will be there at 5 and then we eat"},
                {"message the family group good night", "good night"},
                {"tell the family group i reached safely", "i reached safely"},
                {"message my wife i am on the way", "i am on the way"},
                {"tell my brother to call me", "please call me"},
                {"message the school group", ""},
                {"message my brother", ""},
        };
        for (String[] w : words) {
            List<VoiceCommand> got = IndianPhrasingsProbeTest.route(w[0]);
            assertEquals(w[0], 1, got.size());
            assertEquals(w[0], VoiceCommand.Type.SEND_MESSAGE, got.get(0).type);
            assertEquals(w[0], w[1], got.get(0).message);
        }
        // A message still asks first.
        assertTrue(AgentRules.sensitive("send a message to rahul"));
        // A time to send it stays a time ("after 10 minutes" is read by ScheduledMessages, never the message).
        assertEquals(VoiceCommand.Type.SEND_LATER, VoiceCommand.parse("message ravi after 10 minutes saying hi").type);
        // "ko" says who is searched for: no part of the name.
        assertEquals("rahul", VoiceCommand.parse("instagram pe rahul ko search karo").message);
    }

    /** A request to send money is refused, the amount read whole; a message about money is only a message. */
    @Test
    public void moneyRequestsAreRefusedButMessagesAboutMoneyAreMessages() {
        String[][] pay = {{"send 500 rupees to rahul", "rahul", "500"}, {"send 1,500 rupees to rahul", "rahul", "1,500"},
                {"send rahul 1,500 rupees", "rahul", "1,500"}, {"transfer 2,000 to papa", "papa", "2,000"}};
        for (String[] p : pay) {
            VoiceCommand c = VoiceCommand.parse(p[0]);
            assertEquals(p[0], VoiceCommand.Type.MONEY, c.type);
            assertEquals(p[0], p[1], c.target);
            assertEquals(p[0], p[2], c.message);
        }
        // A note with the money is still a request to pay.
        assertEquals(VoiceCommand.Type.MONEY, VoiceCommand.parse("send 500 rupees to rahul saying happy birthday").type);
        assertEquals(VoiceCommand.Type.MONEY, VoiceCommand.parse("send 500 to that number").type);
        for (String s : new String[]{"tell papa I sent 1,500 rupees", "send a message to papa saying i sent 1,500 rupees"})
            assertEquals(s, VoiceCommand.Type.SEND_MESSAGE, VoiceCommand.parse(s).type);
    }

    /** A search never opens a bank, UPI, wallet or password app: it searches the web with every word said. */
    @Test
    public void aSearchNeverOpensAPaymentApp() {
        for (String[] s : SAID) {
            if (!s[1].equals("SEARCH:")) continue;
            VoiceCommand c = VoiceCommand.parse(s[0]);
            assertEquals(s[0], VoiceCommand.Type.SEARCH, c.type);
            assertEquals(s[0], "", c.target);
            assertTrue(s[0] + " => " + c.message, c.message.matches(".*\\b(?:paytm|phonepe|gpay|google pay|cred)\\b.*"));
        }
        assertEquals("recharge on paytm", VoiceCommand.parse("search recharge on paytm").message);
        for (String app : new String[]{"paytm", "phonepe", "google pay", "gpay", "cred", "my bank", "bhim upi"}) {
            assertFalse(app, SearchPlace.isApp(app, "on"));
            assertTrue(app, SearchPlace.moneyApp(app));
        }
        for (String app : new String[]{"youtube", "amazon", "swiggy", "instagram", "google play", "spotify"}) assertFalse(app, SearchPlace.moneyApp(app));
    }

    @Test
    public void noneRepeatsAnEarlierProbe() {
        java.util.Set<String> earlier = new java.util.HashSet<>();
        for (String[][] list : Arrays.asList(IndianPhrasingsProbeTest.SAID, VoiceAccuracy4ProbeTest.SAID, VoiceAccuracy5ProbeTest.SAID,
                VoiceAccuracy6ProbeTest.SAID, VoiceAccuracy7ProbeTest.SAID))
            for (String[] s : list) earlier.add(s[0]);
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String[] s : SAID) {
            assertTrue("already in an earlier probe: " + s[0], !earlier.contains(s[0]));
            assertTrue("said twice: " + s[0], seen.add(s[0]));
        }
    }
}
