package com.growthos.jarvis;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

/**
 * The list on the screen of Jarvis setup: groups that open and close, each with cards of rows, switches, notes and buttons.
 * Everything it shows is also written into a plain-text report ("Copy report"), closed groups too.
 */
final class SetupList {
    /** Longer notes show their first lines and a "More". */
    private static final int LONG = 190, LINES = 3;

    private final Activity a;
    private final ScrollView scroll;
    private final LinearLayout list;
    private final SharedPreferences prefs;
    /** The icon of the next group. */
    int icon = R.drawable.ic_basics;
    /** The group asked for by voice ("open Jarvis setup AI key"): opened, and scrolled to once. */
    String focus;
    final StringBuilder report = new StringBuilder();

    /** Where cards go: the open group's body, or the list itself above and below the groups. */
    private LinearLayout into;
    /** The card that rows go to, or null when the next one begins a new card. */
    private LinearLayout card;
    /** The row before says that something is missing: the button after it puts that right. */
    private boolean missing;
    /** The open group's mark, and how many of its rows need a look or are fine. */
    private TextView mark;
    private int toDo, fine;

    SetupList(Activity a, ScrollView scroll, LinearLayout list, SharedPreferences prefs) {
        this.a = a;
        this.scroll = scroll;
        this.list = list;
        this.prefs = prefs;
    }

    void begin(String name) {
        list.removeAllViews();
        report.setLength(0);
        report.append(name).append(" report\n");
        mark = null;
        outside();
    }

    /** What follows stands below the groups. */
    void outside() {
        closeGroup();
        into = list;
        card = null;
    }

    // ---------- The top: how it stands, and what to do next ----------

    /** One card with it all: a blade for each thing that has to be ready, and how each kind stands. */
    void health(java.util.List<Readiness.Item> ready) {
        String[] said = SetupHealth.headline(ready).split(" · ", 2);
        LinearLayout c = newCard(0);
        c.setPadding(0, dp(20), 0, dp(10));
        int left = SetupHealth.steps(ready).size();
        LinearLayout.LayoutParams meter = new LinearLayout.LayoutParams(-1, dp(38));
        meter.leftMargin = meter.rightMargin = dp(18);
        c.addView(WaveView.meter(a, ready.size(), ready.size() - left), meter);
        TextView big = Look.heading(a, said[0], 26);
        big.setPadding(dp(18), dp(16), dp(18), 0);
        c.addView(big);
        TextView small = Look.text(a, said.length > 1 ? said[1] : "", 14, Look.MUTED);
        small.setPadding(dp(18), dp(2), dp(18), dp(12));
        c.addView(small);
        report.append("\n[Health check]\n");
        line("Setup", SetupHealth.headline(ready));
        for (SetupHealth.Group g : SetupHealth.groups(ready)) {
            LinearLayout r = new LinearLayout(a);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(dp(18), dp(7), dp(18), dp(7));
            r.addView(Look.text(a, g.name, 15, Look.TEXT), new LinearLayout.LayoutParams(0, -2, 1));
            TextView how = Look.strong(a, g.ready() ? "Ready" : g.items.size() == 1 ? "Missing" : g.missing.size() + " missing", 14, g.ready() ? Look.MUTED : Look.AMBER);
            how.setCompoundDrawablePadding(dp(8));
            how.setCompoundDrawables(null, null, g.ready() ? Look.icon(a, R.drawable.ic_check, Look.GREEN, 18) : dot(Look.AMBER, 18), null);
            r.addView(how);
            c.addView(r);
            line(g.name, g.line());
        }
        card = null;
    }

