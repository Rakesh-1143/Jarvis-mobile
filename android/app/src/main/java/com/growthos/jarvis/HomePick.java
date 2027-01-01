package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Which lights, fans and plugs the owner means by "bedroom light", "lights", "hall ka pankha", "everything in the bedroom" or
 * "the light and the fan". A word nobody knows means none at all: better to do nothing than to switch the wrong thing. When
 * several fit ("the light" in a house with three), it holds them all and a short question. Plain Java (HomePickTest).
 */
final class HomePick {
    /** What was meant; empty = nothing in the house. With a question, the ones to choose from. */
    final List<HomeDevice> devices;
    /** A short question when it isn't clear which one, else null. */
    final String ask;

    private HomePick(List<HomeDevice> devices, String ask) { this.devices = devices; this.ask = ask; }
    private static final HomePick NONE = new HomePick(Collections.emptyList(), null);
    private static HomePick of(List<HomeDevice> found) { return found.isEmpty() ? NONE : new HomePick(found, null); }

    private static Set<String> set(String words) { return new HashSet<>(Arrays.asList(words.split(" "))); }
    private static final Map<String, String> SPELL = new HashMap<>(), KINDS = new HashMap<>();
    private static void put(Map<String, String> m, String to, String words) { for (String w : words.split(" ")) m.put(w, to); }
    static {
        // As the recognizer writes them, and as English words in Telugu or Hindi letters come out when spelled back.
        put(SPELL, "light", "lite lait laight"); put(SPELL, "lights", "lites laits laitlu laitulu laiten laites lightlu lightulu laitalu laitein laiton"); put(SPELL, "bulb", "balb balbu bulbu"); put(SPELL, "bulbs", "balbs bulbulu balbulu bulblu");
        put(SPELL, "tubelight", "tyooblait tyublait tyoobalait tublight tyoobulait"); put(SPELL, "tube", "tyoob tyub tyoobu tyubu"); put(SPELL, "ceiling", "seeling siling seelingu"); put(SPELL, "geyser", "geejar gijar gizar geezar geezer geeser geejaru geyzer"); put(SPELL, "lamp", "lainp lyamp lemp laimp"); put(SPELL, "fan", "fanu phan phyan phain fain"); put(SPELL, "fans", "fanlu fanulu phans phains fains");
        put(SPELL, "plug", "plagu plag"); put(SPELL, "bedroom", "bedrum bedroomu bedarum bedaroom"); put(SPELL, "bathroom", "bathrum batharum baathroom baathrum"); put(SPELL, "room", "rum roomu"); put(SPELL, "hall", "hal hol haal haalu hole whole haul");
        put(SPELL, "kitchen", "kichen kichan kitchan kichenu rasoi vantagadi"); put(SPELL, "balcony", "balkani baalkani balkoni"); put(SPELL, "kuch", "kuchh kuchch"); put(SPELL, "percent", "pratishat shatam shaatam parsent persent");
        put(SPELL, "speed", "speedu"); put(SPELL, "moodu", "mudu"); put(SPELL, "off", "aaf"); put(SPELL, "brightness", "braitnes");
        put(KINDS, "light", "light bulb lamp tubelight batti led deepam"); put(KINDS, "lights", "lights bulbs lamps tubelights battiyan battiya battilu leds deepalu");
        put(KINDS, "fan", "fan pankha"); put(KINDS, "fans", "fans pankhe pankhalu"); put(KINDS, "plug", "plug socket"); put(KINDS, "plugs", "plugs sockets");
    }
    private static final Map<String, String> NUMBERS = new HashMap<>();
    static { String[] n = "one two three four five six seven eight nine ten".split(" "); for (int i = 0; i < n.length; i++) NUMBERS.put(n[i], String.valueOf(i + 1)); }
    private static final Set<String> ARTICLES = set("the a an my our your this these mera meri mere apna apni naa na maa mana ka ki ke lo loni mein me ko ni nu wala wali"),
            JOIN = set("and aur mariyu plus"), LINKS = set("in of"), ALL = set("all every sab sabhi saari sari saare sare sara saara anni motham poora both dono rendu"), THINGS = set("everything devices device things kuch appliances"),
            ROOMS = set("bedroom hall kitchen bathroom washroom livingroom drawingroom diningroom kidsroom guestroom masterbedroom storeroom poojaroom balcony porch office garden garage terrace stairs staircase corridor study verandah veranda"),
            // Said with a light or a fan, they say nothing more: "room light", "ghar ki lights", "tube light".
            EXTRA = set("smart wifi tube ceiling room house home ghar illu inti intlo");
    private static final Pattern OTHER_SIGNS = Pattern.compile("[^a-z0-9]+");

