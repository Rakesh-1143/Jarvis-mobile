package com.growthos.jarvis;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "search lofi on youtube" searches in YouTube, but "search weather in delhi" is one web search: only an app's name
 * after "in" / "on" is the app. A place, a language or a time ("in delhi", "in hindi", "in 2024") stays in the search.
 * <p>
 * An app counts when it is one Jarvis knows by name, or (on the phone) one installed there. When the installed apps
 * aren't known yet, a word after "on" / "using" / "inside" is still taken as the app, as before; a word after "in",
 * "at" or "from" is taken as part of the search. Plain Java (unit-tested).
 */
final class SearchPlace {
    private SearchPlace() { }

    /** Apps people search inside by name, beyond {@link AppMatcher#isKnownApp}. Never a money or password app. */
    private static final Pattern APPS = Pattern.compile("^(?:youtube|you tube|google|chrome|play store|maps|google maps|spotify|amazon|flipkart|swiggy|zomato"
            + "|myntra|blinkit|zepto|instagram|insta|whatsapp|telegram|facebook|twitter|x|linkedin|netflix|hotstar|jiohotstar|prime video|jiosaavn|jio saavn"
            + "|gaana|wynk|meesho|ajio|nykaa|bigbasket|big basket|snapchat|pinterest|reddit|quora|wikipedia|gmail|drive|google drive|photos|google photos"
            + "|files|contacts|settings|messages|uber|ola|rapido|irctc|makemytrip|goibibo|redbus|yt music|youtube music|shorts|youtube shorts|keep|notes)$");
    private static final Pattern PREP = Pattern.compile("\\s+(in|on|from|at|using|inside)\\s+(?:the\\s+)?");
    private static final Pattern PLAY = Pattern.compile("(?:please\\s+)?(?:can you\\s+)?(?:play|watch)\\b");
    private static final Pattern TAIL = Pattern.compile("\\s+(?:app|application)$");

    /** Words that ask to search: "search shoes" with no app named means the app on screen. */
    private static final Pattern LOOK = Pattern.compile("\\b(?:search\\w*|find(?:ing)?(?!\\s+out\\b)|look(?:ing)?\\s+(?:up|for|here|in)|dh(?:oo|u|o)nd\\w*|khoj\\w*|tala+sh\\w*"
            + "|ve(?:t|th|d|dh)[aiu]k(?!a\\b)\\w*)\\b");
    private static final Pattern ONLINE = Pattern.compile("\\b(?:google|internet|online|web|net)\\b");

    /** The apps installed on the phone, once known (set by {@link LauncherApps}); null in tests and before the first read. */
    static volatile List<AppMatcher.App> installed;

    /**
     * The search for the words after the verb ({@code said}: "weather in delhi", "lofi on youtube"): in the app named last
     * when the words after an "in" / "on" are one ("jobs in hyderabad on google" searches Google for "jobs in hyderabad"),
     * else on the web with every word ("play songs in hindi" plays on YouTube). {@code t} is the sentence, {@code from}
     * where the words after the verb start.
     */
    static VoiceCommand search(String t, int from) {
        String said = t.substring(from);
        boolean play = PLAY.matcher(t).lookingAt();
        Matcher m = PREP.matcher(said);
        int cut = -1;
        String name = null;
        while (m.find()) {
            String words = TAIL.matcher(said.substring(m.end())).replaceFirst("").trim();
            if (m.start() == 0 || words.isEmpty()) continue;
            if (isApp(words, m.group(1))) { cut = m.start(); name = words; }
        }
        if (name != null) return VoiceCommand.search(name, said.substring(0, cut).trim());
        return VoiceCommand.search(play ? "youtube" : "", said.trim());
    }

    /**
     * Is a search that names no app for the web, not for the app on screen? Yes for a question that a web page answers
     * ("who won the match", "gold rate today": typed into WhatsApp's search it finds nothing) and for "google biryani
     * recipe" or "find it online". "search shoes" stays in the app on screen.
     */
    static boolean web(String heard) {
        if (heard == null) return false;
        String t = Reword12.plain(heard);
        return !LOOK.matcher(t).find() || ONLINE.matcher(t).find();
    }

    private static boolean known(String words) {
        String w = words.toLowerCase(Locale.ROOT).trim();
        return APPS.matcher(w).matches() || AppMatcher.isKnownApp(w);
    }

    /**
     * Are these words an app's name, said after this preposition? After "in" / "at" / "from" an installed app counts only
     * when the words are its whole name: app names are matched loosely, and "weather in delhi" must not search inside
     * "Delhi Metro Rail", nor "songs in hindi" inside "Hindi Keyboard".
     */
    static boolean isApp(String words, String prep) {
        if (moneyApp(words)) return false; // "search recharge on paytm": a web search, never a payment app opened
        if (known(words)) return true;
        boolean place = prep.equals("in") || prep.equals("at") || prep.equals("from");
        List<AppMatcher.App> apps = installed;
        if (apps == null) return !place;
        AppMatcher.App a = AppMatcher.match(words, apps);
        return a != null && (!place || squash(a.label).equals(squash(words)));
    }

    /** A bank, UPI, wallet or password app's name ("paytm", "google pay", "phonepe"): never searched inside, never opened by a search. */
    static boolean moneyApp(String words) {
        return words != null && !words.trim().isEmpty() && AppMatcher.offLimits(new AppMatcher.App(words.trim(), ""));
    }

    /** A name in lower case without spaces or marks: "Jio Cinema" and "JioCinema" are the same name. */
    private static String squash(String s) { return AppMatcher.norm(s).replaceAll("[^\\p{L}\\p{N}]", ""); }
}
