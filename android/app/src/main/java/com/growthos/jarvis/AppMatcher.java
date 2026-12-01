package com.growthos.jarvis;

import java.text.Normalizer;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Picks the installed app whose name best matches spoken words. Pure Java, unit-tested. */
public final class AppMatcher {
    public static final class App {
        public final String label, packageName;
        public App(String label, String packageName) { this.label = label; this.packageName = packageName; }
    }

    /** Spoken words -> common app name. Only used when no installed app matches the words directly. */
    private static final Map<String, String[]> ALIASES = new HashMap<>();
    static {
        alias("whatsapp", "whatsapp", "whats app", "what's app", "what sap", "watsapp", "whatsup");
        alias("youtube", "youtube", "you tube", "yt", "videos", "video app");
        alias("chrome", "chrome", "google chrome", "browser", "internet");
        alias("play store", "play store", "playstore", "google play", "app store");
        alias("maps", "maps", "google maps", "map");
        alias("gallery", "gallery", "photos", "google photos", "pictures");
        alias("photos", "photos", "gallery", "pictures");
        alias("phone", "phone", "dialer", "dial pad", "calls");
        alias("messages", "messages", "message", "sms", "texts");
        alias("contacts", "contacts", "contact");
        alias("calculator", "calculator", "calc");
        alias("camera", "camera");
        alias("settings", "settings", "setting");
        alias("gmail", "gmail", "g mail", "email", "mail");
        alias("instagram", "instagram", "insta");
        alias("facebook", "facebook", "fb");
        alias("clock", "clock", "alarm", "alarms");
        alias("files", "files", "file manager", "files by google");
        alias("claude", "claude", "cloud", "claud", "clawed", "cloude", "clod", "claude ai", "cloud ai");
        alias("chatgpt", "chatgpt", "chat gpt", "chat gbt", "chat gpd");
        alias("yt music", "youtube music", "you tube music", "yt music");
        alias("prime video", "amazon prime", "prime video", "amazon prime video", "prime");
    }
    /** Spoken words -> package, learned from use (see Learning). Checked first: the owner's own words win. */
    static volatile Map<String, String> learned = java.util.Collections.emptyMap();

    private static void alias(String target, String... spoken) { for (String s : spoken) ALIASES.put(norm(s), new String[]{target}); }

    /** Lowercase, no accents, no punctuation, single spaces. */
    public static String norm(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return n.toLowerCase(Locale.ROOT).replace("'", "").replaceAll("[^a-z0-9]+", " ").trim();
    }

    private static String compact(String s) { return norm(s).replace(" ", ""); }

    /** Best match, or null when nothing is close enough. */
    public static App match(String spoken, List<App> apps) {
        String q = norm(spoken).replaceFirst("^(the|my)\\s+", "").replaceFirst("\\s+(app|application)$", "");
        if (q.isEmpty()) return null;
        String pkg = learned.get(q);
        if (pkg != null) for (App a : apps) if (a.packageName.equals(pkg)) return a;
        App best = find(q, apps);
        if (best != null) return best;
        String[] alias = ALIASES.get(q);
        if (alias != null && (best = find(alias[0], apps)) != null) return best;
        // Second tries: "my jio" (MyJio: "my" is part of the name), "zee five" (ZEE5),
        // "google keep" / "microsoft teams" (labels often leave the company out: "Keep Notes", "Teams").
        String full = norm(spoken).replaceFirst("\\s+(app|application)$", "");
        String[] tries = {full, Spoken.numbers(q), q.replaceFirst("^(?:google|microsoft|samsung|oneplus|jio|apple)\\s+(?=\\S)", "")};
        for (String t : tries) {
            if (t.isEmpty() || t.equals(q)) continue;
            if ((best = find(t, apps)) != null) return best;
            alias = ALIASES.get(t);
            if (alias != null && (best = find(alias[0], apps)) != null) return best;
        }
        return null;
    }

    /**
     * Family and other words people save contacts under, English and Telugu. "Call mom" finds "Amma ❤️",
     * "call nanna" finds "Dad". Groups are tried in order, so the elder sibling comes first for "brother".
     */
    private static final String[][] RELATIONS = {
            {"amma", "mom", "mummy", "mommy", "mother", "mum", "maa", "ammi", "mamma", "mother dear"},
            {"nanna", "dad", "daddy", "papa", "father", "appa", "abba", "pappa", "nannagaru"},
            {"wife", "wifey", "bharya", "pellam", "my love"},
            {"husband", "hubby", "bhartha", "aayana"},
            {"anna", "annayya", "brother", "bro", "elder brother"},
            {"thammudu", "tammudu", "brother", "bro", "younger brother"},
            {"akka", "sister", "sis", "elder sister"},
            {"chelli", "chellelu", "sister", "sis", "younger sister"},
            {"ammamma", "nannamma", "grandma", "granny", "grandmother", "avva", "bamma"},
            {"thatha", "tata", "taata", "grandpa", "grandfather"},
            {"bava", "brother in law"}, {"vadina", "vodina", "sister in law"},
            {"mavayya", "babai", "uncle"}, {"atta", "attayya", "pinni", "peddamma", "aunty", "auntie", "aunt"},
            {"dr", "doctor"}, {"boss", "manager", "sir"}};

