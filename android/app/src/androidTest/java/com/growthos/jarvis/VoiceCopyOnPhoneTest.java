package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.os.Debug;
import android.os.SystemClock;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * The owner's voice is copied on a (virtual) phone, with the files the owner gets. One of the ready voices stands in for the
 * owner: it reads a few sentences, and from that sound alone the phone makes the copy. Then the copy speaks English and Telugu.
 */
@RunWith(AndroidJUnit4.class)
public class VoiceCopyOnPhoneTest {
    private final Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();

    private static void report(String key, long value) {
        Bundle b = new Bundle();
        b.putString("jarvis-perf", key + "=" + value);
        InstrumentationRegistry.getInstrumentation().sendStatus(0, b);
    }

    @After public void quiet() { JarvisVoice.stop(); WakeWordService.prefs(ctx).edit().remove(JarvisVoice.KEY).remove(CopyVoice.KEY_LANGUAGE).remove(CopyVoice.KEY_TAKE).apply(); }

    private static void got(String what, Consumer<Consumer<String>> download) throws InterruptedException {
        CountDownLatch done = new CountDownLatch(1);
        String[] err = {null};
        download.accept(e -> { err[0] = e; done.countDown(); });
        Assume.assumeTrue("the download of " + what + " took too long", done.await(8, TimeUnit.MINUTES));
        if (err[0] != null && (err[0].contains("HTTP 4") || err[0].contains("check"))) throw new AssertionError("the files of " + what + " are not there, or not the right ones: " + err[0]);
        Assume.assumeTrue("the download of " + what + " failed: " + err[0], err[0] == null);
    }

    /** A sentence in a ready voice, at the rate of a recording. */
    private float[] said(String voice, String words) throws Exception {
        VoiceModel m = JarvisVoice.model(ctx);
        assertNotNull(m);
        return CopySound.resampled(m.say(words, "en", JarvisVoice.style(m, voice), 1f, VoiceModel.ROUNDS, () -> false), VoiceModel.RATE, CopyModel.RATE);
    }

    private float[] print(float[] sound) {
        short[] pcm = CopySound.pcm(CopySound.resampled(sound, CopyModel.RATE, FastEars.SAMPLE_RATE));
        float[] p = OwnerVoice.voiceprint(ctx, pcm, pcm.length);
        assertNotNull(p);
        return p;
    }

    /** What an answer came to: "all", "cut" or "rest: " and the words. */
    private String spoken(String words) throws InterruptedException {
        CountDownLatch done = new CountDownLatch(1);
        String[] how = {null};
        JarvisVoice.speak(ctx, words, 1f, new JarvisVoice.Said() {
            @Override public void all() { how[0] = "all"; done.countDown(); }
            @Override public void rest(String left) { how[0] = "rest: " + left; done.countDown(); }
            @Override public void cut() { how[0] = "cut"; done.countDown(); }
        });
        assertTrue("the answer never ended", done.await(120, TimeUnit.SECONDS));
        return how[0];
    }

