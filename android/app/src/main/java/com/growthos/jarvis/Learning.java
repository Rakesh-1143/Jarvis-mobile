package com.growthos.jarvis;

import android.content.Context;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What Jarvis learns from use, so it gets better by itself:
 * - app names: "cloud" means Claude (learned when Gemini works it out, when the owner corrects
 *   "wrong app" / "I meant X", or teaches "when I say X open Y"). Next time it works at once, offline.
 * - screen jobs: the steps that worked (or failed) for a job, given to the screen agent as a tip next time.
 * - misses: commands Jarvis could not do (also screen steps that failed), counted, so the owner can see them and teach Jarvis.
 * - doubts: a bare "no" / "not that" right after an action marks it a mistake; Jarvis asks what it should have done
 *   (the answer becomes a lesson, see Lessons) and, next time those words come, checks before doing the same again.
 * Kept in the app's private files on the phone. Never code changes: only these small lists.
 * Money and password apps are never learned. "What have you learned" reads it; "forget what you learned" clears it.
 */
final class Learning {
    private Learning() { }

    static final int MAX_NAMES = 60, MAX_JOBS = 30, MAX_MISSES = 40, MAX_STEPS = 12, MAX_DOUBTS = 30;
    /** How soon after an action a bare "no" / "not that" still means "that was a mistake". */
    static final long DOUBT_MS = 30 * 1000L;

    static final class Name {
        final String spoken, pkg, label;
        Name(String spoken, String pkg, String label) { this.spoken = spoken; this.pkg = pkg; this.label = label; }
    }

    static final class Job {
        final String goal; final boolean ok; final List<String> steps;
        Job(String goal, boolean ok, List<String> steps) { this.goal = goal; this.ok = ok; this.steps = steps; }
    }

    static final class Miss {
        final String what; int count;
        Miss(String what, int count) { this.what = what; this.count = count; }
    }

    /** A request the owner said "no" to right after Jarvis did it: checked with them before it is done again. */
    static final class Doubt {
        final String key, what; int count;
        Doubt(String key, String what, int count) { this.key = key; this.what = what; this.count = count; }
    }

    /** Everything learned, oldest first. Pure Java, unit-tested. */
    static final class Book {
        final List<Name> names = new ArrayList<>();
        final List<Job> jobs = new ArrayList<>();
        final List<Miss> misses = new ArrayList<>();
        final List<Doubt> doubts = new ArrayList<>();

        /** Notes "the owner said no right after I did this for these words". False when the words are too short to mean anything. */
        boolean doubt(String when, String what) {
            String k = Lessons.key(when == null ? "" : when);
            if (k.isEmpty() || k.length() > 160) return false;
            String w = field(what == null ? "" : what.trim());
            if (w.length() > 120) w = w.substring(0, 120);
            for (int i = 0; i < doubts.size(); i++) {
                Doubt d = doubts.get(i);
                if (d.key.equals(k)) { doubts.remove(i); doubts.add(new Doubt(k, w.isEmpty() ? d.what : w, d.count + 1)); return true; }
            }
            doubts.add(new Doubt(k, w, 1));
            while (doubts.size() > MAX_DOUBTS) doubts.remove(0);
            return true;
        }

        /** The doubt for exactly these words (filler ignored), or null. Similar words never match: no over-guessing. */
        Doubt doubtFor(String heard) {
            String k = Lessons.key(heard == null ? "" : heard);
            if (k.isEmpty()) return null;
            for (Doubt d : doubts) if (d.key.equals(k)) return d;
            return null;
        }

        boolean clearDoubt(String heard) {
            String k = Lessons.key(heard == null ? "" : heard);
            for (int i = doubts.size() - 1; i >= 0; i--) if (doubts.get(i).key.equals(k)) { doubts.remove(i); return true; }
            return false;
        }

