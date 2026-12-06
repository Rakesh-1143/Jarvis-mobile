package com.growthos.jarvis;

import android.content.Context;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Spending log by voice: "I spent 200 on lunch", "how much did I spend this week?", "delete the last expense".
 * Kept on the phone only (a private file), never sent anywhere. The maths and wording are plain Java (unit-tested);
 * only load/save touch Android.
 */
final class Expenses {
    static final int MAX = 3000;
    static final double MAX_AMOUNT = 10_000_000;
    private static final String FILE = "expenses.json";
    private Expenses() { }

    static final class Entry {
        final long at; final double amount; final String note, category;
        Entry(long at, double amount, String note, String category) { this.at = at; this.amount = amount; this.note = note; this.category = category; }
    }

    // ---------- categories ----------
    private static final Object[][] CATEGORIES = {
            {"food", "lunch|dinner|breakfast|food|tea|chai|coffee|snacks?|swiggy|zomato|biryani|hotel|restaurant|tiffin|meals?|pizza|burger|juice|ice cream|sweets?|bakery"},
            {"travel", "petrol|diesel|fuel|auto|cab|taxi|uber|ola|rapido|bus|train|metro|flight|ticket|parking|toll"},
            {"groceries", "groceries|grocery|vegetables?|veggies|milk|fruits?|kirana|rice|dal|oil|eggs?|bigbasket|blinkit|zepto|dmart|supermarket"},
            {"bills", "bill|bills|recharge|electricity|current bill|rent|wifi|internet|broadband|emi|gas|water bill|dth|insurance|fees?"},
            {"shopping", "clothes|shirt|dress|shoes?|amazon|flipkart|myntra|meesho|shopping|gift|watch|phone case|earphones?"},
            {"health", "medicine|medicines|tablets?|doctor|hospital|pharmacy|medical|clinic|test|scan|gym"},
            {"fun", "movie|movies|cinema|netflix|hotstar|prime|games?|party|outing|trip"}};

    /** Best category for what the money was for. */
    static String category(String note) {
        String n = note == null ? "" : note.toLowerCase(Locale.ROOT);
        for (Object[] c : CATEGORIES) if (n.matches("(?s).*\\b(?:" + c[1] + ")\\b.*")) return (String) c[0];
        return "other";
    }

    static boolean isCategory(String word) {
        for (Object[] c : CATEGORIES) if (c[0].equals(word)) return true;
        return "other".equals(word);
    }

