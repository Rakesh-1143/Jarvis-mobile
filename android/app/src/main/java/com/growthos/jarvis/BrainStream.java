package com.growthos.jarvis;

import android.content.Context;
import java.util.function.Consumer;
import org.json.JSONObject;

/**
 * Speed: the brain's reply is streamed (every service streams, see AiRoute), and when it is a plain spoken answer
 * (no actions, no web search, no question) Jarvis starts saying its first sentence while the rest is still being
 * written, instead of waiting for the whole JSON. The brain is asked to write "actions", "live" and "question" before
 * "answer", so all three are known before the first word of the answer. A reply in any other shape (an action, a live
 * question, a clarifying question, or an answer written before those three) is simply read whole, as before.
 *
 * The reading of a partly-arrived reply ({@link #answerSoFar}) is plain Java and unit-tested (BrainStreamTest).
 */
final class BrainStream {
    private BrainStream() { }

    /** answerSoFar: the reply is not a plain spoken answer; read it whole. */
    static final String NOT_ANSWER = "~not a plain answer~";

    /** How long a streamed brain reply may pause between words before it is asked the usual way. */
    static final int READ_MS = 15000;

    /** How the streamed ask went: either the whole reply (text) or a spoken answer still arriving (answer). */
    static final class Result {
        String text;
        LiveText answer;
        GeminiClient.Streamed how;
    }

    /**
     * Asks the brain streamed. Returns once the whole reply is in (text), or as soon as a plain spoken answer has
     * started (answer: its words keep streaming in; whole gets the whole reply when it ends, for the conversation
     * history). Returns a Result with neither when streaming failed before a usable reply: the caller asks the usual
     * way. Blocking; off the main thread.
     */
    static Result ask(Context c, String key, JSONObject body, Consumer<String> whole) {
        Result res = new Result();
        LiveText spoken = new LiveText();
        Watch raw = new Watch(spoken);
        try {
            Speed.AI.execute(() -> {
                GeminiClient.Streamed s = null;
                try { s = AiRoute.stream(c, key, body, raw, READ_MS); }
                catch (RuntimeException e) { ErrorLog.ignored("BrainStream.ask", e); }
                String text = raw.text();
                boolean ok = s != null && s.got && GeminiClient.parseBrain(text) != null;
                if (raw.ended(ok ? text : null, s)) { if (ok && whole != null) whole.accept(text); spoken.finish(); }
            });
        } catch (RuntimeException e) { ErrorLog.ignored("BrainStream.ask", e); return res; }
        synchronized (raw) {
            while (!raw.over && !raw.speaking) {
                try { raw.wait(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); spoken.cancel(); return res; }
            }
            res.how = raw.how;
            if (raw.speaking) res.answer = spoken; else res.text = raw.whole;
        }
        return res;
    }

    /** The raw reply as it arrives: hands the answer's new words to spoken once the reply proves to be a plain answer. */
    static final class Watch extends LiveText { // package-private for BrainStreamTest
        private final LiveText spoken;
        private int handed; // characters of the answer already given to spoken
        private boolean given; // the shape was decided (spoken, or not an answer)
        boolean speaking, over;
        String whole;
        GeminiClient.Streamed how;

        Watch(LiveText spoken) { this.spoken = spoken; }

        @Override synchronized void add(String chunk) {
            super.add(chunk);
            if (given && !speaking) return;
            String a = answerSoFar(text());
            if (a == null) return;
            if (NOT_ANSWER.equals(a)) { given = true; return; }
            // Speaking starts on the answer's first real letter: an empty answer ("answer":"") is read whole, so Jarvis
            // still says "I didn't understand" instead of nothing, and a stream cut just after "answer":" asks again.
            if (!speaking && a.trim().isEmpty()) return;
            if (!speaking) { speaking = true; given = true; notifyAll(); }
            if (a.length() > handed) { spoken.add(a.substring(handed)); handed = a.length(); }
        }

        /** Speaking stopped (interrupted, a new command): the stream stops reading too. */
        @Override synchronized boolean cancelled() { return super.cancelled() || (speaking && spoken.cancelled()); }

        /** The stream ended; true when the answer was being spoken (the caller then finishes it). */
        synchronized boolean ended(String text, GeminiClient.Streamed s) {
            whole = text; how = s; over = true;
            notifyAll();
            return speaking;
        }
    }

    // ---------- reading a partly-arrived reply (plain Java) ----------

