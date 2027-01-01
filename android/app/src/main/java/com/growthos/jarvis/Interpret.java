package com.growthos.jarvis;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;

/**
 * The live translator at work: two people talk, each in their own language, and each hears and reads the other in theirs.
 * Two connections hear the same sound. One puts everything into the owner's language, the other one into the other
 * person's, and each is silent about what is in its language already. So nobody has to press anything or say who speaks.
 * Where only one connection can be had, an ordinary real-time voice model does both directions.
 *
 * Google's translation service never says that a sentence is over, or that something went wrong. So it is watched here:
 * - It sends sound for ever, mostly silence. Only a voice in it counts ({@link VoiceOnly}).
 * - It is a few seconds behind the speaker and goes on only while sound comes in. So silence goes out until it is done.
 * - Now and then a connection translates nothing, says the words back as they are, or doesn't hear any more. New ones are
 *   often no better then. So after 5 s without a translation the voice model hears the sentence, too. If it translates it
 *   first, it goes on alone. If it hears no words either, it was only a noise.
 *
 * Through the loudspeaker a translation would be heard by the microphone and be translated again. So it waits until the
 * speaker pauses, and what the microphone hears meanwhile doesn't go out. With earphones it comes while they still speak.
 *
 * What leaves the phone: what is said near it while the translator is on, from just before a voice begins until two
 * seconds after it. Nothing here can do anything on the phone, whatever is said. The audio thread uses it, except for
 * {@link #hush}. Plain Java, unit-tested.
 */
final class Interpret implements Hearing {
    /** Whom a translation is for: the owner, or the person they talk with. BOTH = the one connection that does everything. */
    static final int OWNER = 0, OTHER = 1, BOTH = 2;

    /** One thing that came over a connection. */
    static final class News {
        enum Kind { READY, HEARD, SAID, SOUND, DONE, LEAVING, LOST }
        final Kind kind; final String text, language; final byte[] sound; final LiveHearing.Why why;
        private News(Kind kind, String text, String language, byte[] sound, LiveHearing.Why why) { this.kind = kind; this.text = text; this.language = language; this.sound = sound; this.why = why; }
        private static News of(Kind k) { return new News(k, "", "", null, null); }
        /** Connected; an answer is complete (only the voice model says so); the connection will close soon. */
        static final News READY = of(Kind.READY), DONE = of(Kind.DONE), LEAVING = of(Kind.LEAVING);
        /** More of the words as they were spoken, and in which language ("hi", or "" when it doesn't tell). */
        static News heard(String text, String language) { return new News(Kind.HEARD, text, language, null, null); }
        /** More of the words as they are translated. */
        static News said(String text) { return new News(Kind.SAID, text, "", null, null); }
        static News sound(byte[] pcm) { return new News(Kind.SOUND, "", "", pcm, null); }
        static News lost(LiveHearing.Why why) { return new News(Kind.LOST, "", "", null, why); }
    }

    interface Line {
        void sound(short[] pcm);
        /** The speaker paused: translate the rest now. More sound may follow. */
        void finish();
        News next();
        /** Bytes that are still waiting to be sent. */
        long waiting();
        void close();
    }

    enum State { CONNECTING, LISTENING, HEARING, TRANSLATING, SPEAKING }

    /** The phone around it. */
    interface Host {
        Line open(int into);
        /** A connection failed. True when another one like it should be made; more = there may be one. */
        boolean failed(int into, LiveHearing.Why why, boolean more);
        /** The voice can't get into the microphone. */
        boolean earphones();
        /** Translations are spoken, not only shown. */
        boolean aloud();
        /** True for "stop translating". */
        boolean stops(String words);
        /** Whose language these words are in: {@link #OWNER}, {@link #OTHER}, or -1 when nobody can tell. language = what the service takes it for, or "". */
        int whose(String words, String language);
        /** What is being said, in the owner's language and in the other one; over = nothing more comes to it. */
        void words(String owner, String other, boolean over);
        void state(State state);
        /** Asked about once a second: false ends it. quietMs = nobody spoke for so long. */
        boolean goOn(long quietMs);
        /** It is over: ended by itself, or stopped from outside. */
        void closed();
    }

