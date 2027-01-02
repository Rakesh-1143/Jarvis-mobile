package com.growthos.jarvis;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OnnxTensorLike;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import ai.onnxruntime.TensorInfo;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.LongBuffer;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * The engine behind the copy of the owner's own voice: Pocket TTS (Kyutai) as taught Telugu, Hindi and five more languages by
 * Thanush (both CC-BY-4.0), made small for the phone by voice-copy/build.py, run by the ONNX Runtime the app has anyway. It
 * listens to a few seconds of a voice once and then speaks like it; nobody has to train anything, and nothing leaves the phone.
 * <p>
 * It speaks step by step, 80 ms at a time: one network reads the voice, the words and what it said so far, and says the next 32
 * numbers; another turns those into sound. So the first words can be heard while the rest is still being made. One at a time.
 */
final class CopyModel implements AutoCloseable {
    /** Sound goes in and out as floats at this rate; a step is this many samples. */
    static final int RATE = 24_000, STEP = 1920;
    static final String SAY = "copy_say.onnx", SOUND = "copy_sound.onnx", VOICE = "copy_voice.onnx", WORDS = "copy_words.bin", ENGLISH = "copy_english.txt";

    private static final int LAYERS = 6, HEADS = 16, WIDE = 64, ROW = HEADS * WIDE;
    /** The sound network looks back at most this many of its own steps, 16 for each of ours. */
    private static final int KEEP = 250, FINE = 16;
    /** The most the engine can keep in mind (voice, words and speech): about 30 seconds of speech. It gets room for what a sentence needs, in parts of ROOM. */
    private static final int MOST = 512, ROOM = 64;
    /** Steps that become sound at once: few at first, so that the first word is heard soon. */
    private static final int FIRST = 4, NEXT = 6;
    /** How much its voice varies from sentence to sentence, when nothing else is known about the voice. */
    private static final float ALIVE = 0.3f;
    private static final float EMPTY = -1e9f, HINT = -3.5f;
    /** Without a breath before it, the first sound of a sentence is cut off: "pass" for "boss". */
    private static final String BEFORE = ", ";

    private final OrtEnvironment env = OrtEnvironment.getEnvironment();
    private final File dir;
    /** What was made for the owner's voice alone ({@link CopyFile}); null = the public networks, which can copy any voice. */
    private final CopyFile.Networks own;
    private final float alive;
    private final int threads;
    private final OrtSession say, sound;
    private final CopyWords words;

    // What the model has in mind: "keys" [HEADS, WIDE, room] and "values" [HEADS, room, WIDE] of each layer. The networks read these very
    // buffers and give back only what is new, which is written into them; nothing else is copied from step to step.
    private final FloatBuffer[] mind = new FloatBuffer[2 * LAYERS];
    private final FloatBuffer mask = direct(MOST), x = direct(CopyWords.WIDE), pos = direct(1), noise = direct(CopyWords.SAID), z = direct(CopyWords.SAID), end = direct(1);
    private final FloatBuffer[] fresh = new FloatBuffer[2 * LAYERS];
    private int room, filled;
    /** The voice as the model keeps it in mind: known steps, one after the other, for each layer's keys and then values. */
    private float[][] voice;
    private int known;

    CopyModel(File dir, CopyFile.Networks own, int threads) throws OrtException, IOException {
        this.dir = dir;
        this.own = own;
        this.threads = threads;
        alive = (float) Math.sqrt(own == null ? ALIVE : own.alive);
        words = new CopyWords(new File(dir, WORDS));
        OrtSession a = open(SAY);
        try { sound = open(SOUND); } catch (OrtException | RuntimeException | Error e) { a.close(); throw e; }
        say = a;
        for (int i = 0; i < 2 * LAYERS; i++) { mind[i] = direct(ROW * MOST); fresh[i] = direct(ROW); }
    }

    private OrtSession open(String file) throws OrtException {
        try (OrtSession.SessionOptions o = new OrtSession.SessionOptions()) {
            o.setIntraOpNumThreads(threads);
            o.setInterOpNumThreads(1);
            o.setCPUArenaAllocator(false);
            o.setMemoryPatternOptimization(false);
            File f = own == null ? null : new File(own.dir, file);
            return env.createSession((f != null && f.isFile() ? f : new File(dir, file)).getAbsolutePath(), o);
        }
    }

