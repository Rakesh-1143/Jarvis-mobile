package com.growthos.jarvis;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * The code Jarvis wrote ({@link CodeTalk}), shown while it is being written, with Copy, Share, Save, Undo and Talk. Only
 * shows text: nothing is run. While it is in front, sentences like "make the button blue" are about this code.
 */
public final class CodeActivity extends Activity {
    private static final int TEXT = 0xffe6f7ff, MUTED = 0xff8aa4b4, ACCENT = 0xff00e5ff, WARN = 0xffffc14d, BG = 0xff02070d, PANEL = 0xff0a1622;

    /** The screen in front, or null. Main thread only, like everything here. */
    private static CodeActivity front;
    /** The reply so far while the AI writes, or null. */
    private static String draft;

    static boolean showing() { return front != null; }

    /** The reply so far ("" = nothing yet, null = finished or stopped). */
    static void writing(String reply) { draft = reply; refresh(); }

    static void refresh() { if (front != null) front.show(); }

    /** The screen's views, for the phone test. */
    static View root() { return front == null ? null : front.getWindow().getDecorView(); }

    static void close() { if (front != null) front.finish(); }

    private TextView name, status, code;
    private ScrollView scroll;
    private Button copy, share, save, undo, talk;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackgroundColor(BG);
        l.setPadding(dp(16), dp(16), dp(16), dp(8));
        name = text(20, TEXT);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        l.addView(name);
        status = text(14, MUTED);
        status.setPadding(0, dp(4), 0, dp(12));
        l.addView(status);
        code = text(13, TEXT);
        code.setTypeface(Typeface.MONOSPACE);
        code.setTextIsSelectable(true);
        code.setPadding(dp(12), dp(12), dp(12), dp(12));
        HorizontalScrollView wide = new HorizontalScrollView(this); // lines are never wrapped: indentation stays readable
        wide.setFillViewport(true);
        wide.setHorizontalFadingEdgeEnabled(true); // a line that goes on past the edge fades there: swipe to read it
        wide.setFadingEdgeLength(dp(32));
        wide.addView(code);
        scroll = new ScrollView(this);
        scroll.setBackgroundColor(PANEL);
        scroll.setFillViewport(true);
        scroll.addView(wide);
        l.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout row = new LinearLayout(this);
        row.setPadding(0, dp(8), 0, 0);
        copy = button(row, "Copy", v -> toast(CodeOut.copy(this, desk().now)));
        share = button(row, "Share", v -> startActivity(CodeOut.share(desk().now)));
        // Four in a row only while the words fit; with very large text two and two.
        LinearLayout second = row;
        if (getResources().getConfiguration().screenWidthDp / getResources().getConfiguration().fontScale < 250) {
            l.addView(row);
            second = new LinearLayout(this);
        }
        save = button(second, "Save", v -> CodeOut.save(this, desk().now, this::toast));
        undo = button(second, "Undo", v -> { if (desk().undo()) { desk().save(this); show(); } });
        l.addView(second);
        LinearLayout last = new LinearLayout(this);
        talk = button(last, "Talk to Jarvis", v -> {
            if (draft != null) { VoiceBus.interrupt(); writing(null); }
            else if (!VoiceBus.listenNow(this)) toast("Allow the microphone in Jarvis setup first, Boss.");
        });
        talk.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ACCENT)); // the main button
        talk.setTextColor(BG);
        l.addView(last);
        // Android 15 draws apps behind the system bars: keep clear of them.
        l.setOnApplyWindowInsetsListener((v, in) -> {
            v.setPadding(dp(16) + in.getSystemWindowInsetLeft(), dp(16) + in.getSystemWindowInsetTop(), dp(16) + in.getSystemWindowInsetRight(), dp(8) + in.getSystemWindowInsetBottom());
            return in.consumeSystemWindowInsets();
        });
        setContentView(l);
    }

    @Override protected void onResume() {
        super.onResume();
        front = this;
        CodeOut.clearNotice(this);
        show();
    }

    @Override protected void onPause() {
        if (front == this) front = null;
        super.onPause();
    }

    private CodeDesk desk() { return CodeDesk.get(this); }

    private void show() {
        boolean busy = draft != null;
        CodeDesk.Version now = desk().now;
        CodeReply r = busy ? CodeReply.read(draft) : null;
        String body = r != null && r.code != null ? r.code : now == null ? "" : now.code;
        name.setText(r != null && r.code != null ? r.file : now == null ? "Jarvis code" : now.name);
        boolean cut = !busy && now != null && !now.complete;
        status.setTextColor(busy ? ACCENT : cut ? WARN : MUTED);
        if (busy) status.setText(r.code == null ? "Thinking…" : "Writing… " + count(body));
        else if (now == null) status.setText("Tell Jarvis what to write, for example \"write a calculator in HTML\".");
        else if (cut) status.setText(count(body) + ". Cut off before the end: say \"continue the code\".");
        else status.setText(count(body) + ". Not run or tested. Say what to change" + (desk().before.isEmpty() ? "." : ", or \"undo\"."));
        if (!TextUtils.equals(code.getText(), body)) code.setText(body);
        if (busy && r.code != null) scroll.post(() -> scroll.scrollTo(0, code.getHeight())); // follow the writing
        boolean ready = !busy && now != null;
        copy.setEnabled(ready);
        share.setEnabled(ready);
        save.setEnabled(ready);
        undo.setEnabled(ready && !desk().before.isEmpty());
        talk.setText(busy ? "Stop" : "Talk to Jarvis");
    }

    private static String count(String code) { int n = CodeReply.lines(code); return n + (n == 1 ? " line" : " lines"); }

    private void toast(String words) { Toast.makeText(this, words, Toast.LENGTH_SHORT).show(); }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private TextView text(int sp, int color) {
        TextView t = new TextView(this);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    private Button button(LinearLayout row, String label, View.OnClickListener tap) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setOnClickListener(tap);
        row.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
        return b;
    }
}
