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
            + "|\\b(?:search|google|web) (?:page|results?|site)\\b|\\b(?:order|buy|mangao|mangwao|mangwa do|kharido|kharidna|konali)\\b"); // "order milk on blinkit" without that app
    /** Something to look at, press or fetch: words can't stand in for it. */
    private static final Pattern TO_SEE = Pattern.compile("\\b(?:images?|photos?|pictures?|pics?|wallpapers?|videos?|gifs?|memes?|logos?|websites?|web ?sites?|sites?|links?|log ?in|sign ?in|sign ?up|downloads?|apk|pdf|lyrics|maps? of)\\b"
            + "|\\b(?:pnr|(?:live |train |flight |bus )+(?:running )?status|running status|status of (?:the |my )?(?:train|flight))\\b"); // a form to fill in, or live times that no headline has
    /** "What is a website", "who invented the photo camera", "how many videos": about it, not it. */
    private static final Pattern ABOUT_IT = Pattern.compile("^(?:who|whom|whose|what(?! (?:images|photos|pictures|videos))|when|why|how|which|is|are|was|were|does|do|did|can|explain|define|meaning|history)\\b");

    /** True when Google's page is wanted, not an answer. heard = the whole sentence, query = what is searched. */
    static boolean page(String heard, String query) {
        String q = plain(query), h = plain(heard);
        int at = q.isEmpty() ? -1 : h.indexOf(q);
        String frame = at < 0 ? h : h.substring(0, at) + " " + h.substring(at + q.length()); // "google how to open a bank account" opens nothing
        return PAGE.matcher(frame).find() || TO_SEE.matcher(q).find() && !ABOUT_IT.matcher(q).find();
    }

    private static final String GOOGLE = "(?:google(?! (?:maps?|assistant|account|pay|photos?|drive|play|lens|chrome|meet|docs?|sheets|calendar|keep|home|classroom|translate|news)\\b)|the internet|internet|the web|the net|online)";
    /** "Check on google who won the match", "ask google who is the cm of telangana", "what does google say about ravi teja". */
    private static final Pattern ASKED = Pattern.compile("^(?:(?:check|look|look up|see|find|find out|search|tell me|get me)(?: it)? (?:on|in|from|with|using) " + GOOGLE + "|ask " + GOOGLE + "|google and|google it and)\\s+(?:(?:for|about|and|to|tell me|tell|say|find|check|me|if)\\s+)*(?=\\S)(.+)$"
            + "|^what(?:'s| is| does) google (?:say|says|saying|think|thinks) about\\s+(.+)$"
            + "|^google (?:lo|mein|me|pe|par) (?:chusi|choosi|vethiki|vetiki|dekh ?ke|dekhkar|dhoond ?ke) (?:cheppu|batao|bata do)\\s+(.+)$|^(.+?) google (?:lo|mein|me|pe|par) (?:chusi|choosi|vethiki|vetiki|dekh ?ke|dekhkar|dhoond ?ke) (?:cheppu|batao|bata do)$");

    /** An app's name, no search for "maps". */
    private static final Pattern GOOGLE_APP = Pattern.compile("^google (?:maps?|photos|drive|play store|calendar|keep|lens|chrome|meet|docs|sheets|home|classroom|translate|assistant)$");
    private static final Pattern NEWS = Pattern.compile("^(?:search|google|look up|check|find)(?: for| up)?(?: me)?(?: the| some| today's| latest)* (?:news|headlines)(?: (?:today|now|on google|online|on the internet))*$");

    /** The search in a sentence that asks for an answer from Google in other words than "search ...", or null. t: small plain letters. Plain Java. */
    static VoiceCommand command(String t) {
        Matcher app = GOOGLE_APP.matcher(t);
        if (app.matches()) return new VoiceCommand(VoiceCommand.Type.OPEN_APP, t);
        if (NEWS.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.NEWS, "");
        if (!t.contains("google") && !t.contains("internet") && !t.contains("the web") && !t.contains("the net") && !t.contains("online")) return null;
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

    private static final Pattern FAR = Pattern.compile("^.*\\bfrom\\s+(?!here\\b|my\\b|home\\b|our\\b)\\S.*$");

    /** "How far is vijayawada from hyderabad": two places, so the answer is a number to say. From where the phone is, only the map knows. Plain Java. */
    static boolean distance(String place) { return FAR.matcher(place).matches() && !Pattern.matches(".*\\bto\\b.*", place); }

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

    /** The command that answers these words without a search, or null. */
    static VoiceCommand own(String words) {
        VoiceCommand c = VoiceCommand.parse(words);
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