    static final int CHUNK_MS = 80;
    /** Half a second from before the voice was noticed goes along. */
    static final int LEAD = 6;
    /** A pause this long (1.1 s) is the speaker's, not a breath: the translation is spoken. */
    static final int PAUSE = 14;
    /** The microphone's sound goes on for 2 s after the last voice, so the service hears that the sentence is over. */
    static final int AFTER = 25;
    /** Then silence goes out, for at least 4 s after the voice, until nothing new has come for 1.1 s. */
    static final int LEAST = 50, SETTLED = 14;
    /** The end of the phone's own voice is still in the room for this long (0.5 s: the speaker, the room, the microphone). */
    static final int TAIL = 6;
    /** Nothing new for 2.2 s while nobody speaks: what was said is complete. */
    static final int CALM = 28;
    /** Words without a translation: 7 s after the voice the connection is taken for stuck. A new translator can need 10 to 12 s for its first answer, so it has 12 s from the beginning of the voice. */
    static final int STUCK = 88, LATE = 150;
    /** A translation usually begins 3 to 4 s after the voice, and the words as they were spoken come within 2 s. After 5 s without a translation the voice model is asked as well, and has one 2 to 3 s later. */
    static final int DOUBT = 63, WORDS = 25;
    /** Half a second of voice is worth waiting for. */
    private static final int ENOUGH = 6;
    /** After 20 silent pieces of sound (5 s) it is known that silence comes all the time; when none comes for 3 s, the connection is stuck. */
    private static final int STREAMS = 20, STILL = 38;
    /** The voice model didn't notice the pause: after a second without an answer, a second of silence tells it again. */
    private static final int NUDGE = 12;
    /** Nobody spoke for a minute: the connections are closed (silence costs about 8 MB a minute), and opened when someone speaks. */
    static final int REST = 750;
    /** Someone who speaks on and on gets a new paragraph at the end of a sentence after so many letters, or at three times as many. */
    static final int LONG = 220;
    /** A connection that will close soon is replaced between two sentences, or after 30 s at the next pause. */
    private static final int LAST_CHANCE = 375;
    static final long CONNECT_MS = 6000, TOO_MUCH = 130_000;
    /** Connections tried in a row, with longer and longer waits (13 s in all); one that lasted 8 s was a good one. */
    static final int TRIES = 6, GOOD = 100;
    private static final int[] WAITS = {0, 0, 12, 25, 50, 75};
    /** At most this much sound (40 s) waits for a new connection. It goes out four times as fast as it was spoken. */
    static final int KEPT = 500, BURST = 4;
    /** What should go out is stuck in the phone for 5 s: the internet is too slow for this. */
    private static final int STALLED = 63;
    /** The voice's bytes in one chunk's time. It begins once 0.4 s of it is here, so it has no gaps, or after 1.2 s. */
    private static final int BYTES = TalkLine.RATE * 2 * CHUNK_MS / 1000, START = 5 * BYTES, HOLD = 15;
    /** It waits at most 15 s for the speaker's pause. */
    private static final int LONGEST = 188;
    /** A connection that is being replaced shows only when that takes longer than 1.5 s. */
    private static final int NOTICED = 19;
    /** Nothing below this is a voice (dBFS): the person opposite is further away than the owner of a phone usually is. */
    private static final float FAINT = -66f;

    /** One of the connections, and what it made of what is being said now. */
    private final class Side {
        final int into;
        /** null while it rests, or waits for {@link #dialAt}. */
        Line line;
        boolean ready, leaving, resting;
        LiveHearing.Why failed;
        int tries, readyAt, leavingAt, dialAt, behind, downAt = -NOTICED - 1;
        long dialedMs;
        /** It understood words (the voice model: in this talk); this translator gave no translation yet, and the first one may come late; how often in a row it gave none. */
        boolean proved, late;
        /** It says the words back as they were spoken, instead of translating them. */
        boolean parrot;
        int silent;
        /** The next chunk of {@link #sound} to send; when the first (0 = not yet) and the last chunk with a voice of what is being said now went out. */
        int next = begun, firstAt, voicedAt;
        /** It knows that the speaker paused, and since when. */
        boolean told = true;
        int toldAt;
        String heard = "", said = "", language = "";
        /** When the last piece of each came. */
        int heardAt, saidAt;
        /** Its voice, waiting for the speaker's pause: how many bytes, since when, when sound came last, how many pieces without a voice, and whether some of it was played. */
        VoiceOnly sieve = new VoiceOnly();
        final ArrayDeque<byte[]> spoken = new ArrayDeque<>();
        int bytes, since, soundAt, idle;
        boolean played;