    private static FloatBuffer direct(int n) { return ByteBuffer.allocateDirect(4 * n).order(ByteOrder.nativeOrder()).asFloatBuffer(); }

    private static FloatBuffer direct(float[] of) { FloatBuffer b = direct(of.length); b.put(of); b.rewind(); return b; }

    /** The first numbers of a buffer as they are (no copy). */
    private OnnxTensor tensor(FloatBuffer b, long... shape) throws OrtException {
        long n = 1;
        for (long s : shape) n *= s;
        FloatBuffer d = b.duplicate();
        d.position(0);
        d.limit((int) n);
        return OnnxTensor.createTensor(env, d, shape);
    }

    // ---- The voice ----

    /** What a recording sounds like to the model: a row of numbers for each 80 ms. sound = whole steps ({@link CopySound#example}). Kept as the owner's voice. */
    synchronized float[] learn(float[] recording, BooleanSupplier stopped) throws OrtException {
        int n = recording.length / STEP, piece = 12;
        float[] out = new float[n * CopyWords.WIDE];
        try (OrtSession s = open(VOICE); Memory m = new Memory(s)) {
            for (int a = 0; a < n; a += piece) {
                if (stopped.getAsBoolean()) return null;
                int t = Math.min(piece, n - a);
                FloatBuffer b = m.next("sound", direct(Arrays.copyOfRange(recording, a * STEP, (a + t) * STEP)), t * FINE, t * STEP);
                b.get(out, a * CopyWords.WIDE, t * CopyWords.WIDE);
            }
        }
        return out;
    }

    /** Takes on a voice; everything said from now on is in it. */
    synchronized void take(float[] rows) throws OrtException {
        float[] all = new float[CopyWords.WIDE + rows.length];
        System.arraycopy(words.before, 0, all, 0, CopyWords.WIDE);
        System.arraycopy(rows, 0, all, CopyWords.WIDE, rows.length);
        int n = all.length / CopyWords.WIDE;
        if (n > MOST / 2) throw new IllegalArgumentException("the example is too long");
        voice = null;
        known = 0;
        room(round(n));
        read(all);
        float[][] v = new float[2 * LAYERS][ROW * n];
        for (int i = 0; i < v.length; i++) for (int t = 0; t < n; t++) for (int h = 0; h < HEADS; h++) for (int w = 0; w < WIDE; w++) v[i][(t * HEADS + h) * WIDE + w] = mind[i].get(place(i, h, w, t));
        known = n;
        voice = v;
    }

    private static int round(int n) { return Math.min(MOST, (n + ROOM - 1) / ROOM * ROOM); }

    private int place(int i, int h, int w, int t) { return i < LAYERS ? (h * WIDE + w) * room + t : (h * room + t) * WIDE + w; }

    /** Makes room for so many steps and forgets all but the voice. */
    private void room(int n) {
        if (n != room) {
            room = n;
            for (int i = 0; i < 2 * LAYERS && voice != null; i++) for (int t = 0; t < known; t++) for (int h = 0; h < HEADS; h++) for (int w = 0; w < WIDE; w++) mind[i].put(place(i, h, w, t), voice[i][(t * HEADS + h) * WIDE + w]);
        }
        for (int t = 0; t < MOST; t++) mask.put(t, t < known ? 0 : EMPTY);
        filled = known;
    }

    /** More room in the middle of a sentence that is longer than thought; what was said stays in mind. */
    private void more() {
        float[][] v = voice;
        int k = known;
        float[][] all = new float[2 * LAYERS][ROW * filled];
        for (int i = 0; i < all.length; i++) for (int t = 0; t < filled; t++) for (int h = 0; h < HEADS; h++) for (int w = 0; w < WIDE; w++) all[i][(t * HEADS + h) * WIDE + w] = mind[i].get(place(i, h, w, t));
        voice = all;
        known = filled;
        room(Math.min(MOST, room + 2 * ROOM));
        voice = v;
        known = k;
    }

