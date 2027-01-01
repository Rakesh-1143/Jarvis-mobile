package com.growthos.jarvis;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Toast;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Jarvis setup → Google Sheets: the steps that connect the owner's own sheet helper once, and the sheets he gave Jarvis.
 * A link shared to KALKI (a sheet's, or the helper's) opens this page too and is taken at once.
 */
public final class SheetSetupActivity extends Activity {
    /** The same steps with a button that copies the script, on KALKI's own site. */
    private static final String HELP = "https://rakesh-1143.github.io/Jarvis-mobile/sheet.html";
    private static final String EXTRA_TEXT = "text", EXTRA_SUBJECT = "subject";
    private final Handler ui = new Handler(Looper.getMainLooper());
    private SetupList rows;
    /** What is being done or came of it, on top of the page; good: null while it is under way. */
    private String status = "";
    private Boolean good;

    static Intent intent(Context c, String shared) { return new Intent(c, SheetSetupActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(EXTRA_TEXT, shared); }

    /** True when the shared words hold a link for this page, which then opens. */
    static boolean takes(Activity a, CharSequence text, CharSequence subject) {
        String t = text == null ? "" : text.toString();
        if (SheetBook.sheetIn(t) == null && SheetBook.helperIn(t) == null) return false;
        a.startActivity(intent(a, t).putExtra(EXTRA_SUBJECT, subject == null ? "" : subject.toString()));
        return true;
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        LinearLayout list = Look.column(this);
        list.setPadding(Look.dp(this, 16), Look.dp(this, 4), Look.dp(this, 16), Look.dp(this, 28));
        scroll.addView(list);
        rows = new SetupList(this, scroll, list, getSharedPreferences(AssistantSetupActivity.SETUP_PREFS, MODE_PRIVATE));
        LinearLayout page = Look.page(this, "Google Sheets");
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(page);
        if (state == null) shared(getIntent());
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); shared(i); }
    @Override protected void onResume() { super.onResume(); render(); }

    private void shared(Intent i) {
        String text = i.getStringExtra(EXTRA_TEXT);
        if (text == null) return;
        if (SheetBook.helperIn(text) != null) connect(text); else addSheet(text, i.getStringExtra(EXTRA_SUBJECT));
    }

    private void render() {
        rows.begin("Google Sheets");
        boolean on = SheetBook.connected(this);
        List<SheetBook.Sheet> sheets = SheetBook.all(this);
        if (!status.isEmpty()) row(good == null ? "Working" : good ? "Done" : "Not yet", status, good);

        rows.section("Your sheets");
        if (sheets.isEmpty()) rows.note("None yet. In Google Sheets open a sheet, tap Share, then Copy link, and add it here. You can also share the link to KALKI, or copy it and say \"add this sheet\".");
        for (SheetBook.Sheet s : sheets) {
            List<SheetAnswer.Column> open = SheetBook.open(s.columns);
            rows.change(s.name.isEmpty() ? s.title.isEmpty() ? "Sheet" : s.title : s.name, open.isEmpty() ? (on ? "Columns not read yet" : "Can be opened; connect below to write in it") : "Jarvis fills " + SheetBook.names(open, 6) + (s.tab.isEmpty() ? "" : " · tab " + s.tab), v -> sheetMenu(s));
        }
        rows.button("Add a sheet", v -> askSheet());

        rows.section("Writing in your sheets");
        row("Sheet helper", on ? "Connected · a small script in your own Google account writes for Jarvis" : "Not connected · needed once, about 5 minutes, easiest on a computer", on);
        if (!on) {
            rows.note("1. On a computer open " + HELP.substring(8) + ". It shows these steps and has the script.\n2. Open script.google.com, press New project, delete what is there, paste the script and save.\n"
                    + "3. Press Deploy, New deployment, the gear, Web app. Execute as: Me. Who has access: Anyone. Press Deploy.\n"
                    + "4. Press Authorize access and choose your account. If Google says it hasn't checked the app, press Advanced, then Go to your project: it is your own script.\n"
                    + "5. Copy the Web app URL (it ends in /exec), send it to this phone, and paste it here or share it to KALKI.");
            rows.mainButton("Send that page to my computer", v -> send());
            rows.button("Copy the script", v -> copy());
            rows.button("Open script.google.com", v -> open("https://script.google.com/home/projects/create"));
        }
        rows.button(on ? "Paste a new web app address" : "Paste the web app address", v -> askHelper());
        if (on) {
            rows.button("Test it", v -> hello());
            rows.button("Copy the script", v -> copy());
            rows.button("Disconnect", v -> new AlertDialog.Builder(this).setMessage("Jarvis will stop writing in your sheets. To remove the script from Google too, open script.google.com, Deploy, Manage deployments, Archive.")
                    .setPositiveButton("Disconnect", (d, w) -> { SheetBook.disconnect(this); tell("Disconnected.", true); }).setNegativeButton("Cancel", null).show());
        }
        rows.note("Who has access is Anyone because the phone is not a browser signed in to Google. Only this phone's secret key is accepted, and the script can only work with your Google Sheets. Don't share the web app address.");
        int wait = SheetOutbox.waiting(this);
        if (wait > 0) { row("Waiting for the internet", wait + (wait == 1 ? " thing" : " things") + " to write", null); rows.button("Try now", v -> SheetOutbox.soon(this)); }

        rows.section("Say it");
        rows.note("\"Open the sheet\" · \"Fill the sheet\" · \"Add sales 5000 to my sheet\" · \"Change sales to 6000 in the sheet\" · \"What's in my sheet today\" · \"Undo the sheet\" · \"Use the January tab in the sheet\"");
        for (JSONObject r : SheetReminder.all(this)) row("Reminder", "Jarvis asks you to fill " + SheetReminder.line(this, r), true);
        if (SheetReminder.all(this).isEmpty()) rows.note("For a reminder say \"remind me to fill the sheet every day at 9 PM\". Jarvis then asks what to write.");
    }

