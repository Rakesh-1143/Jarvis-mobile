package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;

/**
 * One command heard live: the microphone's sound goes to a real-time speech service while the owner speaks, and the
 * words come back about half a second later. The end is found on the phone ({@link VoiceLevel}): a short pause asks the
 * service for the final words at once, and the command is over 0.8 s after the last sound (0.5 s for a clear "yes",
 * 0.6 s for "turn on the torch"; longer after "call ..." or when Jarvis asked for the words of a message). The phone's
 * own recognizer waits 1.5 s and then works out the words.
 *
 * What leaves the phone: the sound of this command only. After "Hey Jarvis" that starts with the name itself
 * ({@link #NAME} chunks); in conversation mode nothing is sent, and no connection is made, before a voice is heard.
 * The connection opens while the owner already speaks; nothing said meanwhile is lost, and a dropped connection is made
 * again and gets the whole command. If it can't be made at all, {@link #gaveUp} tells {@link ListenTurns} to use the
 * phone's own ears. Used only by the audio thread; plain Java, unit-tested.
 */
final class LiveHearing implements Hearing {
    /** What went wrong with the live service. */
    enum Why { BAD_KEY, UNVERIFIED, LIMIT, NOT_SERVED, REFUSED, NO_CONNECTION, SLOW, DROPPED, /** Only {@link LiveTalk}. */ NO_SPEAKER, /** Only {@link Interpret}: it hears everything and translates nothing. */ SILENT }

    /** One thing the service said. */
    static final class News {
        enum Kind { READY, GUESS, WORDS, END, LOST }
        final Kind kind; final String text; final Why why;
        private News(Kind kind, String text, Why why) { this.kind = kind; this.text = text; this.why = why; }
        static final News READY = new News(Kind.READY, "", null), END = new News(Kind.END, "", null);
        /** The service's guess for the part being said, whole. */
        static News guess(String text) { return new News(Kind.GUESS, text, null); }
        /** The final words of one part. */
        static News words(String text) { return new News(Kind.WORDS, text, null); }
        static News lost(Why why) { return new News(Kind.LOST, "", why); }
    }

    /** A connection to the service. */
    interface Line {
        void sound(short[] pcm);
        /** Asks for the final words of everything said until now. More sound may follow. */
        void finish();
        /** The next news, or null when there is none now. */
        News next();
        /** Bytes that are still waiting to be sent. */
        long waiting();
        void close();
    }

    /** Opens connections and is told how they went. */
    interface Exchange {
        Line open();
        /** A connection failed. more = another one may be made for this command; true when it should be. */
        boolean failed(Why why, boolean more);
        void worked();
    }

    /** What this listen is for. In the last two nobody may be talking to Jarvis, so nothing is sent before a voice is heard. */
    enum For {
        /** A command after "Hey Jarvis", or an answer. */ COMMAND(false, NOTHING, LONGEST),
        /** The words of a message or a note, which go on after a breath. */ MESSAGE(false, NOTHING, LONGEST),
        /** A few seconds after an answer: is there another question? */ FOLLOW_UP(true, NOTHING, LONGEST_OPEN),
        /** Conversation mode: 10 minutes without the wake word. */ CONVERSATION(true, 250, LONGEST_OPEN),
        /** A sentence that is typed as it is said ({@link TypingEars}): with its commas and full stops, up to two minutes long. */ TYPING(true, 250, 1500);

        /** Waits for a voice first. */
        final boolean waits;
        /** Chunks without a word that end the listen, and the longest listen from the first sound on. */
        final int nothing, longest;
        For(boolean waits, int nothing, int longest) { this.waits = waits; this.nothing = nothing; this.longest = longest; }

        private static final Pattern FREE_WORDS = Pattern.compile("(?i)\\b(?:message say|(?:should|shall) (?:i|it) (?:write|send|say|reply|tell|type|note|do (?:instead|when))|what about|remind you about)\\b");

        /** asked = Jarvis's question that this listen answers, or null. */
        static For of(boolean quiet, boolean conversation, String asked) {
            if (quiet) return conversation ? CONVERSATION : FOLLOW_UP;
            return asked != null && FREE_WORDS.matcher(asked).find() ? MESSAGE : COMMAND;
        }
    }