        Side(int into) { this.into = into; dial(); }

        void dial() {
            tries++;
            dialled++;
            if (resting) downAt = now;
            ready = leaving = resting = false;
            failed = null;
            behind = firstAt = idle = 0;
            told = !speaking && next == end();
            toldAt = now - 2 * NUDGE - 1;
            sieve = new VoiceOnly();
            dialedMs = clock.getAsLong();
            late = into != BOTH;
            proved &= into == BOTH;
            line = host.open(into);
        }

        void close() {
            if (line != null) line.close();
            line = null;
            if (ready) downAt = now;
            ready = false;
        }

        /** Nobody speaks for long. */
        void rest() {
            close();
            resting = told = true;
            failed = null;
            tries = silent = 0;
            next = end();
        }

        /** A new connection hears the whole sentence again, unless its translation is being spoken already. */
        void restart() {
            close();
            if (played) return;
            next = begun;
            heard = said = language = "";
            drop();
        }

        /** The connection is gone, and a new one comes in its place. False when there can be none. */
        boolean again() {
            boolean slow = failed == LiveHearing.Why.SLOW, net = slow || failed == LiveHearing.Why.DROPPED || failed == LiveHearing.Why.NO_CONNECTION;
            if (ready && now - readyAt > GOOD) tries = 0;
            boolean more = failed == LiveHearing.Why.SILENT ? into == BOTH && silent < 2 : slow ? !ready && tries < 2 : tries < TRIES; // connected and too slow: the next one would be, too
            restart();
            if (!host.failed(into, failed, more)) return false;
            failed = null;
            dialAt = now + (net ? WAITS[Math.min(tries, WAITS.length - 1)] : 0);
            if (dialAt == now) dial();
            return true;
        }

        void send() {
            if (!ready) return;
            for (int n = 0; n < BURST && next < end() && line.waiting() < TOO_MUCH; n++) {
                if (next <= lastVoice) { voicedAt = now; if (firstAt == 0) firstAt = now; }
                line.sound(sound.get(next++ - first));
            }
            behind = next < end() && line.waiting() >= TOO_MUCH ? behind + 1 : 0;
            if (behind > STALLED) failed = LiveHearing.Why.SLOW;
            if (!told && (next == end() || into == BOTH && next > lastVoice + PAUSE) && paused()) { told = true; toldAt = now; line.finish(); } // the voice model needn't hear how long they have been silent
            if (into != BOTH || !told || !said.isEmpty()) return;
            int waits = now - toldAt;
            if (waits > NUDGE && waits <= 2 * NUDGE) line.sound(new short[CHUNK_MS * 16]);
            if (waits == 2 * NUDGE) line.finish();
        }

        /** Nobody speaks, and this connection has made of it what it can. The voice model answers only once it is told. */
        boolean paused() {
            if (speaking) return false;
            int quiet = now - voicedAt;
            return into == BOTH || !mayCome() || quiet > LEAST && now - newsAt > SETTLED && (translated() || !spokenWords().isEmpty() ? complete() : awake());
        }

        /** It understood words before, and it isn't stuck: what has no words now is a noise. */
        boolean awake() { return proved && !stuck() || into == BOTH && silent > 0; }

        /** Not even its silence comes any more. */
        boolean stuck() { return into != BOTH && streams && now - soundAt >= STILL; }

        /** The voice model had its time: it was told twice that the speaker paused. */
        boolean answered() { return ready && told && now - toldAt > 3 * NUDGE; }

        /** It may still tell what was said: when it heard words, it has as long as the others. */
        boolean busy() { return !answered() || !heard.isEmpty() && mayCome(); }

