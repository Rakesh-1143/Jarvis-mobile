package com.growthos.jarvis;

import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import java.util.function.BooleanSupplier;

/** Records a few seconds of the owner's voice for the two screens that learn it ("Hey Jarvis" training and voice ID). */
final class VoiceSample {
    private static final int RATE = 16000;

    private VoiceSample() { }

    interface Loud { void now(float level); }

    /**
     * Records {@code ms} of sound with the same microphone setting the always-on listener uses, so what is learned here
     * matches what it hears later. {@code prompt} (or null) runs once the microphone has been on for
     * {@code promptAfterMs}. Stops early once {@code cancelled}. {@code loud} gets how loud each tenth of a second was (0 to 1),
     * for the wave on the screen. Not on the main thread.
     */
    static short[] record(int ms, int promptAfterMs, Runnable prompt, BooleanSupplier cancelled, Loud loud) {
        short[] out = new short[RATE * ms / 1000];
        int min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        AudioRecord rec = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(min, 8192));
        if (rec.getState() != AudioRecord.STATE_INITIALIZED) { rec.release(); throw new IllegalStateException("microphone busy"); }
        try {
            rec.startRecording();
            int got = 0, promptAt = RATE * promptAfterMs / 1000;
            boolean prompted = prompt == null;
            while (got < out.length && !cancelled.getAsBoolean()) {
                int n = rec.read(out, got, Math.min(1600, out.length - got), AudioRecord.READ_BLOCKING);
                if (n < 0) throw new IllegalStateException("microphone error " + n);
                got += n;
                loud.now(WaveView.loudness(out, got - n, got));
                if (!prompted && got >= promptAt) { prompted = true; prompt.run(); }
            }
        } finally { try { rec.stop(); } catch (Exception ex) { ErrorLog.ignored("VoiceSample.record", ex); } rec.release(); }
        return out;
    }
}
