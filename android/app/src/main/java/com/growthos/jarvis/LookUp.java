package com.growthos.jarvis;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Future;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Today's facts for a question, with no key: Google News headlines with their times, and the lines of Wikipedia that
 * answer it. They go to the AI together with the question ({@link AskAi}), so every AI service knows yesterday's match,
 * today's prices and who holds an office now; most of them learned what they know long ago and can't search the web.
 * Only the search words are sent. What to ask for, and which lines to keep, is plain Java (LookUpTest).
 */
final class LookUp {
    private LookUp() { }

    /** Jarvis's honest name for Wikipedia, which turns away programs that call themselves a browser. Nothing about the owner. */
    static final String AGENT = "VoiceAssistantApp/1.0 (Android)";
    private static final String BROWSER = "Mozilla/5.0 (Android) KALKI"; // for Google News
    /** The answer waits for the two sites, asked side by side, no longer than this. */
    static final long WAIT_MS = 3500;
    /** Today's prices and scores are in the headlines: with those there, Wikipedia isn't waited for longer than this. */
    private static final long SOON_MS = 900;
    /** With no AI they are the answer, so slow internet gets a little more time. */
    private static final long SPOKEN_MS = 5000;
    /** A page that trickles in is given up after this: each small piece resets the connection's own time limit. */
    private static final long GET_MS = 6000;
    private static final int MAX_BYTES = 200 * 1024, HEADLINES = 8;

    // ---------- what to search for (plain Java) ----------

    /** Asks for something that changes from day to day: the news knows it. */
    private static final Pattern NEWS = Pattern.compile("\\b(?:news|headlines?|today'?s?|tonight|yesterday'?s?|tomorrow|now|currently|current|latest|recent(?:ly)?|live|this (?:week|month|weekend)|last (?:night|week|month|match|game)"
            + "|happen(?:ed|ing|s)?|going on|scores?|won|win|wins|winner|winning|lost|beat|match|matches|ipl|t20|odi|cricket|football|world cup|olympics?|elections?|results?|prices?|rates?|costs?|how much|share|shares|stocks?|sensex|nifty"
            + "|petrol|diesel|gold|silver|bitcoin|releas\\w+|launch\\w*|coming out|box office|trending|viral|alive|died|dead|killed|arrested|resign\\w*|upcoming|next"
            + "|president|prime minister|pm|cm|chief minister|minister|governor|mayor|pope|king|queen|ceo|chairman|captain|coach|head of|new|strike|storm|cyclone|earthquake|floods?|war|last date|due date|deadline|exam date|schedule|vacanc(?:y|ies)|recruitment|cut ?off|market|holidays?|bandh|outage|down$|customer care|helpline|toll free)\\b");
    private static final Pattern VERY_FRESH = Pattern.compile("\\b(?:today'?s?|tonight|now|currently|live|scores?|sensex|nifty|petrol|diesel|cng|lpg|crude|gold|silver|stocks?|shares?|bitcoin|dollar|rupee|onions?|tomato(?:es)?|vegetables?|happening|going on|winning|outage|down$)\\b");
    private static final Pattern PRICE = Pattern.compile("\\b(?:prices?|rates?|costs?|how much|scores?|sensex|nifty|shares?|stocks?|petrol|diesel|gold|silver|worth|salary|by how many)\\b");
    /** "Who won gold for India": a medal, not the metal's price. */
    private static final Pattern MEDAL = Pattern.compile("\\b(?:won|win|wins|winning|got|get) (?:(?:a|the|first|second|his|her|olympic) )*(?:gold|silver)\\b|\\b(?:gold|silver) (?:medal(?:s|lists?|ists?)?|winners?)\\b");
    /** Prices that differ from town to town. */
    private static final Pattern LOCAL = Pattern.compile("\\b(?:petrol|diesel|gold|silver|cng|lpg|gas cylinder)\\b");
    private static final Pattern TAX = Pattern.compile("\\b(?:gst|tax(?:es)?|import duty|customs duty|loan|interest)\\b");
    private static final Pattern ALL_NEWS = Pattern.compile("(?:.*\\b(?:happening|going on|happened)\\b(?: (?:in|around) (?:the |this )?(?:world|india|country|news))?(?: (?:today|now|right now|yesterday|this week|these days))*|.*\\b(?:latest|today'?s|top|any) (?:news|headlines)(?: today| now| please)?|(?:what(?:'s| is| are) )?(?:the )?(?:news|headlines)(?: today| now)?|what(?:'s| is) new (?:today|in (?:the world|india)))");
    private static final Pattern MATCH = Pattern.compile("\\b(?:match|game|score|(?:most|many|highest) (?:runs|wickets|sixes))\\b");
    /** "Did India win", "did we lose yesterday": cricket, when no other game is named. */
    private static final Pattern WE_PLAYED = Pattern.compile("^(?!.*\\b(?:vs|versus|between|against|football|kabaddi|tennis|hockey|badminton|chess|cups?|troph(?:y|ies)|titles?|medals?|gold|silver|olympics?|games|war|series|independence)\\b).*\\b(?:india|our team|(?:did|have) we) (?:win|won|lose|lost)\\b");
    private static final Pattern NAMED_MATCH = Pattern.compile("\\b(?:vs|versus|v|between|against|football|soccer|kabaddi|tennis|hockey|badminton|chess|basketball|ipl|wpl|world cup|asia cup|league|cup|final|super bowl|formula|f1|india|australia|england|pakistan|new zealand|south africa|sri lanka|bangladesh|west indies|test|exam|box office|cibil|credit|iq)\\b");

