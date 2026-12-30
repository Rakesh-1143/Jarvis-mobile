package com.growthos.jarvis;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

/**
 * The KALKI wave: blades with straight sides and slanted ends, like the stem of the logo's K, in the shape of the spoken words
 * "Hey Jarvis". Silver and still while Jarvis rests; red and moving with the voice while he is alive. As a meter, equal
 * blades: silver for what is done, steel for what is left.
 */
final class WaveView extends View {
    /** How high each blade stands. The one in the middle of the dip is the moment Jarvis wakes, between "Hey" and "Jarvis". */
    private static final float[] SHAPE = {.05f, .09f, .2f, .38f, .62f, .8f, .7f, .46f, .27f, .14f, .07f, .05f, .24f, .54f, .86f, 1f, .93f, .78f, .66f, .5f, .33f,
            .2f, .3f, .46f, .6f, .5f, .36f, .27f, .37f, .3f, .22f, .14f, .09f, .06f, .04f};
    private static final int WAKE = 12;
    /** tan 21.5°, the slant of the K's stem. */
    private static final float SLANT = .394f;
    private static final int FRAME_MS = 33;

    private final Paint cold = new Paint(Paint.ANTI_ALIAS_FLAG), hot = new Paint(Paint.ANTI_ALIAS_FLAG), left = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path coldBlades = new Path(), hotBlades = new Path(), leftBlades = new Path();
    private int all, done = -1;
    private boolean alive;
    private volatile float level = .75f;
    private float shown = .4f;

    WaveView(Context c) {
        super(c);
        left.setColor(Look.LINE_STRONG);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); // the words beside it say the same
    }

    /** Equal blades, the first ones silver. */
    static WaveView meter(Context c, int all, int done) {
        WaveView w = new WaveView(c);
        w.progress(all, done);
        return w;
    }

    void progress(int all, int done) { this.all = all; this.done = done; invalidate(); }

    /** Red and moving, or silver and still. */
    void alive(boolean on) {
        if (alive == on) return;
        alive = on;
        shown = .4f;
        invalidate();
    }

    /** How loud it is now, 0 to 1. Any thread. */
    void level(float to) { level = Math.max(0f, Math.min(1f, to)); }

    /** How loud a moment of sound is for the wave, 0 to 1. Plain Java. */
    static float loudness(short[] sound, int from, int to) {
        double sum = 0;
        for (int i = from; i < to; i++) sum += (double) sound[i] * sound[i];
        return to <= from ? 0 : ofDb(20 * Math.log10(Math.sqrt(sum / (to - from)) / 32768.0 + 1e-6));
    }

    /** A quiet room is 0, a voice close to the phone 1. */
    static float ofDb(double db) { return (float) Math.max(0, Math.min(1, (db + 58) / 40)); }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        cold.setShader(new LinearGradient(0, 0, 0, h, 0xffffffff, 0xff83838f, Shader.TileMode.CLAMP));
        hot.setShader(new LinearGradient(0, 0, 0, h, new int[]{0xffff7a45, 0xffff2a22, 0xffa80d14}, new float[]{0, .45f, 1}, Shader.TileMode.CLAMP));
    }

    @Override protected void onDraw(Canvas canvas) {
        coldBlades.rewind();
        hotBlades.rewind();
        leftBlades.rewind();
        int n = done >= 0 ? all : SHAPE.length;
        if (n == 0) return;
        float step = Math.min(getWidth() / (float) n, getHeight() * (done >= 0 ? .8f : .3f)), blade = step * .56f;
        float x = done >= 0 ? 0 : (getWidth() - step * n + step - blade) / 2f; // a wave stands in the middle, a meter begins at the left
        shown += (level - shown) * .3f;
        double t = SystemClock.uptimeMillis() / 1000.0;
        for (int i = 0; i < n; i++, x += step) {
            float high = done >= 0 ? 1f : !alive ? .12f + .88f * SHAPE[i] : .1f + .9f * SHAPE[i] * (.25f + .75f * shown * (float) (.72 + .28 * Math.sin(t * 9 - i * .7)));
            Path into = done >= 0 ? (i < done ? coldBlades : leftBlades) : alive ? hotBlades : i == WAKE ? hotBlades : coldBlades;
            blade(into, x, blade, high);
        }
        canvas.drawPath(leftBlades, left);
        canvas.drawPath(coldBlades, cold);
        canvas.drawPath(hotBlades, hot);
        if (alive && ValueAnimator.areAnimatorsEnabled()) postInvalidateDelayed(FRAME_MS);
    }

    private void blade(Path p, float x, float wide, float high) {
        float rise = wide * SLANT, tall = Math.max(rise, (getHeight() - rise) * high), top = (getHeight() - tall - rise) / 2f;
        p.moveTo(x, top + rise);
        p.lineTo(x + wide, top);
        p.lineTo(x + wide, top + tall);
        p.lineTo(x, top + tall + rise);
        p.close();
    }
}
