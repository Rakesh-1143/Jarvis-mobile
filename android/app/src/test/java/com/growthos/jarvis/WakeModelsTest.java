package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import org.junit.Test;

/** The small wake word models in the app must be the full ones in android/wakeword-models, but for the last digits of their numbers. */
public class WakeModelsTest {
    private static final Path SMALL = Paths.get("src/main/assets/wakeword"), FULL = Paths.get("../wakeword-models");

    @Test public void theAppPutsTheFullModelsTogetherAgain() throws Exception {
        for (String name : new String[]{"melspectrogram", "embedding_model", "hey_jarvis_in_v2"}) {
            byte[] packed = Files.readAllBytes(SMALL.resolve(name + ".bin")), full = Files.readAllBytes(FULL.resolve(name + ".onnx"));
            byte[] made = WakeModels.unpack(packed);
            assertEquals(name + ": run android/wakeword-models/pack.py", full.length, made.length);
            assertTrue(name + " is not small", packed.length < full.length * 0.52);
            ByteBuffer in = ByteBuffer.wrap(packed), a = ByteBuffer.wrap(full).order(ByteOrder.LITTLE_ENDIAN), b = ByteBuffer.wrap(made).order(ByteOrder.LITTLE_ENDIAN);
            in.getInt();
            int at = 0, tables = 0;
            while (true) { // the same walk as WakeModels.unpack
                int plain = in.getInt();
                for (int i = 0; i < plain; i++, at++) assertEquals(name + " byte " + at, full[at], made[at]);
                in.position(in.position() + plain);
                if (!in.hasRemaining()) break;
                boolean steps = in.get() == 1;
                int n = in.getInt();
                float off = steps ? in.getFloat() * 0.51f : 1e-7f;
                for (int i = 0; i < n; i++, at += 4) assertEquals(name + " number at " + at, a.getFloat(at), b.getFloat(at), off);
                if (steps) in.position(in.position() + 2 * n);
                tables++;
            }
            assertEquals(name, full.length, at);
            assertTrue(name + " has no tables", tables >= 2);
        }
    }

    @Test public void onlySmallModelsGoIntoTheApp() throws Exception {
        try (java.util.stream.Stream<Path> files = Files.list(SMALL)) {
            assertEquals("a full model would make the app 2 MB bigger", 0, files.filter(f -> f.toString().endsWith(".onnx")).count());
        }
    }
}
