package com.growthos.jarvis;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import java.security.SecureRandom;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * The same free tools as KALKI on the computer, now spoken on the phone with no AI key: a word's meaning
 * (dictionaryapi.dev, and Wiktionary when that is down), money in rupees (Frankfurter reference rates), the Bitcoin price (CoinGecko), a strong password
 * (made on the phone, copied, never spoken or stored) and a motivational line. Each one only runs when asked; when a
 * site doesn't answer, Jarvis says so and makes nothing up.
 */
final class FreeAnswers {
    private FreeAnswers() { }

    // ---------- understanding ----------

    private static final Pattern MEANING = Pattern.compile("^(?:what(?:'s| is| does) (?:the )?(?:meaning of (?:the word )?)?|define |definition of |meaning of |tell me the meaning of |what does the word )"
            + "([a-z][a-z-]{1,24})(?: mean| means)?(?: in english)?$|^([a-z][a-z-]{1,24}) (?:ka matlab|ka meaning|ka arth|meaning|ante) (?:kya hai|kya hota hai|batao|enti|emiti|what)?\\s*$");
    private static final Pattern NOT_WORD = Pattern.compile("^(?:this|that|it|these|those|they|he|she|you|i|we|the|a|an|my|your|time|up|new|wrong|going|happening|today|weather|news|price|date|day|life|love)$");
    private static final String CUR = "(dollars?|usd|us dollars?|euros?|eur|pounds?|gbp|british pounds?|dirhams?|aed|yen|jpy|riyals?|sar|singapore dollars?|sgd|canadian dollars?|cad|australian dollars?|aud|rupees?|inr|rs)";
    private static final Pattern MONEY = Pattern.compile("^(?:convert |how much is |what is |what's )?(\\d+(?:\\.\\d+)?|a|one) " + CUR + " (?:to|in|into) " + CUR + "(?: today| now)?$"
            + "|^(?:what(?:'s| is) )?(?:the |today's )?(dollar|euro|pound|dirham|yen|riyal) (?:rate|price)(?: today| now| in rupees| in india)?$|^(?:aaj )?(dollar|euro|pound|dirham) ka rate (?:kya hai|batao|kitna hai)$");
    private static final Pattern COIN = Pattern.compile("^(?:what(?:'s| is) )?(?:the )?(?:current |today's |live )?(bitcoin|ethereum|btc|eth)(?: price| rate| value)?(?: today| now| in rupees| in india)?$|^(?:aaj )?(bitcoin|ethereum) (?:ka )?(?:price|rate) (?:kya hai|batao|kitna hai)$");
    private static final Pattern PASSWORD = Pattern.compile("^(?:generate|make|create|give|suggest)(?: me)? (?:a |an )?(?:new |random |strong |secure |good |safe )*password(?: for me)?(?: of| with)?(?: (\\d{1,2})(?: characters| letters| chars)?)?$|^(?:strong|random|new) password(?: please)?$");
    private static final Pattern WIKI = Pattern.compile("^(?:search |look up |check |open )?(?:on )?wikipedia (?:for |about |on )?(.{2,50})$|^(?:what does |what do )?wikipedia (?:say|says) about (.{2,50})$|^(?!(?:open|start|launch|go to|show)\\b)(.{2,50}?) (?:on |in |from )?wikipedia$");
    private static final Pattern MOTIVATE = Pattern.compile("^(?:motivate me|inspire me|(?:give|tell|say)(?: me)? (?:a |some |one )?(?:motivational|inspirational|motivating|positive) (?:quote|line|thought|words)s?|(?:a )?motivational quote|(?:aaj ka )?thought of the day|kuch motivational (?:bolo|sunao))$");

