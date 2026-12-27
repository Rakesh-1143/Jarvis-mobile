package com.growthos.jarvis;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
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
    private static final int TEXT = 0xffe6f7ff, MUTED = 0xff8aa4b4, ACCENT = 0xff00e5ff, WARN = 0xffffc14d, BG = 0xff02070d, PANEL = 0xff0a1622;
    /** Earlier paragraphs that stay readable. */
    private static final int EARLIER = 8;

    /** One person's half of the screen. */
    private final class Half {
        final int whose;
        final LinearLayout box = new LinearLayout(InterpreterActivity.this);
        final ScrollView scroll = new ScrollView(InterpreterActivity.this);
        final TextView words = new TextView(InterpreterActivity.this);
        final Button language = new Button(InterpreterActivity.this);
        final ArrayDeque<CharSequence> earlier = new ArrayDeque<>();

        Half(int whose) {
            this.whose = whose;
            box.setOrientation(LinearLayout.VERTICAL);
            box.setBackgroundColor(whose == Interpret.OWNER ? BG : PANEL);
            box.setPadding(dp(16), dp(8), dp(16), dp(4));
            words.setTextColor(TEXT);
            words.setTextSize(26);
            words.setOnClickListener(v -> tapped());
            scroll.setFillViewport(true);
            scroll.setOnClickListener(v -> tapped());
            scroll.addView(words);
            box.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
            language.setAllCaps(false);
            language.setTextSize(16);
            language.setOnClickListener(v -> choose(whose));
            box.addView(language, new LinearLayout.LayoutParams(-2, -2));
            if (whose == Interpret.OTHER) box.setRotation(180); // for the person opposite
        }

        void show(String own, String others, boolean over) {
            SpannableStringBuilder all = new SpannableStringBuilder();
            for (CharSequence c : earlier) all.append(c).append("\n\n");
            all.append(paragraph(own, others, TEXT, 26));
            words.setText(all);
            scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN)); // follow the talk
            if (!over) return;
            earlier.add(paragraph(own, others, MUTED, 18));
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
            b.setSpan(new ForegroundColorSpan(MUTED), from, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            b.setSpan(new AbsoluteSizeSpan(sp(14)), from, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            return b;
        }
    }

    private Half mine, theirs;
    private TextView state;
    private Button voice;
    /** It isn't listening; a tap goes on. */
    private boolean paused;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        mine = new Half(Interpret.OWNER);
        theirs = new Half(Interpret.OTHER);
        LinearLayout all = new LinearLayout(this);
        all.setOrientation(LinearLayout.VERTICAL);
        all.setBackgroundColor(BG);
        all.addView(theirs.box, new LinearLayout.LayoutParams(-1, 0, 1));
        all.addView(bar(), new LinearLayout.LayoutParams(-1, -2));
        all.addView(mine.box, new LinearLayout.LayoutParams(-1, 0, 1));
        // Android 15 draws apps behind the system bars: keep clear of them.
        all.setOnApplyWindowInsetsListener((v, in) -> {
            v.setPadding(in.getSystemWindowInsetLeft(), in.getSystemWindowInsetTop(), in.getSystemWindowInsetRight(), in.getSystemWindowInsetBottom());
            return in.consumeSystemWindowInsets();
        });
        setContentView(all);
        hint();
    }

    private View bar() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(8), 0, dp(8), 0);
        voice = new Button(this);
        voice.setAllCaps(false);
        voice.setOnClickListener(v -> { Interpreter.setAloud(this, !Interpreter.aloud(this)); buttons(); });
        row.addView(voice, new LinearLayout.LayoutParams(-2, -2));
        state = new TextView(this);
        state.setTextSize(14);
        state.setTypeface(Typeface.DEFAULT_BOLD);
        state.setGravity(Gravity.CENTER);
        state.setPadding(dp(8), dp(8), dp(8), dp(8));
        state.setOnClickListener(v -> tapped());
        row.addView(state, new LinearLayout.LayoutParams(0, -2, 1));
        Button stop = new Button(this);
        stop.setAllCaps(false);
        stop.setText("Close");
        stop.setOnClickListener(v -> finish());
        row.addView(stop, new LinearLayout.LayoutParams(-2, -2));
        return row;
    }

    /** What to do, before anyone has spoken. */
    private void hint() {
        String a = InterpretWords.name(Interpreter.owner(this)), b = InterpretWords.name(Interpreter.other(this));
        mine.words.setTextColor(MUTED);
        mine.words.setText("Speak " + a + ". The person opposite speaks " + b + ". Each of you reads and hears the other here.\n\nGoogle hears you both and translates, with your Gemini key.");
        mine.words.setTextSize(18);
        theirs.words.setTextColor(MUTED);
        theirs.words.setText(InterpretWords.ownName(Interpreter.other(this)));
        buttons();
    }

    private void buttons() {
        mine.language.setText(InterpretWords.ownName(Interpreter.owner(this)) + " ▾");
        theirs.language.setText(InterpretWords.ownName(Interpreter.other(this)) + " ▾");
        mine.language.setContentDescription("My language: " + InterpretWords.name(Interpreter.owner(this)));
        theirs.language.setContentDescription("Their language: " + InterpretWords.name(Interpreter.other(this)));
        voice.setText(Interpreter.aloud(this) ? "Voice on" : "Voice off");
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
        CharSequence[] names = new CharSequence[InterpretWords.LANGUAGES.length];
        for (int i = 0; i < names.length; i++) { String[] l = InterpretWords.LANGUAGES[i]; names[i] = l[1].equals(l[2]) ? l[1] : l[1] + " · " + l[2]; }
        new AlertDialog.Builder(this).setTitle(whose == Interpret.OWNER ? "My language" : "Their language").setItems(names, (d, i) -> {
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
        state.setTextColor(now == Interpret.State.CONNECTING ? MUTED : ACCENT);
        state.setText(now == Interpret.State.CONNECTING ? "Connecting…" : now == Interpret.State.LISTENING ? "Listening" : now == Interpret.State.HEARING ? "Hearing you…" : "Speaking · tap for silence");
    }

    @Override public void ended(String why) {
        if (why == null) { finish(); return; }
        paused = true;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); // the phone may go to sleep
        state.setTextColor(WARN);
        state.setText(LiveEars.key(this).isEmpty() ? "Live translation needs a Gemini key. It is free. Tap to add it." : why + " Tap to go on.");
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private int sp(int v) { return Math.round(v * getResources().getDisplayMetrics().scaledDensity); }
}
