package com.growthos.jarvis;

import android.content.Context;
import android.os.SystemClock;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Asks the AI picked in Jarvis setup for code. The reply is streamed, so the owner sees it being written; one that is cut
 * off (a length limit, or the connection dropped) is continued from its last whole line. Uses the owner's own key through
 * {@link AiRoute} like every other question. Blocking; never call on the main thread.
 */
final class CodeWriter {
    private CodeWriter() { }

    static final String RULES = "You write code for the owner of an Android phone, who talks to you by voice through their assistant Jarvis. "
            + "Their words come from speech recognition: expect misheard words, an Indian accent, and Telugu or Hindi mixed with English. Work out what they mean.\n"
            + "Reply in exactly this form:\n"
            + "SAY: one or two short sentences, spoken aloud: what you made or changed, in plain words. No code, symbols or lists.\n"
            + "FILE: a short file name with its ending\n"
            + "```language\nthe whole file\n```\n" + CodeReply.END + "\n"
            + "Rules:\n"
            + "- Always give the complete, working file, never only the changed part and never a note like \"rest of the code here\".\n"
            + "- When the owner asks for a change, change only that and keep everything else as it is.\n"
            + "- One file. A web page has its CSS and JavaScript inside the HTML file, works on a phone screen and needs no internet unless asked.\n"
            + "- No language named: HTML for anything with a screen (a page, a game, a calculator app), otherwise Python.\n"
            + "- Keep it as short and simple as the job allows, with a few helpful comments.\n"
            + "- If the owner only asks a question about the code, or you can't go on without one answer from them, reply with only the SAY line and " + CodeReply.END
            + ". Don't ask when a sensible choice is possible: choose, and say what you chose.\n"
            + "- SAY is in the language the owner spoke: for Telugu or Hindi use Latin letters, unless they wrote in their own script.\n"
            + "- You have not run the code: never say that you tested it.\n"
            + "- Never put real passwords or keys in the code; use a clear placeholder and say so.";

    /** Most code sent along with a change; a bigger file would not come back whole. */
    static final int MAX_CODE = 60_000;
    /** The whole job, and the wait for the next words (models think first). */
    static final long BUDGET_MS = 4 * 60_000L;
    static final int READ_MS = 60_000;
    /** How often a cut-off reply is continued. */
    static final int PARTS = 4;

    /** The reply as far as it came. text is null when nothing came: problem says why. */
    static final class Result {
        String text;
        GeminiClient.Problem problem = GeminiClient.Problem.NONE;
        boolean stopped;
    }

    /** Room for the reply. The clients add room for thinking on top (three to four times this), except Gemini's. */
    static int room(AiProvider p) {
        if (p == AiProvider.GEMINI) return 16384;
        if (p == AiProvider.GROQ) return 1500; // its free limit counts the room asked for, per minute
        return 5000;
    }

    /** The words of this turn: the file as it is, then what the owner said. */
    static String prompt(String asked, CodeDesk.Version base) {
        if (base == null) return "The owner says: " + asked;
        return "The file as it is now, " + base.name + ":\n```" + base.lang + "\n" + base.code + "\n```\n\nThe owner says: " + asked;
    }

