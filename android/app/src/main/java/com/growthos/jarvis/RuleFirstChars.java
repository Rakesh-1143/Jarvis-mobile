package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.List;

/**
 * A cheap pre-check for long lists of anchored rules ({@link Phrasings}): which first letters a sentence can start
 * with for a rule to match. Rules whose first letter cannot be worked out safely (character classes, optional
 * starts, "\\s" ...) are always tried, so the answer is never different from trying every rule. Plain Java.
 */
final class RuleFirstChars {
    private RuleFirstChars() { }

    /** Characters a match of this "^..." regex must start with, or null when any start is possible (unknown). */
    static String of(String regex) {
        if (regex.contains("(?i") || regex.contains("(?x") || regex.contains("\\Q")) return null;
        StringBuilder out = new StringBuilder();
        for (String alt : splitTop(regex)) {
            if (!alt.startsWith("^")) return null;
            String f = first(alt, 1);
            if (f == null || f.isEmpty()) return null;
            for (int i = 0; i < f.length(); i++) if (out.indexOf(String.valueOf(f.charAt(i))) < 0) out.append(f.charAt(i));
        }
        return out.length() == 0 ? null : out.toString();
    }

    /**
     * For each first character (0..127), the indexes of the rules to try, in their original order. Rules with an
     * unknown start are in every list; index 128 is the list for empty sentences and characters above 127.
     */
    static int[][] index(String[] firsts) {
        int[][] by = new int[129][];
        for (int c = 0; c <= 128; c++) {
            List<Integer> list = new ArrayList<>();
            for (int i = 0; i < firsts.length; i++) {
                String f = firsts[i];
                if (f == null || (c < 128 && f.indexOf((char) c) >= 0) || (c == 128 && hasHigh(f))) list.add(i);
            }
            by[c] = new int[list.size()];
            for (int i = 0; i < by[c].length; i++) by[c][i] = list.get(i);
        }
        return by;
    }

    /** The rule list for a sentence. */
    static int[] rulesFor(int[][] index, String t) {
        if (t.isEmpty()) return index[128];
        char c = t.charAt(0);
        return c < 128 ? index[c] : index[128];
    }

    private static boolean hasHigh(String f) {
        for (int i = 0; i < f.length(); i++) if (f.charAt(i) >= 128) return true;
        return false;
    }

    /** Splits on '|' outside any group or class. */
    static List<String> splitTop(String re) {
        List<String> parts = new ArrayList<>();
        int depth = 0, start = 0;
        boolean inClass = false;
        for (int i = 0; i < re.length(); i++) {
            char c = re.charAt(i);
            if (c == '\\') { i++; continue; }
            if (inClass) { if (c == ']') inClass = false; continue; }
            if (c == '[') inClass = true;
            else if (c == '(') depth++;
            else if (c == ')') depth--;
            else if (c == '|' && depth == 0) { parts.add(re.substring(start, i)); start = i + 1; }
        }
        parts.add(re.substring(start));
        return parts;
    }

    /** First characters of the regex starting at pos; null = unknown / may be empty. */
    private static String first(String re, int pos) {
        if (pos >= re.length()) return null;
        char c = re.charAt(pos);
        if (c == '(') {
            int close = closeOf(re, pos);
            if (close < 0) return null;
            if (re.startsWith("(?=", pos) || re.startsWith("(?!", pos)) return first(re, close + 1); // look-ahead takes no letters
            if (re.startsWith("(?<", pos) && !re.startsWith("(?<=", pos) && !re.startsWith("(?<!", pos)) return null; // named group
            if (re.startsWith("(?", pos) && !re.startsWith("(?:", pos)) return null;
            int body = re.startsWith("(?:", pos) ? pos + 3 : pos + 1;
            StringBuilder out = new StringBuilder();
            for (String alt : splitTop(re.substring(body, close))) {
                String f = first(alt, 0);
                if (f == null || f.isEmpty()) return null;
                out.append(f);
            }
            if (!optional(re, close + 1)) return out.toString();
            // "(?:send\\s+)?message...": the group may be skipped, so what follows it may start the match too
            int next = afterQuantifier(re, close + 1);
            String rest = next < 0 ? null : first(re, next);
            return rest == null || rest.isEmpty() ? null : out + rest;
        }
        if (c == '\\') {
            if (pos + 1 >= re.length()) return null;
            char e = re.charAt(pos + 1);
            if (optional(re, pos + 2)) return null;
            if (e == 'd') return "0123456789";
            if ("'-.,?!:".indexOf(e) >= 0) return String.valueOf(e);
            return null;
        }
        if ("[.^$)|*+?{".indexOf(c) >= 0) return null;
        if (optional(re, pos + 1)) return null;
        return String.valueOf(c);
    }

    /** True when the item ending just before pos may be skipped ("?", "*", "{0"). */
    private static boolean optional(String re, int pos) {
        if (pos >= re.length()) return false;
        char q = re.charAt(pos);
        return q == '?' || q == '*' || re.startsWith("{0", pos);
    }

    /** Where the regex goes on after an optional quantifier at pos ("?", "*", "{0,n}", each maybe lazy), or -1. */
    private static int afterQuantifier(String re, int pos) {
        int i;
        if (re.charAt(pos) == '{') { i = re.indexOf('}', pos); if (i < 0) return -1; i++; } else i = pos + 1;
        if (i < re.length() && (re.charAt(i) == '?' || re.charAt(i) == '+')) i++;
        return i;
    }

    private static int closeOf(String re, int open) {
        int depth = 0;
        boolean inClass = false;
        for (int i = open; i < re.length(); i++) {
            char c = re.charAt(i);
            if (c == '\\') { i++; continue; }
            if (inClass) { if (c == ']') inClass = false; continue; }
            if (c == '[') inClass = true;
            else if (c == '(') depth++;
            else if (c == ')' && --depth == 0) return i;
        }
        return -1;
    }
}