    /** {"INFO", "moto14:free", kind|detail} or null. */
    static String[] parse(String t) {
        if (t == null || t.length() > 60) return null;
        Matcher m;
        if ((t.contains("mean") || t.contains("defin") || t.contains("matlab") || t.contains("arth") || t.contains("ante")) && (m = MEANING.matcher(t)).matches()) {
            String w = m.group(1) != null ? m.group(1) : m.group(2);
            if (NOT_WORD.matcher(w).matches()) return null;
            return info("meaning|" + w);
        }
        if ((m = MONEY.matcher(t)).matches()) {
            if (m.group(1) != null) {
                String from = code(m.group(2)), to = code(m.group(3));
                if (from == null || to == null || from.equals(to)) return null;
                String n = m.group(1).equals("a") || m.group(1).equals("one") ? "1" : m.group(1);
                return info("money|" + n + "|" + from + "|" + to);
            }
            String c = code(m.group(4) != null ? m.group(4) : m.group(5));
            return c == null ? null : info("money|1|" + c + "|INR");
        }
        if ((t.contains("bitcoin") || t.contains("ethereum") || t.contains("btc") || t.contains("eth")) && (m = COIN.matcher(t)).matches()) {
            String c = m.group(1) != null ? m.group(1) : m.group(2);
            return info("coin|" + (c.startsWith("b") ? "bitcoin" : "ethereum"));
        }
        if (t.contains("password") && (m = PASSWORD.matcher(t)).matches()) return info("password|" + (m.group(1) == null ? "16" : m.group(1)));
        if (MOTIVATE.matcher(t).matches()) return info("motivate|");
        if (t.contains("wikipedia") && (m = WIKI.matcher(t)).matches()) {
            String q = (m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3)).replaceFirst("^(?:search(?: for)?|look up|check|tell me about|who is|what is|what are|who was)\\s+", "").trim();
            return q.isEmpty() || q.equals("wikipedia") ? null : info("wiki|" + q);
        }
        return null;
    }

    private static String[] info(String what) { return new String[]{"INFO", "moto14:free", what}; }

    /** The three-letter code for a spoken currency, or null. Pure. */
    static String code(String w) {
        if (w == null) return null;
        String c = w.replaceFirst("s$", "");
        if (c.startsWith("singapore") || c.equals("sgd")) return "SGD";
        if (c.startsWith("canadian") || c.equals("cad")) return "CAD";
        if (c.startsWith("australian") || c.equals("aud")) return "AUD";
        if (c.contains("dollar") || c.equals("usd")) return "USD";
        if (c.startsWith("euro") || c.equals("eur")) return "EUR";
        if (c.contains("pound") || c.equals("gbp")) return "GBP";
        if (c.startsWith("dirham") || c.equals("aed")) return "AED";
        if (c.equals("yen") || c.equals("jpy")) return "JPY";
        if (c.startsWith("riyal") || c.equals("sar")) return "SAR";
        if (c.startsWith("rupee") || c.equals("inr") || c.equals("r")) return "INR";
        return null;
    }

    // ---------- answering ----------

    /** Runs "moto14:free" on the main thread; the sites are asked on a second thread. */
    static void run(WakeWordService s, String heard, String what, Runnable done) {
        String[] p = what.split("\\|", -1);
        switch (p[0]) {
            case "password": {
                int n = Math.max(12, Math.min(32, Integer.parseInt(p[1])));
                ClipboardManager cb = (ClipboardManager) s.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cb == null) { s.say("Boss, I couldn't reach the clipboard.", done); return; }
                ClipData clip = ClipData.newPlainText("Password", password(n, new SecureRandom()));
                if (android.os.Build.VERSION.SDK_INT >= 24) { // keep it out of the clipboard preview where the phone allows
                    android.os.PersistableBundle extra = new android.os.PersistableBundle();
                    extra.putBoolean("android.content.extra.IS_SENSITIVE", true);
                    clip.getDescription().setExtras(extra);
                }
                cb.setPrimaryClip(clip);
                s.remember(heard, "made a password (not kept)");
                s.say("Done Boss. I made a strong " + n + " character password and copied it. Paste it where you need it; I haven't kept it.", done);
                return;
            }
            case "motivate": s.remember(heard, "a motivational line"); s.say(nextQuote(), done); return;
            default: break;
        }
        // An AI says a word's meaning in simple words, and in the owner's language; without one the dictionary does (see dictionary()).
        if (p[0].equals("meaning") && GeminiClient.hasKey(s) && GeminiClient.online(s)) { s.commands.brain(heard, java.util.Collections.singletonList(heard), s.launcherApps()); return; }
        // "Define gst": no dictionary has it, the phone's own facts do.
        final Facts.Fact own = !p[0].equals("meaning") ? null : Facts.get(s).find("what is " + p[1], java.util.Calendar.getInstance());
        if (!GeminiClient.online(s)) { s.remember(heard, p[0] + " (offline)"); s.say(own != null ? own.words : "Boss, I need internet for that.", done); return; }
        s.updateNotification("Looking it up…", false);
        NetAnswer.ask(s, "jarvis-free-answer", () -> {
            String words = answer(p);
            return own != null && !words.contains(" means: ") ? own.words : words;
        }, said -> {
            s.remember(heard, p[0] + (said == null ? " look-up too slow" : " looked up"));
            s.say(said == null ? NetAnswer.TOO_SLOW : said, done);
        });
    }

    private static String answer(String[] p) {
        try {
            switch (p[0]) {
                case "meaning": return meaning(p[1]);
                case "money": return moneyWords(p[1], p[2], p[3], Everyday.page("https://api.frankfurter.dev/v2/rate/" + p[2] + "/" + p[3]));
                case "wiki": return wiki(p[1]);
                default: return coinWords(p[1], Everyday.page("https://api.coingecko.com/api/v3/simple/price?ids=" + p[1] + "&vs_currencies=inr"));
            }
        } catch (Exception e) {
            ErrorLog.ignored("FreeAnswers", e);
            return NetAnswer.why(e);
        }
    }

    /** "What is the meaning of resilient" when no AI answers: the dictionary's words, or "" when it isn't that or no dictionary has it. Blocking. */
    static String dictionary(String heard) {
        String[] p = parse(heard == null ? null : heard.toLowerCase(Locale.ROOT).replaceAll("[?!.]+$", "").trim());
        if (p == null || !p[2].startsWith("meaning|")) return "";
        try {
            String words = meaning(p[2].substring(8));
            return words.contains(" means: ") ? words : "";
        } catch (java.io.IOException e) { ErrorLog.ignored("FreeAnswers.dictionary", e); return ""; }
    }

    /** Two dictionaries: the first one was down for two weeks in October 2026. */
    private static String meaning(String word) throws java.io.IOException {
        String w = java.net.URLEncoder.encode(word, "UTF-8"), first = null;
        try { first = LookUp.get("https://api.dictionaryapi.dev/api/v2/entries/en/" + w, LookUp.AGENT); }
        catch (NetAnswer.NotThere e) { first = null; } // not in this one
        catch (java.io.IOException e) { if (Weather.offline(e)) throw e; ErrorLog.ignored("FreeAnswers.meaning", e); }
        String said = meaningWords(word, first);
        if (said.contains(" means: ")) return said;
        try { return wiktionaryWords(word, LookUp.get("https://en.wiktionary.org/api/rest_v1/page/definition/" + w, LookUp.AGENT)); }
        catch (NetAnswer.NotThere e) { return said; }
    }

    /** The page with this title, else the best one Wikipedia's search finds ("abdul kalam birthplace"). */
    static String wiki(String what) throws java.io.IOException {
        String json = null;
        try { json = LookUp.get("https://en.wikipedia.org/api/rest_v1/page/summary/" + java.net.URLEncoder.encode(title(what), "UTF-8").replace("+", "_"), LookUp.AGENT); }
        catch (NetAnswer.NotThere e) { json = null; } // no page has this very title
        if (NoKeyAnswer.found(json)) return wikiWords(what, json);
        String found = LookUp.fromWikipedia(what);
        return found.isEmpty() ? wikiWords(what, json) : found;
    }

    /** Pure: the first meaning from Wiktionary's answer. */
    static String wiktionaryWords(String word, String json) {
        try {
            JSONArray parts = new JSONObject(json).getJSONArray("en");
            for (int i = 0; i < parts.length(); i++) {
                JSONArray all = parts.getJSONObject(i).getJSONArray("definitions");
                for (int k = 0; k < all.length(); k++) {
                    String def = LookUp.plain(all.getJSONObject(k).optString("definition", ""));
                    if (!def.isEmpty()) return "Boss, " + word + ", " + parts.getJSONObject(i).optString("partOfSpeech", "word").toLowerCase(Locale.ROOT) + ", means: " + def.replaceAll("[.:]$", "") + ".";
                }
            }
        } catch (org.json.JSONException e) { ErrorLog.ignored("FreeAnswers.wiktionaryWords", e); }
        return "Boss, I could not find the word " + word + ".";
    }

    /** Pure: the first meaning from the dictionary's answer. */
    static String meaningWords(String word, String json) {
        try {
            if (json == null) return "Boss, I could not find the word " + word + ".";
            JSONArray a = new JSONArray(json);
            JSONArray meanings = a.getJSONObject(0).getJSONArray("meanings");
            JSONObject first = meanings.getJSONObject(0);
            String part = first.optString("partOfSpeech", "");
            String def = first.getJSONArray("definitions").getJSONObject(0).getString("definition").trim();
            return "Boss, " + word + (part.isEmpty() ? "" : ", " + part + ",") + " means: " + def.replaceAll("\\.$", "") + ".";
        } catch (Exception e) {
            return "Boss, I could not find the word " + word + ".";
        }
    }

    /** Pure: "100 US dollars is about 8,512 rupees." from Frankfurter's answer. */
    static String moneyWords(String amount, String from, String to, String json) {
        try {
            if (json == null) return "Boss, the exchange rate service isn't answering right now.";
            double v = Double.parseDouble(amount) * new JSONObject(json).getDouble("rate");
            String date = new JSONObject(json).optString("date", "");
            return "Boss, " + plainNumber(amount) + " " + name(from, amount) + " is about " + money(v, to) + " " + name(to, "2") + (date.isEmpty() ? "" : ", as of " + day(date)) + ".";
        } catch (Exception e) {
            return "Boss, the exchange rate service isn't answering right now.";
        }
    }

    /** "2026-12-14" as "14 December". */
    private static String day(String date) {
        try { return java.time.LocalDate.parse(date).format(java.time.format.DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)); } catch (java.time.DateTimeException e) { return date; }
    }

    /** Pure: "Bitcoin is about 85,40,000 rupees right now." */
    static String coinWords(String coin, String json) {
        try {
            if (json == null) return "Boss, the price service isn't answering right now.";
            double v = new JSONObject(json).getJSONObject(coin).getDouble("inr");
            return "Boss, " + (coin.equals("bitcoin") ? "Bitcoin" : "Ethereum") + " is about " + money(v, "INR") + " rupees right now.";
        } catch (Exception e) {
            return "Boss, the price service isn't answering right now.";
        }
    }

    /** "virat kohli" -> "Virat_Kohli" for Wikipedia's address. Pure. */
    static String title(String q) {
        StringBuilder b = new StringBuilder();
        for (String w : q.trim().split("\\s+")) { if (b.length() > 0) b.append(' '); b.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1)); }
        return b.toString();
    }

    /** Pure: the first two sentences of Wikipedia's summary. */
    static String wikiWords(String q, String json) {
        try {
            if (json == null) return "Boss, I couldn't find anything about " + q + ".";
            JSONObject o = new JSONObject(json);
            String x = LookUp.unspoken(o.optString("extract", "")).trim();
            if (x.isEmpty() || "disambiguation".equals(o.optString("type"))) return "Boss, there is more than one " + q + ". Say a little more, like the full name.";
            String[] parts = x.split("(?<=[.!?])\\s+");
            String two = parts.length > 1 && (parts[0].length() + parts[1].length()) < 400 ? parts[0] + " " + parts[1] : parts[0];
            return two;
        } catch (Exception e) {
            return "Boss, I couldn't find anything about " + q + ".";
        }
    }

    private static String plainNumber(String n) { return n.endsWith(".0") ? n.substring(0, n.length() - 2) : n; }

    /** Indian grouping for rupees (85,40,000), usual grouping otherwise; whole numbers above 100, two decimals below. */
    static String money(double v, String code) {
        if (v < 100) return String.format(Locale.US, "%.2f", v);
        long n = Math.round(v);
        if (!code.equals("INR")) return String.format(Locale.US, "%,d", n);
        String s = Long.toString(n);
        if (s.length() <= 3) return s;
        String last = s.substring(s.length() - 3), rest = s.substring(0, s.length() - 3);
        StringBuilder b = new StringBuilder();
        while (rest.length() > 2) { b.insert(0, "," + rest.substring(rest.length() - 2)); rest = rest.substring(0, rest.length() - 2); }
        return rest + b + "," + last;
    }

    private static String name(String code, String amount) {
        boolean one = amount.equals("1") || amount.equals("1.0");
        switch (code) {
            case "USD": return one ? "US dollar" : "US dollars";
            case "EUR": return one ? "euro" : "euros";
            case "GBP": return one ? "British pound" : "British pounds";
            case "AED": return one ? "UAE dirham" : "UAE dirhams";
            case "JPY": return "yen";
            case "SAR": return one ? "Saudi riyal" : "Saudi riyals";
            case "SGD": return one ? "Singapore dollar" : "Singapore dollars";
            case "CAD": return one ? "Canadian dollar" : "Canadian dollars";
            case "AUD": return one ? "Australian dollar" : "Australian dollars";
            default: return one ? "rupee" : "rupees";
        }
    }

    // ---------- made on the phone ----------

    private static final String LETTERS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#$%&*?-_+=";

    /** A random password with at least one capital, small letter, digit and symbol. Pure given the random source. */
    static String password(int n, java.util.Random r) {
        String[] must = {"ABCDEFGHJKLMNPQRSTUVWXYZ", "abcdefghijkmnopqrstuvwxyz", "23456789", "!@#$%&*?-_+="};
        char[] c = new char[n];
        for (int i = 0; i < n; i++) c[i] = LETTERS.charAt(r.nextInt(LETTERS.length()));
        for (int k = 0; k < must.length; k++) c[k] = must[k].charAt(r.nextInt(must[k].length())); // then shuffled
        for (int i = n - 1; i > 0; i--) { int j = r.nextInt(i + 1); char x = c[i]; c[i] = c[j]; c[j] = x; }
        return new String(c);
    }

    private static final String[] QUOTES = {
            "Small steps every day become big results, Boss.",
            "Your future self will thank you for starting today.",
            "Don't wait for the perfect moment. Take the moment and make it perfect.",
            "Done is better than perfect. Start, then improve.",
            "Every expert was once a beginner. Keep going.",
            "Discipline is choosing what you want most over what you want now.",
            "One hour of focus beats a day of being busy.",
            "Fall seven times, stand up eight.",
            "You don't have to be great to start, but you have to start to be great.",
            "The best time to plant a tree was years ago. The second best time is now.",
    };
    private static int nextQuote = (int) (System.currentTimeMillis() / 1000 % QUOTES.length);

    static synchronized String nextQuote() { String q = QUOTES[nextQuote]; nextQuote = (nextQuote + 1) % QUOTES.length; return q; }
}
