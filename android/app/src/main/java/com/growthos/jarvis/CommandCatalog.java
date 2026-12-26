package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The commands Jarvis knows by heart, as whole sentences, for {@link NearCommand}: fixed wordings the parser reads
 * ({@link VoiceCommand#parse}; CommandCatalogTest checks every one), plus "open {app}" for the phone's apps and
 * "call {name}" / "message {name}" for saved contacts. Pure Java, unit-tested.
 */
final class CommandCatalog {
    private CommandCatalog() { }

    /** One known sentence. group: sentences with the same group do the same thing ("turn off the torch" = "turn off the flashlight"). */
    static final class Entry {
        final String phrase, group;
        final List<String> words;
        /** The sounds of its real words (no small words), for a quick first look. */
        final Set<String> sounds;
        Entry(String phrase, String group) { this.phrase = phrase; this.group = group; this.words = SoundsLike.words(phrase); this.sounds = SoundsLike.sounds(words); }
        @Override public String toString() { return phrase; }
    }

    /** Fixed wordings, most asked first (the first ones also go to the recognizer as hints). Two words or more: one word is too easy to hear by chance. */
    static final String[] FIXED = {
        "what is the time", "what time is it", "tell me the time",
        "what is the date today", "what is the date", "what day is it today",
        "turn on the torch", "turn off the torch", "turn on the flashlight", "turn off the flashlight",
        "volume up", "volume down", "increase the volume", "decrease the volume", "mute the volume", "unmute the volume", "full volume",
        "what is the battery level", "how much battery is left", "battery percentage",
        "turn on wifi", "turn off wifi", "turn on bluetooth", "turn off bluetooth",
        "turn on do not disturb", "turn off do not disturb",
        "scroll down", "scroll up", "go back", "go home", "go to home screen", "show recent apps",
        "next song", "previous song", "pause the song", "play the song", "pause the video", "resume the video", "next video", "previous video",
        "what is the weather", "what is the weather today", "latest news",
        "take a screenshot", "lock the phone", "lock my phone", "read the screen", "read my notifications", "open notifications",
        "brightness up", "brightness down", "increase brightness", "decrease brightness",
        "turn on mobile data", "turn off mobile data", "turn on hotspot", "turn off hotspot", "turn on location", "turn off location",
        "turn on airplane mode", "turn off airplane mode", "turn on dark mode", "turn off dark mode",
        "turn on auto rotate", "turn off auto rotate", "turn on silent mode", "turn off silent mode", "silent mode", "vibrate mode",
        "what is my next alarm", "what is on my calendar today", "read my missed calls", "read my notes",
        "what can you do", "find my phone", "repeat that",
    };

    /** How many fixed wordings go to the recognizer as hints. */
    static final int HINT_FIXED = 40;
    /** At most this many app and contact names go to the recognizer as hints. */
    static final int HINT_APPS = 40, HINT_PEOPLE = 20;
    /** Contacts looked at, so a phone with thousands of contacts stays quick. */
    static final int MAX_PEOPLE = 2000;

    private static List<Entry> fixed;

    /** The fixed wordings, grouped by what the parser makes of them (worked out once). */
    static synchronized List<Entry> fixed() {
        if (fixed != null) return fixed;
        List<Entry> out = new ArrayList<>();
        for (String p : FIXED) {
            VoiceCommand c = VoiceCommand.parse(p);
            if (c.type == VoiceCommand.Type.UNKNOWN) continue; // the parser no longer reads it: never offered
            out.add(new Entry(p, c.type + "|" + c.target + "|" + c.message));
        }
        fixed = Collections.unmodifiableList(out);
        return fixed;
    }

    /** Every known sentence for this phone: fixed wordings, "open {app}", and "call {name}" / "message {name}" for contacts. */
    static synchronized List<Entry> all(List<String> apps, List<String> people) {
        List<String> a = names(apps, Integer.MAX_VALUE), p = names(people, MAX_PEOPLE);
        if (a.equals(lastApps) && p.equals(lastPeople)) return lastAll; // the same phone as last time: kept
        List<Entry> out = new ArrayList<>(fixed());
        for (String n : a) out.add(new Entry("open " + n, "open|" + n));
        for (String n : p) {
            out.add(new Entry("call " + n, "call|" + n));
            out.add(new Entry("message " + n, "message|" + n));
        }
        lastApps = a; lastPeople = p; lastAll = Collections.unmodifiableList(out);
        return lastAll;
    }

    private static List<String> lastApps, lastPeople;
    private static List<Entry> lastAll;

    /** Hints for the speech recognizer: the most asked wordings, then app names, then contact names (no repeats). */
    static ArrayList<String> hints(List<String> apps, List<String> people) {
        Set<String> out = new LinkedHashSet<>();
        for (int i = 0; i < FIXED.length && i < HINT_FIXED; i++) out.add(FIXED[i]);
        out.addAll(names(apps, HINT_APPS));
        out.addAll(names(people, HINT_PEOPLE));
        return new ArrayList<>(out);
    }

    /** Clean, short names in lower case, at most max of them. */
    private static List<String> names(List<String> labels, int max) {
        List<String> out = new ArrayList<>();
        Map<String, Boolean> seen = new HashMap<>();
        if (labels == null) return out;
        for (String l : labels) {
            if (out.size() >= max) break;
            String n = l == null ? "" : l.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9' ]+", " ").replaceAll("\\s+", " ").trim();
            if (n.length() < 2 || n.length() > 30 || seen.put(n, true) != null) continue;
            out.add(n);
        }
        return out;
    }
}