    /** The request. soFar = a cut-off reply to go on from, or null. */
    static JSONObject body(String asked, CodeDesk.Version base, List<CodeDesk.Turn> turns, String soFar, AiProvider p, String language) throws org.json.JSONException {
        JSONArray contents = new JSONArray();
        try {
            for (CodeDesk.Turn t : turns) contents.put(GeminiClient.turn("user", t.asked)).put(GeminiClient.turn("model", "SAY: " + t.said));
            contents.put(GeminiClient.turn("user", prompt(asked, base)));
            if (soFar != null) contents.put(GeminiClient.turn("model", soFar)).put(GeminiClient.turn("user",
                    "Your reply was cut off after its last line above. Go on with the very next line of the file. Repeat nothing, write no SAY or FILE line and no opening ```. "
                            + "When the file is finished, close it with ``` and " + CodeReply.END + "."));
        } catch (Exception e) { throw new org.json.JSONException(e.getMessage()); }
        return new JSONObject()
                .put("systemInstruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", language.isEmpty() ? RULES : RULES + "\n- For SAY: " + language))))
                .put("contents", contents)
                .put("generationConfig", new JSONObject().put("maxOutputTokens", room(p)).put("temperature", 0.2).put(GeminiClient.DEEP, true));
    }

    /**
     * Writes or changes code. begun = a cut-off reply to finish, or null. seen gets the reply so far (often, on this
     * thread); wanted turns false when the owner stopped it.
     */
    static Result write(Context c, String asked, CodeDesk.Version base, List<CodeDesk.Turn> turns, String begun, Consumer<String> seen, BooleanSupplier wanted) {
        Result res = new Result();
        String key = GeminiClient.getKey(c);
        if (key.isEmpty()) { res.problem = GeminiClient.Problem.NO_KEY; return res; }
        if (!GeminiClient.online(c)) { res.problem = GeminiClient.Problem.OFFLINE; return res; }
        AiProvider p = AiProvider.currentProvider(c);
        long end = SystemClock.elapsedRealtime() + BUDGET_MS;
        String text = begun;
        for (int part = 0; part < PARTS && wanted.getAsBoolean(); part++) {
            long left = end - SystemClock.elapsedRealtime();
            if (part > 0 && left < 10_000) break;
            final String had = text;
            JSONObject body;
            try { body = body(asked, base, turns, had, p, AnswerLanguage.note(c)); }
            catch (org.json.JSONException e) { ErrorLog.ignored("CodeWriter.write", e); res.problem = GeminiClient.Problem.EMPTY; break; }
            Arriving out = new Arriving(had, seen, wanted);
            GeminiClient.Streamed s = AiRoute.stream(c, key, body, out, (int) Math.min(READ_MS, left));
            if (!wanted.getAsBoolean()) break;
            String got = out.raw();
            if (got.trim().isEmpty()) { // refused, busy or no connection: the usual way retries, tries other models and other saved keys
                left = end - SystemClock.elapsedRealtime();
                if (left < 8000) { res.problem = s.code == -2 ? GeminiClient.Problem.TIMEOUT : GeminiClient.Problem.BUSY; break; }
                String all = GeminiClient.generate(c, body, 90_000, Math.min(left, 120_000), null, null, AgentCall.tryOtherFirst(s.code) && p == AiProvider.GEMINI ? s.model : null);
                if (all == null) { res.problem = GeminiClient.lastProblem; break; }
                got = all;
            }
            text = had == null ? got : CodeReply.join(had, got);
            seen.accept(text);
            if (CodeReply.read(text).complete) break;
            if (part + 1 == PARTS) break;
            text = CodeReply.wholeLines(text);
            if (CodeReply.read(text).code == null) text = null; // cut off before the file began: ask again from the start
        }
        res.stopped = !wanted.getAsBoolean();
        res.text = text == null || text.trim().isEmpty() ? null : text;
        if (res.text == null && res.problem == GeminiClient.Problem.NONE) res.problem = GeminiClient.Problem.EMPTY;
        return res;
    }

    /** The reply to go on from when the owner says "continue the code" later. */
    static String begun(CodeDesk.Version v) { return CodeReply.wholeLines("SAY: Done.\nFILE: " + v.name + "\n```" + v.lang + "\n" + v.code); }

    /** Collects the streamed words exactly (spaces at the start of a line matter in code) and shows them a few times a second. */
    private static final class Arriving extends LiveText {
        private static final long SHOW_MS = 250;
        private final StringBuilder raw = new StringBuilder();
        private final String had;
        private final Consumer<String> seen;
        private final BooleanSupplier wanted;
        private long shownAt;

        Arriving(String had, Consumer<String> seen, BooleanSupplier wanted) { this.had = had; this.seen = seen; this.wanted = wanted; }

        @Override synchronized void add(String chunk) {
            if (chunk == null) return;
            raw.append(chunk);
            if (!wanted.getAsBoolean()) { cancel(); return; }
            long now = SystemClock.elapsedRealtime();
            if (now - shownAt < SHOW_MS) return;
            shownAt = now;
            seen.accept(had == null ? raw.toString() : had + raw);
        }

        synchronized String raw() { return raw.toString(); }
    }
}
