package com.growthos.jarvis;

import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * "Search who won the match", "google the gold rate", "look up biryani recipe": Jarvis looks it up himself and says the
 * answer, like a friend on the phone would. He doesn't say that he searched, or where; when there is nothing to say he says
 * that. Google's page opens only for words that ask for the page or for something to look at ("open Google and search for
 * cats", "search pictures of the Taj Mahal"). Which words those are is plain Java (SpokenSearchTest).
 */
final class SpokenSearch {
    private SpokenSearch() { }

    private static final String ON_PAGE = "(?:google|chrome|browser|internet|web|screen|page)";
    /** Asks for the page itself: to open it, or to see it there. */
    private static final Pattern PAGE = Pattern.compile("\\b(?:open|launch|go to|kholo|khol do|kholdo|kholna|teruvu|terichi|teravandi|open chesi|open karke|open karo)\\b"
            + "|\\b(?:show|dikhao|dikha do|chupinchu|choopinchu|chupi)\\b.*\\b" + ON_PAGE + "\\b|\\b" + ON_PAGE + "\\b.*\\b(?:show|dikhao|dikha do|chupinchu|choopinchu|chupi)\\b"
            + "|\\b(?:search|google|web) (?:page|results?|site)\\b|\\b(?:order|buy|mangao|mangwao|mangwa do|kharido|kharidna|konali)\\b"
            + "|\\b(?:on|in|from) (?:amazon|flipkart|myntra|meesho|ajio|nykaa|youtube|instagram|facebook|twitter|swiggy|zomato|blinkit|zepto|play store|spotify|netflix|hotstar|jiohotstar)$"); // without that app, "order milk on blinkit" without that app
    /** Something to look at, press or fetch: words can't stand in for it. */
    private static final Pattern TO_SEE = Pattern.compile("\\b(?:images?|photos?|pictures?|pics?|wallpapers?|videos?|gifs?|memes?|logos?|websites?|web ?sites?|sites?|links?|log ?in|sign ?in|sign ?up|downloads?|apk|pdf|lyrics|maps? of)\\b"
            + "|\\b(?:pnr|(?:live |train |flight |bus )+(?:running )?status|running status|status of (?:the |my )?(?:train|flight))\\b"); // a form to fill in, or live times that no headline has
    /** "What is a website", "who invented the photo camera", "how many videos": about it, not it. */
    private static final Pattern ABOUT_IT = Pattern.compile("^(?:who|whom|whose|what(?! (?:images|photos|pictures|videos))|when|why|how|which|is|are|was|were|does|do|did|can|explain|define|meaning|history)\\b");

    /** "Logo design price", "best photo editing app", "download speed of jio 5g": a word to answer about. */
    private static final Pattern NAMES_IT = Pattern.compile("\\b(?:prices?|cost|fees?|charges|speed|meaning|full form|salary)\\b|\\b(?:photo|video|logo|web ?site|image|picture|pdf|gif|meme)s? (?:edit(?:ing|or)|design(?:er|ing)?|frames?|cameras?|apps?|makers?|converters?|calls?|calling|games?|size)\\b|\\b(?:best|top|good) (?:web ?)?sites?\\b");

    /** True when Google's page is wanted, not an answer. heard = the whole sentence, query = what is searched. */
    static boolean page(String heard, String query) {
        String q = plain(words(query)), h = plain(heard); // "show me hotels in ooty on google": "on google" belongs to the frame
        int at = q.isEmpty() ? -1 : h.indexOf(q);
        String frame = at < 0 ? h : h.substring(0, at) + " " + h.substring(at + q.length()); // "google how to open a bank account" opens nothing
        return PAGE.matcher(frame).find() || TO_SEE.matcher(q).find() && !ABOUT_IT.matcher(q).find() && !NAMES_IT.matcher(q).find();
    }