    // ---------- periods ----------
    /** [from, to) in millis for today | yesterday | week | last week | month | last month | all. */
    static long[] range(String period, long now) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        long dayStart = c.getTimeInMillis();
        switch (period == null ? "" : period) {
            case "today": return new long[]{dayStart, Long.MAX_VALUE};
            case "yesterday": { c.add(Calendar.DAY_OF_YEAR, -1); return new long[]{c.getTimeInMillis(), dayStart}; }
            case "week": case "last week": {
                int back = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7; // days since Monday
                c.add(Calendar.DAY_OF_YEAR, -back);
                long weekStart = c.getTimeInMillis();
                if (period.equals("week")) return new long[]{weekStart, Long.MAX_VALUE};
                c.add(Calendar.DAY_OF_YEAR, -7);
                return new long[]{c.getTimeInMillis(), weekStart};
            }
            case "month": case "last month": {
                c.set(Calendar.DAY_OF_MONTH, 1);
                long monthStart = c.getTimeInMillis();
                if (period.equals("month")) return new long[]{monthStart, Long.MAX_VALUE};
                c.add(Calendar.MONTH, -1);
                return new long[]{c.getTimeInMillis(), monthStart};
            }
            default: return new long[]{Long.MIN_VALUE, Long.MAX_VALUE};
        }
    }

    static String periodWords(String period) {
        switch (period == null ? "" : period) {
            case "today": return "today";
            case "yesterday": return "yesterday";
            case "week": return "this week";
            case "last week": return "last week";
            case "month": return "this month";
            case "last month": return "last month";
            default: return "in total";
        }
    }

    /** "1,250" or "99.50" (Indian grouping). */
    static String money(double v) {
        long whole = (long) Math.floor(v + 1e-9);
        int paise = (int) Math.round((v - whole) * 100);
        if (paise == 100) { whole++; paise = 0; }
        String s = Long.toString(whole);
        if (s.length() > 3) {
            String last3 = s.substring(s.length() - 3), rest = s.substring(0, s.length() - 3);
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < rest.length(); i++) { if (i > 0 && (rest.length() - i) % 2 == 0) b.append(','); b.append(rest.charAt(i)); }
            s = b + "," + last3;
        }
        return paise == 0 ? s : s + "." + String.format(Locale.ROOT, "%02d", paise);
    }

    /** Total spent in the period (and category, when not empty). */
    static double total(List<Entry> all, String period, String category, long now) {
        long[] r = range(period, now);
        double t = 0;
        for (Entry e : all) if (e.at >= r[0] && e.at < r[1] && (category == null || category.isEmpty() || category.equals(e.category))) t += e.amount;
        return t;
    }

    /** What Jarvis says for "how much did I spend …". category may be "" (all). */
    static String summary(List<Entry> all, String period, String category, long now) {
        long[] r = range(period, now);
        double total = 0; int count = 0;
        Map<String, Double> by = new LinkedHashMap<>();
        for (Entry e : all) {
            if (e.at < r[0] || e.at >= r[1]) continue;
            if (category != null && !category.isEmpty() && !category.equals(e.category)) continue;
            total += e.amount; count++;
            by.merge(e.category, e.amount, Double::sum);
        }
        String when = periodWords(period);
        String what = category == null || category.isEmpty() ? "" : " on " + category;
        if (count == 0) return "Boss, you haven't logged any spending" + what + " " + when + ".";
        StringBuilder b = new StringBuilder("Boss, you spent ").append(money(total)).append(" rupees").append(what).append(" ").append(when);
        if ((category == null || category.isEmpty()) && by.size() > 1) {
            List<Map.Entry<String, Double>> parts = new ArrayList<>(by.entrySet());
            parts.sort((x, y) -> Double.compare(y.getValue(), x.getValue()));
            b.append(": ");
            for (int i = 0; i < Math.min(3, parts.size()); i++) b.append(i > 0 ? ", " : "").append(parts.get(i).getKey()).append(" ").append(money(parts.get(i).getValue()));
            if (parts.size() > 3) b.append(", and other things");
        }
        return b.append(".").toString();
    }

    // ---------- storage (Android) ----------
    private static java.io.File file(Context c) { return new java.io.File(c.getFilesDir(), FILE); }

    static synchronized List<Entry> all(Context c) {
        List<Entry> out = new ArrayList<>();
        try {
            java.io.File f = file(c);
            if (!f.exists()) return out;
            JSONArray a = new JSONArray(new String(java.nio.file.Files.readAllBytes(f.toPath()), java.nio.charset.StandardCharsets.UTF_8));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                out.add(new Entry(o.getLong("at"), o.getDouble("amount"), o.optString("note"), o.optString("category", "other")));
            }
        } catch (Exception ex) { ErrorLog.ignored("Expenses.all", ex); /* unreadable: start fresh rather than crash */ }
        return out;
    }

    private static void write(Context c, List<Entry> list) throws Exception {
        JSONArray a = new JSONArray();
        for (Entry e : list) a.put(new JSONObject().put("at", e.at).put("amount", e.amount).put("note", e.note).put("category", e.category));
        java.io.File tmp = new java.io.File(c.getFilesDir(), FILE + ".tmp");
        java.nio.file.Files.write(tmp.toPath(), a.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        if (!tmp.renameTo(file(c))) throw new java.io.IOException("could not save expenses");
    }

    static synchronized Entry add(Context c, double amount, String note) throws Exception {
        List<Entry> list = all(c);
        Entry e = new Entry(System.currentTimeMillis(), amount, note, category(note));
        list.add(e);
        while (list.size() > MAX) list.remove(0);
        write(c, list);
        return e;
    }

    /** Removes the newest entry; returns it, or null when there is none. */
    static synchronized Entry undo(Context c) throws Exception {
        List<Entry> list = all(c);
        if (list.isEmpty()) return null;
        Entry last = list.remove(list.size() - 1);
        write(c, list);
        return last;
    }
}
