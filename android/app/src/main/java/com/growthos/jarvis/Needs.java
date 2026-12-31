package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The words a pattern can't match without: "^(?:turn|switch) on (.+)$" needs "turn on " or "switch on ". It reads the regex
 * once and only claims what is certain; for anything it doesn't know (other flags, unusual signs) it claims nothing, and
 * {@link Pattern} then always asks the engine. NeedsTest holds every pattern of the app against real sentences.
 */
final class Needs {
    /** The most texts one piece may stand for before they are kept as a need of their own; the most words of one need. */
    private static final int TEXTS = 40, WORDS = 400, SIGNS = 20;
    private static final String[][] NONE = {};
    /** Stands for any digit, also those of other scripts (Android's engine takes them for \\d). */
    static final String DIGIT = "\0";

    /** A piece of the pattern: every text it can be (null: too many to list), and needs: the text must have one word of each. */
    private static final class Piece {
        Set<String> texts;
        final List<Set<String>> needs = new ArrayList<>();
        boolean ahead; // looks ahead or behind: takes no room itself

        /** Its texts become a need, when they say something: not when it can be empty. */
        void keep(Set<String> words) {
            Set<String> w = useful(words);
            if (w != null) needs.add(w);
        }

        /** The need that rules out most, or null. */
        Set<String> best() {
            if (texts != null) return useful(texts);
            Set<String> best = null;
            for (Set<String> n : needs) if (best == null || worth(n) > worth(best)) best = n;
            return best;
        }
    }

    private static final class Unknown extends RuntimeException {
        Unknown() { super("not a pattern to look into", null, false, false); }
    }

    private final String r;
    private int i;

    private Needs(String regex) { r = regex; }

    /** The needs of this pattern, the strongest first; empty when nothing is certain. Each is a list of words of which a matching text has at least one. */
    static String[][] of(String regex, int flags) {
        if (flags != 0) return NONE;
        Piece all;
        try {
            Needs n = new Needs(regex);
            all = n.either();
            if (n.i != regex.length()) return NONE;
        } catch (Unknown | StringIndexOutOfBoundsException | NumberFormatException | StackOverflowError e) { return NONE; }
        if (all.texts != null) all.keep(all.texts);
        List<Set<String>> needs = all.needs;
        Collections.sort(needs, (a, b) -> worth(b) - worth(a));
        String[][] out = new String[Math.min(3, needs.size())][];
        for (int k = 0; k < out.length; k++) out[k] = needs.get(k).toArray(new String[0]);
        return out;
    }

    private static int worth(Set<String> words) {
        int least = 6;
        for (String w : words) least = Math.min(least, w.length());
        return least * 100 - words.size();
    }

    /** Without the words that hold another one ("please send" when "send" is there too); null: says nothing. */
    private static Set<String> useful(Set<String> words) {
        for (String w : words) if (w.isEmpty()) return null;
        if (words.size() < 2 || words.size() > 64) return words;
        Set<String> out = new LinkedHashSet<>();
        for (String w : words) {
            boolean spare = false;
            for (String o : words) if (o != w && o.length() < w.length() && w.contains(o)) { spare = true; break; }
            if (!spare) out.add(w);
        }
        return out;
    }

    /** "a|b|c" up to its closing bracket or the end. */
    private Piece either() {
        Piece one = row();
        if (i >= r.length() || r.charAt(i) != '|') return one;
        Set<String> texts = new LinkedHashSet<>(), best = new LinkedHashSet<>();
        for (Piece way = one; ; way = row()) {
            if (texts != null && way.texts != null && texts.size() + way.texts.size() <= TEXTS) texts.addAll(way.texts); else texts = null;
            Set<String> need = best == null ? null : way.best();
            if (need == null || best.size() + need.size() > WORDS) best = null; else best.addAll(need);
            if (i >= r.length() || r.charAt(i) != '|') break;
            i++;
        }
        Piece p = new Piece();
        p.texts = texts;
        if (texts == null && best != null) p.needs.add(best);
        return p;
    }

    /** One piece after the other: "send (?:a )?message to". */
    private Piece row() {
        Piece p = new Piece();
        Set<String> run = Collections.singleton("");
        boolean exact = true;
        while (i < r.length() && r.charAt(i) != '|' && r.charAt(i) != ')') {
            Piece q = item();
            if (q == null) continue;
            if (q.ahead) { exact = false; if (q.texts != null) p.keep(q.texts); else p.needs.addAll(q.needs); continue; }
            if (q.texts != null && run.size() * q.texts.size() <= TEXTS) {
                Set<String> longer = new LinkedHashSet<>();
                for (String a : run) for (String b : q.texts) longer.add(a + b);
                run = longer;
                continue;
            }
            exact = false;
            p.keep(run);
            p.needs.addAll(q.needs);
            run = q.texts != null ? q.texts : Collections.singleton("");
        }
        if (exact) p.texts = run; else p.keep(run);
        return p;
    }

