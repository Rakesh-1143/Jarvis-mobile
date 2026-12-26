package com.growthos.jarvis;

import android.content.Intent;
import android.os.Build;
import android.speech.RecognizerIntent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A known command heard slightly wrong ("one is the date today", "turn of the torch", "open you tube"): matched on the
 * phone against {@link CommandCatalog}, before the online AI is asked (which can take many seconds or hit "too many
 * requests"). Like Home Assistant's "prefer handling commands locally". Only a clear winner counts: every word the
 * sentences differ in must sound the same, the score must be high and well ahead of any other command. Anything that
 * sends, calls, pays, deletes, posts or types is never run this way: Jarvis asks "Did you mean ...?" first.
 */
final class NearCommand {
    private NearCommand() { }

    /** Lowest score that counts (1 = the very words). In conversation mode, where the TV is heard too, {@link #STRICT}. */
    static final double ACCEPT = 0.8, STRICT = 0.88;
    /** How far the winner must be ahead of the best sentence that would do something else. */
    static final double MARGIN = 0.08;
    /** Each lower recognizer guess counts a little less. */
    static final double GUESS_STEP = 0.02;
    /** Longer sentences are no short command. */
    static final int MAX_WORDS = 10;

    /** The command a sentence was taken for. */
    static final class Match {
        final String heard, phrase, group;
        final double score;
        Match(String heard, String phrase, String group, double score) { this.heard = heard; this.phrase = phrase; this.group = group; this.score = score; }
        @Override public String toString() { return "'" + heard + "' -> '" + phrase + "' (" + Math.round(score * 100) + "%)"; }
    }

    /** How well heard words fit a known sentence: score (1 = same) and how many real words differ in sound ("hard"). */
    static final class Fit {
        final double score; final int hard;
        Fit(double score, int hard) { this.score = score; this.hard = hard; }
    }

    /** The clear best known sentence for what was heard (the guesses in the recognizer's order), or null. */
    static Match best(List<String> said, List<CommandCatalog.Entry> catalog, boolean strict) {
        if (said == null || catalog == null) return null;
        Match top = null;
        List<Match> all = new ArrayList<>();
        for (int k = 0; k < said.size(); k++) {
            String g = said.get(k);
            List<String> h = SoundsLike.words(g);
            if (h.size() < 2 || h.size() > MAX_WORDS) continue;
            java.util.Set<String> heardSounds = SoundsLike.sounds(h);
            for (CommandCatalog.Entry e : catalog) {
                if (e.words.size() < 2 || Math.abs(e.words.size() - h.size()) > 3 || Collections.disjoint(heardSounds, e.sounds)) continue; // no real word in common: a poor fit anyway
                Fit f = fit(h, e.words);
                double score = f.score - k * GUESS_STEP;
                Match m = new Match(g, e.phrase, e.group, score);
                if (f.hard == 0 && (top == null || score > top.score)) top = m;
                all.add(m);
            }
        }
        if (top == null || top.score < (strict ? STRICT : ACCEPT)) return null;
        double other = 0;
        for (Match m : all) if (!m.group.equals(top.group) && m.score > other) other = m.score;
        return top.score - other >= MARGIN ? top : null;
    }

    /** Word-level edit distance where a swapped word costs as much as it sounds different, two words may be one ("insta gram"). */
    static Fit fit(List<String> h, List<String> p) {
        int n = h.size(), m = p.size();
        double[][] d = new double[n + 1][m + 1];
        int[][] hard = new int[n + 1][m + 1];
        for (int i = 1; i <= n; i++) { d[i][0] = d[i - 1][0] + SoundsLike.weight(h.get(i - 1)); hard[i][0] = hard[i - 1][0] + (SoundsLike.filler(h.get(i - 1)) ? 0 : 1); }
        for (int j = 1; j <= m; j++) { d[0][j] = d[0][j - 1] + SoundsLike.weight(p.get(j - 1)); hard[0][j] = hard[0][j - 1] + (SoundsLike.filler(p.get(j - 1)) ? 0 : 1); }
        for (int i = 1; i <= n; i++) {
            for (int j = 1; j <= m; j++) {
                String a = h.get(i - 1), b = p.get(j - 1);
                double s = SoundsLike.sim(a, b), w = Math.max(SoundsLike.weight(a), SoundsLike.weight(b));
                double best = d[i - 1][j - 1] + (1 - s) * w;
                int hb = hard[i - 1][j - 1] + (s < SoundsLike.SOFT && !(SoundsLike.filler(a) && SoundsLike.filler(b)) ? 1 : 0);
                double del = d[i - 1][j] + SoundsLike.weight(a);
                int hd = hard[i - 1][j] + (SoundsLike.filler(a) ? 0 : 1);
                if (del < best || del == best && hd < hb) { best = del; hb = hd; }
                double ins = d[i][j - 1] + SoundsLike.weight(b);
                int hi = hard[i][j - 1] + (SoundsLike.filler(b) ? 0 : 1);
                if (ins < best || ins == best && hi < hb) { best = ins; hb = hi; }
                if (i >= 2) { // two heard words are one ("g mail" for "gmail")
                    double s2 = SoundsLike.sim(h.get(i - 2) + a, b), c = d[i - 2][j - 1] + (1 - s2) * SoundsLike.weight(b) + 0.05;
                    int h2 = hard[i - 2][j - 1] + (s2 < SoundsLike.SOFT ? 1 : 0);
                    if (c < best || c == best && h2 < hb) { best = c; hb = h2; }
                }
                if (j >= 2) { // one heard word is two ("playstore" for "play store")
                    double s2 = SoundsLike.sim(a, p.get(j - 2) + b), c = d[i - 1][j - 2] + (1 - s2) * SoundsLike.weight(a) + 0.05;
                    int h2 = hard[i - 1][j - 2] + (s2 < SoundsLike.SOFT ? 1 : 0);
                    if (c < best || c == best && h2 < hb) { best = c; hb = h2; }
                }
                d[i][j] = best; hard[i][j] = hb;
            }
        }
        double total = Math.max(d[n][0], d[0][m]);
        return new Fit(total <= 0 ? 0 : 1 - d[n][m] / total, hard[n][m]);
    }

    /** True when any reading of what was heard has a risky word (send, pay, delete, post...): the match is then never run alone. */
    static boolean anySensitive(List<String> heard) {
        if (heard != null) for (String h : heard) if (AgentRules.sensitive(h)) return true;
        return false;
    }

    /** Kinds of command that only look, or change something the owner can change straight back: these may run at once. */
    static boolean runsAlone(String phrase, VoiceCommand c) {
        if (c == null || AgentRules.sensitive(phrase)) return false;
        // Airplane mode, mobile data, hotspot and location cut the phone off or change what it shares: a guess only asks.
        if (c.type == VoiceCommand.Type.TOGGLE && phrase.matches(".*\\b(?:airplane|aeroplane|flight|mobile data|data|hotspot|location|gps)\\b.*")) return false;
        switch (c.type) {
            case TIME: case DATE: case BATTERY: case TORCH: case VOLUME: case TOGGLE: case DND: case SCROLL: case BACK: case HOME: case RECENTS:
            case MEDIA: case SCREENSHOT: case LOCK: case READ_SCREEN: case READ_NOTIFICATIONS: case NOTIFICATIONS: case BRIGHTNESS: case RINGER:
            case ROTATE: case WEATHER: case NEWS: case NEXT_ALARM: case CALENDAR: case MISSED_CALLS: case HELP: case FIND_PHONE: case REPEAT:
            case READ_NOTES: case OPEN_APP:
                return true;
            default:
                return false; // calls, messages, typing, deleting, paying ...: asked first
        }
    }

    /**
     * The hook before the AI for a sentence the parser couldn't read (CommandRunner): true when a near match was run
     * or asked about. A job inside a longer request (askBrain) is matched on its own words.
     */
    static boolean take(WakeWordService s, String heard, VoiceCommand asHeard, List<String> guesses, List<AppMatcher.App> apps, boolean fromBrain) {
        boolean part = asHeard.askBrain;
        if (fromBrain && !part) return false; // the AI's own reading: not a heard sentence
        final String said = part ? asHeard.target : heard;
        List<String> tried = new ArrayList<>();
        tried.add(said);
        if (!part && guesses != null) for (String g : guesses) if (g != null && !tried.contains(g)) tried.add(g);
        Match m;
        try {
            List<String> appNames = new ArrayList<>();
            if (apps != null) for (AppMatcher.App a : apps) if (!WhatsAppSender.blocked(a.packageName)) appNames.add(a.label);
            m = best(tried, CommandCatalog.all(appNames, s.phoneLocked() ? null : s.people.labels()), s.sessionListen);
        } catch (RuntimeException e) { ErrorLog.ignored("NearCommand.take", e); return false; }
        if (m == null) return false;
        final VoiceCommand v = VoiceCommand.parse(m.phrase);
        if (v.type == VoiceCommand.Type.UNKNOWN) return false;
        final String phrase = m.phrase;
        if (anySensitive(tried) && runsAlone(phrase, v)) return false; // "post the video" is never turned into "pause the video", even by a lower guess
        if (runsAlone(phrase, v)) {
            s.remember(said, "heard '" + m.heard + "', matched '" + phrase + "'");
            s.commands.execute(phrase, v, Collections.singletonList(phrase), apps, part);
            return true;
        }
        // A call, a message ...: never run on a near match. Asked once, never over the room or in the middle of a chain.
        if (part || s.sessionListen) return false;
        s.remember(said, "heard '" + m.heard + "', maybe '" + phrase + "': asking");
        final List<AppMatcher.App> appList = apps;
        s.say("Boss, did you mean: " + phrase + "?", () -> s.listen(r -> {
            AnswerYesNo.Answer a = AnswerYesNo.Answer.UNCLEAR;
            for (String g : r) { a = AnswerYesNo.read(g); if (a != AnswerYesNo.Answer.UNCLEAR) break; }
            if (a == AnswerYesNo.Answer.YES) { s.remember(said, "yes: " + phrase); s.commands.execute(phrase, v, Collections.singletonList(phrase), appList, false); return; }
            boolean empty = r.isEmpty() || r.get(0) == null || r.get(0).trim().isEmpty();
            if (a == AnswerYesNo.Answer.NO || empty) { s.remember(said, "not '" + phrase + "': nothing done"); s.say("Okay Boss.", s::endInteraction); return; }
            s.talk.handleCommand(r); // something else entirely: a new request
        }));
        return true;
    }

    /** API 33+: tells the recognizer which words to expect (the top commands, app and contact names). Shared listen code calls this. */
    static void bias(WakeWordService s, Intent i) {
        if (Build.VERSION.SDK_INT < 33) return;
        try {
            List<String> appNames = new ArrayList<>();
            for (AppMatcher.App a : s.launcherApps()) if (!WhatsAppSender.blocked(a.packageName)) appNames.add(a.label); // never a bank's name
            i.putStringArrayListExtra(RecognizerIntent.EXTRA_BIASING_STRINGS, CommandCatalog.hints(appNames, null)); // contact names are never hints: not read here
        } catch (RuntimeException e) { ErrorLog.ignored("NearCommand.bias", e); }
    }
}
