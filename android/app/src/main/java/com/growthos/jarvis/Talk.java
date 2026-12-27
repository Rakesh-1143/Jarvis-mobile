package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;

/**
 * Real-time talk in live mode: over one open connection the owner's voice goes out while they speak, and Jarvis's own
 * voice comes back about a second after they stop. The owner can talk over Jarvis at any time: it stops at once.
 *
 * What leaves the phone: the owner's voice, from just before it begins until a short pause after it, and with it what they
 * show to the camera while Jarvis's eyes are open ({@link Eyes}). Nothing is sent while the room is quiet, nor while Jarvis
 * speaks, unless the owner talks over it ({@link TalkEcho}).
 *
 * The other side can only talk. A job for the phone ("turn on the torch") ends this listen like a command that was heard:
 * {@link ListenTurns} gives its words to {@link Conversation}, which asks before it sends or calls anything, as always,
 * and hears the answer itself. The connection stays open meanwhile, nothing goes out on it, and then the talk goes on.
 * If there is no connection, {@link #gaveUp} and live mode works as it does without this. The audio thread uses it, except
 * for {@link #hangUp}. Plain Java, unit-tested.
 */
final class Talk implements Hearing {
    /** Something the phone should do. id = what the other side calls it, null when the phone knew the words itself. */
    static final class Job {
        final String id; final boolean screen; final String words;
        Job(String id, boolean screen, String words) { this.id = id; this.screen = screen; this.words = words; }
    }

    /** One thing that came over the connection. */
    static final class News {
        enum Kind { READY, OWNER, SOUND, JARVIS, INTERRUPTED, DONE, JOB, LEAVING, LOST }
        final Kind kind; final String text; final byte[] sound; final Job job; final LiveHearing.Why why;
        private News(Kind kind, String text, byte[] sound, Job job, LiveHearing.Why why) { this.kind = kind; this.text = text; this.sound = sound; this.job = job; this.why = why; }
        private static News of(Kind k) { return new News(k, "", null, null, null); }
        /** Connected; the answer was cut off because the owner spoke; the answer is complete; the connection will close soon. */
        static final News READY = of(Kind.READY), INTERRUPTED = of(Kind.INTERRUPTED), DONE = of(Kind.DONE), LEAVING = of(Kind.LEAVING);
        /** More of the owner's words, more of Jarvis's words, more of Jarvis's voice. */
        static News owner(String text) { return new News(Kind.OWNER, text, null, null, null); }
        static News jarvis(String text) { return new News(Kind.JARVIS, text, null, null, null); }
        static News sound(byte[] pcm) { return new News(Kind.SOUND, "", pcm, null, null); }
        static News job(Job job) { return new News(Kind.JOB, "", null, job, null); }
        static News lost(LiveHearing.Why why) { return new News(Kind.LOST, "", null, null, why); }
    }

    /** The connection. */
    interface Line {
        void sound(short[] pcm);
        /** The owner paused: answer now. */
        void finish();
        /** Something the owner shows, with their words. */
        void picture(byte[] jpeg);
        /** speak = the other side answers with this now; else it only has to know it. */
        void done(Job job, String result, boolean speak);
        /** The next news, or null when there is none now. */
        News next();
        /** Bytes that are still waiting to be sent. */
        long waiting();
        void close();
    }

    /** Jarvis's voice: plays what it gets one after another. */
    interface Voice {
        void play(byte[] pcm);
        /** Silent at once; the rest is dropped. */
        void stop();
        boolean playing();
        /** Milliseconds heard since it was made or stopped. */
        long played();
        /** The loudest that each part of the sound ({@link SoundBands}) came out about now, and the phone's volume (0 = full), in dB. */
        float[] loudness();
        float volume();
        void release();
    }

