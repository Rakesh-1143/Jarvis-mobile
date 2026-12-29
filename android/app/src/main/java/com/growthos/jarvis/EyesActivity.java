package com.growthos.jarvis;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Size;
import android.view.Gravity;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.util.Collections;

/**
 * What Jarvis sees ({@link Eyes}): the camera's picture, and below it the talk about it while it is spoken. The camera and
 * the talk begun here end when this screen goes. Pictures stay in memory and are never saved.
 */
public final class EyesActivity extends Activity implements VoiceBus.Listener, TextureView.SurfaceTextureListener {
    /** Jarvis's pictures: small enough for a slow connection, large enough to read a label. */
    static final int LONG_SIDE = 960, QUALITY = 65;
    private static final long EVERY_MS = 700;
    /** Between two listens Jarvis waits for his name for a moment; longer than this, the talk has paused. */
    private static final long PAUSE_MS = 1500;

    private static EyesActivity front;

    /** "Close your eyes." Main thread. */
    static void close() { if (front != null) front.finish(); }

    /** "Open your eyes" while its screen is in front: a camera that was busy is tried again. Main thread. */
    static void again() {
        if (front == null || !front.paused || !front.allowed(Eyes.PERMISSION) || Eyes.problem(front) != null) return;
        VoiceBus.addListener(front);
        front.say(Look.TEXT, "Looking…");
        front.see();
    }

