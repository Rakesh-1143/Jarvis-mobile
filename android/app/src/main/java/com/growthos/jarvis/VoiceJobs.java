package com.growthos.jarvis;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.speech.tts.Voice;
import java.util.List;
import java.util.Locale;

/**
 * Changes Jarvis's voice when the owner says so ({@link VoiceAsk}). The ready voices have to be downloaded once: Jarvis asks
 * first, and says in the new voice when they are there. Who says no keeps the voices of the phone, one after the other.
 */
final class VoiceJobs {
    private static final String KEY_NO = "jarvis_voices_no";
    /** A no holds this long for "change your voice"; asking for a voice by its name asks again. */
    private static final long NO_FOR_MS = 30L * 24 * 60 * 60_000;
    private final WakeWordService s;

    VoiceJobs(WakeWordService s) { this.s = s; }

    void run(String heard, String target) {
        SharedPreferences p = WakeWordService.prefs(s);
        String now = JarvisVoice.picked(s);
        switch (target) {
            case VoiceAsk.LIST: s.remember(heard, "voices listed"); s.say(names(), s::endInteraction); return;
            case VoiceAsk.OPEN: s.remember(heard, "voices opened"); s.say("Here are my voices, Boss.", () -> { open(s); s.endInteraction(); }); return;
            case VoiceAsk.NORMAL:
                JarvisVoice.pick(s, JarvisVoice.PHONE);
                p.edit().remove(WakeWordService.KEY_VOICE).apply();
                if (s.tts != null && s.ttsReady) s.tts.setLanguage(new Locale("en", "IN"));
                s.remember(heard, "voice: the phone's");
                s.say("Okay Boss, back to my normal voice.", s::endInteraction);
                return;
            case VoiceAsk.EACH: {
                Runnable on = () -> { p.edit().putBoolean(JarvisVoice.KEY_EACH, true).apply(); if (!JarvisVoice.engine(s)) JarvisVoice.pick(s, VoiceList.ALL.get(0).id); };
                if (!VoicePack.READY.installed(s)) { offer(heard, VoiceList.ALL.get(0).id, on); return; }
                on.run();
                s.remember(heard, "voice: a new one for each answer");
                s.say("Okay Boss, every answer comes in another voice now. Say keep this voice when you like one.", s::endInteraction);
                return;
            }
            case VoiceAsk.SAME:
                JarvisVoice.keepThis(s);
                s.remember(heard, "voice: stays " + JarvisVoice.picked(s));
                s.say("Okay Boss, I'll keep this voice.", s::endInteraction);
                return;
            case VoiceAsk.COPY:
                s.remember(heard, "copy my voice opened");
                s.say("Okay Boss. Read me five short sentences on this page, and then I speak like you.", () -> { open(s, VoiceCopyActivity.class); s.endInteraction(); });
                return;
            case VoiceAsk.MINE:
                if (!JarvisVoice.mineThere(s) && MyVoice.installed(s)) { take(heard, JarvisVoice.TRAINED, "Okay Boss. This is your own voice."); return; }
                if (!JarvisVoice.mineThere(s)) {
                    s.remember(heard, "own voice: none yet");
                    s.say("Boss, I don't have your voice yet. Read me five short sentences on this page, and then I speak like you.", () -> { open(s, VoiceCopyActivity.class); s.endInteraction(); });
                    return;
                }
                take(heard, JarvisVoice.MINE, "Okay Boss. This is your own voice.");
                return;
            case VoiceAsk.NEXT:
                if (!VoicePack.READY.installed(s) && !VoicePack.READY.downloading() && System.currentTimeMillis() - p.getLong(KEY_NO, 0) < NO_FOR_MS) { nextOfPhone(heard); return; }
                if (now.equals(VoiceList.ALL.get(VoiceList.ALL.size() - 1).id) && JarvisVoice.mineThere(s)) { take(heard, JarvisVoice.MINE, "This is your own voice, Boss."); return; }
                take(heard, VoiceList.after(now).id, null);
                return;
            case VoiceAsk.WOMAN: take(heard, VoiceList.after(now, true).id, null); return;
            case VoiceAsk.MAN: take(heard, VoiceList.after(now, false).id, null); return;
            default: take(heard, VoiceList.byId(target) == null ? VoiceList.after(now).id : target, null);
        }
    }

    /** Takes a voice, or offers the download it needs. words = what he says with it; null = its name. */
    private void take(String heard, String voice, String words) {
        if (VoiceList.byId(voice) != null && !VoicePack.READY.installed(s)) { offer(heard, voice, null); return; }
        WakeWordService.prefs(s).edit().putBoolean(JarvisVoice.KEY_EACH, false).apply(); // one voice was asked for
        JarvisVoice.pick(s, voice);
        s.remember(heard, "voice: " + voice);
        s.say(words != null ? words : hello(voice), s::endInteraction);
    }