    /** The phone around the talk. */
    interface Host {
        /** A new connection; soFar = this talk until now, for the other side to go on from. */
        Line open(String soFar);
        /** A connection failed. more = another one may be made; true when it should be. */
        boolean failed(LiveHearing.Why why, boolean more);
        /** Connected after so long; something came back. */
        void connected(long ms);
        void worked();
        /** What the owner shows now (the camera is open), or null. Asked while they speak, about once a second. */
        byte[] look();
        /** Words the phone acts on itself, without waiting for the other side ("stop live mode"). */
        boolean own(String words);
        /** The owner finished speaking; nobody speaks any more. */
        void thinking();
        void quiet();
        /** Jarvis says this; its voice has got to the letter at to. */
        void saying(String words, int to);
        /** All the owner's words of this question so far, of which some came only after the answer had begun. */
        void late(String owner);
        /** One question and its answer are over; Jarvis began to speak so long after the owner stopped. */
        void turn(String owner, String jarvis, long afterMs);
        /** Asked about once a second: false ends this listen (a call, a locked phone). quietMs = nobody spoke for so long. */
        boolean goOn(long quietMs);
    }

    private enum Now { QUIET, OWNER, WAITING, JARVIS }

    static final int CHUNK_MS = 80;
    /** Half a second from before the voice was noticed goes along, so the first letters aren't lost. */
    static final int LEAD = 6;
    /** A pause this long (0.64 s) after the owner's words asks for the answer. */
    static final int PAUSE = 8;
    /** The last word of Jarvis's voice is still in the room this long. */
    static final int TAIL = 4;
    /** No sign of an answer after a second: a second of silence goes out, in case the pause wasn't noticed. */
    static final int NUDGE = 12, SILENCE = 12;
    /** No answer after 6 s: none will come (it was a noise, or not meant for Jarvis). */
    static final int NO_ANSWER = 75;
    /** The longest the owner can talk without a pause (1 minute), and how much of it is kept for the voice check (10 s). */
    static final int LONGEST = 750, KEPT = 125;
    static final long CONNECT_MS = 4000, TOO_MUCH = 220_000;
    /** Connections tried in a row; one that lasted this long (8 s) was a good one. */
    static final int TRIES = 3, GOOD = 100;
    /** While the owner speaks, a new picture of what they show goes out about once a second (Google takes no more), and not while this many bytes wait. */
    static final int LOOK = 12;
    static final long BUSY = 60_000;
    /** What a new connection is told of the talk until now, in letters. */
    static final int SO_FAR = 1500, OF_ONE = 500;
    /** 24 kHz, 16 bits. */
    private static final int BYTES_PER_MS = 48;

    private final Host host;
    private final Voice voice;
    private final VoiceLevel level;
    private final LongSupplier clock;
    private final TalkEcho echo = new TalkEcho();
    private final List<short[]> recent = new ArrayList<>(), utterance = new ArrayList<>();
    private final List<String> soFar = new ArrayList<>();
    /** Where in its sound each piece of Jarvis's words came: {ms, letters}. */
    private final List<long[]> marks = new ArrayList<>();

    private volatile Line line;
    private volatile boolean over;
    private boolean ready, leaving;
    private LiveHearing.Why why;
    private int tries, silent;
    private long dialedMs;

    private Now state = Now.QUIET;
    /**
     * Times in chunks: now, the connection was ready, someone last spoke, listening starts, the owner paused, the answer
     * was asked for; the owner's last sound and the first one of the answer.
     */
    private int now, readyAt, activeAt, listenFrom, pausedAt, askedAt, quietAt, answerAt;
    private int sent, voiced, loud;
    /** The pause isn't told yet; something came back since; this answer is still arriving; the rest of it isn't wanted. */
    private boolean asking, answered, open, drop;
    /** The owner spoke over Jarvis; "Hey Jarvis" was heard over it; the owner spoke at all since the last answer. */
    private boolean overIt, called, spoke;
    /** The owner's words, as many of them as {@link #text} and {@link Host#late} gave out, Jarvis's words, and the answer that was cut short. */
    private String owner = "", shown = "", told = "", said = "", cut = "";
    private long received;
    private int toldTo;
    private Job job, owed;
    private String result;
    /** The screen the owner asked about: the other side answers when it has seen it. */
    private byte[] seen;
    private int lookedAt;

