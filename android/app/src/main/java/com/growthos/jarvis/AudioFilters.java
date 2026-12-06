package com.growthos.jarvis;

import android.media.audiofx.AcousticEchoCanceler;
import android.media.audiofx.NoiseSuppressor;

/**
 * The phone's echo canceller and noise filter for the wake-word microphone. They remove Jarvis's own voice so
 * "Hey Jarvis" is heard while it talks, but on some phones (Moto G31) they bend the sound enough that the wake model
 * stops firing, so they are only switched on when {@link ListenPolicy#filters} says so. Audio thread only.
 */
final class AudioFilters {
    private AcousticEchoCanceler aec;
    private NoiseSuppressor ns;
    private boolean on;

    AudioFilters(int audioSession) {
        try { if (AcousticEchoCanceler.isAvailable()) { aec = AcousticEchoCanceler.create(audioSession); if (aec != null) aec.setEnabled(false); } } catch (Throwable ex) { ErrorLog.ignored("AudioFilters.create", ex); }
        try { if (NoiseSuppressor.isAvailable()) { ns = NoiseSuppressor.create(audioSession); if (ns != null) ns.setEnabled(false); } } catch (Throwable ex) { ErrorLog.ignored("AudioFilters.create", ex); }
    }

    void set(boolean want) {
        if (want == on) return;
        on = want;
        if (aec != null) try { aec.setEnabled(want); } catch (Throwable ex) { ErrorLog.ignored("AudioFilters.set", ex); }
        if (ns != null) try { ns.setEnabled(want); } catch (Throwable ex) { ErrorLog.ignored("AudioFilters.set", ex); }
    }

    void release() {
        if (aec != null) try { aec.release(); } catch (Throwable ex) { ErrorLog.ignored("AudioFilters.release", ex); }
        if (ns != null) try { ns.release(); } catch (Throwable ex) { ErrorLog.ignored("AudioFilters.release", ex); }
        aec = null; ns = null;
    }
}
