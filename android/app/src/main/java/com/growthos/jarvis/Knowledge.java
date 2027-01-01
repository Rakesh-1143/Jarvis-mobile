package com.growthos.jarvis;

import android.content.Context;
import android.os.SystemClock;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import org.json.JSONException;

/**
 * How a question gets its answer. What the phone knows for sure is said at once ({@link Facts}). Other questions go to
 * the AI the short way ({@link AskAi}), with what the news and Wikipedia say when the answer may have changed. Without
 * a key or the internet Jarvis says what it knows, and since when. Only what is left goes the old ways (the brain,
 * Wikipedia's first lines).
 */
final class Knowledge {
    private Knowledge() { }

    /** What the phone itself knows about it, or null. */
    private static Facts.Fact fact(Context c, String heard) {
        String word = WordFacts.answer(heard); // "opposite of hot", "past tense of go"
        if (word == null) word = NumberFacts.answer(heard); // "is 97 a prime number"
        return word != null ? new Facts.Fact(word, true) : Facts.get(c).find(heard, Calendar.getInstance());
    }

    /**
     * Says the answer when the phone knows it, and is then done with the request. While an AI can be asked, only what
     * never changes is said, and only in English: the AI answers in the owner's language. Main thread.
     */
    static boolean known(WakeWordService s, String heard, List<String> guesses, List<AppMatcher.App> apps) {
        boolean ai = GeminiClient.hasKey(s) && GeminiClient.online(s);
        String words = null;
        if (ai) {
            boolean taught = !s.phoneLocked() && !Lessons.forCheck(s, guesses).isEmpty(); // "when I say father of the nation I mean Dad"
            Facts.Fact f = taught || Questions.local(heard) || !AnswerLanguage.note(s).isEmpty() ? null : fact(s, heard);
            if (f != null && f.stable) words = f.words;
        } else {
            if ((words = AboutJarvis.talk(heard)) == null) words = NoKeyAnswer.mood(heard);
            List<String> all = new ArrayList<>();
            all.add(heard);
            if (guesses != null) all.addAll(guesses);
            for (int i = 0; words == null && i < all.size() && i < 4; i++) {
                Facts.Fact f = all.get(i) == null || i > 0 && all.get(i).equals(heard) ? null : fact(s, all.get(i));
                if (f != null) words = f.words;
            }
        }
        if (words == null) return false;
        s.remember(heard, "answered from the phone's own facts");
        GeminiClient.noteAnswered(heard, words); // "and of Germany?" goes on from here
        s.say(words, () -> s.followUp(apps));
        return true;
    }

    /** True when the last thing Jarvis did, a moment ago, was answering a question. */
    private static boolean talking() {
        if (!GeminiClient.hasRecentTurn(Speed.FOLLOW_UP_MS)) return false;
        List<String[]> last = GeminiClient.recentTurns(1);
        return !last.isEmpty() && !last.get(0)[1].startsWith("(Done on the phone");
    }

    /** True for a question that goes to the AI the short way. A lesson for these very words says what they mean, and only the brain reads the lessons. */
    static boolean takes(String heard, Moment m) { return !m.again && m.lessonFacts.isEmpty() && Questions.general(heard, talking()); }

    /** What the AI is told about the moment: who is asking and where, what is on the phone, what it was taught. */
    static final class Moment {
        final String name, city, facts;
        /** Told when the web is searched. */
        final Runnable searching;
        String lessons = "", lessonFacts = "", app = "";
        List<String> guesses, apps;
        /** Heard without "Hey Jarvis"; the answer to the AI's own question. */
        boolean overheard, again;
        Moment(String name, String city, String facts, Runnable searching) { this.name = name; this.city = city; this.facts = facts; this.searching = searching; }
    }

    /** The brain's reply: a question the short way, everything else as before. Null: no AI could be reached. Blocking. */
    static GeminiClient.Brain understand(Context c, String heard, Moment m) {
        if (takes(heard, m)) {
            AskAi.Ask ask = question(heard, m);
            ask.quick = true;
            AskAi.Answer a = AskAi.ask(c, ask, maker(c, heard, m, ""));
            if (a.spoken == null && a.mark.isEmpty() && GeminiClient.lastProblem != GeminiClient.Problem.EMPTY) { // every key was asked: the brain would fail the same way
                String other = without(c, heard, m.city, a.how);
                if (!other.isEmpty()) return said(other);
                if (!a.how.spent) return null;
                ask.quick = false; // nothing else to say: worth waiting for the AI's limit
                a = AskAi.ask(c, ask, maker(c, heard, m, ""));
                if (a.spoken == null && a.mark.isEmpty()) return null;
            }
            if (a.spoken != null) return spoken(a.spoken);
            if (GeminiClient.NOT_FOR_ME.equals(a.mark)) return notMeant();
        }
        return GeminiClient.understand(c, m.guesses, m.apps, m.app, m.name, m.city, m.facts, m.lessons, m.overheard);
    }

