package com.growthos.jarvis;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.ConnectivityManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;

/**
 * "Jarvis's voices": hear each voice and choose one, get them (one download), add the owner's own voice, and how the voices
 * are used. Every voice can be heard before the download: a short sample of each is in the app.
 */
public final class VoicesActivity extends Activity {
    private static final int FILE = 21;
    /** Makes a voice file from a short recording, in the browser. */
    static final String HOW = "https://colab.research.google.com/github/Rakesh-1143/Jarvis-mobile/blob/main/voice-training/jarvis_quick_voice.ipynb";

    private final Handler ui = new Handler(Looper.getMainLooper());
    private LinearLayout list;
    private SetupList rows;
    private WaveView wave, meter;
    private TextView percent;
    private MediaPlayer sample;
    private TextToSpeech phone;
    /** The voice that is heard now, or null; number tells an old sound's end from that of the one now. */
    private String heard;
    private int number;
    private boolean touched, late;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
        ScrollView scroll = new ScrollView(this);
        list = Look.column(this);
        list.setPadding(dp(16), dp(4), dp(16), dp(28));
        scroll.addView(list);
        rows = new SetupList(this, scroll, list, prefs());
        LinearLayout page = Look.page(this, "Jarvis's voices");
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(page);
    }

    @Override protected void onResume() { super.onResume(); touched = false; render(); }
    @Override protected void onPause() { hush(); super.onPause(); }
    @Override protected void onDestroy() { ui.removeCallbacksAndMessages(null); if (phone != null) phone.shutdown(); super.onDestroy(); }

    /** The list draws itself anew when a sound ends; not under a finger, which would lose its tap. */
    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        touched = e.getActionMasked() != MotionEvent.ACTION_UP && e.getActionMasked() != MotionEvent.ACTION_CANCEL;
        boolean used = super.dispatchTouchEvent(e);
        if (!touched && late) { late = false; ui.post(this::render); }
        return used;
    }

    private SharedPreferences prefs() { return WakeWordService.prefs(this); }

    /** What the owner chose, even if it has to be downloaded first. */
    private String chosen() {
        String now = JarvisVoice.picked(this), wish = prefs().getString(JarvisVoice.KEY, "");
        return now.equals(JarvisVoice.PHONE) && !VoicePack.installed(this) && (VoiceList.byId(wish) != null || wish.equals(JarvisVoice.MINE) && JarvisVoice.mineThere(this)) ? wish : now;
    }

    private void render() {
        if (isFinishing() || isDestroyed()) return;
        if (touched) { late = true; return; }
        boolean there = VoicePack.installed(this);
        String chosen = chosen();
        rows.begin("Jarvis's voices");
        top(there, chosen);

        rows.section("Your own voice");
        boolean mine = JarvisVoice.mineThere(this), trained = MyVoice.installed(this);
        if (mine) voice(JarvisVoice.MINE, "Your voice", "A copy of your voice, kept on this phone", chosen);
        if (trained) voice(JarvisVoice.TRAINED, mine ? "Your voice, trained" : "Your voice", "From your long recording · " + MyVoice.label(this), chosen);
        if (!mine && !trained) rows.note("Jarvis can speak in a copy of your voice. It is made once from about 30 seconds of you talking, and comes as a small file. The file stays on this phone.");
        rows.button(mine ? "Use another voice file" : "Add my voice file", v -> choose());
        rows.button("Make a voice file from a recording", v -> open(HOW));
        if (trained) rows.button("Remove my trained voice", v -> ask("Take the trained voice off this phone? You need its zip file to add it again.", "Remove", () -> { hush(); if (JarvisVoice.picked(this).equals(JarvisVoice.TRAINED)) JarvisVoice.pick(this, JarvisVoice.PHONE); MyVoice.remove(this); render(); }));
        if (mine) rows.button("Remove my voice from this phone", v -> ask("Take your voice off this phone? You need the voice file to add it again.", "Remove", () -> { hush(); JarvisVoice.removeMine(this); render(); }));

        rows.section("Ready voices");
        for (VoiceList.Voice v : VoiceList.ALL) voice(v.id, v.name, v.about, chosen);
        voice(JarvisVoice.PHONE, "The phone's voice", "No download. Also speaks Telugu", chosen);

        rows.section("When he talks");
        boolean each = JarvisVoice.each(this), others = JarvisVoice.others(this);
        rows.toggle("A new voice for each answer", each ? "On · he goes through the ready voices" : "Off · always the voice you chose", each, null, v -> each(!each));
        rows.toggle("Messages in another voice", others ? "On · you hear what is his and what the other person wrote" : "Off · he reads messages in his own voice", others, null, v -> { prefs().edit().putBoolean(JarvisVoice.KEY_OTHERS, !others).apply(); render(); });
        rows.note("By voice: \"change your voice\", \"use James\", \"talk in my voice\", \"use a different voice every time\", \"which voices do you have\".");
        rows.note("These voices speak English and Hindi. Telugu is always read by the phone's voice. In live talk, Google's voice most like the chosen one speaks.");
        if (there) rows.button("Remove the ready voices (" + VoicePack.size() + ")", v -> ask("Take the ready voices off this phone? Jarvis then speaks with the phone's voice. You can get them again at any time.", "Remove", () -> { hush(); JarvisVoice.remove(this); render(); }));
        follow();
    }

    // ---- The top: who speaks, and the one thing to do ----

    private void top(boolean there, String chosen) {
        LinearLayout c = Look.card(this);
        c.setPadding(dp(18), dp(22), dp(18), dp(18));
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        boolean loading = VoicePack.downloading();
        wave = meter = null;
        percent = null;
        if (loading) {
            meter = WaveView.meter(this, 20, VoicePack.progress / 5);
            c.addView(meter, new LinearLayout.LayoutParams(-1, dp(44)));
        } else {
            wave = new WaveView(this);
            wave.alive(heard != null);
            c.addView(wave, new LinearLayout.LayoutParams(-1, dp(96)));
        }
        VoiceList.Voice v = VoiceList.byId(chosen);
        TextView name = Look.heading(this, loading ? VoicePack.progress + "%" : v != null ? v.name : chosen.equals(JarvisVoice.PHONE) ? "The phone's voice" : "Your voice", 28);
        name.setGravity(Gravity.CENTER);
        c.addView(name, Look.wide(dp(16)));
        if (loading) percent = name;
        boolean waiting = !there && !chosen.equals(JarvisVoice.PHONE) && !chosen.equals(JarvisVoice.TRAINED);
        TextView how = Look.text(this, loading ? "The voices are coming. You can leave this screen; Jarvis says when they're here."
                : waiting ? "Speaks as soon as the voices are on this phone. Until then you hear the phone's voice."
                : JarvisVoice.each(this) && JarvisVoice.engine(this) ? "Every answer comes in another voice" : v != null ? v.about : chosen.equals(JarvisVoice.PHONE) ? "Choose a voice below. Tap the arrow to hear it." : "Jarvis speaks like you", 15, Look.MUTED);
        how.setGravity(Gravity.CENTER);
        c.addView(how, Look.wide(dp(6)));
        String why = VoicePack.lastError;
        if (!there && !loading && why != null && !why.equals("Stopped")) {
            TextView t = Look.text(this, why, 14, Look.AMBER);
            t.setGravity(Gravity.CENTER);
            c.addView(t, Look.wide(dp(10)));
        }
        Button b = loading ? Look.button(this, "Stop the download", x -> { VoicePack.cancel(); ui.postDelayed(this::render, 600); })
                : !there ? Look.main(Look.button(this, "Get the ten voices (" + VoicePack.size() + ")", x -> get(null)))
                : Look.main(Look.button(this, heard != null ? "Stop" : "Hear it", x -> { if (heard != null) hush(); else hear(chosen); }));
        c.addView(b, Look.wide(dp(18)));
        if (!there && !loading) {
            TextView t = Look.text(this, metered() ? "You're on mobile data now. One download, then they speak without internet." : "One download, then they speak without internet.", 13, Look.MUTED);
            t.setGravity(Gravity.CENTER);
            c.addView(t, Look.wide(dp(8)));
        }
        list.addView(c);
    }

    /** One voice: its arrow plays it, a tap on its name makes it Jarvis's. */
    private void voice(String id, String name, String about, String chosen) {
        boolean on = id.equals(chosen), now = id.equals(heard);
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(dp(64));
        r.setPadding(dp(6), dp(6), dp(16), dp(6));
        r.setBackground(Look.press(this));
        r.setOnClickListener(v -> pick(id));
        ImageButton play = Look.iconButton(this, now ? R.drawable.ic_stop : R.drawable.ic_play, now ? "Stop" : "Hear " + name, v -> { if (id.equals(heard)) hush(); else hear(id); });
        r.addView(play);
        TextView t = Look.text(this, Look.twoLines(this, name, about), 16, Look.TEXT);
        t.setPadding(dp(8), 0, dp(10), 0);
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        if (on) r.addView(Look.image(this, R.drawable.ic_check, Look.TEXT, 22));
        r.setContentDescription(name + ", " + about + (on ? ", in use" : ". Tap to use it"));
        rows.choice(r);
        rows.report.append(name).append(on ? ": in use\n" : "\n");
    }

    // ---- Hearing and choosing ----

    private void pick(String id) {
        boolean needs = !id.equals(JarvisVoice.PHONE) && !id.equals(JarvisVoice.TRAINED) && !VoicePack.installed(this);
        prefs().edit().putBoolean(JarvisVoice.KEY_EACH, false).apply(); // one voice was chosen
        JarvisVoice.pick(this, id);
        if (id.equals(JarvisVoice.PHONE)) prefs().edit().remove(WakeWordService.KEY_VOICE).apply();
        if (needs && id.equals(JarvisVoice.MINE)) { hush(); get("Your voice needs the voice engine: "); return; } // there is no sample of it in the app
        hear(id);
    }

    private void each(boolean on) {
        prefs().edit().putBoolean(JarvisVoice.KEY_EACH, on).apply();
        if (on && VoiceList.byId(chosen()) == null) JarvisVoice.pick(this, VoiceList.ALL.get(0).id);
        render();
        if (on && !VoicePack.installed(this)) get("For that Jarvis needs the ready voices: ");
    }

    /** Lets a voice say hello: the engine itself when it is there, else the sample in the app. */
    private void hear(String id) {
        hush();
        int my = number;
        heard = id;
        String boss = prefs().getString(WakeWordService.KEY_NAME, "Boss");
        Runnable end = () -> { if (my == number) { heard = null; WakeWordService.ownSound(0); render(); } };
        WakeWordService.ownSound(12_000); // what is heard here is not for Jarvis's ears
        VoiceList.Voice v = VoiceList.byId(id);
        if (id.equals(JarvisVoice.PHONE)) phone("Hello " + boss + ", this is the phone's own voice. How can I help you?", my, end);
        else if (v != null && !VoicePack.installed(this)) sample(v, end);
        else JarvisVoice.speak(this, "Hello " + boss + ", " + (v != null ? "I'm " + v.name + ". How can I help you?" : "this is your own voice. How do I sound?"), prefs().getFloat(WakeWordService.KEY_RATE, 1f), id, new JarvisVoice.Said() {
            @Override public void all() { end.run(); }
            @Override public void cut() { end.run(); }
            @Override public void rest(String words) { end.run(); Toast.makeText(VoicesActivity.this, "This voice couldn't be loaded. Please get it again.", Toast.LENGTH_LONG).show(); }
            @Override public boolean shown() { return false; }
        });
        render();
    }

    private void sample(VoiceList.Voice v, Runnable end) {
        sample = MediaPlayer.create(this, clip(v.id), new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(), android.media.AudioManager.AUDIO_SESSION_ID_GENERATE);
        if (sample == null) { ui.post(end); return; }
        sample.setOnCompletionListener(p -> end.run());
        sample.start();
    }

    private static int clip(String id) {
        switch (id) {
            case "james": return R.raw.voice_james;
            case "sarah": return R.raw.voice_sarah;
            case "alex": return R.raw.voice_alex;
            case "lily": return R.raw.voice_lily;
            case "robert": return R.raw.voice_robert;
            case "emily": return R.raw.voice_emily;
            case "daniel": return R.raw.voice_daniel;
            case "jessica": return R.raw.voice_jessica;
            case "sam": return R.raw.voice_sam;
            default: return R.raw.voice_olivia;
        }
    }

    private void phone(String words, int my, Runnable end) {
        Runnable say = () -> {
            if (my != number) return;
            phone.setLanguage(new Locale("en", "IN"));
            phone.setOnUtteranceProgressListener(new android.speech.tts.UtteranceProgressListener() {
                @Override public void onStart(String id) { /* only its end is of use */ }
                @Override public void onDone(String id) { ui.post(end); }
                @Override public void onError(String id) { ui.post(end); }
            });
            phone.speak(words, TextToSpeech.QUEUE_FLUSH, null, "voices-" + my);
        };
        if (phone != null) { say.run(); return; }
        phone = new TextToSpeech(this, status -> ui.post(() -> { if (status == TextToSpeech.SUCCESS) say.run(); else end.run(); }));
    }

    /** Stops what is heard. */
    private void hush() {
        number++;
        if (heard == null) return;
        boolean own = !heard.equals(JarvisVoice.PHONE) && sample == null;
        heard = null;
        if (sample != null) { sample.release(); sample = null; }
        if (phone != null) phone.stop();
        if (own) JarvisVoice.stop();
        render();
    }

    // ---- The download ----

    private boolean metered() {
        ConnectivityManager net = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        return net != null && net.isActiveNetworkMetered();
    }

    /** why = what it is needed for, asked first; null = the owner tapped the button itself. */
    private void get(String why) {
        if (VoicePack.downloading()) return;
        if (why != null) { ask(why + "one download of " + VoicePack.size() + (metered() ? ", and you're on mobile data now" : "") + ". Get it?", "Get it", () -> get(null)); return; }
        hush();
        VoiceJobs.download(getApplicationContext());
        render();
    }

    /** While the files come: the meter and the number move, without the whole list being drawn anew. */
    private void follow() {
        ui.removeCallbacks(tick);
        if (VoicePack.downloading()) ui.postDelayed(tick, 500);
    }

    private final Runnable tick = () -> {
        if (isFinishing() || isDestroyed()) return;
        if (!VoicePack.downloading() || meter == null) { render(); return; }
        meter.progress(20, VoicePack.progress / 5);
        percent.setText(VoicePack.progress + "%");
        follow();
    };

    // ---- The owner's own voice ----

    private void choose() {
        try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), FILE); }
        catch (android.content.ActivityNotFoundException e) { Toast.makeText(this, "This phone has no app to choose a file with", Toast.LENGTH_LONG).show(); }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == FILE && result == RESULT_OK && data != null && data.getData() != null) add(data.getData());
    }

    /** A small voice file (.json) from a short recording, or the large zip of the long training. */
    private void add(Uri uri) {
        Toast.makeText(this, "Reading your voice file…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            boolean zip = zip(uri);
            String err;
            if (zip) err = MyVoice.importZip(this, uri, "your voice");
            else try (InputStream in = getContentResolver().openInputStream(uri)) { err = in == null ? "couldn't open the file" : JarvisVoice.addMine(this, in, "your voice"); }
            catch (IOException | SecurityException e) { err = "couldn't open the file"; }
            final String why = err;
            ui.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (why != null) { new AlertDialog.Builder(this).setMessage("That file can't be used: " + why + ".").setPositiveButton("OK", null).show(); return; }
                pick(zip ? JarvisVoice.TRAINED : JarvisVoice.MINE);
            });
        }, "jarvis-voice-file").start();
    }

    private boolean zip(Uri uri) {
        try (InputStream in = getContentResolver().openInputStream(uri)) { return in != null && in.read() == 'P' && in.read() == 'K'; }
        catch (IOException | SecurityException e) { ErrorLog.ignored("VoicesActivity.zip", e); return false; }
    }

    private void open(String url) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
        catch (android.content.ActivityNotFoundException e) { Toast.makeText(this, "This phone has no browser", Toast.LENGTH_LONG).show(); }
    }

    private void ask(String what, String yes, Runnable go) {
        new AlertDialog.Builder(this).setMessage(what).setPositiveButton(yes, (d, w) -> go.run()).setNegativeButton("Cancel", null).show();
    }

    private int dp(int v) { return Look.dp(this, v); }
}