        boolean learnName(String spoken, String pkg, String label) {
            String k = spokenKey(spoken);
            if (k.isEmpty() || k.length() > 40 || pkg == null || pkg.isEmpty()) return false;
            forgetName(k);
            names.add(new Name(k, field(pkg), field(label == null ? "" : label)));
            while (names.size() > MAX_NAMES) names.remove(0);
            return true;
        }

        boolean forgetName(String spoken) {
            String k = spokenKey(spoken);
            boolean gone = false;
            for (int i = names.size() - 1; i >= 0; i--) if (names.get(i).spoken.equals(k)) { names.remove(i); gone = true; }
            return gone;
        }

        String pkgFor(String spoken) {
            String k = spokenKey(spoken);
            for (Name n : names) if (n.spoken.equals(k)) return n.pkg;
            return null;
        }

        Map<String, String> nameMap() {
            Map<String, String> m = new HashMap<>();
            for (Name n : names) m.put(n.spoken, n.pkg);
            return m;
        }

        /** Keeps one "worked" and one "failed" record per job; the newest replaces the old one. */
        boolean learnJob(String goal, boolean ok, List<String> log) {
            String g = field(goal == null ? "" : goal.trim());
            List<String> steps = cleanSteps(log, ok);
            if (goalKey(g).isEmpty() || steps.isEmpty()) return false;
            for (int i = jobs.size() - 1; i >= 0; i--) if (jobs.get(i).ok == ok && sameGoal(jobs.get(i).goal, g)) jobs.remove(i);
            jobs.add(new Job(g.length() > 200 ? g.substring(0, 200) : g, ok, steps));
            while (jobs.size() > MAX_JOBS) jobs.remove(0);
            return true;
        }

        /** A tip for the screen agent, or null when nothing is known about this job. */
        String jobHint(String goal) {
            Job good = null, bad = null;
            int gi = -1, bi = -1;
            for (int i = 0; i < jobs.size(); i++) {
                Job j = jobs.get(i);
                if (!sameGoal(j.goal, goal)) continue;
                if (j.ok) { good = j; gi = i; } else { bad = j; bi = i; }
            }
            if (good == null && bad == null) return null;
            StringBuilder b = new StringBuilder();
            if (good != null) b.append("Last time a job like this worked with these steps (the screen may differ, so check it first): ").append(numbered(good.steps)).append('.');
            if (bad != null && bi > gi) {
                if (b.length() > 0) b.append(' ');
                b.append("The most recent try did not work. It did: ").append(numbered(bad.steps)).append(". Try a different way.");
            }
            return b.toString();
        }

        void miss(String heard) {
            String w = field(heard == null ? "" : heard.trim());
            if (w.isEmpty()) return;
            if (w.length() > 120) w = w.substring(0, 120);
            String k = AppMatcher.norm(w);
            for (int i = 0; i < misses.size(); i++) {
                Miss m = misses.get(i);
                if (AppMatcher.norm(m.what).equals(k)) { misses.remove(i); m.count++; misses.add(m); return; }
            }
            misses.add(new Miss(w, 1));
            while (misses.size() > MAX_MISSES) {
                // Drop the least repeated, oldest first.
                int drop = 0;
                for (int i = 1; i < misses.size(); i++) if (misses.get(i).count < misses.get(drop).count) drop = i;
                misses.remove(drop);
            }
        }

        /** The most repeated misses, most first. */
        List<Miss> topMisses(int n) {
            List<Miss> m = new ArrayList<>(misses);
            Collections.reverse(m); // newest first on ties
            m.sort((a, b) -> b.count - a.count);
            return m.subList(0, Math.min(n, m.size()));
        }

        boolean isEmpty() { return names.isEmpty() && jobs.isEmpty() && misses.isEmpty() && doubts.isEmpty(); }