    /** The answer when the AI has none: what the phone knows, else the news and Wikipedia; "" = none. Blocking. */
    private static String without(Context c, String heard, String city, AskAi.Done how) { return without(c, heard, city, how, true); }

    /** ai = an AI was asked, so the owner hears now and then why it didn't answer. */
    private static String without(Context c, String heard, String city, AskAi.Done how, boolean ai) {
        Facts.Fact f = fact(c, heard);
        boolean number = Questions.todaysNumber(heard) && GeminiClient.online(c); // "sensex today": the number, not what the Sensex is
        String words = number ? LookUp.spoken(heard, city) : "";
        if (words.isEmpty()) words = f != null && !(number && f.stable) ? f.words : GeminiClient.online(c) ? FreeAnswers.dictionary(heard) : "";
        if (words.isEmpty() && !number && GeminiClient.online(c)) words = LookUp.spoken(heard, city);
        return words.isEmpty() ? "" : how.replied || !ai ? words : words + why(f == null);
    }

    private static String told = "";
    private static long toldAt;
    private static final long TELL_MS = 10 * 60_000;

    /** Why the AI itself didn't answer, said now and then: the owner can mend a key that is refused. web = the web did answer, so it isn't the internet. */
    private static synchronized String why(boolean web) {
        GeminiClient.Problem p = web && GeminiClient.lastProblem == GeminiClient.Problem.OFFLINE ? GeminiClient.Problem.BUSY : GeminiClient.lastProblem;
        String problem = NextKey.withOthers(GeminiClient.problemText(p, GeminiClient.lastProvider)).replaceFirst("^Boss, ", "");
        long now = SystemClock.elapsedRealtime();
        if (problem.equals(told) && now - toldAt < TELL_MS) return "";
        told = problem;
        toldAt = now;
        return " By the way, " + problem;
    }

    private static AskAi.Ask question(String heard, Moment m) {
        AskAi.Ask a = new AskAi.Ask(heard, m.city);
        a.fresh = Questions.fresh(heard) != Questions.NO && !Questions.points(heard); // "how old is he": the AI knows who, and names the search words
        a.searching = m.searching;
        return a;
    }

    /** Each round's request: who the AI is, what the phone knows about it, what was looked up, the last turns. */
    private static AskAi.Maker maker(Context c, String heard, Moment m, String more) {
        StringBuilder b = new StringBuilder(AskAi.voice(m.name, m.city, new Date(), m.facts, AnswerLanguage.note(c)));
        b.append(own(fact(c, heard)));
        String other = others(heard, m.guesses);
        if (!other.isEmpty()) b.append("\nThe recognizer's other guesses: ").append(other);
        if (m.overheard) b.append('\n').append(GeminiClient.OVERHEARD).append("If it wasn't meant for you, reply with nothing but ").append(GeminiClient.NOT_FOR_ME).append('.');
        final String start = b.toString();
        final List<String[]> turns = GeminiClient.recentTurns(3);
        return (found, maySearch) -> AskAi.body(start + AskAi.facts(found, maySearch) + (more.isEmpty() ? AskAi.ON_PHONE : more), turns, heard, AskAi.LENGTH);
    }

    /** What the phone knows about it, for the AI. Plain Java. */
    static String own(Facts.Fact f) { return f == null ? "" : "\nJarvis's own checked list says: " + f.words + (f.stable ? " That is right." : " Newer lines below win over it."); }

    /** The other ways it was heard, at most two; "" when there is only one. Plain Java. */
    static String others(String heard, List<String> guesses) {
        StringBuilder b = new StringBuilder();
        int n = 0;
        for (int i = 0; guesses != null && i < guesses.size() && n < 2; i++) {
            String g = guesses.get(i);
            if (g == null || g.trim().isEmpty() || g.trim().equalsIgnoreCase(heard.trim())) continue;
            b.append(n++ == 0 ? "" : " / ").append(g.trim());
        }
        return b.toString();
    }

    private static GeminiClient.Brain spoken(LiveText words) { GeminiClient.Brain b = new GeminiClient.Brain(); b.spoken = words; return b; }

    private static GeminiClient.Brain said(String words) { GeminiClient.Brain b = new GeminiClient.Brain(); b.answer = words; return b; }

    private static GeminiClient.Brain notMeant() {
        GeminiClient.Brain b = new GeminiClient.Brain();
        b.actions.add(new String[]{GeminiClient.NOT_FOR_ME, "", ""});
        return b;
    }

