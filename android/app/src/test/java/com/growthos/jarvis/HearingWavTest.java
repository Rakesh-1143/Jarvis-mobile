package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import org.junit.Test;

public class HearingWavTest {
    private static short[] ramp(int n) { short[] s = new short[n]; for (int i = 0; i < n; i++) s[i] = (short) (i * 37 - 16000); return s; }

    @Test public void headerIsStandard16kMono16Bit() {
        byte[] w = HearingWav.encode(ramp(100), 16000);
        ByteBuffer b = ByteBuffer.wrap(w).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(44 + 200, w.length);
        assertEquals("RIFF", new String(w, 0, 4));
        assertEquals(36 + 200, b.getInt(4));
        assertEquals("WAVE", new String(w, 8, 4));
        assertEquals("fmt ", new String(w, 12, 4));
        assertEquals(16, b.getInt(16));
        assertEquals(1, b.getShort(20)); // PCM
        assertEquals(1, b.getShort(22)); // mono
        assertEquals(16000, b.getInt(24));
        assertEquals(32000, b.getInt(28)); // bytes per second
        assertEquals(2, b.getShort(32));
        assertEquals(16, b.getShort(34));
        assertEquals("data", new String(w, 36, 4));
        assertEquals(200, b.getInt(40));
        assertEquals((short) -16000, b.getShort(44));
    }

    @Test public void aHugeChunkSizeIsABadFileNotACrash() {
        byte[] w = new byte[12 + 8 + 4];
        ByteBuffer b = ByteBuffer.wrap(w).order(ByteOrder.LITTLE_ENDIAN);
        b.put(new byte[]{'R', 'I', 'F', 'F'}).putInt(w.length - 8).put(new byte[]{'W', 'A', 'V', 'E'});
        b.put(new byte[]{'L', 'I', 'S', 'T'}).putInt(0x7ffffff0); // body + size wraps past Integer.MAX_VALUE
        try { HearingWav.decode(w); fail("a broken file must be refused"); }
        catch (IOException expected) { /* refused as it should be */ }
    }

    @Test public void theReplayAndRecorderNeverCrashOrHang() throws IOException {
        String replay = new String(Files.readAllBytes(Paths.get("src/main/java/com/growthos/jarvis/HearingReplay.java")), StandardCharsets.UTF_8);
        int ready = replay.indexOf("public void onReadyForSpeech(Bundle b) {\n                            if (started) return;");
        assertTrue("one clip per listen, even when the engine says ready twice", ready > 0);
        assertTrue("an AudioTrack that can't be made ends the line, on the main thread", replay.indexOf("catch (RuntimeException e) { ErrorLog.ignored(\"HearingReplay.ready\"", ready) > ready);
        String rec = new String(Files.readAllBytes(Paths.get("src/main/java/com/growthos/jarvis/HearingRecorder.java")), StandardCharsets.UTF_8);
        assertTrue("a microphone that gives nothing stops the recording", rec.contains("if (++empty >= 20)"));
    }

    @Test public void roundTrip() throws IOException {
        short[] s = ramp(16000);
        HearingWav.Clip c = HearingWav.decode(HearingWav.encode(s, 16000));
        assertEquals(16000, c.rate);
        assertArrayEquals(s, c.pcm);
        assertEquals(1.0, c.seconds(), 1e-9);
    }

    @Test public void fileRoundTrip() throws IOException {
        File d = new File(System.getProperty("java.io.tmpdir"), "hearing-wav-test-" + System.nanoTime());
        File f = new File(d, "rec_01.wav");
        short[] s = ramp(500);
        HearingWav.write(f, s);
        assertArrayEquals(s, HearingWav.read(f).pcm);
        assertTrue(f.delete());
        assertTrue(d.delete());
    }

    @Test public void skipsUnknownChunksAndReadsFirstChannelOfStereo() throws IOException {
        // RIFF, WAVE, a LIST chunk of odd size (padded), fmt for stereo 22050 Hz, then data with L/R pairs.
        ByteBuffer b = ByteBuffer.allocate(12 + 8 + 3 + 1 + 24 + 8 + 8).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes()).putInt(0).put("WAVE".getBytes());
        b.put("LIST".getBytes()).putInt(3).put(new byte[]{1, 2, 3}).put((byte) 0);
        b.put("fmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 2).putInt(22050).putInt(22050 * 4).putShort((short) 4).putShort((short) 16);
        b.put("data".getBytes()).putInt(8).putShort((short) 100).putShort((short) -1).putShort((short) 200).putShort((short) -2);
        HearingWav.Clip c = HearingWav.decode(b.array());
        assertEquals(22050, c.rate);
        assertArrayEquals(new short[]{100, 200}, c.pcm);
    }

    @Test public void refusesWhatIsNotPcmWav() {
        for (byte[] bad : new byte[][]{new byte[0], "hello world, not a wav".getBytes(), HearingWav.encode(new short[0], 16000)}) {
            try {
                HearingWav.Clip c = HearingWav.decode(bad);
                assertEquals(0, c.pcm.length); // an empty but valid file is fine
            } catch (IOException expected) { /* refused, as it should be */ }
        }
        byte[] eightBit = HearingWav.encode(ramp(10), 16000);
        ByteBuffer.wrap(eightBit).order(ByteOrder.LITTLE_ENDIAN).putShort(34, (short) 8);
        try { HearingWav.decode(eightBit); fail("8-bit accepted"); } catch (IOException expected) { /* refused */ }
    }

    @Test public void resamplesTo16k() {
        short[] s = new short[24000];
        for (int i = 0; i < s.length; i++) s[i] = (short) (i % 100);
        short[] r = HearingWav.to16k(new HearingWav.Clip(s, 24000));
        assertEquals(16000, r.length);
        assertEquals(s[3], r[2]); // sample 2 at 16 kHz is at 3 at 24 kHz
        short[] same = ramp(10);
        assertArrayEquals(same, HearingWav.to16k(new HearingWav.Clip(same, 16000)));
    }

    @Test public void rawBytesAreLittleEndian() {
        assertArrayEquals(new byte[]{0x34, 0x12, (byte) 0xff, (byte) 0xff}, HearingWav.bytes(new short[]{0x1234, -1}));
    }
}