    Talk(Host host, Voice voice, VoiceLevel level, LongSupplier clock) {
        this.host = host;
        this.voice = voice;
        this.level = level;
        this.clock = clock;
        dial(); // while Jarvis still says that live mode is on
    }

    /**
     * A listen begins, the first or the next one. did = what came of the job that ended the last one, or null. picture =
     * the screen that job asked for: then the answer comes from the other side, else null.
     */
    void begin(String did, byte[] picture) {
        String question = "";
        seen = null;
        if (job != null) {
            if (picture == null) note("Owner: " + job.words + "\nThe phone: " + (did == null ? "done" : did));
            else question = job.words;
            if (job.id != null) { owed = job; result = did == null ? "Done." : did; seen = picture; }
            job = null;
        }
        state = Now.QUIET;
        recent.clear();
        utterance.clear();
        sent = voiced = loud = 0;
        asking = overIt = called = spoke = false;
        owner = shown = question;
        said = told = "";
        activeAt = askedAt = pausedAt = now;
        listenFrom = now + TAIL;
        if (seen != null) { state = Now.WAITING; answered = false; }
        if (line == null && why == null) dial();
    }

    /** Live mode is over. Any thread. */
    void hangUp() {
        over = true;
        Line l = line;
        if (l != null) l.close();
        voice.release();
    }

    @Override public void prime(short[] pcm) { recent.add(pcm.clone()); }

    /** The level has already heard this chunk (it hears all sound, see {@link VoiceLevel}). */
    @Override public boolean feed(short[] pcm, boolean shortAnswer) {
        now++;
        recent.add(pcm.clone());
        if (recent.size() > LEAD) recent.remove(0);
        echo.hear(pcm);
        hearNews();
        if (!over && line != null && !ready && clock.getAsLong() - dialedMs > CONNECT_MS) lost(LiveHearing.Why.SLOW);
        if (over || why != null || job != null) return true;
        if (now % 12 == 0 && !host.goOn((long) (now - activeAt) * CHUNK_MS)) { owner = shown = ""; return true; }
        boolean playing = voice.playing();
        if (playing) jarvisSpeaks();
        else if (state == Now.JARVIS && !open) answerOver();
        else if (state == Now.OWNER) ownerSpeaks(pcm);
        else listen();
        if (state != Now.JARVIS) shown = told = plain(owner);
        else if (!owner.isEmpty() && !plain(owner).equals(told)) host.late(told = plain(owner));
        send();
        return why != null;
    }

    // ---- Who speaks ----

    /** Nobody speaks: the next voice is the owner. */
    private void listen() {
        if (now == listenFrom) level.begin(); // the end of Jarvis's own voice doesn't count
        loud = now <= listenFrom ? 0 : (loud << 1 | (level.quietFor() == 0 ? 1 : 0)) & 7;
        if (Integer.bitCount(loud) >= 2) { ownerBegins(); return; } // one click is no voice
        if (state == Now.WAITING) waitForAnswer();
        else if (state == Now.JARVIS && now - activeAt > NO_ANSWER) answerOver(); // the rest of the answer never came
        else if (state == Now.QUIET && leaving && ready) { line.close(); dial(); } // a new connection now, not in the middle of a question
    }

    private void ownerBegins() {
        int lead = recent.size();
        if (state == Now.WAITING) lead = Math.min(lead, now - pausedAt); // they go on after a breath: still the same question
        else {
            if (state == Now.JARVIS) cutShort();
            utterance.clear();
            sent = voiced = 0;
            owner = "";
            overIt = false;
        }
        utterance.addAll(recent.subList(recent.size() - lead, recent.size()));
        loud = 0;
        state = Now.OWNER;
        asking = false;
        spoke = true;
        activeAt = now;
        lookedAt = now - LOOK;
    }

    private void ownerSpeaks(short[] pcm) {
        utterance.add(pcm.clone());
        activeAt = now;
        if (level.quietFor() == 0) { voiced++; quietAt = now; echo.hearOwner(level.db()); }
        if (level.quietFor() < PAUSE && utterance.size() < LONGEST) return;
        echo.ownerDone();
        state = Now.WAITING;
        pausedAt = now;
        asking = true;
        answered = false;
        host.thinking();
    }

