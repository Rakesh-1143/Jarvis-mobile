package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** Dec 15 voice additions: everyday words for agent jobs, plain wishes ("i want to listen to music", "mujhe station jana hai"). */
public class RoundSeventeenTest {
    private static VoiceCommand p(String s) { return VoiceCommand.parse(s); }

    @Test public void everydayWaysToAskForAnAppJobReachTheAgent() {
        assertEquals("order pizza from swiggy", AgentRules.appTask("I want to order pizza from Swiggy"));
        assertEquals("get me a cab to the airport on uber", AgentRules.appTask("i need a cab to the airport on uber"));
        assertEquals("order food on zomato", AgentRules.appTask("help me order food on zomato"));
        assertEquals("book a bus to bangalore on redbus", AgentRules.appTask("i want to book a bus to bangalore on redbus"));
        assertEquals("order pizza on swiggy", AgentRules.appTask("mujhe swiggy se pizza mangwana hai"));
        assertEquals("book a cab to airport on uber", AgentRules.appTask("uber se airport jana hai"));
        assertEquals("book a ride to office on rapido", AgentRules.appTask("rapido se office jana hai"));
        assertEquals("order pizza from dominos", AgentRules.appTask("order pizza from dominos"));
        assertEquals("order a pizza from dominos on swiggy", AgentRules.appTask("order a pizza from dominos on swiggy"));
        assertNull(AgentRules.appTask("i want to listen to music"));
    }

    @Test public void twoScreenStepsThatEndInACartGoToTheAgent() {
        assertEquals("search shoes on myntra and add the first one to cart", AgentRules.goal("search shoes on myntra and add the first one to cart"));
        assertEquals("open amazon search for earphones and add the cheapest to cart", AgentRules.goal("open amazon search for earphones and add the cheapest to cart"));
        assertNull(AgentRules.goal("open youtube and play the first video"));
        assertNull(AgentRules.goal("open amazon and search for shoes"));
    }

    @Test public void plainWishesBecomeCommands() {
        for (String x : new String[]{"listen to music", "i wanna hear some songs", "i want to listen to some music"})
            assertEquals(x, "MEDIA|play", p(x).type + "|" + p(x).target);
        assertEquals("SEARCH|arijit singh", p("i want to listen to arijit singh").type + "|" + p("i want to listen to arijit singh").message);
        assertEquals(VoiceCommand.Type.UNKNOWN, p("listen to me").type);
        for (String x : new String[]{"i want to hear the news", "read the news", "hear the headlines"})
            assertEquals(x, "NEWS|", p(x).type + "|" + p(x).target);
        for (String x : new String[]{"ghar le chalo", "mujhe ghar jana hai"})
            assertEquals(x, "NAVIGATE|home", p(x).type + "|" + p(x).target);
        assertEquals("NAVIGATE|station", p("mujhe station jana hai").type + "|" + p("mujhe station jana hai").target);
        assertEquals("RIDE|airport", p("mujhe airport jana hai cab book karo").type + "|" + p("mujhe airport jana hai cab book karo").message);
        assertEquals(VoiceCommand.Type.UNKNOWN, p("mujhe bahar jana hai").type);
    }

    @Test public void orderJobsAndShoppingWords() {
        assertEquals("track my order on amazon", AgentRules.appTask("track my amazon order"));
        assertEquals("cancel my order on flipkart", AgentRules.appTask("cancel my flipkart order"));
        assertEquals("add milk and bread to cart on blinkit", AgentRules.appTask("add milk and bread to my blinkit cart"));
        assertEquals("reorder my last order on zomato", AgentRules.appTask("reorder my last order on zomato"));
        assertEquals(true, AgentRules.sensitive("Cancel order"));
        assertEquals(true, AgentRules.sensitive("Return item"));
        assertEquals("VIDEO", p("open the camera in video mode").type.name());
        assertEquals("youtube|workout music", p("make a playlist for my workout").target + "|" + p("make a playlist for my workout").message);
        assertEquals("amazon|iphone 16", p("what's the price of iphone 16 on amazon").target + "|" + p("what's the price of iphone 16 on amazon").message);
        assertEquals("iphone 16 price", p("compare prices of iphone 16").message);
        assertEquals(VoiceCommand.Type.UNKNOWN, p("check the price of it").type);
    }
}