    /** "Okay Boss, this is Lily." */
    private static String hello(String voice) { return "Okay Boss, this is " + VoiceList.byId(voice).name + ". Say change your voice for the next one."; }

    private void offer(String heard, String voice, Runnable then) {
        if (VoicePack.READY.downloading()) {
            wish(voice);
            s.remember(heard, "voices: still downloading");
            s.say("Boss, my new voices are still coming, " + VoicePack.READY.progress + " percent are here. I'll tell you when I have them.", s::endInteraction);
            return;
        }
        ConnectivityManager net = (ConnectivityManager) s.getSystemService(Context.CONNECTIVITY_SERVICE);
        boolean paid = net != null && net.isActiveNetworkMetered();
        s.say("Boss, I have ten new voices. They have to come to your phone once, " + VoicePack.READY.size() + (paid ? ", and you're on mobile data now" : "") + ". Shall I get them?", () -> s.listen(r -> {
            boolean yes = false;
            for (String w : r) if (VoiceCommand.isYes(w)) { yes = true; break; }
            if (!yes) {
                WakeWordService.prefs(s).edit().putLong(KEY_NO, System.currentTimeMillis()).apply();
                s.remember(heard, "voices: not now");
                s.say("Okay Boss, I won't.", s::endInteraction);
                return;
            }
            wish(voice);
            if (then != null) then.run();
            download(s);
            s.remember(heard, "voices: downloading");
            s.say("Okay Boss, I'm getting them. I'll tell you when they're here.", s::endInteraction);
        }));
    }

    /** Taken as soon as the files are there ({@link JarvisVoice#picked}). */
    private void wish(String voice) { WakeWordService.prefs(s).edit().putString(JarvisVoice.KEY, voice).apply(); }

    /** Gets the voices, and tells the owner how it went, in the new voice when it worked. */
    static void download(Context c) {
        JarvisVoice.download(c, err -> {
            String v = JarvisVoice.picked(c), said = v.equals(JarvisVoice.MINE) ? "This is your own voice." : VoiceList.byId(v) == null ? "Say use James, or change your voice." : "This is " + VoiceList.byId(v).name + ".";
            WakeWordService.announce(err == null ? "Boss, my new voices are here. " + said : "Boss, my new voices didn't come. " + err + ".");
        });
    }

    private String names() {
        StringBuilder b = new StringBuilder("Boss, I have ten voices: ");
        int n = VoiceList.ALL.size();
        for (int i = 0; i < n; i++) b.append(i == 0 ? "" : i == n - 1 ? " and " : ", ").append(VoiceList.ALL.get(i).name);
        b.append(JarvisVoice.mineThere(s) || MyVoice.installed(s) ? ", and your own voice. " : ". Say copy my voice, and I learn yours too. ");
        if (!VoicePack.READY.installed(s)) return b + "They have to be downloaded once. Say use James, and I'll get them.";
        String now = JarvisVoice.picked(s);
        return b + (VoiceList.byId(now) == null ? "" : "This is " + VoiceList.byId(now).name + ". ") + "Say use, and the name.";
    }

    /** As before there were ready voices: the phone's own ones for Indian English, one after the other. */
    private void nextOfPhone(String heard) {
        if (!s.ttsReady || s.tts == null) { s.remember(heard, "voice: speech not ready"); s.endInteraction(); return; }
        SharedPreferences p = WakeWordService.prefs(s);
        List<Voice> vs = s.voices.jarvisVoices();
        if (vs.isEmpty()) {
            s.remember(heard, "voice: the phone has one");
            s.say("Boss, this phone has only one voice of its own. Say use James, and I'll get my ten new ones.", s::endInteraction);
            return;
        }
        String cur = p.getString(WakeWordService.KEY_VOICE, "");
        int i = 0;
        for (int k = 0; k < vs.size(); k++) if (vs.get(k).getName().equals(cur)) { i = k + 1; break; }
        Voice v = vs.get(i % vs.size());
        s.tts.setVoice(v);
        p.edit().putString(WakeWordService.KEY_VOICE, v.getName()).apply();
        s.remember(heard, "voice " + (i % vs.size() + 1) + " of " + vs.size() + ": " + v.getName());
        s.say("This is voice " + (i % vs.size() + 1) + " of the phone's " + vs.size() + ", Boss. I have ten more: say use James, and I'll get them.", s::endInteraction);
    }

    static void open(Context c) { open(c, VoicesActivity.class); }

    private static void open(Context c, Class<?> screen) { c.startActivity(new Intent(c, screen).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)); }
}
