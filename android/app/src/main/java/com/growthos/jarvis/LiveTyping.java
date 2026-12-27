package com.growthos.jarvis;

import android.os.Bundle;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.Collections;
import java.util.List;

/**
 * Live typing: "start typing", and the owner's words appear in the text box on the screen while they speak, in any app,
 * until "stop typing". "New line", "delete that", "clear everything" and "send it" are done, not typed ({@link TypingWords}).
 * It hears with {@link TypingEars}; without them (no Gemini key, no internet) with whatever Jarvis hears a conversation
 * with, one sentence after another. It needs Jarvis control. It never types into a password, code or card box or in a money
 * app, never types a code or a password, and sends nothing without a yes. Main thread, except where noted.
 */
final class LiveTyping implements TypingEars.Page, VoiceBus.Listener {
    /** Nobody spoke for so long: it ends. */
    static final long IDLE_MS = 60_000;
    /** The box gets new words at most this often, and rests {@link #REST} times as long as the app in front took for the last ones. */
    private static final long EVERY_MS = 150;
    private static final int REST = 3;
    /** The cursor may be in another box by now: looked up this often. How long there may be no box at all. */
    private static final long LOOK_MS = 1000, GONE_MS = 4000;
    /** How soon it is looked up whether the app took the words, and how long it may leave the old ones there. */
    private static final long SHOWN_MS = 300, TAKES_MS = 900;
    /** The owner has been told how it works. */
    static final String KEY_KNOWN = "live_typing_known";
    private static final String SECRET = "Boss, I don't type into password or code boxes.";

    private static volatile LiveTyping now;

    private final WakeWordService s;
    private AccessibilityNodeInfo box;
    private TypedText text;
    /** What the box held before the first word; it has shown new text; it said no to it; it takes only pasted text, and what it holds of that. */
    private String before;
    private boolean works, refused, pastes;
    private String pasted = "";
    private boolean waiting;
    private long triedAt, restUntil, lookedAt, goneSince, spokeAt = SystemClock.elapsedRealtime();
    private int sentences;
    private volatile long watchedAt;

    private LiveTyping(WakeWordService s, AccessibilityNodeInfo box) {
        this.s = s;
        into(box);
    }

    private void into(AccessibilityNodeInfo other) {
        box = other;
        before = TypeSend.holds(other);
        text = text == null ? new TypedText(before) : text.in(before);
        works = refused = pastes = false;
        triedAt = 0;
    }

    static boolean on() { return now != null; }

    // ---- On and off ----

    /** "Start typing", "type what I say"; "stop typing" when it is over already. True when the words were about it. */
    static boolean handle(WakeWordService s, String heard) {
        if (TypingWords.starts(heard)) { begin(s, heard); return true; }
        if (!TypingWords.stops(heard)) return false;
        s.remember(heard, "live typing is off already");
        s.say("I'm not typing now, Boss.", s::endInteraction);
        return true;
    }

    private static void begin(WakeWordService s, String heard) {
        AccessibilityNodeInfo root = WhatsAppSender.controlRoot(), cursor = root == null ? null : TypeSend.focused(root);
        String no = s.phoneLocked() ? "Boss, please unlock your phone first." : !WhatsAppSender.running() ? WakeWordService.CONTROL_OFF : root == null ? "Boss, I don't type in this app."
                : cursor != null && TypeSend.secret(cursor) ? SECRET : null;
        if (no != null) { refuse(s, heard, no); return; }
        final int turn = s.turn;
        TypeSend.seek(root, false, () -> turn == s.turn && s.mode == WakeWordService.Mode.RESPONDING, box -> {
            if (box == null) refuse(s, heard, "I can't find a text box here, Boss. Tap where you want to write, then say start typing.");
            else if (TypeSend.secret(box)) refuse(s, heard, SECRET);
            else start(s, heard, box);
        });
    }

    private static void refuse(WakeWordService s, String heard, String why) {
        s.remember(heard, "live typing: not now, " + why);
        s.say(why, s::endInteraction);
    }