    /** The first thing to do large, with its button; the others below it, each a tap away. */
    void steps(java.util.List<Readiness.Item> steps, java.util.function.Consumer<String> fix) {
        if (steps.isEmpty()) return;
        section("What to do next");
        for (int i = 0; i < steps.size(); i++) {
            Readiness.Item s = steps.get(i);
            String why = Character.toUpperCase(s.why.charAt(0)) + s.why.substring(1);
            line(SetupHealth.stepTitle(i, steps.size(), s), why);
            if (i > 0) { tapRow(Look.twoLines(a, s.label, why), Look.TEXT, v -> fix.accept(s.key)); continue; }
            LinearLayout c = card();
            c.setPadding(dp(18), dp(18), dp(18), dp(14));
            TextView name = Look.heading(a, s.label, 20);
            c.addView(name);
            c.addView(Look.text(a, why + ".", 15, Look.TEXT), Look.wide(dp(4)));
            c.addView(Look.text(a, SetupHealth.howTo(s.key), 14, Look.MUTED), Look.wide(dp(8)));
            Button b = Look.main(Look.button(a, SetupHealth.buttonLabel(s.key), v -> fix.accept(s.key)));
            LinearLayout.LayoutParams lp = Look.wide(dp(10));
            lp.leftMargin = lp.rightMargin = -dp(4);
            c.addView(b, lp);
            card = null;
        }
        card = null;
        into.addView(padded(Look.text(a, "Tap one and Android opens the right page; come back and this list is up to date. You can also say \"what do you still need\".", 13, Look.MUTED)), Look.wide(dp(10)));
    }

    // ---------- Groups ----------

    /**
     * A group with a heading: tap the heading to open or close it; the choice is kept ("open_" + key).
     * Closed groups are still checked and still in the copied report; only their rows are hidden.
     */
    void group(String key, String name, boolean openByDefault) {
        closeGroup();
        boolean open = key.equals(focus) || prefs.getBoolean("open_" + key, openByDefault);
        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setMinimumHeight(dp(64));
        head.setPadding(dp(16), dp(10), dp(14), dp(10));
        head.addView(Look.image(a, icon, Look.TEXT, 24));
        LinearLayout words = Look.column(a);
        words.setPadding(dp(16), 0, dp(10), 0);
        words.addView(Look.heading(a, name, 16));
        mark = Look.text(a, "", 13, Look.AMBER);
        mark.setVisibility(View.GONE);
        words.addView(mark);
        head.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        ImageView arrow = Look.image(a, R.drawable.ic_down, Look.MUTED, 22);
        head.addView(arrow);
        list.addView(head, Look.wide(dp(list.getChildCount() > 0 && "ai".equals(key) ? 28 : 8)));
        LinearLayout body = Look.column(a);
        body.setPadding(0, 0, 0, dp(16));
        list.addView(body);
        final TextView how = mark;
        show(head, body, arrow, name, how, open);
        head.setOnClickListener(v -> {
            boolean now = body.getVisibility() != View.VISIBLE;
            show(head, body, arrow, name, how, now);
            prefs.edit().putBoolean("open_" + key, now).apply();
        });
        into = body;
        card = null;
        report.append("\n== ").append(name).append(" ==\n");
        if (key.equals(focus)) { focus = null; prefs.edit().putBoolean("open_" + key, true).apply(); scroll.post(() -> scroll.smoothScrollTo(0, head.getTop())); }
    }

