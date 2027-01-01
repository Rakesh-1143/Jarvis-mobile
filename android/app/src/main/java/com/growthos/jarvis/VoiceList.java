package com.growthos.jarvis;

import java.util.List;
import java.util.Locale;

/**
 * Jarvis's ten ready voices (the preset voices of Supertonic 3), the order they come in, and how the owner may call them.
 * The names are Jarvis's own: short, and easy to hear apart. Plain Java (VoiceListTest).
 */
final class VoiceList {
    private VoiceList() { }

    /** One ready voice. row = its place in the engine's voice file; live = the voice of Google's live mode most like it. */
    static final class Voice {
        final String id, name, about, live;
        final boolean woman;
        final int row;

        private Voice(String id, String name, String about, boolean woman, int row, String live) {
            this.id = id; this.name = name; this.about = about; this.woman = woman; this.row = row; this.live = live;
        }

        /** "James, deep and calm". */
        String said() { return name + ", " + about.toLowerCase(Locale.ROOT); }
    }

    static final List<Voice> ALL = List.of(
            new Voice("james", "James", "Deep and calm", false, 6, "Charon"),
            new Voice("sarah", "Sarah", "Calm, a little low", true, 0, "Despina"),
            new Voice("alex", "Alex", "Lively and upbeat", false, 5, "Puck"),
            new Voice("lily", "Lily", "Bright and cheerful", true, 1, "Leda"),
            new Voice("robert", "Robert", "Polished, like a presenter", false, 7, "Orus"),
            new Voice("emily", "Emily", "Kind and gentle", true, 4, "Vindemiatrix"),
            new Voice("daniel", "Daniel", "Warm and soft", false, 9, "Algieba"),
            new Voice("jessica", "Jessica", "Clear, like a newsreader", true, 2, "Erinome"),
            new Voice("sam", "Sam", "Young and easy-going", false, 8, "Achird"),
            new Voice("olivia", "Olivia", "Crisp and sure", true, 3, "Kore"));

    static Voice byId(String id) {
        for (Voice v : ALL) if (v.id.equals(id)) return v;
        return null;
    }

    /** The voice after this one; the first when id is none of them. */
    static Voice after(String id) {
        for (int i = 0; i < ALL.size(); i++) if (ALL.get(i).id.equals(id)) return ALL.get((i + 1) % ALL.size());
        return ALL.get(0);
    }

    /** The next woman's or man's voice after this one: saying "a woman's voice" twice gives another one. */
    static Voice after(String id, boolean woman) {
        Voice v = byId(id);
        for (int i = 0; i < ALL.size(); i++) { v = after(v == null ? null : v.id); if (v.woman == woman) return v; }
        return v;
    }

    /** A voice that is not this one, by a number drawn at random: a new one for each answer. */
    static String another(String than, int number) {
        int i = Math.floorMod(number, ALL.size());
        return ALL.get(ALL.get(i).id.equals(than) ? (i + 1) % ALL.size() : i).id;
    }
}