    static final int CHUNK_MS = 80;
    /** "Hey Jarvis" itself: the 1.6 s before it was recognized. Older sound is never sent. */
    static final int NAME = 20;
    /** Conversation mode: 0.6 s before the voice was noticed goes along, so the first letter isn't lost. */
    static final int LEAD = 8;
    /** Chunks of pause after which the final words are asked for: normally, and after a yes/no question. */
    static final int ASK = 6, ASK_SHORT = 4;
    /** Chunks of pause that end a command: a clear one, any other, and the words of a message. */
    static final int CLEAR = 8, PAUSE = 10, MESSAGE_PAUSE = 15;
    /** Noisy room (no pause to be heard): words that stay the same this long are the whole command (1.5 s). */
    static final int STILL = 19;
    /** Nothing said for 6 s ends the listen (conversation mode waits 20 s for a voice; nothing is sent meanwhile). */
    static final int NOTHING = 75;
    /** The longest command: 25 s, and 15 s when it may be the TV. */
    static final int LONGEST = 312, LONGEST_OPEN = 188;
    /** A connection that takes longer than this is given up; how long the final words may take with and without a guess to use instead. */
    static final long CONNECT_MS = 3000, FINAL_MS = 800, FIRST_MS = 1500;
    /** This much unsent sound (5 s) means the internet is too slow for live listening. */
    static final long TOO_MUCH = 220_000;
    /** The newest two chunks can still be on their way out; with more than that, the service hasn't heard the end yet. */
    private static final long NEWEST = 8000;
    /** Connections tried for one command. */
    static final int TRIES = 3;

    private final Exchange exchange;
    private final VoiceLevel level;
    private final For what;
    private final LongSupplier clock;
    private final List<short[]> sound = new ArrayList<>();
    private Line line;
    private LiveWords words;
    private boolean ready;
    private Why why;
    private String text = "";
    /** Times in chunks: now, the line opened, the last voice, the words last changed, the final words were asked for, the last ones came. */
    private int now, openedAt, voiceAt, changedAt, askedAt = -1, finalAt = -1;
    private int sent, tries, voiced;
    private long dialedMs, readyMs = -1, askedMs;
    /** The final words have come since they were asked for; asked because the words stayed the same, not because of a pause. */
    private boolean answered, askedStill;
    /** The connection was lost after all the words had come. */
    private boolean complete;

    LiveHearing(Exchange exchange, VoiceLevel level, For what, LongSupplier clock) {
        this.exchange = exchange;
        this.level = level;
        this.what = what;
        this.clock = clock;
        words = noWords();
        level.begin();
        if (!what.waits) dial(); // connects while the owner is still speaking
    }

    @Override public void prime(short[] pcm) {
        sound.add(pcm.clone());
        if (sound.size() > NAME) sound.remove(0);
    }

    /** The level has already heard this chunk (it hears all sound, see {@link VoiceLevel}). */
    @Override public boolean feed(short[] pcm, boolean shortAnswer) {
        if (why != null) return true;
        now++;
        sound.add(pcm.clone());
        if (level.quietFor() == 0) { voiceAt = now; voiced++; }
        if (line == null) {
            if (!level.talking()) {
                while (sound.size() > LEAD) sound.remove(0);
                return now >= what.nothing;
            }
            openedAt = now;
            dial();
        }
        hearNews();
        if (why != null) return true;
        if (ready) {
            while (sent < sound.size()) line.sound(sound.get(sent++));
            if (line.waiting() > TOO_MUCH) lost(Why.SLOW);
        } else if (clock.getAsLong() - dialedMs > CONNECT_MS) lost(Why.SLOW);
        return why != null || over(shortAnswer);
    }

    private LiveWords noWords() { return new LiveWords(what == For.TYPING); }

    private void dial() {
        tries++;
        ready = false;
        sent = 0;
        words = noWords();
        askedAt = finalAt = -1;
        answered = askedStill = false;
        dialedMs = clock.getAsLong();
        line = exchange.open();
    }

    private void hearNews() {
        for (News n; why == null && (n = line.next()) != null; ) {
            switch (n.kind) {
                case READY: ready = true; readyMs = clock.getAsLong() - dialedMs; break;
                case GUESS: words.guess(n.text); break;
                case WORDS: words.finished(n.text); finalAt = now; answered = true; exchange.worked(); break;
                case END: answered |= !words.guessing(); break;
                default: lost(n.why);
            }
        }
        String t = what == For.TYPING ? words.text() : WakePhrase.misheardNameAtStart(words.text());
        if (!t.equals(text)) { text = t; changedAt = now; }
    }

