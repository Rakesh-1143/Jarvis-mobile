package com.growthos.jarvis;

import android.content.Context;
import android.media.AudioFormat;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

/** Reads a recording the phone can play (mp3, m4a, ogg, amr, wav, or the sound of a video) as plain samples, with Android's own decoders. Nothing is sent. */
final class SoundFile {
    private SoundFile() { }

    private static final long WAIT_US = 10_000;

    /** The first seconds of it at 24 kHz, all channels in one. Not on the main thread. */
    static float[] read(Context c, Uri uri, int seconds) throws IOException {
        MediaExtractor x = new MediaExtractor();
        MediaCodec d = null;
        try {
            x.setDataSource(c, uri, null);
            MediaFormat f = null;
            for (int i = 0; i < x.getTrackCount() && f == null; i++) {
                MediaFormat t = x.getTrackFormat(i);
                String kind = t.getString(MediaFormat.KEY_MIME);
                if (kind != null && kind.startsWith("audio/")) { f = t; x.selectTrack(i); }
            }
            if (f == null) throw new IOException("there is no sound in this file");
            d = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME));
            d.configure(f, null, null, 0);
            d.start();
            return decoded(x, d, f, seconds);
        } catch (IllegalArgumentException | IllegalStateException e) { throw new IOException("this phone can't read this kind of file", e);
        } finally {
            if (d != null) d.release();
            x.release();
        }
    }

    private static float[] decoded(MediaExtractor x, MediaCodec d, MediaFormat f, int seconds) throws IOException {
        List<float[]> out = new ArrayList<>();
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        CopySound.Rate rate = null;
        long most = (long) seconds * CopyModel.RATE, got = 0;
        boolean fed = false;
        for (int idle = 0; got < most && idle < 500; ) {
            if (!fed) {
                int in = d.dequeueInputBuffer(WAIT_US);
                if (in >= 0) {
                    ByteBuffer b = d.getInputBuffer(in);
                    int n = b == null ? -1 : x.readSampleData(b, 0);
                    fed = n < 0;
                    d.queueInputBuffer(in, 0, Math.max(0, n), fed ? 0 : x.getSampleTime(), fed ? MediaCodec.BUFFER_FLAG_END_OF_STREAM : 0);
                    if (!fed) x.advance();
                }
            }
            int at = d.dequeueOutputBuffer(info, WAIT_US);
            if (at == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { f = d.getOutputFormat(); rate = null; continue; }
            if (at < 0) { idle++; continue; }
            idle = 0;
            ByteBuffer b = d.getOutputBuffer(at);
            if (b != null && info.size > 0) {
                b.position(info.offset);
                b.limit(info.offset + info.size);
                if (rate == null) rate = new CopySound.Rate(f.getInteger(MediaFormat.KEY_SAMPLE_RATE), CopyModel.RATE);
                float[] s = rate.more(samples(b.slice().order(ByteOrder.nativeOrder()), f), false);
                out.add(s);
                got += s.length;
            }
            d.releaseOutputBuffer(at, false);
            if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break;
        }
        if (rate != null) out.add(rate.more(new float[0], true));
        return CopySound.join(out);
    }

    private static float[] samples(ByteBuffer b, MediaFormat f) {
        int channels = Math.max(1, f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)), kind = f.containsKey(MediaFormat.KEY_PCM_ENCODING) ? f.getInteger(MediaFormat.KEY_PCM_ENCODING) : AudioFormat.ENCODING_PCM_16BIT;
        int size = kind == AudioFormat.ENCODING_PCM_FLOAT ? 4 : kind == AudioFormat.ENCODING_PCM_8BIT ? 1 : 2;
        float[] out = new float[b.remaining() / (size * channels)];
        for (int i = 0; i < out.length; i++) for (int k = 0; k < channels; k++) out[i] += (size == 4 ? b.getFloat() : size == 1 ? ((b.get() & 255) - 128) / 128f : b.getShort() / 32768f) / channels;
        return out;
    }
}
