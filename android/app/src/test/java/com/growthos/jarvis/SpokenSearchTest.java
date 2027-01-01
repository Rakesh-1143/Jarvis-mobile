package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** "Search …" is looked up and said; only who asks for the page, or for something to look at, gets a page. */
public class SpokenSearchTest {
    /** As CommandRunner asks it for a search that isn't for an app on the screen. */
    private static boolean said(String heard) {
        VoiceCommand c = VoiceCommand.parse(heard);
        assertEquals(heard, VoiceCommand.Type.SEARCH, c.type);
        return SpokenSearch.takes(heard, c.message, c.target.isEmpty() ? null : c.target.equals("chrome") ? Searches.CHROME : Searches.GOOGLE, !c.target.isEmpty());
    }

    @Test public void searchesAreSaid() {
        for (String t : new String[]{"search who is the prime minister of japan", "google best phone under 20000", "look up biryani recipe", "search india vs australia score on google", "search for the gold rate on google",
                "search python tutorial", "can you search what is photosynthesis", "google cheyi virat kohli", "google par search karo gold ka bhav", "gold rate today", "cricket score", "search how to open a bank account",
                "google how to download a youtube video", "search what is a website", "search gold rate on chrome", "check on google who won the match", "ask google who is the cm of telangana", "search in google and tell me the gold rate"})
            assertTrue(t, said(t));
    }

    @Test public void thePageOpensWhenItIsAskedFor() {
        for (String t : new String[]{"open google and search for cats", "open chrome and search for shoes", "search pictures of taj mahal", "search for cat videos", "search wallpapers", "show me gold rate on google", "search irctc login", "search for jarvis website", "search pnr status", "search live train running status", "search flight status of 6e 203", "search train status"})
            assertFalse(t, said(t));
    }

    @Test public void theAppOnTheScreenKeepsItsSearch() {
        assertFalse("blinkit isn't on the phone", SpokenSearch.takes("blinkit lo paalu order cheyyi", "paalu in blinkit", null, false));
        assertTrue("about buying", SpokenSearch.takes("search best time to buy gold", "best time to buy gold", null, false));
        assertFalse(SpokenSearch.takes("search shoes", "shoes", "in.amazon.mShop.android.shopping", false));
        assertFalse(SpokenSearch.takes("search ravi", "ravi", "com.whatsapp", false));
        assertFalse("the app is named", SpokenSearch.takes("search who is the pm of japan on youtube", "who is the pm of japan", Searches.YOUTUBE, true));
        assertTrue("no chat has that", SpokenSearch.takes("search who is the prime minister of japan", "who is the prime minister of japan", "com.whatsapp", false));
        assertFalse("typed in Chrome, as before", SpokenSearch.takes("search shoes", "shoes", Searches.CHROME, false));
    }

    @Test public void onlyTheWordsThatMatterAreLookedUp() {
        assertEquals("how old is virat kohli", SpokenSearch.words("it how old is virat kohli"));
        assertEquals("best laptops", SpokenSearch.words("the internet for best laptops"));
        assertEquals("who won the match", SpokenSearch.words("who won the match and tell me"));
        assertEquals("who won the match", SpokenSearch.words("and tell me who won the match"));
        assertEquals("gold ka bhav", SpokenSearch.words("gold ka bhav aur batao"));
        assertEquals("the internet", SpokenSearch.words("the internet"));
        assertEquals("", SpokenSearch.words(null));
    }

    @Test public void saidInOtherWords() {
        for (String[] x : new String[][]{{"check on google who won the match", "who won the match"}, {"look in google for the gold rate", "the gold rate"}, {"find out on the internet who won", "who won"},
                {"ask google who is the cm of telangana", "who is the cm of telangana"}, {"what does google say about ravi teja", "ravi teja"}, {"google lo chusi cheppu gold rate entha", "gold rate entha"}, {"search in google and tell me the gold rate", "the gold rate"}}) {
            VoiceCommand c = VoiceCommand.parse(x[0]);
            assertEquals(x[0], "SEARCH google " + x[1], c.type + " " + c.target + " " + c.message);
            assertTrue(x[0], MultiTask.parts(x[0]).size() < 2);
        }
        assertEquals(VoiceCommand.Type.OPEN_APP, VoiceCommand.parse("google maps").type);
        assertEquals("", VoiceCommand.parse("search for news").target);
        for (String t : new String[]{"ask google assistant to call mom", "check my google account", "is google down", "what does google do", "open google"}) assertNull(t, SpokenSearch.command(t));
    }

    @Test public void itsOwnWaysAnswerFirst() {
        assertEquals(VoiceCommand.Type.WEATHER, SpokenSearch.own("weather in delhi").type);
        assertEquals(VoiceCommand.Type.NEWS, SpokenSearch.own("latest news about isro").type);
        assertEquals("moto14:free", SpokenSearch.own("dollar rate").target);
        assertNull(SpokenSearch.own("biryani recipe"));
        assertNull("nothing is done on the phone for a search", SpokenSearch.own("call ravi"));
        assertNull(SpokenSearch.own("generate a password"));
    }

