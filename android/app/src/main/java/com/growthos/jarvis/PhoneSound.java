package com.growthos.jarvis;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.AudioRecordingConfiguration;
import android.os.Build;
import android.util.Log;

/**
 * Sharing the phone's sound with other apps, for {@link WakeWordService}:
 *  - lowers music and videos while Jarvis listens and talks (they come back by themselves after);
 *  - notices when Android gives the microphone to another app (a video call, voice typing, a recorder) so Jarvis
 *    hears only silence, and says so on the notification instead of looking deaf.
 */
final class PhoneSound {
    private static final String TAG = "JarvisWake";
    private final WakeWordService s;
    private AudioFocusRequest duckRequest;
    private volatile boolean silenced;

    PhoneSound(WakeWordService s) { this.s = s; }

    /** Android's audio mode now (normal, ringing, in a call). */
    static int mode(Context c) {
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        return am == null ? ListenPolicy.MODE_NORMAL : am.getMode();
    }

    /** Main thread. on = lower other apps' sound now (only when music is actually playing and no call is on). */
    void duck(boolean on) {
        AudioManager am = (AudioManager) s.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return;
        try {
            if (on && duckRequest == null && ListenPolicy.duckMedia(am.isMusicActive(), am.getMode())) {
                duckRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                        .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                        .setOnAudioFocusChangeListener(change -> { if (change == AudioManager.AUDIOFOCUS_LOSS) duckRequest = null; }, s.main).build(); // a video started: it can be lowered again
                if (am.requestAudioFocus(duckRequest) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) duckRequest = null;
            } else if (!on && duckRequest != null) {
                am.abandonAudioFocusRequest(duckRequest);
                duckRequest = null;
            }
        } catch (Exception ex) { ErrorLog.ignored("PhoneSound.duck", ex); duckRequest = null; }
    }

    /** A video or music comes out of the phone's own speaker now, so the microphone hears it over the owner's words. */
    boolean loud() {
        AudioManager am = (AudioManager) s.getSystemService(Context.AUDIO_SERVICE);
        return am != null && ListenPolicy.duckMedia(am.isMusicActive(), am.getMode()) && !earphones(am);
    }

    /** Earphones are connected, so the microphone doesn't hear what the phone plays. */
    static boolean earphones(AudioManager am) {
        for (android.media.AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) if (earphones(d.getType())) return true;
        return false;
    }

    /** Wired, USB and Bluetooth earphones (26 = Bluetooth LE). */
    static boolean earphones(int t) {
        return t == android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET || t == android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES
                || t == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || t == android.media.AudioDeviceInfo.TYPE_USB_HEADSET || t == 26;
    }

    /** True while Android gives Jarvis's recording only silence because another app has the mic. */
    boolean silenced() { return silenced; }

    /** Audio thread, when a new recording starts. */
    void resetSilenced() { silenced = false; }

    /** Audio thread, about once a second: tells the owner when another app took the mic, and when Jarvis has it back. */
    void noteSilenced(AudioRecord rec) {
        if (Build.VERSION.SDK_INT < 29) return;
        boolean now;
        try {
            AudioRecordingConfiguration conf = rec.getActiveRecordingConfiguration();
            now = conf != null && conf.isClientSilenced();
        } catch (Exception ex) { ErrorLog.ignored("PhoneSound.noteSilenced", ex); return; }
        if (now == silenced) return;
        silenced = now;
        Log.i(TAG, now ? "another app has the microphone; Jarvis hears silence" : "microphone is back");
        s.main.post(() -> {
            if (s.mode != WakeWordService.Mode.WAITING || s.stopping) return;
            if (silenced) s.updateNotification("Another app is using the microphone. I'll hear you again when it stops.", false);
            else s.updateNotification("Say \"" + WakeWordService.prefs(s).getString(WakeWordService.KEY_PHRASE, "Hey Jarvis") + "\". Audio stays on this phone.", false);
        });
    }
}