    /** Words that only make a news search narrower: the time is asked for with "when:". */
    private static final Pattern IDLE = Pattern.compile("\\b(?:currently|right now|now|at the moment|exactly|please|latest|yesterday'?s?|last night'?s?|tonight'?s?|this (?:week|weekend|month)|(?:go|goes|going) (?:up|down)|rising|falling)\\b");
    /** "News about isro", "happened in hyderabad today": the name is what to search for. */
    private static final Pattern ABOUT = Pattern.compile("^(?:the )?(?:news|headlines?|updates?|happen(?:ed|ing|s)?|going on)(?: (?:about|on|of|from|in|for|to|at|with))?\\s+| (?:news|headlines?|today)$");
    private static final String MONTH = "(?:jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)";
    private static final Pattern DAY = Pattern.compile("\\b(?:\\d{1,2}(?:st|nd|rd|th)? " + MONTH + "|" + MONTH + " \\d{1,2})(?: 20\\d\\d)?\\b");
    /** A match that is still to come. */
    private static final Pattern TO_COME = Pattern.compile("\\b(?:next|upcoming|tomorrow|schedule|when|where|start|starts|begin|begins)\\b");

    /** True when the news can help with this question. */
    static boolean inTheNews(String question) { return NEWS.matcher(topic(question)).find(); }

    private static String lower(String s) { return s == null ? "" : s.toLowerCase(Locale.ROOT); }

    /** What it is about, for the rules here: gold as a medal is no price. */
    private static String topic(String s) { return MEDAL.matcher(lower(s)).replaceAll("won medal"); }

    private static final Pattern FRAME = Pattern.compile("^(?:(?:please|jarvis|hey|ok|okay|so|and|but|can you|could you|will you|would you|do you know|you know|i want to know|i need to know|tell me|tell us|let me know|find out"
            + "|explain|describe|give me|show me|check|search(?: for)?|look up|about|information|info|details|something|more|a little|exactly)\\s+)+");
    private static final Pattern START = Pattern.compile("^(?:who|whom|whose|what|which|when|where|why|how)(?:'s|s|'re)?\\s+(?:(?:is|are|was|were|will|does|do|did|has|have|had|can|should|would)\\s+)?(?:(?:the|a|an)\\s+)?|^(?:is|are|was|were|will|does|do|did|has|have|the)\\s+(?:there\\s+)?(?:(?:any|an?)\\s+)?");
    private static final String[][] BETTER = {
            {"^how (?:old|tall|high|long|big|deep|heavy|wide|far|rich) (?:is|are|was|were)\\s+(?:the\\s+)?(.+?)(?: from (?:the )?(?:earth|here))?$", "$1"},
            {"^how many people (?:live|are|are there|are living) in\\s+(.+)$", "population of $1"},
            {"^how much (?:is|are)\\s+(?:the\\s+|an?\\s+)?(.+?)$|^how much (?:does|do)\\s+(?:the\\s+|an?\\s+)?(.+?) (?:costs?|sell for)$", "$1$2 price"}, {"^how much (?:does|do)\\s+", ""},
            {"^when (?:was|were|did)\\s+(.+?)\\s+(?:born|die|died)$", "$1"},
            {"^when (?:is|will|does)\\s+(?:the\\s+)?(.+?)\\s+(?:be\\s+)?(?:releas\\w+|com\\w+ out|launch\\w*|come out)$", "$1 release date"},
            {"^(?:is|are)\\s+(.+?)\\s+(?:still\\s+)?(?:alive|dead|married|single)$", "$1"},
            {"\\bcm\\b", "chief minister"}, {"\\bpm\\b", "prime minister"}, {"\\bwho all\\b", "who"}};

    /** The question without its frame ("can you tell me who is the ..."), "this year" as a number. now = the phone's date. */
    static String words(String question, Calendar now) {
        String t = lower(question).replaceAll("[?!,\"]+|\\.(?=\\s|$)", " ").replaceAll("\\s+", " ").trim();
        int y = now.get(Calendar.YEAR);
        t = t.replaceAll("\\b(?:this|current) (?:year|season)(?:'s)?\\b", String.valueOf(y)).replaceAll("\\b(?:last|previous) (?:year|season)(?:'s)?\\b", String.valueOf(y - 1)).replaceAll("\\bnext (?:year|season)(?:'s)?\\b", String.valueOf(y + 1));
        t = FRAME.matcher(t).replaceFirst("");
        for (String[] b : BETTER) t = t.replaceFirst(b[0], b[1]);
        String cut = START.matcher(t).replaceFirst("").trim();
        return cut.isEmpty() ? t : cut;
    }

    /** The news search: null = this isn't one for the news, "" = the top stories. */
    static String newsWords(String question, String words, String city) {
        String q = topic(question);
        if (!inTheNews(q) && !inTheNews(words)) return null;
        if (ALL_NEWS.matcher(q.replaceAll("[?!.,]+", "").trim()).matches()) return "";
        String w = IDLE.matcher(words).replaceAll(" ").replaceAll("\\s+", " ").trim(), all = q + " " + topic(words), name = PRICE.matcher(all).find() ? w : ABOUT.matcher(w).replaceAll("").trim();
        if (!name.isEmpty()) w = name;
        // "Who won the match": India's cricket. All its headlines are asked for, and the ones that say who won are picked out here.
        boolean match = MATCH.matcher(all).find() && !NAMED_MATCH.matcher(all).find() || WE_PLAYED.matcher(all).find(), over = match && !TO_COME.matcher(q).find();
        if (match) w = over ? "india cricket" : "india cricket " + w;
        boolean tax = TAX.matcher(all).find(); // "gst rate on gold" is the same everywhere, and for months
        if (!tax && LOCAL.matcher(all).find() && city != null && !city.isEmpty() && !w.matches(".*\\b(?:in|at)\\s+[a-z].*") && !w.contains(lower(city))) w += " " + lower(city);
        String when = tax ? "" : q.contains("yesterday") || q.contains("last night") ? " when:3d" : VERY_FRESH.matcher(all).find() ? " when:2d"
                : q.matches(".*\\bthis (?:week|weekend)\\b.*") ? " when:8d" : over ? " when:3d" : PRICE.matcher(all).find() ? " when:90d" : q.matches(".*\\b(?:latest|recent|recently|new|this month)\\b.*") ? " when:60d" : "";
        if (!when.isEmpty()) w = DAY.matcher(w).replaceAll(" ").replaceAll("\\s+", " ").trim();
        return (w.isEmpty() ? words : w) + when;
    }

