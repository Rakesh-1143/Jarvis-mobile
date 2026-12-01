package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Small things that need no internet: "flip a coin", "roll two dice", "pick a random number between 1 and 10",
 * "how do you spell restaurant". Plain Java (unit-tested; the random source is passed in).
 */
final class Quick {
    private Quick() { }

    private static final Pattern COIN = Pattern.compile("^(?:flip|toss)\\s+(?:a\\s+|the\\s+)?coin$|^heads or tails$|^coin (?:flip|toss)$");
    private static final Pattern DICE = Pattern.compile("^(?:roll|throw)\\s+(?:a\\s+|the\\s+|(\\d)\\s+)?(?:dice|die)$");
    private static final Pattern NUMBER = Pattern.compile("^(?:pick|give me|choose|tell me|generate|say|get)?\\s*(?:me\\s+)?(?:a\\s+)?random number(?:\\s+(?:between|from)\\s+(-?\\d+)\\s+(?:and|to)\\s+(-?\\d+))?$");
    private static final Pattern SPELL = Pattern.compile("^(?:spell|how do you spell|how to spell|how do i spell|what is the spelling of|what's the spelling of|spelling of|spell the word)\\s+(?:the word\\s+)?([a-z][a-z' -]{0,40})$");

    /** "coin", "dice:2", "number:1-100", or null. */
    static String chance(String t) {
        if (COIN.matcher(t).matches()) return "coin";
        Matcher m = DICE.matcher(t);
        if (m.matches()) { int n = m.group(1) == null ? 1 : Integer.parseInt(m.group(1)); return n >= 1 && n <= 5 ? "dice:" + n : null; }
        m = NUMBER.matcher(t);
        if (m.matches()) {
            if (m.group(1) == null) return "number:1-100";
            long a = Long.parseLong(m.group(1)), b = Long.parseLong(m.group(2));
            if (a > b) { long x = a; a = b; b = x; }
            return b - a <= 1_000_000_000L ? "number:" + a + "-" + b : null;
        }
        return null;
    }

    static String spellWord(String t) {
        Matcher m = SPELL.matcher(t);
        return m.matches() && m.group(1).trim().split(" ").length <= 3 ? m.group(1).trim() : null;
    }

    /** What Jarvis says for a coin, dice or random number. */
    static String play(String spec, Random r) {
        if (spec.equals("coin")) return "It's " + (r.nextBoolean() ? "heads" : "tails") + ", Boss.";
        if (spec.startsWith("dice:")) {
            int n = Integer.parseInt(spec.substring(5)), total = 0;
            List<String> rolls = new ArrayList<>();
            for (int i = 0; i < n; i++) { int v = 1 + r.nextInt(6); total += v; rolls.add(String.valueOf(v)); }
            if (n == 1) return "You rolled a " + rolls.get(0) + ".";
            return "You rolled " + String.join(", ", rolls.subList(0, n - 1)) + " and " + rolls.get(n - 1) + ". Total " + total + ".";
        }
        String[] ab = spec.substring(7).split("(?<=\\d)-");
        long a = Long.parseLong(ab[0]), b = Long.parseLong(ab[1]);
        long v = a + (long) Math.floor(r.nextDouble() * (b - a + 1));
        return "Your number is " + v + ".";
    }

    /** "Restaurant is spelled R, E, S, T, A, U, R, A, N, T." Several words are spelled one after the other. */
    static String spell(String word) {
        StringBuilder b = new StringBuilder();
        for (String w : word.split("[ -]+")) {
            if (w.isEmpty()) continue;
            if (b.length() > 0) b.append(" Then ");
            List<String> letters = new ArrayList<>();
            for (char ch : w.toCharArray()) if (Character.isLetter(ch)) letters.add(String.valueOf(Character.toUpperCase(ch)));
            b.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1)).append(" is spelled ").append(String.join(", ", letters)).append(".");
        }
        return b.toString();
    }

    /** Notes ([when, text], newest first) that contain every word of the request; at most 3. */
    static List<String[]> findNotes(List<String[]> notes, String about) {
        List<String> want = new ArrayList<>();
        for (String w : about.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", " ").trim().split("\\s+"))
            if (w.length() > 1 && !w.matches("(?:my|the|a|an|about|for|on|of|note|notes)")) want.add(w.endsWith("s") && w.length() > 3 ? w.substring(0, w.length() - 1) : w);
        List<String[]> out = new ArrayList<>();
        if (want.isEmpty()) return out;
        for (String[] n : notes) {
            String text = " " + n[1].toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", " ") + " ";
            boolean all = true;
            for (String w : want) if (!text.contains(" " + w)) { all = false; break; }
            if (all) out.add(n);
            if (out.size() == 3) break;
        }
        return out;
    }
}
