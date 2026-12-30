package com.growthos.jarvis;

import android.content.Context;
import android.os.SystemClock;
import com.growthos.jarvis.GeminiClient.Problem;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * The chat on Jarvis's page asks the app's AI (JarvisNative.askAi), so the keys saved in Jarvis setup answer there too, one after
 * another when one is busy or fails. All keys are in one place, and none of them ever goes to the page.
 * Only words come back: a question asked here can't start anything on the phone.
 */
final class PageChat {
    private PageChat() { }

    /** A chat's last messages with one photo or PDF in them. */
    static final int MAX_CHARS = 12_000_000;
    /** Questions answered at the same time: the chat, and one of the page's tools next to it. */
    static final int AT_ONCE = 2;
    /** The reply's length in tokens: a usual one, and one the user asked to be long (an essay, code). */
    static final int USUAL = 2048, LONG = 8192;
    private static final int READ_MS = 20_000, FILE_READ_MS = 45_000;
    /** The words so far go to the page at most this often. */
    private static final long EVERY_MS = 120;
    static final String CUT_OFF = "\n\n(The answer was cut off here. Ask me to go on.)";

    private static final AtomicInteger running = new AtomicInteger();

    /** The AIs with a saved key, the one in use first ("Gemini, Groq"); "" when there is none. */
    static String ais(Context c) {
        if (!GeminiClient.hasKey(c)) return "";
        StringBuilder b = new StringBuilder();
        for (AiProvider p : providers(c)) b.append(b.length() == 0 ? "" : ", ").append(p.label);
        return b.toString();
    }

    private static List<AiProvider> providers(Context c) {
        AiProvider inUse = AiProvider.currentProvider(c);
        List<AiProvider> all = new ArrayList<>();
        all.add(inUse);
        all.addAll(NextKey.others(c, inUse));
        return all;
    }

    /**
     * Answers one question of the page. page gets {"id":…,"type":"part","text":…} with all the words so far while they arrive,
     * then "done" with the whole answer or "error" with the reason. Blocking; not on the main thread.
     */
    static void ask(Context c, String id, String json, Consumer<String> page) {
        JSONObject body = body(json);
        if (body == null) { tell(page, id, "error", "That message can't be sent. Try a shorter one, or a smaller file."); return; }
        if (running.incrementAndGet() > AT_ONCE) {
            running.decrementAndGet();
            tell(page, id, "error", "One moment, Boss. I'm still answering your last question.");
            return;
        }
        try {
            String file = fileType(body), text = file != null ? withFile(c, body, file) : withWords(c, body, id, page);
            if (text == null) tell(page, id, "error", file != null && GeminiClient.lastProblem == Problem.NO_KEY ? noReader(file) : GeminiClient.problemText());
            else tell(page, id, "done", text);
        } catch (RuntimeException e) {
            ErrorLog.ignored("PageChat.ask", e);
            tell(page, id, "error", "Sorry Boss, I couldn't answer that. Please try again.");
        } finally {
            running.decrementAndGet();
        }
    }

    /** Streamed, so the words are seen as they are written; else the whole answer at once. Null: no key answered. */
    private static String withWords(Context c, JSONObject body, String id, Consumer<String> page) {
        String key = GeminiClient.getKey(c);
        if (key.isEmpty() || !GeminiClient.online(c)) { GeminiClient.lastProblem = key.isEmpty() ? Problem.NO_KEY : Problem.OFFLINE; return Knowledge.offline(c, question(body)); }
        LiveText out = new LiveText() {
            private long told;

            @Override synchronized void add(String chunk) {
                super.add(chunk);
                long now = SystemClock.elapsedRealtime();
                if (now - told < EVERY_MS) return;
                told = now;
                tell(page, id, "part", text());
            }
        };
        try {
            AskAi.Done done = Knowledge.chat(c, key, body, READ_MS, out); // with today's news and Wikipedia when the answer may have changed
            if (!out.isEmpty()) return done.cut ? out.text() + CUT_OFF : out.text();
            return done.mark.isEmpty() ? null : done.mark; // the answer was the one word itself
        } catch (JSONException e) { ErrorLog.ignored("PageChat.withWords", e); return null; }
    }

    /** A photo or PDF goes only to an AI that can read it, the one in use first. Null: none could (NO_KEY), or the last problem. */
    private static String withFile(Context c, JSONObject body, String type) {
        if (!GeminiClient.online(c)) { GeminiClient.lastProblem = Problem.OFFLINE; return null; }
        Problem why = Problem.NO_KEY;
        for (AiProvider p : providers(c)) {
            boolean inUse = p == AiProvider.currentProvider(c);
            AiProvider.Choice ch = inUse ? AiProvider.current(c) : AiProvider.choiceFor(c, p);
            String key = inUse ? GeminiClient.getKey(c) : NextKey.key(c, p);
            if (key.isEmpty() || !reads(ch, type)) continue;
            String text = GeminiClient.generateWith(c, key, ch, body, FILE_READ_MS, FILE_READ_MS + 15_000L, t -> !t.trim().isEmpty(), NextKey.NO_WAIT, null);
            if (text != null) return text;
            why = GeminiClient.lastProblem;
        }
        GeminiClient.lastProblem = why;
        return null;
    }