    private static final String GOOGLE = "(?:google(?! (?:maps?|assistant|account|pay|photos?|drive|play|lens|chrome|meet|docs?|sheets|calendar|keep|home|classroom|translate|news)\\b)|(?:the )?internet(?! (?:speed|connection|settings?|data|usage|pack|package|plan|bill)\\b)|the web|the net|online(?! (?:status|orders?|payments?|class|classes|meeting)\\b))";
    /** "Check on google who won the match", "ask google who is the cm of telangana", "what does google say about ravi teja". */
    private static final Pattern ASKED = Pattern.compile("^(?:(?:check|look|look up|see|find|find out|search|tell me|get me)(?: it)? (?:(?:on|in|from|with|using) )" + GOOGLE + "|(?:look|check|find)(?: it)? online(?= (?:for|about|and|if|what|who|when|how|which|where|why)\\b)|(?:do|run|make)(?: me)? (?:a|one) (?:quick )?(?:google |web |internet |online )?search(?= (?:for|on|about)\\b)|ask " + GOOGLE + "|google and|google it and)\\s+(?:(?:for|about|on|and|to|tell me|tell|say|find|check|me|if)\\s+)*(?=\\S)(.+)$"
            + "|^what(?:'s| is| does) google (?:say|says|saying|think|thinks) about\\s+(.+)$"
            + "|^show (?:me )?(?:the )?(?:google |web )?search results? (?:for|of|about)\\s+(.+)$"
            + "|^google (?:kholo|khol ?ke|khol ?do|kholkar|open kar ?ke|open karo|open chesi|open cheyi|open chey)(?: aur| and)?(?: search (?:karo|kar do|chey|cheyi|chesi))?\\s+(.+?)(?: (?:ke baare mein )?search (?:karo|kar do|chey|cheyi|cheyyi))?$"
            + "|^google (?:karlo|kar lo|karo|karke|kar ?ke|chesi|cheyi|chey|(?:mein|me|pe|par) (?:dekho|dekh lo|dhoondo|dhundo)|lo (?:chudu|choodu|search chesi|search cheyi)|(?:mein|me|pe|par) search (?:karke|kar ke|karo))(?: (?:ki|ke|aur|and|batao|bata do|bolo|mujhe|cheppu|naaku))*\\s+(?=\\S)(.+)$"
            + "|^google (?:lo|pe|par|mein|me)\\s+(.+?)\\s+(?:chupinchu|choopinchu|chupi|dikhao|dikha do|dhoondo|dhundo|vethuku|vetuku)$"
            + "|^google (?:lo|mein|me|pe|par) (?:chusi|choosi|vethiki|vetiki|dekh ?ke|dekhkar|dhoond ?ke) (?:cheppu|batao|bata do)\\s+(.+)$|^(.+?) google (?:lo|mein|me|pe|par) (?:chusi|choosi|vethiki|vetiki|dekh ?ke|dekhkar|dhoond ?ke) (?:cheppu|batao|bata do)$");

    private static final Pattern AND_JOB = Pattern.compile("\\s(?:and then|and|then|aur|phir|tarvata)\\s+(?:call|message|text|send|whatsapp|open|set|play|turn|switch|remind|book|order|add|start|stop|take|navigate|note|save|share)\\b");

    /** "Google karke batao gold rate kya hai": one job, however many its words; "check on google who won and call ravi": two. t: small plain letters. */
    static boolean oneJob(String t) { return command(t) != null && !AND_JOB.matcher(t).find(); }

    /** An app's name, no search for "maps". */
    private static final Pattern GOOGLE_APP = Pattern.compile("^google (?:maps?|photos|drive|play store|calendar|keep|lens|chrome|meet|docs|sheets|home|classroom|translate|assistant)$");
    private static final Pattern NEWS = Pattern.compile("^(?:search|google|look up|check|find)(?: for| up)?(?: me)?(?: the| some| today's| latest)* (?:news|headlines)(?: (?:today|now|on google|online|on the internet))*$");

    private static final Pattern NOT_NOW_SEARCH = Pattern.compile("^(?:don't|dont|do not|no need to|never) (?:search|google|look up|look it up)\\b.*$");
    private static final Pattern MINE = Pattern.compile("^(?:search|look up|find|look|check)(?: for| in| through| into)?(?: in)? my (contacts?|phone ?book|messages?|sms|texts|whats ?app|chats?|notes?|files?|documents?|folders?)(?: for| about| from| of) (.+)$"
            + "|^(?:search|look up|find)(?: for)? (.+?) (?:in|from|on) (?:my |the )?(?:contacts?|contact list|phone ?book)$");

