package com.growthos.jarvis;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The KALKI look for the app's own screens and floating boxes, the same as the page's (frontend/theme.css): black, steel and
 * silver from the logo, and its red for one thing only, Jarvis being alive (listening, talking, doing a job). Plain buttons,
 * fields, ticks, switches and pop-up boxes get it from res/values/themes.xml; here is what a theme can't give: page tops,
 * cards, headings and marks. {@link WaveView} draws the blades.
 */
final class Look {
    private Look() { }

    /** Three steps of steel on black, and the lines on them. */
    static final int S1 = 0xff0f0f12, S2 = 0xff18181c, S3 = 0xff26262c, LINE = 0xff2b2b32, LINE_STRONG = 0xff45454f;
    static final int TEXT = 0xfff4f4f6, MUTED = 0xffa9a9b4, DIM = 0xff7f7f8b, INK = 0xff0a0a0c;
    /** EMBER = Jarvis is alive. GREEN, AMBER and BAD say how something stands: fine, needs a look, wrong or for good. */
    static final int EMBER = 0xffff4a32, EMBER_DEEP = 0xffcf141b, GREEN = 0xff3dd68c, AMBER = 0xffffb83d, BAD = 0xffff9284;

    static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    /** The app's look for a box drawn over other apps: a service has no theme of its own. */
    static Context over(Context service) { return new ContextThemeWrapper(service, R.style.Theme_Jarvis); }

    // ---------- Words ----------

    static Typeface face(Context c, int font) {
        try { return c.getResources().getFont(font); }
        catch (Resources.NotFoundException e) { ErrorLog.ignored("Look.face", e); return Typeface.DEFAULT; }
    }

    static TextView text(Context c, CharSequence words, int sp, int color) {
        TextView t = new TextView(c);
        t.setTypeface(face(c, R.font.anek));
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setLineSpacing(0, 1.08f);
        t.setText(words);
        return t;
    }

    static TextView strong(Context c, CharSequence words, int sp, int color) {
        TextView t = text(c, words, sp, color);
        t.setTypeface(face(c, R.font.anek_semibold));
        return t;
    }

    /** The wide face of the headings. A screen reader can jump from one to the next. */
    static TextView heading(Context c, CharSequence words, int sp) {
        TextView t = text(c, words, sp, TEXT);
        t.setTypeface(face(c, R.font.anek_wide));
        t.setLineSpacing(0, 1f);
        if (Build.VERSION.SDK_INT >= 28) t.setAccessibilityHeading(true);
        return t;
    }

    /** What a thing is, and small below it how it stands. */
    static CharSequence twoLines(Context c, CharSequence what, CharSequence how) { return twoLines(c, what, how, MUTED); }

