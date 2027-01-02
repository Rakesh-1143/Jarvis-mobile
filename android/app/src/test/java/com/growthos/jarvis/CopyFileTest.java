package com.growthos.jarvis;

import static org.junit.Assert.*;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.TreeSet;
import java.util.function.BooleanSupplier;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** A voice file: the owner's voice as a computer taught it. Here with small networks that are only numbers by chance. */
public class CopyFileTest {
    private static final int SIZE = 30_000;
    private final Random any = new Random(5);
    private File home, say, takes;
    private String engine;
    private byte[] network, sound;

    @Before public void theEngineIsThere() throws IOException {
        home = Files.createTempDirectory("jarvis").toFile();
        say = new File(home, "public.onnx");
        takes = new File(home, "own_voice.bin");
        Files.write(say.toPath(), network = bytes(SIZE));
        engine = FastEars.sha256(say);
        sound = bytes(70_000);
    }

    @After public void clean() { VoicePack.deleteTree(home); }

    private byte[] bytes(int n) { byte[] b = new byte[n]; any.nextBytes(b); for (int i = 0; i < n; i++) if (b[i] == -128) b[i] = 127; return b; }

    /** One change: where its table is, its size, and the two narrow tables (rank rows each). */
    private final class Change {
        final int at, rows, wide, rank;
        final float[] stepA, stepB;
        final short[][] a, b;

        Change(int at, int rows, int wide, int rank, float size) {
            this.at = at; this.rows = rows; this.wide = wide; this.rank = rank;
            stepA = new float[rank]; stepB = new float[rank]; a = new short[rank][rows]; b = new short[rank][wide];
            for (int r = 0; r < rank; r++) {
                stepA[r] = size * (0.5f + any.nextFloat()) / 32767; stepB[r] = (0.5f + any.nextFloat()) / 32767;
                for (int i = 0; i < rows; i++) a[r][i] = (short) (any.nextInt(65_535) - 32_767);
                for (int i = 0; i < wide; i++) b[r][i] = (short) (any.nextInt(65_535) - 32_767);
            }
        }

        void write(DataOutputStream o) throws IOException {
            for (int v : new int[]{at, rows, wide, rank}) o.writeInt(v);
            for (int k = 0; k < 2; k++) for (int r = 0; r < rank; r++) { o.writeFloat(k == 0 ? stepA[r] : stepB[r]); for (short x : k == 0 ? a[r] : b[r]) o.writeShort(x); }
        }

        void on(byte[] net) {
            for (int i = 0; i < rows; i++) for (int j = 0; j < wide; j++) {
                float d = 0;
                for (int r = 0; r < rank; r++) d += stepA[r] * a[r][i] * (stepB[r] * b[r][j]);
                int p = at + i * wide + j;
                net[p] = (byte) Math.max(-127, Math.min(127, (int) Math.floor(net[p] + d + 0.5f)));
            }
        }
    }

    private static byte[] sha(byte[] b) throws Exception { return MessageDigest.getInstance("SHA-256").digest(b); }

    private byte[] kept() throws IOException {
        float[] rows = new float[3 * CopyWords.WIDE];
        for (int i = 0; i < rows.length; i++) rows[i] = any.nextFloat() - 0.5f;
        File f = new File(home, "t");
        CopyVoice.write(f, Collections.singletonList(new CopyVoice.Take(rows, 0.05f, 0.9f)));
        byte[] b = Files.readAllBytes(f.toPath());
        assertTrue(f.delete());
        return b;
    }

    private byte[] file(String engine, byte[] wanted, Change... changes) throws Exception {
        ByteArrayOutputStream all = new ByteArrayOutputStream(), tables = new ByteArrayOutputStream();
        DataOutputStream o = new DataOutputStream(all), t = new DataOutputStream(tables);
        t.writeInt(changes.length);
        for (Change c : changes) c.write(t);
        o.writeInt(CopyFile.MARK);
        o.writeUTF(engine);
        StringBuilder want = new StringBuilder();
        for (byte b : sha(wanted)) want.append(String.format("%02x", b));
        o.writeUTF(want.toString());
        o.writeFloat(0.12f);
        byte[] voice = kept();
        o.writeInt(voice.length);
        o.write(voice);
        o.writeInt(sound.length);
        o.write(sound);
        o.writeInt(tables.size());
        o.write(tables.toByteArray());
        o.write(sha(all.toByteArray()));
        return all.toByteArray();
    }

    private String open(byte[] file) throws Exception { return open(file, (networks, voice) -> { }, () -> false); }

    private String open(byte[] file, CopyFile.Trial trial, BooleanSupplier stopped) throws Exception {
        return CopyFile.open(new ByteArrayInputStream(file), home, say, engine, takes, trial, (done, of) -> assertTrue(done <= of), stopped);
    }

