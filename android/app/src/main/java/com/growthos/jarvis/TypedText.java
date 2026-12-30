package com.growthos.jarvis;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The text of a box while the owner dictates into it: what was there before, the sentences said since, and the words being
 * said now, which still change. When the owner changes the box by hand meanwhile, everything goes on from what they made of
 * it. Plain Java, unit-tested.
 */
final class TypedText {
    /** An app can take this long to show the newest text; until then it still shows the one before. */
    static final long LATE_MS = 1000;

    /** So many steps can be taken back. */
    private static final int STEPS = 50;

    private final List<String> said = new ArrayList<>();
    /** How it was before each step: the text that was there, then the sentences. */
    private final ArrayDeque<List<String>> steps = new ArrayDeque<>();
    /** What the box holds, and what it held just before: until when that may still be seen there. */
    private final Map<String, Long> put = new LinkedHashMap<>();
    private String newest;
    private long putAt = -LATE_MS;
    private String base, guess = "";
    /** So many of the sentences are in the box, and these words of the one being said. */
    private int saved;
    private String shown = "";
    /** The box was emptied in the middle of this sentence (the owner sent it): the rest of it isn't wanted. */
    private boolean gone;

    /** before = what the box holds already. */
    TypedText(String before) {
        base = newest = before;
    }

    /** The owner goes on in another box, which holds this: what no box has got yet goes there. */
    TypedText in(String now) {
        if (now.equals(newest) || !now.isEmpty() && letters(now).equals(letters(newest))) return this; // the app only made its box anew
        TypedText t = new TypedText(now);
        t.said.addAll(unsaved());
        t.guess = guess;
        t.gone = gone;
        return t;
    }

    private List<String> unsaved() { return new ArrayList<>(said.subList(Math.min(saved, said.size()), said.size())); }

    /** All of it, as the box should show it. */
    String text() { return join(whole(), guess); }

    private String whole() {
        String t = base;
        for (String s : said) t = join(t, s);
        return t;
    }

    static String join(String before, String more) {
        if (before.isEmpty() || more.isEmpty()) return before + more;
        boolean together = Character.isWhitespace(before.charAt(before.length() - 1)) || Character.isWhitespace(more.charAt(0)) || ".,?!;:\u0964".indexOf(more.charAt(0)) >= 0;
        return before + (together ? "" : " ") + more;
    }

    /** The words being said now, "" for none. */
    void guess(String words) { guess = gone ? "" : words; }

    String guess() { return guess; }

    /** The words being said are all there will be: they stay. */
    void keepGuess() { say(guess); }

    /** A whole sentence, or a new line. */
    void say(String words) {
        guess = "";
        if (!gone && !words.isEmpty()) {
            step();
            said.add(words);
        }
        gone = false;
    }

    private void step() {
        List<String> was = new ArrayList<>(said);
        was.add(0, base);
        steps.push(was);
        if (steps.size() > STEPS) steps.removeLast();
    }

    /** Takes the last step back: a sentence goes, what was deleted returns. False when there is none. */
    boolean undo() {
        guess = "";
        List<String> was = steps.poll();
        if (was == null) return false;
        base = was.remove(0);
        said.clear();
        said.addAll(was);
        return true;
    }

    /** The last thing said goes; false when nothing was said yet: what was there before stays. */
    boolean deleteLast() {
        guess = "";
        if (said.isEmpty()) return false;
        step();
        said.remove(said.size() - 1);
        return true;
    }

    boolean deleteWord() {
        guess = "";
        if (said.isEmpty()) return false;
        step();
        String last = said.remove(said.size() - 1), less = last.replaceFirst("\\s*\\S+\\s*$", "");
        if (!less.trim().isEmpty()) said.add(less);
        return true;
    }

    /** Everything goes, also what was there before. */
    void clear() {
        step();
        guess = base = "";
        said.clear();
    }

    /** This was put into the box: all that was said until now. */
    void put(String text, long at) {
        holds(text, at);
        saved = said.size();
        shown = guess;
    }

    /** It took nothing of what was put there: this is what it holds. */
    void refused(String now, long at) {
        holds(now, at);
        saved = 0;
        shown = "";
    }

    private void holds(String text, long at) {
        put.values().removeIf(until -> until < at);
        put.put(newest, at + LATE_MS);
        newest = text;
        putAt = at;
    }

    /** What the box shows just after {@link #put}: some apps write it their own way ("98765 43210" as "98765-43210"). False when it isn't the newest text. */
    boolean shows(String now, long at) {
        if (!letters(now).equals(letters(newest))) return false;
        if (!now.equals(newest)) holds(now, at);
        return true;
    }

    private static String letters(String t) { return t.replaceAll("[^\\p{L}\\p{M}\\p{N}]+", "").toLowerCase(java.util.Locale.ROOT); }

    /** Before the next change: true when the box holds something else than what was put there. Then that is what everything goes on from. */
    boolean changed(String now, long at) {
        Long until = put.get(now);
        if (now.equals(newest) || until != null && at <= until || at - putAt < LATE_MS && shows(now, at)) return false;
        List<String> more = unsaved(); // said since the box was last written
        base = now;
        said.clear();
        steps.clear();
        int from = shown.isEmpty() ? -1 : now.lastIndexOf(shown);
        if (from >= 0) base = now.substring(0, from).replaceFirst(" $", "") + now.substring(from + shown.length()); // it comes again with the whole sentence
        if (now.isEmpty() && !shown.isEmpty()) {
            if (more.isEmpty()) { gone = true; guess = ""; } else more.remove(0);
        }
        said.addAll(more);
        saved = 0;
        shown = "";
        put.clear();
        newest = now;
        return true;
    }
}