        /** A translation should have begun by now. none = it heard no words, so it may have been a noise. */
        boolean doubtful(boolean none) {
            int began = none ? firstAt : Math.max(firstAt, wordsAt - WORDS); // a noise can have been there before the words
            return into != BOTH && firstAt > 0 && now - began > DOUBT * (none && !stuck() && unheard < patience ? 1 + 2 * patience : 1);
        }

        /** It isn't too late for a translation. */
        boolean mayCome() { return now - voicedAt <= STUCK || late && now - firstAt <= LATE; }

        void hear(byte[] pcm) {
            byte[] v = sieve.hear(pcm);
            soundAt = now;
            if (v.length == 0) { streams |= ++idle > STREAMS; return; }
            newsAt = now;
            if (spoken.isEmpty()) since = now;
            spoken.add(v);
            bytes += v.length;
        }

        /** In the middle of a voice. It is over, too, when nothing comes any more. */
        boolean midVoice() { return sieve.talking() && now - soundAt < NUDGE; }

        /** Enough of its voice is here, and it is known to be a translation: now and then a bit of what was said comes back as it was. */
        boolean mayBegin(Words w) {
            boolean alone = true;
            for (Side o : sides) alone &= o == this || o.said.isEmpty() && o.spoken.isEmpty();
            boolean known = into == BOTH || !said.isEmpty() && w.whose != into && (alone || !w.spoken.isEmpty());
            int waited = now - since;
            return (known || waited >= 3 * HOLD) && (bytes >= START || !midVoice() || waited >= HOLD);
        }

        void drop() { spoken.clear(); bytes = 0; }

        void play() {
            if (!played && !host.earphones()) { spokenAll++; waitedAll += now - voiceAt; }
            while (!spoken.isEmpty()) voice.play(spoken.poll());
            playsUntil = Math.max(playsUntil, now) + bytes / BYTES;
            bytes = 0;
            played = true;
        }
    }

    /** What was said: for the owner, for the other person, and as it was spoken; whose language that is, or -1. */
    private static final class Words { final String[] in = {"", ""}; String spoken = ""; int whose = -1; }

    private final Host host;
    private final Talk.Voice voice;
    private final VoiceLevel level;
    private final LongSupplier clock;
    private final List<short[]> recent = new ArrayList<>();
    /** Sound for the connections, numbered on and on: first = the number of the first one kept, begun = of the first one of what is being said now, lastVoice = of the last one with a voice. */
    private final List<short[]> sound = new ArrayList<>();
    private int first, begun, lastVoice = -1;
    private Side[] sides;
    /** The voice model while it is asked as well, or null; and whether it was asked about what is being said now. */
    private Side spare;
    private boolean asked;
    /** How often in a row something loud had no words in it, and how often that is taken for a noise without asking the voice model: once more each time it was one, up to twice. */
    private int unheard, patience;
    /** Whose voice is being played, -1 for nobody's. */
    private int voiceOf = -1;
    private volatile boolean hush;
    private LiveHearing.Why why;
    private State shown;

    /** For {@link #report}: what was said, how much of it was translated, how often it was spoken and after how long in all (chunks), connections made, and those that gave no translation. */
    private int heardAll, translatedAll, spokenAll, waitedAll, dialled, silentAll;

    /** Times in chunks: now, the last voice, from when on the phone's own voice is out of the room, the last news, the first words of what is being said, when the phone must have said all it was given. */
    private int now, voiceAt = -AFTER - 1, hearsFrom = TAIL, newsAt, wordsAt, playsUntil;
    /** The last three chunks, a bit for each that was loud; how many were loud since the paragraph began. */
    private int loud, voiced;
    /** How loud the one who speaks is, and the chunk before this one (dBFS). */
    private float loudest, before;
    /** Someone speaks; the translation came out of the loudspeaker; it was silenced by a tap; it isn't spoken at all now; the owner said "stop translating". */
    private boolean speaking, aloud, hushed, mute, stopped;
    /** This service sends silence all the time. */
    private boolean streams;
    private String toldOwner = "", toldOther = "";

    /** one = only one connection can be had. */
    Interpret(Host host, Talk.Voice voice, VoiceLevel level, LongSupplier clock, boolean one) {
        this.host = host;
        this.voice = voice;
        this.level = level;
        this.clock = clock;
        sides = one ? new Side[]{new Side(BOTH)} : new Side[]{new Side(OWNER), new Side(OTHER)};
    }