    private static void start(WakeWordService s, String heard, AccessibilityNodeInfo box) {
        if (!box.isFocused()) { // as a finger does it: some apps open their box only then
            box.performAction(AccessibilityNodeInfo.ACTION_CLICK);
            box.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
        }
        LiveTyping l = new LiveTyping(s, box);
        now = l;
        VoiceBus.addListener(l);
        ScreenInk.typing(true);
        s.remember(heard, "live typing on");
        s.softWake = false;
        s.lastStep = null;
        boolean button = s.commandOnly && !WakeWordService.isEnabled(s); // "Hey Jarvis" is off: the microphone closes a minute after the last word
        s.session.start(SystemClock.elapsedRealtime(), button ? ActiveSession.BUTTON_WINDOW_MS : ActiveSession.DEFAULT_WINDOW_MS);
        s.nextSessionDelay = 0;
        if (WakeWordService.prefs(s).getBoolean(KEY_KNOWN, false)) { s.ears.beep(); s.endInteraction(); return; }
        WakeWordService.prefs(s).edit().putBoolean(KEY_KNOWN, true).apply();
        s.say("Go ahead, Boss. I type what you say. Say stop typing when you are done.", s::endInteraction);
    }

    private void off(String why) {
        if (now == this) now = null;
        VoiceBus.removeListener(this);
        ScreenInk.typing(false);
        s.main.removeCallbacks(write);
        s.main.removeCallbacks(look);
        s.remember("", "live typing off (" + why + "), " + sentences + (sentences == 1 ? " sentence" : " sentences") + " typed");
    }

    /** Something else needs the microphone or an answer: what was said stays in the box, and it is over. */
    static void cut(String why) {
        LiveTyping l = now;
        if (l == null) return;
        now = null;
        l.text.keepGuess();
        l.write();
        l.off(why);
    }

    /** It can't go on, though the ears still listen. */
    private void giveUp(String why) {
        off(why);
        s.speech.stopTalking();
        s.turn++;
        s.say("Boss, " + why + ", so I stopped typing.", s::endInteraction);
    }

    // ---- What is heard (audio thread) ----

    /** The ears for it, or null when it is over by now. */
    static Hearing open(WakeWordService s, VoiceLevel level) {
        LiveTyping l = now;
        if (l == null) return null;
        s.main.post(() -> { if (now == l) s.updateNotification("Typing what you say. Say \"stop typing\" when you are done.", false); });
        return LiveEars.typing(s, level, l);
    }

    @Override public void guess(String words) { s.main.post(() -> { if (now == this) hearing(words); }); }

    @Override public boolean sentence(String words) {
        TypingWords.Said said = TypingWords.read(words);
        if (said.what == TypingWords.Say.STOP || said.what == TypingWords.Say.SEND || said.what == TypingWords.Say.JARVIS) return true;
        s.main.post(() -> { if (now == this) heard(said); });
        return false;
    }

