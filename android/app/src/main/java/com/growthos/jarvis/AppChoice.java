package com.growthos.jarvis;

import java.util.List;

/**
 * "open Claude" heard as "open clock" first and "open claude" second: the speech guesses name two installed apps that
 * sound alike, so Jarvis asks "Claude or Clock, Boss?" instead of opening the first one. The owner's answer is
 * remembered for those words (see {@link Learning#learnApp}), so the next time the same guesses open it straight away.
 * Pure decision logic: no Android classes.
 */
final class AppChoice {
    private AppChoice() {}

    /** How many of the speech guesses are looked at: a far-off 4th or 5th guess never starts a question. */
    static final int GUESSES = 3;

    /** What to do with an "open ..." whose guesses were read. */
    static final class Decision {
        /** Open this one without asking (a learned choice for these words), or null. */
        final AppMatcher.App open;
        /** Ask between these two (first = what the top guess named), or null. */
        final AppMatcher.App first, second;
        /** The words the owner's answer is remembered under. */
        final String key;
        Decision(AppMatcher.App open, AppMatcher.App first, AppMatcher.App second, String key) {
            this.open = open; this.first = first; this.second = second; this.key = key;
        }
        boolean ask() { return first != null && second != null; }
    }

    /**
     * Null when only one app is named (or none): Jarvis behaves as before. Otherwise either the learned app to open
     * or the two look-alike apps to ask between. Money and password apps are never part of a question.
     */
    static Decision decide(String top, List<String> guesses, List<AppMatcher.App> apps) {
        if (top == null || guesses == null || apps == null || apps.isEmpty()) return null;
        AppMatcher.App first = null, second = null;
        String firstWords = null, secondWords = null;
        AppMatcher.App learnedOne = null;
        for (int i = 0; i < Math.min(GUESSES, guesses.size()); i++) {
            String g = guesses.get(i);
            if (g == null || !g.equals(top) && !VoiceCommand.closeGuess(top, g)) continue;
            VoiceCommand gc = VoiceCommand.parse(g);
            if (gc.type != VoiceCommand.Type.OPEN_APP) continue;
            AppMatcher.App a = AppMatcher.match(gc.target, apps);
            if (a == null || !AppMatcher.names(gc.target, a) || AppMatcher.offLimits(a)) continue;
            String words = AppMatcher.key(gc.target);
            if (learnedOne == null && a.packageName.equals(AppMatcher.learned.get(words))) learnedOne = a;
            if (first == null) { first = a; firstWords = words; }
            else if (second == null && !a.packageName.equals(first.packageName) && soundAlike(first.label, a.label)) { second = a; secondWords = words; }
        }
        if (first == null || second == null) return null;
        // The owner taught these very words ("when I say cloud, open Claude"): that wins, no question.
        if (learnedOne != null) return new Decision(learnedOne, null, null, null);
        String key = pairKey(firstWords, secondWords);
        String pkg = AppMatcher.learned.get(key);
        if (first.packageName.equals(pkg)) return new Decision(first, null, null, key);
        if (second.packageName.equals(pkg)) return new Decision(second, null, null, key);
        return new Decision(null, first, second, key);
    }

    /** The words a choice between two heard names is remembered under: "clock or claude" (top guess first). */
    static String pairKey(String first, String second) { return AppMatcher.norm(first) + " or " + AppMatcher.norm(second); }

    /** Clock / Claude, Calendar / Calculator: same first sound and much the same consonants. */
    static boolean soundAlike(String a, String b) {
        String x = AppMatcher.sound(AppMatcher.norm(a).replace(" ", "")), y = AppMatcher.sound(AppMatcher.norm(b).replace(" ", ""));
        if (x.isEmpty() || y.isEmpty() || x.charAt(0) != y.charAt(0)) return false;
        return AppMatcher.similarity(x, y) >= 0.5;
    }

    /** "Claude or Clock, Boss?" (the one the owner more likely meant, the second guess, is named first). */
    static String question(AppMatcher.App first, AppMatcher.App second, boolean again) {
        return (again ? "Sorry Boss, " + second.label + " or " + first.label + "?" : second.label + " or " + first.label + ", Boss?");
    }

    /** The app the owner's answer names ("Claude", "open the clock", "first"), or null when it names neither. */
    static AppMatcher.App answer(List<String> reply, AppMatcher.App first, AppMatcher.App second) {
        if (reply == null) return null;
        List<AppMatcher.App> two = java.util.Arrays.asList(second, first);
        for (String r : reply) {
            if (r == null) continue;
            String w = AppMatcher.norm(r).replaceFirst("^(?:i (?:said|meant|mean)|no|open|the)\\s+", "").replaceFirst("^(?:open|the)\\s+", "")
                    .replaceFirst("\\s+(?:app|please|boss)$", "").trim();
            if (w.isEmpty()) continue;
            // The question names the second guess first: "first" is that one.
            if (w.matches("(?:the )?(?:first|first one|1st|one|pehla|modatidi)")) return second;
            if (w.matches("(?:the )?(?:second|second one|2nd|two|doosra|rendodi)")) return first;
            AppMatcher.App a = AppMatcher.match(w, two);
            if (a != null && AppMatcher.names(w, a)) return a;
        }
        return null;
    }
}