    private static final Pattern WHEN = Pattern.compile(" when:(\\d+)d$"), WHAT_HAPPENED = Pattern.compile("\\b(?:won|win|wins|winner|winning|lost|beat|releas\\w+|launch\\w*|happen\\w*|died|dead|alive|results?|scores?|says?|said|new|today'?s?|current|date|the|an?|in|of|at|on|for|to|by|with|and|between|is|are|was|were|has|have|had|did|does|do)\\b");

    /** A search that brings more, for when this one brought next to nothing: its names only, over a longer time. The same one when there is nothing to leave out. */
    static String wider(String search) {
        Matcher m = WHEN.matcher(search);
        int days = m.find() ? Integer.parseInt(m.group(1)) : 0;
        String[] w = WHAT_HAPPENED.matcher(m.replaceFirst("")).replaceAll(" ").trim().split("\\s+");
        String names = String.join(" ", java.util.Arrays.copyOf(w, Math.min(w.length, 4)));
        return names.isEmpty() ? search : names + (days == 0 ? "" : " when:" + (days < 8 ? 7 : 90) + "d");
    }

    /** Wikipedia's search words: without the words that only say "now", and without small words in a long search (it wants every word on the page). */
    static String wikiWords(String words) {
        String w = words.replaceAll("\\b(?:today'?s?|tonight|yesterday'?s?|currently|current|right now|now|latest|live|at the moment|exactly|please|online)\\b", " ").replaceAll("\\s+", " ").trim();
        if (w.split(" ").length > 3) w = w.replaceAll("\\b(?:the|a|an|of|in|on|at|to|for|is|are|was|were|did|does|do|by|from|with|and|it|be|has|have)\\b", " ").replaceAll("\\s+", " ").trim();
        return w.isEmpty() ? words : w;
    }

    // ---------- asking the two sites ----------

