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
        for (String t : new String[]{"what's happening in the world", "latest news", "today's headlines", "any news today", "what is the news today"}) assertEquals(t, "", news(t, "Hyderabad"));
        for (String t : new String[]{"who won the match yesterday", "did india win yesterday", "did we win yesterday", "how many runs did kohli score yesterday", "who took the most wickets last night"}) assertEquals("a match without a name is India's cricket: " + t, "india cricket when:3d", news(t, "Hyderabad"));
        assertEquals("india cricket when:2d", news("what's the score", "Hyderabad"));
        assertEquals("one to come needs its own words", "india cricket next match", news("when is the next match", "Hyderabad"));
        assertEquals("won the football match when:3d", news("who won the football match last night", "Hyderabad"));
        assertEquals("india win the world cup", news("did india win the world cup", "Hyderabad"));
        assertEquals("isro when:60d", news("latest news about isro", "Hyderabad"));
        assertEquals("hyderabad when:2d", news("what happened in hyderabad today", "Hyderabad"));
        assertEquals("petrol price hyderabad when:2d", news("petrol price going up this week", "Hyderabad"));
        assertEquals("the AI's words with their day", "india vs sri lanka 3rd t20 result when:3d", LookUp.newsWords("who won the match yesterday", LookUp.words("India vs Sri Lanka 3rd T20 27 December 2026 result", NOW), "Hyderabad"));
        assertEquals("india vs australia score when:2d", news("india vs australia score", "Hyderabad"));
        assertEquals("prices of the town", "gold rate today hyderabad when:2d", news("gold rate today", "Hyderabad"));
        assertEquals("gold rate in chennai when:2d", news("gold rate in chennai", "Hyderabad"));
        assertEquals("gold rate today when:2d", news("gold rate today", ""));
        assertEquals("the iphone has one price, and it is no news of today", "iphone 17 price when:90d", news("how much is the iphone 17", "Hyderabad"));
    }

    @Test public void aSearchThatBroughtNothingIsMadeWider() {
        String[][] all = {{"won ipl 2026", "ipl 2026"}, {"india vs australia score when:2d", "india vs australia when:7d"}, {"gold rate today hyderabad when:2d", "gold rate hyderabad when:7d"}, {"won the nobel peace prize 2026", "nobel peace prize 2026"},
                {"pushpa 3 release date", "pushpa 3"}, {"isro when:60d", "isro when:90d"}, {"died when:2d", "died when:2d"}, {"ratan tata", "ratan tata"}};
        for (String[] a : all) assertEquals(a[0], a[1], LookUp.wider(a[0]));
    }

    /** Gold costs more in one town than in another: the owner's own comes before the others. */
    @Test public void theOwnersTownComesFirst() {
        String xml = "<rss><channel>" + item("Gold Rate Today in Kolkata, 28 Dec 2026: 22K ₹11,665, 24K ₹12,726 - Paper", "Sun, 27 Dec 2026 14:21:00 GMT") + item("Gold Rate Today in Hyderabad, 28 Dec 2026: 22K ₹11,650, 24K ₹12,710 - Paper", "Sun, 27 Dec 2026 11:00:00 GMT") + "</channel></rss>";
        String about = LookUp.about("gold rate today", "gold rate today", news("gold rate today", "Hyderabad"), "Hyderabad");
        assertTrue(LookUp.headlines(xml, about, AT, 1).get(0).contains("Hyderabad"));
        assertEquals("who won the match won the match", LookUp.about("who won the match", "won the match", "india cricket when:3d", "Hyderabad"));
        assertEquals("a b", LookUp.about("a", "b", null, null));
    }

    /** "Who is allu arjun" asks only Wikipedia. An error here would keep the question from the AI. */
    @Test public void withoutANewsSearchThereAreNoHeadlines() {
        assertTrue(LookUp.headlines(null, null, "who is allu arjun", System.currentTimeMillis() + 100, 8, null).isEmpty());
    }

    @Test public void taxesAndOutages() {
        assertEquals("the same in every town, and for months", "gst rate on gold", news("what is gst rate on gold", "Hyderabad"));
        assertEquals("gold rate hyderabad when:2d", news("what is the gold rate", "Hyderabad"));
        assertEquals("instagram down when:2d", news("is instagram down", "Hyderabad"));
        assertEquals("a medal is no price", "won gold for india in olympics", news("who won gold for india in olympics", "Hyderabad"));
        assertFalse("the cup isn't the last match", news("how many world cups has india won", "Hyderabad").startsWith("india cricket"));
    }

    @Test public void howMuch() {
        assertEquals("gold price", LookUp.words("how much is the gold", NOW));
        assertEquals("iphone 17 price", LookUp.words("how much does the iphone 17 cost", NOW));
        assertEquals("india spend on defence", LookUp.words("how much does india spend on defence", NOW));
        assertEquals("holiday tomorrow", LookUp.words("is there any holiday tomorrow", NOW));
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
        for (String t : new String[]{"gold rate today", "gold price", "petrol price in hyderabad", "price of gold", "rate of 10 grams of gold", "sensex today", "tomato price"}) assertTrue("another price every day: " + t, LookUp.noPage(t));
        for (String t : new String[]{"gold", "gst rate on gold", "gold price in 1990", "highest gold price ever", "price of iphone 17", "stock exchange"}) assertFalse(t, LookUp.noPage(t));
    }

    /** Google's news turns a search away when too many ask from one address. Its pages with the day's headlines still come. */
    @Test public void aRefusedSearchReadsTheDaysHeadlines() {
        String[][] all = {{"india cricket when:3d", "SPORTS"}, {"gold rate today hyderabad when:2d", "BUSINESS"}, {"pushpa 3 release date", "ENTERTAINMENT"}, {"iphone 18 price when:90d", "TECHNOLOGY"}, {"google share price when:2d", "BUSINESS"},
                {"instagram down when:2d", "TECHNOLOGY"}, {"tesla car price when:90d", "BUSINESS"}, {"prime minister of japan", "WORLD"}};
        for (String[] a : all) assertEquals(a[0], "https://news.google.com/rss/headlines/section/topic/" + a[1] + "?hl=en-IN&gl=IN&ceid=IN:en", LookUp.section(a[0]));
        assertEquals("the rest is in the top stories", Everyday.newsUrl(""), LookUp.section("chief minister of telangana"));
        String day = "<rss><channel><title>Sports - Latest - Google News</title>" + item("Arsenal beat Chelsea 2-0 - BBC", "Sun, 27 Dec 2026 19:00:00 GMT") + item("India win high-scoring third T20 to sweep series - Arab News", "Sun, 27 Dec 2026 17:50:00 GMT")
                + item("Cricket board names new selectors - The Hindu", "Sun, 27 Dec 2026 18:30:00 GMT") + "</channel></rss>";
        String mine = LookUp.only(day, "india cricket");
        assertFalse("another game", mine.contains("Arsenal"));
        assertEquals("[27 Dec 2026, 5:50 PM: India win high-scoring third T20 to sweep series (Arab News)]", utc(LookUp.headlines(mine, "who won the match yesterday", AT, 2, "won the match yesterday")));
        assertEquals("", LookUp.only("<html>Sorry</html>", "india cricket"));
        assertEquals("the top stories themselves have no stand-in", "", LookUp.instead(""));
    }

    @Test public void aHeadlineSaysItInOtherWords() {
        String[][] yes = {{"gold rate today hyderabad", "Gold prices today: check 22K and 24K"}, {"prime minister of japan", "Japan PM Takaichi visits Delhi"}, {"chief minister of telangana", "Telangana CM opens new metro line"}, {"india cricket", "India beat Sri Lanka by six wickets"},
                {"won the match yesterday", "India win high-scoring third T20"}, {"tcs share price", "TCS stock jumps three per cent"}, {"tomato price", "Tomatoes cost more after rain"}, {"ceo of google", "Google CEO Sundar Pichai on AI"}, {"pushpa 3 release date", "Pushpa 3 to release in August"}};
        for (String[] y : yes) assertTrue(y[0] + " / " + y[1], LookUp.isAbout(y[1], y[0]));
        String[][] no = {{"petrol price hyderabad", "Gold prices today in Hyderabad: 24K at ₹12,710"}, {"prime minister of japan", "PM Modi meets chief minister in Delhi"}, {"president of india", "India win the third T20"}, {"iphone 18 price", "Samsung cuts price of its new phone"},
                {"tcs share price", "Reliance shares: price target raised"}, {"won the election in bihar", "BJP won the election in Assam"}, {"captain of india", "India announce tour dates"}};
        for (String[] n : no) assertFalse(n[0] + " / " + n[1], LookUp.isAbout(n[1], n[0]));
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

    @Test public void amongAllCricketHeadlinesTheResultIsFound() {
        StringBuilder xml = new StringBuilder("<rss><channel>");
        for (int i = 0; i < 20; i++) xml.append(item("Selectors meet to talk about player number " + i + " - Paper " + i, "Sun, 27 Dec 2026 18:00:00 GMT"));
        xml.append(item("IND vs SL Dream11 prediction, who will win the third match - Some Site", "Sun, 27 Dec 2026 08:00:00 GMT")).append(item("Live Cricket Match Predictions &amp; Win Probability - Cricbuzz", "Sun, 27 Dec 2026 21:25:00 GMT"))
                .append(item("INDU19 vs PAKU19, Final, U19 Asia Cup 2026 - Commentary - Cricbuzz", "Sun, 27 Dec 2026 20:38:00 GMT")).append(item("India vs Sri Lanka: when and where to watch the match - Site", "Sun, 27 Dec 2026 09:00:00 GMT"))
                .append(item("India beat Sri Lanka by six wickets in the third T20 - The Hindu", "Sun, 27 Dec 2026 17:50:00 GMT")).append("</channel></rss>");
        List<String> h = LookUp.headlines(xml.toString(), "who won the match yesterday", AT, 3);
        assertTrue(h.toString(), h.toString().contains("India beat Sri Lanka by six wickets"));
        assertFalse("guesses and guides are no news: " + h, h.toString().matches(".*(?:Dream11|Predictions|Commentary|watch).*"));
        assertTrue("asked for, they are", LookUp.headlines(xml.toString(), "where can i watch the match", AT, 3).toString().contains("when and where to watch"));
        assertEquals("only what fits is said", "[27 Dec 2026, 5:50 PM: India beat Sri Lanka by six wickets in the third T20 (The Hindu)]", utc(LookUp.headlines(xml.toString(), "who won the match yesterday", AT, 2, "won the match yesterday")));
        assertTrue("nothing about something else", LookUp.headlines("<rss>" + item("Rain in the city - The Paper", "Sun, 27 Dec 2026 17:50:00 GMT") + "</rss>", "is the petrol price going up", AT, 2, "petrol price going up").isEmpty());
    }

    /** The headlines with their time as the test's machine writes it. */
    private static String utc(List<String> lines) { return lines.toString().replace("\u202f", " ").replaceAll("\\d{1,2} Dec 2026, \\d{1,2}:\\d{2} [APap][Mm]", "27 Dec 2026, 5:50 PM"); }

    @Test public void aPriceQuestionPrefersHeadlinesWithANumber() {
        String gold = "<rss>" + item("Gold rate today in Hyderabad, December 27: Check 22K and 24K gold prices - Hyderabad Mail", "Sun, 27 Dec 2026 09:33:00 GMT")
                + item("Gold rate in Hyderabad today: 24K gold remains above ₹1.29 lakh per 10 grams - Livemint", "Sun, 27 Dec 2026 06:42:00 GMT") + "</rss>";
        assertTrue(LookUp.headlines(gold, "gold rate today hyderabad", AT, 1).get(0).contains("₹1.29 lakh"));
    }

    @Test public void theNewsIsSaidInWords() {
        assertEquals("India win the third T20. Schools reopen in January.",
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
        assertEquals("Abdul Kalam was an Indian scientist, born in 1931.", LookUp.fromPage("A. P. J. Abdul Kalam (president of India): Abdul Kalam was an Indian scientist, born in 1931.", "abdul kalam born"));
        assertEquals("", LookUp.fromPage("Kalaam (album): Kalaam is a studio album by a singer from Lahore.", "abdul kalam wife name"));
        assertEquals("without its title, however long", "The palace is old.", LookUp.fromPage("Falaknuma Palace (A palace in Hyderabad, in the state of Telangana, that was built in the nineteenth century and is a hotel now): The palace is old.", "falaknuma palace"));
        assertEquals("not about hotels", "", LookUp.fromPage("Goa (state of India): Goa is one of the few states with casinos.", "hotels in goa"));
        assertEquals("The Taj Mahal is a tomb in Agra (India).", LookUp.unspoken("The Taj Mahal ( TAHJ mə-HAHL; Hindustani: [t̪ɑːd͡ʒ ˈmɛɦ(ɛ)l]; lit. 'Crown of the Palace') is a tomb in Agra (India)."));
        String many = "First one is here. " + String.join(" ", Collections.nCopies(12, "Another long sentence about rain follows."));
        assertTrue(LookUp.fromPage("Rain: " + many, "rain").length() <= 330);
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

    /** With no AI to read them first, a headline is said only when it answers by itself. */
    @Test public void headlinesThatAnswer() {
        List<String> match = Arrays.asList("1 Jan 2027, 9:00 AM: Indian men's cricket team full schedule for 2027 (Mint)", "31 Dec 2026, 9:00 PM: India beat Japan by 9 wickets (The Hindu)");
        assertEquals(match.subList(1, 2), LookUp.answering(match, "who won the match yesterday", 2));
        List<String> petrol = Arrays.asList("Hyderabad to phase out petrol buses by 2028; 3,250 e-buses planned (Mint)", "Petrol price today: Rs 107.41 a litre in Hyderabad (Mint)");
        assertEquals(petrol.subList(1, 2), LookUp.answering(petrol, "petrol price today", 1));
        assertEquals(petrol, LookUp.answering(petrol, "latest news about petrol", 2));
        List<String> sensex = Collections.singletonList("Sensex turns flat, Nifty above 25,250 (Mint)");
        assertEquals(sensex, LookUp.answering(sensex, "sensex today", 1));
    }

    /** Headlines of 1 January 2027 that were said as the answer, and weren't. */
    @Test public void headlinesThatOnlyLookLikeAnAnswer() {
        for (String h : new String[]{"Can India win another ICC trophy in 2027? List of ICC competitions and chances of Men in Blue winning silverware this year (Mint)", "Poor fielding, timid batting: Areas India needs to fine tune ahead of Champions Trophy | Cricket (Mint)", "India look to win the series in Hyderabad (Mint)"})
            assertTrue(h, LookUp.answering(Collections.singletonList(h), "who won the match", 1).isEmpty());
        assertTrue(LookUp.answering(Collections.singletonList("Gold, Silver Rate Today, Dec 31: Precious Metal at Rs 1.24/10g; Check City-wise Prices (APAC Media)"), "gold rate today", 1).isEmpty());
        for (String h : new String[]{"Gold rate today: 24 carat at ₹1,41,230 per 10 grams (Mint)", "Gold at Rs 1.24 lakh per 10 grams (Mint)"}) assertEquals(1, LookUp.answering(Collections.singletonList(h), "gold rate today", 1).size());
    }

    /** More of them, as the virtual phone heard them on 1 January 2027. */
    @Test public void aHeadlineAboutSomethingElseIsNoAnswer() {
        String[][] none = {{"who is the ceo of microsoft", "Microsoft AI CEO Mustafa Suleyman Shares 15 Predictions For AI In 2027 (NDTV)"}, {"who is the governor of kerala", "Lt. Governor Dr. Dinesh Sharma Meets Governor of Keralam (Andaman Chronicle)"},
                {"pushpa 3 release date", "Pushpa 2 to release in Japan on 16 January (ETV Bharat)"}, {"when is the next ipl", "The IPL is looking elsewhere for its next captains (Hindustan Times)"},
                {"who won the match yesterday", "Ajit Agarkar hails Indian womens cricket team's historic Lords Test win (Mint)"}, {"who won the match yesterday", "1 Jan 2020, 8:17 AM: India beat Sri Lanka by 7 wickets (Mint)"},
                {"silver rate today", "Gold, Silver Rate Today, Dec 31: Precious Metal at Rs 1.24/10g (APAC Media)"}, {"gold rate today", "MCX Gold prices rise Rs 1,200/10 grams; silver soars Rs 5,000/kg in 2 days (The Economic Times)"}};
        for (String[] x : none) assertTrue(x[0] + ": " + x[1], LookUp.answering(Collections.singletonList(x[1]), x[0], 2).isEmpty());
        String[][] good = {{"who won the 2026 fifa world cup", "Spain Wins 2026 FIFA World Cup, Defeats Argentina 1–0 in Extra Time (The Sentinel)"}, {"when is the next ipl", "IPL 2027 to start on 20 March (NDTV)"}, {"latest news about isro", "ISRO plans 14 launches in 2027 (News On AIR)"},
                {"who won the match yesterday", "India beat Australia by 5 wickets in the third T20 (The Hindu)"}, {"what is happening in iran", "Iran holds talks in Geneva (BBC)"}, {"upi outage today", "ICICI Bank restores internet banking after outage (Tech Observer)"}};
        for (String[] x : good) assertEquals(x[0], 1, LookUp.answering(Collections.singletonList(x[1]), x[0], 2).size());
    }

    @Test public void whoHoldsAnOfficeNow() {
        String page = "Governor of Kerala (head of state): The governor of Kerala is the constitutional head of the state. The incumbent governor is Test Person.";
        assertEquals("The incumbent governor is Test Person.", LookUp.fromPage(page, "governor of kerala"));
        assertEquals("no name, no answer", "", LookUp.fromPage("Governor of Kerala: The governor of Kerala is the constitutional head of the state.", "governor of kerala"));
    }
}