    /** Several rows at once: the voice, or the words of a sentence. */
    private void read(float[] rows) throws OrtException {
        int t = rows.length / CopyWords.WIDE;
        float[] at = new float[t];
        for (int i = 0; i < t; i++) at[i] = filled + i;
        Map<String, OnnxTensor> in = new HashMap<>();
        for (int i = 0; i < CopyWords.SAID; i++) noise.put(i, 0);
        try {
            in.put("x", tensor(direct(rows), 1, t, CopyWords.WIDE));
            in.put("pos", tensor(direct(at), t));
            in.put("mask", tensor(mask, room));
            in.put("noise", tensor(noise, 1, CopyWords.SAID));
            mind(in);
            try (OrtSession.Result r = say.run(in)) {
                for (int i = 0; i < 2 * LAYERS; i++) {
                    float[] n = new float[ROW * t];
                    ((OnnxTensor) r.get(2 + i)).getFloatBuffer().get(n);
                    for (int h = 0; h < HEADS; h++) for (int w = 0; w < WIDE; w++) for (int k = 0; k < t; k++) mind[i].put(place(i, h, w, filled + k), n[i < LAYERS ? (h * WIDE + w) * t + k : (h * t + k) * WIDE + w]);
                }
            }
        } finally { close(in); }
        for (int k = 0; k < t; k++) mask.put(filled + k, 0);
        filled += t;
    }

    private void mind(Map<String, OnnxTensor> in) throws OrtException {
        for (int i = 0; i < LAYERS; i++) { in.put("k" + i, tensor(mind[i], HEADS, WIDE, room)); in.put("v" + i, tensor(mind[LAYERS + i], HEADS, room, WIDE)); }
    }

    private static void close(Map<String, OnnxTensor> all) { for (OnnxTensor t : all.values()) t.close(); }

    // ---- Speaking ----

    /** How a sentence went: seconds of sound, and whether the model itself said that it is over (else it lost its way, or was stopped). */
    static final class Said {
        float seconds;
        boolean whole;
    }

    /**
     * Says one sentence, written for it by {@link CopySpell}. some gets the sound in pieces, as it is made. most = the most steps
     * it may take ({@link CopySpell#longest}). Null when there is nothing in it that the model knows.
     */
    synchronized Said say(String sentence, int most, Random chance, Consumer<float[]> some, BooleanSupplier stopped) throws OrtException {
        if (voice == null) throw new IllegalStateException("no voice yet");
        if (sentence.codePoints().noneMatch(Character::isLetterOrDigit)) return null;
        int[] ids = words.ids(BEFORE + sentence);
        if (known + ids.length + 32 > MOST) ids = Arrays.copyOf(ids, MOST - known - 32);
        room(round(known + ids.length + most / 2));
        read(words.rows(ids));
        Said said = new Said();
        Map<String, OnnxTensor> in = new HashMap<>(), out = new HashMap<>();
        float[] last = words.first.clone(), steps = new float[NEXT * CopyWords.SAID];
        int held = 0, now = FIRST, width = 0, hints = 0;
        try (Memory m = new Memory(sound)) {
            out.put("z", tensor(z, 1, CopyWords.SAID));
            out.put("end", tensor(end, 1, 1));
            for (int i = 0; i < LAYERS; i++) { out.put("nk" + i, tensor(fresh[i], HEADS, WIDE, 1)); out.put("nv" + i, tensor(fresh[LAYERS + i], HEADS, 1, WIDE)); }
            for (int i = 0; i < most && filled < MOST && !said.whole && !stopped.getAsBoolean(); i++) {
                if (filled == room) more();
                if (width != room) { // the same buffers in every step, unless there is more room now
                    close(in);
                    in.clear();
                    in.put("x", tensor(x, 1, 1, CopyWords.WIDE));
                    in.put("pos", tensor(pos, 1));
                    in.put("mask", tensor(mask, room));
                    in.put("noise", tensor(noise, 1, CopyWords.SAID));
                    mind(in);
                    width = room;
                }
                for (int r = 0, at = 0; r < CopyWords.WIDE; r++) {
                    float sum = 0;
                    for (int c = 0; c < CopyWords.SAID; c++) sum += words.back[at++] * last[c];
                    x.put(r, sum);
                }
                pos.put(0, filled);
                for (int c = 0; c < CopyWords.SAID; c++) noise.put(c, (float) chance.nextGaussian() * alive);
                say.run(in, out).close();
                for (int k = 0; k < 2 * LAYERS; k++) for (int h = 0; h < HEADS; h++) for (int w = 0; w < WIDE; w++) mind[k].put(place(k, h, w, filled), fresh[k].get(h * WIDE + w));
                mask.put(filled++, 0);
                for (int c = 0; c < CopyWords.SAID; c++) steps[held * CopyWords.SAID + c] = last[c] = z.get(c);
                held++;
                float over = end.get(0); // above 0: the sentence is over. A little below it only thinks of an end; but when it goes on thinking so, it is one
                hints = i >= 3 && over > HINT ? hints + 1 : 0;
                said.whole = i >= 3 && over > 0 || hints == 3;
                if (held == now || said.whole) { said.seconds += sound(m, steps, held, said.seconds == 0, some); held = 0; now = NEXT; }
            }
            if (held > 0 && !stopped.getAsBoolean()) said.seconds += sound(m, steps, held, said.seconds == 0, some);
        } finally { close(in); close(out); }
        return said;
    }