    private static boolean reads(AiProvider.Choice ch, String type) {
        return type.startsWith("image/") ? AiRoute.looks(ch) : type.equals("application/pdf") && ch.provider.kind != AiProvider.Kind.OPENAI;
    }

    private static String noReader(String type) {
        return "None of your saved AI keys can read " + (type.startsWith("image/") ? "a photo" : "this file") + ", Boss. Add a Gemini key in Jarvis setup.";
    }

    private static void tell(Consumer<String> page, String id, String type, String text) {
        try { page.accept(new JSONObject().put("id", id).put("type", type).put("text", text).toString()); }
        catch (JSONException e) { ErrorLog.ignored("PageChat.tell", e); } // never: only strings go in
    }

    // ---- Plain Java (PageChatTest) ----

    /**
     * The request for the AI. Only the instructions and the messages are taken from the page: {"system":…,"contents":[{"role",
     * "parts":[{"text"} or {"inlineData":{"mimeType","data"}}]}],"long":…}. A text file is put in as words. Null when it isn't a question.
     */
    static JSONObject body(String json) {
        if (json == null || json.length() > MAX_CHARS) return null;
        try {
            JSONObject in = new JSONObject(json);
            JSONArray turns = in.getJSONArray("contents"), contents = new JSONArray();
            for (int i = 0; i < turns.length(); i++) {
                JSONObject turn = turns.getJSONObject(i);
                JSONArray from = turn.getJSONArray("parts"), parts = new JSONArray();
                for (int k = 0; k < from.length(); k++) {
                    JSONObject file = from.getJSONObject(k).optJSONObject("inlineData");
                    String text = file == null ? from.getJSONObject(k).optString("text", "") : words(file);
                    if (!text.isEmpty()) parts.put(new JSONObject().put("text", text));
                    else if (file != null) parts.put(new JSONObject().put("inlineData", new JSONObject().put("mimeType", file.getString("mimeType")).put("data", file.getString("data"))));
                }
                if (parts.length() > 0) contents.put(new JSONObject().put("role", "model".equals(turn.optString("role")) ? "model" : "user").put("parts", parts));
            }
            if (contents.length() == 0) return null;
            JSONObject body = new JSONObject().put("contents", contents)
                    .put("generationConfig", new JSONObject().put("maxOutputTokens", in.optBoolean("long") ? LONG : USUAL));
            String system = in.optString("system", "");
            return system.isEmpty() ? body : body.put("systemInstruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", system))));
        } catch (JSONException | IllegalArgumentException e) {
            return null;
        }
    }

    /** The words asked last. */
    static String question(JSONObject body) {
        JSONArray turns = body.optJSONArray("contents"), parts = turns.optJSONObject(turns.length() - 1).optJSONArray("parts");
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < parts.length(); i++) b.append(b.length() == 0 ? "" : " ").append(parts.optJSONObject(i).optString("text", ""));
        return b.toString().trim();
    }

    /** The page's instructions, or "". */
    static String system(JSONObject body) {
        JSONObject s = body.optJSONObject("systemInstruction");
        return s == null ? "" : s.optJSONArray("parts").optJSONObject(0).optString("text", "");
    }

    /** The same request with these instructions. */
    static JSONObject with(JSONObject body, String system) throws JSONException {
        return new JSONObject().put("contents", body.getJSONArray("contents")).put("generationConfig", body.getJSONObject("generationConfig"))
                .put("systemInstruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", system.trim()))));
    }

    /** A text file's words, which every AI can read; "" for a photo or PDF. */
    private static String words(JSONObject file) {
        return file.optString("mimeType").startsWith("text/") ? new String(Base64.getMimeDecoder().decode(file.optString("data")), StandardCharsets.UTF_8) : "";
    }

    /** The type of the photo or PDF in the messages, or null. */
    static String fileType(JSONObject body) {
        JSONArray turns = body.optJSONArray("contents");
        for (int i = turns == null ? -1 : turns.length() - 1; i >= 0; i--) {
            JSONArray parts = turns.optJSONObject(i).optJSONArray("parts");
            for (int k = 0; parts != null && k < parts.length(); k++) {
                JSONObject file = parts.optJSONObject(k).optJSONObject("inlineData");
                if (file != null) return file.optString("mimeType");
            }
        }
        return null;
    }
}
