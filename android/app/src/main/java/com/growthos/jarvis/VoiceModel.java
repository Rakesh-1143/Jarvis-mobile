package com.growthos.jarvis;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.LongBuffer;
import java.nio.file.Files;
import java.util.Map;
import java.util.Random;
import java.util.function.BooleanSupplier;

/**
 * The engine behind Jarvis's ready voices and the owner's own one: Supertonic 3 (Supertone; code MIT, model OpenRAIL-M), run by
 * the ONNX Runtime the app has anyway. No internet, nothing leaves the phone. Four small models take turns: how long the
 * sentence lasts, what its letters sound like in this voice, the sound itself out of noise in a few rounds, and the wave.
 * It reads letters as they are written, so it needs no dictionary. Two threads may use it at once (an old answer that ends).
 */
final class VoiceModel implements AutoCloseable {
    /** Sound comes out as floats at this rate. */
    static final int RATE = 44_100;
    /** One step of the engine's inner sound is this many samples; it has 144 numbers. */
    private static final int STEP = 3072, INNER = 144;
    /** Rounds from noise to speech. Fewer are quicker and a little rougher. */
    static final int ROUNDS = 5, FEWEST = 3;
    /** On a slow phone fewer rounds, so that a sentence is ready before the one before it ends. pace = seconds of work for a second of speech. */
    static int rounds(float pace) { return pace > 0.95f ? FEWEST : pace > 0.75f ? ROUNDS - 1 : ROUNDS; }

    /** The engine's own pace is a little slow. */
    private static final float PACE = 1.05f;
    /** "Done, Boss." comes out too fast to be understood well: pieces this short are said slower. */
    private static final int SHORT = 15;
    private static final float SLOWER = 0.88f;

    static final String TIME = "duration_predictor.int8.onnx", TEXT = "text_encoder.int8.onnx", FLOW = "vector_estimator.int8.onnx", WAVE = "vocoder.int8.onnx",
            LETTERS = "unicode_indexer.bin", VOICES = "voice.bin";

    private final OrtEnvironment env = OrtEnvironment.getEnvironment();
    private final OrtSession time, text, flow, wave;
    private final int[] letters;
    private final byte[] voices;

    VoiceModel(File dir, int threads) throws OrtException, IOException {
        ByteBuffer b = ByteBuffer.wrap(Files.readAllBytes(new File(dir, LETTERS).toPath())).order(ByteOrder.LITTLE_ENDIAN);
        letters = new int[b.remaining() / 4];
        b.asIntBuffer().get(letters);
        voices = Files.readAllBytes(new File(dir, VOICES).toPath());
        OrtSession[] made = new OrtSession[4];
        try (OrtSession.SessionOptions o = new OrtSession.SessionOptions()) {
            o.setIntraOpNumThreads(threads);
            o.setInterOpNumThreads(1);
            o.setCPUArenaAllocator(false); // these two keep about 75 MB less in memory while talking, for 4% more time
            o.setMemoryPatternOptimization(false);
            String[] files = {TIME, TEXT, FLOW, WAVE};
            for (int i = 0; i < files.length; i++) made[i] = env.createSession(new File(dir, files[i]).getAbsolutePath(), o);
        } catch (OrtException | RuntimeException | Error e) {
            for (OrtSession s : made) if (s != null) s.close();
            throw e;
        }
        time = made[0]; text = made[1]; flow = made[2]; wave = made[3];
    }

    VoiceStyle ready(int row) { return VoiceStyle.ready(voices, row); }

    /** False when a word in it is written in a script the engine can't read. */
    boolean reads(String piece) { return !VoiceWords.strange(piece, letters); }

    /**
     * The sound of one piece of text ({@link VoiceWords#pieces}), or null when stopped meanwhile or when it has no letter the
     * engine knows. speed 1 = normal. The same words in the same voice always sound the same.
     */
    float[] say(String piece, String language, VoiceStyle voice, float speed, int rounds, BooleanSupplier stopped) throws OrtException {
        long[] ids = VoiceWords.letters(VoiceWords.marked(piece, language), letters);
        if (ids == null) return null;
        long[] one = {1, 1, ids.length};
        try (OnnxTensor words = OnnxTensor.createTensor(env, LongBuffer.wrap(ids), new long[]{1, ids.length});
             OnnxTensor all = tensor(ones(ids.length), one);
             OnnxTensor pace = tensor(voice.pace, 1, VoiceStyle.PACE_ROWS, VoiceStyle.PACE_WIDE);
             OnnxTensor tone = tensor(voice.tone, 1, VoiceStyle.ROWS, VoiceStyle.WIDE)) {
            float seconds;
            try (OrtSession.Result r = time.run(Map.of("text_ids", words, "style_dp", pace, "text_mask", all))) { seconds = numbers(r).get(0) / (PACE * speed * (piece.length() < SHORT ? SLOWER : 1)); }
            int length = Math.round(seconds * RATE), steps = (length + STEP - 1) / STEP;
            if (steps < 1 || stopped.getAsBoolean()) return null;
            float[] sound = new float[INNER * steps];
            Random noise = new Random(piece.hashCode());
            for (int i = 0; i < sound.length; i++) sound[i] = (float) noise.nextGaussian();
            try (OrtSession.Result said = text.run(Map.of("text_ids", words, "style_ttl", tone, "text_mask", all));
                 OnnxTensor every = tensor(ones(steps), 1, 1, steps); OnnxTensor of = tensor(new float[]{rounds}, 1)) {
                for (int k = 0; k < rounds; k++) {
                    if (stopped.getAsBoolean()) return null;
                    try (OnnxTensor now = tensor(sound, 1, INNER, steps); OnnxTensor round = tensor(new float[]{k}, 1);
                         OrtSession.Result r = flow.run(Map.of("noisy_latent", now, "text_emb", (OnnxTensor) said.get(0), "style_ttl", tone, "latent_mask", every, "text_mask", all, "current_step", round, "total_step", of))) {
                        sound = new float[sound.length]; // the engine may still look at the old one
                        numbers(r).get(sound);
                    }
                }
            }
            if (stopped.getAsBoolean()) return null;
            try (OnnxTensor done = tensor(sound, 1, INNER, steps); OrtSession.Result r = wave.run(Map.of("latent", done))) {
                FloatBuffer b = numbers(r);
                float[] out = new float[Math.min(length, b.remaining())];
                b.get(out);
                return out;
            }
        }
    }

    private OnnxTensor tensor(float[] of, long... shape) throws OrtException { return OnnxTensor.createTensor(env, FloatBuffer.wrap(of), shape); }

    private static FloatBuffer numbers(OrtSession.Result r) { return ((OnnxTensor) r.get(0)).getFloatBuffer(); }

    private static float[] ones(int n) { float[] a = new float[n]; java.util.Arrays.fill(a, 1f); return a; }

    @Override public void close() {
        for (OrtSession s : new OrtSession[]{time, text, flow, wave}) try { s.close(); } catch (Exception ex) { ErrorLog.ignored("VoiceModel.close", ex); }
    }
}