        /** One line each: N name pkg label / J 1|0 goal step... / M count what. Tabs separate fields. */
        List<String> lines() {
            List<String> out = new ArrayList<>();
            for (Name n : names) out.add("N\t" + n.spoken + "\t" + n.pkg + "\t" + n.label);
            for (Job j : jobs) out.add("J\t" + (j.ok ? "1" : "0") + "\t" + j.goal + (j.steps.isEmpty() ? "" : "\t" + String.join("\t", j.steps)));
            for (Miss m : misses) out.add("M\t" + m.count + "\t" + m.what);
            for (Doubt d : doubts) out.add("D\t" + d.count + "\t" + d.key + "\t" + d.what);
            return out;
        }

        static Book parse(List<String> lines) {
            Book b = new Book();
            for (String l : lines) {
                String[] f = l.split("\t", -1);
                try {
                    if (f[0].equals("N") && f.length >= 4) b.names.add(new Name(f[1], f[2], f[3]));
                    else if (f[0].equals("J") && f.length >= 4) {
                        List<String> steps = new ArrayList<>();
                        for (int i = 3; i < f.length; i++) if (!f[i].isEmpty()) steps.add(f[i]);
                        b.jobs.add(new Job(f[2], f[1].equals("1"), steps));
                    } else if (f[0].equals("M") && f.length >= 3) b.misses.add(new Miss(f[2], Math.max(1, Integer.parseInt(f[1]))));
                    else if (f[0].equals("D") && f.length >= 4 && !f[2].isEmpty()) b.doubts.add(new Doubt(f[2], f[3], Math.max(1, Integer.parseInt(f[1]))));
                } catch (Exception ex) { ErrorLog.ignored("Learning.parse", ex); } // skip a broken line, keep the rest
            }
            return b;
        }
    }

    /** "The Cloud app" -> "cloud". Same cleaning AppMatcher uses for a spoken app name. */
    static String spokenKey(String s) {
        return AppMatcher.norm(s).replaceFirst("^(?:the|my)\\s+", "").replaceFirst("\\s+(?:app|application)$", "").trim();
    }

    private static final String FILLER = "(?:please|the|a|an|my|me|for|boss|jarvis|kalki|and|then|to|on|in|of|it|can|you|now)";

    /** A job's words without filler, for "is this the same job?". */
    static String goalKey(String goal) {
        return AppMatcher.norm(goal).replaceAll("\\b" + FILLER + "\\b", " ").replaceAll("\\s+", " ").trim();
    }

    static boolean sameGoal(String a, String b) {
        String x = goalKey(a), y = goalKey(b);
        if (x.isEmpty() || y.isEmpty()) return false;
        return x.equals(y) || Math.min(x.length(), y.length()) >= 8 && AppMatcher.similarity(x, y) >= 0.85;
    }

    /** The agent's log as short reusable steps: no element numbers (they change), no owner answers, no failed steps for a success. */
    static List<String> cleanSteps(List<String> log, boolean ok) {
        List<String> out = new ArrayList<>();
        if (log == null) return out;
        for (String l : log) {
            if (l == null || l.startsWith("Asked the owner")) continue;
            boolean bad = l.contains("(failed)") || l.contains("no such element") || l.contains("not installed") || l.contains("cannot be opened")
                    || l.startsWith("Unknown action") || l.startsWith("type:") || l.startsWith("Waited");
            if (ok && bad) continue;
            String s = field(l.replaceAll("\\[\\d+\\]\\s*", "")).trim();
            if (s.isEmpty()) continue;
            if (s.length() > 120) s = s.substring(0, 120);
            out.add(s);
        }
        return out.size() > MAX_STEPS ? new ArrayList<>(out.subList(out.size() - MAX_STEPS, out.size())) : out;
    }