    /** One sign, group or class with what follows it (?, *, +, {2,3}). Null: it takes no room and says nothing. */
    private Piece item() {
        char c = r.charAt(i);
        Piece a;
        if (c == '(') a = group();
        else if (c == '[') a = letters();
        else if (c == '\\') a = escaped();
        else if (c == '^' || c == '$') { i++; a = null; }
        else if (c == '.') { i++; a = new Piece(); }
        else if (c == '*' || c == '+' || c == '?' || c == '{' || c == '}' || c == ']' || Character.isSurrogate(c)) throw new Unknown();
        else { i++; a = text(String.valueOf(c)); }
        if (i >= r.length()) return a;
        char q = r.charAt(i);
        if (q != '?' && q != '*' && q != '+' && q != '{') return a;
        i++;
        boolean none = q == '?' || q == '*', many = q != '?';
        if (q == '{') {
            int end = r.indexOf('}', i);
            none = Integer.parseInt(r.substring(i, end).split(",", 2)[0].trim()) == 0;
            i = end + 1;
        }
        if (i < r.length() && (r.charAt(i) == '?' || r.charAt(i) == '+')) i++; // as few, or as many as there are
        if (a == null) return null;
        Piece p = new Piece();
        if (none) {
            if (!many && !a.ahead && a.texts != null && a.texts.size() < TEXTS) { p.texts = new LinkedHashSet<>(a.texts); p.texts.add(""); }
            return p;
        }
        if (a.texts != null) p.keep(a.texts); else p.needs.addAll(a.needs);
        return p;
    }

    private static Piece text(String t) {
        Piece p = new Piece();
        p.texts = Collections.singleton(t);
        return p;
    }

    private Piece group() {
        i++;
        boolean ahead = false, not = false;
        if (r.startsWith("?", i)) {
            if (r.startsWith("?:", i) || r.startsWith("?>", i)) i += 2;
            else if (r.startsWith("?=", i)) { i += 2; ahead = true; }
            else if (r.startsWith("?!", i)) { i += 2; not = true; }
            else if (r.startsWith("?<=", i)) { i += 3; ahead = true; }
            else if (r.startsWith("?<!", i)) { i += 3; not = true; }
            else if (r.startsWith("?<", i)) i = r.indexOf('>', i) + 1; // a name
            else if (r.startsWith("?s)", i)) { i += 3; return null; }
            else throw new Unknown(); // "(?i)" and other flags
        }
        Piece p = either();
        if (r.charAt(i) != ')') throw new Unknown();
        i++;
        if (not) return null;
        p.ahead = ahead;
        return p;
    }

    /** "[ae]": one of a few letters; any other class can be anything. */
    private Piece letters() {
        int from = ++i;
        Set<String> few = new LinkedHashSet<>();
        if (r.charAt(i) == '^') { few = null; i++; }
        if (r.charAt(i) == ']') throw new Unknown();
        for (int deep = 1; ; i++) {
            char c = r.charAt(i);
            if (c == ']' && --deep == 0) break;
            if (c == '\\') {
                char e = r.charAt(++i);
                if (e == 'Q') throw new Unknown();
                if (Character.isLetterOrDigit(e) || Character.isSurrogate(e)) few = null; else if (few != null) few.add(String.valueOf(e));
            } else if (c == '[') { deep++; few = null; }
            else if (c == '&' || Character.isSurrogate(c)) few = null;
            else if (c == '-' && i > from && r.charAt(i + 1) != ']') {
                char a = r.charAt(i - 1), z = r.charAt(i + 1);
                if (few == null || !Character.isLetterOrDigit(a) || !Character.isLetterOrDigit(z) || z - a > SIGNS) few = null;
                else for (char k = a; k <= z; k++) few.add(String.valueOf(k));
            } else if (few != null) few.add(String.valueOf(c));
        }
        i++;
        Piece p = new Piece();
        if (few != null && few.size() <= SIGNS) p.texts = few;
        return p;
    }

    private Piece escaped() {
        char c = r.charAt(i + 1);
        i += 2;
        if ("bBAzZG".indexOf(c) >= 0) return null;
        if (c == 'd') { Piece p = new Piece(); p.needs.add(Collections.singleton(DIGIT)); return p; }
        if ("DsSwWhHvVRX".indexOf(c) >= 0) return new Piece();
        if (c == 'p' || c == 'P') { i = r.charAt(i) == '{' ? r.indexOf('}', i) + 1 : i + 1; return new Piece(); }
        if (c >= '1' && c <= '9') { while (i < r.length() && Character.isDigit(r.charAt(i))) i++; return new Piece(); } // the same as a group before
        if (c == 'n') return text("\n");
        if (c == 't') return text("\t");
        if (c == 'r') return text("\r");
        if (c == 'u') {
            char u = (char) Integer.parseInt(r.substring(i, i + 4), 16);
            i += 4;
            if (Character.isSurrogate(u)) throw new Unknown();
            return text(String.valueOf(u));
        }
        if (c == 'Q') {
            int end = r.indexOf("\\E", i);
            if (end < 0) throw new Unknown();
            String t = r.substring(i, end);
            i = end + 2;
            if (i < r.length() && "?*+{".indexOf(r.charAt(i)) >= 0) throw new Unknown(); // is about the last letter only
            return text(t);
        }
        if (Character.isLetterOrDigit(c) || Character.isSurrogate(c)) throw new Unknown();
        return text(String.valueOf(c));
    }
}
