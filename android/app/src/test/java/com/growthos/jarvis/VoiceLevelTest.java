package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Random;
import org.junit.Test;

/** Finding where a voice starts and stops from loudness alone, on the same synthetic clips the wake word is tested with. */
public class VoiceLevelTest {
    private static final int CHUNK = WakeWordEngine.CHUNK;
    private static final String[] SPEECH = {"speech_amma", "speech_time", "speech_torch", "speech_youtube", "wake_hi_alarm", "wake_us_f_torch", "wake_rp_time"};

    static short[] clip(String name) throws IOException {
        Path p = Paths.get("src/androidTest/assets/hearing/" + name + ".wav");
        byte[] b = Files.readAllBytes(p);
        int at = 12;
        while (b[at] != 'd' || b[at + 1] != 'a' || b[at + 2] != 't' || b[at + 3] != 'a') at += 8 + ByteBuffer.wrap(b, at + 4, 4).order(ByteOrder.LITTLE_ENDIAN).getInt();
        short[] out = new short[(b.length - at - 8) / 2];
        ByteBuffer.wrap(b, at + 8, out.length * 2).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(out);
        return out;
    }

    private static double rms(short[] a, int from, int to) {
        double s = 0;
        for (int i = from; i < to; i++) s += (double) a[i] * a[i];
        return Math.sqrt(s / Math.max(1, to - from));
    }

    /** 4 s of the room, the clip's voice at -25 dBFS, 2 s of the room. */
    private static final class Scene {
        final short[] sound; final int from, to; // chunks of the voice
        Scene(String speech, String noise, double noiseDb) throws IOException {
            short[] v = clip(speech), n = noise == null ? null : clip(noise);
            int a = 0, b = v.length / CHUNK - 1;
            while (rms(v, a * CHUNK, (a + 1) * CHUNK) < 180) a++;
            while (rms(v, b * CHUNK, (b + 1) * CHUNK) < 180) b--;
            double gain = 32768 * Math.pow(10, -25 / 20.0) / rms(v, a * CHUNK, (b + 1) * CHUNK);
            from = 50;
            to = from + b - a;
            sound = new short[(to + 1 + 25) * CHUNK];
            double loud = 32768 * Math.pow(10, noiseDb / 20), scale = n == null ? 0 : loud / rms(n, 0, n.length);
            Random r = new Random(7);
            for (int i = 0; i < sound.length; i++) {
                double x = n == null ? r.nextGaussian() * loud : n[i % n.length] * scale;
                int k = i - from * CHUNK + a * CHUNK;
                if (i >= from * CHUNK && i < (to + 1) * CHUNK) x += v[k] * gain;
                sound[i] = (short) Math.max(-32768, Math.min(32767, Math.round(x)));
            }
        }
    }

    /** first chunk of talk after the voice began, last voice chunk against the true end, longest pause heard inside. */
    private static int[] hear(Scene s) {
        VoiceLevel l = new VoiceLevel();
        int first = -1, last = -1, gap = 0;
        for (int i = 0; i < s.sound.length / CHUNK; i++) {
            if (i == s.from - 6) l.begin();
            boolean voice = l.hear(java.util.Arrays.copyOfRange(s.sound, i * CHUNK, (i + 1) * CHUNK));
            if (i < s.from) assertFalse("the room alone is no voice", i > 10 && l.talking());
            if (i >= s.from && first < 0 && l.talking()) first = i - s.from;
            if (voice) last = i;
            if (first >= 0 && i <= s.to) gap = Math.max(gap, l.quietFor());
        }
        return new int[]{first, last - s.to, gap};
    }

    @Test public void theVoiceIsFoundWithinATenthOfASecondInAQuietRoom() throws IOException {
        for (String c : SPEECH) {
            int[] h = hear(new Scene(c, null, -62));
            assertTrue(c + " start " + h[0], h[0] >= 0 && h[0] <= 2);
            assertTrue(c + " end " + h[1], Math.abs(h[1]) <= 2);
            assertTrue(c + " pause inside " + h[2], h[2] < LiveHearing.ASK_SHORT);
        }
    }

    @Test public void aFanOrTrafficDoesNotHideTheEnd() throws IOException {
        for (String n : new String[]{"noise_fan", "noise_pink", "noise_brown"}) for (String c : SPEECH) {
            int[] h = hear(new Scene(c, n, -35));
            assertTrue(c + "+" + n + " start " + h[0], h[0] >= 0 && h[0] <= 3);
            assertTrue(c + "+" + n + " end " + h[1], Math.abs(h[1]) <= 3);
            assertTrue(c + "+" + n + " pause inside " + h[2], h[2] < LiveHearing.ASK);
        }
    }

    @Test public void peopleTalkingFarOffDoNotKeepTheCommandOpen() throws IOException {
        for (String c : SPEECH) {
            Scene s = new Scene(c, "noise_babble", -47);
            VoiceLevel l = new VoiceLevel();
            int last = -1;
            for (int i = 0; i < s.sound.length / CHUNK; i++) {
                if (i == s.from - 6) l.begin();
                if (l.hear(java.util.Arrays.copyOfRange(s.sound, i * CHUNK, (i + 1) * CHUNK))) last = i;
            }
            assertTrue(c + " end " + (last - s.to), last - s.to <= 2);
        }
    }

    private static short[] tone(double db, int seed) {
        short[] c = new short[CHUNK];
        Random r = new Random(seed);
        double a = 32768 * Math.pow(10, db / 20);
        for (int i = 0; i < CHUNK; i++) c[i] = (short) Math.max(-32768, Math.min(32767, r.nextGaussian() * a));
        return c;
    }

    @Test public void oneClickIsNoVoiceAndAFanSwitchedOnIsSoonTheRoom() {
        VoiceLevel l = new VoiceLevel();
        for (int i = 0; i < 60; i++) l.hear(tone(-62, i));
        l.hear(tone(-15, 99));
        assertFalse(l.talking());
        for (int i = 0; i < 100; i++) l.hear(tone(-40, i)); // 8 s of a fan
        assertFalse("a steady noise is the room", l.talking());
        assertEquals(-40, l.roomDb(), 6);
    }

    @Test public void jarvisOwnBeepDoesNotMakeItDeafToASoftVoice() {
        VoiceLevel l = new VoiceLevel();
        for (int i = 0; i < 60; i++) l.hear(tone(-62, i));
        l.begin();
        l.hear(tone(-12, 1));
        l.hear(tone(-12, 2)); // the beep, 25 dB louder than the owner
        for (int i = 0; i < 4; i++) l.hear(tone(-62, i));
        assertTrue(l.hear(tone(-37, 3)));
        assertTrue(l.hear(tone(-37, 4)));
        assertTrue(l.talking());
    }
}
