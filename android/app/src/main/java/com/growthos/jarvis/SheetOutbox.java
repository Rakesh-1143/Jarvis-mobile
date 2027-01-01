package com.growthos.jarvis;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import java.io.IOException;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * What the owner said for his sheet while Google couldn't be reached. It is tried again by itself (after 5 minutes, then less often,
 * for 3 days), also after a restart, and a notification says when it is in the sheet or why it can't be. Each job keeps its id and its day,
 * so it is written once, in the row of the day it was said, even when the first try had got through unseen.
 */
final class SheetOutbox {
    static final String KIND = "sheetretry", ID = "sheet-retry";
    private static final String FILE = "sheet-outbox.json", CHANNEL = "kalki_sheet_later";
    static final long KEEP_MS = 3 * 24 * 3_600_000L;
    private static final Object LOCK = new Object(), SENDING = new Object();
    private SheetOutbox() { }

    /** Minutes until the next try. */
    static long waitMs(int tries) { return Math.min(60, 5L << Math.min(tries, 4)) * 60_000L; }

    static void keep(Context c, JSONObject ask, String name) {
        synchronized (LOCK) {
            try { JSONArray a = LifeLog.load(c, FILE); a.put(new JSONObject().put("ask", ask).put("name", name).put("at", System.currentTimeMillis())); LifeLog.save(c, FILE, a); }
            catch (IOException | JSONException ex) { ErrorLog.ignored("SheetOutbox.keep", ex); }
        }
        schedule(c, 0);
    }

    /** Takes back the newest kept job of this sheet (not written yet). */
    static boolean drop(Context c, String sheetId) {
        synchronized (LOCK) {
            try {
                JSONArray a = LifeLog.load(c, FILE);
                for (int i = a.length() - 1; i >= 0; i--) if (a.getJSONObject(i).getJSONObject("ask").optString("sheet").equals(sheetId)) { a.remove(i); LifeLog.save(c, FILE, a); return true; }
            } catch (IOException | JSONException ex) { ErrorLog.ignored("SheetOutbox.drop", ex); }
            return false;
        }
    }

    static int waiting(Context c) { synchronized (LOCK) { try { return LifeLog.load(c, FILE).length(); } catch (IOException | JSONException ex) { return 0; } } }

    /** The internet works (something was just written), or the phone restarted: try now if anything waits. */
    static void soon(Context c) { if (waiting(c) > 0) { Context app = c.getApplicationContext(); new Thread(() -> flush(app), "jarvis-sheet-later").start(); } }

    /** After a restart or an app update, which may have lost its alarm: tried again in a few minutes. */
    static void later(Context c) { if (waiting(c) > 0) schedule(c, 0); }

    private static void schedule(Context c, int tries) {
        try { AutomationStore.put(c, new JSONObject().put("id", ID).put("text", "Write in the sheet").put("kind", KIND).put("repeat", "none").put("tries", tries).put("at", System.currentTimeMillis() + waitMs(tries))); }
        catch (JSONException ex) { ErrorLog.ignored("SheetOutbox.schedule", ex); }
    }

    /** Its alarm rang. Blocking work goes to a thread; done ends the broadcast. */
    static void fire(Context c, JSONObject r, android.content.BroadcastReceiver.PendingResult done) {
        Context app = c.getApplicationContext();
        int tries = r.optInt("tries");
        new Thread(() -> {
            try { if (!flush(app)) schedule(app, tries + 1); }
            catch (RuntimeException ex) { ErrorLog.ignored("SheetOutbox.fire", ex); }
            finally { if (done != null) done.finish(); }
        }, "jarvis-sheet-later").start();
    }

    /** Sends what waits, oldest first. True when nothing is left. */
    static boolean flush(Context c) {
        synchronized (SENDING) {
            while (true) {
                JSONObject job;
                synchronized (LOCK) {
                    try { JSONArray a = LifeLog.load(c, FILE); if (a.length() == 0) return true; job = a.getJSONObject(0); }
                    catch (IOException | JSONException ex) { ErrorLog.ignored("SheetOutbox.flush", ex); return true; }
                }
                String name = job.optString("name", "sheet");
                try {
                    JSONObject ask = job.getJSONObject("ask"), r = SheetLink.send(c, ask);
                    // The row of that day was filled in meanwhile: nothing is written over, it gets a row of its own.
                    if (r.optString("error").equals("conflict")) r = SheetLink.send(c, new JSONObject(ask.toString()).put("do", "new").put("id", ask.optString("id") + "-new"));
                    if (r.optString("error").equals("busy")) return false;
                    remove(c, ask.optString("id"));
                    if (r.optBoolean("ok")) SheetReminder.filled(c, ask.optString("sheet"));
                    tell(c, r.optBoolean("ok") ? "Written in the " + name : "Not written in the " + name, r.optBoolean("ok") ? SheetAnswer.words(SheetBook.shown(r.optJSONObject("wrote"))) : SheetLink.refused(r, name).replaceFirst("^Boss, ", ""));
                } catch (IOException | JSONException e) {
                    if (e instanceof IOException && SheetLink.later(e) && System.currentTimeMillis() - job.optLong("at") < KEEP_MS) return false;
                    JSONObject ask = job.optJSONObject("ask");
                    remove(c, ask == null ? "" : ask.optString("id"));
                    tell(c, "Not written in the " + name, (ask == null ? "" : words(ask) + ". ") + SheetLink.why(e).replaceFirst("^Boss, ", ""));
                }
            }
        }
    }

    private static String words(JSONObject ask) { return SheetAnswer.words(SheetBook.shown(ask.optJSONObject("values"))); }

    private static void remove(Context c, String id) {
        synchronized (LOCK) {
            try {
                JSONArray a = LifeLog.load(c, FILE);
                for (int i = 0; i < a.length(); i++) { JSONObject ask = a.getJSONObject(i).optJSONObject("ask"); if (ask == null || ask.optString("id").equals(id)) { a.remove(i); break; } }
                LifeLog.save(c, FILE, a);
            } catch (IOException | JSONException ex) { ErrorLog.ignored("SheetOutbox.remove", ex); }
        }
    }

    private static void tell(Context c, String title, String words) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "KALKI sheet, written later", NotificationManager.IMPORTANCE_DEFAULT));
        Notification n = new Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_jarvis).setColor(Look.EMBER_DEEP).setContentTitle(title).setContentText(words)
                .setStyle(new Notification.BigTextStyle().bigText(words)).setVisibility(Notification.VISIBILITY_PRIVATE).setAutoCancel(true).build();
        try { nm.notify((int) (System.currentTimeMillis() & 0xfffffff), n); } catch (SecurityException ex) { ErrorLog.ignored("SheetOutbox.tell", ex); }
    }
}
