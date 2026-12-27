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
        enum Kind { READY, HEARD, SAID, SOUND, LEAVING, LOST }
        final Kind kind; final String text; final byte[] sound; final LiveHearing.Why why;
        private News(Kind kind, String text, byte[] sound, LiveHearing.Why why) { this.kind = kind; this.text = text; this.sound = sound; this.why = why; }
        static final News READY = new News(Kind.READY, "", null, null), LEAVING = new News(Kind.LEAVING, "", null, null);
        /** More of the words as they were spoken, and as they are translated. */
        static News heard(String text) { return new News(Kind.HEARD, text, null, null); }
        static News said(String text) { return new News(Kind.SAID, text, null, null); }
        static News sound(byte[] pcm) { return new News(Kind.SOUND, "", pcm, null); }
        static News lost(LiveHearing.Why why) { return new News(Kind.LOST, "", null, why); }
    }

    interface Line {
        void sound(short[] pcm);
        /** The speaker paused: translate now. */
        void finish();
        News next();
        /** Bytes that are still waiting to be sent. */
        long waiting();
        void close();
    }

    enum State { CONNECTING, LISTENING, HEARING, SPEAKING }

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
        /** Whose language these words are written in: {@link #OWNER}, {@link #OTHER}, or -1 when their letters don't tell. */
        int whose(String words);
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
    /** The end of the voice is still in the room for this long. */
    static final int TAIL = 4;
    /** A bit of silence goes out after 40 quiet seconds: Google ends a connection that is silent for two minutes. */
    static final int ALIVE = 500;
    /** Nothing new for 1.6 s while nobody speaks: what was said is complete. */
    static final int CALM = 20;
    /** Someone who speaks on and on gets a new paragraph at the end of a sentence after so many letters, or at three times as many. */
    static final int LONG = 220;
    static final long CONNECT_MS = 5000, TOO_MUCH = 260_000;
    /** Connections tried in a row; one that lasted this long (8 s) was a good one. */
    static final int TRIES = 3, GOOD = 100;
    /** At most this much sound (40 s) waits for a new connection. */
    static final int KEPT = 500;

    /** One of the connections, and what it made of what is being said now. */
    private final class Side {
        final int into;
        Line line;
        boolean ready, leaving;
        LiveHearing.Why failed;
        int tries, readyAt;
        long dialedMs;
        /** The next chunk of {@link #sound} to send. */
        int next = begun;
        String heard = "", said = "";
        /** Its voice, waiting for the speaker's pause. */
        final ArrayDeque<byte[]> spoken = new ArrayDeque<>();

        Side(int into) { this.into = into; dial(); }

        void dial() {
            tries++;
            ready = leaving = false;
            failed = null;
            dialedMs = clock.getAsLong();
            line = host.open(into);
        }

        /** The connection is gone. A new one hears again what wasn't translated yet. False when there can be none. */
        boolean again() {
            line.close();
            if (ready && now - readyAt > GOOD) tries = 0;
            if (said.isEmpty()) { next = begun; heard = ""; }
            LiveHearing.Why reason = failed;
            ready = false;
            if (!host.failed(into, reason, tries < TRIES)) return false;
            dial();
            return true;
        }

        void send() {
            if (!ready) return;
            while (next < first + sound.size()) line.sound(sound.get(next++ - first));
            if (line.waiting() > TOO_MUCH) failed = LiveHearing.Why.SLOW;
        }
    }

    private final Host host;
    private final Talk.Voice voice;
    private final VoiceLevel level;
    private final LongSupplier clock;
    private final List<short[]> recent = new ArrayList<>();
    /** Sound for the connections, numbered on and on: first = the number of the first one kept, begun = of the first one of what is being said now. */
    private final List<short[]> sound = new ArrayList<>();
    private int first, begun;
    private Side[] sides;
    /** Whose voice is being played, -1 for nobody's. */
    private int voiceOf = -1;
    private volatile boolean hush;
    private LiveHearing.Why why;
    private State shown;

    /** Times in chunks: now, the last voice, from when on the phone's own voice is out of the room, the last news, the last sound for the connections. */
    private int now, voiceAt = -AFTER - 1, hearsFrom = TAIL, newsAt, soundAt;
    private int loud;
    /** Someone speaks; the connection knows that they paused; the translation came out of the loudspeaker; the owner said "stop translating". */
    private boolean speaking, asked = true, aloud, stopped;
    private String toldOwner = "", toldOther = "";

    /** one = only one connection can be had. */
    Interpret(Host host, Talk.Voice voice, VoiceLevel level, LongSupplier clock, boolean one) {
        this.host = host;
        this.voice = voice;
        this.level = level;
        this.clock = clock;
        sides = one ? new Side[]{new Side(BOTH)} : new Side[]{new Side(OWNER), new Side(OTHER)};
    }

    /** The voice is silent at once (a tap on the screen); the words stay. Any thread. */
    void hush() { hush = true; }

    /** What was said before it began ("translate live") isn't for the other person. */
    @Override public void prime(short[] pcm) { }

    @Override public boolean feed(short[] pcm, boolean shortAnswer) {
        now++;
        recent.add(pcm.clone());
        if (recent.size() > LEAD) recent.remove(0);
        hearNews();
        mend();
        if (stopped || why != null || now % 12 == 0 && !host.goOn((long) (now - Math.max(voiceAt, hearsFrom)) * CHUNK_MS)) return true;
        boolean playing = speak();
        if (playing && !host.earphones()) { hearsFrom = now + TAIL; aloud = true; } // the microphone hears the translation
        if (now == hearsFrom) { level.begin(); recent.clear(); }
        listen(pcm, now > hearsFrom);
        for (Side s : sides) s.send();
        if (!speaking && !asked) { asked = true; for (Side s : sides) if (s.ready && s.into == BOTH) s.line.finish(); }
        tell(playing);
        return false;
    }

    /** Who speaks, and what of it goes out. */
    private void listen(short[] pcm, boolean hears) {
        boolean voiced = hears && level.quietFor() == 0, open = now - voiceAt <= AFTER;
        loud = hears ? (loud << 1 | (voiced ? 1 : 0)) & 7 : 0;
        if (speaking && voiced) voiceAt = now;
        else if (speaking && (now - voiceAt >= PAUSE || !hears)) speaking = false;
        else if (!speaking && Integer.bitCount(loud) >= 2) { // one click is no voice
            if (aloud) paragraph(texts()); // what was said before has been told to the end
            speaking = true;
            asked = false;
            voiceAt = now;
            if (!open) { for (short[] c : recent) add(c); return; } // this chunk is the last of them
        }
        if (open || speaking) add(hears ? pcm.clone() : new short[pcm.length]);
        else if (now - soundAt > ALIVE) add(new short[pcm.length]);
    }

    private void add(short[] pcm) {
        sound.add(pcm);
        soundAt = now;
        int keep = begun;
        for (Side s : sides) if (s.ready) keep = Math.min(keep, s.next);
        while (first < keep || sound.size() > KEPT) { sound.remove(0); first++; }
        begun = Math.max(begun, first);
        for (Side s : sides) s.next = Math.max(s.next, first);
    }

    // ---- The connections ----

    private void hearNews() {
        for (Side s : sides) {
            for (News n; s.failed == null && (n = s.line.next()) != null; ) {
                newsAt = now;
                switch (n.kind) {
                    case READY: s.ready = true; s.readyAt = now; break;
                    case HEARD: s.heard = Talk.grow(s.heard, n.text); stopped |= host.stops(plain(s.heard)); break;
                    case SAID: s.said = Talk.grow(s.said, n.text); break;
                    case SOUND: s.spoken.add(n.sound); break;
                    case LEAVING: s.leaving = true; break;
                    default: s.failed = n.why;
                }
            }
            if (s.failed == null && !s.ready && clock.getAsLong() - s.dialedMs > CONNECT_MS) s.failed = LiveHearing.Why.SLOW;
        }
    }

    /** New connections for those that are gone; one for both directions when there can't be two; then none. */
    private void mend() {
        for (Side s : sides) {
            if (s.leaving && s.failed == null && over()) { s.line.close(); s.tries = 0; s.dial(); } // now, and not in the middle of a sentence
            if (s.failed == null || s.again()) continue;
            for (Side o : sides) o.line.close();
            if (s.into == BOTH) why = s.failed; else sides = new Side[]{new Side(BOTH)};
            return;
        }
    }

    // ---- What the two people get ----

    /** Plays what may be heard now; true while the voice speaks. */
    private boolean speak() {
        boolean quiet = hush || !host.aloud();
        hush = false;
        if (quiet) { for (Side s : sides) s.spoken.clear(); if (voice.playing()) voice.stop(); return false; }
        if (speaking && !host.earphones()) return voice.playing();
        String[] t = texts();
        for (Side s : sides) {
            int whose = s.into == BOTH ? -1 : host.whose(t[2]);
            if (whose == s.into) s.spoken.clear(); // mixed words that this side "translated" into the language they were spoken in
        }
        boolean playing = voice.playing();
        if (!playing) voiceOf = -1;
        for (int i = sides.length - 1; i >= 0; i--) { // one after the other when there are two, the other person's first
            Side s = sides[i];
            if (s.spoken.isEmpty() || voiceOf >= 0 && voiceOf != i) continue;
            voiceOf = i;
            while (!s.spoken.isEmpty()) voice.play(s.spoken.poll());
            playing = true;
        }
        return playing;
    }

    private boolean waits() { for (Side s : sides) if (!s.spoken.isEmpty()) return true; return false; }

    /** Nobody speaks, all of it went out, and nothing more comes to what was said last (words without a translation wait longer for it). */
    private boolean over() {
        boolean translated = false;
        for (Side s : sides) { if (!s.ready || s.next < first + sound.size()) return false; translated |= !s.said.isEmpty(); }
        return !speaking && !waits() && now - newsAt > (translated ? CALM : 3 * CALM) && now - voiceAt > PAUSE;
    }

    /** Shows the words so far, in both languages, and what happens now. */
    private void tell(boolean playing) {
        String[] t = texts();
        boolean done = over();
        for (Side s : sides) done |= !waits() && s.said.length() > LONG && (s.said.length() > 3 * LONG || s.said.matches("(?s).*[.!?।]\\s*"));
        done &= !t[OWNER].isEmpty();
        if (done) paragraph(t);
        else if (!t[OWNER].equals(toldOwner) || !t[OTHER].equals(toldOther)) host.words(toldOwner = t[OWNER], toldOther = t[OTHER], false);
        boolean ready = true;
        for (Side s : sides) ready &= s.ready;
        State state = playing ? State.SPEAKING : !ready ? State.CONNECTING : speaking ? State.HEARING : State.LISTENING;
        if (state != shown) host.state(shown = state);
    }

    /** Nothing more comes to these words: what follows is a new paragraph. */
    private void paragraph(String[] t) {
        if (!t[OWNER].isEmpty()) host.words(t[OWNER], t[OTHER], true);
        for (Side s : sides) s.heard = s.said = "";
        toldOwner = toldOther = "";
        begun = first + sound.size();
        aloud = false;
    }

    /** The same words for the owner and for the other person, translated where there is a translation, else as they were spoken; and as they were spoken. */
    private String[] texts() {
        String[] t = {"", "", ""};
        String heard = "";
        for (Side s : sides) {
            String h = plain(s.heard), d = plain(s.said);
            if (h.length() > heard.length()) heard = h;
            if (d.isEmpty()) continue;
            if (!h.isEmpty()) t[2] = h; // the one that translated it knows best what was said
            t[s.into == BOTH ? host.whose(d) == OWNER ? OWNER : OTHER : s.into] = d;
        }
        if (t[2].isEmpty()) t[2] = heard;
        int whose = t[OWNER].isEmpty() || t[OTHER].isEmpty() ? -1 : host.whose(t[2]);
        for (int i = OWNER; i <= OTHER; i++) if (t[i].isEmpty() || i == whose) t[i] = t[2];
        return t;
    }

    private static String plain(String words) { return words.replaceAll("\\s+", " ").trim(); }

    @Override public String text() { return ""; }

    /** Why it can't go on, or null. */
    @Override public LiveHearing.Why why() { return why; }

    /** The owner said "stop translating". */
    boolean stopped() { return stopped; }

    @Override public void close() {
        for (Side s : sides) s.line.close();
        voice.release();
        host.closed();
    }
}