    /** Closed, a group is a card; open, its name stands on black above its own cards. */
    private void show(View head, View body, View arrow, String name, TextView how, boolean open) {
        head.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x33ffffff),
                open ? null : Look.round(a, Look.S1, 20), Look.round(a, 0xffffffff, 20)));
        body.setVisibility(open ? View.VISIBLE : View.GONE);
        arrow.setRotation(open ? 180 : 0);
        says(head, name, how, open);
    }

    /** What a screen reader says for a heading. */
    private static void says(View head, String name, TextView how, boolean open) {
        head.setContentDescription(name + (how.length() == 0 ? "" : ", " + how.getText()) + (open ? ", open. Tap to close." : ", closed. Tap to open."));
    }

    /** Its heading says how many of its rows need a look, or that all is fine. */
    private void closeGroup() {
        if (mark != null && toDo + fine > 0) {
            mark.setText(toDo == 0 ? "Ready" : toDo == 1 ? "1 thing to look at" : toDo + " things to look at");
            mark.setTextColor(toDo == 0 ? Look.MUTED : Look.AMBER);
            mark.setVisibility(View.VISIBLE);
            says((View) mark.getParent().getParent(), String.valueOf(((TextView) ((LinearLayout) mark.getParent()).getChildAt(0)).getText()), mark, into.getVisibility() == View.VISIBLE);
        }
        mark = null;
        toDo = fine = 0;
    }

    void section(String name) {
        TextView t = Look.strong(a, name, 14, Look.MUTED);
        if (android.os.Build.VERSION.SDK_INT >= 28) t.setAccessibilityHeading(true);
        into.addView(padded(t), Look.wide(dp(into == list ? 28 : into.getChildCount() == 0 ? 8 : 22)));
        card = null;
        report.append("\n[").append(name).append("]\n");
    }

    // ---------- What stands in a card ----------

    /** ok: true = fine, false = it needs a look, null = only to know. */
    void row(String name, String how, String forReport, Boolean ok) {
        line(name, forReport);
        // "Contacts (for "send message to …")": what it is for goes to the small line.
        int what = name.indexOf(" (for ");
        String label = what < 0 ? name : name.substring(0, what), value = how == null ? "" : what < 0 ? how : how + " · " + name.substring(what + 2, name.length() - 1);
        count(ok);
        Drawable end = ok == null ? null : ok ? Look.icon(a, R.drawable.ic_check, Look.GREEN, 20) : dot(Look.AMBER, 20);
        next();
        // A word or two stands beside its name, anything longer below it.
        if (value.length() <= 16 && label.length() <= 28 && a.getResources().getConfiguration().fontScale < 1.25f) {
            LinearLayout r = new LinearLayout(a);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setMinimumHeight(dp(52));
            r.setPadding(dp(16), dp(8), dp(16), dp(8));
            r.addView(Look.strong(a, label, 15, Look.TEXT), new LinearLayout.LayoutParams(0, -2, 1));
            TextView v = Look.text(a, value, 15, Look.MUTED);
            v.setPadding(dp(12), 0, 0, 0);
            v.setCompoundDrawablePadding(dp(8));
            v.setCompoundDrawables(null, null, end, null);
            r.addView(v);
            card.addView(r);
        } else {
            TextView t = Look.text(a, Look.twoLines(a, label, value), 15, Look.TEXT);
            t.setPadding(dp(16), dp(12), dp(16), dp(12));
            t.setCompoundDrawablePadding(dp(14));
            t.setCompoundDrawables(null, null, end, null);
            card.addView(t);
        }
        missing = Boolean.FALSE.equals(ok);
    }

    /** Something that is on or off, with its switch. ok as in a row; tap turns it, or opens the page that does. */
    void toggle(String label, String value, boolean on, Boolean ok, View.OnClickListener tap) {
        line(label, value);
        count(ok);
        next();
        Switch s = new Switch(a);
        s.setTypeface(Look.face(a, R.font.anek));
        s.setTextSize(15);
        s.setTextColor(Look.TEXT);
        s.setLineSpacing(0, 1.08f);
        s.setText(Look.twoLines(a, label, beside(value), Boolean.FALSE.equals(ok) ? Look.AMBER : Look.MUTED));
        s.setChecked(on);
        s.setPadding(dp(16), dp(12), dp(16), dp(12));
        s.setMinHeight(dp(52));
        // A slide of the knob counts like a tap. After a change the list is drawn anew; when the tap only opened a page of
        // Android's, or nothing came of it, the knob goes back to how things stand.
        s.setOnCheckedChangeListener((v, now) -> {
            if (now == on) return;
            v.post(() -> tap.onClick(v));
            v.postDelayed(() -> { if (v.isAttachedToWindow()) v.setChecked(on); }, 1500);
        });
        card.addView(s, new LinearLayout.LayoutParams(-1, -2));
        missing = false;
    }

    /** The switch says "On" and "Off" already. */
    private static String beside(String value) {
        String v = value.replaceFirst("^(?:On|Off)(?: · |$)", "");
        return v.isEmpty() ? "" : Character.toUpperCase(v.charAt(0)) + v.substring(1);
    }

    /** A setting with a few choices: each tap takes the next one. */
    void change(String label, String value, View.OnClickListener tap) {
        line(label, value);
        tapRow(Look.twoLines(a, label, value + " · tap to change"), Look.TEXT, tap);
    }

    /** Small print under a row. Long ones show their beginning, and all of it at a tap. */
    TextView note(String words) {
        TextView t = Look.text(a, words, 13, Look.MUTED);
        t.setPadding(dp(16), dp(card == null || card.getChildCount() == 0 ? 14 : 2), dp(16), dp(12));
        if (words.length() <= LONG) { add(t); return t; }
        t.setMaxLines(LINES);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setPadding(t.getPaddingLeft(), t.getPaddingTop(), t.getPaddingRight(), 0);
        TextView more = Look.strong(a, "More", 13, Look.TEXT);
        more.setPadding(dp(16), dp(4), dp(16), dp(14));
        View.OnClickListener turn = v -> {
            boolean all = t.getMaxLines() == LINES;
            t.setMaxLines(all ? Integer.MAX_VALUE : LINES);
            more.setText(all ? "Less" : "More");
        };
        t.setOnClickListener(turn);
        more.setOnClickListener(turn);
        add(t);
        card.addView(more);
        return t;
    }

    /** Said in full, never shortened. */
    void warning(String words) {
        TextView t = Look.text(a, words, 14, Look.AMBER);
        t.setPadding(dp(16), dp(14), dp(16), dp(12));
        add(t);
    }

    /** After a row that needs a look: the button that puts it right. Else one more thing to do, as a row. */
    void button(String label, View.OnClickListener tap) {
        if (missing && card != null) {
            Button b = Look.button(a, label, tap);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.leftMargin = lp.rightMargin = dp(12);
            lp.bottomMargin = dp(10);
            card.addView(b, lp);
            missing = false;
            return;
        }
        tapRow(label, label.startsWith("Remove") || label.startsWith("Delete") || label.startsWith("Reset") ? Look.BAD : Look.TEXT, tap);
    }

    /** The silver button of a card. */
    void mainButton(String label, View.OnClickListener tap) {
        LinearLayout.LayoutParams lp = Look.wide(0);
        lp.leftMargin = lp.rightMargin = dp(12);
        lp.bottomMargin = dp(10);
        card().addView(Look.main(Look.button(a, label, tap)), lp);
        missing = false;
    }

    /** A view of its own in the open card. */
    void add(View v) { card().addView(v); }

    /** A row made elsewhere, with a line between it and the one above. */
    void choice(View row) { next(); card.addView(row, new LinearLayout.LayoutParams(-1, -2)); missing = false; }

    /** A button as wide as the list, on its own. */
    void alone(String label, View.OnClickListener tap) {
        LinearLayout.LayoutParams lp = Look.wide(dp(20));
        lp.leftMargin = lp.rightMargin = -dp(4);
        into.addView(Look.button(a, label, tap), lp);
        card = null;
    }

    private void tapRow(CharSequence words, int color, View.OnClickListener tap) {
        next();
        card.addView(Look.row(a, words, color, tap), new LinearLayout.LayoutParams(-1, -2));
        missing = false;
    }

    private TextView padded(TextView t) { t.setPadding(dp(4), 0, dp(4), 0); return t; }

    private void line(String label, String value) { report.append(label).append(": ").append(value).append('\n'); }

    private void count(Boolean ok) { if (ok != null) { if (ok) fine++; else toDo++; } }

    private LinearLayout card() { return card != null ? card : newCard(8); }

    private LinearLayout newCard(int top) {
        card = Look.card(a);
        into.addView(card, Look.wide(dp(top)));
        return card;
    }

    /** A line between this and what stands above it in the card. */
    private void next() {
        LinearLayout c = card();
        if (c.getChildCount() > 0 && !(c.getChildAt(c.getChildCount() - 1).getTag() == c)) {
            View l = Look.line(a);
            l.setTag(c);
            c.addView(l);
        }
    }

    private Drawable dot(int color, int size) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        d.setColor(color);
        int by = dp(size - 8) / 2;
        android.graphics.drawable.InsetDrawable in = new android.graphics.drawable.InsetDrawable(d, by);
        in.setBounds(0, 0, dp(size), dp(size));
        return in;
    }

    private int dp(int v) { return Look.dp(a, v); }
}