    static CharSequence twoLines(Context c, CharSequence what, CharSequence how, int color) {
        SpannableStringBuilder b = new SpannableStringBuilder(what);
        b.setSpan(new StyleSpan(Typeface.BOLD), 0, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (how == null || how.length() == 0) return b;
        int from = b.length();
        b.append("\n").append(how);
        b.setSpan(new ForegroundColorSpan(color), from, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        b.setSpan(new AbsoluteSizeSpan(Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 14, c.getResources().getDisplayMetrics()))), from, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return b;
    }

    // ---------- Grounds ----------

    static GradientDrawable round(Context c, int color, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, radius));
        return g;
    }

    /** A box over another app: dark on any page, with a fine line so it stands out on a dark one too. */
    static GradientDrawable floating(Context c, float radius) {
        GradientDrawable g = round(c, S1, radius);
        g.setStroke(Math.max(1, dp(c, 1)), LINE_STRONG);
        return g;
    }

    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    /** A card: what is pressed inside stays inside its round corners. */
    static LinearLayout card(Context c) {
        LinearLayout l = column(c);
        l.setBackground(round(c, S1, 20));
        l.setClipToOutline(true);
        return l;
    }

    static LinearLayout.LayoutParams wide(int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = top;
        return lp;
    }

    /** A line between two things of a card. */
    static View line(Context c) {
        View v = new View(c);
        v.setBackgroundColor(LINE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(c, 1)));
        lp.leftMargin = lp.rightMargin = dp(c, 16);
        v.setLayoutParams(lp);
        return v;
    }

    /** What a press looks like on a row without a ground of its own. */
    static Drawable press(Context c) {
        TypedValue v = new TypedValue();
        c.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, v, true);
        return c.getDrawable(v.resourceId);
    }

    // ---------- Icons, marks and buttons ----------

    static Drawable icon(Context c, int icon, int color, int size) {
        Drawable d = c.getDrawable(icon).mutate();
        d.setTint(color);
        d.setBounds(0, 0, dp(c, size), dp(c, size));
        return d;
    }

    static ImageView image(Context c, int icon, int color, int size) {
        ImageView v = new ImageView(c);
        v.setImageDrawable(icon(c, icon, color, size));
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(c, size), dp(c, size)));
        return v;
    }

    /** A button with only an icon; says is what a screen reader reads. */
    static ImageButton iconButton(Context c, int icon, String says, View.OnClickListener tap) {
        ImageButton b = new ImageButton(c);
        b.setImageDrawable(icon(c, icon, TEXT, 24));
        TypedValue v = new TypedValue();
        c.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, v, true);
        b.setBackgroundResource(v.resourceId);
        b.setContentDescription(says);
        b.setOnClickListener(tap);
        b.setLayoutParams(new LinearLayout.LayoutParams(dp(c, 48), dp(c, 48)));
        return b;
    }

    static Button button(Context c, String label, View.OnClickListener tap) {
        Button b = new Button(c);
        b.setText(label);
        b.setOnClickListener(tap);
        return b;
    }

    /** The one main thing of a screen is silver. */
    static Button main(Button b) {
        ground(b, R.drawable.button_silver);
        b.setTextColor(b.getContext().getColorStateList(R.color.on_silver));
        return b;
    }

    /** A new ground without losing the room around the words. */
    static void ground(View v, int drawable) {
        int l = v.getPaddingLeft(), t = v.getPaddingTop(), r = v.getPaddingRight(), b = v.getPaddingBottom();
        v.setBackgroundResource(drawable);
        v.setPadding(l, t, r, b);
    }

    /** One line of a card that does something: its words, and an arrow. */
    static Button row(Context c, CharSequence words, int color, View.OnClickListener tap) {
        Button b = button(c, "", tap);
        b.setTypeface(face(c, words instanceof Spanned ? R.font.anek : R.font.anek_semibold));
        b.setText(words);
        b.setTextColor(color);
        b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        b.setBackground(press(c));
        b.setMinHeight(dp(c, 52));
        b.setPadding(dp(c, 16), dp(c, 10), dp(c, 14), dp(c, 10));
        b.setCompoundDrawablePadding(dp(c, 12));
        b.setCompoundDrawables(null, null, icon(c, R.drawable.ic_next, DIM, 18), null);
        return b;
    }

    /** One of a row of tools: its icon above its name. */
    static Button tool(Button b, int icon) {
        Context c = b.getContext();
        b.setCompoundDrawables(null, icon(c, icon, TEXT, 22), null, null);
        b.setCompoundDrawablePadding(dp(c, 4));
        b.setCompoundDrawableTintList(c.getColorStateList(R.color.on_steel));
        b.setTextSize(13);
        b.setPadding(dp(c, 6), dp(c, 12), dp(c, 6), dp(c, 10));
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        return b;
    }

    /** A dot and a word or two on how something stands. */
    static TextView pill(Context c, String words, int color) {
        TextView t = strong(c, words, 13, color);
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(color);
        dot.setBounds(0, 0, dp(c, 7), dp(c, 7));
        t.setCompoundDrawables(dot, null, null, null);
        t.setCompoundDrawablePadding(dp(c, 7));
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setSingleLine(true);
        t.setBackground(round(c, S3, 14));
        t.setPadding(dp(c, 11), dp(c, 4), dp(c, 12), dp(c, 4));
        return t;
    }

    /** A button over another app: Stop, Continue. */
    static TextView floatingButton(Context service, String label, GradientDrawable ground, int color) {
        TextView t = strong(service, label, 14, color);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setMinHeight(dp(service, 44));
        t.setMaxWidth(dp(service, 260));
        t.setPadding(dp(service, 16), dp(service, 8), dp(service, 18), dp(service, 8));
        ground.setCornerRadius(dp(service, 22));
        ground.setStroke(Math.max(1, dp(service, 1)), 0x4dffffff); // seen on a page of its own colour too
        t.setBackground(ground);
        return t;
    }

    /** A number on something of another app: white on black with a light edge, so it is read on any page. */
    static TextView number(Context service, int n, int sp) {
        TextView t = strong(service, String.valueOf(n), sp, TEXT);
        int side = dp(service, sp * .42f);
        t.setPadding(side, dp(service, 1), side, dp(service, 1));
        GradientDrawable g = round(service, S1, sp * .5f);
        g.setStroke(Math.max(1, dp(service, 1)), 0xccffffff);
        t.setBackground(g);
        return t;
    }

    /** A button's name, and small below it what goes on. */
    static CharSequence small(String name, String what) {
        SpannableStringBuilder b = new SpannableStringBuilder(name).append("\n").append(what);
        b.setSpan(new android.text.style.RelativeSizeSpan(.86f), name.length(), b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return b;
    }

    // ---------- Pages ----------

    /** A screen on black with the way back and its name on top. */
    static LinearLayout page(Activity a, String title) {
        LinearLayout all = column(a);
        all.setBackgroundColor(Color.BLACK);
        LinearLayout top = new LinearLayout(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(a, 8), dp(a, 8), dp(a, 20), dp(a, 8));
        top.addView(iconButton(a, R.drawable.ic_back, "Back", v -> a.finish()));
        TextView name = heading(a, title, 20);
        name.setPadding(dp(a, 6), 0, 0, 0);
        top.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        all.addView(top);
        clearOfBars(all);
        return all;
    }

    /** The name on top of a page, for one that changes. */
    static TextView title(LinearLayout page) { return (TextView) ((LinearLayout) page.getChildAt(0)).getChildAt(1); }

    /** Android 15 can draw apps behind the system bars: keep clear of them. */
    static void clearOfBars(View v) {
        v.setOnApplyWindowInsetsListener((x, in) -> {
            x.setPadding(in.getSystemWindowInsetLeft(), in.getSystemWindowInsetTop(), in.getSystemWindowInsetRight(), in.getSystemWindowInsetBottom());
            return in.consumeSystemWindowInsets();
        });
    }

    /** The lines of a pop-up list. "✓ " before one marks the one in use; what follows " · " or stands in brackets goes small below its name. */
    static android.widget.ListAdapter choices(Context c, String[] lines) {
        return new android.widget.ArrayAdapter<String>(c, 0, lines) {
            @Override public View getView(int at, View old, android.view.ViewGroup list) {
                String line = getItem(at);
                boolean now = line.startsWith("✓ ");
                String[] s = (now ? line.substring(2) : line).split(" · |\\s+\\((?=[^()]*\\)$)", 2);
                String small = s.length < 2 ? "" : s[1].endsWith(")") && !s[1].contains("(") ? s[1].substring(0, s[1].length() - 1) : s[1];
                TextView t = old instanceof TextView ? (TextView) old : text(c, "", 16, TEXT);
                t.setText(twoLines(c, s[0], small.isEmpty() ? "" : Character.toUpperCase(small.charAt(0)) + small.substring(1)));
                t.setMinHeight(dp(c, 56));
                t.setGravity(Gravity.CENTER_VERTICAL);
                t.setPadding(dp(c, 24), dp(c, 8), dp(c, 22), dp(c, 8));
                t.setCompoundDrawablePadding(dp(c, 12));
                t.setCompoundDrawables(null, null, now ? icon(c, R.drawable.ic_check, TEXT, 22) : null, null);
                t.setContentDescription(now ? line.substring(2) + ", in use" : null);
                return t;
            }
        };
    }

    /** A field in a pop-up box stands clear of its edges. */
    static View inBox(View field) {
        Context c = field.getContext();
        FrameLayout f = new FrameLayout(c);
        f.setPadding(dp(c, 24), dp(c, 12), dp(c, 24), dp(c, 4));
        f.addView(field, new FrameLayout.LayoutParams(-1, -2));
        return f;
    }
}