    /** The words as Jarvis keeps them: "the bedroom ka lite" is "bedroom light", "Light one" is "light 1", "హాల్లో లైట్" is "hall light". */
    static String clean(String said) {
        if (said == null || said.isEmpty()) return "";
        String own = TeluguScript.has(said) ? TeluguScript.latin(said) : HindiScript.latin(said);
        String t = OTHER_SIGNS.matcher(own.toLowerCase(Locale.ROOT).replace("'s", "")).replaceAll(" ").trim();
        List<String> out = new ArrayList<>();
        for (String w : t.split(" ")) {
            w = spell(w);
            String before = out.isEmpty() ? "" : out.get(out.size() - 1), n = NUMBERS.get(w);
            if (n == null && Character.isDigit(w.isEmpty() ? ' ' : w.charAt(0))) n = w;
            if (n != null && (before.equals("number") || before.equals("no"))) { out.remove(out.size() - 1); w = n; }
            else if (n != null && KINDS.containsKey(before)) w = n;
            if (!w.isEmpty() && !ARTICLES.contains(w)) out.add(w);
        }
        return String.join(" ", out);
    }

    /** One word in its usual spelling; a room with Telugu's "lo" written onto it ("kitchenlo") without it. */
    static String spell(String w) {
        String s = SPELL.getOrDefault(w, w);
        if (s.endsWith("lo") || s.endsWith("loni")) {
            String room = s.substring(0, s.lastIndexOf("lo"));
            room = SPELL.getOrDefault(room, room);
            if (ROOMS.contains(room) || room.equals("room")) return room;
        }
        return s;
    }

    /** light, lights, fan, fans, plug, plugs: what kind of thing a word is, or null. */
    static String kind(String word) { return KINDS.get(word); }

    /** The words to compare: kinds as one word ("batti", "bulb", "lamp" are "light"), "bed room" as "bedroom". */
    private static List<String> words(String clean) {
        List<String> out = new ArrayList<>();
        String[] w = clean.split(" ");
        for (int i = 0; i < w.length; i++) {
            String k = KINDS.get(w[i]), before = out.isEmpty() ? null : out.get(out.size() - 1);
            if (w[i].isEmpty() || LINKS.contains(w[i])) continue;
            if (w[i].equals("room") && before != null && !KINDS.containsValue(before) && !ALL.contains(before) && !EXTRA.contains(before) && !THINGS.contains(before)) out.set(out.size() - 1, before + "room");
            else out.add(k != null ? k : w[i]);
        }
        return out;
    }

    /** A light, or a plug that feeds one ("lamp plug"). */
    static boolean light(HomeDevice d) { return is(d, HomeDevice.Kind.LIGHT, "light"); }
    /** A fan, or a plug that feeds one ("table fan"). */
    static boolean fan(HomeDevice d) { return is(d, HomeDevice.Kind.FAN, "fan"); }
    private static boolean is(HomeDevice d, HomeDevice.Kind kind, String word) {
        if (d.kind == kind || d.kind == HomeDevice.Kind.LIGHT || d.kind == HomeDevice.Kind.FAN) return d.kind == kind;
        List<String> w = words(clean(d.name));
        return w.contains(word) || w.contains(word + "s");
    }