    @Test public void theQuestionInFindOut() {
        assertEquals("who won the match", SpokenSearch.question("find out who won the match"));
        assertEquals("the population of india", SpokenSearch.question("Find the population of India"));
        for (String t : new String[]{"find my phone", "find restaurants near me", "check my messages", "who won the match"}) assertSame(t, t, SpokenSearch.question(t));
    }

    @Test public void distances() {
        assertTrue(SpokenSearch.distance("vijayawada from hyderabad"));
        for (String t : new String[]{"the airport", "the airport from here", "office from home"}) assertFalse(t, SpokenSearch.distance(t));
    }

    @Test public void nothingFoundIsSaid() {
        assertEquals("Sorry Boss, I couldn't find that.", SpokenSearch.nothing(true));
    }

    /** The AI says the answer, not that it searched or where it read it. */
    @Test public void theAiIsToldToTalk() {
        String v = AskAi.voice("Boss", "Hyderabad", new java.util.Date(0), "", "");
        assertTrue(v, v.contains("phone call") && v.contains("never say that you searched") && v.contains("name no website, newspaper or source"));
    }

    private static String read(String t) { VoiceCommand c = VoiceCommand.parse(t); return c.type + "|" + c.target + "|" + c.message; }

    /** What is the owner's own stays on the phone. */
    @Test public void ownThingsAreNotSearchedOnTheWeb() {
        assertEquals("SEARCH|messages|ravi", read("search my messages for ravi"));
        assertEquals("SEARCH|whatsapp|address", read("search my whatsapp for the address"));
        assertEquals("NOTE_FIND|rent|", read("search for my notes about rent"));
        assertEquals("SEARCH|contacts|suresh", read("search my contacts for suresh"));
        assertEquals("SEARCH|contacts|john", read("search for john in contacts"));
        assertEquals("SEARCH|contacts|ravi", read("find ravi in my contacts"));
        assertEquals(read("what is ravi's number"), read("look up ravi's number in contacts"));
        assertEquals(VoiceCommand.Type.UNKNOWN, VoiceCommand.parse("don't search anything").type);
        assertEquals(VoiceCommand.Type.UNKNOWN, VoiceCommand.parse("check on internet speed").type);
        assertNotEquals(VoiceCommand.Type.SEARCH, VoiceCommand.parse("add search engine to my notes").type);
    }

    @Test public void theSearchWithoutTheWordsAroundIt() {
        String[][] all = {{"google kholo aur search karo cheap mobiles", "cheap mobiles"}, {"google karlo ki ind vs aus match kaun jeeta", "ind vs aus match kaun jeeta"}, {"google karke batao gold rate kya hai", "gold rate kya hai"}, {"google lo search chesi cheppu gold rate entha", "gold rate entha"},
                {"google lo pushpa photos chupinchu", "pushpa photos"}, {"do a google search for best schools in hyderabad", "best schools in hyderabad"}, {"show me the search results for tata nexon", "tata nexon"}, {"look online for the best mutual funds", "the best mutual funds"}};
        for (String[] x : all) {
            assertEquals(x[0], "SEARCH|google|" + x[1], read(x[0]));
            assertTrue(x[0], MultiTask.parts(x[0]).isEmpty());
        }
        assertEquals("a second job stays one", 2, MultiTask.parts("check on google who won the match and call ravi").size());
        assertEquals(2, MultiTask.parts("check on google who won the match and set an alarm for 6 am").size());
    }

    @Test public void aWordIsNotAPage() {
        for (String q : new String[]{"lyrics meaning of naatu naatu", "the meaning of pdf", "download speed of jio 5g", "logo design price", "photo frame price", "best photo editing app", "video editing course fees", "best website to learn python"}) assertFalse(q, SpokenSearch.page("google " + q, q));
        for (String q : new String[]{"best wallpapers", "pictures of the taj mahal", "pushpa songs download", "sbi login"}) assertTrue(q, SpokenSearch.page("search " + q, q));
        assertTrue("without Amazon", SpokenSearch.page("search shoes on amazon", "shoes in amazon"));
        assertTrue(SpokenSearch.page("show me hotels in ooty on google", "hotels in ooty on google"));
    }

    @Test public void placesNearMeAndWaysBetweenTwoPlaces() {
        for (String q : new String[]{"atm near me", "coffee shops nearby", "nearest hospital", "check hospitals near me"}) { VoiceCommand c = SpokenSearch.own(q); assertNotNull(q, c); assertEquals(q, VoiceCommand.Type.MAP_SEARCH, c.type); }
        assertNull(SpokenSearch.own("petrol price near me"));
        assertEquals("MAP_SEARCH|pharmacies|", read("look up pharmacies nearby"));
        assertNotEquals(VoiceCommand.Type.MAP_SEARCH, VoiceCommand.parse("find the nearest planet to the sun").type);
        assertEquals("MAP_SEARCH|dir:dubai from hyderabad|", read("how long does it take to fly from hyderabad to dubai"));
        assertTrue(SpokenSearch.distance("dubai from hyderabad"));
        assertFalse(SpokenSearch.distance("charminar from here"));
    }
}
