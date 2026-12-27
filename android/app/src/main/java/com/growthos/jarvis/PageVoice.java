package com.growthos.jarvis;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * The spoken conversation on Jarvis's own page, live: the owner's words while they are said, and the answer while it is
 * spoken ("jarvis-native-voice" events, frontend/live-voice.js). The page's microphone starts real-time talk
 * ({@link LiveTalk}) here. Only while the page is on screen, and the page doesn't keep the words. Main thread.
 */
final class PageVoice implements VoiceBus.Listener {
    /** The page gets the owner's words and the voice's progress at most this often (ms). */
    static final long EVERY_MS = 80;

    private final Context c;
    private final SpeechBridge.Sink page;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable sendWaiting = this::sendWaiting;
    /** The newest words, and how far the voice has got, that still wait to be sent. A newer one replaces them. */
    private JSONObject words, saying;
    private long sentAt;
    private boolean onScreen;
    /** The owner spoke: what Jarvis says now belongs to it. A note about a typed job doesn't (the page has its own line for it). */
    private boolean spoken;
    /** Live mode was started with the page's microphone. */
    private boolean mine;
    /** The page that is loaded shows the conversation (an older one, or the settings page, doesn't). */
    private boolean able;
    private static volatile boolean showing;

    PageVoice(Context c, SpeechBridge.Sink page) { this.c = c; this.page = page; }

    /** True when the page's microphone can be real-time talk now. Any thread. */
    static boolean canTalk(Context c) {
        return LiveTalk.usable(c) && GeminiClient.online(c) && c.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    /** The page's microphone was tapped: a real-time conversation until it is tapped again, or live mode ends by itself. */
    void start() {
        mine = true;
        LiveMode.set(true);
        WakeWordService s = WakeWordService.running();
        if (s != null && s.mode == WakeWordService.Mode.RESPONDING) { // already in a conversation: it goes on as real-time talk
            s.session.start(SystemClock.elapsedRealtime());
            WakeWordService.interruptNow();
        } else if (!WakeWordService.start(c, WakeWordService.ACTION_LISTEN_NOW)) stop(); // Android said no
    }

    void stop() {
        mine = false;
        if (!LiveMode.isOn()) { onState("Waiting"); return; }
        LiveMode.set(false); // the page hears of it in onLive
        WakeWordService.interruptNow();
    }

    /** True while the page shows the conversation itself: then {@link LiveCaption} doesn't lay it over the page. Any thread. */
    static boolean showing() { return showing; }

    /** Another page is loading (false), or it said that it shows the conversation (true). */
    void able(boolean able) {
        this.able = able;
        showing = able && onScreen;
    }

    /** The page is on screen (again): it gets the words from now on, and learns whether real-time talk is going on. */
    void shown() {
        onScreen = true;
        mine &= LiveMode.isOn(); // it may have ended while another app was on the screen
        able(able);
        VoiceBus.addListener(this);
        WakeWordService s = WakeWordService.running();
        send(state(s != null && s.mode == WakeWordService.Mode.RESPONDING ? "Ready" : "Waiting"));
    }

    /** The page left the screen. Without the LIVE pill nobody would see that Jarvis still listens, so a talk begun on the page ends then. */
    void hidden() {
        VoiceBus.removeListener(this);
        main.removeCallbacks(sendWaiting);
        words = saying = null;
        onScreen = spoken = false;
        able(able);
        if (mine && LiveMode.isOn() && !WhatsAppSender.running()) stop();
    }

    @Override public void onPartial(String text) {
        String own = CaptionWords.shown(text);
        if (own == null || own.isEmpty()) return;
        spoken = true;
        words = event("words", "text", own);
        soon();
    }

    /** They go above the answer in the chat. {@link LiveCaption}, with room for one of them, stays with the answer. */
    @Override public void onLate(String text) { onPartial(text); }

    @Override public void onHeard(String text) {
        spoken = true;
        words = null; // the final ones are here
        String own = CaptionWords.shown(text);
        if (own != null && !own.isEmpty()) now(event("heard", "text", own));
    }

    @Override public void onSaying(String sentence, int saidTo) {
        if (!spoken && !LiveTalk.running()) return;
        saying = event("saying", "text", sentence);
        put(saying, "to", saidTo);
        soon();
    }

    @Override public void onState(String state) {
        if ("Waiting".equals(state)) spoken = false;
        now(state(state));
    }

    @Override public void onLive(boolean on) {
        if (!on) mine = false;
        now(state(on ? "Ready" : "Waiting"));
    }

    private static JSONObject state(String state) {
        JSONObject o = event("state", "state", state);
        put(o, "talk", !"Waiting".equals(state) && LiveMode.isOn()); // a call or music may have stopped the talk: tapping the microphone goes on
        return o;
    }

    private static JSONObject event(String type, String key, String value) {
        JSONObject o = new JSONObject();
        put(o, "type", type);
        put(o, key, value == null ? "" : value);
        return o;
    }

    private static void put(JSONObject o, String key, Object value) {
        try { o.put(key, value); } catch (JSONException e) { ErrorLog.ignored("PageVoice." + key, e); }
    }

    /** At once when the last one is long enough ago, else in a moment together with what comes meanwhile. */
    private void soon() {
        main.removeCallbacks(sendWaiting);
        long wait = sentAt + EVERY_MS - SystemClock.elapsedRealtime();
        if (wait <= 0) sendWaiting(); else main.postDelayed(sendWaiting, wait);
    }

    private void sendWaiting() {
        sentAt = SystemClock.elapsedRealtime();
        JSONObject w = words, s = saying;
        words = saying = null;
        if (w != null) send(w);
        if (s != null) send(s);
    }

    /** In order: what still waits goes first. */
    private void now(JSONObject event) {
        main.removeCallbacks(sendWaiting);
        sendWaiting();
        send(event);
    }

    private void send(JSONObject event) { if (onScreen) page.send(event.toString()); }
}
