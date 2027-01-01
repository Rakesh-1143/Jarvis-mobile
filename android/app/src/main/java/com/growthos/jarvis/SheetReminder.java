package com.growthos.jarvis;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * "Remind me to fill the sheet every day at 9 pm": at that time Jarvis asks what to write and writes the answer ({@link SheetJobs}).
 * A notification comes too and stays until the sheet is filled: a tap on it asks the same, for when the phone was silent, in a call
 * or "Hey Jarvis" is off. One reminder per sheet, kept in {@link AutomationStore}, so it survives restarts and travel.
 */
final class SheetReminder {
    static final String KIND = "sheet";
    private static final String PREFIX = "sheet-", CHANNEL = "kalki_sheet";
    private SheetReminder() { }

    // ---------- days (plain Java) ----------

    private static final String[] DAYS = {"mon", "tue", "wed", "thu", "fri", "sat", "sun"};

    /** {repeat, weekday} for "daily", "weekdays" or "mon,wed"; what it can't read is every day. */
    static String[] repeat(String days) {
        if ("weekdays".equals(days)) return new String[]{"on:12345", "0"};
        StringBuilder on = new StringBuilder();
        for (int i = 0; i < DAYS.length; i++) for (String d : days.toLowerCase(Locale.ROOT).split("[, ]+")) if (d.startsWith(DAYS[i]) && on.indexOf(String.valueOf(i + 1)) < 0) on.append(i + 1);
        if (on.length() == 0 || on.length() == 7) return new String[]{"daily", "0"};
        return on.length() == 1 ? new String[]{"weekly", on.toString()} : new String[]{"on:" + on, "0"};
    }

    /** "every day at 9:00 PM", "every Monday and Friday at 6:30 AM". */
    static String every(String clock, String days) { String[] r = repeat(days); return every(clock, r[0], Integer.parseInt(r[1])); }

    private static String every(String clock, String repeat, int weekday) {
        String when = repeat.equals("daily") ? "every day" : repeat.equals("weekly") ? "every " + WakeWordService.cap(Reminders.DAYS[Math.max(1, weekday) - 1]) : MoreRepeats.name(repeat);
        return when + " at " + DailyBriefing.spokenTime(Integer.parseInt(clock.substring(0, 2)), Integer.parseInt(clock.substring(3)));
    }

    static JSONObject item(String sheetId, String name, String clock, String days, long now, TimeZone tz) throws JSONException {
        String[] r = repeat(days);
        JSONObject o = new JSONObject().put("id", PREFIX + sheetId).put("text", "Fill the " + name).put("kind", KIND).put("sheet", sheetId).put("repeat", r[0]).put("createdAt", now).put(ClockTimes.CLOCK, clock);
        if (r[0].equals("weekly")) o.put(ClockTimes.WEEKDAY, Integer.parseInt(r[1]));
        return o.put("at", ClockTimes.nextFor(o, now, tz));
    }

    // ---------- set, stop, tell ----------

    /** sheet null: whichever sheet he names when it is time. True when Android rings it on the minute. */
    static boolean set(Context c, SheetBook.Sheet sheet, String clock, String days) throws JSONException {
        return AutomationStore.put(c, item(sheet == null ? "" : sheet.id, sheet == null ? "sheet" : sheet.said(), clock, days, System.currentTimeMillis(), TimeZone.getDefault()));
    }

    static boolean cancel(Context c, String sheetId) { filled(c, sheetId); return AutomationStore.remove(c, PREFIX + sheetId); }

    static List<JSONObject> all(Context c) {
        List<JSONObject> out = new ArrayList<>();
        JSONArray a = AutomationStore.all(c);
        for (int i = 0; i < a.length(); i++) if (a.optJSONObject(i) != null && KIND.equals(a.optJSONObject(i).optString("kind"))) out.add(a.optJSONObject(i));
        return out;
    }

    static int cancelAll(Context c) { List<JSONObject> all = all(c); for (JSONObject o : all) cancel(c, o.optString("sheet")); return all.size(); }

    static String when(Context c) {
        List<String> w = new ArrayList<>();
        for (JSONObject o : all(c)) w.add(line(c, o));
        return w.isEmpty() ? "Boss, no sheet reminder is set. Say: remind me to fill the sheet every day at 9 PM." : "Boss, I'll ask you to fill " + SheetBook.listed(w) + ".";
    }

    /** "the sales sheet every day at 9:00 PM". */
    static String line(Context c, JSONObject o) {
        SheetBook.Sheet sheet = SheetBook.byId(c, o.optString("sheet"));
        return "the " + (sheet == null ? "sheet" : sheet.said()) + " " + every(o.optString(ClockTimes.CLOCK, "21:00"), o.optString("repeat", "daily"), o.optInt(ClockTimes.WEEKDAY, 1));
    }

    // ---------- when it is time ----------

    static void fire(Context c, JSONObject r) {
        String id = r.optString("sheet");
        SheetBook.Sheet sheet = SheetBook.byId(c, id);
        String payload = "due|" + (sheet == null ? "" : "#" + id) + "|";
        show(c, id, sheet == null ? "sheet" : sheet.said(), payload);
        if (WakeWordService.running && DailyBriefing.quietToSpeak(c)) WakeWordService.runNow(new VoiceCommand(VoiceCommand.Type.INFO, SheetWords.TARGET, payload));
    }

    private static int notif(String sheetId) { return (PREFIX + sheetId).hashCode(); }

    private static void show(Context c, String id, String name, String payload) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "KALKI sheet reminders", NotificationManager.IMPORTANCE_HIGH));
        Intent run = new Intent(c, WakeWordService.class).setAction(WakeWordService.ACTION_RUN_AUTOMATION).putExtra("sheet", payload);
        PendingIntent tap = PendingIntent.getForegroundService(c, notif(id), run, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_jarvis).setColor(Look.EMBER_DEEP)
                .setContentTitle("Time to fill the " + name).setContentText("Tap and tell me what to write.").setCategory(Notification.CATEGORY_REMINDER)
                .setContentIntent(tap).setAutoCancel(true).build();
        try { nm.notify(notif(id), n); } catch (SecurityException ex) { ErrorLog.ignored("SheetReminder.show", ex); }
    }

    /** The sheet was filled: its notification goes (and the one that named no sheet). */
    static void filled(Context c, String sheetId) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) { nm.cancel(notif(sheetId)); nm.cancel(notif("")); }
    }
}
