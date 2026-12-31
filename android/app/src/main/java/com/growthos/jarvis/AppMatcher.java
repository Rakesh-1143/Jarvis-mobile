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
        /** Contacts only: the kind of number ("mobile", "work", "home", "work mobile", "main", "other"; "" when unknown). */
        public final String kind;
        /** Contacts only: the number the owner set as default for this person. */
        public final boolean primary;
        /** Contacts only: the name in Latin letters when it is saved in another script ("amma" for अम्मा), else null. */
        public final String latin;
        public App(String label, String packageName) { this(label, packageName, "", false, null); }
        public App(String label, String packageName, String kind, boolean primary, String latin) {
            this.label = label; this.packageName = packageName; this.kind = kind == null ? "" : kind; this.primary = primary;
            this.latin = latin == null || latin.isEmpty() ? null : latin;
        }
    }

    /** Spoken words -> common app name. Only used when no installed app matches the words directly. */
    private static final Map<String, String[]> ALIASES = new HashMap<>();
    static {
        alias("whatsapp", "whatsapp", "whats app", "what's app", "what sap", "watsapp", "whatsup", "wats app", "watts app", "whats", "what's", "wats", "watts", "whatapp", "what app");
        alias("youtube", "youtube", "you tube", "yt", "videos", "video app");
        alias("chrome", "chrome", "google chrome", "browser", "internet", "chrome browser");
        alias("play store", "play store", "playstore", "google play", "app store");
        alias("maps", "maps", "google maps", "map");
        alias("gallery", "gallery", "photos", "google photos", "pictures", "screenshots", "my screenshots", "screenshot folder");
        alias("photos", "photos", "gallery", "pictures");
        alias("phone", "phone", "dialer", "dial pad", "calls");
        alias("messages", "messages", "message", "sms", "texts");
        alias("contacts", "contacts", "contact");
        alias("calculator", "calculator", "calc", "calci", "calcy", "calculater");
        alias("camera", "camera");
        alias("settings", "settings", "setting", "phone settings", "mobile settings", "system settings", "phone setting", "mobile setting");
        alias("gmail", "gmail", "g mail", "email", "mail");
        alias("instagram", "instagram", "insta");
        alias("facebook", "facebook", "fb");
        alias("clock", "clock", "alarm", "alarms");
        alias("files", "files", "file manager", "files by google", "my files", "recent files", "my recent files", "my documents", "documents");
        alias("claude", "claude", "cloud", "claud", "clawed", "cloude", "clod", "claude ai", "cloud ai");
        alias("carrom pool", "carrom", "carrom pool", "carrom board"); alias("remini", "remini"); alias("teams", "teams", "microsoft teams"); // not Chrome, Gemini and Themes, which only sound like them
        ALIASES.put(norm("google news"), new String[]{"google news", "news"});
        alias("chatgpt", "chatgpt", "chat gpt", "chat gbt", "chat gpd");
        alias("yt music", "youtube music", "you tube music", "yt music");
        alias("prime video", "amazon prime", "prime video", "amazon prime video", "prime");
        // Google Pay is labelled "Google Pay" on some phones and "GPay" on others: try both names.
        ALIASES.put(norm("g pay"), new String[]{"google pay", "gpay"});
        ALIASES.put(norm("gpay"), new String[]{"google pay", "gpay"});
        ALIASES.put(norm("google pay"), new String[]{"google pay", "gpay"});
        ALIASES.put(norm("tez"), new String[]{"google pay", "gpay"});
    }
    /** Spoken words -> package, learned from use (see Learning). Checked first: the owner's own words win. */
    static volatile Map<String, String> learned = java.util.Collections.emptyMap();

    private static void alias(String target, String... spoken) { for (String s : spoken) ALIASES.put(norm(s), new String[]{target}); }

    /** Lowercase, no accents, no punctuation, single spaces. */
    public static String norm(String s) {
        if (s == null) return "";
        // Matching a name scores every app and contact label several times per command: remembered results and
        // ready-made patterns keep that from compiling thousands of regular expressions before Jarvis can answer.
        String done = Norms.DONE.get(s);
        if (done != null) return done;
        String n = ascii(s) ? s : Norms.MARKS.matcher(Normalizer.normalize(s, Normalizer.Form.NFD)).replaceAll("");
        String out = Norms.NOT_WORD.matcher(n.toLowerCase(Locale.ROOT).replace("'", "")).replaceAll(" ").trim();
        if (Norms.DONE.size() >= NORMED_MAX) Norms.DONE.clear();
        Norms.DONE.put(s, out);
        return out;
    }

    /** In their own class so they are ready when the name list above (built at class load) calls norm(). */
    private static final class Norms {
        static final java.util.regex.Pattern MARKS = java.util.regex.Pattern.compile("\\p{M}+");
        static final java.util.regex.Pattern NOT_WORD = java.util.regex.Pattern.compile("[^a-z0-9]+");
        /** Labels and spoken words already normalised (bounded: cleared when full). */
        static final java.util.Map<String, String> DONE = new java.util.concurrent.ConcurrentHashMap<>();
    }
    static final int NORMED_MAX = 5000;

    /** Plain ASCII text has no accents for the Unicode decomposition to take off. */
    private static boolean ascii(String s) {
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) > 0x7f) return false;
        return true;
    }

    private static String compact(String s) { return norm(s).replace(" ", ""); }

    /** The spoken app words as {@link #match} looks them up: no "the"/"my" before, no "app" after. */
    static String key(String spoken) {
        return norm(spoken).replaceFirst("^(the|my)\\s+", "").replaceFirst("\\s+(app|application)$", "");
    }

    /** Best match, or null when nothing is close enough. */
    public static App match(String spoken, List<App> apps) {
        String q = key(spoken);
        if (q.isEmpty()) return null;
        String pkg = learned.get(q);
        if (pkg != null) for (App a : apps) if (a.packageName.equals(pkg)) {
            // Learned "cloud" = Clock once, but "cloud" is Claude's known name and Claude is installed: Claude wins, and
            // the wrong entry is dropped (see takeContradicted). Learned words that aren't a known name keep winning.
            App alias = aliasInstead(q, a, apps);
            if (alias == null) return a;
            CONTRADICTED.add(q);
            return alias;
        }
        App a = matchWords(q, spoken, apps);
        // "open cloud" with no Claude installed: never the Clock picked only because it sounds a bit like it.
        return wrongForAlias(q, a) ? null : a;
    }

    /** The app these words name with nothing else said. "save ho gaya" and "come here" only sound a bit like Swiggy and Camera. */
    static App bareName(String spoken, List<App> apps) {
        App a = match(spoken, apps);
        String q = key(spoken);
        return a == null || learned.containsKey(q) || scoreApp(q, a) >= FUZZY || q.split(" ").length < 3 && !q.endsWith(" here") ? a : null;
    }

    /**
     * The words are a known nickname of one app ("cloud" = Claude), and this app is not that app and was found only by
     * a sound-alike or spelling score (no exact, prefix or whole-word match): it must not be opened for these words.
     */
    static boolean wrongForAlias(String q, App a) {
        String[] alias = q == null ? null : ALIASES.get(q);
        if (alias == null || a == null || scoreApp(q, a) >= FUZZY) return false;
        for (String n : alias) if (scoreApp(n, a) >= FUZZY) return false;
        return true;
    }

    /** Learned words that contradicted the installed app their known name means; the caller forgets them. */
    private static final java.util.Set<String> CONTRADICTED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** The learned words to forget now (each once): see {@link #match}. */
    static java.util.List<String> takeContradicted() {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (java.util.Iterator<String> it = CONTRADICTED.iterator(); it.hasNext(); ) { out.add(it.next()); it.remove(); }
        return out;
    }

    /**
     * The installed app these words are a known name of ("cloud" = Claude), when the learned app is another one that
     * only sounds like the words (the Clock: a mishearing that was learned), else null. A learned app that sounds
     * nothing like the words ("browser" = Firefox, taught on purpose) is kept.
     */
    static App aliasInstead(String q, App learnedApp, List<App> apps) {
        String[] alias = ALIASES.get(q);
        if (alias == null || learnedApp == null || apps == null) return null;
        for (String n : alias) if (scoreApp(n, learnedApp) >= FUZZY) return null; // the learned app is that app
        if (scoreApp(q, learnedApp) >= FUZZY || !AppChoice.soundAlike(q, learnedApp.label)) return null;
        for (String n : alias) for (App named : apps)
            if (scoreApp(n, named) >= FUZZY && !named.packageName.equals(learnedApp.packageName) && !offLimits(named)) return named;
        return null;
    }

    /** Known nickname whose app is not installed ("cloud" with no Claude): Jarvis says it's not installed, no guessing. */
    static boolean aliasMissing(String spoken, List<App> apps) {
        String q = key(spoken);
        String[] alias = ALIASES.get(q);
        if (alias == null || apps == null || learned.containsKey(q)) return false;
        for (String n : alias) for (App a : apps) if (scoreApp(n, a) >= FUZZY) return false;
        return true;
    }

    /** These words really name this app: learned, an exact/prefix/whole-word match, or a nickname of it (no sound-alike). */
    static boolean names(String spoken, App a) {
        String q = key(spoken);
        if (a == null || q.isEmpty()) return false;
        if (a.packageName.equals(learned.get(q)) || scoreApp(q, a) >= FUZZY) return true;
        String[] alias = ALIASES.get(q);
        if (alias != null) for (String n : alias) if (scoreApp(n, a) >= FUZZY) return true;
        return false;
    }

    private static App matchWords(String q, String spoken, List<App> apps) {
        String[] alias = ALIASES.get(q);
        App best;
        // A short nickname means its usual app first: "yt" is YouTube, not "YT Music".
        if (alias != null && q.length() <= 3 && (best = findAny(alias, apps)) != null) return best;
        best = find(q, apps);
        // A known nickname beats a name that only sounds a bit like it: "calci" is the Calculator, not the Clock.
        // (Never for a money or password app: those are found exactly as before.)
        if (best != null && alias != null && scoreApp(q, best) < FUZZY) {
            App named = exactAlias(alias, apps);
            if (named != null && !offLimits(named)) return named;
        }
        if (best != null) return best;
        if (alias != null && (best = findAny(alias, apps)) != null) return best;
        // Second tries: "my jio" (MyJio: "my" is part of the name), "zee five" (ZEE5),
        // "google keep" / "microsoft teams" (labels often leave the company out: "Keep Notes", "Teams").
        String full = norm(spoken).replaceFirst("\\s+(app|application)$", "");
        String[] tries = {full, Spoken.numbers(q), q.replaceFirst("^(?:google|microsoft|samsung|oneplus|jio|apple)\\s+(?=\\S)", "")};
        for (String t : tries) {
            if (t.isEmpty() || t.equals(q)) continue;
            if ((best = find(t, apps)) != null) return best;
            alias = ALIASES.get(t);
            if (alias != null && (best = findAny(alias, apps)) != null) return best;
        }
        return null;
    }

    /**
     * The app for words the owner said to open one: {@link #match}, and when that finds nothing, {@link #tolerant}.
     * Used where a spoken or typed "open ..." picks the app; other callers keep the exact look-up.
     */
    public static App matchSpoken(String spoken, List<App> apps) {
        App a = match(spoken, apps);
        return a != null ? a : tolerant(spoken, apps);
    }

    /** Words that only describe the app after its name: "ola cabs", "spotify music", "chrome browser". */
    private static final java.util.regex.Pattern DESCRIBES = java.util.regex.Pattern.compile("\\s+(?:cabs?|taxi|music|songs?|browser|messenger|shopping|online|india|lite|application|app)$");
    /**
     * Money and password apps, by label or package (as {@code WhatsAppSender.blocked} and {@code payApp} keep them
     * off-limits), and words that ask for one: a tolerant guess never lands on one, never starts from one.
     */
    private static final java.util.regex.Pattern OFF_LIMITS = java.util.regex.Pattern.compile("(?i).*(?:bank|upi|pay|(?:phone|fone|g|google)\\s*pe\\b|paisa|paytm|phonepe|wallet|mobikwik|freecharge|bhim|npci"
            + "|dreamplug|\\bcred\\b|yono|sbi|hdfc|icici|axis|kotak|zerodha|kite|groww|upstox|angel|trading|finance|loan|insurance|money|cash|credit|debit|card"
            + "|authenticator|password|passcode|keepass|bitwarden|1password|lastpass|vault|wallet).*");

    static boolean offLimits(App a) { return a == null || OFF_LIMITS.matcher(a.label).matches() || OFF_LIMITS.matcher(a.packageName).matches(); }

    /**
     * Speech slips the exact look-up misses, or null: a describing word after the name ("ola cabs" = Ola), a misheard
     * "google" before it ("goggle maps" = Maps), or one installed app clearly closest in spelling or sound, a letter or two
     * off ("settigns", "fone"). Only when exactly one app is clearly best; never a money or password app, and nothing at
     * all for words about money or passwords ("phone pay", "g pay" are found by {@link #match} exactly as before).
     */
    static App tolerant(String spoken, List<App> apps) {
        String q = norm(spoken).replaceFirst("^(the|my)\\s+", "").replaceFirst("\\s+(app|application)$", "");
        if (q.isEmpty() || apps == null || OFF_LIMITS.matcher(q).matches()) return null;
        // A name Jarvis knows for one app ("cloud" = Claude) that match() didn't find is not installed: never guess
        // another app that only looks like the word ("cloud" opened the Clock).
        if (ALIASES.containsKey(q)) return null;
        String[] w = q.split(" ");
        java.util.List<String> tries = new java.util.ArrayList<>();
        String shorter = DESCRIBES.matcher(q).replaceFirst("");
        if (!shorter.equals(q) && !shorter.isEmpty()) tries.add(shorter);
        if (w.length >= 2 && !w[0].equals("google") && similarity(w[0], "google") >= 0.66) {
            String rest = q.substring(w[0].length() + 1);
            tries.add("google " + rest);
            tries.add(rest);
        }
        for (String t : tries) {
            App a = match(t, apps);
            if (a != null && !offLimits(a) && !wrongForAlias(q, a)) return a;
        }
        App a = closest(q, apps);
        return wrongForAlias(q, a) ? null : a;
    }

    /** The one app whose name is clearly closest in spelling or sound (a letter or two off), or null. */
    private static App closest(String q, List<App> apps) {
        String cq = q.replace(" ", "");
        if (cq.length() < 4) return null;
        App best = null;
        double top = 0, second = 0;
        for (App a : apps) {
            if (offLimits(a)) continue;
            String cl = compact(a.label);
            double sim = Math.max(similarity(cq, cl), similarity(NameSuggest.sound(cq), NameSuggest.sound(cl)));
            if (sim > top) { second = top; top = sim; best = a; } else if (sim > second) second = sim;
        }
        return best != null && top >= 0.75 && top - second >= 0.1 ? best : null;
    }

    /** An installed app whose label really is one of these names (no fuzzy guess), or null. */
    private static App exactAlias(String[] names, List<App> apps) {
        for (String n : names) for (App a : apps) if (scoreApp(n, a) >= 80) return a;
        return null;
    }

    /** Is this a common app name Jarvis knows ("youtube", "insta", "g pay")? For wordings like "go to youtube". */
    static boolean isKnownApp(String spoken) {
        String q = norm(spoken);
        return !q.isEmpty() && (ALIASES.containsKey(q) || learned.containsKey(q));
    }

    private static App findAny(String[] names, List<App> apps) {
        for (String n : names) { App a = find(n, apps); if (a != null) return a; }
        return null;
    }

    /**
     * Family and other words people save contacts under, English and Telugu. "Call mom" finds "Amma ❤️",
     * "call nanna" finds "Dad". Groups are tried in order, so the elder sibling comes first for "brother".
     */
    private static final String[][] RELATIONS = {
            {"amma", "ama", "mom", "mummy", "mommy", "mother", "mum", "maa", "ammi", "mamma", "mother dear"},
            {"nanna", "dad", "daddy", "papa", "father", "appa", "abba", "pappa", "nannagaru"},
            {"wife", "wifey", "bharya", "pellam", "my love"},
            {"husband", "hubby", "bhartha", "aayana"},
            {"anna", "ana", "annayya", "brother", "bro", "elder brother"},
            {"thammudu", "tammudu", "brother", "bro", "younger brother"},
            {"akka", "aka", "sister", "sis", "elder sister"},
            {"chelli", "chellelu", "sister", "sis", "younger sister"},
            {"ammamma", "nannamma", "grandma", "granny", "grandmother", "avva", "bamma"},
            {"thatha", "tata", "taata", "grandpa", "grandfather"},
            {"bava", "brother in law"}, {"vadina", "vodina", "sister in law"},
            {"mavayya", "babai", "uncle"}, {"atta", "attayya", "pinni", "peddamma", "aunty", "auntie", "aunt"},
            {"dr", "doctor"}, {"boss", "manager", "sir"}};

    /** Facts the user asked Jarvis to remember, kept fresh by Contacts; only "my wife's name is Priya" style lines are used. */
    static volatile List<String> remembered = java.util.Collections.emptyList();
    private static final java.util.regex.Pattern NAMED = java.util.regex.Pattern.compile("^(?:my|our)\\s+(.+?)(?:'s|s)?\\s+name\\s+is\\s+([\\p{L} .]{2,40})$");

    /** "call my wife" with no contact saved as wife: the name the user told Jarvis to remember, matched exactly enough. */
    private static App byRemembered(String q, List<App> people) {
        if (!isRelation(q)) return null;
        for (String[] group : RELATIONS) {
            if (!java.util.Arrays.asList(group).contains(q)) continue;
            for (String fact : remembered) {
                java.util.regex.Matcher m = NAMED.matcher(norm(fact));
                if (!m.matches()) continue;
                String rel = m.group(1).trim();
                if (!java.util.Arrays.asList(group).contains(rel) && !java.util.Arrays.asList(group).contains(rel + "s")) continue;
                String name = m.group(2).trim();
                App a = find(name, people);
                if (a != null && scoreApp(name, a) >= 80) return a;
            }
        }
        return null;
    }

    /** Contact saved under a family word that means what was said, or null. Whole words only, never fuzzy. */
    private static App byRelation(String q, List<App> people) {
        for (String[] group : RELATIONS) {
            if (!java.util.Arrays.asList(group).contains(q)) continue;
            for (String word : group)
                for (App p : people)
                    if ((" " + norm(p.label) + " ").contains(" " + word + " ") || p.latin != null && (" " + norm(p.latin) + " ").contains(" " + word + " ")) return p;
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

    /** "amma", "my wife", "dad": a family or relation word rather than a name. */
    static boolean isRelationWord(String person) { return person != null && isRelation(person); }

    private static boolean isRelation(String person) {
        String q = norm(person).replaceFirst("^(the|my)\\s+", "");
        for (String[] g : RELATIONS) for (String w : g) if (w.equals(q)) return true;
        return false;
    }

    /**
     * Best match for a person's name (no app aliases), or null. "amma mobile", "ravi's work number": the person's number
     * of that kind; otherwise the number set as default, then a mobile number, then the first one saved.
     */
    public static App matchName(String spoken, List<App> people) {
        String[] k = splitKind(spoken);
        App whole = matchPlain(spoken, people);
        // A contact really saved as "Priya Office" keeps its own entry.
        if (k == null || whole != null && scoreApp(cleanName(spoken), whole) == 100) return whole == null ? null : bestNumber(whole, people, "");
        App a = matchPlain(k[0], people);
        return a != null ? bestNumber(a, people, k[1]) : whole == null ? null : bestNumber(whole, people, "");
    }

    private static final java.util.regex.Pattern KIND = java.util.regex.Pattern.compile(
            "^(.+?)\\s+(?:(?:on|at)\\s+(?:his|her|their|the)\\s+)?(mobile|cell|cellphone|cell phone|work|office|home|landline)(?:\\s+(?:number|no|phone))?$");

    /** "amma mobile" / "ravi's office number" → {"amma", "mobile"}, {"ravi", "work"}; null when no kind is named. */
    static String[] splitKind(String spoken) {
        if (spoken == null) return null;
        String t = norm(spoken.replaceAll("(?i)(\\p{L})['\u2019]s\\b", "$1"));
        java.util.regex.Matcher m = KIND.matcher(t);
        if (!m.matches() || m.group(1).trim().matches("(?:my|the|his|her|their|to|call)?")) return null;
        String w = m.group(2);
        return new String[]{m.group(1).trim(), w.startsWith("cell") || w.equals("mobile") ? "mobile" : w.equals("office") || w.equals("work") ? "work" : "home"};
    }

    /**
     * Among the numbers saved for the same person as {@code a}: the one of the kind asked for, else the default number,
     * else a mobile number, else {@code a} itself (the first one saved).
     */
    static App bestNumber(App a, List<App> people, String kind) {
        App best = a; int bestRank = rank(a, kind);
        String who = person(a);
        for (App p : people) if (p != a && person(p).equals(who) && rank(p, kind) > bestRank) { best = p; bestRank = rank(p, kind); }
        return best;
    }

    private static int rank(App p, String kind) {
        return (!kind.isEmpty() && p.kind.contains(kind) ? 8 : 0) + (p.primary ? 4 : 0) + ("mobile".equals(p.kind) ? 2 : p.kind.contains("mobile") ? 1 : 0);
    }

    /** One person's entries share this (any script; "Suresh" and "suresh" are one person). */
    private static String person(App a) { return a.label == null ? "" : a.label.trim().toLowerCase(Locale.ROOT); }

    private static String cleanName(String spoken) {
        return norm(spoken).replaceFirst("^(the|my|to|tu|two|too)\\s+", "").replaceFirst("\\s+(garu|gaaru|ji|sir)$", "");
    }

    /** How well q names this entry, by its label or by its Latin spelling. */
    static int scoreApp(String q, App a) {
        int s = score(q, a.label);
        return a.latin == null || s == 100 ? s : Math.max(s, score(q, a.latin));
    }

    private static App matchPlain(String spoken, List<App> people) {
        String q = norm(spoken).replaceFirst("^(the|my|to|tu|two|too)\\s+", "").replaceFirst("\\s+(garu|gaaru|ji|sir)$", "");
        if (q.isEmpty()) return null;
        String[] kin = SomeonesKin.of(spoken);
        if (kin != null && (kin[2] != null || find(kin[0], people) != null)) return SomeonesKin.find(kin, RELATIONS, people);
        App a = find(q, people);
        if (a != null) return a;
        a = byRelation(q, people);
        if (a != null) return a;
        a = byRemembered(q, people);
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
        // Last: a one-word name heard with a speech slip ("rahool" for Rahul, "puja" for Pooja), only when one person
        // is clearly closest; two about as close are asked about by sameNameChoices instead.
        List<App> bySound = soundChoices(q, people);
        return bySound.size() == 1 && soundPick(q, bySound.get(0)) ? bySound.get(0) : null;
    }

    /**
     * A sound guess goes straight through only when it is more than a shared start: "priyanka" with only Priya saved, or
     * "rameshwar" with only Ramesh, sound exactly {@link #SOUND_MIN} alike (one name begins the other) but are other
     * people, so Jarvis offers the name ("did you mean Priya?") instead of calling or messaging them.
     */
    static boolean soundPick(String q, App a) {
        double c = NameSuggest.closeness(q, a.label);
        if (a.latin != null) c = Math.max(c, NameSuggest.closeness(q, a.latin));
        return c > SOUND_MIN;
    }

    /** How close a one-word name must sound to a contact to count as that contact, and how far ahead of the next. */
    static final double SOUND_MIN = 0.85, SOUND_GAP = 0.1, SAME_SOUND = 0.97; // a first name alone that sounds the same scores 0.98

    /**
     * Contacts (one entry per person) whose name, folded to how it sounds in Indian English ({@link NameSuggest#sound}),
     * is within {@link #SOUND_GAP} of the closest, which must reach {@link #SOUND_MIN}; best first, at most 3. Empty when
     * nobody is that close or the words are more than one word. Only for names nothing else matched. Three letters are
     * too few to guess with, so they must sound the same: "abu" is Abbu, never Anu.
     */
    static List<App> soundChoices(String q, List<App> people) {
        List<App> out = new java.util.ArrayList<>();
        if (q == null || people == null || q.contains(" ") || q.length() < 3 || isRelation(q)) return out;
        final double least = q.length() < 4 ? SAME_SOUND : SOUND_MIN;
        java.util.Map<String, App> byPerson = new java.util.LinkedHashMap<>();
        java.util.Map<String, Double> how = new java.util.HashMap<>();
        for (App a : people) {
            double c = NameSuggest.closeness(q, a.label);
            if (a.latin != null) c = Math.max(c, NameSuggest.closeness(q, a.latin));
            String who = person(a);
            if (c > 0 && (!how.containsKey(who) || how.get(who) < c)) { how.put(who, c); byPerson.put(who, a); }
        }
        if (how.isEmpty()) return out;
        double top = java.util.Collections.max(how.values());
        if (top < least) return out;
        List<String> keys = new java.util.ArrayList<>(how.keySet());
        keys.sort((x, y) -> Double.compare(how.get(y), how.get(x)));
        for (String k : keys) if (how.get(k) >= least && top - how.get(k) < SOUND_GAP && out.size() < 3) out.add(bestNumber(byPerson.get(k), people, ""));
        return out;
    }

    private static App find(String q, List<App> apps) {
        App best = null; int bestScore = 0;
        for (App a : apps) {
            int score = scoreApp(q, a);
            // Prefer shorter labels on ties ("Maps" over "Maps Go").
            if (score > bestScore || score == bestScore && score > 0 && best != null && a.label.length() < best.label.length()) { best = a; bestScore = score; }
        }
        return bestScore > 0 ? best : null;
    }

    /** How well the spoken words q (already normalised) name this label: 100 exact, 0 not at all. */
    private static int score(String q, String label) {
        String cq = compact(q), l = norm(label), cl = compact(label);
        if (cl.equals(cq)) return 100;
        if (l.startsWith(q + " ") || cl.startsWith(cq) && cq.length() >= 4) return 80;
        if ((" " + l + " ").contains(" " + q + " ")) return 70;
        if (cq.length() >= 5 && cl.contains(cq)) return 65; // "hotstar" in "JioHotstar"
        if (similarity(cq, cl) >= 0.8) return 60;
        if (soundsAlike(q, l)) return 50;
        // A one-word name heard slightly wrong ("raavi" for "Ravi Kumar"): close to the label's first word.
        return cq.length() >= 4 && !q.contains(" ") && similarity(cq, compact(l.split(" ")[0])) >= 0.8 ? 45 : 0;
    }

    /**
     * Every contact that fits the spoken name equally well, when more than one does and none is an exact match:
     * "Ravi" with "Ravi Kumar" and "Ravi Teja" saved gives both, so Jarvis asks which one instead of picking the
     * shorter name. An empty list means the name is clear (or matches nobody): use {@link #matchName}.
     * At most 3, best first.
     */
    public static List<App> sameNameChoices(String spoken, List<App> people) {
        List<App> out = new java.util.ArrayList<>();
        if (spoken == null || people == null) return out;
        String q = cleanName(spoken), kind = "";
        String[] k = splitKind(spoken);
        if (k != null) {
            boolean exact = false;
            for (App a : people) exact |= scoreApp(q, a) == 100;
            if (!exact) { q = cleanName(k[0]); kind = k[1]; }
        }
        if (q.isEmpty() || isRelation(q)) return out;
        int best = 0;
        for (App a : people) best = Math.max(best, scoreApp(q, a));
        if (best == 0) { // nothing spelled like it: two names that sound about as close ("ravee": Ravi Kumar or Ravi Teja) are asked about
            List<App> bySound = soundChoices(q, people);
            return bySound.size() >= 2 ? bySound : out;
        }
        if (best == 100) return out;
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (App a : people) {
            // The same person saved twice (two numbers, one name) is no real choice: offer their best number once.
            if (scoreApp(q, a) == best && seen.add(person(a))) out.add(bestNumber(a, people, kind));
        }
        if (out.size() < 2) {
            out.clear();
            return best < FUZZY ? closeChoices(q, kind, people) : out;
        }
        out.sort((x, y) -> Integer.compare(x.label.length(), y.label.length()));
        return out.size() > 3 ? new java.util.ArrayList<>(out.subList(0, 3)) : out;
    }

    /** Scores below this only mean "spelled or sounding a bit like it" (no exact, prefix or whole-word match). */
    static final int FUZZY = 65;
    /** Two misheard-name guesses this close in how they sound are a coin toss: ask rather than ring the wrong person. */
    static final double CLOSE_GAP = 0.05;

    /**
     * No contact really has the spoken name, only names that sound a bit like it, and two or more sound about as
     * close: "call rajesh" with Rakesh and Ramesh Babu saved gives both (best first), so Jarvis asks "did you mean"
     * instead of calling Rakesh. Empty when one is clearly closer: that one goes straight through.
     */
    private static List<App> closeChoices(String q, String kind, List<App> people) {
        java.util.Map<String, App> byPerson = new java.util.LinkedHashMap<>();
        java.util.Map<String, Double> how = new java.util.HashMap<>();
        for (App a : people) {
            if (scoreApp(q, a) == 0) continue;
            double c = NameSuggest.closeness(q, a.label);
            if (a.latin != null) c = Math.max(c, NameSuggest.closeness(q, a.latin));
            String who = person(a);
            if (c > 0 && (!how.containsKey(who) || how.get(who) < c)) { how.put(who, c); byPerson.put(who, a); }
        }
        List<App> out = new java.util.ArrayList<>();
        if (how.size() < 2) return out;
        double top = java.util.Collections.max(how.values());
        List<String> keys = new java.util.ArrayList<>(how.keySet());
        keys.sort((x, y) -> Double.compare(how.get(y), how.get(x)));
        for (String k : keys) if (top - how.get(k) < CLOSE_GAP && out.size() < 3) out.add(bestNumber(byPerson.get(k), people, kind));
        if (out.size() < 2) out.clear();
        return out;
    }

    /** "Boss, I have 2 contacts called Ravi: Ravi Kumar or Ravi Teja? Say the name, or first or second." */
    static String whichOne(String spoken, List<App> choices) {
        if (!choices.isEmpty() && notNamed(spoken, choices)) {
            // Only look-alikes ("rajesh": Rakesh or Ramesh Babu): saying "2 contacts called rajesh" would be wrong.
            List<String> labels = new java.util.ArrayList<>();
            for (App a : choices) labels.add(a.label);
            return NameSuggest.ask(spoken.trim(), labels);
        }
        StringBuilder b = new StringBuilder("Boss, I have ").append(choices.size()).append(" contacts called ").append(spoken.trim()).append(": ");
        for (int i = 0; i < choices.size(); i++) b.append(i == 0 ? "" : i == choices.size() - 1 ? " or " : ", ").append(choices.get(i).label);
        return b.append("? Say the name, or say ").append(choices.size() == 2 ? "first or second." : "first, second or third.").toString();
    }

    /** True when none of the choices really carries the spoken name (each only spelled or sounding like it). */
    static boolean notNamed(String spoken, List<App> choices) {
        if (spoken == null) return false;
        String q = cleanName(spoken);
        String[] k = splitKind(spoken);
        String q2 = k == null ? q : cleanName(k[0]);
        for (App a : choices) if (scoreApp(q, a) >= FUZZY || scoreApp(q2, a) >= FUZZY) return false;
        return true;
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
        w = w.replace("x", "ks").replace("ph", "f").replace("ck", "k").replace("sh", "s").replace("th", "t").replace("gh", "g");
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