    /** The connection is gone: a new one gets the whole command again, unless all its words have come. */
    private void lost(Why reason) {
        complete = !command().isEmpty() && settled();
        line.close();
        if (!complete && exchange.failed(reason, tries < TRIES)) dial();
        else why = reason;
    }

    /** The words without the name; "" while only "Hey Jarvis" was heard. */
    private String command() {
        String c = what == For.TYPING ? null : WakePhrase.afterSoftWake(text);
        return c == null ? text : c;
    }

    /** The final words for the last thing said have come, or took too long. */
    private boolean settled() {
        if (askedAt < voiceAt && !askedStill) return finalAt > voiceAt + 2 && !words.guessing(); // the service noticed the pause itself
        return answered || line.waiting() < NEWEST && clock.getAsLong() - askedMs >= (text.isEmpty() ? FIRST_MS : FINAL_MS);
    }

    private void ask(boolean still) {
        askedAt = now;
        askedMs = clock.getAsLong();
        askedStill = still;
        answered = false;
        line.finish();
    }

    private boolean over(boolean shortAnswer) {
        int quiet = level.quietFor(), still = now - changedAt;
        String said = command();
        boolean any = !said.isEmpty();
        boolean clear = what == For.TYPING ? any && TypingWords.complete(said) : what != For.MESSAGE && !shortAnswer && ClearCommand.complete(said);
        if (ready && voiceAt > 0) {
            // The owner paused: the final words now, not when the service notices the pause itself (about a second).
            if (askedAt < voiceAt && quiet >= (shortAnswer ? ASK_SHORT : clear ? ASK - 1 : ASK) && !settled()) ask(false);
            else if (any && still == STILL && askedAt < changedAt) ask(true); // the TV talks on, but the owner is done
        }
        if (any) {
            if (settled() && (quiet >= pause(said, shortAnswer, clear) || askedStill && !words.guessing())) return true;
        } else if (what.waits) {
            if (settled() && quiet > PAUSE || now - openedAt >= NOTHING) return backToWaiting(); // a noise, no words
        } else if (now >= NOTHING && (!level.talking() && (voiceAt == 0 || settled()) || now >= NOTHING + STILL)) return true;
        return now - openedAt >= what.longest;
    }

    /** Conversation mode: that was a door or a cough. The connection closes; the next voice opens a new one. */
    private boolean backToWaiting() {
        line.close();
        line = null;
        tries = 0;
        voiceAt = 0;
        sound.clear();
        words = noWords();
        text = "";
        level.begin();
        return now >= what.nothing;
    }

    private int pause(String said, boolean shortAnswer, boolean clear) {
        if (shortAnswer && ShortAnswer.complete(said)) return ShortAnswer.stableChunksNeeded(said);
        if (what != For.TYPING && ListenRecovery.dangling(said)) return PAUSE + ListenRecovery.DANGLING_EXTRA_CHUNKS; // "call ..."
        return clear ? CLEAR : what == For.MESSAGE || what == For.TYPING ? MESSAGE_PAUSE : PAUSE;
    }

    @Override public String text() { return command().isEmpty() ? "" : text; }

    @Override public boolean gaveUp() { return why != null && !complete; }

    @Override public Why why() { return why; }

    @Override public boolean heardVoice() { return voiced > 3; }

    @Override public String note() {
        if (text.isEmpty() || readyMs < 0) return null;
        return String.format(java.util.Locale.ROOT, "heard live: connected in %.1f s%s, done %.1f s after the last sound", readyMs / 1000f, tries > 1 ? " (try " + tries + ")" : "", (now - voiceAt) * CHUNK_MS / 1000f);
    }

    /** The end of its sound, at most 10 s of it: was this the owner's voice? */
    short[] lastSound() {
        List<short[]> last = sound.subList(Math.max(0, sound.size() - 10_000 / CHUNK_MS), sound.size());
        short[] all = new short[last.size() * WakeWordEngine.CHUNK];
        for (int i = 0; i < last.size(); i++) System.arraycopy(last.get(i), 0, all, i * WakeWordEngine.CHUNK, WakeWordEngine.CHUNK);
        return all;
    }

    @Override public void close() { if (line != null) line.close(); }
}