    @Override public boolean goOn(long quietMs) {
        if (now != this || quietMs > IDLE_MS || s.phoneLocked() || ListenPolicy.inCall(s.audioMode())) return false;
        long at = SystemClock.elapsedRealtime();
        if (at - watchedAt < WakeWordService.RESPONSE_WATCHDOG_MS / 3) return true;
        watchedAt = at;
        s.main.post(() -> {
            if (now != this || !s.asrWanted || s.mode != WakeWordService.Mode.RESPONDING) return;
            s.main.removeCallbacks(s.watchdog); // a long text isn't cut off
            s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS);
        });
        return true;
    }

    /** Its ears are done: a sentence that isn't for the text, a minute of silence, or no connection. mine = said by the owner, as far as voice ID can tell. */
    static void ended(WakeWordService s, TypingEars ears, boolean mine) {
        boolean here = s.fastHandler != null && s.mode == WakeWordService.Mode.RESPONDING && !s.stopping && s.fastTurn == s.turn;
        s.fastHandler = null;
        LiveTyping l = now;
        if (!here) return;
        s.nextSessionDelay = 0;
        if (l == null) { s.endInteraction(); return; }
        if (ears.gaveUp()) {
            s.remember("", "live typing: " + LiveEars.reason(ears.why()) + ", the phone's own ears go on");
            if (ears.heardVoice() && l.text.guess().isEmpty()) l.note("Please say that again, Boss.");
            l.text.keepGuess();
            l.changed();
            s.endInteraction(); // the next listen is an ordinary one
            return;
        }
        String words = ears.text();
        if (words.isEmpty()) { cut("nobody spoke, or the phone is locked or in a call"); l.note("I stopped typing, Boss."); s.endInteraction(); return; }
        l.last(TypingWords.read(words), mine);
    }

    // ---- What is heard (without those ears) ----

    /** An ordinary listen of the conversation heard this. True when it was for the text. */
    static boolean takes(WakeWordService s, List<String> heard) {
        LiveTyping l = now;
        if (l == null || !s.sessionListen || heard.isEmpty() || heard.get(0) == null || heard.get(0).trim().isEmpty()) return false; // what it showed before stays
        TypingWords.Said said = TypingWords.read(heard.get(0));
        s.nextSessionDelay = 0;
        switch (said.what) {
            case STOP: case SEND: l.last(said, true); return true;
            case JARVIS: l.text.guess(""); cut("a command"); return false;
            default: l.heard(said); s.endInteraction(); return true;
        }
    }

    @Override public void onPartial(String words) { if (s.sessionListen) hearing(words); }

    @Override public void onState(String state) {
        if (now != this) return;
        if ("Waiting".equals(state)) { cut("the conversation is over"); return; }
        if (!"Ready".equals(state)) return; // the next listen begins
        if (!text.guess().isEmpty()) { text.keepGuess(); changed(); } // the last one ended without its final words
        if (SystemClock.elapsedRealtime() - spokeAt > IDLE_MS) s.main.post(() -> { if (now == this) WakeWordService.interruptNow(); });
    }

    // ---- The words ----

    private void spoke() {
        spokeAt = SystemClock.elapsedRealtime();
        s.session.touch(spokeAt);
        if (LiveMode.isOn()) LiveMode.touch();
    }

    /** The words being said now. */
    private void hearing(String words) {
        if (!words.isEmpty()) spoke();
        TypingWords.Said said = TypingWords.read(words);
        String w = said.what == TypingWords.Say.JARVIS ? "" : TypingWords.written(said.text);
        text.guess(TypeSend.refusal(w) == null ? w : "");
        changed();
    }

    /** A sentence for the text. */
    private void heard(TypingWords.Said said) {
        spoke();
        if (said.what != TypingWords.Say.TEXT) sync(SystemClock.uptimeMillis()); // it is done to what the owner sees
        switch (said.what) {
            case NEW_LINE: text.say("\n"); break;
            case NEW_PARAGRAPH: text.say("\n\n"); break;
            case DELETE_LAST: text.deleteLast(); break;
            case DELETE_WORD: text.deleteWord(); break;
            case CLEAR: text.clear(); break;
            case UNDO: text.undo(); break;
            case START: text.guess(""); break; // it is on already
            default: type(said.text);
        }
        changed();
    }

    private void type(String sentence) {
        String w = TypingWords.written(sentence);
        if ("secret".equals(TypeSend.refusal(w))) { text.guess(""); note("I don't type codes or passwords."); return; }
        text.say(w);
        if (!w.isEmpty()) sentences++;
    }

    /** For the owner to read, without a sound: they are speaking. */
    private void note(String words) { VoiceBus.saying(words, -1); }

    /** The sentence that ends it. */
    private void last(TypingWords.Said said, boolean mine) {
        if (said.what == TypingWords.Say.JARVIS && !mine) {
            s.remember(said.text, "ignored while typing: not the owner's voice");
            text.guess("");
            changed();
            s.endInteraction(); // it goes on
            return;
        }
        if (said.what == TypingWords.Say.JARVIS) text.guess(""); else type(said.text);
        write();
        off(said.what == TypingWords.Say.STOP ? "stop typing" : said.what == TypingWords.Say.SEND ? "send it" : "a command");
        if (said.what == TypingWords.Say.STOP) { s.say("Done, Boss.", s::endInteraction); return; }
        if (said.what == TypingWords.Say.SEND) { send(); return; }
        s.sessionListen = false; // clearly meant for Jarvis, not the TV
        VoiceBus.heard(said.text);
        VoiceBus.state("Thinking");
        s.talk.handleCommand(Collections.singletonList(said.text));
    }

    /** "Send ..., Boss?", and only a yes sends it. */
    private void send() {
        String all = box == null || !box.refresh() ? "" : TypeSend.holds(box), want = text.text();
        if (!text.shows(all, SystemClock.uptimeMillis())) all = want; // the app is a moment behind
        if (box == null || all.trim().isEmpty()) { s.say("There is nothing to send, Boss.", s::endInteraction); return; }
        TypeSend.ready(box, all, all);
        s.screens.confirmTypedSend();
    }

    // ---- The box ----

    private final Runnable write = this::write, look = this::shown;

    /** The text has changed: into the box with it, as soon as the app in front has had its rest. */
    private void changed() {
        if (waiting) return;
        waiting = true;
        s.main.postDelayed(write, Math.max(0, restUntil - SystemClock.uptimeMillis()));
    }

    private void write() {
        s.main.removeCallbacks(write);
        waiting = false;
        long from = SystemClock.uptimeMillis();
        String have = sync(from);
        if (have == null) { missing(from); return; }
        goneSince = 0;
        String want = text.text();
        if (pastes) add(want);
        else if (want.equals(have)) text.put(want, from);
        else {
            Bundle b = new Bundle();
            b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, want);
            refused = !box.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b); // the cursor goes to its end
            put(want, from);
        }
        long to = SystemClock.uptimeMillis();
        restUntil = to + Math.max(EVERY_MS, REST * (to - from));
    }

    /** What the box holds now, which everything goes on from; null when there is none. */
    private String sync(long at) {
        String have = find(at);
        if (have != null && text.changed(have, at)) pasted = have;
        return have;
    }

    /** What the box with the cursor holds, also when the owner has gone to another one; null when there is none, or it is for a password. */
    private String find(long at) {
        boolean there = box != null && box.refresh();
        if (!there || at - lookedAt > LOOK_MS) {
            lookedAt = at;
            AccessibilityNodeInfo root = WhatsAppSender.controlRoot(), b = root == null ? null : TypeSend.focused(root);
            if (b == null) b = root == null || there ? box : TypeSend.findBox(root, false);
            if (root == null || b == null || TypeSend.secret(b)) { box = null; return null; }
            if (!b.equals(box)) into(b);
        }
        return TypeSend.holds(box);
    }

    private void missing(long at) {
        if (now != this) return;
        if (goneSince == 0) goneSince = at;
        if (at - goneSince > GONE_MS) { giveUp("I don't see a text box any more"); return; }
        restUntil = at + LOOK_MS / 2;
        changed();
    }

    private void put(String all, long at) {
        text.put(all, at);
        if (triedAt == 0) triedAt = at;
        s.main.removeCallbacks(look);
        s.main.postDelayed(look, SHOWN_MS);
    }

    /** A moment after a change: did the app take it? */
    private void shown() {
        if (now != this || box == null || !box.refresh()) return;
        String have = TypeSend.holds(box);
        long at = SystemClock.uptimeMillis();
        works |= !have.equals(before);
        if (text.shows(have, at) || works) return; // or it is a moment behind, or the owner is at it too
        if (at - triedAt < TAKES_MS && !(refused && !pastes)) { s.main.postDelayed(look, SHOWN_MS); return; }
        if (pastes) { giveUp("this box doesn't take my typing"); return; }
        pastes = true; // it ignores new text, but may take what is pasted: whole sentences, as they are done
        text.refused(pasted = have, at);
        triedAt = 0;
        changed();
    }

    /** Pastes what is new. Only the end of a text can grow this way. */
    private void add(String want) {
        if (!text.guess().isEmpty() || want.equals(pasted)) return;
        if (!want.startsWith(pasted)) {
            text = new TypedText(pasted);
            note("In this box I can only add words.");
            return;
        }
        TypeSend.paste(box, want.substring(pasted.length()));
        pasted = want;
        put(want, SystemClock.uptimeMillis());
    }
}