    private void waitForAnswer() {
        if (asking || !ready) { askedAt = now; return; }
        int waited = now - askedAt;
        if (!answered && waited > NUDGE && waited <= NUDGE + SILENCE) line.sound(new short[CHUNK_MS * 16]);
        if (!answered && waited == NUDGE + SILENCE) line.finish();
        if (waited > NO_ANSWER) noAnswer();
    }

    /** Nothing was said back: a noise, or words that weren't meant for Jarvis. */
    private void noAnswer() {
        if (overIt && owner.isEmpty()) echo.mistaken(); // it was Jarvis's own voice after all
        silent = answered || voiced < PAUSE ? 0 : silent + 1;
        state = Now.QUIET;
        owner = "";
        host.quiet();
        if (silent == 2) { silent = 0; line.close(); dial(); } // twice in a row: a fresh connection, to be sure
    }

    private void jarvisSpeaks() {
        activeAt = now;
        if (state != Now.JARVIS) return;
        int to = letters(voice.played());
        if (to != toldTo && !said.isEmpty()) host.saying(plain(said), Math.min(toldTo = to, plain(said).length()));
        if (!echo.owner(voice.loudness(), voice.volume(), level.db()) && !called) return;
        called = false;
        ownerBegins();
        overIt = true;
    }

    /** The owner talks over Jarvis: silent at once, and the rest of this answer isn't wanted. */
    private void cutShort() {
        voice.stop();
        received = 0;
        drop = open;
        cut = plain(said);
        answerOver();
    }

    private void answerBegins() {
        if (state == Now.JARVIS) return;
        if (state == Now.OWNER) echo.ownerDone(); // the other side heard the pause first
        state = Now.JARVIS;
        answerAt = now;
        open = true;
        asking = false;
        said = "";
        toldTo = -1;
        marks.clear();
        marks.add(new long[]{received, 0});
        echo.begin();
    }

    /** Jarvis has said it all, or was interrupted. */
    private void answerOver() {
        state = Now.QUIET;
        open = false;
        listenFrom = now + TAIL;
        String o = plain(owner), j = plain(said);
        if (!o.isEmpty() || !j.isEmpty()) { note((o.isEmpty() ? "" : "Owner: " + o + "\n") + "Jarvis: " + j); host.turn(o, j, (long) (answerAt - quietAt) * CHUNK_MS); }
        owner = said = "";
        spoke = false;
        host.quiet();
    }

    // ---- The connection ----

    private void dial() {
        tries++;
        ready = leaving = open = drop = false;
        sent = 0;
        owed = null;
        seen = null;
        dialedMs = clock.getAsLong();
        line = host.open(String.join("\n", soFar));
        if (over) line.close(); // live mode ended in this very moment
    }

    private void send() {
        if (!ready || line == null) return;
        if (seen != null) line.picture(seen);
        if (owed != null) line.done(owed, result, seen != null);
        owed = null;
        seen = null;
        if ((state == Now.OWNER && now - lookedAt >= LOOK || asking && now - lookedAt >= LOOK / 2) && line.waiting() < BUSY) {
            byte[] view = host.look();
            if (view != null) { line.picture(view); lookedAt = now; }
        }
        while (sent < utterance.size()) line.sound(utterance.get(sent++));
        if (asking) { asking = drop = false; askedAt = now; line.finish(); }
        if (line.waiting() > TOO_MUCH) lost(LiveHearing.Why.SLOW);
    }

