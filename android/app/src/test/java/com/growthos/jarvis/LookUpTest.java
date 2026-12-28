package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.Instant;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.GregorianCalendar;
import java.util.List;
import java.util.TimeZone;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** What is searched for, and which lines of the news and of Wikipedia the AI gets. The samples have the form the two sites send. */
public class LookUpTest {
    private static final Calendar NOW = new GregorianCalendar(2026, Calendar.DECEMBER, 28);
    private TimeZone was;

    @Before public void inIndia() { was = TimeZone.getDefault(); TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata")); }

    @After public void back() { TimeZone.setDefault(was); }

    // ---------- the search words ----------

    @Test public void theFrameOfAQuestionGoes() {
        String[][] all = {{"who is the chief minister of telangana?", "chief minister of telangana"}, {"can you tell me who won the ipl this year", "won the ipl 2026"}, {"who won ipl last year", "won ipl 2025"},
                {"how old is virat kohli", "virat kohli"}, {"how much is the iphone 17", "iphone 17 price"}, {"how many people live in india", "population of india"}, {"when is pushpa 3 coming out", "pushpa 3 release date"},
                {"who is the cm of andhra pradesh", "chief minister of andhra pradesh"}, {"when was abdul kalam born", "abdul kalam"}, {"tell me about isro", "isro"}, {"petrol price in hyderabad", "petrol price in hyderabad"}, {"is ratan tata alive", "ratan tata"}};
        for (String[] a : all) assertEquals(a[0], a[1], LookUp.words(a[0], NOW));
    }

    private static String news(String question, String city) { return LookUp.newsWords(question, LookUp.words(question, NOW), city); }

    @Test public void onlyWhatIsInTheNewsIsSearchedThere() {
        for (String t : new String[]{"who invented the telephone", "what is photosynthesis", "capital of japan"}) assertNull(t, news(t, "Hyderabad"));
        for (String t : new String[]{"what's happening in the world", "latest news", "today's headlines", "any news today"}) assertEquals(t, "", news(t, "Hyderabad"));
        assertEquals("a match without a name is India's cricket", "india cricket won the match yesterday when:3d", news("who won the match yesterday", "Hyderabad"));
        assertEquals("india vs australia score when:2d", news("india vs australia score", "Hyderabad"));
        assertEquals("prices of the town", "gold rate today hyderabad when:2d", news("gold rate today", "Hyderabad"));
        assertEquals("gold rate in chennai when:2d", news("gold rate in chennai", "Hyderabad"));
        assertEquals("gold rate today when:2d", news("gold rate today", ""));
        assertEquals("the iphone has one price", "iphone 17 price when:2d", news("how much is the iphone 17", "Hyderabad"));
    }

    @Test public void wikipediaGetsTheWordsThatMatter() {
        assertEquals("population of india", LookUp.wikiWords("population of india"));
        assertEquals("chief minister telangana", LookUp.wikiWords("chief minister of telangana now"));
        assertEquals("won ipl 2026", LookUp.wikiWords("won the ipl 2026"));
        assertEquals("only such words: they stay", "now", LookUp.wikiWords("now"));
        String url = LookUp.wikiUrl("a&b c");
        assertTrue(url, url.startsWith("https://en.wikipedia.org/w/api.php?") && url.contains("srsearch=a%26b+c") && !url.contains(" "));
    }

    @Test public void wikipediaIsLeftOutWhenItCantKnow() {
        for (String t : new String[]{"won the match", "best phone under 20000", "write a poem about rain", "how to make tea", "should i buy gold", "my wife"}) assertTrue(t, LookUp.noPage(t));
        for (String t : new String[]{"chief minister of telangana", "india vs australia score", "won ipl 2026", "population of india", "virat kohli", "nearest star"}) assertFalse(t, LookUp.noPage(t));
    }

    // ---------- the news ----------

    private static String item(String title, String utc) { return "<item><title>" + title + "</title><link>https://news.google.com/rss/articles/x</link><pubDate>" + utc + "</pubDate><description>&lt;a&gt;</description></item>"; }

    private static final long AT = Instant.parse("2026-12-28T03:00:00Z").toEpochMilli();
    private static final String MATCH = "<rss><channel><title>\"india cricket\" - Google News</title>"
            + item("India win the third T20 by 6 wickets &amp; take the series - Arab News", "Sun, 27 Dec 2026 17:50:00 GMT")
            + item("India win the third T20 by 6 wickets &amp; take the series - Arab News", "Sun, 27 Dec 2026 17:55:00 GMT")
            + item("Free live streams: India vs Sri Lanka - Some Site", "Sun, 27 Dec 2026 12:00:00 GMT")
            + item("Why India dropped their captain - ESPNcricinfo", "Mon, 2 Nov 2026 06:00:00 GMT")
            + item("Zimbabwe - Site", "Sun, 27 Dec 2026 12:00:00 GMT")
            + item("Sri Lanka need 180 runs in the third T20 - The Hindu", "Sun, 27 Dec 2026 15:10:00 GMT") + "</channel></rss>";

    @Test public void headlinesComeNewestFirstWithTheirTimeAndPaper() {
        List<String> l = LookUp.headlines(MATCH, "who won the match yesterday", AT, 8);
        assertEquals(Arrays.asList("27 Dec 2026, 11:20 PM: India win the third T20 by 6 wickets & take the series (Arab News)", "27 Dec 2026, 8:40 PM: Sri Lanka need 180 runs in the third T20 (The Hindu)",
                "2 Nov 2026, 11:30 AM: Why India dropped their captain (ESPNcricinfo)"), upper(l));
        assertEquals("the best two", 2, LookUp.headlines(MATCH, "who won the match yesterday", AT, 2).size());
        assertTrue(LookUp.headlines(null, "x", AT, 8).isEmpty());
        assertTrue(LookUp.headlines("<html>Sorry</html>", "x", AT, 8).isEmpty());
    }

    /** Some Java versions write "pm", others "PM". */
    private static List<String> upper(List<String> l) {
        java.util.ArrayList<String> out = new java.util.ArrayList<>();
        for (String s : l) out.add(s.replaceFirst("(\\d:\\d\\d) ?am:", "$1 AM:").replaceFirst("(\\d:\\d\\d) ?pm:", "$1 PM:"));
        return out;
    }

    @Test public void aPriceQuestionPrefersHeadlinesWithANumber() {
        String gold = "<rss>" + item("Gold rate today in Hyderabad, December 27: Check 22K and 24K gold prices - Hyderabad Mail", "Sun, 27 Dec 2026 09:33:00 GMT")
                + item("Gold rate in Hyderabad today: 24K gold remains above ₹1.29 lakh per 10 grams - Livemint", "Sun, 27 Dec 2026 06:42:00 GMT") + "</rss>";
        assertTrue(LookUp.headlines(gold, "gold rate today hyderabad", AT, 1).get(0).contains("₹1.29 lakh"));
    }

    @Test public void theNewsIsSaidInWords() {
        assertEquals("Boss, from the news: India win the third T20, says Arab News. Schools reopen in January.",
                LookUp.fromNews(Arrays.asList("27 Dec 2026, 11:20 PM: India win the third T20 (Arab News)", "Schools reopen in January…")));
        assertEquals("", LookUp.fromNews(Collections.emptyList()));
    }

    // ---------- Wikipedia ----------

    private static final String CM = "{\"query\":{\"pages\":[{\"title\":\"Telangana Council of Ministers\",\"index\":2,\"extract\":\"The council is the executive wing of the Government of Telangana. It has eighteen members.\",\"description\":\"Executive\"},"
            + "{\"title\":\"Chief Minister of Telangana\",\"index\":1,\"extract\":\"The chief minister of Telangana is the head of government of the state. Clouds are white. The incumbent since 7 December 2023 is A. Revanth Reddy of the Congress. Birds sing.\",\"description\":\"Head of government\"}],"
            + "\"search\":[{\"title\":\"Chief Minister of Telangana\",\"snippet\":\"<span class=\\\"searchmatch\\\">Chief</span> <span>Minister</span> of Telangana is the head\"},"
            + "{\"title\":\"Revanth Reddy\",\"snippet\":\"politician serving as the 2nd and current <span class=\\\"searchmatch\\\">chief minister</span> of Telangana since 2023\"},{\"title\":\"Charminar\",\"snippet\":\"a monument in Hyderabad\"}]}}";

    @Test public void theLinesThatAnswerAreKept() {
        List<String> p = LookUp.pages(CM, "who is the chief minister of telangana now");
        assertEquals(Arrays.asList("Chief Minister of Telangana (Head of government): The chief minister of Telangana is the head of government of the state. The incumbent since 7 December 2023 is A. Revanth Reddy of the Congress.",
                "Telangana Council of Ministers (Executive): The council is the executive wing of the Government of Telangana.",
                "Revanth Reddy: …politician serving as the 2nd and current chief minister of Telangana since 2023…"), p);
        assertTrue(LookUp.pages(null, "x").isEmpty());
        assertTrue(LookUp.pages("{\"batchcomplete\":true}", "x").isEmpty());
        assertTrue(LookUp.pages("<html>Too many requests</html>", "x").isEmpty());
    }

    @Test public void aPageAboutSomethingElseIsNotRead() {
        assertEquals("Boss, from Wikipedia: Abdul Kalam was an Indian scientist, born in 1931.", LookUp.fromPage("A. P. J. Abdul Kalam (president of India): Abdul Kalam was an Indian scientist, born in 1931.", "abdul kalam born"));
        assertEquals("", LookUp.fromPage("Kalaam (album): Kalaam is a studio album by a singer from Lahore.", "abdul kalam wife name"));
        assertEquals("only a piece of a line", "", LookUp.fromPage("Rain: …and rain fell…", "rain"));
    }

    @Test public void aLongPageIsCutAtSentences() {
        StringBuilder b = new StringBuilder("The river Krishna rises in Maharashtra.");
        for (int i = 0; i < 40; i++) b.append(" A line about something else number ").append(i).append('.');
        b.append(" The Krishna is 1,400 kilometres long.");
        assertEquals("The river Krishna rises in Maharashtra. The Krishna is 1,400 kilometres long.", LookUp.best(b.toString(), LookUp.matters("how long is the krishna river"), 300));
        assertEquals("", LookUp.best("", LookUp.matters("krishna"), 300));
        assertEquals("a name with initials is one sentence", "C. Joseph Vijay is an actor.", LookUp.best("C. Joseph Vijay is an actor. He lives in Chennai.", LookUp.matters("vijay"), 300));
    }

    @Test public void bothTogetherForTheAi() {
        assertEquals("Headlines, newest first:\n- a\n- b\nWikipedia:\n- c", LookUp.lines(Arrays.asList("a", "b"), Collections.singletonList("c")));
        assertEquals("", LookUp.lines(Collections.emptyList(), Collections.emptyList()));
        assertEquals("Tom & \"Jerry\" 5 < 6", LookUp.plain("<b>Tom</b> &amp; &quot;Jerry&quot;  5 &lt; 6"));
        assertFalse("nothing about the owner or the app's name goes to Wikipedia", LookUp.AGENT.toLowerCase().contains("jarvis") || LookUp.AGENT.contains("@"));
    }
}
