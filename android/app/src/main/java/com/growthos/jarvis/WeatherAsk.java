package com.growthos.jarvis;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Everyday ways of asking for the weather that {@link VoiceCommand#WEATHER} does not take: "delhi weather", "weather mumbai",
 * "will it rain tomorrow", "is it going to rain in pune tomorrow", "how's the weather today", "tomorrow's forecast for goa".
 * Gives the same WEATHER command as the rest of Jarvis: target = the city ("" = the saved city), message = "tomorrow" for
 * tomorrow's forecast, else "". Anything that only looks like it ("weather the storm", "under the weather", "nice weather",
 * "whether", "the day after tomorrow") is left alone, so the AI answers it. Plain Java (unit-tested).
 */
final class WeatherAsk {
    /** Compiled once (these were compiled again for every sentence). */
    private static final Pattern PUNCT = Pattern.compile("[?!.,]+"), SPACES = Pattern.compile("\\s+");
    private static final Pattern ABOUT_WEATHER = Pattern.compile(".*\\b(?:weather|forecast|rain|raining|rainy)\\b.*");
    private static final Pattern CITY_WORDS = Pattern.compile("[a-z]+(?: [a-z]+){0,2}");
    private WeatherAsk() { }

    private static final String ASK = "(?:(?:what(?:'s|s| is| will be)|how(?:'s|s| is| will be)|tell me|check|show me|give me|get me)\\s+)?";
    private static final String NOUN = "(?:weather|forecast)(?:\\s+(?:forecast|report|update))?";
    private static final String LIKE = "(?:\\s+(?:like|looking|looking like|look like|be like|going to be(?: like)?|gonna be(?: like)?))?";
    /** "how's the weather (like) (in delhi)", "weather forecast for goa", "what will the weather be like in pune". */
    private static final Pattern QUESTION = Pattern.compile("^" + ASK + "(?:the\\s+)?" + NOUN + LIKE + "(?:\\s+(?:in|at|for)\\s+(.+?)(?:\\s+like)?)?$"
            + "|^(?:what|how)\\s+will\\s+(?:the\\s+)?weather\\s+be(?:\\s+like)?(?:\\s+(?:in|at)\\s+(.+?))?$");
    /** "delhi weather", "what's delhi's weather", "mumbai weather forecast", "goa weather like". */
    private static final Pattern CITY_FIRST = Pattern.compile("^" + ASK + "(?:the\\s+)?([a-z]+(?:\\s+[a-z]+){0,2}?)(?:'s|s)?\\s+" + NOUN + "(?:\\s+like)?$");
    /** "weather mumbai", "forecast hyderabad". */
    private static final Pattern BARE = Pattern.compile("^(?:weather|forecast)\\s+([a-z]+(?:\\s+[a-z]+){0,2})$");
    /** "will it rain", "is it going to rain in pune", "is it raining in delhi", "will there be rain". */
    private static final Pattern RAIN = Pattern.compile("^(?:will it|is it going to|is it gonna|is it|will there be|is there going to be|any chance of|is there any chance of)\\s+"
            + "(?:rain|raining|be rainy|be raining|rainy)(?:\\s+(?:in|at)\\s+(.+?))?$");

    /** "for tomorrow", "tomorrow's", "today", "tonight", "this evening", "right now": when, cut from the question. */
    private static final Pattern DAY = Pattern.compile("\\b(?:for\\s+|on\\s+)?(?:(today|tomorrow|tonight)(?:'s|s)?(?:\\s+(?:morning|afternoon|evening|night))?"
            + "|this\\s+(?:morning|afternoon|evening)|right now|now|currently|at the moment|outside|later)\\b");
    /** Days this command can't answer: the AI does ("the day after tomorrow", "yesterday", "this week"). */
    private static final Pattern OTHER_DAY = Pattern.compile("\\b(?:day after tomorrow|yesterday|week|weekend|month|year|monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\b");