    /** The voice that was there before is still the one that is there, and nothing else lies around. */
    private void unchanged(String why, String... besides) throws IOException {
        CopyFile.Networks n = CopyFile.networks(home, engine);
        assertNotNull(why, n);
        assertArrayEquals(why, sound, Files.readAllBytes(new File(n.dir, CopyModel.SOUND).toPath()));
        assertEquals(why, 1, CopyVoice.read(takes).size());
        List<String> all = new ArrayList<>(Arrays.asList("own_voice", "own_voice.bin", "public.onnx"));
        Collections.addAll(all, besides);
        assertEquals(why, new TreeSet<>(all), new TreeSet<>(Arrays.asList(home.list())));
    }

    @Test public void theVoiceIsUnpacked() throws Exception {
        assertNull(CopyFile.networks(home, engine));
        Change a = new Change(100, 40, 64, 3, 20), b = new Change(5000, 128, 16, 2, 400); // the second one pushes some numbers over the edge
        byte[] then = network.clone();
        a.on(then);
        b.on(then);
        assertFalse(Arrays.equals(then, network));
        assertNull(open(file(engine, then, a, b)));
        CopyFile.Networks n = CopyFile.networks(home, engine);
        assertNotNull(n);
        assertEquals(0.12f, n.alive, 0);
        assertArrayEquals(then, Files.readAllBytes(new File(n.dir, CopyModel.SAY).toPath()));
        assertArrayEquals("the public network stays as it is", network, Files.readAllBytes(say.toPath()));
        CopyVoice.Take t = CopyVoice.read(takes).get(0);
        assertEquals(0.05f, t.level, 0);
        unchanged("just opened");
        assertNull("another engine needs another file", CopyFile.networks(home, "00"));
        CopyFile.remove(home);
        assertNull(CopyFile.networks(home, engine));
    }

    @Test public void aFileThatIsNotRightChangesNothing() throws Exception {
        Change c = new Change(0, 30, 30, 1, 10);
        byte[] then = network.clone();
        c.on(then);
        byte[] good = file(engine, then, c);
        assertNull(open(good));
        byte[] first = sound;

        sound = bytes(50_000);
        good = file(engine, then, c);
        String damaged = "The voice file is damaged. Please get it once more.", part = "The voice file is not complete. Please get it once more.";
        for (int at : new int[]{200, 20_000, good.length - 500, good.length - 3}) {
            byte[] bad = good.clone();
            bad[at] ^= 4;
            sound = first;
            assertEquals("byte " + at, damaged, open(bad));
            unchanged("byte " + at);
        }
        for (int n : new int[]{2, 150, 20_000, good.length - 1}) { assertEquals("only " + n, part, open(Arrays.copyOf(good, n))); unchanged("only " + n); }
        assertEquals("This isn't a voice file for Jarvis.", open(bytes(4000)));
        unchanged("something else");
        assertEquals("This voice file is for another version of the voice engine.", open(file("abc", then, c)));
        unchanged("another engine");
        assertEquals("The voice file doesn't fit the voice engine on this phone.", open(file(engine, network, c)));
        unchanged("not what was wanted");
    }

    @Test public void aTableOutsideOfTheNetworkIsRefused() throws Exception {
        for (Change c : new Change[]{new Change(SIZE - 10, 4, 4, 1, 1), new Change(0, 4, 4, 65, 1), new Change(-1, 4, 4, 1, 1)}) {
            try { open(file(engine, network, c)); fail("it was taken"); } catch (IOException e) { assertEquals("a table that doesn't fit", e.getMessage()); }
            assertNull(CopyFile.networks(home, engine));
            assertFalse(new File(home, "own_voice.new").exists());
        }
    }

    @Test public void theVoiceSpeaksBeforeItIsKept() throws Exception {
        Change c = new Change(0, 30, 30, 1, 10);
        byte[] then = network.clone();
        c.on(then);
        assertNull(open(file(engine, then, c)));
        byte[] first = sound, next = sound = bytes(50_000), other = file(engine, then, c);
        sound = first;
        CopyFile.Trial works = (networks, voice) -> {
            assertArrayEquals(next, Files.readAllBytes(new File(networks.dir, CopyModel.SOUND).toPath()));
            assertArrayEquals(then, Files.readAllBytes(new File(networks.dir, CopyModel.SAY).toPath()));
            assertEquals(0.12f, networks.alive, 0);
            assertEquals(0.05f, voice.level, 0);
            unchanged("while it speaks", "own_voice.new");
        };
        try { open(other, (networks, voice) -> { throw new IllegalStateException("no room"); }, () -> false); fail("it was taken"); } catch (IllegalStateException e) { assertEquals("no room", e.getMessage()); }
        unchanged("it can't speak here");
        boolean[] stopped = {false};
        assertEquals("", open(other, (networks, voice) -> stopped[0] = true, () -> stopped[0]));
        unchanged("stopped while it spoke");
        assertNull(open(other, works, () -> false));
        sound = next;
        unchanged("the new one");
    }

    @Test public void itCanBeStopped() throws Exception {
        int[] asked = {0};
        assertEquals("", open(file(engine, network, new Change(0, 30, 30, 1, 10)), (networks, voice) -> fail("it speaks"), () -> ++asked[0] > 2));
        assertNull(CopyFile.networks(home, engine));
        assertFalse(takes.exists());
    }
}
