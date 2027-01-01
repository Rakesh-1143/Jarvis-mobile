package com.growthos.jarvis;

import android.content.Intent;
import android.net.Uri;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * "Open the sheet", "fill the sheet", "change sales to 6000 in my sheet": carries out what {@link SheetWords} understood.
 * Filling: Jarvis asks what to write (or takes what was said with it), puts each value in its column of today's row through the
 * owner's own sheet helper ({@link SheetLink}), and says what stands in the sheet then. A cell that already holds something is
 * never written over without a yes. Without internet the words are kept and written later ({@link SheetOutbox}).
 * Runs on the service's main thread; the helper is asked on a second one.
 */
final class SheetJobs {
    /** One job (an answer after the limit is still waited for by the outbox, with the same job id). */
    private static final long LIMIT_MS = 45_000;
    /** "The sheet" means the one used in the last half hour, when there are several. */
    private static final long JUST_USED_MS = 30 * 60_000L;
    private static final int MOST_ASKED = 12;

    static final String GIVE = "Boss, give me the sheet first. In Google Sheets open it, tap Share, then Copy link, and say: add this sheet. Or share the link to KALKI.";
    static final String CONNECT = "Boss, to write in your sheets I need your Google sheet helper once. It takes about five minutes, best on a computer. Opening the steps.";
    private static final String LOCKED = "Boss, please unlock your phone first. I don't do that on the lock screen.";

    private final WakeWordService s;
    private final String heard;
    private final Runnable done;

    private SheetJobs(WakeWordService s, String heard, Runnable done) { this.s = s; this.heard = heard; this.done = done; }

    /** payload: "kind|name|words"; name "#id" is one exact sheet (the reminder's). */
    static void run(WakeWordService s, String heard, String payload, Runnable done) { new SheetJobs(s, heard, done).run(payload); }

    private void run(String payload) {
        String[] p = (payload + "||").split("\\|", -1);
        String kind = p[0], name = p[1], words = p[2];
        if (s.phoneLocked() && Pattern.matches("open|read|set|undo|list|use|forget|give|tab|setup", kind)) { said("refused on the lock screen", LOCKED); return; }
        switch (kind) {
            case "open": pick(name, this::open); return;
            case "fill": case "due": case "new": case "set":
                if (s.quietRun && words.isEmpty()) { s.remember(heard, "sheet: too quiet to ask"); done.run(); return; } // the notification asks instead
                pick(name, sheet -> start(kind, sheet, words)); return;
            case "read": pick(name, sheet -> read(sheet, words)); return;
            case "undo": pick(name, this::undo); return;
            case "list": list(); return;
            case "use": pick(name, sheet -> { SheetBook.used(s, sheet); said("uses " + sheet.said(), "Okay Boss, the " + sheet.said() + "."); }); return;
            case "forget": pick(name, this::forget); return;
            case "nodelete": said("does not delete sheets", "Boss, I don't delete sheets. Open it and delete it yourself, or say: forget the sheet, and only I forget it."); return;
            case "give": give(); return;
            case "tab": pick(name, sheet -> tab(sheet, words)); return;
            case "setup": page("sheet setup", "Opening Google Sheets in Jarvis setup, Boss."); return;
            case "remind": remind(name, words); return;
            case "remindoff": remindOff(name); return;
            case "remindwhen": said("sheet reminder times", SheetReminder.when(s)); return;
            default: said("unknown sheet job " + kind, EverydayJobs.ROUND12_SORRY);
        }
    }

    private void said(String log, String words) { s.remember(heard, log); s.say(words, done); }

    /** Says it, then shows the setup page (on a locked phone only the words). */
    private void page(String log, String words) {
        s.remember(heard, log);
        if (s.phoneLocked()) { s.say(words.replace("Opening the steps.", "Say: connect google sheets, when the phone is unlocked."), done); return; }
        s.say(words, () -> { AppOpener.open(s, SheetSetupActivity.intent(s, null)); done.run(); });
    }