    @Test public void aVoiceIsCopiedFromFiveSentences() throws Exception {
        if (!VoicePack.READY.installed(ctx)) got("the ready voices", then -> JarvisVoice.download(ctx, then));
        if (!JarvisVoice.copyReady(ctx)) got("the copying engine", then -> JarvisVoice.copyDownload(ctx, then));
        assertTrue(JarvisVoice.copyReady(ctx));
        List<float[]> read = new ArrayList<>();
        for (String s : new String[]{"Hello, from today Jarvis is going to speak in my voice.", "I got up early, had a cup of tea, and went out for a short walk.", "It may rain tomorrow evening, so please don't forget the umbrella.",
                "Oh wow, that is really good! Can you say it one more time?", "Check where the bus is now, then call my mother and tell her."}) { read.add(said("daniel", s)); read.add(new float[CopyModel.RATE / 4]); }
        String words = "The train leaves at nine fifteen, and the doctor is free in the evening.";
        List<float[]> others = new ArrayList<>();
        for (VoiceList.Voice v : VoiceList.ALL) others.add(print(said(v.id, words)));

        int[] steps = {0};
        long t = SystemClock.elapsedRealtime();
        String err = CopyVoice.learn(ctx, CopySound.join(read), (done, of) -> { assertTrue(done <= of); steps[0]++; }, () -> false);
        assertNull("the voice was not copied: " + err, err);
        report("copy_learn_ms", SystemClock.elapsedRealtime() - t);
        assertTrue(steps[0] > 2);
        assertTrue(JarvisVoice.mineThere(ctx));
        List<CopyVoice.Take> takes = CopyVoice.read(ctx);
        for (int i = 1; i < takes.size(); i++) assertTrue("the most alike comes first", takes.get(i - 1).like >= takes.get(i).like);
        report("copy_work_per_second_ms", Math.round(1000 * WakeWordService.prefs(ctx).getFloat(CopyVoice.KEY_PACE, 0)));

        // It sounds like the voice it was copied from, and not like one of the nine others.
        JarvisVoice.release();
        OwnerVoice.release();
        Thread.sleep(500);
        long before = Debug.getPss();
        t = SystemClock.elapsedRealtime();
        JarvisVoice.Copy v = JarvisVoice.copy(ctx);
        assertNotNull("the copied voice didn't load", v);
        report("copy_load_ms", SystemClock.elapsedRealtime() - t);
        List<float[]> out = new ArrayList<>();
        String ready = v.spell.ready(words, "en");
        CopyModel.Said s = v.model.say(ready, CopySpell.longest(ready), CopyVoice.chance(ready), out::add, () -> false);
        assertTrue("it found no end", s.whole);
        report("copy_memory_kb", Debug.getPss() - before);
        float[] copy = print(CopySound.join(out));
        float best = -1, own = 0;
        String who = "";
        for (int i = 0; i < others.size(); i++) {
            float like = SpeakerCheck.cosine(copy, others.get(i));
            if (VoiceList.ALL.get(i).id.equals("daniel")) own = like;
            if (like > best) { best = like; who = VoiceList.ALL.get(i).id; }
        }
        report("copy_likeness_percent", Math.round(100 * own));
        assertEquals("the copy sounds most like another voice", "daniel", who);

        // It speaks Telugu by itself (the ready voices leave that to the phone), and every copy can be chosen.
        JarvisVoice.pick(ctx, JarvisVoice.MINE);
        assertEquals(JarvisVoice.MINE, JarvisVoice.picked(ctx));
        assertTrue(JarvisVoice.speaks(ctx, "te"));
        t = SystemClock.elapsedRealtime();
        assertEquals("all", spoken("నమస్తే Boss, ఈ రోజు సాయంత్రం 5:30 కి వర్షం పడేలా ఉంది. Take an umbrella."));
        report("copy_answer_ms", SystemClock.elapsedRealtime() - t);
        for (int i = 0; i < takes.size(); i++) { CopyVoice.take(ctx, i); assertEquals("copy " + i, "all", spoken("Okay Boss.")); assertEquals(i, JarvisVoice.copy(ctx).take); }

        assertTrue(JarvisVoice.loaded());
        JarvisVoice.releaseIfIdle();
        assertFalse("still loaded although nobody talks", JarvisVoice.loaded());
        report("copy_memory_kept_kb", Debug.getPss() - before);

        aVoiceFileTakesItsPlace();
        JarvisVoice.removeMine(ctx);
        assertEquals("the phone's voice again", JarvisVoice.PHONE, JarvisVoice.picked(ctx));
        assertFalse(CopyVoice.there(ctx));
        assertNull(CopyVoice.networks(ctx));
        assertFalse(VoicePack.COPY.installed(ctx));
    }

    private String opened(File file) throws IOException {
        try (InputStream in = new FileInputStream(file)) { return CopyVoice.open(ctx, in, (done, of) -> assertTrue(done <= of), () -> false); }
    }

    /** A voice file speaks instead of the phone's own copy; one that is damaged changes nothing. */
    private void aVoiceFileTakesItsPlace() throws Exception {
        assertFalse(JarvisVoice.copy(ctx).own);
        File f = voiceFile();
        long t = SystemClock.elapsedRealtime();
        String err = opened(f);
        assertNull("the voice file was not opened: " + err, err);
        report("copy_file_ms", SystemClock.elapsedRealtime() - t);
        assertTrue("its own networks speak", JarvisVoice.copy(ctx).own);
        assertEquals("all", spoken("Okay Boss, the torch is on."));

        try (RandomAccessFile r = new RandomAccessFile(f, "rw")) { r.seek(f.length() / 2); int b = r.read(); r.seek(f.length() / 2); r.write(b ^ 1); }
        assertEquals("The voice file is damaged. Please get it once more.", opened(f));
        assertTrue(f.delete());
        assertTrue("the voice from before is still there", JarvisVoice.copy(ctx).own);
        assertEquals("all", spoken("Okay Boss."));
    }

