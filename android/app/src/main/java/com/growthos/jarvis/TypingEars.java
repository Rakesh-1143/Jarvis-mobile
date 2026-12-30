package com.growthos.jarvis;

import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * The ears of live typing ({@link LiveTyping}): one sentence after another, without a gap, until the owner says that it is
 * over. Each is heard like a command heard live ({@link LiveHearing}), but one connection serves them all, so the words are
 * there from the first one on. What leaves the phone: the sound from just before a voice begins until the pause after it.
 * Used only by the audio thread; plain Java, unit-tested.
 */
final class TypingEars implements Hearing {
    interface Page {
        /** The words being said now, which still change; "" when it was only a noise. */
        void guess(String words);
        /** A sentence is complete. True when it ends the typing: then it is {@link TypingEars#text}. */
        boolean sentence(String words);
        /** Asked about once a second: false ends it (a call, a locked phone). quietMs = nobody spoke for so long. */
        boolean goOn(long quietMs);
    }

    private static final int CHUNK_MS = LiveHearing.CHUNK_MS;
    /** The end of Jarvis's own sentence or beep is still in the room this long. */
    static final int TAIL = 4;
    /** Half a second of sound that hasn't left yet: such a connection is too slow for the next sentence. */
    private static final long BEHIND = 25_000;

    private final Supplier<LiveHearing.Exchange> service;
    private final VoiceLevel level;
    private final Page page;
    private final LongSupplier clock;
    private Kept line;
    private LiveHearing ears;
    private int now, spokeAt;
    private boolean over;
    private LiveHearing.Why why;
    private String shown = "", last = "";
    private boolean lost;

    /** service = what connects, anew for every sentence. */
    TypingEars(Supplier<LiveHearing.Exchange> service, VoiceLevel level, Page page, LongSupplier clock) {
        this.service = service;
        this.level = level;
        this.page = page;
        this.clock = clock;
        line = new Kept(service.get().open()); // it connects before the first word
    }

    private LiveHearing next() {
        final LiveHearing.Exchange e = service.get();
        return new LiveHearing(new LiveHearing.Exchange() {
            @Override public LiveHearing.Line open() { return line.again() ? line : (line = new Kept(e.open())); }
            @Override public boolean failed(LiveHearing.Why why, boolean more) { return e.failed(why, more); }
            @Override public void worked() { e.worked(); }
        }, level, LiveHearing.For.TYPING, clock);
    }

    /** A connection that stays for the next sentence when all the words of this one have come. */
    private static final class Kept implements LiveHearing.Line {
        private final LiveHearing.Line line;
        /** Connected; this sentence knows it; final words were asked for and haven't come; closed for good. */
        private boolean ready, told, owed, over;

        Kept(LiveHearing.Line line) { this.line = line; }

        /** True when the next sentence can use it. What still came for the last one doesn't count any more. */
        boolean again() {
            for (LiveHearing.News n; !over && (n = line.next()) != null; ) heard(n);
            told = false;
            return !over;
        }

        private LiveHearing.News heard(LiveHearing.News n) {
            if (n.kind == LiveHearing.News.Kind.READY) ready = told = true;
            else if (n.kind == LiveHearing.News.Kind.WORDS) owed = false;
            else if (n.kind == LiveHearing.News.Kind.LOST) end();
            return n;
        }

        @Override public LiveHearing.News next() {
            if (ready && !told) { told = true; return LiveHearing.News.READY; }
            LiveHearing.News n = line.next();
            return n == null ? null : heard(n);
        }

        @Override public void sound(short[] pcm) { line.sound(pcm); }

        @Override public void finish() { owed = true; line.finish(); }

        @Override public long waiting() { return line.waiting(); }

        @Override public void close() { if (!ready || owed || line.waiting() > BEHIND) end(); }

        void end() {
            over = true;
            line.close();
        }
    }

    @Override public void prime(short[] pcm) { /* nothing said before it began belongs to the text */ }

    /** The level has already heard this chunk (it hears all sound, see {@link VoiceLevel}). */
    @Override public boolean feed(short[] pcm, boolean shortAnswer) {
        if (over) return true;
        if (++now <= TAIL) return false;
        if (ears == null) ears = next();
        boolean end = ears.feed(pcm, false);
        String words = ears.text();
        if (!words.isEmpty()) spokeAt = now;
        if (!words.equals(shown) && !end) page.guess(shown = words);
        if (end) {
            ears.close();
            if (ears.gaveUp()) { why = ears.why(); lost = ears.heardVoice(); return over = true; }
            if (words.isEmpty() && !shown.isEmpty()) page.guess("");
            shown = "";
            if (!words.isEmpty() && page.sentence(words)) { last = words; return over = true; }
            ears = next();
        }
        return over = now % 12 == 0 && !page.goOn((long) (now - spokeAt) * CHUNK_MS);
    }

    /** The sentence that ended the typing, or "". */
    @Override public String text() { return last; }

    /** Its sound, for voice ID. */
    short[] lastSound() { return ears == null ? new short[0] : ears.lastSound(); }

    @Override public boolean gaveUp() { return why != null; }

    @Override public LiveHearing.Why why() { return why; }

    @Override public boolean heardVoice() { return lost; }

    @Override public void close() {
        if (ears != null) ears.close();
        line.end();
    }
}