    /** The voice is silent at once (a tap on the screen) until something else is said; the words stay. Any thread. */
    void hush() { hush = true; }

    /** What was said before it began ("translate live") isn't for the other person. */
    @Override public void prime(short[] pcm) { }

    @Override public boolean feed(short[] pcm, boolean shortAnswer) {
        now++;
        recent.add(pcm.clone());
        if (recent.size() > LEAD) recent.remove(0);
        hearNews();
        watch();
        mend();
        if (stopped || why != null || now % 12 == 0 && !host.goOn((long) (now - Math.max(voiceAt, hearsFrom)) * CHUNK_MS)) return true;
        boolean playing = speak();
        if (playing && !host.earphones()) { hearsFrom = now + TAIL; aloud = true; } // the microphone hears the translation
        if (now == hearsFrom) recent.clear();
        listen(pcm, now > hearsFrom);
        for (Side s : all()) s.send();
        tell(playing);
        return false;
    }

    // ---- The two people ----

    /** Who speaks, and what of it goes out. */
    private void listen(short[] pcm, boolean hears) {
        boolean voice = hears && loudEnough(), open = now - voiceAt <= AFTER;
        loud = hears ? (loud << 1 | (voice ? 1 : 0)) & 7 : 0;
        if (speaking && voice) { voiceAt = now; voiced++; }
        else if (speaking && (now - voiceAt >= PAUSE || !hears)) speaking = false;
        else if (!speaking && Integer.bitCount(loud) >= 2) { // one click is no voice
            begins();
            if (!open) { for (short[] c : recent) add(c); lastVoice = end() - 1; return; } // this chunk is the last of them
        }
        if (open || speaking) add(hears ? pcm.clone() : new short[pcm.length]);
        else if (waitsForSilence()) add(new short[pcm.length]);
        if (speaking && voice) lastVoice = end() - 1;
    }

    private void begins() {
        if (aloud || translated() && now - newsAt > SETTLED) paragraph(words()); // what was said before has been told to the end
        speaking = true;
        hushed = false;
        voiceAt = now;
        loudest = SoundBands.NONE;
        for (Side s : all()) { s.told = false; if (s.resting) s.dial(); }
    }

    /**
     * This chunk is part of a voice: louder than the room, and not much quieter than the one who speaks (then it is a TV or
     * someone else in the room). Two people are not equally loud, so that begins anew with each sentence. While a translation
     * waits to be spoken, a smaller difference is enough, and after 15 s it is spoken anyway: in the street it is never quiet.
     */
    private boolean loudEnough() {
        float db = level.db(), least = Math.max(level.roomDb() + (speaking ? VoiceLevel.KEEP : VoiceLevel.START), FAINT);
        int waits = 0;
        for (Side s : sides) if (!s.spoken.isEmpty()) waits = Math.max(waits, now - s.since);
        loudest = Math.max(loudest - 0.1f, Math.min(db, before));
        before = db;
        return waits < LONGEST && db >= (speaking ? Math.max(least, loudest - Math.max(6, VoiceLevel.OTHERS - 0.25f * waits)) : least);
    }

    /** A connection is still translating what was said. */
    private boolean waitsForSilence() {
        for (Side s : sides) if (s.ready && !s.told && s.into != BOTH) return true;
        return false;
    }

    private int end() { return first + sound.size(); }

    private void add(short[] pcm) {
        sound.add(pcm);
        int keep = begun;
        for (Side s : sides) if (!s.resting) keep = Math.min(keep, s.next);
        while (first < keep || sound.size() > KEPT) { sound.remove(0); first++; }
        begun = Math.max(begun, first);
        for (Side s : all()) s.next = Math.max(s.next, first);
    }

    // ---- The connections ----

    private Side[] all() {
        if (spare == null) return sides;
        Side[] all = java.util.Arrays.copyOf(sides, sides.length + 1);
        all[sides.length] = spare;
        return all;
    }