    private static String numbered(List<String> steps) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < steps.size(); i++) b.append(i == 0 ? "" : "; ").append(i + 1).append(") ").append(steps.get(i));
        return b.toString();
    }

    /** No tabs or new lines inside a field. */
    private static String field(String s) { return s.replaceAll("[\\t\\r\\n]+", " "); }

    /** Results (as written to Jarvis's command log) that mean "I could not do what was asked", including a screen step that failed. */
    static boolean isMiss(String result) {
        return result != null && (result.startsWith("not understood") || result.startsWith("app not found") || result.startsWith("not a known command")
                || result.startsWith("contact not found") || isStepFail(result));
    }

    /** A step on the screen that didn't work: the thing to tap or the item wasn't there, the chat or device wasn't found. */
    static boolean isStepFail(String result) {
        return result != null && (result.startsWith("nothing called ") || result.startsWith("could not tap") || result.startsWith("no item ")
                || result.startsWith("could not open chat") || result.startsWith("mail: could not tap") || result.startsWith("results shown, could not start")
                || result.startsWith("connect: ") && result.contains(" not listed") || result.equals("screen record tile not found"));
    }

    private static final java.util.regex.Pattern THAT_WAS_WRONG = java.util.regex.Pattern.compile(
            "^(?:no+(?:\\s+no+)*|nope|nah|not that|not this|not that one|wrong|that's not it|that is not it|that's not right|that is not right|"
            + "that's not what i (?:asked|said|wanted|meant)(?: for)?|that is not what i (?:asked|said|wanted|meant)(?: for)?|i didn't (?:ask|say|want|mean) (?:for )?that|"
            + "i did not (?:ask|say|want|mean) (?:for )?that|why did you do that|what are you doing|kadu|kaadu|adi kaadu|adi kadu|idi kaadu|nahi|nahin)$");

    /** A bare "no" / "not that" / "that's not what I asked": said right after an action, it means the action was a mistake. */
    static boolean saysThatWasWrong(String text) {
        String t = text == null ? "" : text.toLowerCase(java.util.Locale.ROOT).replaceAll("[.,!?]+", " ").replaceAll("\\s+", " ").trim()
                .replaceFirst("^(?:hey\\s+)?(?:jarvis|kalki)\\s+", "").replaceFirst("\\s+(?:jarvis|kalki|boss)$", "");
        return THAT_WAS_WRONG.matcher(t).matches();
    }

    /** Commands that do something a "no" can be about (not answers like the time, not "no" to a question). */
    static boolean doubtWorthy(VoiceCommand.Type t) {
        if (t == null) return false;
        switch (t) {
            case OPEN_APP: case TAP: case PLAY_ITEM: case SEARCH: case MEDIA: case TOGGLE: case SCREEN_CMD: case TYPE: case TYPE_IN:
            case NAVIGATE: case OPEN_CHAT: case SCREEN_TASK: case SETTINGS: case VOLUME: case VOLUME_SET: case BRIGHTNESS: case DND:
            case RINGER: case TORCH: case ALARM: case TIMER: case REMINDER: case REMINDER_PLAN: case NOTE: case LIST_ADD: case OPEN_SCREEN:
            case MAP_SEARCH: case PHONE_ACTION: case CLOSE_APP: case COPY_TEXT: case TEXT_EDIT: case ROTATE: case SCREEN_TIMEOUT: case STREAM_VOLUME:
                return true;
            default:
                return false;
        }
    }

    /** "opened Spotify; screen: …" → "opened Spotify", short enough to say back. */
    static String whatIDid(String result) {
        String r = result == null ? "" : result.replaceAll(";.*$", "").replaceAll("\\s+", " ").trim();
        if (r.isEmpty() || r.startsWith("understood as")) return "did that";
        return r.length() > 60 ? r.substring(0, 60).trim() : r;
    }

    /** What Jarvis says for "what have you learned". */
    static String speak(Book b) {
        if (b.isEmpty()) return "Boss, I haven't learned anything new yet. When I get an app name wrong, say: wrong app, or: I meant, and the app.";
        StringBuilder s = new StringBuilder("Boss, ");
        if (!b.names.isEmpty()) {
            s.append("I learned ").append(b.names.size()).append(b.names.size() == 1 ? " app name. " : " app names. ");
            for (int i = Math.max(0, b.names.size() - 5); i < b.names.size(); i++) {
                Name n = b.names.get(i);
                s.append(n.spoken).append(" means ").append(n.label.isEmpty() ? n.pkg : n.label).append(". ");
            }
        }
        int good = 0;
        for (Job j : b.jobs) if (j.ok) good++;
        if (good > 0) s.append("I remember how to do ").append(good).append(good == 1 ? " screen job. " : " screen jobs. ");
        if (!b.doubts.isEmpty()) s.append(b.doubts.size() == 1 ? "One thing you said no to; " : b.doubts.size() + " things you said no to; ").append("I'll check with you before doing them again. ");
        List<Miss> top = b.topMisses(3);
        if (!top.isEmpty()) {
            s.append("Things I couldn't do: ");
            for (Miss m : top) s.append(m.what).append(m.count > 1 ? ", " + m.count + " times. " : ". ");
            s.append("You can teach me. Say: when I say, a word, open, an app.");
        }
        return s.toString().trim();
    }

    // ---------- on the phone ----------

    private static Book book;

    private static File file(Context c) { return new File(c.getFilesDir(), "learned.txt"); }

    /** Loads once and gives the learned app names to AppMatcher. Cheap after the first call. */
    static synchronized Book load(Context c) {
        if (book == null) {
            List<String> lines = new ArrayList<>();
            try { File f = file(c); if (f.exists()) lines = Files.readAllLines(f.toPath(), StandardCharsets.UTF_8); } catch (Exception ex) { ErrorLog.ignored("Learning.load", ex); }
            book = Book.parse(lines);
            AppMatcher.learned = book.nameMap();
        }
        return book;
    }

    private static void save(Context c) {
        AppMatcher.learned = book.nameMap();
        try { Files.write(file(c).toPath(), String.join("\n", book.lines()).getBytes(StandardCharsets.UTF_8)); } catch (Exception ex) { ErrorLog.ignored("Learning.save", ex); }
    }

    /** Learns spoken words -> app. Refuses money and password apps. Returns true if learned. */
    static synchronized boolean learnApp(Context c, String spoken, AppMatcher.App app) {
        if (app == null || WhatsAppSender.blocked(app.packageName) || WhatsAppSender.payApp(app.packageName)) return false;
        if (!load(c).learnName(spoken, app.packageName, app.label)) return false;
        save(c);
        return true;
    }

    static synchronized boolean forgetApp(Context c, String spoken) {
        if (!load(c).forgetName(spoken)) return false;
        save(c);
        return true;
    }

    static synchronized void learnJob(Context c, String goal, boolean ok, List<String> log) {
        if (load(c).learnJob(goal, ok, log)) save(c);
    }

    static synchronized String jobHint(Context c, String goal) { return load(c).jobHint(goal); }

    static synchronized void miss(Context c, String heard) { load(c).miss(heard); save(c); }

    /** The sentences that weren't understood ("clear history"); learned names, jobs and corrections stay. */
    static synchronized void forgetMisses(Context c) { load(c).misses.clear(); save(c); }

    static synchronized String speak(Context c) { return speak(load(c)); }

    static synchronized void doubt(Context c, String when, String what) { if (load(c).doubt(when, what)) save(c); }

    static synchronized Doubt doubtFor(Context c, String heard) { return load(c).doubtFor(heard); }

    static synchronized void clearDoubt(Context c, String heard) { if (load(c).clearDoubt(heard)) save(c); }

    /** Counts for the setup screen: app names, screen jobs that worked, misses. */
    static synchronized int[] counts(Context c) {
        Book b = load(c);
        int good = 0;
        for (Job j : b.jobs) if (j.ok) good++;
        return new int[]{b.names.size(), good, b.misses.size()};
    }

    static synchronized void clear(Context c) {
        book = new Book();
        AppMatcher.learned = Collections.emptyMap();
        file(c).delete();
    }
}