    /**
     * What of the brain's reply so far can be spoken: null = not known yet (more must arrive), NOT_ANSWER = this reply
     * is not a plain spoken answer, otherwise the answer's words so far (JSON escapes decoded; a half-arrived escape is
     * left for later). A plain answer has "actions" empty, "live" false and "question" empty, all before "answer".
     */
    static String answerSoFar(String reply) {
        if (reply == null) return null;
        int i = reply.indexOf('{');
        if (i < 0) return reply.trim().isEmpty() || reply.trim().startsWith("`") ? null : NOT_ANSWER;
        boolean noActions = false, notLive = false, noQuestion = false;
        int n = reply.length();
        i++;
        while (true) {
            i = skipSpace(reply, i);
            if (i >= n) return null;
            char ch = reply.charAt(i);
            if (ch == ',') { i++; continue; }
            if (ch == '}') return NOT_ANSWER; // the whole reply is here, and it had no plain answer: read it whole
            if (ch != '"') return NOT_ANSWER;
            int[] end = new int[1];
            String key = string(reply, i, end);
            if (key == null) return null;
            i = skipSpace(reply, end[0]);
            if (i >= n) return null;
            if (reply.charAt(i) != ':') return NOT_ANSWER;
            i = skipSpace(reply, i + 1);
            if (i >= n) return null;
            if (key.equals("answer")) {
                if (!(noActions && notLive && noQuestion)) return NOT_ANSWER;
                if (reply.charAt(i) != '"') return NOT_ANSWER;
                String so = string(reply, i, end);
                return so != null ? so : partial(reply, i + 1);
            }
            if (early(key, reply, i)) return NOT_ANSWER; // an action, a web question or a question shows from its first letters
            int v = valueEnd(reply, i);
            if (v < 0) return null; // the value hasn't fully arrived
            String raw = reply.substring(i, v).trim();
            switch (key) {
                case "actions": if (!raw.replaceAll("\\s", "").equals("[]")) return NOT_ANSWER; noActions = true; break;
                case "live": if (!raw.equals("false")) return NOT_ANSWER; notLive = true; break;
                case "question": if (!raw.equals("\"\"")) return NOT_ANSWER; noQuestion = true; break;
                case "action": return NOT_ANSWER; // the older single-action shape
                default: break; // confidence and others: no matter
            }
            i = v;
        }
    }

    /** True when the start of this field's value already shows it is not a plain answer (no need to wait for its end). */
    private static boolean early(String key, String s, int i) {
        char first = s.charAt(i);
        int j = skipSpace(s, i + 1);
        switch (key) {
            case "actions": return first != '[' || (j < s.length() && s.charAt(j) != ']');
            case "live": return first != 'f';
            case "question": return first != '"' || (i + 1 < s.length() && s.charAt(i + 1) != '"');
            default: return false;
        }
    }

    private static int skipSpace(String s, int i) {
        while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
        return i;
    }

    /** The whole JSON string starting at the quote at i (decoded), with end[0] just after it; null if it hasn't ended yet. */
    private static String string(String s, int i, int[] end) {
        int j = i + 1;
        boolean esc = false;
        while (j < s.length()) {
            char ch = s.charAt(j);
            if (esc) esc = false;
            else if (ch == '\\') esc = true;
            else if (ch == '"') { end[0] = j + 1; return decode(s.substring(i + 1, j)); }
            j++;
        }
        return null;
    }

    /** The decoded start of a string that is still arriving (from i, just after its opening quote). */
    private static String partial(String s, int i) {
        String body = s.substring(i);
        int cut = body.length();
        int back = body.lastIndexOf('\\');
        if (back >= 0) { // a half-arrived escape at the end waits for the rest
            int need = back + 1 < body.length() && body.charAt(back + 1) == 'u' ? 6 : 2;
            int slashes = 0;
            for (int k = back; k >= 0 && body.charAt(k) == '\\'; k--) slashes++;
            if (slashes % 2 == 1 && body.length() - back < need) cut = back;
        }
        return decode(body.substring(0, cut));
    }

    /** JSON string escapes decoded; a broken one is kept as written. */
    static String decode(String s) {
        if (s.indexOf('\\') < 0) return s;
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch != '\\' || i + 1 >= s.length()) { b.append(ch); continue; }
            char e = s.charAt(++i);
            switch (e) {
                case 'n': case 'r': case 't': b.append(' '); break;
                case 'b': case 'f': break;
                case 'u':
                    if (i + 4 < s.length()) {
                        try { b.append((char) Integer.parseInt(s.substring(i + 1, i + 5), 16)); i += 4; break; }
                        catch (RuntimeException ex) { /* not a real escape: kept as written below */ }
                    }
                    b.append("\\u");
                    break;
                default: b.append(e); break; // \" \\ \/
            }
        }
        return b.toString();
    }

    /** Where the JSON value starting at i ends (just after it), or -1 if it hasn't fully arrived. */
    static int valueEnd(String s, int i) {
        char first = s.charAt(i);
        if (first == '"') { int[] end = new int[1]; return string(s, i, end) == null ? -1 : end[0]; }
        if (first == '[' || first == '{') {
            int depth = 0;
            boolean str = false, esc = false;
            for (int j = i; j < s.length(); j++) {
                char ch = s.charAt(j);
                if (str) { if (esc) esc = false; else if (ch == '\\') esc = true; else if (ch == '"') str = false; continue; }
                if (ch == '"') str = true;
                else if (ch == '[' || ch == '{') depth++;
                else if (ch == ']' || ch == '}') { if (--depth == 0) return j + 1; }
            }
            return -1;
        }
        for (int j = i; j < s.length(); j++) { // true, false, null or a number: ends at , } or a space
            char ch = s.charAt(j);
            if (ch == ',' || ch == '}' || Character.isWhitespace(ch)) return j;
        }
        return -1;
    }
}