    /**
     * A voice file like the ones voice-copy/own.py makes, but from what this phone has: the copy it made, the network for the sound as it
     * is, and in the network that speaks a few numbers of one of the large tables that are higher by one.
     */
    private File voiceFile() throws Exception {
        File dir = VoicePack.COPY.dir(ctx), file = new File(ctx.getCacheDir(), "a voice"), then = new File(ctx.getCacheDir(), "then");
        int at = 40_000_000, rows = 16, wide = 64;
        try (OutputStream out = new FileOutputStream(then)) { all(new File(dir, CopyModel.SAY), out); }
        try (RandomAccessFile f = new RandomAccessFile(then, "rw")) {
            byte[] q = new byte[rows * wide];
            f.seek(at);
            f.readFully(q);
            for (int i = 0; i < q.length; i++) q[i] = (byte) Math.min(127, q[i] + 1);
            f.seek(at);
            f.write(q);
        }
        MessageDigest sum = MessageDigest.getInstance("SHA-256");
        try (DataOutputStream out = new DataOutputStream(new DigestOutputStream(new FileOutputStream(file), sum))) {
            out.writeInt(CopyFile.MARK);
            out.writeUTF(VoicePack.COPY.sha(CopyModel.SAY));
            out.writeUTF(FastEars.sha256(then));
            out.writeFloat(0.2f);
            for (File f : new File[]{new File(ctx.getFilesDir(), "own_voice.bin"), new File(dir, CopyModel.SOUND)}) { out.writeInt((int) f.length()); all(f, out); }
            out.writeInt(4 + 16 + 4 + 2 * rows + 4 + 2 * wide);
            for (int v : new int[]{1, at, rows, wide, 1}) out.writeInt(v);
            for (int n : new int[]{rows, wide}) { out.writeFloat(1); for (int i = 0; i < n; i++) out.writeShort(1); }
            out.flush();
            out.write(sum.digest());
        }
        assertTrue(then.delete());
        return file;
    }

    private static void all(File f, OutputStream out) throws IOException {
        byte[] b = new byte[1 << 16];
        try (InputStream in = new FileInputStream(f)) { for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n); }
    }

    // ---- A recording from the phone ----

    @Test public void aRecordingIsRead() throws Exception {
        Uri sample = Uri.parse("android.resource://" + ctx.getPackageName() + "/" + R.raw.voice_james);
        float[] s = SoundFile.read(ctx, sample, 60);
        android.media.MediaPlayer p = android.media.MediaPlayer.create(ctx, sample);
        assertEquals(p.getDuration() / 1000f, s.length / (float) CopyModel.RATE, 0.15f);
        p.release();
        assertTrue("there is speech in it", CopySound.level(s) > 0.01f);
        assertTrue("not more than was asked for", SoundFile.read(ctx, sample, 1).length < 1.3 * CopyModel.RATE);

        // A plain sound file with two channels: what comes back is what was written.
        int rate = 48_000;
        ByteBuffer b = ByteBuffer.allocate(44 + 4 * rate).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes()).putInt(36 + 4 * rate).put("WAVEfmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 2).putInt(rate).putInt(4 * rate).putShort((short) 4).putShort((short) 16).put("data".getBytes()).putInt(4 * rate);
        for (int i = 0; i < rate; i++) { short x = (short) (8000 * Math.sin(2 * Math.PI * 440 * i / rate)); b.putShort(x).putShort(x); }
        File f = new File(ctx.getCacheDir(), "tone.wav");
        try (FileOutputStream o = new FileOutputStream(f)) { o.write(b.array()); }
        float[] tone = SoundFile.read(ctx, Uri.fromFile(f), 60);
        assertEquals(CopyModel.RATE, tone.length, CopyModel.RATE / 50f);
        for (int i = 2000; i < 20_000; i += 7) assertEquals(8000 / 32768.0 * Math.sin(2 * Math.PI * 440 * i / CopyModel.RATE), tone[i], 0.01);

        try (FileOutputStream o = new FileOutputStream(f)) { o.write("this is no sound".getBytes()); }
        try { SoundFile.read(ctx, Uri.fromFile(f), 60); throw new AssertionError("words were read as sound"); } catch (IOException e) { assertNotNull(e.getMessage()); }
        assertTrue(f.delete());
    }
}
