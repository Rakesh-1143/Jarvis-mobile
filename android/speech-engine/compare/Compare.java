import com.growthos.jarvis.WakeWordEngine;
import com.k2fsa.sherpa.onnx.*;
import java.io.PrintStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Runs all of Jarvis's offline speech (wake word, fast listening, voice ID, "my voice") on whichever libraries are on
 * java.library.path. OUT lines are the exact results, TIME lines the fastest of several rounds; compare.sh runs this
 * with the official ONNX Runtime and with the small one and compares them. Usage: Compare models-folder wakeword-folder
 */
public final class Compare {
    private static final int ROUNDS = 12;
    private static final PrintStream out = System.out;

    static final class Sound implements kotlin.jvm.functions.Function1<float[], Integer> {
        @Override public Integer invoke(float[] f) { return 1; }
    }

    interface Job { String run() throws Exception; }

    private static void job(String name, Job j) throws Exception {
        long best = Long.MAX_VALUE;
        for (int k = 0; k < ROUNDS; k++) {
            long t = System.nanoTime();
            String r = j.run();
            best = Math.min(best, System.nanoTime() - t);
            if (k == 0) out.println("OUT " + name + " " + r);
        }
        out.printf("TIME %s %.1f%n", name, best / 1e6);
    }

    private static float[] wav(Path p) throws Exception {
        byte[] b = Files.readAllBytes(p);
        ShortBuffer s = ByteBuffer.wrap(b, 44, b.length - 44).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
        float[] f = new float[s.remaining()];
        for (int i = 0; i < f.length; i++) f[i] = s.get(i) / 32768f;
        return f;
    }

    private static String hash(float[] f) { return f.length + ":" + Integer.toHexString(Arrays.hashCode(f)); }

    public static void main(String[] a) throws Exception {
        Path m = Path.of(a[0]), w = Path.of(a[1]);
        List<float[]> clips = new ArrayList<>();
        for (String n : new String[]{"0.wav", "1.wav"}) clips.add(wav(m.resolve("z/test_wavs/" + n)));

        Path wake;
        try (var files = Files.list(w)) { wake = files.filter(p -> p.getFileName().toString().startsWith("hey_jarvis")).findFirst().orElseThrow(); }
        WakeWordEngine e = new WakeWordEngine(Files.readAllBytes(w.resolve("melspectrogram.onnx")),
                Files.readAllBytes(w.resolve("embedding_model.onnx")), Files.readAllBytes(wake));
        out.println("INFO wake word backend " + e.backend);
        job("wake-word", () -> {
            e.reset();
            Random r = new Random(3);
            double max = 0, sum = 0;
            for (int i = 0; i < 200; i++) {
                short[] p = new short[WakeWordEngine.CHUNK];
                for (int j = 0; j < p.length; j++) p[j] = (short) (6000 * Math.sin(j * (0.05 + 0.0007 * (i % 97))) + r.nextInt(3000));
                float s = e.process(p);
                max = Math.max(max, s);
                sum += s;
            }
            return String.format("max %.4f sum %.4f", max, sum); // XNNPACK and the plain kernels round the last digits differently
        });

        for (String method : new String[]{"greedy_search", "modified_beam_search"}) {
            OnlineTransducerModelConfig t = new OnlineTransducerModelConfig();
            t.setEncoder(m + "/z/encoder-epoch-99-avg-1.int8.onnx");
            t.setDecoder(m + "/z/decoder-epoch-99-avg-1.int8.onnx");
            t.setJoiner(m + "/z/joiner-epoch-99-avg-1.int8.onnx");
            OnlineModelConfig mc = new OnlineModelConfig();
            mc.setTransducer(t); mc.setTokens(m + "/z/tokens.txt"); mc.setNumThreads(2); mc.setProvider("cpu"); mc.setDebug(false);
            FeatureConfig fc = new FeatureConfig();
            fc.setSampleRate(16000); fc.setFeatureDim(80);
            OnlineRecognizerConfig c = new OnlineRecognizerConfig();
            c.setFeatConfig(fc); c.setModelConfig(mc); c.setDecodingMethod(method); c.setMaxActivePaths(4); c.setEnableEndpoint(true);
            OnlineRecognizer r = new OnlineRecognizer(null, c);
            job("listening-" + method, () -> {
                StringBuilder all = new StringBuilder();
                for (float[] f : clips) {
                    OnlineStream s = r.createStream("");
                    s.acceptWaveform(new float[8000], 16000);
                    for (int i = 0; i + 1280 <= f.length; i += 1280) {
                        s.acceptWaveform(Arrays.copyOfRange(f, i, i + 1280), 16000);
                        while (r.isReady(s)) r.decode(s);
                    }
                    s.inputFinished();
                    while (r.isReady(s)) r.decode(s);
                    OnlineRecognizerResult q = r.getResult(s);
                    all.append(q.getText()).append(' ').append(hash(q.getTimestamps())).append(" / ");
                    s.release();
                }
                return all.toString();
            });
            r.release();
        }

        SpeakerEmbeddingExtractor x = new SpeakerEmbeddingExtractor(null, new SpeakerEmbeddingExtractorConfig(m + "/cam.onnx", 1, false, "cpu"));
        job("voice-id", () -> {
            StringBuilder all = new StringBuilder();
            for (float[] f : clips) {
                OnlineStream s = x.createStream();
                s.acceptWaveform(f, 16000);
                s.inputFinished();
                all.append(hash(x.compute(s))).append(' ');
                s.release();
            }
            return all.toString();
        });

        OfflineTtsVitsModelConfig v = new OfflineTtsVitsModelConfig();
        v.setModel(m + "/p/en_US-amy-low.onnx"); v.setTokens(m + "/p/tokens.txt"); v.setDataDir(m + "/p/espeak-ng-data");
        v.setNoiseScale(0f); v.setNoiseScaleW(0f); // no random variation, so two runs can be compared
        OfflineTtsModelConfig tm = new OfflineTtsModelConfig();
        tm.setVits(v); tm.setNumThreads(2); tm.setProvider("cpu"); tm.setDebug(false);
        OfflineTtsConfig tc = new OfflineTtsConfig();
        tc.setModel(tm); tc.setMaxNumSentences(1);
        OfflineTts tts = new OfflineTts(null, tc);
        job("my-voice", () -> hash(tts.generateWithCallback("Good morning Boss. Your alarm is set for 6:30, and it is 24 degrees outside.", 0, 1.0f, new Sound()).getSamples()));
    }
}