    /** Words that are never a city: they mean the sentence is about something else ("weather the storm", "bad weather"). */
    private static final Set<String> NOT_CITY = new HashSet<>(Arrays.asList(
            "the", "a", "an", "this", "that", "these", "those", "my", "your", "our", "his", "her", "their", "its", "it", "i", "im", "we", "you", "he", "she", "they",
            "me", "us", "them", "is", "are", "was", "be", "been", "am", "do", "does", "did", "will", "would", "can", "could", "should", "to", "of", "and", "or", "but",
            "if", "so", "not", "no", "any", "some", "all", "what", "whats", "how", "hows", "why", "when", "where", "which", "who", "like", "love", "hate", "feel",
            "feeling", "under", "over", "storm", "storms", "app", "apps", "widget", "channel", "news", "map", "radar", "station", "alert", "alerts", "report",
            "forecast", "update", "updates", "today", "tomorrow", "tonight", "now", "good", "bad", "nice", "great", "lovely", "terrible", "awful", "rainy", "sunny",
            "cloudy", "windy", "stormy", "hot", "cold", "warm", "cool", "humid", "dry", "wet", "current", "local", "real", "such", "same", "worst", "best", "crazy",
            "weird", "perfect", "beautiful", "pleasant", "gloomy", "winter", "summer", "monsoon", "spring", "autumn", "fall", "check", "tell", "show", "give", "get",
            "weather", "rain", "there", "here", "in", "at", "for", "on", "with", "about", "please", "jarvis", "kalki", "boss",
            // commands about weather, not a place: "search weather today", "open weather app"
            "search", "google", "find", "look", "lookup", "open", "launch", "play", "read", "set", "turn", "start", "stop", "call", "text",
            "send", "share", "type", "say", "speak", "write", "post", "add", "remove", "delete", "save", "note", "remind", "explain", "describe",
            // messages and languages, not places: "whatsapp mom weather tomorrow", "weather in hindi"
            "message", "msg", "sms", "whatsapp", "email", "mail", "ping", "ask", "reply", "forward", "translate", "meaning", "word", "words",
            "hindi", "telugu", "tamil", "kannada", "malayalam", "marathi", "bengali", "gujarati", "urdu", "english", "space", "solar",
            // Hindi and Telugu asking words: "weather kya hoga", "weather entha" are not places
            "batao", "bata", "bolo", "kaisa", "kaisi", "kya", "hai", "hoga", "hogi", "rahega", "rahegi", "sunao", "dikhao", "cheppu", "chepu", "ela", "undi", "entha"));

    /** The WEATHER command for an everyday weather question, else null. */
    static VoiceCommand parse(String text) {
        if (text == null) return null;
        String t = SPACES.matcher(PUNCT.matcher(text.toLowerCase(Locale.ROOT).replace('’', '\'')).replaceAll(" ")).replaceAll(" ").trim();
        if (t.isEmpty() || t.length() > 80 || !ABOUT_WEATHER.matcher(t).matches()) return null;
        if (OTHER_DAY.matcher(t).find()) return null;
        boolean tomorrow = false;
        Matcher d = DAY.matcher(t);
        StringBuffer b = new StringBuffer();
        while (d.find()) {
            if ("tomorrow".equals(d.group(1))) tomorrow = true;
            d.appendReplacement(b, " ");
        }
        d.appendTail(b);
        String q = SPACES.matcher(b.toString()).replaceAll(" ").trim();
        if (q.isEmpty()) return null;
        String city = cityOf(q);
        if (city == null) return null;
        return new VoiceCommand(VoiceCommand.Type.WEATHER, city, tomorrow ? "tomorrow" : "");
    }

    /** The city asked about ("" for none), or null when the words are not a weather question. */
    private static String cityOf(String q) {
        for (Pattern p : new Pattern[]{QUESTION, RAIN, CITY_FIRST, BARE}) {
            Matcher m = p.matcher(q);
            if (!m.matches()) continue;
            String city = null;
            for (int g = 1; g <= m.groupCount() && city == null; g++) city = m.group(g);
            if (city == null) return "";
            return place(city);
        }
        return null;
    }

    /** "new delhi" → "new delhi"; null for words that can't be a place ("the storm", "i love rainy"). */
    static String place(String words) {
        String c = words.trim().replaceFirst("\\s+(?:city|town)$", "");
        if (c.isEmpty() || !CITY_WORDS.matcher(c).matches()) return null;
        for (String w : c.split(" ")) if (NOT_CITY.contains(w)) return null;
        return c;
    }
}