    private void hearNews() {
        for (Side s : all()) {
            if (s.line == null) continue;
            for (News n; s.failed == null && (n = s.line.next()) != null; ) {
                switch (n.kind) {
                    case READY: s.ready = true; s.readyAt = s.voicedAt = newsAt = now; break;
                    case HEARD:
                        if (spokenWords().isEmpty()) wordsAt = now;
                        s.heard = join(s.heard, n.text, now - s.heardAt > NUDGE);
                        s.heardAt = now;
                        if (!n.language.isEmpty()) s.language = n.language;
                        s.proved = true;
                        newsAt = now;
                        stopped |= host.stops(plain(s.heard));
                        break;
                    case SAID: s.said = join(s.said, n.text, now - s.saidAt > NUDGE); s.saidAt = now; s.proved = true; s.late = false; s.silent = 0; newsAt = now; break;
                    case SOUND: s.hear(n.sound); break;
                    case DONE: s.sieve.over(); break;
                    case LEAVING: s.leaving = true; s.leavingAt = now; break;
                    default: s.failed = n.why;
                }
            }
            if (s.failed == null && !s.ready && clock.getAsLong() - s.dialedMs > CONNECT_MS) s.failed = LiveHearing.Why.SLOW;
        }
        for (Side s : sides) s.parrot = s.into != BOTH && sameWords(s.said, spokenWords());
    }

    /**
     * Someone spoke and no translation comes: the voice model is asked, and at last that connection is given up. Names and
     * single words can be the same in both languages. Who waits in vain says it again and again, so it also counts how
     * long ago the first words came.
     */
    private void watch() {
        if (translated()) { leave(); return; } // they were quicker than the voice model
        if (voiced < ENOUGH) return;
        Words w = words();
        boolean none = w.spoken.isEmpty(), heard = spare != null && !spare.heard.isEmpty();
        if (spare != null && !spare.said.isEmpty() && (heard || !none)) { silentAll++; sides[0].failed = LiveHearing.Why.SILENT; return; } // what it says to a noise doesn't count
        if (!none && w.spoken.indexOf(' ') < 0) return;
        for (Side s : sides) {
            if (!s.ready || s.failed != null || s.into == w.whose || !s.spoken.isEmpty()) continue;
            if (!asked && s.doubtful(none)) { asked = true; spare = new Side(BOTH); }
            if (none && (s.into == BOTH ? s.awake() : !heard && !s.stuck())) continue; // a noise
            int first = none ? s.firstAt : Math.max(wordsAt, s.readyAt);
            boolean again = s.into != BOTH && first > 0 && now - first > (s.late ? LATE : STUCK) + STUCK;
            if (!again && (speaking || s.mayCome())) continue;
            s.silent++;
            silentAll++;
            if (s.into == BOTH && s.silent == 2) { paragraph(w); return; } // perhaps there is nothing to translate in it: the next sentence tells
            s.failed = LiveHearing.Why.SILENT;
        }
    }

    /** The voice model isn't needed. */
    private void leave() {
        if (spare != null) spare.close();
        spare = null;
    }

    /** New connections for those that are gone; one for both directions when there can't be two; then none. */
    private void mend() {
        LiveHearing.Why no = spare == null ? null : spare.failed;
        if (no != null) {
            leave();
            if (host.failed(BOTH, no, no == LiveHearing.Why.REFUSED || no == LiveHearing.Why.NOT_SERVED)) spare = new Side(BOTH); // perhaps it can be made in another way
        }
        boolean over = over();
        if (over && now - Math.max(voiceAt, hearsFrom) > REST) { for (Side s : sides) if (!s.resting) s.rest(); return; }
        for (Side s : sides) {
            if (s.failed == null && s.line == null && !s.resting && now >= s.dialAt) s.dial();
            if (s.failed == null && s.leaving && (over || !speaking && now - s.leavingAt > LAST_CHANCE)) { s.restart(); s.tries = 0; s.dial(); } // now, and not in the middle of a sentence
            if (s.failed == null || s.again()) continue;
            boolean gone = s.failed == LiveHearing.Why.NO_CONNECTION || s.failed == LiveHearing.Why.DROPPED;
            if (gone && s.readyAt > 0 && !speaking && s.next == end()) { s.rest(); continue; } // it worked before and nobody needs it now: the next voice tries again
            for (Side o : sides) o.close();
            if (s.into == BOTH || s.failed == LiveHearing.Why.NO_CONNECTION) why = s.failed;
            else {
                voiceOf = -1;
                if (spare != null && spare.said.isEmpty() && spare.answered()) leave(); // it had its time: a new one hears it once more
                sides = new Side[]{spare == null ? new Side(BOTH) : spare};
                sides[0].downAt = now;
                spare = null;
            }
            return;
        }
    }

