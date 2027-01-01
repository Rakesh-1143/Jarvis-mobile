package com.growthos.jarvis;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Talks to the owner's own sheet helper: the small script (assets/jarvis-sheet.gs) he put in his Google account once. It takes one
 * JSON request and writes or reads the sheet as him. Nothing goes anywhere else. Each job has its own id, so the helper does it once
 * even when the phone sends it twice (the answer got lost on the way). Blocking: never on the main thread.
 */
final class SheetLink {
    private SheetLink() { }

    /** Google starts a script that slept in a few seconds; a big sheet takes some more. */
    static final int CONNECT_MS = 10_000, READ_MS = 30_000;
    private static final int MAX_BYTES = 400_000;

    /** Phone and unit tests only: answers a request instead of Google. No app code sets it (SheetLinkTest checks). */
    static volatile java.util.function.Function<String, String> test;

    /** The helper's address doesn't work as it should; code: "signin" (not open to Anyone), "gone" (no such web app), "page" (an answer that isn't the helper's). */
    static final class Wrong extends IOException {
        final String code;
        Wrong(String code) { super("sheet helper: " + code); this.code = code; }
    }

    static String newId() { return java.util.UUID.randomUUID().toString(); }

    /** The phone's day, "2027-01-01". */
    static String today() { return java.time.LocalDate.now().toString(); }

    /** A request for a job on this sheet, today's row. */
    static JSONObject ask(String what, SheetBook.Sheet sheet) throws JSONException {
        return new JSONObject().put("v", 1).put("id", newId()).put("do", what).put("sheet", sheet == null ? "" : sheet.id).put("tab", sheet == null ? "" : sheet.tab).put("date", today());
    }

    /** Sends it with this phone's key. Throws when the internet or the helper's address fails; an answer with "ok": false is an answer. */
    static JSONObject send(Context c, JSONObject ask) throws IOException, JSONException {
        String[] h = SheetBook.helper(c);
        if (h == null) throw new Wrong("gone");
        return send(h[0], h[1], ask);
    }

    static JSONObject send(String address, String key, JSONObject ask) throws IOException, JSONException {
        String body = new JSONObject(ask.toString()).put("key", key).toString();
        java.util.function.Function<String, String> t = test;
        String said = t != null ? t.apply(body) : post(address, body);
        if (said == null) throw new java.net.UnknownHostException("test: offline");
        try { return new JSONObject(said); } catch (JSONException e) { throw new Wrong(said.contains("accounts.google.com") || said.contains("ServiceLogin") ? "signin" : "page"); }
    }

    /** Google does the job, then sends the phone on to a one-time address for the answer. Only Google's own addresses are followed. */
    private static String post(String address, String body) throws IOException {
        HttpURLConnection h = open(address);
        try {
            h.setRequestMethod("POST");
            h.setDoOutput(true);
            h.setRequestProperty("Content-Type", "text/plain;charset=utf-8");
            byte[] b = body.getBytes(StandardCharsets.UTF_8);
            h.setFixedLengthStreamingMode(b.length);
            h.getOutputStream().write(b);
            int code = h.getResponseCode();
            if (code / 100 == 3) return follow(h.getHeaderField("Location"), new URL(address));
            return answer(h, code);
        } finally { h.disconnect(); }
    }

    private static String follow(String to, URL from) throws IOException {
        for (int i = 0; i < 5; i++) {
            if (to == null) throw new Wrong("page");
            URL u = new URL(from, to);
            if (!trusted(u, from)) throw new Wrong(u.getHost().equals("accounts.google.com") ? "signin" : "page");
            HttpURLConnection h = open(u.toString());
            try {
                int code = h.getResponseCode();
                if (code / 100 != 3) return answer(h, code);
                to = h.getHeaderField("Location"); from = u;
            } finally { h.disconnect(); }
        }
        throw new Wrong("page");
    }