    private float sound(Memory m, float[] steps, int n, boolean first, Consumer<float[]> some) throws OrtException {
        FloatBuffer b = m.next("z", direct(Arrays.copyOf(steps, n * CopyWords.SAID)), n * FINE, 1, n, CopyWords.SAID);
        float[] s = new float[b.remaining()];
        b.get(s);
        for (int i = 0; first && i < 120; i++) s[i] *= i / 119f;
        some.accept(s);
        return s.length / (float) RATE;
    }

    /** What the sound network and the listening one keep in mind from piece to piece: each run's memory goes straight into the next. */
    private final class Memory implements AutoCloseable {
        private final OrtSession s;
        private final Map<String, OnnxTensor> first = new HashMap<>();
        private OrtSession.Result last;
        private long seen;

        Memory(OrtSession s) throws OrtException {
            this.s = s;
            for (Map.Entry<String, ai.onnxruntime.NodeInfo> e : s.getInputInfo().entrySet()) {
                String n = e.getKey();
                if (n.length() != 2) continue; // "k0", "v1", "s12": the memory; "pos", "seen" and the sound itself are not
                long[] shape = ((TensorInfo) e.getValue().getInfo()).getShape();
                put(n, shape);
            }
            for (int i = 10; s.getInputNames().contains("s" + i); i++) put("s" + i, ((TensorInfo) s.getInputInfo().get("s" + i).getInfo()).getShape());
        }

        private void put(String name, long[] shape) throws OrtException {
            int n = 1;
            for (long d : shape) n *= (int) d;
            first.put(name, tensor(direct(n), shape));
        }

        /** One more piece; what comes out first is the sound (or the rows). Good until the next one. */
        FloatBuffer next(String name, FloatBuffer piece, int fine, long... shape) throws OrtException {
            float[] at = new float[fine];
            for (int i = 0; i < fine; i++) at[i] = seen + i;
            Map<String, OnnxTensorLike> in = new HashMap<>();
            for (String n : first.keySet()) in.put(n, last == null ? first.get(n) : (OnnxTensor) last.get("n" + n).orElseThrow(IllegalStateException::new));
            OrtSession.Result r;
            try (OnnxTensor p = tensor(piece, shape); OnnxTensor where = tensor(direct(at), fine); OnnxTensor before = OnnxTensor.createTensor(env, LongBuffer.wrap(new long[]{Math.min(seen, KEEP)}), new long[0])) {
                in.put(name, p);
                in.put("pos", where);
                in.put("seen", before);
                r = s.run(in);
            }
            if (last != null) last.close();
            last = r;
            seen += fine;
            return ((OnnxTensor) r.get(0)).getFloatBuffer();
        }

        @Override public void close() {
            if (last != null) last.close();
            CopyModel.close(first);
        }
    }

    @Override public synchronized void close() {
        for (OrtSession s : new OrtSession[]{say, sound}) try { s.close(); } catch (OrtException ex) { ErrorLog.ignored("CopyModel.close", ex); }
    }
}