    /** Contact saved under a family word that means what was said, or null. Whole words only, never fuzzy. */
    private static App byRelation(String q, List<App> people) {
        for (String[] group : RELATIONS) {
            if (!java.util.Arrays.asList(group).contains(q)) continue;
            for (String word : group)
                for (App p : people)
                    if ((" " + norm(p.label) + " ").contains(" " + word + " ")) return p;
        }
        return null;
    }

    /**
     * Was this notification sent by that person? A chat's title is the sender ("Ravi Kumar", "Amma ❤️ (2 messages)");
     * in a group the text starts with the sender ("Ravi: on my way"). Family words work too ("mom" → "Amma").
     */
    static boolean sentBy(String person, String title, String text) {
        List<App> who = new java.util.ArrayList<>();
        if (title != null && !title.trim().isEmpty()) who.add(new App(title.replaceAll("\\(\\d+ (?:new )?messages?\\)", "").trim(), "title"));
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^([^:]{1,40}):\\s").matcher(text == null ? "" : text);
        if (m.find()) who.add(new App(m.group(1).trim(), "text"));
        if (who.isEmpty()) return false;
        App a = matchName(person, who);
        // Only whole names: a fuzzy sound-alike is fine for calling (Jarvis asks first) but not for reading someone's messages.
        return a != null && (" " + norm(a.label) + " ").contains(" " + norm(person).replaceFirst("^(the|my)\\s+", "") + " ") || a != null && isRelation(person);
    }

    private static boolean isRelation(String person) {
        String q = norm(person).replaceFirst("^(the|my)\\s+", "");
        for (String[] g : RELATIONS) for (String w : g) if (w.equals(q)) return true;
        return false;
    }

    /** Best match for a person's name (no app aliases), or null. */
    public static App matchName(String spoken, List<App> people) {
        String q = norm(spoken).replaceFirst("^(the|my|to|tu|two|too)\\s+", "").replaceFirst("\\s+(garu|gaaru|ji|sir)$", "");
        if (q.isEmpty()) return null;
        App a = find(q, people);
        if (a != null) return a;
        a = byRelation(q, people);
        if (a != null) return a;
        // Speech engines add stray words ("tu moulali ence"): try the longest run of words that names someone.
        String[] w = q.split(" ");
        for (int len = Math.min(3, w.length - 1); len >= 1; len--)
            for (int i = 0; i + len <= w.length; i++) {
                String part = String.join(" ", java.util.Arrays.copyOfRange(w, i, i + len));
                if (part.length() < 3 || part.matches("(?:to|tu|the|my|and|please|now|call|on|in|ence|hence|sir|anna|garu)")) continue;
                a = find(part, people);
                if (a != null) return a;
            }
        return null;
    }

    private static App find(String q, List<App> apps) {
        String cq = compact(q);
        App best = null; int bestScore = 0;
        for (App a : apps) {
            String l = norm(a.label), cl = compact(a.label);
            int score;
            if (cl.equals(cq)) score = 100;
            else if (l.startsWith(q + " ") || cl.startsWith(cq) && cq.length() >= 4) score = 80;
            else if ((" " + l + " ").contains(" " + q + " ")) score = 70;
            else if (cq.length() >= 5 && cl.contains(cq)) score = 65; // "hotstar" in "JioHotstar"
            else if (similarity(cq, cl) >= 0.8) score = 60;
            else if (soundsAlike(q, l)) score = 50;
            // A one-word name heard slightly wrong ("raavi" for "Ravi Kumar"): close to the label's first word.
            else score = cq.length() >= 4 && !q.contains(" ") && similarity(cq, compact(l.split(" ")[0])) >= 0.8 ? 45 : 0;
            // Prefer shorter labels on ties ("Maps" over "Maps Go").
            if (score > bestScore || score == bestScore && score > 0 && best != null && a.label.length() < best.label.length()) { best = a; bestScore = score; }
        }
        return bestScore > 0 ? best : null;
    }

    /**
     * Speech engines often write a name as a similar-sounding word ("cloud" for Claude,
     * "ravie" for Ravi). Compares the consonant sound of the words; the first word, or all words.
     */
    static boolean soundsAlike(String q, String label) {
        String a = sound(q.replace(" ", ""));
        if (a.length() < 3) return false;
        if (a.equals(sound(label.replace(" ", "")))) return true;
        String first = label.split(" ")[0];
        return !first.equals(label) && a.equals(sound(first));
    }

    /** Rough sound key: first letter, then consonants, with similar sounds merged. */
    static String sound(String w) {
        if (w.isEmpty()) return "";
        w = w.replace("ph", "f").replace("ck", "k").replace("sh", "s").replace("th", "t").replace("gh", "g");
        StringBuilder b = new StringBuilder();
        char prev = 0;
        for (int i = 0; i < w.length(); i++) {
            char c = w.charAt(i);
            switch (c) { case 'c': case 'q': c = 'k'; break; case 'z': c = 's'; break; case 'v': c = 'w'; break; case 'j': c = 'g'; break; default: }
            boolean vowel = "aeiouyh".indexOf(c) >= 0;
            if (i > 0 && vowel) { prev = 0; continue; }
            if (c != prev) b.append(c);
            prev = c;
        }
        return b.toString();
    }

    /** 1 - edit distance / longer length. */
    static double similarity(String a, String b) {
        if (a.isEmpty() || b.isEmpty()) return 0;
        int[] prev = new int[b.length() + 1], cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++)
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
            int[] t = prev; prev = cur; cur = t;
        }
        return 1.0 - (double) prev[b.length()] / Math.max(a.length(), b.length());
    }
}