    /** Asks and hands over what was heard. Nothing heard: asked once more, then it ends; "stop" ends it too. */
    private void ask(String question, Consumer<List<String>> then) { ask(question, then, false); }
    private void ask(String question, Consumer<List<String>> then, boolean again) {
        s.say(question, () -> s.listen(r -> {
            List<String> heardNow = new ArrayList<>();
            if (r != null) for (String g : r) if (g != null && !g.trim().isEmpty()) heardNow.add(g.trim());
            if (heardNow.isEmpty()) {
                if (!again) { ask("I didn't hear you, Boss. " + question, then, true); return; }
                said("sheet: nothing heard", "Okay Boss, nothing written. Say fill the sheet when you're ready.");
                return;
            }
            if (SheetAnswer.stop(heardNow.get(0))) { said("sheet: stopped", "Okay Boss, nothing written."); return; }
            then.accept(heardNow);
        }));
    }

    private static boolean yes(List<String> r) { for (String g : r) if (VoiceCommand.isYes(g)) return true; return false; }

    // ---------- which sheet ----------

    private void pick(String said, Consumer<SheetBook.Sheet> then) {
        List<SheetBook.Sheet> all = SheetBook.all(s);
        if (all.isEmpty()) { said("no sheet given yet", GIVE); return; }
        if (said.startsWith("#")) for (SheetBook.Sheet x : all) if (x.id.equals(said.substring(1))) { then.accept(x); return; }
        final String name = said.startsWith("#") ? "" : said;
        List<SheetBook.Sheet> hits = name.isEmpty() ? all : SheetBook.called(all, name);
        if (hits.size() == 1) { then.accept(hits.get(0)); return; }
        if (hits.isEmpty()) {
            if (all.size() > 1) { which("Boss, I don't have a sheet called " + name + ". Which one: " + names(all, " or ") + "?", all, then); return; }
            ask("Boss, I don't have a sheet called " + name + ", only the " + all.get(0).said() + ". Use that?", r -> {
                if (yes(r)) then.accept(all.get(0)); else said("no sheet called " + name, "Okay Boss. " + GIVE.substring(6));
            });
            return;
        }
        if (name.isEmpty()) {
            SheetBook.Sheet last = Collections.max(all, java.util.Comparator.comparingLong(x -> x.used));
            if (System.currentTimeMillis() - last.used < JUST_USED_MS) { then.accept(last); return; }
        }
        which("Which sheet, Boss? " + names(hits, " or ") + "?", hits, then);
    }

    private void which(String question, List<SheetBook.Sheet> from, Consumer<SheetBook.Sheet> then) {
        ask(question, r -> {
            for (String g : r) {
                List<SheetBook.Sheet> hit = SheetBook.called(from, g);
                int n = hit.size() == 1 ? 0 : order(g);
                if (hit.size() == 1) { then.accept(hit.get(0)); return; }
                if (n >= 1 && n <= from.size()) { then.accept(from.get(n - 1)); return; }
            }
            said("sheet not clear", "Boss, I didn't catch which one, so I did nothing. You have " + names(from, " and ") + ".");
        });
    }

    /** "The second one" → 2, else 0. */
    private static int order(String said) {
        String[] w = {"first", "second", "third", "fourth", "fifth"};
        for (int i = 0; i < w.length; i++) if (Pattern.matches("(?:the )?" + w[i] + "(?: one| sheet)?", said.toLowerCase(java.util.Locale.ROOT).trim())) return i + 1;
        return 0;
    }

    private static String names(List<SheetBook.Sheet> all, String last) {
        List<String> n = new ArrayList<>();
        for (SheetBook.Sheet x : all) n.add(x.name.isEmpty() ? x.title.isEmpty() ? "the one with no name" : x.title : x.name);
        if (n.size() > 6) { int more = n.size() - 5; n = new ArrayList<>(n.subList(0, 5)); n.add(more + " more"); }
        return n.size() == 1 ? n.get(0) : String.join(", ", n.subList(0, n.size() - 1)) + last + n.get(n.size() - 1);
    }