    // ---- What the two people get ----

    /** Plays what may be heard now; true while the voice speaks. */
    private boolean speak() {
        if (hush) { hush = false; hushed = true; }
        boolean playing = voice.playing();
        mute = hushed || !host.aloud();
        if (mute || playing && now - playsUntil > AFTER) { // the phone's speaker hangs: nobody would be heard any more
            for (Side s : sides) s.drop();
            if (playing) voice.stop();
            return false;
        }
        if (speaking && !host.earphones()) return playing;
        if (!playing && voiceOf >= 0 && !sides[voiceOf].midVoice()) voiceOf = -1;
        Words w = words();
        for (int i = sides.length - 1; i >= 0; i--) { // one after the other when there are two, the other person's first
            Side s = sides[i];
            if (s.into == w.whose && !sides[1 - i].said.isEmpty() || s.parrot) s.drop(); // mixed words that this side "translated" into the language they were spoken in
            if (s.spoken.isEmpty() || voiceOf >= 0 && voiceOf != i || voiceOf < 0 && !s.mayBegin(w)) continue;
            voiceOf = i;
            s.play();
            playing = true;
        }
        return playing;
    }

    /** More of a translation is to be spoken. */
    private boolean waits() { for (Side s : sides) if (!mute && (!s.spoken.isEmpty() || s.midVoice())) return true; return false; }

    private boolean translated() { for (Side s : sides) if (!s.said.isEmpty() && !s.parrot) return true; return false; }

    /** All that was said is translated, as far as one can tell: a translation that is much shorter than the words isn't at its end. */
    private boolean complete() {
        int longest = 0;
        for (Side s : sides) longest = Math.max(longest, s.said.length());
        return 3 * longest >= spokenWords().length();
    }

    /** Nobody speaks, all of it went out, and nothing more comes to what was said last (words without a translation wait longer for it). */
    private boolean over() {
        boolean wanting = !translated() && !spokenWords().isEmpty();
        for (Side s : sides) if (!s.resting && (!s.ready || !s.told || now - s.toldAt < NUDGE || wanting && s.mayCome())) return false;
        if (spare != null && spare.busy()) return false;
        return !speaking && !waits() && now - newsAt > CALM;
    }

    /** Shows the words so far, in both languages, and what happens now. */
    private void tell(boolean playing) {
        Words w = words();
        boolean done = over();
        for (Side s : sides) done |= !waits() && s.said.length() > LONG && (s.said.length() > 3 * LONG || s.said.matches("(?s).*[.!?।]\\s*"));
        if (done) paragraph(w);
        else if (!w.in[OWNER].isEmpty() && !(w.in[OWNER].equals(toldOwner) && w.in[OTHER].equals(toldOther))) // while a new connection hears them again, the words stay
            host.words(toldOwner = w.in[OWNER], toldOther = w.in[OTHER], false);
        boolean connecting = false, working = spare != null && spare.busy(), noise = w.spoken.isEmpty() && spare != null && !working;
        for (Side s : sides) {
            connecting |= !s.ready && !s.resting && now - s.downAt > NOTICED;
            working |= !s.ready ? s.next < end() : !noise && (w.spoken.isEmpty() && s.awake() ? now - s.voicedAt < LEAST : s.mayCome());
        }
        State state = playing ? State.SPEAKING : connecting ? State.CONNECTING : speaking ? State.HEARING
                : working && voiced >= ENOUGH && !translated() ? State.TRANSLATING : State.LISTENING;
        if (state != shown) host.state(shown = state);
    }

