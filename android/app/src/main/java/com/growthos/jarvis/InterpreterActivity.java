package com.growthos.jarvis;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayDeque;

/**
 * The live translator's screen ({@link Interpreter}). The phone lies between two people: the lower half is the owner's, the
 * upper half is turned round for the person opposite. Each reads the whole talk in their own language while it is spoken.
 * The translator listens only while this screen is in front. Nothing of the talk is kept when it closes.
 */
public final class InterpreterActivity extends Activity implements Interpreter.Screen {
    /** Earlier paragraphs that stay readable. */
    private static final int EARLIER = 8;

    /** One person's half of the screen. */
    private final class Half {
        final int whose;
        final LinearLayout box = new LinearLayout(InterpreterActivity.this);
        final ScrollView scroll = new ScrollView(InterpreterActivity.this);
        final TextView words = Look.text(InterpreterActivity.this, "", 26, Look.TEXT);
        final Button language = new Button(InterpreterActivity.this);
        final ArrayDeque<CharSequence> earlier = new ArrayDeque<>();

        Half(int whose) {
            this.whose = whose;
            box.setOrientation(LinearLayout.VERTICAL);
            box.setBackgroundColor(whose == Interpret.OWNER ? android.graphics.Color.BLACK : Look.S1);
            box.setPadding(dp(20), dp(16), dp(20), dp(10));
            words.setOnClickListener(v -> tapped());
            scroll.setFillViewport(true);
            scroll.setOnClickListener(v -> tapped());
            scroll.addView(words);
            box.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
            language.setOnClickListener(v -> choose(whose));
            language.setCompoundDrawables(null, null, Look.icon(InterpreterActivity.this, R.drawable.ic_down, Look.MUTED, 18), null);
            language.setCompoundDrawablePadding(dp(8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.leftMargin = -dp(4);
            box.addView(language, lp);
            if (whose == Interpret.OTHER) box.setRotation(180); // for the person opposite
        }

        void show(String own, String others, boolean over) {
            SpannableStringBuilder all = new SpannableStringBuilder();
            for (CharSequence c : earlier) all.append(c).append("\n\n");
            all.append(paragraph(own, others, Look.TEXT, 26));
            words.setText(all);
            scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN)); // follow the talk
            if (!over) return;
            earlier.add(paragraph(own, others, Look.MUTED, 18));
            if (earlier.size() > EARLIER) earlier.poll();
        }

        /** This person's language large, and the other one's small below it. */
        private CharSequence paragraph(String own, String others, int color, int size) {
            SpannableStringBuilder b = new SpannableStringBuilder(own);
            b.setSpan(new ForegroundColorSpan(color), 0, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            b.setSpan(new AbsoluteSizeSpan(sp(size)), 0, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (others.isEmpty() || others.equals(own)) return b;
            int from = b.length();
            b.append("\n").append(others);
            b.setSpan(new ForegroundColorSpan(Look.MUTED), from, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            b.setSpan(new AbsoluteSizeSpan(sp(14)), from, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            return b;
        }
    }

    private Half mine, theirs;
    private TextView state;
    private WaveView wave;
    private Button voice;
    /** It isn't listening; a tap goes on. */
    private boolean paused;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        mine = new Half(Interpret.OWNER);
        theirs = new Half(Interpret.OTHER);
        LinearLayout all = Look.column(this);
        all.setBackgroundColor(android.graphics.Color.BLACK);
        all.addView(theirs.box, new LinearLayout.LayoutParams(-1, 0, 1));
        all.addView(bar(), new LinearLayout.LayoutParams(-1, -2));
        all.addView(mine.box, new LinearLayout.LayoutParams(-1, 0, 1));
        Look.clearOfBars(all);
        setContentView(all);
        hint();
    }

    private View bar() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundColor(Look.S2);
        voice = tool(row, "Voice on", R.drawable.ic_speaker, v -> { Interpreter.setAloud(this, !Interpreter.aloud(this)); buttons(); });
        LinearLayout middle = Look.column(this);
        middle.setGravity(Gravity.CENTER_HORIZONTAL);
        middle.setPadding(dp(4), dp(12), dp(4), dp(10));
        middle.setOnClickListener(v -> tapped());
        wave = new WaveView(this);
        middle.addView(wave, new LinearLayout.LayoutParams(dp(112), dp(30)));
        state = Look.strong(this, "", 14, Look.TEXT);
        state.setGravity(Gravity.CENTER);
        state.setPadding(0, dp(6), 0, 0);
        middle.addView(state);
        row.addView(middle, new LinearLayout.LayoutParams(0, -2, 1));
        tool(row, "Close", R.drawable.ic_close, v -> finish());
        return row;
    }

    private Button tool(LinearLayout row, String label, int icon, View.OnClickListener tap) {
        Button b = Look.tool(Look.button(this, label, tap), icon);
        b.setBackgroundResource(R.drawable.button_plain);
        b.setMinWidth(dp(88));
        row.addView(b, new LinearLayout.LayoutParams(-2, -2));
        return b;
    }

    /** What to do, before anyone has spoken. */
    private void hint() {
        String a = InterpretWords.name(Interpreter.owner(this)), b = InterpretWords.name(Interpreter.other(this));
        mine.words.setTextColor(Look.MUTED);
        mine.words.setText("Speak " + a + ". The person opposite speaks " + b + ". Each of you reads and hears the other here.\n\nGoogle hears you both and translates, with your Gemini key.");
        mine.words.setTextSize(18);
        theirs.words.setTextColor(Look.MUTED);
        theirs.words.setText(InterpretWords.ownName(Interpreter.other(this)));
        buttons();
    }

    private void buttons() {
        mine.language.setText(InterpretWords.ownName(Interpreter.owner(this)));
        theirs.language.setText(InterpretWords.ownName(Interpreter.other(this)));
        mine.language.setContentDescription("My language: " + InterpretWords.name(Interpreter.owner(this)));
        theirs.language.setContentDescription("Their language: " + InterpretWords.name(Interpreter.other(this)));
        voice.setText(Interpreter.aloud(this) ? "Voice on" : "Voice off");
        Look.tool(voice, Interpreter.aloud(this) ? R.drawable.ic_speaker : R.drawable.ic_silent).setMinWidth(dp(88)); // as wide as Close: the wave stays in the middle
    }

    @Override protected void onStart() {
        super.onStart();
        ready();
    }

    /** "Translate live between Tamil and Hindi" while it is in front already. */
    @Override protected void onNewIntent(Intent asked) {
        super.onNewIntent(asked);
        if (mine.earlier.isEmpty()) hint(); else buttons();
        if (paused) ready();
    }

    private void ready() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) begin();
        else requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
    }