    /**
     * Looks these words up and says the answer: the AI with today's headlines and Wikipedia, without one those two
     * themselves. "I couldn't find that" when there is none: no page opens. Online only. Main thread.
     */
    static void look(WakeWordService s, String heard, String words, List<AppMatcher.App> apps) {
        final boolean ai = GeminiClient.hasKey(s);
        Moment m = new Moment(WakeWordService.prefs(s).getString(WakeWordService.KEY_NAME, "Boss"), WakeWordService.prefs(s).getString(WakeWordService.KEY_CITY, "Hyderabad"),
                s.phoneLocked() ? "" : Memory.forPrompt(s), null); // what Jarvis remembers stays out while locked
        final int turn = s.turn;
        final boolean[] over = {false};
        final Runnable then = () -> { if (s.pending.isEmpty()) s.followUp(apps); else s.endInteraction(); }; // the next job of the sentence comes first
        final Runnable slow = () -> { if (over[0] || turn != s.turn || s.mode != WakeWordService.Mode.RESPONDING) return; over[0] = true; s.remember(heard, "look-up too slow"); s.say(NetAnswer.TOO_SLOW, s::endInteraction); };
        final long limit = ai ? NetAnswer.AI_LIMIT_MS : NetAnswer.LIMIT_MS;
        s.updateNotification("Thinking…", false);
        s.main.removeCallbacks(s.watchdog);
        s.main.postDelayed(s.watchdog, limit + 10_000);
        s.main.postDelayed(slow, limit);
        s.ensureMic(); // "Hey Jarvis" can interrupt meanwhile
        VoiceBus.state("Thinking");
        Speed.AI.execute(() -> {
            AskAi.Ask a = question(words, m);
            a.fresh = a.quick = true;
            a.readMs = 10_000; // an AI that says nothing for so long: the headlines are said instead
            final AskAi.Answer r = ai ? AskAi.ask(s, a, maker(s, words, m, Questions.asksNumber(words) ? AskAi.NUMBER : AskAi.FIND)) : new AskAi.Answer();
            final String web = r.spoken == null && r.mark.isEmpty() && !over[0] ? without(s, words, m.city, r.how, ai) : ""; // the headline often has the number
            s.main.post(() -> {
                s.main.removeCallbacks(slow);
                if (over[0] || turn != s.turn || s.mode != WakeWordService.Mode.RESPONDING) { if (r.spoken != null) r.spoken.cancel(); return; } // interrupted by a new command
                over[0] = true;
                if (r.spoken != null) { s.remember(heard, "answered (looked up)"); s.speech.live(r.spoken, then); return; }
                if (!web.isEmpty()) { s.remember(heard, "answered from the web (no AI)"); GeminiClient.noteAnswered(heard, web); s.say(web, then); return; }
                boolean failed = ai && r.mark.isEmpty() && !r.how.replied;
                s.remember(heard, failed ? "look-up: the AI is unavailable, " + GeminiClient.lastProblem : "looked up, nothing found");
                s.say(failed ? GeminiClient.problemText() : r.mark.isEmpty() && LookUp.down ? SpokenSearch.NOT_NOW : SpokenSearch.nothing(ai), then);
            });
        });
    }

    /** The chat on Jarvis's page: the same look-ups, with the page's own instructions. Never finishes out. Blocking. */
    static AskAi.Done chat(Context c, String key, org.json.JSONObject body, int readMs, LiveText out) throws JSONException {
        String question = PageChat.question(body), system = PageChat.system(body);
        String known = own(fact(c, question));
        AskAi.Ask a = new AskAi.Ask(question, WakeWordService.prefs(c).getString(WakeWordService.KEY_CITY, "Hyderabad"));
        a.fresh = Questions.fresh(question) != Questions.NO && !Questions.points(question);
        a.readMs = readMs;
        a.spoken = a.own = false; // its marks and layout stay for the page
        a.quick = true;
        AskAi.Maker make = (found, maySearch) -> PageChat.with(body, system + known + AskAi.facts(found, maySearch));
        AskAi.Done done = AskAi.rounds(c, key, a, make, out);
        if (!out.isEmpty() || !done.mark.isEmpty()) return done;
        String other = Questions.general(question, false) ? without(c, question, a.city, done) : "";
        if (!other.isEmpty()) out.add(other);
        else if (done.spent) { a.quick = false; return AskAi.rounds(c, key, a, make, out); }
        return done;
    }

    /** What the phone knows about the page's question, when no AI can be asked; null = nothing. */
    static String offline(Context c, String question) {
        Facts.Fact f = fact(c, question);
        return f == null ? null : f.words;
    }
}