    static HomePick pick(String which, List<HomeDevice> saved) {
        if (which == null || saved == null || saved.isEmpty()) return NONE;
        String said = clean(which);
        if (said.isEmpty()) return NONE;
        List<HomeDevice> exact = named(said, saved);
        if (!exact.isEmpty() && !said.equals(kindMany(said))) return of(exact);
        List<String> parts = new ArrayList<>();
        StringBuilder part = new StringBuilder();
        for (String w : said.split(" ")) {
            if (!JOIN.contains(w)) part.append(part.length() == 0 ? "" : " ").append(w);
            else { parts.add(part.toString()); part.setLength(0); }
        }
        parts.add(part.toString());
        if (parts.size() == 1) return one(said, saved);
        Set<HomeDevice> all = new LinkedHashSet<>();
        HomePick unclear = null;
        for (int i = 0; i < parts.size(); i++) {
            if (parts.get(i).isEmpty()) return NONE;
            HomePick p = one(whole(parts, i, saved), saved);
            if (p.devices.isEmpty()) return NONE; // one that isn't there: none at all, rather than half of it
            if (p.ask != null && unclear == null) unclear = p;
            all.addAll(p.devices);
        }
        return unclear != null ? unclear : of(new ArrayList<>(all));
    }

    private static String kindMany(String word) { String k = KINDS.get(word); return k != null && k.endsWith("s") ? word : null; }

    /** "bedroom and hall lights" is "bedroom lights" and "hall lights"; "bedroom light and fan" is the bedroom's fan, if it has one. */
    private static String whole(List<String> parts, int i, List<HomeDevice> saved) {
        String p = parts.get(i);
        if (!named(p, saved).isEmpty()) return p;
        List<String> own = words(p);
        if (Collections.disjoint(own, KINDS.values()) && Collections.disjoint(own, THINGS)) {
            for (int away = 1; away < parts.size(); away++) for (int j : new int[]{i + away, i - away})
                if (j >= 0 && j < parts.size()) for (String w : parts.get(j).split(" ")) if (KINDS.containsKey(w) && !one(p + " " + w, saved).devices.isEmpty()) return p + " " + w;
            return p;
        }
        if (own.size() > 1) return p;
        for (int j = 0; j < parts.size(); j++) for (String w : words(parts.get(j))) // a room said before, or after both: "the light and the fan in the hall"
            if ((j < i || j > i && parts.get(j).contains(" in ")) && (ROOMS.contains(w) || isRoom(w, saved)) && !one(w + " " + p, saved).devices.isEmpty()) return w + " " + p;
        return p;
    }

    private static boolean isRoom(String word, List<HomeDevice> saved) { for (HomeDevice d : saved) if (words(clean(d.room)).contains(word)) return true; return false; }

    /** Those called exactly this. */
    private static List<HomeDevice> named(String clean, List<HomeDevice> saved) { return only(saved, d -> clean.equals(clean(d.name))); }

    private static List<HomeDevice> only(List<HomeDevice> saved, Predicate<HomeDevice> fits) {
        List<HomeDevice> out = new ArrayList<>();
        for (HomeDevice d : saved) if (fits.test(d)) out.add(d);
        return out;
    }

    private static HomePick one(String said, List<HomeDevice> saved) {
        List<HomeDevice> exact = named(said, saved);
        if (!exact.isEmpty() && kindMany(said) == null) return of(exact);
        List<String> w = words(said);
        HomePick p = fit(w, saved);
        if (!p.devices.isEmpty()) return p;
        boolean better = false;
        for (int i = 0; i < w.size(); i++) {
            String close = close(w.get(i), saved);
            if (close != null) { w.set(i, close); better = true; }
        }
        return better ? fit(w, saved) : NONE;
    }

    /** What these words fit, all of them being in the thing's name or room. */
    private static HomePick fit(List<String> said, List<HomeDevice> saved) {
        String name = String.join("", said), kind = null;
        boolean many = false, every = false, two = false, things = false;
        List<String> rest = new ArrayList<>();
        for (String w : said) {
            if (KINDS.containsValue(w)) { String k = w.endsWith("s") ? w.substring(0, w.length() - 1) : w; if (kind != null && !kind.equals(k)) rest.add(kind); kind = k; many |= w.endsWith("s"); }
            else if (ALL.contains(w)) { every = true; two |= w.equals("both") || w.equals("dono") || w.equals("rendu"); }
            else if (THINGS.contains(w)) things = true;
            else rest.add(w);
        }
        if (!many && !every && !things) {
            List<HomeDevice> exact = only(saved, d -> name.equals(String.join("", words(clean(d.name)))));
            if (!exact.isEmpty()) return of(exact);
        }
        if (kind != null || things || every) rest.removeIf(w -> EXTRA.contains(w) && only(saved, d -> has(d, Collections.singletonList(w))).isEmpty());
        if (kind == null) {
            if (things || every && !two) return of(only(saved, d -> (light(d) || fan(d)) && has(d, rest)));
            if (rest.isEmpty()) return NONE;
            if (inRoom(rest, saved)) return of(only(saved, d -> (light(d) || fan(d)) && has(d, rest))); // "turn off the kitchen" is never its fridge
            return choose(only(saved, d -> !light(d) && !fan(d) && has(d, rest)), "one"); // "tv" is never the "tv light"
        }
        String k = kind;
        List<HomeDevice> found = only(saved, d -> (k.equals("light") ? light(d) : k.equals("fan") ? fan(d) : d.kind == HomeDevice.Kind.PLUG) && has(d, rest));
        if (two && found.size() > 2) return choose(found, kind);
        return many || every || !rest.isEmpty() && inRoom(rest, saved) ? of(found) : choose(found, kind);
    }