    /** "Turn on the torch" while the camera is open, which has the light then. False when it isn't open, or has no light on this side. */
    static boolean light(boolean on) {
        if (Looper.myLooper() != Looper.getMainLooper() || front == null || front.session == null || !front.light.isEnabled()) return false;
        front.lit = on;
        front.stream();
        return true;
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private TextureView view;
    private TextView state, words, answer;
    private WaveView wave;
    private ScrollView scroll;
    private Button flip, light;
    private HandlerThread thread;
    private Handler camera;
    private CameraDevice device;
    private CameraCaptureSession session;
    private CaptureRequest.Builder request;
    private boolean back = true, lit, opening, paused, asleep;
    /** The size of the pictures, upright. */
    private Size size = new Size(3, 4);
    private Bitmap frame;
    private volatile boolean packing;
    /** Live mode was started here, so it ends here. */
    private boolean mine;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        LinearLayout all = Look.column(this);
        all.setBackgroundColor(android.graphics.Color.BLACK);
        view = new TextureView(this);
        view.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View v, android.graphics.Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Look.dp(v.getContext(), 24)); }
        });
        view.setClipToOutline(true);
        view.setSurfaceTextureListener(this);
        view.setContentDescription("What Jarvis sees");
        FrameLayout box = new FrameLayout(this);
        box.addView(view, new FrameLayout.LayoutParams(1, 1, Gravity.CENTER));
        // The whole picture, as large as fits above the words: what is seen here is what Jarvis sees.
        box.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> { if (r - l != or - ol || b - t != ob - ot) main.post(this::fit); });
        box.setOnClickListener(v -> tapped());
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(-1, 0, 5);
        at.setMargins(dp(12), dp(8), dp(12), 0);
        all.addView(box, at);
        LinearLayout now = new LinearLayout(this);
        now.setGravity(Gravity.CENTER_VERTICAL);
        now.setPadding(dp(20), dp(16), dp(20), dp(4));
        now.setOnClickListener(v -> tapped());
        wave = new WaveView(this);
        LinearLayout.LayoutParams beside = new LinearLayout.LayoutParams(dp(72), dp(26));
        beside.rightMargin = dp(14);
        now.addView(wave, beside);
        state = Look.strong(this, "", 15, Look.TEXT);
        now.addView(state, new LinearLayout.LayoutParams(0, -2, 1));
        all.addView(now);
        LinearLayout talk = Look.column(this);
        talk.setPadding(dp(20), dp(6), dp(20), dp(8));
        words = Look.text(this, "Point the camera at something and ask: \"What is this?\", \"Read this for me\", \"How do I use it?\"", 15, Look.MUTED);
        answer = Look.text(this, "", 20, Look.TEXT);
        talk.addView(words);
        talk.addView(answer, Look.wide(dp(6)));
        scroll = new ScrollView(this);
        scroll.addView(talk);
        scroll.setVerticalFadingEdgeEnabled(true); // a long answer goes on below
        all.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 3));
        LinearLayout row = Look.card(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        flip = tool(row, "Turn camera", R.drawable.ic_turn, v -> { back = !back; lit = false; open(); });
        light = tool(row, "Light", R.drawable.ic_light, v -> { lit = !lit; stream(); });
        tool(row, "Close", R.drawable.ic_close, v -> finish());
        LinearLayout.LayoutParams below = Look.wide(0);
        below.setMargins(dp(12), dp(8), dp(12), dp(12));
        all.addView(row, below);
        Look.clearOfBars(all);
        setContentView(all);
    }

    // ---- On and off ----

    @Override protected void onStart() {
        super.onStart();
        front = this;
        if (allowed(Eyes.PERMISSION) && allowed(Manifest.permission.RECORD_AUDIO)) begin();
        else requestPermissions(new String[]{Eyes.PERMISSION, Manifest.permission.RECORD_AUDIO}, 1);
    }

    private boolean allowed(String permission) { return checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED; }

    @Override public void onRequestPermissionsResult(int code, String[] asked, int[] answers) {
        if (answers.length == 0) return; // it is asked again
        if (!allowed(Eyes.PERMISSION)) paused("I need the camera to see. Tap to allow it (or allow it in the phone's settings for KALKI).");
        else if (!allowed(Manifest.permission.RECORD_AUDIO)) paused("I need the microphone to hear you. Tap to allow it.");
        else begin();
    }

    private void tapped() {
        if (paused && Eyes.needsKey(this)) KeyPaste.askGemini(this, this::begin); else if (paused) begin();
    }

    /** The camera and the talk begin, or go on. */
    private void begin() {
        if (!allowed(Eyes.PERMISSION) || !allowed(Manifest.permission.RECORD_AUDIO)) { requestPermissions(new String[]{Eyes.PERMISSION, Manifest.permission.RECORD_AUDIO}, 1); return; }
        String no = Eyes.needsKey(this) ? "To see, I need a Gemini key. It is free. Tap to add it." : Eyes.problem(this);
        if (no != null) { paused(Eyes.needsKey(this) ? no : no + " Tap to try again."); return; }
        say(Look.MUTED, "Connecting…");
        VoiceBus.addListener(this);
        see();
        talk();
    }

    private void see() {
        paused = asleep = packing = false;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        Eyes.opened(true);
        if (thread == null) { thread = new HandlerThread("jarvis-eyes"); thread.start(); camera = new Handler(thread.getLooper()); }
        open();
        main.removeCallbacks(look);
        main.postDelayed(look, EVERY_MS);
    }

    /** Real-time talk, or one question after another where that can't be had: both are live mode. */
    private void talk() {
        if (!LiveMode.isOn()) { mine = true; LiveMode.set(true); }
        WakeWordService s = WakeWordService.running();
        if (s != null && s.mode == WakeWordService.Mode.RESPONDING) {
            s.session.start(SystemClock.elapsedRealtime());
            if (s.speakingId == null) WakeWordService.interruptNow(); // else once Jarvis has said his sentence
        } else if (!WakeWordService.start(this, WakeWordService.ACTION_LISTEN_NOW)) paused("Jarvis can't use the microphone now. Tap to try again.");
    }

    @Override protected void onStop() {
        if (front == this) front = null;
        main.removeCallbacksAndMessages(null);
        VoiceBus.removeListener(this);
        Eyes.opened(false);
        shut();
        if (thread != null) { thread.quitSafely(); thread = null; }
        if (mine && LiveMode.isOn()) { LiveMode.set(false); WakeWordService.interruptNow(); }
        mine = false;
        super.onStop();
    }

    /** The camera is off, and the phone may go to sleep, until the owner taps. */
    private void paused(String why) {
        paused = true;
        main.removeCallbacks(look);
        shut();
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        say(Look.AMBER, why);
    }

    /** A call, music out loud, a minute and a half without a word: Jarvis waits for his name, and "Hey Jarvis" opens the eyes again. */
    private final Runnable sleep = () -> { paused(WakeWordService.isEnabled(this) ? "Paused. Tap, or say \"Hey Jarvis\", to go on." : "Paused. Tap to go on."); asleep = true; };

    // ---- The camera ----

    /** Opens the camera of this side, or the only one there is. Again after a change of side, and once there is something to draw on. */
    private void open() {
        shut();
        if (!view.isAvailable() || camera == null || !Eyes.open()) return;
        CameraManager m = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
        try {
            String id = null, any = null;
            for (String i : m.getCameraIdList()) {
                Integer side = m.getCameraCharacteristics(i).get(CameraCharacteristics.LENS_FACING);
                if (any == null) any = i;
                if (id == null && side != null && side == (back ? CameraCharacteristics.LENS_FACING_BACK : CameraCharacteristics.LENS_FACING_FRONT)) id = i;
            }
            flip.setEnabled(m.getCameraIdList().length > 1);
            if (any == null) { paused("This phone has no camera I can use."); return; }
            CameraCharacteristics c = m.getCameraCharacteristics(id == null ? any : id);
            light.setEnabled(Boolean.TRUE.equals(c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE)));
            StreamConfigurationMap sizes = c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            Size wide = best(sizes == null ? null : sizes.getOutputSizes(SurfaceTexture.class));
            Integer turned = c.get(CameraCharacteristics.SENSOR_ORIENTATION);
            size = turned == null || turned % 180 != 0 ? new Size(wide.getHeight(), wide.getWidth()) : wide;
            view.getSurfaceTexture().setDefaultBufferSize(wide.getWidth(), wide.getHeight());
            fit();
            opening = true;
            m.openCamera(id == null ? any : id, new Opened(), main);
        } catch (CameraAccessException | SecurityException | IllegalArgumentException e) {
            opening = false;
            ErrorLog.ignored("EyesActivity.open", e);
            paused("The camera is busy with another app. Tap to try again.");
        }
    }

    /** The largest 4:3 picture up to 1440 wide, else the largest one of any shape. Plain Java but for Size. */
    static Size best(Size[] sizes) {
        Size best = new Size(640, 480);
        for (Size s : sizes == null ? new Size[0] : sizes) {
            if (s.getWidth() > 1440 || s.getWidth() < s.getHeight()) continue;
            boolean shape = s.getWidth() * 3 == s.getHeight() * 4, had = best.getWidth() * 3 == best.getHeight() * 4;
            if (shape && !had || shape == had && s.getWidth() > best.getWidth()) best = s;
        }
        return best;
    }

    private final class Opened extends CameraDevice.StateCallback {
        @Override public void onOpened(CameraDevice d) {
            opening = false;
            if (!Eyes.open() || !view.isAvailable()) { d.close(); return; }
            device = d;
            Surface to = new Surface(view.getSurfaceTexture());
            try {
                request = d.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
                request.addTarget(to);
                request.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
                d.createCaptureSession(Collections.singletonList(to), new CameraCaptureSession.StateCallback() {
                    @Override public void onConfigured(CameraCaptureSession c) { if (device == d) { session = c; stream(); } }
                    @Override public void onConfigureFailed(CameraCaptureSession c) { paused("The camera didn't start. Tap to try again."); }
                }, main);
            } catch (CameraAccessException | IllegalStateException | IllegalArgumentException e) { ErrorLog.ignored("EyesActivity.onOpened", e); }
        }

        @Override public void onDisconnected(CameraDevice d) { lost(d, "Another app took the camera. Tap to try again."); }

        @Override public void onError(CameraDevice d, int error) { lost(d, "The camera stopped. Tap to try again."); }

        private void lost(CameraDevice d, String why) {
            opening = false;
            d.close();
            if (device == d) { device = null; session = null; }
            paused(why);
        }
    }

    /** The running picture, with or without the light. */
    private void stream() {
        if (session == null || request == null) return;
        request.set(CaptureRequest.FLASH_MODE, lit ? CaptureRequest.FLASH_MODE_TORCH : CaptureRequest.FLASH_MODE_OFF);
        light.setText(lit ? "Light off" : "Light");
        try { session.setRepeatingRequest(request.build(), null, camera); }
        catch (CameraAccessException | IllegalStateException e) { ErrorLog.ignored("EyesActivity.stream", e); }
    }

    private void shut() {
        CameraDevice d = device;
        device = null;
        session = null;
        request = null;
        if (d != null) d.close();
    }

    /** The view gets the picture's own shape. */
    private void fit() {
        View box = (View) view.getParent();
        float by = Math.min(box.getWidth() / (float) size.getWidth(), box.getHeight() / (float) size.getHeight());
        if (by <= 0) return;
        view.setLayoutParams(new FrameLayout.LayoutParams(Math.round(size.getWidth() * by), Math.round(size.getHeight() * by), Gravity.CENTER));
    }

    /** Takes a picture for Jarvis again and again; packing it is done on the camera's thread. */
    private final Runnable look = new Runnable() {
        @Override public void run() {
            main.postDelayed(this, EVERY_MS);
            if (session == null || packing || !view.isAvailable()) return;
            float by = Math.min(1f, LONG_SIDE / (float) Math.max(size.getWidth(), size.getHeight()));
            int w = Math.round(size.getWidth() * by), h = Math.round(size.getHeight() * by);
            if (frame == null || frame.getWidth() != w || frame.getHeight() != h) frame = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            final Bitmap b = view.getBitmap(frame);
            final boolean mirrored = !back;
            packing = true;
            camera.post(() -> { try { Eyes.saw(jpeg(b, mirrored)); } finally { packing = false; } });
        }
    };

    /** The front camera shows the owner as in a mirror; words are readable only the right way round. */
    static byte[] jpeg(Bitmap b, boolean mirrored) {
        Bitmap right = b;
        if (mirrored) {
            Matrix m = new Matrix();
            m.setScale(-1, 1);
            right = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, false);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream(100_000);
        right.compress(Bitmap.CompressFormat.JPEG, QUALITY, out);
        if (right != b) right.recycle();
        return out.toByteArray();
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture t, int w, int h) { if (!opening) open(); }

    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture t, int w, int h) { /* the picture keeps its own size */ }

    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture t) { shut(); return true; }

    @Override public void onSurfaceTextureUpdated(SurfaceTexture t) { /* every picture: nothing to do */ }

    // ---- The talk ----

    @Override public void onPartial(String text) {
        String own = CaptionWords.shown(text);
        if (own == null || own.isEmpty()) return;
        words.setText(own);
        answer.setText("");
    }

    @Override public void onHeard(String text) { onPartial(text); }

    @Override public void onLate(String text) { String own = CaptionWords.shown(text); if (own != null && !own.isEmpty()) words.setText(own); }

    @Override public void onSaying(String sentence, int saidTo) {
        if (sentence.contentEquals(answer.getText())) return;
        if (!paused) say(Look.TEXT, "Speaking…");
        answer.setText(sentence);
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
    }

    @Override public void onState(String now) {
        main.removeCallbacks(sleep);
        boolean waiting = "Waiting".equals(now);
        if (paused && (waiting || !asleep)) return;
        if (paused) { // his name was said: what comes with it is heard already
            if (!LiveMode.isOn()) { mine = true; LiveMode.set(true); }
            see();
        }
        if (waiting) main.postDelayed(sleep, PAUSE_MS);
        else say(Look.TEXT, "Ready".equals(now) || "Listening".equals(now) ? "I see. Just ask." : now + "…");
    }

    /** TEXT = Jarvis is there: the blades move. Else it is being connected, or it waits for a tap. */
    private void say(int color, String text) {
        state.setTextColor(color);
        state.setText(text);
        wave.alive(color == Look.TEXT);
    }

    // ---- Views ----

    private int dp(int v) { return Look.dp(this, v); }

    private Button tool(LinearLayout row, String label, int icon, View.OnClickListener tap) {
        Button b = Look.tool(Look.button(this, label, tap), icon);
        b.setBackgroundResource(R.drawable.button_plain);
        row.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
        return b;
    }
}