    /** "Search my messages for ravi", "look up ravi's number in contacts": in the owner's own things, never on the web. */
    private static VoiceCommand mine(String t) {
        Matcher m = MINE.matcher(t);
        if (!m.matches()) return null;
        String in = m.group(1) == null ? "contacts" : m.group(1), what = (m.group(1) == null ? m.group(3) : m.group(2)).replaceFirst("^(?:the|a|an)\\s+(?=\\S)", "").trim();
        if (in.startsWith("contact") || in.startsWith("phone")) { // a number is read out; a name is searched in the Contacts app
            String who = what.replaceFirst("(?:'s)?(?: (?:phone |mobile )?number)$", "");
            return who.equals(what) ? VoiceCommand.search("contacts", what) : VoiceCommand.parse("what is " + who + "'s number");
        }
        if (in.startsWith("note")) return new VoiceCommand(VoiceCommand.Type.NOTE_FIND, what);
        if (in.startsWith("whats") || in.startsWith("chat")) return VoiceCommand.search("whatsapp", what);
        return VoiceCommand.search(in.startsWith("file") || in.startsWith("doc") || in.startsWith("fold") ? "files" : "messages", what);
    }

    private static final Pattern PRIVATE_APP = Pattern.compile("(?:my )?(?:contacts?|phone ?book|messages?|whats ?app|gmail|files?|notes?|telegram|signal|outlook)");

    /** "Search ravi in contacts" on a phone without that app: says so, and what is private isn't looked up on the web. Main thread. */
    static boolean missing(WakeWordService s, String target) {
        if (!PRIVATE_APP.matcher(target).matches()) return false;
        s.say("Boss, I can't find " + target + " on this phone.", s::endInteraction);
        return true;
    }

    /** The search in a sentence that asks for an answer from Google in other words than "search ...", or null. t: small plain letters. Plain Java. */
    static VoiceCommand command(String t) {
        if (NOT_NOW_SEARCH.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.UNKNOWN, t); // "don't search anything"
        VoiceCommand mine = mine(t);
        if (mine != null) return mine;
        Matcher app = GOOGLE_APP.matcher(t);
        if (app.matches()) return new VoiceCommand(VoiceCommand.Type.OPEN_APP, t);
        if (NEWS.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.NEWS, "");
        if (!t.contains("google") && !t.contains("internet") && !t.contains("the web") && !t.contains("the net") && !t.contains("online") && !t.contains("search")) return null;
        Matcher m = ASKED.matcher(t);
        if (!m.matches()) return null;
        for (int g = 1; g <= m.groupCount(); g++) if (m.group(g) != null) return VoiceCommand.search("google", m.group(g).trim());
        return null;
    }

    private static final Pattern FIND = Pattern.compile("^(?:please )?(?:find out|find|check|get me|see)(?: for me)?\\s+(?=\\S)");

    /** "Find the population of india", "find out who won": the question in it, or the same words. Plain Java. */
    static String question(String heard) {
        String q = heard == null ? "" : FIND.matcher(plain(heard)).replaceFirst("");
        return !q.isEmpty() && !q.equals(plain(heard)) && !page(heard, q) && Questions.general(q, false) ? q : heard;
    }

    private static final Pattern FROM_TO = Pattern.compile("^(?:(?:fly|drive|go|travel|walk|ride|come|get|reach)\\s+)?from\\s+(.+?)\\s+to\\s+(.+)$");

    /** The place to reach and where from, as the map wants them: "drive from hyderabad to vijayawada" is "vijayawada from hyderabad". */
    static String way(String place) { return FROM_TO.matcher(place.trim()).replaceFirst("$2 from $1"); }

    private static final Pattern FAR = Pattern.compile("^.*\\bfrom\\s+(?!here\\b|my\\b|home\\b|our\\b)\\S.*$");

    /** "How far is vijayawada from hyderabad": two places, so the answer is a number to say. From where the phone is, only the map knows. Plain Java. */
    static boolean distance(String place) { return FAR.matcher(place).matches() && !Pattern.matches(".*\\bto (?:here|my|home|our|the (?:nearest|airport|station|railway station|bus stand))\\b.*", place); }

    private static final Pattern FRAME = Pattern.compile("^(?:(?:it|this|that|for|about|up|me|please|and (?:tell|say)(?: me)?|tell me)\\s+|(?:on |in |the )*(?:google|internet|web|net|online)\\s+(?:for|about|and (?:tell|say)(?: me)?|that)\\s+|(?:on|in) (?:google|the internet|the web|the net)\\s+)+(?=\\S)");
    private static final Pattern END = Pattern.compile("\\s+(?:(?:and|then) )?(?:tell|say|let)(?: it)?(?: to)? (?:me|us)(?: know)?(?: the answer| the result)?$|\\s+(?:aur|phir|fir) (?:mujhe )?(?:batao|bata do)$|\\s+(?:naaku )?cheppu$|\\s+(?:on|in|from) (?:google|the internet|the web|the net|internet)$|\\s+(?:online|please)$");