    private void row(String name, String how, Boolean ok) { rows.row(name, how, how, ok); }
    private void tell(String words, Boolean ok) { status = words; good = ok; render(); }

    // ---------- the helper ----------

    private String script() {
        try (InputStream in = getAssets().open("jarvis-sheet.gs")) {
            java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) b.write(buf, 0, n);
            return new String(b.toByteArray(), StandardCharsets.UTF_8);
        } catch (java.io.IOException e) { ErrorLog.ignored("SheetSetup.script", e); return ""; }
    }

    private void copy() {
        ClipboardManager cb = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cb != null) cb.setPrimaryClip(ClipData.newPlainText("KALKI sheet helper", script()));
        Toast.makeText(this, "Script copied", Toast.LENGTH_SHORT).show();
    }

    /** The help page's link, to open on the computer. */
    private void send() {
        open(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "Connect Google Sheets to KALKI").putExtra(Intent.EXTRA_TEXT, HELP), "Send it to yourself"));
    }

    private void open(String url) { open(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
    private void open(Intent i) { try { startActivity(i); } catch (ActivityNotFoundException e) { Toast.makeText(this, "No app on this phone can open that", Toast.LENGTH_LONG).show(); } }

    private void askHelper() {
        SetupBox box = new SetupBox(this).say("Paste the Web app URL from Google's Deploy page.").field("https://script.google.com/macros/s/…/exec", false);
        String copied = clip();
        if (SheetBook.helperIn(copied) != null) box.fill(SheetBook.helperIn(copied));
        box.show("Sheet helper", "Connect", typed -> {
            if (SheetBook.helperIn(typed) == null) return SheetBook.wrongHelper(typed) ? "That is another page of the script. Use the Web app URL: it ends in /exec." : "Paste the whole address. It starts with https://script.google.com and ends in /exec.";
            connect(typed);
            return null;
        });
    }

    private String clip() {
        ClipboardManager cb = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        ClipData d = cb == null || !cb.hasPrimaryClip() ? null : cb.getPrimaryClip();
        return d == null || d.getItemCount() == 0 || d.getItemAt(0).getText() == null ? "" : d.getItemAt(0).getText().toString();
    }

    /** Saved only once the helper answered this phone. */
    private void connect(String text) {
        String address = SheetBook.helperIn(text), key = SheetBook.key(this);
        job("Connecting to your sheet helper…", () -> SheetLink.send(address, key, SheetLink.ask("hello", null)), r -> {
            if (!r.optBoolean("ok")) { tell(plain(SheetLink.refused(r, "sheet")), false); return; }
            SheetBook.connect(this, address, key);
            List<SheetBook.Sheet> all = SheetBook.all(this);
            if (all.isEmpty()) tell("Connected. Now add a sheet.", true); else look(all.get(0), "Connected. ");
        });
    }

    private void hello() { job("Asking your sheet helper…", () -> SheetLink.send(this, SheetLink.ask("hello", null)), r -> tell(r.optBoolean("ok") ? "Your sheet helper answers." : plain(SheetLink.refused(r, "sheet")), r.optBoolean("ok"))); }

    // ---------- the sheets ----------

    private void askSheet() {
        SetupBox box = new SetupBox(this).say("In Google Sheets open the sheet, tap Share, then Copy link, and paste it here.").field("https://docs.google.com/spreadsheets/d/…", false);
        if (SheetBook.sheetIn(clip()) != null) box.fill(clip().trim());
        box.show("Add a sheet", "Add", typed -> {
            if (SheetBook.sheetIn(typed) == null) return "That is not the link of a Google Sheet. It starts with https://docs.google.com/spreadsheets.";
            addSheet(typed, "");
            return null;
        });
    }

    private void addSheet(String text, String subject) {
        String id = SheetBook.sheetIn(text);
        SheetBook.Sheet had = SheetBook.byId(this, id), s = had != null ? had : new SheetBook.Sheet(id);
        if (had == null) s.name = SheetBook.nameFrom(subject, SheetBook.all(this).size());
        SheetBook.used(this, s);
        if (!SheetBook.connected(this)) { tell("Added. Say \"open the sheet\" to open it. Connect the helper below so Jarvis can write in it.", true); return; }
        look(s, "Added. ");
    }

    /** Reads the sheet's title and columns. */
    private void look(SheetBook.Sheet s, String before) {
        job(before + "Reading the sheet…", () -> SheetLink.send(this, SheetLink.ask("info", s)), r -> {
            if (!r.optBoolean("ok")) { tell(before + plain(SheetLink.refused(r, s.said())), false); return; }
            SheetBook.learned(this, s, r);
            List<SheetAnswer.Column> open = SheetBook.open(s.columns);
            tell(before + (open.isEmpty() ? "This sheet has no columns to fill yet: write their names in its first row." : "Jarvis can fill " + SheetBook.names(open, 8) + ". Say \"fill the sheet\"."), !open.isEmpty());
        });
    }

    private void sheetMenu(SheetBook.Sheet s) {
        String[] what = {"Open it", "Read its columns again", "Change its name", "Forget it"};
        new AlertDialog.Builder(this).setTitle(s.name.isEmpty() ? s.title : s.name).setAdapter(Look.choices(this, what), (d, i) -> {
            if (i == 0) open(s.url());
            else if (i == 1) { if (SheetBook.connected(this)) look(s, ""); else tell("Connect the helper first.", false); }
            else if (i == 2) new SetupBox(this).say("What do you call this sheet?").field("for example Sales", false).fill(s.name.isEmpty() ? s.title : s.name).show("Name", "Save", n -> {
                if (SheetBook.plain(n).isEmpty() || n.length() > 40) return "Type a short name, for example Sales.";
                s.name = n.trim(); SheetBook.put(this, s); render(); return null;
            });
            else new AlertDialog.Builder(this).setMessage("Jarvis forgets this sheet and its reminder. The sheet itself stays in your Google Drive.").setPositiveButton("Forget", (x, w) -> { SheetBook.remove(this, s.id); render(); }).setNegativeButton("Cancel", null).show();
        }).setNegativeButton("Cancel", null).show();
    }

    // ---------- off the main thread ----------

    private interface Ask { JSONObject get() throws java.io.IOException, JSONException; }

    private void job(String while_, Ask work, java.util.function.Consumer<JSONObject> then) {
        tell(while_, null);
        new Thread(() -> {
            JSONObject r = null; Exception bad = null;
            try { r = work.get(); } catch (java.io.IOException | JSONException | RuntimeException e) { ErrorLog.ignored("SheetSetup.job", e); bad = e; }
            final JSONObject got = r; final Exception why = bad;
            ui.post(() -> { if (isFinishing() || isDestroyed()) return; if (got != null) then.accept(got); else tell(plain(SheetLink.why(why)), false); });
        }, "jarvis-sheet-setup").start();
    }

    /** On the screen without "Boss,". */
    private static String plain(String words) { String w = words.replaceFirst("^Boss, ", ""); return w.isEmpty() ? w : Character.toUpperCase(w.charAt(0)) + w.substring(1); }
}