    // ---------- open, list, forget, give ----------

    private void open(SheetBook.Sheet sheet) {
        SheetBook.used(s, sheet);
        s.remember(heard, "opened the " + sheet.said());
        QuickAct.open(s, "Opening the " + sheet.said() + ", Boss.", new Intent(Intent.ACTION_VIEW, Uri.parse(sheet.url())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    private void list() {
        List<SheetBook.Sheet> all = SheetBook.all(s);
        said("listed " + all.size() + " sheets", all.isEmpty() ? GIVE : "Boss, I have " + (all.size() == 1 ? "one sheet: " : all.size() + " sheets: ") + names(all, " and ") + "." + (SheetBook.connected(s) ? "" : " I can open " + (all.size() == 1 ? "it" : "them") + ". To write, say: connect google sheets."));
    }

    private void forget(SheetBook.Sheet sheet) {
        ask("Should I forget the " + sheet.said() + ", Boss? The sheet itself stays in your Google Drive.", r -> {
            if (!yes(r)) { said("kept the " + sheet.said(), "Okay Boss, I'll keep it."); return; }
            SheetBook.remove(s, sheet.id);
            said("forgot the " + sheet.said(), "Done Boss. I've forgotten it, and its reminder.");
        });
    }

    /** "Add this sheet": the link copied just now, or the one shown on the screen. */
    private void give() {
        String id = SheetBook.sheetIn(ScreenGestures.freshCopy());
        if (id == null && WhatsAppSender.running()) id = SheetBook.sheetIn(String.join(" ", ScreenGestures.shownText()));
        if (id == null) { said("no sheet link copied", "Boss, I don't see a sheet link. In Google Sheets tap Share, then Copy link, and say add this sheet again. Or share the link to KALKI."); return; }
        SheetBook.Sheet had = SheetBook.byId(s, id), sheet = had != null ? had : new SheetBook.Sheet(id);
        if (had == null) sheet.name = SheetBook.nameFrom("", SheetBook.all(s).size());
        SheetBook.used(s, sheet);
        if (!SheetBook.connected(s)) { said("sheet added, no helper yet", "Got it, Boss. I can open it now. To write in it, say: connect google sheets."); return; }
        info(sheet, r -> said("sheet added", "Got the " + sheet.said() + ", Boss. " + columnWords(sheet) + " Say: fill the sheet."));
    }

    private static String columnWords(SheetBook.Sheet sheet) {
        List<SheetAnswer.Column> open = SheetBook.open(sheet.columns);
        return open.isEmpty() ? "It has no columns for me to fill yet." : "I can fill " + SheetBook.names(open, 8) + ".";
    }

    // ---------- asking the helper ----------

    /** Sends one job and hands over its answer, or what went wrong (null, null = too slow). Only while this turn still runs. */
    private void net(JSONObject ask, BiConsumer<JSONObject, Exception> then) {
        final JSONObject[] got = new JSONObject[1];
        final Exception[] bad = new Exception[1];
        s.updateNotification("Working in your sheet…", false);
        NetAnswer.ask(s, "jarvis-sheet", LIMIT_MS, () -> {
            try { got[0] = SheetLink.send(s, ask); return "ok"; }
            catch (java.io.IOException | JSONException | RuntimeException e) { ErrorLog.ignored("SheetJobs.net", e); bad[0] = e; return "failed"; }
        }, w -> then.accept(w == null ? null : got[0], w == null ? null : bad[0]));
    }

    private void failed(Exception e) { said("sheet failed: " + (e == null ? "too slow" : e.getMessage()), e == null ? NetAnswer.TOO_SLOW : SheetLink.why(e)); }
    private void refused(JSONObject r, SheetBook.Sheet sheet) { said("sheet helper said " + r.optString("error"), SheetLink.refused(r, sheet.said())); }

    /** The sheet's title and columns as they are now. */
    private void info(SheetBook.Sheet sheet, Consumer<JSONObject> then) {
        JSONObject ask;
        try { ask = SheetLink.ask("info", sheet); } catch (JSONException e) { failed(e); return; }
        net(ask, (r, e) -> {
            if (r == null) { failed(e); return; }
            if (!r.optBoolean("ok")) { refused(r, sheet); return; }
            SheetBook.learned(s, sheet, r);
            then.accept(r);
        });
    }

    /** The same while the owner is being asked: his answer is then read with the newest columns. */
    private void infoMeanwhile(SheetBook.Sheet sheet) {
        new Thread(() -> {
            try {
                JSONObject r = SheetLink.send(s, SheetLink.ask("info", sheet));
                if (r.optBoolean("ok")) s.main.post(() -> SheetBook.learned(s, sheet, r));
            } catch (java.io.IOException | JSONException | RuntimeException e) { ErrorLog.ignored("SheetJobs.meanwhile", e); }
        }, "jarvis-sheet-look").start();
    }

    // ---------- filling ----------

    private void start(String kind, SheetBook.Sheet sheet, String words) {
        if (SheetBook.helper(s) == null) { page("no sheet helper yet", CONNECT); return; }
        SheetBook.used(s, sheet);
        if (SheetBook.open(sheet.columns).isEmpty()) { info(sheet, r -> { if (SheetBook.open(sheet.columns).isEmpty()) said("no columns to fill", "Boss, the " + sheet.said() + " has no columns for me to fill. Write the column names in its first row."); else with(kind, sheet, words, true); }); return; }
        with(kind, sheet, words, false);
    }

    /** fresh: the columns were just read. */
    private void with(String kind, SheetBook.Sheet sheet, String words, boolean fresh) {
        if (words.isEmpty()) { if (!fresh) infoMeanwhile(sheet); question(kind, sheet, kind.equals("due") ? "Boss, time to fill the " + sheet.said() + ". " : ""); return; }
        Map<String, Object> values = values(kind, Collections.singletonList(words), sheet);
        if (!values.isEmpty()) { write(kind, sheet, values, false, fresh); return; }
        if (!fresh) { info(sheet, r -> with(kind, sheet, words, true)); return; } // perhaps a new column
        question(kind, sheet, "I'm not sure which column you mean, Boss. ");
    }

    private static Map<String, Object> values(String kind, List<String> guesses, SheetBook.Sheet sheet) {
        List<SheetAnswer.Column> open = SheetBook.open(sheet.columns);
        return kind.equals("set") && guesses.size() == 1 ? SheetAnswer.fixed(guesses.get(0), open) : SheetAnswer.match(guesses, open);
    }

    private void question(String kind, SheetBook.Sheet sheet, String before) {
        List<SheetAnswer.Column> open = SheetBook.open(sheet.columns);
        String q = kind.equals("set") ? "What should I change? Say the column and the new value." : open.size() == 1 ? "What should I write for " + open.get(0).name + "?"
                : "What should I write? " + cap(SheetBook.names(open, 8)) + ".";
        ask(before + q, r -> {
            if (SheetAnswer.skip(r.get(0)) || VoiceCommand.isNo(r.get(0)) && r.get(0).trim().indexOf(' ') < 0) { said("sheet: not now", "Okay Boss, nothing written."); return; }
            Map<String, Object> values = values(kind, r, sheet);
            if (!values.isEmpty()) write(kind, sheet, values, false, true);
            else if (kind.equals("set")) said("sheet change not clear: " + r.get(0), "Boss, I didn't catch the column, so I changed nothing. Say it like: change " + open.get(0).name + " to 500 in the sheet.");
            else oneByOne(kind, sheet, open, 0, new LinkedHashMap<>(), open.size() == 1 ? "I didn't get that, Boss. " : "Let's do them one by one. Say skip to leave one empty. ", false);
        });
    }

    /** Each column asked alone: the sure way when one sentence wasn't clear. */
    private void oneByOne(String kind, SheetBook.Sheet sheet, List<SheetAnswer.Column> open, int i, Map<String, Object> got, String before, boolean again) {
        if (i >= Math.min(open.size(), MOST_ASKED)) {
            if (got.isEmpty()) said("sheet: nothing to write", "Okay Boss, nothing written."); else write(kind, sheet, got, false, true);
            return;
        }
        SheetAnswer.Column c = open.get(i);
        String choices = c.choices != null && !c.choices.isEmpty() && c.choices.size() <= 5 ? " " + cap(String.join(", ", c.choices)) + "." : "check".equals(c.kind) ? " Yes or no." : "";
        s.say(before + c.name + "?" + choices, () -> s.listen(r -> {
            String first = r == null || r.isEmpty() || r.get(0) == null ? "" : r.get(0).trim();
            if (SheetAnswer.stop(first)) { oneByOne(kind, sheet, open, open.size(), got, "", false); return; } // what was said so far is written
            Object v = null;
            if (!first.isEmpty() && !SheetAnswer.skip(first)) {
                // "expenses 1200" for "Expenses?": the name said with it isn't part of the value.
                Map<String, Object> named = SheetAnswer.match(r, Collections.singletonList(c));
                v = named.containsKey(c.name) ? named.get(c.name) : SheetAnswer.value(first, c);
                if (v == null && !again) { oneByOne(kind, sheet, open, i, got, "Sorry Boss, once more. ", true); return; }
            } else if (first.isEmpty() && !again) { oneByOne(kind, sheet, open, i, got, "I didn't hear you. ", true); return; }
            if (v != null) got.put(c.name, v);
            oneByOne(kind, sheet, open, i + 1, got, v == null && !first.isEmpty() && !SheetAnswer.skip(first) ? "I left " + c.name + " empty. " : "", false);
        }));
    }

    private void write(String kind, SheetBook.Sheet sheet, Map<String, Object> values, boolean replace, boolean fresh) {
        final JSONObject ask;
        try { ask = SheetLink.ask(kind.equals("new") || kind.equals("set") ? kind : "fill", sheet).put("values", new JSONObject(values)).put("replace", replace); }
        catch (JSONException e) { failed(e); return; }
        net(ask, (r, e) -> {
            if (r == null && (e == null || SheetLink.later(e))) {
                SheetOutbox.keep(s, ask, sheet.said());
                said("sheet: kept for later" + (e == null ? " (slow)" : " (" + e.getMessage() + ")"), "Boss, I can't reach Google right now. I've kept " + SheetAnswer.words(values) + " and will write it by myself as soon as I can.");
                return;
            }
            if (r == null) { failed(e); return; }
            if (r.optBoolean("ok")) {
                SheetReminder.filled(s, sheet.id);
                s.remember(heard, "sheet written: row " + r.optInt("row"));
                s.say(doneWords(r, sheet.said(), kind.equals("new")), done);
                SheetOutbox.soon(s);
                return;
            }
            String why = r.optString("error");
            if (why.equals("conflict")) { conflict(sheet, values, r.optJSONObject("old")); return; }
            if (why.equals("no_column") && !fresh) { info(sheet, x -> question(kind, sheet, "The columns have changed, Boss. ")); return; }
            refused(r, sheet);
        });
    }

    /** Today's row already has something else there: the owner decides. */
    private void conflict(SheetBook.Sheet sheet, Map<String, Object> values, JSONObject old) {
        String has = s.phoneLocked() ? "something there" : SheetAnswer.words(SheetBook.shown(old));
        ask("Boss, today's row already has " + has + ". Should I change it, or add a new row?", r -> {
            for (String g : r) {
                String t = g.toLowerCase(java.util.Locale.ROOT);
                if (Pattern.matches(".*\\b(?:new|another|add|kotha|kotta|naya|nayi|second|separate)\\b.*", t)) { write("new", sheet, values, false, true); return; }
                if (VoiceCommand.isYes(g) || Pattern.matches(".*\\b(?:change|replace|update|correct|overwrite|badlo|badal|marchu|maarchu)\\b.*", t) && !VoiceCommand.isNo(g)) { write("fill", sheet, values, true, true); return; }
            }
            said("sheet: left as it was", "Okay Boss, I left the sheet as it was.");
        });
    }

    /** "Done Boss. Sales 5,000 and expenses 1,200 are in the sales sheet. Notes is still empty." Plain Java (unit-tested). */
    static String doneWords(JSONObject r, String name, boolean newRow) {
        Map<String, String> wrote = SheetBook.shown(r.optJSONObject("wrote")), old = SheetBook.shown(r.optJSONObject("old"));
        if (wrote.isEmpty()) return "Boss, that's already in the " + name + ".";
        StringBuilder b = new StringBuilder("Done Boss. ").append(cap(SheetAnswer.words(wrote))).append(wrote.size() == 1 ? " is" : " are").append(" in ").append(newRow ? "a new row of " : "").append("the ").append(name).append(".");
        old.values().removeIf(String::isEmpty);
        if (!old.isEmpty()) b.append(" Before, it was ").append(SheetAnswer.words(old)).append(".");
        List<String> left = SheetLink.list(r.optJSONArray("left"));
        if (!left.isEmpty() && left.size() <= 3 && old.isEmpty()) b.append(" ").append(SheetBook.listed(left)).append(left.size() == 1 ? " is" : " are").append(" still empty.");
        return b.toString();
    }

    private static String cap(String w) { return w.isEmpty() ? w : Character.toUpperCase(w.charAt(0)) + w.substring(1); }

    // ---------- reading, undoing, tabs ----------

    private void read(SheetBook.Sheet sheet, String what) {
        if (SheetBook.helper(s) == null) { page("no sheet helper yet", CONNECT); return; }
        SheetBook.used(s, sheet);
        if (what.equals("columns")) { info(sheet, r -> said("sheet columns", sheet.columns.isEmpty() ? "Boss, the " + sheet.said() + " has no columns yet." : "Boss, the " + sheet.said() + " has " + SheetBook.names(sheet.columns, 15) + ".")); return; }
        JSONObject ask;
        try { ask = SheetLink.ask("read", sheet).put("which", what.equals("last") ? "last" : "date"); } catch (JSONException e) { failed(e); return; }
        net(ask, (r, e) -> {
            if (r == null) { failed(e); return; }
            if (!r.optBoolean("ok")) { if (r.optString("error").equals("no_row") && !what.equals("last")) said("nothing in the sheet today", "Boss, nothing is filled in for today yet. Say: fill the sheet."); else refused(r, sheet); return; }
            said("read the sheet", "Boss, " + (what.equals("last") ? "the last row" : "today's row") + " has " + SheetAnswer.words(SheetBook.shown(r.optJSONObject("values"))) + ".");
        });
    }

    private void undo(SheetBook.Sheet sheet) {
        if (SheetOutbox.drop(s, sheet.id)) { said("dropped the kept sheet words", "Done Boss. I hadn't written that yet, so nothing went in."); return; }
        if (SheetBook.helper(s) == null) { page("no sheet helper yet", CONNECT); return; }
        JSONObject ask;
        try { ask = SheetLink.ask("undo", sheet); } catch (JSONException e) { failed(e); return; }
        net(ask, (r, e) -> {
            if (r == null) failed(e);
            else if (!r.optBoolean("ok")) refused(r, sheet);
            else said("sheet undone", "Done Boss. I took back " + SheetAnswer.words(SheetBook.shown(r.optJSONObject("undone"))) + ".");
        });
    }

    private void tab(SheetBook.Sheet sheet, String want) {
        if (SheetBook.helper(s) == null) { page("no sheet helper yet", CONNECT); return; }
        String was = sheet.tab;
        sheet.tab = "";
        info(sheet, r -> {
            List<String> tabs = SheetLink.list(r.optJSONArray("tabs"));
            String hit = null;
            for (String t : tabs) if (SheetBook.plain(t).equals(SheetBook.plain(want)) || flat(t).equals(flat(want))) hit = t;
            if (hit == null && !want.isEmpty()) for (String t : tabs) if (flat(t).startsWith(flat(want)) || flat(want).startsWith(flat(t))) { hit = t; break; } // "january" for "Jan"
            sheet.tab = hit == null ? was : hit;
            SheetBook.put(s, sheet);
            if (hit == null) { said("sheet tabs", "Boss, the " + sheet.said() + " has " + (tabs.size() == 1 ? "only one tab, " : "these tabs: ") + SheetBook.listed(tabs) + "." + (tabs.size() > 1 ? " Say: use the " + tabs.get(1) + " tab in the sheet." : "")); return; }
            final String now = hit;
            info(sheet, x -> said("sheet tab " + now, "Okay Boss, I'll write in the " + now + " tab. " + columnWords(sheet)));
        });
    }

    private static String flat(String t) { return Pattern.replaceAll(t.toLowerCase(java.util.Locale.ROOT), "[^\\p{L}\\p{N}]+", ""); }

    // ---------- the reminder ----------

    private void remind(String name, String when) {
        List<SheetBook.Sheet> all = SheetBook.all(s);
        if (all.isEmpty() || name.isEmpty() && all.size() > 1) { remindFor(null, when); return; } // no sheet given yet, or any: which one is asked when it is time
        pick(name, sheet -> remindFor(sheet, when));
    }

    private void remindFor(SheetBook.Sheet sheet, String when) {
        String[] p = (when + ";").split(";", -1);
        String days = p[1].isEmpty() ? "daily" : p[1];
        if (!p[0].isEmpty()) { saveReminder(sheet, p[0], days); return; }
        ask("What time should I remind you, Boss?", r -> {
            for (String g : r) { String t = SheetWords.time(g); if (t != null) { saveReminder(sheet, t, days); return; } }
            said("sheet reminder: no time", "Boss, I didn't catch the time, so I set nothing. Say it in one go, like: remind me to fill the sheet every day at 9 PM.");
        });
    }

    private void saveReminder(SheetBook.Sheet sheet, String clock, String days) {
        boolean exact;
        try { exact = SheetReminder.set(s, sheet, clock, days); }
        catch (JSONException e) { said("sheet reminder failed: " + e, "Boss, I couldn't save that reminder."); return; }
        String late = exact ? "" : " It may come a few minutes late until you allow alarms and reminders under Always on in Jarvis setup.";
        String next = sheet == null && SheetBook.all(s).isEmpty() ? " Give me the sheet before then: share its link to KALKI." : SheetBook.connected(s) ? "" : " Before then, say connect google sheets, so I can write in it.";
        said("sheet reminder " + clock + " " + days, "Okay Boss, I'll ask you to fill the " + (sheet == null ? "sheet" : sheet.said()) + " " + SheetReminder.every(clock, days) + "." + late + next);
    }

    private void remindOff(String name) {
        List<SheetBook.Sheet> hit = name.isEmpty() ? new ArrayList<>() : SheetBook.called(SheetBook.all(s), name);
        int n = hit.size() == 1 ? SheetReminder.cancel(s, hit.get(0).id) ? 1 : 0 : SheetReminder.cancelAll(s);
        said("sheet reminders off: " + n, n == 0 ? "Boss, there was no sheet reminder." : "Okay Boss, no more sheet reminders" + (hit.size() == 1 ? " for the " + hit.get(0).said() : "") + ".");
    }
}