    /** Nothing more comes to these words: what follows is a new paragraph. */
    private void paragraph(Words w) {
        if (!w.in[OWNER].isEmpty()) { host.words(w.in[OWNER], w.in[OTHER], true); heardAll++; }
        if (translated()) translatedAll++;
        for (Side s : sides) { s.heard = s.said = s.language = ""; s.played = false; s.firstAt = 0; }
        if (!w.spoken.isEmpty()) unheard = 0;
        else if (spare != null) { unheard = 0; patience = Math.min(2, patience + 1); }
        else if (voiced >= ENOUGH) unheard++;
        leave();
        asked = false;
        toldOwner = toldOther = "";
        begun = end();
        voiced = 0;
        aloud = hushed = false;
    }

    /** The one that knows best what was said: it translated it, or it heard the most. */
    private Side best() {
        Side best = null;
        for (Side s : sides) if (!plain(s.heard).isEmpty() && (best == null || !s.said.isEmpty() || best.said.isEmpty() && s.heard.length() > best.heard.length())) best = s;
        return best;
    }

    private String spokenWords() { Side s = best(); return s == null ? "" : plain(s.heard); }

    /** The same words for the owner and for the other person, translated where there is a translation, else as they were spoken; and as they were spoken. */
    private Words words() {
        Words w = new Words();
        Side best = best();
        if (best != null) { w.spoken = plain(best.heard); w.whose = host.whose(w.spoken, best.language); }
        for (Side s : sides) {
            String d = plain(s.said);
            if (d.isEmpty() || s.parrot) continue;
            int into = s.into;
            if (into == BOTH) { into = host.whose(d, ""); if (into < 0) into = w.whose == OTHER ? OWNER : OTHER; }
            w.in[into] = d;
        }
        boolean both = !w.in[OWNER].isEmpty() && !w.in[OTHER].isEmpty();
        for (int i = OWNER; i <= OTHER; i++) if (w.in[i].isEmpty() || both && i == w.whose) w.in[i] = w.spoken;
        for (int i = OWNER; i <= OTHER; i++) if (w.in[i].isEmpty()) w.in[i] = w.in[1 - i]; // translated, but never told what was said
        return w;
    }

    /** Pieces of a sentence come with their spaces, a new sentence without one. later = it came after a pause. */
    static String join(String sofar, String piece, boolean later) {
        if (sofar.isEmpty() || piece.isEmpty() || piece.startsWith(sofar)) return Talk.grow(sofar, piece);
        char last = sofar.charAt(sofar.length() - 1), first = piece.charAt(0);
        boolean apart = later ? Character.isLetterOrDigit(first) : ".!?।".indexOf(last) >= 0 && Character.isLetter(first); // not in "3.5"
        return sofar + (apart && !Character.isWhitespace(last) ? " " : "") + piece;
    }

    private static String plain(String words) { return words.replaceAll("\\s+", " ").trim(); }

    /** One of them is the beginning of the other, or all of it. A single word can be the same in both languages, so that doesn't count. */
    static boolean sameWords(String a, String b) {
        if (a.indexOf(' ') < 0 || b.indexOf(' ') < 0) return false;
        String x = letters(a), y = letters(b);
        return x.indexOf(' ') > 0 && y.indexOf(' ') > 0 && (x.startsWith(y) || y.startsWith(x));
    }

    private static String letters(String words) { return plain(words.toLowerCase(java.util.Locale.ROOT).replaceAll("[^\\p{L}\\p{M}\\p{N}]+", " ")); }

    @Override public String text() { return ""; }

    /** Why it can't go on, or null. */
    @Override public LiveHearing.Why why() { return why; }

    /** The owner said "stop translating". */
    boolean stopped() { return stopped; }

    /** One connection does both directions. */
    boolean one() { return sides[0].into == BOTH; }

    /** How it went, for the list under "Microphone" in Jarvis setup: numbers only. "" when nobody spoke and all was well. */
    String report() {
        if (heardAll == 0 && silentAll == 0 && dialled <= 2) return "";
        return heardAll + " said, " + translatedAll + " translated" + (spokenAll == 0 ? "" : String.format(java.util.Locale.ROOT, ", spoken after %.1f s", waitedAll * CHUNK_MS / 1000.0 / spokenAll))
                + ", " + dialled + " connections" + (silentAll == 0 ? "" : ", " + silentAll + " without a translation");
    }

    @Override public void close() {
        for (Side s : all()) s.close();
        voice.release();
        host.closed();
    }
}
