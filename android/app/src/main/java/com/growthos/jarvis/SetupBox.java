package com.growthos.jarvis;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.text.InputType;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * A box of Jarvis setup with one field to fill in. It scrolls, so everything can be reached with large text and the
 * keyboard open, and what is wrong is said under the field with the typed text kept (a toast shows only two lines on
 * Android 12 and later, and used to come after the box had closed).
 */
final class SetupBox {
    private static final int TEXT = 0xffffffff, MUTED = 0xffc4ced6, WRONG = 0xffffc14d;

    interface Check { /** Null when done (the box closes), else what is wrong. */ String problem(String typed); }

    private final Activity a;
    private final LinearLayout list;
    private EditText field;
    private boolean secret;
    private TextView wrong;

    SetupBox(Activity a) {
        this.a = a;
        list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(24), dp(12), dp(24), dp(4));
    }

    SetupBox say(String words) { list.addView(text(words, 16, TEXT)); return this; }

    SetupBox note(String words) { TextView t = text(words, 14, MUTED); t.setPadding(0, dp(10), 0, 0); list.addView(t); return this; }

    SetupBox button(String label, Runnable tap) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        list.addView(button(label, v -> tap.run()), lp);
        return this;
    }

    /** The field. secret = a key: hidden while typed, with Paste and Show under it. */
    SetupBox field(String hint, boolean secret) {
        this.secret |= secret;
        field = new EditText(a);
        field.setHint(hint);
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT | (secret ? InputType.TYPE_TEXT_VARIATION_PASSWORD : InputType.TYPE_TEXT_VARIATION_URI));
        field.setMinHeight(dp(48));
        if (secret) field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO); // the phone never offers to save the key as a password
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        list.addView(field, lp);
        wrong = text("", 14, WRONG);
        wrong.setVisibility(View.GONE);
        wrong.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        list.addView(wrong);
        if (secret) {
            LinearLayout row = new LinearLayout(a);
            row.addView(button("Paste", v -> paste()), new LinearLayout.LayoutParams(0, -2, 1));
            CheckBox show = new CheckBox(a);
            show.setText("Show key");
            show.setMinHeight(dp(48));
            show.setOnCheckedChangeListener((v, on) -> {
                field.setInputType(InputType.TYPE_CLASS_TEXT | (on ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD : InputType.TYPE_TEXT_VARIATION_PASSWORD));
                field.setSelection(field.length());
            });
            LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(0, -2, 1);
            right.leftMargin = dp(8);
            row.addView(show, right);
            list.addView(row);
        }
        return this;
    }

    SetupBox fill(String text) { field.setText(text); field.setSelection(field.length()); return this; }

    void show(String title, String yes, Check check) {
        ScrollView scroll = new ScrollView(a);
        scroll.addView(list);
        AlertDialog box = new AlertDialog.Builder(a).setTitle(title).setView(scroll)
                .setPositiveButton(yes, null).setNegativeButton("Cancel", null).create();
        // The box gets shorter when the keyboard opens, so its buttons stay above it.
        if (box.getWindow() != null) box.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        if (secret && !TestHooks.pictures && box.getWindow() != null) box.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE); // no screenshot or screen recording of a key
        box.show();
        field.requestFocus(); // typing goes to the field, not to the button above it
        // Set here, not above, so the box stays open when something is wrong.
        box.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String why = check.problem(field.getText().toString().trim());
            if (why == null) { box.dismiss(); return; }
            wrong(why);
        });
    }

    private void wrong(String why) {
        wrong.setText(why);
        wrong.setVisibility(View.VISIBLE);
        wrong.post(() -> wrong.requestRectangleOnScreen(new android.graphics.Rect(0, 0, wrong.getWidth(), wrong.getHeight())));
    }

    private void paste() {
        ClipboardManager cm = a.getSystemService(ClipboardManager.class);
        ClipData clip = cm == null ? null : cm.getPrimaryClip();
        CharSequence copied = clip == null || clip.getItemCount() == 0 ? null : clip.getItemAt(0).coerceToText(a);
        if (copied == null || copied.toString().trim().isEmpty()) { wrong("Nothing is copied yet. Copy your key first."); return; }
        wrong.setVisibility(View.GONE);
        fill(copied.toString().trim());
    }

    private Button button(String label, View.OnClickListener tap) {
        Button b = new Button(a);
        b.setText(label);
        b.setAllCaps(false);
        b.setOnClickListener(tap);
        return b;
    }

    private TextView text(String words, int sp, int color) {
        TextView t = new TextView(a);
        t.setText(words);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    private int dp(int v) { return Math.round(v * a.getResources().getDisplayMetrics().density); }
}