    private static final long KEEP_MS = 3 * 60_000L;
    /** The last few pages, by address: the same question again, or {@link #spoken} after an AI at its limit, doesn't ask for them again. */
    private static final Map<String, Object[]> kept = new LinkedHashMap<String, Object[]>() {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Object[]> e) { return size() > 6; }
    };

    /** {@link #get}, or the same page from a moment ago. */
    private static String page(String url, String agent) throws IOException {
        long now = System.currentTimeMillis();
        synchronized (kept) {
            Object[] was = kept.get(url);
            if (was != null && now - (Long) was[0] < KEEP_MS) return (String) was[1];
        }
        String page = get(url, agent);
        synchronized (kept) { kept.put(url, new Object[]{now, page}); }
        return page;
    }

    private static Future<String> askWikipedia(String words) { return Speed.AI.submit(() -> page(wikiUrl(words), AGENT)); }

    /** Google's news just turned a search away: it isn't asked for another one while this question is answered. */
    private static final long REST_NANOS = 15_000_000_000L;
    private static volatile Long refusedAt;

    /** The news for these words; "" = its search was turned away, and the day's headlines have nothing about it. */
    private static Future<String> askNews(String search) {
        return Speed.AI.submit(() -> {
            long start = System.nanoTime();
            Long refused = refusedAt;
            if (refused != null && start - refused < REST_NANOS && !search.isEmpty()) return instead(search);
            try { return page(Everyday.newsUrl(search), BROWSER); }
            catch (IOException e) {
                ErrorLog.ignored("LookUp.askNews", e);
                if (Weather.offline(e) || System.nanoTime() - start > 1_500_000_000L) throw e; // the internet itself is away or slow
                refusedAt = start;
                return instead(search);
            }
        });
    }

    // ---------- when the news search is turned away ----------

    /** Google's news pages for one kind of news, and the words that belong there; the rest is looked for in the top stories. */
    private static final String[][] SECTIONS = {
            {"SPORTS", "cricket|match(?:es)?|t20s?|odis?|ipl|wpl|world cup|asia cup|trophy|football|fifa|hockey|kabaddi|tennis|badminton|chess|olympics?|medals?|formula|f1|captain|coach|sports?"},
            {"ENTERTAINMENT", "movies?|films?|box office|ott|trailer|teaser|songs?|actor|actress|hero|heroine|serial|bigg boss|netflix|release date"},
            {"BUSINESS", "gold|silver|petrol|diesel|cng|lpg|crude|sensex|nifty|shares?|stocks?|market|rupee|dollar|bitcoin|crypto\\w*|gst|tax(?:es)?|loan|interest|repo|rbi|banks?|onions?|tomato(?:es)?|budget"},
            {"TECHNOLOGY", "iphones?|samsung|phones?|android|whatsapp|instagram|facebook|youtube|google|apple|chatgpt|ai|outage|down|jio|airtel"},
            {"BUSINESS", "prices?|rates?|ceo"},
            {"WORLD", "world|america|us|usa|trump|china|pakistan|bangladesh|nepal|japan|korea|russia|ukraine|israel|iran|gaza|uk|britain|france|germany|canada|australia|war|pope|king"}};

    /** The page with the day's headlines of the search's kind. Plain Java. */
    static String section(String search) {
        for (String[] s : SECTIONS) if (Pattern.compile("\\b(?:" + s[1] + ")\\b").matcher(lower(search)).find()) return "https://news.google.com/rss/headlines/section/topic/" + s[0] + "?hl=en-IN&gl=IN&ceid=IN:en";
        return Everyday.newsUrl("");
    }

    /** Of a page with all kinds of headlines, the ones about these words. Plain Java. */
    static String only(String xml, String words) {
        StringBuilder b = new StringBuilder();
        Matcher m = ITEM.matcher(xml);
        while (m.find()) if (isAbout(plain(m.group(1)), words)) b.append(m.group());
        return b.toString();
    }

    /**
     * Google's news turns searches away now and then ("too many requests", when many phones share an address), but hardly
     * ever its pages with the day's headlines: the ones about it, or "". Blocking.
     */
    static String instead(String search) {
        if (search.isEmpty()) return "";
        try { return only(page(section(search), BROWSER), WHEN.matcher(search).replaceFirst("")); }
        catch (IOException e) { ErrorLog.ignored("LookUp.instead", e); return ""; }
    }

    // ---------- the look-ups ----------

    /**
     * What the news and Wikipedia say about it, as lines for the AI, or "" when neither had anything in time. searchWords =
     * the AI's own search words, or null to take them from the question. Blocking; off the main thread.
     */
    static String find(String question, String searchWords, String city) {
        Calendar now = Calendar.getInstance();
        String words = searchWords != null ? words(searchWords, now) : words(question, now);
        String news = searchWords != null && !inTheNews(question + " " + searchWords) ? searchWords : newsWords(question, words, city), wiki = "".equals(news) || noPage(words) ? null : wikiWords(words);
        long at = System.currentTimeMillis();
        Future<String> n = news == null ? null : askNews(news), w = wiki == null ? null : askWikipedia(wiki);
        List<String> heads = headlines(n, news, about(question, words, news, city), at + WAIT_MS, HEADLINES, null);
        return lines(heads, pages(Speed.result(w, left(at + (heads.size() >= 3 && VERY_FRESH.matcher(topic(question + " " + words)).find() ? SOON_MS : WAIT_MS))), question + " " + words));
    }

    /** What the headlines should be about: also the owner's town, when it was searched for ("gold rate today"). Plain Java. */
    static String about(String question, String words, String news, String city) {
        return question + " " + words + (news != null && city != null && !city.isEmpty() && news.contains(lower(city)) ? " " + city : "");
    }

    private static long left(long until) { return Math.max(1, until - System.currentTimeMillis()); }

    /** The headlines of a search that is on its way, and of a {@link #wider} one when it brought next to nothing and there is time. */
    static List<String> headlines(Future<String> page, String search, String question, long until, int max, String must) {
        if (page == null) return new ArrayList<>(); // only Wikipedia was asked
        long now = System.currentTimeMillis();
        String xml = Speed.result(page, left(until));
        List<String> found = headlines(xml, question, now, max, must);
        String wide = xml == null || search.isEmpty() || found.size() >= Math.min(3, max) ? search : wider(search);
        if (wide.equals(search) || left(until) < 500) return found;
        String more = Speed.result(askNews(wide), left(until));
        return more == null ? found : headlines(xml + more, question, now, max, must);
    }

    /** The news itself is the answer ("who won yesterday"); who holds an office is on Wikipedia first. */
    private static final Pattern IN_HEADLINES = Pattern.compile("\\b(?:yesterday|last night|match|matches|won|win|winner|lost|beat|results?|news|headlines?|latest|happened|releas\\w+|launch\\w*|strike|storm|cyclone|earthquake|floods?|war|elections?)\\b");
    /** A poem, advice, or something about the owner: no page holds the answer. */
    private static final Pattern NO_PAGE = Pattern.compile("^(?:please |can you |could you )*(?:how (?:to|do i|do you|do we|can i|should i)|should|write|translate|suggest|recommend|make up|compose|give me|solve|summari[sz]e)\\b|\\b(?:poem|story|stories|jokes?|riddle|shayari|essay|caption|quotes?|wishes|tips|ideas?|advice|my|mine|i|you|your|we|our|best|better)\\b");

    private static final String TRADED = "(?:gold|silver|petrol|diesel|cng|lpg|crude|cylinder|onions?|tomato(?:es)?|vegetables?|dollar|euro|pound|rupee|bitcoin|shares?|stocks?|sensex|nifty)\\b";
    /** What it costs today: another price every day. */
    private static final Pattern DAYS_PRICE = Pattern.compile("^(?!.*\\b(?:\\d{4}|history|ever|why)\\b)(?:.*\\b" + TRADED + ".*\\b(?:prices?|rates?|costs?|today|now)\\b|.*\\b(?:prices?|rates?|costs?) (?:of|for) (?:.* )?" + TRADED + ")");

    /** Wikipedia has nothing for these words: see {@link #NO_PAGE} and {@link #DAYS_PRICE}, a long text, or a match without a name ("who won the match"). Plain Java. */
    static boolean noPage(String words) {
        return Questions.isText(words) || NO_PAGE.matcher(words).find() || DAYS_PRICE.matcher(words).find() || MATCH.matcher(words).find() && !NAMED_MATCH.matcher(words).find();
    }

    private static final Pattern ANY_SCORE = Pattern.compile("(?:what(?:'s|s| is) |tell me )?(?:the |today'?s )?(?:live |latest |india |india'?s )*(?:cricket |match )+(?:live )?scores?(?: today| now| right now| please)?");

    /** Without an AI: the newest headlines, or Wikipedia's best line, as words to say; "" when there is nothing that fits. Blocking. */
    static String spoken(String question, String city) {
        Calendar now = Calendar.getInstance();
        if (ANY_SCORE.matcher(lower(question).trim()).matches()) question = "who won the match"; // the headlines name the teams, not "cricket score"
        String words = words(question, now), q = topic(question), news = Questions.fresh(question) == Questions.NEEDED ? newsWords(question, words, city) : null;
        boolean first = news != null && (news.isEmpty() || VERY_FRESH.matcher(q).find() || PRICE.matcher(q).find() || IN_HEADLINES.matcher(q).find());
        boolean page = !"".equals(news) && !noPage(q) && !noPage(words);
        long at = System.currentTimeMillis();
        Future<String> n = news == null ? null : askNews(news), w = !page ? null : askWikipedia(wikiWords(words));
        boolean answered = false;
        down = false;
        for (int i = 0; i < 2; i++) {
            boolean papers = first == (i == 0);
            if (papers ? n == null : w == null) continue;
            String came = Speed.result(papers ? n : w, left(at + SPOKEN_MS));
            answered |= came != null && !came.isEmpty();
            String said = !papers ? fromPages(came, words)
                    : fromNews(answering(headlines(n, news, about(question, words, news, city), at + SPOKEN_MS, HEADLINES, news.isEmpty() ? null : words), q, PRICE.matcher(q).find() ? 1 : 2)); // nothing about something else
            if (!said.isEmpty()) return said;
        }
        down = !answered && (n != null || w != null);
        return "";
    }

    /** The last {@link #spoken} found nothing because no site answered, not because there is nothing. */
    static volatile boolean down;

    private static final Pattern ASKS_RESULT = Pattern.compile("\\b(?:won|win|wins|winner|lost|lose|beat)\\b"),
            RESULT = Pattern.compile("(?i)\\b(?:beats?|beaten|wins?|won|defeat(?:s|ed)?|thrash(?:es|ed)?|crush(?:es|ed)?|clinch(?:es|ed)?|seals?|sealed|edge[sd]?|lost|loses?|loss|drawn?|drew|tied|victory|lifts?|lifted|sweeps?|swept|by \\d+ (?:runs?|wickets?|goals?))\\b"),
            COSTS = Pattern.compile("(?i)(?:₹|\\brs\\.?|\\binr|\\$)\\s*\\d|\\d[\\d,.]*\\s*(?:rupees?|lakh|per cent|percent|%|points)|\\b\\d{2},?\\d{3}\\b|\\b\\d{2,3}\\.\\d{2}\\b");

    /** Before a match, or a question of its own: "Can India win another trophy in 2027?". */
    private static final Pattern NO_RESULT = Pattern.compile("(?i)\\?|^(?:can|could|will|should|how|why|what|when|where|who|if|is|are|do|does)\\b|\\b(?:ahead of|preview|chances?|aim(?:s|ing)? to|look(?:s|ing)? to|hopes?|hoping|eye(?:s|ing)?|hails?|praises?|congratulat\\w+|recalls?|memories|historic|year in review|takeaways|to win|must win|must-win|could win|can win|will win|set to|all you need|squads?|schedule)\\b");
    /** Gold at "Rs 1.24" is a price that was cut off, and "Rs 1,200" is how much it rose: ten thousands, or said in lakh. */
    private static final Pattern GOLD = Pattern.compile("\\b(?:gold|silver)\\b"), GOLD_COSTS = Pattern.compile("(?i)\\d{2},\\d{3}|\\b\\d{5,6}\\b|\\d\\s*lakh");

    /** One certain answer is wanted: a name, a day, a place. A headline with the same words is mostly about something else ("who is the ceo of microsoft": "Microsoft AI CEO shares …"). */
    private static final Pattern ONE_ANSWER = Pattern.compile("^(?:who(?:'s| is| was| are)|which|where|what(?:'s| is| was| are) (?!happening|going on|new\\b|the (?:latest|news|update|status)))\\b"), A_DAY = Pattern.compile("^when\\b|\\b(?:release|exam|last|due|launch) date\\b"),
            HAS_DAY = Pattern.compile("(?i)\\b(?:\\d{1,2}(?:st|nd|rd|th)?\\s+(?:of\\s+)?(?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*|(?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\\s+(?:\\d{1,2}|20\\d\\d))\\b"), DIGITS = Pattern.compile("\\d+"), LAST_ONE = Pattern.compile("\\b(?:match|matches|game)\\b");
    private static final Pattern DATED = Pattern.compile("^(\\d{1,2} \\w{3} \\d{4}), ");

    /** True when the headline is of the last three days, or has no date: "who won the match" is about the last one. */
    private static boolean fresh(String line) {
        Matcher d = DATED.matcher(line);
        if (!d.find()) return true;
        try { return !java.time.LocalDate.parse(d.group(1), java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)).isBefore(java.time.LocalDate.now().minusDays(3)); }
        catch (java.time.format.DateTimeParseException e) { return true; }
    }

    /** "Pushpa 3 release date": no headline about Pushpa 2. */
    private static boolean sameNumbers(String question, String title) {
        Matcher n = DIGITS.matcher(question);
        while (n.find()) if (!Pattern.matches(".*(?<!\\d)" + n.group() + "(?!\\d).*", title)) return false;
        return true;
    }

    /** Of these headlines the ones that answer by themselves: who won needs a result, a price needs a number. No AI reads them first. Plain Java. */
    static List<String> answering(List<String> heads, String question, int max) {
        List<String> out = new ArrayList<>();
        boolean result = ASKS_RESULT.matcher(question).find(), price = !result && DAYS_PRICE.matcher(question).find();
        boolean day = !result && !price && A_DAY.matcher(question).find();
        if (!result && !price && !day && ONE_ANSWER.matcher(question).find()) return out;
        for (String h : heads) {
            Matcher m = LINE.matcher(h);
            String title = m.matches() ? m.group(1) : h;
            if (day && (!HAS_DAY.matcher(title).find() || title.contains("?")) || (day || result) && !sameNumbers(question, title) || result && LAST_ONE.matcher(question).find() && !DIGITS.matcher(question).find() && !fresh(h)) continue;
            if (out.size() < max && (!result || RESULT.matcher(title).find() && !NO_RESULT.matcher(title).find()) && (!price || COSTS.matcher(title).find() && (!GOLD.matcher(question).find() || GOLD_COSTS.matcher(title).find()))) out.add(h);
        }
        return out;
    }

    /** "India win the third T20. Schools reopen in January.": only the news itself, not which paper has it. Plain Java. */
    static String fromNews(List<String> lines) {
        StringBuilder b = new StringBuilder();
        for (String l : lines) {
            Matcher m = LINE.matcher(l);
            if (m.matches()) b.append(b.length() == 0 ? "" : " ").append(m.group(1)).append(m.group(1).endsWith("?") || m.group(1).endsWith("!") ? "" : ".");
        }
        return b.toString();
    }

    private static final Pattern LINE = Pattern.compile("^(?:\\d{1,2} \\w{3} \\d{4}, \\d{1,2}:\\d{2} \\w\\w: )?(.+?)[.…]?(?: \\(([^()]+)\\))?$", Pattern.CASE_INSENSITIVE);

    /** The best page's lines about it; "" when it finds none. Blocking. */
    static String fromWikipedia(String words) throws IOException { return fromPages(get(wikiUrl(wikiWords(words)), AGENT), words); }

    private static String fromPages(String json, String words) {
        List<String> pages = pages(json, words);
        return pages.isEmpty() ? "" : fromPage(pages.get(0), words);
    }

    /** The best page as words to say, or "" when it is about something else than was asked. Plain Java. */
    static String fromPage(String page, String words) {
        String line = page.replaceFirst("^[^:]{1,200}?: ", ""); // without the page's title
        List<Pattern> want = matters(words);
        if (OFFICE.matcher(lower(words)).find()) line = holder(line); // "who is the governor of kerala": whoever it is now, not what a governor does
        boolean about = !line.isEmpty() && isAbout(page, words) && (want.size() > 2 || count(page, want) == want.size()); // "hotels in goa": not just Goa
        return line.startsWith("…") || !about ? "" : start(line);
    }

    /** The sentences that say who holds an office now; "" when none does. */
    private static String holder(String text) {
        StringBuilder b = new StringBuilder();
        for (String s : SENTENCE.split(text)) if (HOLDS.matcher(s).find()) b.append(b.length() == 0 ? "" : " ").append(s.trim());
        return b.toString();
    }

    private static final Pattern HOLDS = Pattern.compile("(?i)\\b(?:incumbent|current(?:ly)?|since (?:\\d|january|february|march|april|may|june|july|august|september|october|november|december)|assumed office|sworn in|as of)\\b");

    /** The first sentences, as many as one likes to listen to. */
    private static String start(String text) {
        StringBuilder b = new StringBuilder();
        for (String s : SENTENCE.split(text)) { if (b.length() > 0 && b.length() + s.length() > 320) break; b.append(b.length() == 0 ? "" : " ").append(s.trim()); }
        return b.toString();
    }

    private static int count(String text, List<Pattern> want) {
        int found = 0;
        for (Pattern w : want) if (w.matcher(text).find()) found++;
        return found;
    }

    private static final Pattern GOODS = Pattern.compile("\\b(?:gold|silver|petrol|diesel|cng|lpg|crude|onions?|tomato(?:es)?|dollar|euro|pound|bitcoin|sensex|nifty)\\b"),
            OFFICE = Pattern.compile("\\b(?:president|(?:prime |chief )?minister|governor|mayor|captain|coach|ceo|cm|pm)\\b");
    /** Words that many headlines share: they don't say whom or what one is about. */
    private static final Pattern COMMON = Pattern.compile("\\b(?:prices?|rates?|costs?|shares?|stocks?|won|win|wins|winners?|winning|lost|lose|beat|match(?:es)?|games?|scores?|results?|releas\\w+|dates?|latest|movies?|films?|phones?|elections?|last|next|first|new)\\b");

    /**
     * True when the text is about these words: it has at least half of the ones that matter, and what was asked for is
     * among them. The gold price is no answer to "petrol price", and India's president none to "president of France".
     */
    static boolean isAbout(String text, String words) {
        String w = lower(words), goods = all(GOODS, w);
        List<Pattern> want = matters(w);
        int found = count(text, want);
        if (found == 0 || found * 2 < want.size()) return false;
        return !goods.isEmpty() ? names(text, goods) : names(text, all(OFFICE, w)) && names(text, OFFICE.matcher(COMMON.matcher(w).replaceAll(" ")).replaceAll(" "));
    }

    /** True when the text has one of these words, or none of them matters. */
    private static boolean names(String text, String words) {
        List<Pattern> want = matters(words);
        return want.isEmpty() || count(text, want) > 0;
    }

    private static String all(Pattern p, String text) {
        StringBuilder b = new StringBuilder();
        Matcher m = p.matcher(text);
        while (m.find()) b.append(m.group()).append(' ');
        return b.toString();
    }

    /** One request for both: the introductions of the three best pages, and the lines where the next ones name the words. */
    static String wikiUrl(String words) {
        String q;
        try { q = URLEncoder.encode(words, "UTF-8"); } catch (java.io.UnsupportedEncodingException e) { q = ""; }
        return "https://en.wikipedia.org/w/api.php?action=query&format=json&formatversion=2&redirects=1&generator=search&gsrlimit=3&gsrsearch=" + q
                + "&prop=extracts%7Cdescription&exintro=1&explaintext=1&exlimit=3&list=search&srlimit=6&srprop=snippet&srsearch=" + q;
    }

    /** The page, or its start when it is long. Quick limits: the answer waits for it. */
    static String get(String url, String agent) throws IOException {
        long start = System.nanoTime();
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(3000); h.setReadTimeout(4000);
        h.setRequestProperty("User-Agent", agent);
        try {
            int code = h.getResponseCode();
            if (code == 404) throw new NetAnswer.NotThere();
            if (code < 200 || code >= 300) throw new IOException("HTTP " + code);
            try (InputStream in = h.getInputStream()) {
                ByteArrayOutputStream b = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                for (int n; b.size() < MAX_BYTES && (n = in.read(buf)) > 0; ) {
                    b.write(buf, 0, n);
                    if (System.nanoTime() - start > GET_MS * 1_000_000L) throw new java.net.SocketTimeoutException("still arriving");
                }
                return b.toString("UTF-8");
            }
        } finally { h.disconnect(); }
    }

    // ---------- which lines to keep (plain Java) ----------

    static String lines(List<String> news, List<String> wiki) {
        StringBuilder b = new StringBuilder();
        if (!news.isEmpty()) b.append("Headlines, newest first:\n- ").append(String.join("\n- ", news));
        if (!wiki.isEmpty()) b.append(b.length() > 0 ? "\n" : "").append("Wikipedia:\n- ").append(String.join("\n- ", wiki));
        return b.toString();
    }

    private static final Pattern ITEM = Pattern.compile("(?s)<item>.*?<title>(.*?)</title>(.*?)</item>"), DATE = Pattern.compile("<pubDate>(.*?)</pubDate>");
    private static final Pattern NUMBER = Pattern.compile("(?:₹|\\brs\\.?|\\binr|\\$)\\s*\\d|\\d[\\d,]*\\.\\d+|\\d,\\d{3}|\\d+/\\d+|\\b\\d+(?:-\\d+)?\\s*(?:lakh|crore|per cent|percent|%|points|runs?|wickets?|goals?)|\\b\\d+-\\d+\\b", Pattern.CASE_INSENSITIVE);
    /** Pages that are no news: a team's own page ("zimbabwe women"), offers of a stolen live stream, guesses before a match. */
    private static final Pattern JUNK = Pattern.compile("(?i)free (?:live )?streams?|livestreams?\\b.*(?:free|updates)|scorecards, news and statistics|\\bpoints table\\b.{0,12}$|\\bcommentary$|win probability|match predictions?\\b|\\bdream ?11\\b|fantasy (?:tips|team|cricket)|(?:predicted|probable) (?:xi|11|playing)|pitch report");
    private static final Pattern HOW_TO_WATCH = Pattern.compile("(?i)live streaming|live telecast|(?:when|where|how) (?:and (?:when|where|how) )?to watch"), WATCH = Pattern.compile("\\b(?:watch|stream\\w*|telecast|channel|where|when|time)\\b");

    /** The headlines that help most, newest first: "27 Dec, 11:20 pm: India win the third T20 (Arab News)". */
    static List<String> headlines(String xml, String question, long now, int max) { return headlines(xml, question, now, max, null); }

    /** must = only headlines that {@link #isAbout are about} these words, or null for all. */
    static List<String> headlines(String xml, String question, long now, int max, String must) {
        List<Object[]> all = new ArrayList<>(); // {points, time, words}
        if (xml == null) return new ArrayList<>();
        String q = topic(question);
        boolean number = PRICE.matcher(q).find(), fresh = VERY_FRESH.matcher(q).find() || q.contains("yesterday") || q.contains("last night"), watch = WATCH.matcher(q).find();
        List<Pattern> want = matters(question);
        SimpleDateFormat from = new SimpleDateFormat("EEE, d MMM yyyy HH:mm:ss zzz", Locale.ENGLISH), to = new SimpleDateFormat("d MMM yyyy, h:mm a", Locale.ENGLISH);
        Set<String> seen = new HashSet<>();
        Matcher m = ITEM.matcher(xml);
        for (int rank = 0; m.find() && rank < 100; rank++) {
            String title = plain(m.group(1)), source = "";
            int dash = title.lastIndexOf(" - ");
            if (dash > 0 && title.length() - dash < 45) { source = title.substring(dash + 3).trim(); title = title.substring(0, dash).trim(); }
            if (title.split("\\s+").length < 4 || JUNK.matcher(title).find() || !watch && HOW_TO_WATCH.matcher(title).find() || must != null && !isAbout(title, must) || !seen.add(title.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", ""))) continue;
            long at = 0;
            Matcher d = DATE.matcher(m.group(2));
            if (d.find()) try { at = from.parse(d.group(1).trim()).getTime(); } catch (ParseException e) { at = 0; }
            double days = at == 0 ? 30 : (now - at) / 86_400_000.0;
            int points = -rank + 30 * count(title, want) + (number && NUMBER.matcher(title).find() ? 80 : 0) + (!fresh ? 0 : days < 1.5 ? 24 : days < 4 ? 12 : days > 45 ? -50 : 0);
            if (title.length() > 170) title = title.substring(0, 170) + "…";
            all.add(new Object[]{points, at, (at == 0 ? "" : to.format(new Date(at)) + ": ") + title + (source.isEmpty() ? "" : " (" + source + ")")});
        }
        all.sort((a, b) -> Integer.compare((Integer) b[0], (Integer) a[0]));
        if (all.size() > max) all = all.subList(0, max);
        all = new ArrayList<>(all);
        all.sort((a, b) -> Long.compare((Long) b[1], (Long) a[1]));
        List<String> out = new ArrayList<>();
        for (Object[] x : all) out.add((String) x[2]);
        return out;
    }

    /** Words without marks: entities and tags of a web page gone. */
    static String plain(String s) {
        return s.replaceAll("(?s)<!\\[CDATA\\[(.*?)]]>", "$1").replaceAll("<[^>]*>", "").replace("&quot;", "\"").replace("&#39;", "'").replace("&#039;", "'").replace("&apos;", "'").replace("&nbsp;", " ")
                .replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&").replaceAll("\\s+", " ").trim();
    }

    private static final Set<String> SMALL = new HashSet<>(java.util.Arrays.asList(("who whom whose what whats which when where why how is are was were be been will would can could should does do did has have had the a an of in on at to for from by with and or not "
            + "it its this that these those he she they his her their there here i me my we our you your tell about please many much old tall high long far big most more any some now today currently current latest exactly people live jarvis boss yesterday tonight last night week month going down news happen happened happening").split(" ")));
    private static final String[][] SAME = {{"won|win|wins|winner|winning|champion|lost|lose|beat", "won|win|beat|defeat|champion|title|victor|clinch|thrash|crush|lost|lose|loss"}, {"cm", "chief minister"}, {"pm", "prime minister"}, {"ipl", "indian premier league|ipl"}, {"ceo", "chief executive|ceo"},
            {"old|age|born|birthday", "born"}, {"wife|husband|married|spouse", "wife|husband|married|marri|spouse"}, {"tall|height|high", "height|metres|meters|tall|high"}, {"population|people", "population|populous|inhabitants"},
            {"died|dead|die|alive", "died|death"}, {"rich|richest|worth", "wealth|richest|net worth|billion"}, {"invented|inventor", "invent|patent"}, {"wrote|writer|author", "wrote|written|author|novel"}, {"far|distance", "distance|kilometres|km|miles"},
            {"release|released|releasing", "release|released|premiere"}, {"prices?|rates?|costs?", "price|rate|cost"}, {"shares?|stocks?", "share|stock"}, {"tomato(?:es)?", "tomato"}, {"prime", "prime|pm"}, {"chief", "chief|cm"}, {"minister", "minister|pm|cm"}, {"founder|founded|started", "founded|founder|established"}};
    private static final Pattern NOW_WORDS = Pattern.compile("\\b(?:incumbent|current|currently|as of|since|present|assumed office|sworn in)\\b");

    /** The words of the question that matter, each as a pattern that also finds its near synonyms. */
    static List<Pattern> matters(String question) {
        List<Pattern> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        String q = lower(question);
        for (String w : q.replaceAll("[^a-z0-9\\u0900-\\u0D7F ]", " ").trim().split("\\s+")) {
            String alt = null;
            for (String[] s : SAME) if (w.matches(s[0])) alt = s[1];
            if (alt == null && (w.length() < 3 || SMALL.contains(w))) continue;
            String p = alt != null ? alt : Pattern.quote(w.length() > 4 && w.endsWith("s") ? w.substring(0, w.length() - 1) : w);
            if (seen.add(p)) out.add(Pattern.compile("\\b(?:" + p + ")", Pattern.CASE_INSENSITIVE));
        }
        return out;
    }

    /** The lines of Wikipedia's answer that say something about the question: "Title (what it is): …". */
    static List<String> pages(String json, String question) {
        List<String> out = new ArrayList<>();
        if (json == null) return out;
        try {
            JSONObject q = new JSONObject(json).optJSONObject("query");
            if (q == null) return out;
            List<Pattern> want = matters(question);
            List<JSONObject> pages = new ArrayList<>();
            JSONArray a = q.optJSONArray("pages");
            for (int i = 0; a != null && i < a.length(); i++) pages.add(a.getJSONObject(i));
            pages.sort((x, y) -> Integer.compare(x.optInt("index", 99), y.optInt("index", 99)));
            Set<String> titles = new HashSet<>();
            for (JSONObject p : pages) {
                String title = p.optString("title"), what = p.optString("description", ""), text = best(unspoken(p.optString("extract", "")), want, out.isEmpty() ? 620 : 420);
                titles.add(title);
                if (!text.isEmpty()) out.add(title + (what.isEmpty() ? "" : " (" + what + ")") + ": " + text);
            }
            JSONArray hits = q.optJSONArray("search");
            for (int i = 0, more = 0; hits != null && i < hits.length() && more < 3; i++) {
                String title = hits.getJSONObject(i).optString("title"), line = plain(hits.getJSONObject(i).optString("snippet", ""));
                if (count(line, want) < Math.min(2, want.size()) || titles.contains(title) && !NOW_WORDS.matcher(line).find()) continue;
                out.add(title + ": …" + line + "…");
                more++;
            }
        } catch (Exception e) { ErrorLog.ignored("LookUp.pages", e); }
        return out;
    }

    private static final Pattern BRACKETS = Pattern.compile("\\s*\\((?:[^()]++|\\([^()]*+\\))*+\\)"), SOUNDS = Pattern.compile("[\\u0250-\\u02FF\\u0300-\\u036F]|\\blit\\.|pronounced|\\bIPA\\b|\\bromani[sz]ed\\b");

    /** Without the brackets that say how a name is pronounced or written elsewhere: read aloud they are only noise. */
    static String unspoken(String text) {
        Matcher m = BRACKETS.matcher(text);
        StringBuilder b = new StringBuilder();
        int from = 0;
        while (m.find()) if (SOUNDS.matcher(m.group()).find()) { b.append(text, from, m.start()); from = m.end(); }
        return b.append(text.substring(from)).toString();
    }

    /** Between two sentences, but not after an initial or a title ("C. Joseph Vijay", "Dr. Ambedkar"). */
    private static final Pattern SENTENCE = Pattern.compile("(?<=[.!?]|[.!?]\")(?<!\\b[A-Z]\\.)(?<!\\b(?:Dr|Mr|Mrs|Ms|St|Sr|Jr|No|vs|Lt|Col|Gen|Inc|Ltd|Co|Prof|Rs|lit|approx|ca)\\.)\\s+(?=[\"'(\\[]?[A-Z0-9])|\\n+");

    /** The first sentence and the ones that name the question's words, in their own order, no longer than max. */
    static String best(String text, List<Pattern> want, int max) {
        String[] s = SENTENCE.split(text == null ? "" : text.trim());
        int[] points = new int[s.length];
        for (int i = 0; i < s.length; i++) {
            for (Pattern w : want) if (w.matcher(s[i]).find()) points[i] += 2;
            if (NOW_WORDS.matcher(s[i].toLowerCase(Locale.ROOT)).find()) points[i] += 3;
            if (s[i].matches(".*\\d.*")) points[i]++;
        }
        boolean[] keep = new boolean[s.length];
        int used = 0;
        for (int n = 0; n < s.length; n++) {
            int top = n == 0 ? 0 : -1;
            for (int i = 0; n > 0 && i < s.length; i++) if (!keep[i] && points[i] > 2 && (top < 0 || points[i] > points[top])) top = i;
            if (top < 0 || used + s[top].length() > max && used > 0) break;
            keep[top] = true;
            used += s[top].length() + 1;
        }
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length; i++) if (keep[i]) b.append(b.length() == 0 ? "" : " ").append(s[i].trim());
        return b.length() > max ? b.substring(0, max) + "…" : b.toString();
    }
}