    private void hearNews() {
        for (News n; line != null && why == null && (n = line.next()) != null; ) {
            switch (n.kind) {
                case READY: ready = true; readyAt = now; host.connected(clock.getAsLong() - dialedMs); break;
                case OWNER:
                    if (state == Now.QUIET) break; // late words of a question that is over
                    good();
                    owner = grow(owner, n.text);
                    if (overIt && ListenRecovery.echoOfReply(plain(owner), cut + ".")) { echo.mistaken(); overIt = false; owner = ""; break; } // Jarvis heard itself
                    if (host.own(plain(owner))) { job = new Job(null, false, plain(owner)); return; }
                    break;
                case SOUND:
                    good();
                    if (drop) break;
                    answerBegins();
                    received += n.sound.length / BYTES_PER_MS;
                    voice.play(n.sound);
                    break;
                case JARVIS:
                    good();
                    if (drop) break;
                    answerBegins();
                    said = grow(said, n.text);
                    marks.add(new long[]{received, plain(said).length()});
                    break;
                case INTERRUPTED:
                    if (state == Now.JARVIS && open) cutShort();
                    drop = open = false;
                    break;
                case DONE:
                    good();
                    if (state == Now.WAITING && !asking && !drop) askedAt = Math.min(askedAt, now - NO_ANSWER); // it has nothing to say to that
                    drop = open = false;
                    break;
                case JOB:
                    good();
                    if (n.job.words.isEmpty() || !spoke) { line.done(n.job, "Not done: the owner didn't ask for it.", false); break; }
                    if (job != null) { line.done(n.job, "Done with the first one.", false); job = new Job(job.id, job.screen, job.words + " and then " + n.job.words); break; }
                    job = n.job;
                    open = drop = true; // the phone answers
                    break;
                case LEAVING: leaving = true; break;
                default: lost(n.why);
            }
        }
    }

    /** Something useful came back. */
    private void good() { answered = true; silent = 0; host.worked(); }

    /** The connection is gone. A new one hears the whole question again if there was no answer yet. */
    private void lost(LiveHearing.Why reason) {
        line.close();
        line = null;
        if (ready && now - readyAt > GOOD) tries = 0;
        ready = open = drop = false;
        asking |= state == Now.WAITING;
        if (host.failed(reason, tries < TRIES)) dial();
        else why = reason;
    }

    // ---- Words ----

    /** Words come in pieces; some services send the whole text again each time. */
    static String grow(String sofar, String piece) { return piece.startsWith(sofar) ? piece : sofar + piece; }

    private static String plain(String words) { return words.replaceAll("\\s+", " ").trim(); }

    /** How many letters of Jarvis's words are out after so many milliseconds of its voice. */
    private int letters(long ms) {
        long[] before = {0, 0};
        for (long[] m : marks) {
            if (m[0] > ms) return (int) (before[1] + (m[1] - before[1]) * Math.max(0, ms - before[0]) / (m[0] - before[0])); // m[0] > ms >= before[0]
            before = m;
        }
        return (int) before[1];
    }

    private void note(String lines) {
        soFar.add(lines.length() > OF_ONE ? lines.substring(0, OF_ONE) + "…" : lines);
        int n = 0;
        for (int i = soFar.size() - 1; i >= 0; i--) if ((n += soFar.get(i).length()) > SO_FAR) { soFar.subList(0, i + 1).clear(); return; }
    }

    // ---- For ListenTurns ----

    /** The job this listen ended with, or null. */
    Job job() { return job; }

    /** The sound of the owner's last words, for the voice check. */
    short[] lastWords() {
        List<short[]> l = utterance.subList(Math.max(0, utterance.size() - KEPT), utterance.size());
        short[] all = new short[l.size() * CHUNK_MS * 16];
        for (int i = 0; i < l.size(); i++) System.arraycopy(l.get(i), 0, all, i * CHUNK_MS * 16, CHUNK_MS * 16);
        return all;
    }

    @Override public String text() { return job != null ? job.words : shown; }

    @Override public boolean gaveUp() { return why != null && !over; }

    @Override public LiveHearing.Why why() { return why; }

    @Override public boolean heardVoice() { return state == Now.OWNER || state == Now.WAITING; }

    @Override public boolean speaking() { return state == Now.JARVIS && voice.playing(); }

    @Override public void interrupt() { called = true; }

    /** This listen is over; the connection stays. */
    @Override public void close() {
        if (state == Now.OWNER && ready && line != null) line.finish();
        voice.stop();
        received = 0;
        drop |= open;
        open = false;
    }
}
