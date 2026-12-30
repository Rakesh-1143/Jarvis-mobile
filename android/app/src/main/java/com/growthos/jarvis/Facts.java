package com.growthos.jarvis;

import android.content.Context;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.ref.SoftReference;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What Jarvis knows by itself, with no internet and no key: capitals and currencies, India's states, full forms,
 * records, inventors, world cups, the body, space, first aid (assets/facts.txt). A question is turned into its key: the
 * words that matter, in Hindi, Telugu or English, in one fixed order ({@link #key}). An answer is given only when the
 * key fits exactly, so "who is the president of india's wife" never gets the president. What can change carries its
 * date and is said only when it can't be looked up. Plain Java (FactsTest); only {@link #get} needs the phone.
 */
final class Facts {
    /** An answer; stable = it doesn't change, so it is right without a look-up. */
    static final class Fact {
        final String words;
        final boolean stable;
        /** The answer holds until the end of this month (year * 100 + month), 0 = for good: "the next world cup". */
        int until;
        Fact(String words, boolean stable) { this.words = words; this.stable = stable; }
    }

    /** One competition: year -> winner. */
    private static final class Cup {
        final String name;
        final Map<Integer, String> won = new LinkedHashMap<>();
        Cup(String name) { this.name = name; }
        int last() { int l = 0; for (int y : won.keySet()) l = Math.max(l, y); return l; }
    }

    /** One person: born and died as {year, month, day}. */
    private static final class Person {
        String name, where;
        int[] born, died;
    }

    /** Office holders and populations in the list were checked in this month. */
    static final String AS_OF = "As of December 2026, ";

    private final Map<String, Fact> facts = new HashMap<>();
    /** "What is gst", when nothing better explains it. */
    private final Map<String, Fact> shorts = new HashMap<>();
    private final Map<String, Cup> cups = new HashMap<>();
    private final Map<String, Person> people = new HashMap<>();

    private static volatile SoftReference<Facts> kept = new SoftReference<>(null);

    /** The facts, read once from the app's file (about a tenth of a second) and kept while memory allows. */
    static Facts get(Context c) {
        Facts f = kept.get();
        if (f != null) return f;
        synchronized (Facts.class) {
            if ((f = kept.get()) != null) return f;
            f = new Facts();
            try (InputStream in = c.getAssets().open("facts.txt")) { f.read(in); }
            catch (IOException e) { ErrorLog.ignored("Facts.get", e); }
            kept = new SoftReference<>(f);
            return f;
        }
    }

    // ---------- reading the list ----------

    Facts read(InputStream in) throws IOException {
        String part = "";
        BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        for (String l; (l = r.readLine()) != null; ) {
            if (l.isEmpty() || l.startsWith("#")) continue;
            if (l.startsWith("[")) { part = l.substring(1, l.indexOf(']')); continue; }
            switch (part) {
                case "country": country(l.split("\\|", -1)); break;
                case "state": state(l.split("\\|", -1)); break;
                case "won": cup(l); break;
                case "born": person(l.split("\\|", -1)); break;
                case "full": full(l.split("\\|", -1)); break;
                case "element": elements(l); break;
                case "now": line(l, AS_OF, ".", false); break;
                case "is": line(l, "", "", false); break;
                default: line(l, "", "", true);
            }
        }
        return this;
    }

    private void put(String question, String words, boolean stable) {
        String k = plainKey(question);
        if (!k.isEmpty() && !facts.containsKey(k)) facts.put(k, new Fact(words, stable));
    }

    private static final Pattern UNTIL = Pattern.compile(" \\{(\\d{4})-(\\d{2})\\}$");

    /** One line of the list. A sure fact also replaces what a table said ("Chandigarh" is the capital of two states). */
    private void line(String l, String before, String after, boolean stable) {
        int eq = l.indexOf('=');
        String words = l.substring(eq + 1);
        Matcher m = UNTIL.matcher(words);
        Fact f = new Fact(before + m.replaceFirst("") + after, stable);
        if (m.reset().find()) f.until = Integer.parseInt(m.group(1)) * 100 + Integer.parseInt(m.group(2));
        for (String q : l.substring(0, eq).split(";")) {
            String k = plainKey(q);
            if (stable) facts.put(k, f); else if (!facts.containsKey(k)) facts.put(k, f);
        }
    }

    /** "Sri Lanka=ceylon" -> its names, the first one as it is said. */
    private static String[] names(String field) {
        String[] p = field.split("=");
        return p.length == 1 ? new String[]{p[0]} : (p[0] + "," + p[1]).split(",");
    }

    private static String end(String s) { return s.endsWith(".") ? s : s + "."; }

    private static String the(String name) { return name.startsWith("the ") ? "The " + name.substring(4) : name; }

    private void country(String[] p) {
        String[] names = names(p[0]);
        String n = names[0], capital = p[1].startsWith("!") ? p[1].substring(1) : end("The capital of " + n + " is " + p[1]);
        String city = p[1].startsWith("!") ? "" : p[1].split("[;.,]")[0];
        for (String x : names) {
            put("capital " + x, capital, true);
            put("currency " + x, "The currency of " + n + " is the " + p[2] + ".", true);
            put("continent " + x, the(n) + " is in " + p[3] + ".", true);
            put("where " + x, the(n) + " is in " + p[3] + "." + (p[1].startsWith("!") ? "" : " " + end("Its capital is " + p[1])), true);
        }
        if (city.isEmpty() || plainKey(city).equals(plainKey(n))) return;
        String of = city + " is the capital of " + n + ".";
        put(city + " capital country", of, true);
        put("which country " + city, of, true);
        if (!SAME_NAME.contains(city)) put("where " + city, of, true);
        put(city + " capital", of, true);
    }

    /** Capitals that share their name with a better known place. */
    private static final Set<String> SAME_NAME = new HashSet<>(Arrays.asList("Victoria", "San Jose", "Georgetown", "Kingston", "Male", "Saint John's", "Saint George's", "Santiago", "Kingstown"));

    private void state(String[] p) {
        String[] names = names(p[0]);
        String n = names[0];
        for (String x : names) {
            put("capital " + x, "The capital of " + n + " is " + p[1] + ".", true);
            put("language " + x, p[2].contains(" is the official") ? "In " + n + ", " + p[2] + "." : "The main language of " + n + " is " + p[2] + ".", true);
            if (p.length > 3 && !p[3].isEmpty()) put("chiefminister " + x, AS_OF + p[3] + " is the chief minister of " + n + ".", false);
        }
        String city = p[1].split("[;,]")[0];
        if (city.contains(" in ") || plainKey(city).equals(plainKey(n))) return;
        put(city + " capital state", city + " is the capital of " + n + ".", true);
        put(city + " capital", city + " is the capital of " + n + ".", true);
        put("which state " + city, city + " is in " + n + ". It is the capital.", true);
        put("where " + city, city + " is the capital of " + n + ".", true);
    }

    private void full(String[] p) {
        for (String x : p[0].split(";")) {
            String words = p[1].startsWith("nothing") ? x + " stands for " + p[1] + "." : x + " stands for " + p[1] + ".";
            put("fullform " + x, words, true);
            shorts.put(x.toLowerCase(Locale.ROOT), new Fact(words, false));
        }
    }

    private void elements(String l) {
        String[] all = l.split(",");
        for (int i = 0; i < all.length; i++) {
            int s = all[i].lastIndexOf(' ');
            String name = all[i].substring(0, s), sign = all[i].substring(s + 1), spelled = String.join(" ", sign.toUpperCase(Locale.ROOT).split(""));
            String words = "The symbol of " + name.toLowerCase(Locale.ROOT) + " is " + spelled + (sign.length() > 1 ? ", with a small " + sign.substring(1) : "") + ". Its atomic number is " + (i + 1) + ".";
            for (String q : new String[]{"symbol ", "atomicnumber ", "formula ", "atomic symbol "}) put(q + name, words, true);
            put("which element symbol " + sign, sign + " is the symbol of " + name.toLowerCase(Locale.ROOT) + ".", true);
            put("which element atomicnumber " + (i + 1), name + " has the atomic number " + (i + 1) + ".", true);
        }
    }

    private void cup(String l) {
        int eq = l.indexOf('=');
        String[] names = l.substring(0, eq).split(";");
        Cup c = new Cup(names[0]);
        for (String w : l.substring(eq + 1).split(",")) c.won.put(Integer.parseInt(w.substring(0, 4)), w.substring(5));
        for (String n : names) cups.put(plainKey(n), c);
    }

    private void person(String[] p) {
        Person x = new Person();
        String[] names = p[0].split(";");
        x.name = names[0]; x.born = date(p[1]); x.where = p[2]; x.died = p[3].isEmpty() ? null : date(p[3]);
        for (String n : names) people.put(plainKey(n), x);
    }

    private static int[] date(String d) { String[] p = d.split("-"); return new int[]{Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2])}; }

    // ---------- the key of a question ----------

    private static final String[][] PHRASES = {
            {"[’'`]s\\b", " "}, {"[’'`]", ""}, {"[^\\p{L}\\p{M}\\p{N}. ]+", " "}, {"\\.(?!\\d)|(?<!\\d)\\.", " "}, {"\\s+", " "},
            {"\\b(?:world|earth) population\\b|\\bpopulation (?:of|in|on) (?:the )?(?:whole |entire )?(?:world|earth|planet)\\b|\\bhow many (?:people|humans)(?: (?:are|live|there|living|alive|now|today))* (?:in|on) (?:the )?(?:whole |entire )?(?:world|earth|planet)\\b|\\b(?:duniya|prapancha\\w*|vishwa) (?:ki |mein |me |lo |yokka )?(?:kitne log|enta mandi|entha mandi|jansankhya|aabadi|abadi|janabha|janaabha)\\b", "worldpopulation"},
            // Hindi and Telugu, as the recognizer writes them
            {"\\b(?:bukhar|bukhaar|jwaram|jvaram|jaram)\\b", "fever"}, {"\\b(?:sir ?dard|sar ?dard|tala ?noppi|thala ?noppi|talanoppi)\\b", "headache"}, {"\\b(?:khansi|khaansi|daggu)\\b", "cough"}, {"\\b(?:zukam|zukaam|jukam|jukaam|sardi|jalubu)\\b", "cold"}, {"\\b(?:pet ?dard|pet mein dard|kadupu ?noppi)\\b", "stomach pain"}, {"\\b(?:kamar ?dard|nadumu ?noppi)\\b", "back pain"}, {"\\b(?:daant ?(?:mein |ka )?dard|dant ?dard|panti ?noppi|pannu ?noppi)\\b", "tooth pain"}, {"\\b(?:vajan|wajan|vazan|baruvu)\\b", "weight"},
            {"\\b(?:mein |me |ke liye |ki |ku |vasthe |vaste |vachinappudu |unte |thaggalante |taggalante |ho to |hone par |ho jaye to )?(?:kya kar(?:na chahiye|e|en|ein|oon|un)|(?:em|emi|yem) (?:cheyali|cheyyali|cheyyaali|chestaru)|ka (?:ilaj|ilaaj|upay)|ke (?:upay|gharelu upay|gharelu nuskhe))\\b", " firstaid "}, {"\\b(?:kaise (?:kam|ghataye|ghatayen|ghataen) ?(?:kare|karen|karein|karun|karna)?|ela (?:thagginchukovali|tagginchukovali|thaggali|taggali))\\b", " how reduce "},
            {"\\b(?:jansankhya|jansankya|aabadi|abadi|janabha|janaabha)\\b", "population"},
            {"\\b(?:sabse|sab se)\\s+(?:bada|badi|bade|barha|bara)\\b", "largest"}, {"\\b(?:sabse|sab se)\\s+(?:chota|choti|chhota|chhoti|chote)\\b", "smallest"}, {"\\b(?:sabse|sab se)\\s+(?:lamba|lambi|lambe)\\b", "longest"},
            {"\\b(?:sabse|sab se)\\s+(?:uncha|unchi|ooncha|oonchi|unche)\\b", "tallest"}, {"\\b(?:sabse|sab se)\\s+(?:tez|tej)\\b", "fastest"}, {"\\b(?:sabse|sab se)\\s+(?:gehra|gehri)\\b", "deepest"}, {"\\b(?:sabse|sab se)\\s+(?:ameer|amir)\\b", "richest"}, {"\\b(?:sabse|sab se)\\s+paas\\b", "nearest"},
            {"\\b(?:athi|ati|chala|anninti kante|andari kante)\\s+(?:pedda|peddadi|peddadaina)\\b|\\b(?:athipedda|atipedda|peddadi)\\b|\\bpedda\\b", "largest"}, {"\\b(?:athi|ati)\\s+(?:chinna|chinnadi)\\b|\\b(?:athichinna|chinnadi)\\b|\\bchinna\\b", "smallest"},
            {"\\b(?:athi|ati)?\\s*(?:podavaina|podugaina|podavu)\\b", "longest"}, {"\\b(?:athi|ati)?\\s*(?:ethaina|ettaina|yettaina|ethu|ettu)\\b", "tallest"}, {"\\b(?:athi|ati)?\\s*(?:lothaina)\\b", "deepest"}, {"\\b(?:athi|ati)?\\s*(?:vegamaina|veganga)\\b", "fastest"},
            {"\\b(?:kitni|kitna|kitne)\\s+(?:door|dur|duri|doori)\\b|\\b(?:entha|enta)\\s+(?:dooram|duram|doorana)(?:\\s+lo)?\\b|\\b(?:entha|enta)\\s+dooramlo\\b", "distance"}, {"\\b(?:kitni|kitna|kitne)\\s+(?:uncha|unchi|oonchi|ooncha|lamba)\\b|\\b(?:entha|enta)\\s+(?:ethu|ettu)\\b", "height"},
            {"\\b(?:kitne|kitni|kitna|enni|yenni|entha mandi)\\b", "count"}, {"\\b(?:vishwa|vishv|prapancha)\\s+(?:yudh|yuddh|yuddham|yudham)\\b", " world war "}, {"\\b(?:duniya|vishwa|vishv|prapancham|prapancha|prapanchamlo|prapanchamlone|lokamlo)\\b", " "},
            {"\\b(?:(?:bharat|bharata|bharath|bharatha) ?(?:desam|desham|desha|desh)|bharath|bharata|bharat|hindustan|indialo)(?:lo)?\\b(?! ratna| rashtra)", "india"}, {"\\b(?:rajdhani|rajadhani|raajdhani)\\b", "capital"}, {"\\b(?:pradhan|pradhana|pradan)\\s*(?:mantri|manthri)\\b|\\bpradhani\\b", "prime minister"},
            {"\\b(?:mukhya|mukya)\\s*(?:mantri|manthri)\\b", "chief minister"}, {"\\b(?:rashtrapati|rashtrapathi|rastrapati|rashtrapti)\\b", "president"}, {"\\b(?:rashtriya|jatiya|jaateeya|jatheeya)\\b", "national"}, {"\\b(?:janwar|pashu|jantuvu|janthuvu)\\b", "animal"}, {"\\bpakshi\\b", "bird"},
            {"\\b(?:phool|pushpam|puvvu)\\b", "flower"}, {"\\b(?:phal|phalam|pandu)\\b", "fruit"}, {"\\b(?:nadi|nadhi)\\b", "river"}, {"\\b(?:pahad|parvat|parvatam|parvatham|shikharam|konda)\\b", "mountain"}, {"\\b(?:jheel|jhil|sarassu)\\b", "lake"},
            {"\\b(?:mahasagar|samudra|samundar|samudram|mahasamudram)\\b", "ocean"}, {"\\b(?:desh|desam|desham)\\b", "country"}, {"\\b(?:rajya|rashtram|raashtram)\\b", "state"}, {"\\b(?:shahar|shehar|sheher|nagaram|pattanam)\\b", "city"}, {"\\b(?:grah|graha)\\b", "planet"},
            {"\\b(?:chand|chandrudu|chandamama|jabilli)\\b", "moon"}, {"\\b(?:suraj|surya|suryudu|sooryudu)\\b", "sun"}, {"\\b(?:prithvi|dharti|bhoomi|bhumi)\\b", "earth"}, {"\\b(?:paani|pani|neeru|neellu|neeti)\\b", "water"}, {"\\bnamak\\b|\\buppu\\b", "salt"}, {"\\b(?:aasman|aakash|aakasam|aakasham|akasam|akasham)\\b", "sky"}, {"\\b(?:neelam ga|neelamga|neelanga|neelam|neela|nila)\\b", "blue"},
            {"\\b(?:kisne|kis ne)\\s+(?:banaya|banaaya|banwaya|banayi)(?: tha| thi)?\\b|\\b(?:evaru|yevaru)\\s+(?:kattincharu|kattinchadu|kattaru|nirmincharu)\\b|\\b(?:kattincharu|kattinchadu|kattinchinadi|kattindi|nirmincharu)\\b", "built"},
            {"\\b(?:avishkar|aavishkar|khoj)(?: kisne)?(?: ki| kiya| kya)?(?: thi| tha)?\\b|\\b(?:kanipettindi|kanipettaru|kanipettinadi|kanugonnadi|kanugonnaru|kanipettina)\\b", "invented"}, {"\\b(?:kisne|kis ne)\\s+(?:likha|likhi|likhe)(?: tha| thi| hai)?\\b|\\b(?:rasindi|rasaru|rachincharu|rachinchindi|rasinadi|raasaru)\\b", "wrote"},
            {"\\b(?:pehla|pehle|pehli|pahla|pahli|modati|modata|mottamodati)\\b", "first"}, {"\\b(?:kab|kabhi|eppudu|yeppudu)\\b", "when"}, {"\\b(?:kahan|kaha|kidhar|ekkada|yekkada)\\b", "where"}, {"\\b(?:kyun|kyon|kyu|enduku|yenduku)\\b", "why"}, {"\\b(?:kaise|ela|yela)\\b", "how"},
            {"\\b(?:azad|azaad|azadi|aazadi|swatantra|swatantrata|swatantram|swatantryam|swathanthram|swaatantryam|swathantryam)\\b", "independence"}, {"\\b(?:janm|paida|puttadu|puttaru|puttindi|puttina)\\b", "born"}, {"\\b(?:jeeta|jeeti|jita|gelicharu|gelichindi|gelichadu)\\b", "won"}, {"\\b(?:mudra|karensi)\\b", "currency"}, {"\\b(?:peru|naam)\\b", "name"},
            {"\\b(?:poora naam|poori form|full farm|purti roopam)\\b", "full form"}, {"\\b(?:kaun sa|kaun si|kaun se|kon sa|kon si|kaunsa|kaunsi|kaun|kon|kya|kis|kiska|kiski|kisne|evaru|yevaru|evaro|enti|emiti|emitti|yenti|edi|yedi|ye|em|hai|hain|tha|thi|the hai|hota|hoti|ka|ki|ke|ko|se|ne|mein|mai|yokka|lo|ku|ni|nu|unnadu|undi|unnai|untundi|untayi|unnayi|anedi|ante|cheppu|batao|bataiye|bata do)\\b", " "},
            // English
            {"\\b(?:in|of) (?:our|the) solar system\\b", " "}, {"\\bin (?:our|the|this)? ?(?:whole |entire )?world\\b|\\b(?:of|across|around) (?:the )?(?:whole |entire )?world\\b|\\bon (?:the )?(?:earth|planet|this planet)\\b|\\bworldwide\\b|\\bworld(?=\\s*$)(?<!\\bcup world)", " "}, {"^world (?=largest|biggest|longest|tallest|highest|smallest|fastest|richest|deepest|oldest)", ""},
            {"\\b(?:first|1st) world war\\b|\\bworld war (?:1|one|i)\\b|\\bww ?1\\b", "ww1"}, {"\\b(?:second|2nd) world war\\b|\\bworld war (?:2|two|ii)\\b|\\bww ?2\\b", "ww2"}, {"\\bworld ?cups?\\b", "worldcup"},
            {"\\btell us\\b|\\bat home\\b", " "}, {"\\b(?:some |any |more |a little |a bit |full )?(?:information|info|details|something|everything|anything|facts|fact|a little|a bit) (?:about|on|regarding)\\b|\\bteach (?:me|us)\\b|\\bshow (?:me|us)\\b", " "}, {"^(?:please )?(?:name|list)(?: all| any)?(?: the| of the)? (?=[a-z ]*s\\b)|\\b(?:names|list) of\\b(?: all)?(?: the)?", " list "}, {"\\bunited states(?: of america)?\\b|\\bamerica\\b(?<!south america|north america|columbus america|invented america|found america|discovered america)|\\bu\\.? ?s\\.? ?a\\b|\\b(?:the|in|of) us\\b", " usa "}, {"\\bunited kingdom\\b|\\b(?:great )?britain\\b|\\bengland\\b|\\bu k\\b", " uk "}, {"\\bunited arab emirates\\b|\\bu a e\\b|\\bemirates\\b", " uae "},
            {"\\bcapital city\\b|\\b(?:which|what) city is (?:the )?capital\\b", "capital"}, {"\\batomic numbers?\\b", " atomicnumber "}, {"\\bchemical (?:name|formula|symbol)\\b", " formula "}, {"\\bchampions trophy\\b", " championstrophy "}, {"\\bour galaxy\\b", " galaxy live "}, {"\\b(?:one|1|a) (lakh|crore|million|billion|trillion)s?\\b", "$1"},
            {"\\b(?:how (?:to|do i|do you|can i|should i|do we)|kaise|ela|yela) (?:make|cook|prepare)\\b|\\brecipes?(?: for| of)?\\b|\\b(?:kaise|how) (?:banate|banaye|banayen|banaate|banana|banau|banta)\\b|\\b(?:ela|how) (?:cheyali|cheyyali|chestaru|cheyadam|vandali|vandutaru)\\b", " recipe "}, {"\\bprime ministers?\\b", " primeminister "}, {"\\bchief ministers?\\b", " chiefminister "}, {"\\bvice presidents?\\b", " vicepresident "}, {"\\bchief justice\\b", " chiefjustice "},
            {"\\b(?:full|long) forms?\\b|\\bwhat does (?=.+ stands? for)|\\bstands? for\\b|\\babbreviations?\\b|\\bfull name of (?=[a-z]{2,6}$)|\\bexpansion of\\b|\\bexpand (?=[a-z]{2,6}$)", " fullform "},
            {"\\b(?:most|highest|maximum|largest|biggest|more) (?:populated|populous|population|number of people|people)\\b|\\b(?:the )?most people(?: live)?\\b", " mostpeople "}, {"\\b(?:least|lowest|minimum|smallest|fewest) (?:populated|populous|population|number of people|people)\\b", " fewestpeople "},
            {"\\bhow many people (?:live|are there|are|living)\\b", " population "}, {"\\bhow many\\b|(?<!\\b(?:care|helpline|phone|contact) )\\bnumber of\\b|\\btotal number of\\b", " count "}, {"\\bhow far(?: away)?\\b|\\bdistance (?:between|from|to|of)\\b", " distance "}, {"\\bhow (?:tall|high)\\b", " height "}, {"\\bhow long(?: does| did| will| is| was| do| has| would)?\\b", " howlong "},
            {"\\bhow (?:big|large|wide)\\b", " size "}, {"\\bhow deep\\b", " depth "}, {"\\bhow old\\b", " age "}, {"\\bhow heavy\\b", " weight "}, {"\\bhow hot\\b", " temperature "}, {"\\bhow fast\\b", " speed "}, {"\\bhow rich\\b", " networth "}, {"\\bnet worth\\b", " networth "},
            {"\\bdate of birth\\b|\\bbirth ?(?:day|date)\\b|\\bdob\\b", " born "}, {"\\b(?:what|which) year (?:was|did|were)\\b|\\b(?:in|on) (?:which|what) (?:year|date|day)\\b|\\bwhen (?:is|was|did|were|does|do)\\b|\\bon (?:which|what) date\\b", " when "}, {"\\bwhere (?:is|are|was|were|will|can i find)\\b", " where "},
            {"\\b(?:walk(?:ed)?|land(?:ed)?|step(?:ped)?|set foot|put (?:his |a )?foot|go|went|reach(?:ed)?|travel+ed) (?:on |to |into |in )?(?:the )?(moon|space)\\b", "$1"}, {"\\bto (?:walk|land|step|set foot|go|reach|travel) (?:on|to|into|in)\\b", " "},
            {"\\bfirst aid\\b(?: for| of| if| when)?|\\b(?:how (?:to|do i|do you|should i) )?treat(?:ment)?(?: for| of| a| an)?\\b|\\bwhat (?:to|should (?:i|we|you)|do (?:i|we|you)|can i) do(?: (?:if|when|for|in case of|after|with))?(?: (?:i|you|we) (?:have|get|got|had)(?: an?)?)?\\b", " firstaid "}, {"^i(?: have|'ve| am having| m having| got| ve)(?: got)?(?: an?| some)? (?=.+ firstaid)", " "}, {"\\bhealth benefits?\\b|\\b(?<!dis)advantages? of\\b", " benefit "}, {"^(.+?) good for (?:my |the |our )?(?:health|body|you|me|us)$", " $1 benefit "}, {"(?<=stain|stains|ink|marks|blood|oil|grease) (?:from|on|out of|off) (?:my |the |a |white )*(?:clothes?|shirts?|dress|saree|jeans|pants|fabric|t shirt)\\b", " "}, {"\\bmeaning of\\b|\\bwhat does (?=.+ mean$)|\\bmeans?$", " mean "}, {"\\bcaused?(?: of| by)?\\b", " cause "},
            {"\\b(?:lack|deficiency|shortage) of\\b|\\bdeficiency\\b", " lack "}, {"\\bright now\\b|\\bat (?:the|this) (?:moment|present|time)\\b|\\bthese days\\b|\\bat present\\b", " "}, {"\\bright (?=to\\b|of\\b)", "right "}, {"\\bold(?=\\s*$)", " age "}, {"\\bwho all\\b", " "}, {"\\bheight wise\\b|\\barea wise\\b|\\bby area\\b|\\bin area\\b|\\bin size\\b|\\bby size\\b", " "}};
    private static final Pattern[] FROM = new Pattern[PHRASES.length];
    static { for (int i = 0; i < PHRASES.length; i++) FROM[i] = Pattern.compile(PHRASES[i][0]); }

    /** Words that change nothing. */
    private static final Set<String> SMALL = new HashSet<>(Arrays.asList(("a an the of in on at to for from by with into is are was were be been being am do does did done has have had having what whats which who whos whom whose tell me us please jarvis can could would will say give show know you "
            + "name names named call called calls it its this that these those there and also so then exactly actually really just only again sir bro boss bhai anna yaar ok okay hey hi hello current currently present now today mount mt chemical got get gets getting become became becoming take takes took come comes came "
            + "someone somebody anyone person's between about quickly answer question my dear friend explain define definition describe use uses used as we our they their held hosted host hosting whole total located situated place's known famous official main other than ever all").split(" ")));
    /** Words that mean the same here. */
    private static final Map<String, String> SAME = new HashMap<>();
    static {
        String[] s = {"largest:biggest greatest hugest bigest huge", "smallest:tiniest littlest", "tallest:highest", "fastest:quickest", "nearest:closest", "farthest:furthest", "strongest:powerful", "hottest:warmest", "richest:wealthiest", "newest:youngest latest", "won:win wins winner winners winning champion champions",
                "invented:invent invents inventor invention discovered discover discoverer discovery discovers found founder founders founded finds", "wrote:write writes writer written author authored composed composer composes composing", "built:build builds building builder constructed construct made make makes maker making created creator create creates", "designed:design designer designs",
                "directed:director direct directs", "independence:independent freedom independance", "born:birth", "died:die dies death dead", "killed:kill kills assassinated murdered", "colour:color colors colours", "fullform:fullforms", "language:spoken languages speak", "currency:money currencies", "where:place", "height:altitude elevation", "size:area", "weight:mass", "temperature:temp",
                "earth:globe", "ocean:sea seas oceans", "woman:lady female women ladies", "man:male men", "mathematics:maths math", "programme:program", "sulphuric:sulfuric", "aeroplane:airplane aeroplanes airplanes plane planes", "kid:child children", "olympic:olympics", "calorie:calories", "movie:film films movies cinema", 
                "gave:given gives proposed propounded", "said:says quote quoted", "first:1st", "second:2nd", "third:3rd", "primary:basic", "happen:happens happened occur occurs occurred", "formed:form forms", "started:start starts begin begins began", "end:ended ends finish finished", "teeth:tooth", "india:indian indians", "one:1", "two:2", "three:3", "four:4", "five:5", "six:6", "seven:7", "eight:8",
                "hero:actor acted starring", "owner:owns own owned", "headquarters:headquarter hq", "wife:spouse", "married:marry", "helpline:hotline", "bahubali:baahubali", "symptom:sign signs symptoms", "chapati:chapathi chapatis chapathis roti rotis phulka", "idli:idly idlis idlies", "vada:wada vadas", "puri:poori puris pooris", "stomach:tummy belly", "pain:ache pains aches", "licence:license", "century:centuries hundred hundreds", "score:scores scored", "launched:launch launches release released", "opened:open opens inaugurated"};
        for (String l : s) { int c = l.indexOf(':'); for (String w : l.substring(c + 1).split(" ")) SAME.put(w, l.substring(0, c)); }
    }
    /** Beside "full form" a short word can be the short form itself (WHO, AM, IT). */
    private static final Set<String> FORM_SMALL = new HashSet<>(Arrays.asList("a an the of in for is does what whats tell me please say give jarvis english".split(" ")));
    private static final Set<String> WHY_SMALL = new HashSet<>(Arrays.asList("we i people human humans us they somebody everyone body does".split(" ")));

    /** The words of a question that matter, sorted, so every way of asking the same thing gives the same key. */
    static String key(String heard) {
        if (heard == null) return "";
        String t = TeluguScript.has(heard) ? TeluguScript.latin(heard) : HindiScript.has(heard) ? HindiScript.latin(heard) : heard;
        t = t.toLowerCase(Locale.ROOT).trim();
        for (int i = 0; i < PHRASES.length; i++) t = FROM[i].matcher(t).replaceAll(PHRASES[i][1]);
        if (!t.contains("fullform")) t = t.replaceAll("\\bpm\\b", "primeminister").replaceAll("\\bcm\\b", "chiefminister");
        return plainKey(t);
    }

    /** The same for the list's own questions, which already use the short words (count, distance, worldcup): quick, as there are thousands. */
    static String plainKey(String question) {
        Set<String> out = new TreeSet<>();
        String t = question.toLowerCase(Locale.ROOT);
        Set<String> small = t.contains("fullform") ? FORM_SMALL : SMALL;
        for (String w : t.replace("'", "").replace('.', ' ').replace('-', ' ').trim().split("\\s+")) {
            if (w.isEmpty() || small.contains(w)) continue;
            String same = SAME.get(w);
            if (same == null && w.length() > 3 && w.charAt(w.length() - 1) == 's' && !w.endsWith("ss") && !w.endsWith("us") && !w.endsWith("is") && !w.endsWith("ics")) {
                w = w.length() > 4 && w.endsWith("ies") ? w.substring(0, w.length() - 3) + "y" : w.substring(0, w.length() - 1);
                same = SAME.get(w);
            }
            out.add(same == null ? w : same);
        }
        if (out.contains("why") || out.contains("how")) out.removeAll(WHY_SMALL);
        StringBuilder b = new StringBuilder();
        for (String w : out) b.append(b.length() == 0 ? "" : " ").append(w);
        return b.toString();
    }

    // ---------- answering ----------

    /** The answer to a question, or null. now = the phone's date (ages, "this year"). */
    Fact find(String heard, Calendar now) {
        if (heard == null || heard.length() > 120) return null;
        String k = key(heard);
        if (k.isEmpty()) return null;
        Fact f = facts.get(k);
        // "Who created Google", "who invented the Taj Mahal": made and invented are often said for each other.
        if (f == null && k.contains("built")) f = facts.get(plainKey(k.replace("built", "invented")));
        if (f == null && k.contains("invented")) f = facts.get(plainKey(k.replace("invented", "built")));
        if (f != null) return f.until > 0 && now.get(Calendar.YEAR) * 100 + now.get(Calendar.MONTH) + 1 > f.until ? null : f;
        Set<String> w = new TreeSet<>(Arrays.asList(k.split(" ")));
        f = winner(heard, w, now);
        if (f == null) f = life(w, now);
        return f != null || WHO.matcher(heard).find() ? f : shorts.get(k); // "who is ram" isn't about the short form RAM
    }

    private static final Pattern WHO = Pattern.compile("(?i)^\\W*(?:\\w+ )?who\\b");
    private static final Pattern YEAR = Pattern.compile("(?:19|20)\\d\\d");

    /** "Who won the 2011 world cup", "ipl winner this year", "how many times did india win the t20 world cup". */
    private Fact winner(String heard, Set<String> w, Calendar now) {
        if (!w.contains("won") && !w.contains("title") && !w.contains("trophy") && !w.contains("cup") && !w.contains("worldcup")) return null;
        Set<String> rest = new TreeSet<>(w);
        String t = heard.toLowerCase(Locale.ROOT);
        int year = 0;
        for (String x : w) if (YEAR.matcher(x).matches()) { if (year > 0) return null; year = Integer.parseInt(x); rest.remove(x); }
        boolean count = rest.remove("count") | rest.remove("when"), most = rest.remove("most"), won = rest.remove("won");
        if (!won && !(count && (rest.contains("title") || rest.contains("trophy") || rest.contains("cup") || rest.contains("worldcup")))) return null;
        for (String x : new String[]{"title", "trophy", "final", "time", "team", "tournament", "season", "edition", "match", "country"}) if (!cups.containsKey(String.join(" ", rest))) rest.remove(x);
        if (year == 0 && t.matches(".*\\bthis (?:year|season).*")) { year = now.get(Calendar.YEAR); rest.remove("year"); rest.remove("season"); }
        if (year == 0 && t.matches(".*\\b(?:last|previous) (?:year|season).*")) { year = now.get(Calendar.YEAR) - 1; rest.remove("year"); rest.remove("season"); rest.remove("last"); rest.remove("previous"); }
        boolean last = rest.remove("last") | rest.remove("newest") | rest.remove("recent");
        Cup c = cups.get(String.join(" ", rest));
        if (c != null && year > 0) {
            String who = c.won.get(year);
            return who == null ? null : new Fact(won(c, year, who), true);
        }
        if (c != null && most) return most(c);
        if (c != null && !count) return new Fact(won(c, c.last(), c.won.get(c.last())) + " That is the last one I know of.", false);
        if (!count || year > 0 || last) return null;
        if (rest.contains("worldcup") && !rest.contains("t20") && !rest.contains("cricket") && !rest.contains("odi") && !rest.contains("woman") && !rest.contains("football") && !rest.contains("fifa")) return allCups(rest);
        for (Map.Entry<String, Cup> e : cups.entrySet()) { // the rest is a cup and a team
            Set<String> team = new TreeSet<>(rest);
            if (!team.removeAll(Arrays.asList(e.getKey().split(" "))) || !rest.containsAll(Arrays.asList(e.getKey().split(" "))) || team.isEmpty()) continue;
            Fact f = times(e.getValue(), team);
            if (f != null) return f;
        }
        return null;
    }

    /** "How many times has India won the world cup": in one-day cricket, in T20 and in football. */
    private Fact allCups(Set<String> rest) {
        Set<String> team = new TreeSet<>(rest);
        team.remove("worldcup");
        List<String> all = new ArrayList<>();
        for (String c : new String[]{"cricket worldcup", "t20 worldcup", "football worldcup"}) {
            Fact f = times(cups.get(c), team);
            if (f != null) all.add(f.words);
        }
        return all.isEmpty() ? null : new Fact(String.join(" ", all), false);
    }

    private static String cupName(Cup c) {
        switch (c.name) {
            case "ipl": return "IPL";
            case "worldcup": return "World Cup";
            case "championstrophy": return "Champions Trophy";
            case "t20 worldcup": return "T20 World Cup";
            case "football worldcup": return "football World Cup";
            case "women cricket worldcup": return "women's one-day World Cup";
            case "asia cup": return "Asia Cup";
            default: return "one-day World Cup";
        }
    }

    private static String won(Cup c, int year, String who) {
        return who.contains(" won ") ? "In " + year + " " + who + "." : who + " won the " + year + " " + cupName(c) + ".";
    }

    private static Fact most(Cup c) {
        Map<String, Integer> n = new LinkedHashMap<>();
        for (String who : c.won.values()) n.merge(who.replace("West Germany", "Germany"), 1, Integer::sum);
        int top = 0;
        for (int x : n.values()) top = Math.max(top, x);
        List<String> best = new ArrayList<>();
        for (Map.Entry<String, Integer> e : n.entrySet()) if (e.getValue() == top) best.add(e.getKey());
        if (best.size() > 3 || best.toString().contains(" won ")) return null;
        return new Fact(String.join(" and ", best) + (best.size() > 1 ? " have won the " : " has won the ") + cupName(c) + " most often: " + top + " times" + (best.size() > 1 ? " each" : "") + ", up to " + c.last() + ".", false);
    }

    private static Fact times(Cup c, Set<String> team) {
        List<String> years = new ArrayList<>();
        String name = "";
        for (Map.Entry<Integer, String> e : c.won.entrySet()) {
            String who = e.getValue();
            StringBuilder initials = new StringBuilder();
            for (String x : who.split(" ")) initials.append(Character.toLowerCase(x.charAt(0)));
            if (plainKey(who).equals(String.join(" ", team)) || team.size() == 1 && team.contains(initials.toString()) && initials.length() > 1) { years.add(String.valueOf(e.getKey())); name = who; }
        }
        if (years.isEmpty()) return null;
        String list = years.size() == 1 ? years.get(0) : String.join(", ", years.subList(0, years.size() - 1)) + " and " + years.get(years.size() - 1);
        return new Fact(name + (name.endsWith("s") && c.name.equals("ipl") ? " have" : " has") + " won the " + cupName(c) + (years.size() == 1 ? " once, in " : " " + years.size() + " times: in ") + list + ".", false);
    }

    private static final String[] MONTHS = {"January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"};

    private static String day(int[] d) { return d[2] + " " + MONTHS[d[1] - 1] + " " + d[0]; }

    private static int years(int[] from, int y, int m, int d) { return y - from[0] - (m < from[1] || m == from[1] && d < from[2] ? 1 : 0); }

    /** "How old is Virat Kohli", "when was Gandhi born", "where was Tagore born", "when did Nehru die". */
    private Fact life(Set<String> w, Calendar now) {
        Set<String> rest = new TreeSet<>(w);
        boolean age = rest.remove("age"), born = rest.remove("born"), died = rest.remove("died"), when = rest.remove("when"), where = rest.remove("where");
        rest.remove("year"); rest.remove("date");
        if (!(age || born || died) || age && (born || died) || born && died || where && !born) return null;
        Person p = people.get(String.join(" ", rest));
        if (p == null || died && (p.died == null || !when)) return null;
        int old = p.died == null ? years(p.born, now.get(Calendar.YEAR), now.get(Calendar.MONTH) + 1, now.get(Calendar.DAY_OF_MONTH)) : years(p.born, p.died[0], p.died[1], p.died[2]);
        if (died) return new Fact(p.name + " died on " + day(p.died) + ", aged " + old + ".", true);
        if (born) return new Fact(p.name + " was born on " + day(p.born) + (p.where.isEmpty() ? "" : ", " + p.where) + ".", true);
        // Someone old may have died since the list was made: then the AI is asked, when there is one.
        return p.died == null ? new Fact(p.name + " is " + old + " years old, born on " + day(p.born) + ".", old < 72) : new Fact(p.name + " died on " + day(p.died) + ", aged " + old + ".", true);
    }

    int size() { return facts.size(); }
}