    /** script.google.com and script.googleusercontent.com over https (in unit tests, the test server it started at). */
    static boolean trusted(URL u, URL from) {
        String host = u.getHost().toLowerCase(Locale.ROOT);
        if (from.getHost().equals("localhost") && host.equals("localhost")) return true;
        return "https".equals(u.getProtocol()) && (host.equals("script.google.com") || host.equals("script.googleusercontent.com"));
    }

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setInstanceFollowRedirects(false);
        h.setConnectTimeout(CONNECT_MS);
        h.setReadTimeout(READ_MS);
        h.setUseCaches(false);
        return h;
    }

    private static String answer(HttpURLConnection h, int code) throws IOException {
        if (code == 401 || code == 403) throw new Wrong("signin");
        if (code == 404 || code == 410) throw new Wrong("gone");
        if (code < 200 || code >= 300) throw new IOException("HTTP " + code);
        try (InputStream in = h.getInputStream()) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) { b.write(buf, 0, n); if (b.size() > MAX_BYTES) throw new Wrong("page"); }
            return b.toString("UTF-8");
        }
    }

    // ---------- what went wrong, in words (plain Java) ----------

    /** True when sending the same job again later can work: no internet, a slow answer, Google busy. */
    static boolean later(Exception e) { return e instanceof IOException && !(e instanceof Wrong); }

    static String why(Exception e) {
        if (e instanceof Wrong) switch (((Wrong) e).code) {
            case "signin": return "Boss, your sheet helper asks for a sign-in. In its Deploy page, set Who has access to Anyone.";
            case "gone": return "Boss, your sheet helper isn't there any more. Open Google Sheets in Jarvis setup and connect it again.";
            default: return "Boss, your sheet helper gave an answer I can't read. Open Google Sheets in Jarvis setup and connect it again.";
        }
        return NetAnswer.why(e);
    }

    /** An answer with "ok": false in words; name: "sales sheet". */
    static String refused(JSONObject r, String name) {
        switch (r.optString("error")) {
            case "key": return "Boss, your sheet helper is paired with another phone. In the script, run forgetPhone once, then connect it again in Jarvis setup.";
            case "no_access": return "Boss, your Google account can't open the " + name + ". Check the link, or ask its owner to share it with you.";
            case "not_sheet": return "Boss, the " + name + " is an Excel file, not a Google Sheet. Open it in Google Sheets and use Save as Google Sheets, then give me the new link.";
            case "no_tab": return "Boss, I can't find that tab. The " + name + " has " + SheetBook.listed(list(r.optJSONArray("tabs"))) + ".";
            case "empty": return "Boss, the " + name + " has no headings yet. Write the column names in its first row, then ask me again.";
            case "no_column": return "Boss, the " + name + " has no " + r.optString("column", "such") + " column.";
            case "choice": return "Boss, " + r.optString("column", "that column") + " only takes " + SheetBook.listed(list(r.optJSONArray("choices"))) + ". I wrote nothing.";
            case "no_row": return "Boss, there's nothing in the " + name + " for that yet.";
            case "protected": return "Boss, that part of the " + name + " is locked" + (r.optString("column").isEmpty() ? "" : " or works itself out: " + r.optString("column")) + ". I wrote nothing.";
            case "nothing": return "Boss, there's nothing of mine to take back in the " + name + ".";
            case "changed": return "Boss, someone changed those cells after me, so I left them as they are.";
            case "busy": return "Boss, the " + name + " is busy right now. Please try again in a minute.";
            case "google": return "Boss, Google didn't take that" + (r.optString("detail").isEmpty() ? "." : ": " + r.optString("detail") + ".");
            default: return "Boss, your sheet helper didn't understand me. Copy the newest script from Jarvis setup into it.";
        }
    }

    static java.util.List<String> list(org.json.JSONArray a) {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (int i = 0; a != null && i < a.length(); i++) out.add(a.optString(i));
        return out;
    }
}