    /** True when the words only say a room ("bedroom light" with two lights there means both). */
    private static boolean inRoom(List<String> rest, List<HomeDevice> saved) {
        for (String w : rest) if (!ROOMS.contains(w) && !isRoom(w, saved)) return false;
        return true;
    }

    private static HomePick choose(List<HomeDevice> found, String kind) {
        Set<String> names = new HashSet<>();
        for (HomeDevice d : found) names.add(clean(d.name));
        return names.size() < 2 ? of(found) : new HomePick(found, "Which " + kind + ", Boss: " + list(found, " or ") + "?");
    }

    private static boolean has(HomeDevice d, List<String> all) {
        if (all.isEmpty()) return true;
        List<String> own = new ArrayList<>(words(clean(d.name)));
        own.addAll(words(clean(d.room)));
        for (String w : all) {
            boolean in = false;
            for (String o : own) in |= o.equals(w) || o.equals(w + "room") || w.equals(o + "room") || o.equals(w + "s") && KINDS.containsValue(w);
            if (!in) return false;
        }
        return true;
    }

    /** The one word of a name or room that is a letter away ("bedrum", "kichen", "balcany"), or null. */
    private static String close(String word, List<HomeDevice> saved) {
        if (word.length() < 5 || word.equals("night") || KINDS.containsValue(word) || ALL.contains(word) || THINGS.contains(word)) return null;
        Set<String> found = new HashSet<>();
        for (HomeDevice d : saved) for (String from : new String[]{d.name, d.room}) for (String w : words(clean(from)))
            if (w.length() >= 5 && !KINDS.containsValue(w) && oneAway(single(word), single(w))) found.add(w);
        return found.size() == 1 ? found.iterator().next() : null;
    }

    /** Without doubled letters: "bedroom" and "bedrom" sound the same. */
    private static String single(String w) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < w.length(); i++) if (i == 0 || w.charAt(i) != w.charAt(i - 1)) b.append(w.charAt(i));
        return b.toString();
    }

    private static boolean oneAway(String a, String b) {
        if (a.length() > b.length()) return oneAway(b, a);
        if (b.length() - a.length() > 1) return false;
        int i = 0;
        while (i < a.length() && a.charAt(i) == b.charAt(i)) i++;
        return a.length() == b.length() ? i == a.length() || a.substring(i + 1).equals(b.substring(i + 1)) : a.substring(i).equals(b.substring(i + 1));
    }

    /** For saying back: "bedroom light and fan", "hall light, kitchen light and bedroom light"; after four, "and 3 more". */
    static String names(List<HomeDevice> devices) { return devices == null ? "" : list(devices, " and "); }

    private static String list(List<HomeDevice> devices, String last) {
        StringBuilder b = new StringBuilder();
        int n = devices.size(), shown = Math.min(n, 4);
        for (int i = 0; i < shown; i++) b.append(i == 0 ? "" : i == n - 1 ? last : ", ").append(name(devices.get(i)));
        return n > shown ? b.append(" and ").append(n - shown).append(" more").toString() : b.toString();
    }

    private static String name(HomeDevice d) { return !d.name.isEmpty() ? d.name : d.kind == HomeDevice.Kind.OTHER ? "device" : d.kind.name().toLowerCase(Locale.ROOT); }
}
