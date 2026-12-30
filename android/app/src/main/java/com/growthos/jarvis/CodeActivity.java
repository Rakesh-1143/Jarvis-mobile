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
    private WaveView wave;
    private ScrollView scroll;
    private Button copy, share, save, undo, talk;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout l = Look.page(this, "Jarvis code");
        name = Look.title(l);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        LinearLayout how = new LinearLayout(this);
        how.setGravity(android.view.Gravity.CENTER_VERTICAL);
        how.setPadding(dp(20), 0, dp(20), dp(14));
        wave = new WaveView(this);
        LinearLayout.LayoutParams beside = new LinearLayout.LayoutParams(dp(64), dp(22));
        beside.rightMargin = dp(12);
        how.addView(wave, beside);
        status = Look.text(this, "", 14, Look.MUTED);
        how.addView(status, new LinearLayout.LayoutParams(0, -2, 1));
        l.addView(how);
        code = new TextView(this);
        code.setTextSize(13);
        code.setTextColor(Look.TEXT);
        code.setTypeface(Typeface.MONOSPACE);
        code.setTextIsSelectable(true);
        code.setPadding(dp(16), dp(16), dp(16), dp(16));
        HorizontalScrollView wide = new HorizontalScrollView(this); // lines are never wrapped: indentation stays readable
        wide.setFillViewport(true);
        wide.setHorizontalFadingEdgeEnabled(true); // a line that goes on past the edge fades there: swipe to read it
        wide.setFadingEdgeLength(dp(32));
        wide.addView(code);
        scroll = new ScrollView(this);
        scroll.setBackground(Look.round(this, Look.S1, 20));
        scroll.setClipToOutline(true);
        scroll.setFillViewport(true);
        scroll.addView(wide);
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(-1, 0, 1);
        at.leftMargin = at.rightMargin = dp(12);
        l.addView(scroll, at);
        LinearLayout row = new LinearLayout(this);
        row.setPadding(dp(8), dp(6), dp(8), 0);
        copy = tool(row, "Copy", R.drawable.ic_copy, v -> toast(CodeOut.copy(this, desk().now)));
        share = tool(row, "Share", R.drawable.ic_share, v -> startActivity(CodeOut.share(desk().now)));
        // Four in a row only while the words fit; with very large text two and two.
        LinearLayout second = row;
        if (getResources().getConfiguration().screenWidthDp / getResources().getConfiguration().fontScale < 250) {
            l.addView(row);
            second = new LinearLayout(this);
            second.setPadding(dp(8), 0, dp(8), 0);
        }
        save = tool(second, "Save", R.drawable.ic_save, v -> CodeOut.save(this, desk().now, this::toast));
        undo = tool(second, "Undo", R.drawable.ic_undo, v -> { if (desk().undo()) { desk().save(this); show(); } });
        l.addView(second);
        talk = Look.main(Look.button(this, "Talk to Jarvis", v -> {
            if (draft != null) { VoiceBus.interrupt(); writing(null); }
            else if (!VoiceBus.listenNow(this)) toast("Allow the microphone in Jarvis setup first, Boss.");
        }));
        talk.setPadding(dp(12), talk.getPaddingTop(), dp(12), talk.getPaddingBottom()); // on one line with the largest text too
        LinearLayout.LayoutParams main = Look.wide(dp(2));
        main.leftMargin = main.rightMargin = dp(8);
        main.bottomMargin = dp(12);
        l.addView(talk, main);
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
        status.setTextColor(busy ? Look.TEXT : cut ? Look.AMBER : Look.MUTED);
        wave.alive(busy);
        wave.setVisibility(busy ? View.VISIBLE : View.GONE);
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

    private int dp(int v) { return Look.dp(this, v); }

    private Button tool(LinearLayout row, String label, int icon, View.OnClickListener tap) {
        Button b = Look.tool(Look.button(this, label, tap), icon);
        b.setBackgroundResource(R.drawable.button_plain);
        row.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
        return b;
    }
}