    @Override public void onRequestPermissionsResult(int code, String[] asked, int[] answers) {
        if (answers.length == 0) return; // it is asked again
        if (answers[0] == PackageManager.PERMISSION_GRANTED) begin(); else ended("Allow the microphone to translate.");
    }

    private void begin() {
        String no = Interpreter.problem(this);
        if (no != null) { ended(no); return; }
        paused = false;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        state(Interpret.State.CONNECTING);
        Interpreter.begin(this, this);
    }

    @Override protected void onStop() {
        Interpreter.end(this);
        super.onStop();
    }

    /** Silence, or on again after a pause. */
    private void tapped() {
        if (!paused) Interpreter.hush();
        else if (LiveEars.key(this).isEmpty()) KeyPaste.askGemini(this, this::ready);
        else ready();
    }

    private void choose(int whose) {
        String[] names = new String[InterpretWords.LANGUAGES.length];
        for (int i = 0; i < names.length; i++) { String[] l = InterpretWords.LANGUAGES[i]; names[i] = l[1].equals(l[2]) ? l[1] : l[1] + " · " + l[2]; }
        new AlertDialog.Builder(this).setTitle(whose == Interpret.OWNER ? "My language" : "Their language").setAdapter(Look.choices(this, names), (d, i) -> {
            String owner = Interpreter.owner(this), other = Interpreter.other(this), now = InterpretWords.LANGUAGES[i][0];
            if (whose == Interpret.OWNER) { if (now.equals(other)) other = owner; owner = now; }
            else { if (now.equals(owner)) owner = other; other = now; }
            Interpreter.languages(this, owner, other);
            if (mine.earlier.isEmpty()) hint(); else buttons();
        }).show();
    }

    // ---- What the translator says ----

    @Override public void words(String owner, String other, boolean over) {
        for (Half h : new Half[]{mine, theirs}) h.words.setTextSize(26);
        mine.show(owner, other, over);
        theirs.show(other, owner, over);
    }

    @Override public void state(Interpret.State now) {
        state.setTextColor(now == Interpret.State.CONNECTING ? Look.MUTED : Look.TEXT);
        wave.alive(now != Interpret.State.CONNECTING);
        state.setText(name(now));
    }

    private String name(Interpret.State now) {
        switch (now) {
            case CONNECTING: return "Connecting…";
            case LISTENING: return "Listening";
            case HEARING: return "Hearing you…";
            case TRANSLATING: return "Translating…";
            default: return soundOff() ? "Speaking · the volume is off" : "Speaking · tap for silence";
        }
    }

    /** The voice uses the phone's media volume. */
    private boolean soundOff() {
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        return am != null && am.getStreamVolume(AudioManager.STREAM_MUSIC) == 0;
    }

    @Override public void ended(String why) {
        if (why == null) { finish(); return; }
        paused = true;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); // the phone may go to sleep
        state.setTextColor(Look.AMBER);
        wave.alive(false);
        state.setText(LiveEars.key(this).isEmpty() ? "Live translation needs a Gemini key. It is free. Tap to add it." : why + " Tap to go on.");
    }

    private int dp(int v) { return Look.dp(this, v); }

    private int sp(int v) { return Math.round(v * getResources().getDisplayMetrics().scaledDensity); }
}