    /** What to look up, without the words around it: "it how old is virat kohli", "the internet for best laptops", "gold rate and tell me". */
    static String words(String query) {
        String q = query == null ? "" : query.trim(), was;
        do {
            was = q;
            q = FRAME.matcher(q).replaceFirst("");
            String cut = END.matcher(q).replaceFirst("").trim();
            if (!cut.isEmpty()) q = cut;
        } while (!q.equals(was));
        return q.isEmpty() ? query == null ? "" : query.trim() : q;
    }

    /** Questions that Jarvis has a way of his own for, and says: "search weather in delhi", "google dollar rate". */
    private static final Set<VoiceCommand.Type> OWN = EnumSet.of(VoiceCommand.Type.WEATHER, VoiceCommand.Type.NEWS, VoiceCommand.Type.TIME, VoiceCommand.Type.WORLD_TIME, VoiceCommand.Type.DATE, VoiceCommand.Type.CALCULATE);
    private static final Pattern OWN_INFO = Pattern.compile("moto14:(?:fest|sky|moon|zones)"), OWN_FREE = Pattern.compile("(?:money|coin|meaning)\\|");

    private static final Pattern NEAR_ME = Pattern.compile("^(?:check|see|list|look for)\\s+(?=.*\\bnear)"), NO_PLACE = Pattern.compile("\\b(?:prices?|rates?|cost|jobs?|weather|news|who|what|how|why)\\b");

    /** The command that answers these words without a search, or null. */
    static VoiceCommand own(String words) {
        VoiceCommand c = VoiceCommand.parse(NEAR_ME.matcher(words).replaceFirst(""));
        if (c.type == VoiceCommand.Type.MAP_SEARCH && !c.target.startsWith("dir:") && !"here".equals(c.target)) return NO_PLACE.matcher(c.target).find() ? null : c; // "search for atm near me": the map
        return OWN.contains(c.type) || c.type == VoiceCommand.Type.INFO && (OWN_INFO.matcher(c.target).matches() || "moto14:free".equals(c.target) && OWN_FREE.matcher(c.message).lookingAt()) ? c : null;
    }

    private static String plain(String s) { return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[?!,;:\"]+|\\.(?=\\s|$)", " ").replaceAll("\\s+", " ").trim(); }

    /**
     * True when the search is answered aloud here; false when a page or an app is to open. pkg = the app it would be searched
     * in (null: the web), named = the sentence names that app. A question is answered whatever is on the screen: no chat in
     * WhatsApp knows who the prime minister of Japan is. "Search shoes" with Chrome or Amazon open stays there. Plain Java.
     */
    static boolean takes(String heard, String query, String pkg, boolean named) {
        if (page(heard, query)) return false;
        if (pkg == null) return true;
        return named ? Searches.GOOGLE.equals(pkg) || Searches.CHROME.equals(pkg) : Questions.general(words(query), false);
    }

    /** Looks it up and says it. Main thread. */
    static void run(WakeWordService s, String heard, String query, List<AppMatcher.App> apps) {
        String words = words(query);
        VoiceCommand own = own(words);
        if (own != null) { s.commands.execute(words, own, Collections.singletonList(words), apps, true); return; }
        if (!GeminiClient.online(s)) {
            if (Knowledge.known(s, words, null, apps)) return;
            s.remember(heard, "look-up offline");
            s.say("Boss, internet is unavailable, so I can't look up " + words + ".", s::endInteraction);
            return;
        }
        if (Questions.todaysNumber(words) || !Knowledge.known(s, words, null, apps)) Knowledge.look(s, heard, words, apps);
    }

    /** No site answered. */
    static final String NOT_NOW = "Sorry Boss, I can't check that right now. Please try again in a bit.";

    /** Nothing was found. Plain Java. */
    static String nothing(boolean hasKey) { return "Sorry Boss, I couldn't find that." + (hasKey ? "" : " With an AI key saved in Jarvis setup I can answer a lot more."); }
}
