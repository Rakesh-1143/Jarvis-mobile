package com.growthos.jarvis;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Bring your own Claude key: when the saved AI key is an Anthropic key ("sk-ant-..."), every request that Jarvis
 * builds for Gemini goes to Claude instead. The Gemini-shaped request is translated here, so the brain, the screen
 * agent, "what am I looking at" and live answers all work with either key. The key is the user's own and is only
 * sent to api.anthropic.com. Plain HTTP (like the Gemini calls) keeps the APK small; the translation is plain Java
 * and unit-tested.
 */
final class ClaudeClient {
    static final String URL_MESSAGES = "https://api.anthropic.com/v1/messages";
    static final String MODEL = "claude-opus-5-5";
    /** Refused requests are retried by Anthropic on a model picked for that kind of refusal. */
    static final String FALLBACK_BETA = "server-side-fallback-2026-07-01";

    private ClaudeClient() {}

    static boolean isClaudeKey(String key) { return key != null && key.trim().startsWith("sk-ant-"); }

    /**
     * The Claude Messages request for a Gemini generateContent request: system instruction, turns ("model" becomes
     * "assistant"), images and PDFs, the reply length, JSON-only replies and Google Search (as Claude's web search).
     */
    static JSONObject fromGemini(JSONObject g, boolean withFallbacks) throws Exception {
        JSONObject out = new JSONObject().put("model", MODEL);
        StringBuilder sys = new StringBuilder();
        JSONObject si = g.optJSONObject("systemInstruction");
        JSONArray sp = si == null ? null : si.optJSONArray("parts");
        if (sp != null) for (int i = 0; i < sp.length(); i++) { String t = sp.getJSONObject(i).optString("text", ""); if (!t.isEmpty()) sys.append(sys.length() > 0 ? "\n" : "").append(t); }
        JSONObject cfg = g.optJSONObject("generationConfig");
        if (cfg != null && "application/json".equals(cfg.optString("responseMimeType"))) sys.append(sys.length() > 0 ? "\n" : "").append("Reply with only the JSON object: no other words and no code fences.");
        if (sys.length() > 0) out.put("system", sys.toString());

        JSONArray messages = new JSONArray();
        JSONArray contents = g.optJSONArray("contents");
        String lastRole = null;
        JSONArray lastContent = null;
        for (int i = 0; contents != null && i < contents.length(); i++) {
            JSONObject turn = contents.getJSONObject(i);
            String role = "model".equals(turn.optString("role")) ? "assistant" : "user";
            JSONArray blocks = blocks(turn.optJSONArray("parts"));
            if (blocks.length() == 0) continue;
            if (messages.length() == 0 && role.equals("assistant")) continue; // Claude's first turn must be the user's
            if (role.equals(lastRole)) { for (int b = 0; b < blocks.length(); b++) lastContent.put(blocks.get(b)); continue; }
            messages.put(new JSONObject().put("role", role).put("content", blocks));
            lastRole = role;
            lastContent = blocks;
        }
        // A last assistant turn would be a prefill, which current models refuse: drop it.
        if (messages.length() > 0 && "assistant".equals(lastRole)) messages.remove(messages.length() - 1);
        out.put("messages", messages);

        // Thinking is always on for this model and counts toward max_tokens: leave room above the visible reply.
        int visible = cfg == null ? 1024 : cfg.optInt("maxOutputTokens", 1024);
        out.put("max_tokens", Math.max(2048, visible * 3));
        // A voice reply must be quick: low effort keeps thinking short. Reading what a request means thinks a bit more.
        out.put("output_config", new JSONObject().put("effort", GeminiClient.deep(g) ? "medium" : "low"));

        JSONArray tools = g.optJSONArray("tools");
        for (int i = 0; tools != null && i < tools.length(); i++) {
            JSONObject t = tools.optJSONObject(i);
            if (t != null && (t.has("google_search") || t.has("googleSearch"))) {
                out.put("tools", new JSONArray().put(new JSONObject().put("type", "web_search_20260318").put("name", "web_search").put("max_uses", 3)));
                break;
            }
        }
        // Speed: Claude keeps the read start of the request (rules, apps, earlier turns) for a few minutes, so the next
        // request in a conversation starts answering sooner. Too short a request is simply not cached.
        out.put("cache_control", new JSONObject().put("type", "ephemeral"));
        if (withFallbacks) out.put("fallbacks", "default");
        return out;
    }

    private static JSONArray blocks(JSONArray parts) throws Exception {
        JSONArray out = new JSONArray();
        for (int i = 0; parts != null && i < parts.length(); i++) {
            JSONObject p = parts.getJSONObject(i);
            if (p.optBoolean("thought", false)) continue;
            if (p.has("text")) { String t = p.optString("text", ""); if (!t.isEmpty()) out.put(new JSONObject().put("type", "text").put("text", t)); continue; }
            JSONObject data = p.optJSONObject("inlineData");
            if (data == null) data = p.optJSONObject("inline_data");
            if (data == null) continue;
            String mime = data.optString("mimeType", data.optString("mime_type", ""));
            JSONObject source = new JSONObject().put("type", "base64").put("media_type", mime).put("data", data.optString("data", ""));
            if (mime.startsWith("image/")) out.put(new JSONObject().put("type", "image").put("source", source));
            else if (mime.equals("application/pdf")) out.put(new JSONObject().put("type", "document").put("source", source));
        }
        return out;
    }

    /** The reply's text blocks joined (web search results and thinking are skipped). Throws when refused or empty. */
    static String replyText(JSONObject r) throws Exception {
        if ("refusal".equals(r.optString("stop_reason"))) throw new Exception("refused");
        JSONArray content = r.getJSONArray("content");
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < content.length(); i++) {
            JSONObject block = content.getJSONObject(i);
            if ("text".equals(block.optString("type"))) b.append(block.optString("text", ""));
        }
        if (b.toString().trim().isEmpty()) throw new Exception("empty");
        return b.toString();
    }

    /** Which problem an error reply means (null = try again). */
    static GeminiClient.Problem problemFor(int code, String body) {
        String b = body == null ? "" : body.toLowerCase(Locale.ROOT);
        if (code == 401 || code == 403 || b.contains("authentication_error") || b.contains("invalid x-api-key")) return GeminiClient.Problem.BAD_KEY;
        if (b.contains("credit balance")) return GeminiClient.Problem.NO_CREDIT;
        if (code == 429) return GeminiClient.Problem.RATE_LIMIT;
        if (code == 404) return GeminiClient.Problem.NO_MODEL;
        if (code == -2) return GeminiClient.Problem.TIMEOUT;
        if (code == 400) return GeminiClient.Problem.EMPTY; // a request Claude won't take: retrying won't help
        return null; // 500, 529 overloaded, network hiccup
    }

    private static final class Reply { int code = -1; String body = ""; long retryAfterMs = -1; }

    private static Reply post(String key, JSONObject body, boolean beta, int readMs) {
        Reply r = new Reply();
        HttpURLConnection h = null;
        try {
            h = (HttpURLConnection) new URL(URL_MESSAGES).openConnection();
            h.setConnectTimeout(8000); h.setReadTimeout(readMs);
            h.setRequestMethod("POST"); h.setDoOutput(true);
            h.setRequestProperty("Content-Type", "application/json");
            h.setRequestProperty("x-api-key", key);
            h.setRequestProperty("anthropic-version", "2023-06-01");
            if (beta) h.setRequestProperty("anthropic-beta", FALLBACK_BETA);
            try (OutputStream o = h.getOutputStream()) { o.write(body.toString().getBytes(StandardCharsets.UTF_8)); }
            r.code = h.getResponseCode();
            String ra = h.getHeaderField("retry-after");
            if (ra != null) { try { r.retryAfterMs = (long) (Double.parseDouble(ra.trim()) * 1000); } catch (NumberFormatException ignored) { /* an HTTP date instead of seconds: use our own wait */ } }
            r.body = read(r.code >= 400 ? h.getErrorStream() : h.getInputStream());
            Speed.lastNetAt = android.os.SystemClock.elapsedRealtime();
        } catch (java.net.SocketTimeoutException e) {
            r.code = -2;
        } catch (Exception e) {
            r.code = -1;
        } finally {
            // A reply read to the end keeps the connection open for the next request; only a failed one is dropped.
            if (h != null && r.code < 0) h.disconnect();
        }
        return r;
    }

    private static volatile boolean noFallbacks;

    /**
     * Sends a Gemini-shaped request to Claude, retrying busy and rate-limited replies within budgetMs. Returns text
     * that passes check, or null with GeminiClient.lastProblem set. Blocking; never call on the main thread.
     */
    static String generate(String key, JSONObject gemini, int readMs, long budgetMs, GeminiClient.Check check, GeminiClient.WaitListener onWait) {
        long deadline = android.os.SystemClock.elapsedRealtime() + budgetMs;
        GeminiClient.Problem worst = GeminiClient.Problem.BUSY;
        for (int attempt = 0; attempt < 3; attempt++) {
            long now = android.os.SystemClock.elapsedRealtime();
            if (now > deadline - 1500) break;
            boolean beta = !noFallbacks;
            JSONObject body;
            try { body = fromGemini(gemini, beta); } catch (Exception e) { GeminiClient.lastProblem = GeminiClient.Problem.EMPTY; return null; }
            Reply r = post(key, body, beta, (int) Math.max(4000, Math.min(readMs, deadline - now)));
            if (r.code == 400 && beta && r.body.toLowerCase(Locale.ROOT).contains("fallback")) {
                noFallbacks = true; // this account can't use fallbacks: ask again without them
                attempt--;
                continue;
            }
            if (r.code == 200) {
                try {
                    String text = replyText(new JSONObject(r.body));
                    if (check == null || check.ok(text)) { GeminiClient.lastProblem = GeminiClient.Problem.NONE; return text; }
                } catch (Exception ex) { ErrorLog.ignored("ClaudeClient.generate", ex); }
                worst = GeminiClient.Problem.EMPTY;
                continue;
            }
            GeminiClient.Problem p = problemFor(r.code, r.body);
            if (p != null && p != GeminiClient.Problem.RATE_LIMIT && p != GeminiClient.Problem.TIMEOUT) { GeminiClient.lastProblem = p; return null; }
            if (p != null) worst = p;
            long wait = r.retryAfterMs > 0 ? r.retryAfterMs : 1500L * (attempt + 1);
            now = android.os.SystemClock.elapsedRealtime();
            if (now + wait > deadline - 3000) break;
            if (onWait != null && wait >= 3000) onWait.waiting(wait);
            try { Thread.sleep(wait); } catch (InterruptedException e) { break; }
        }
        GeminiClient.lastProblem = worst;
        return null;
    }

    private static String read(InputStream in) throws Exception {
        if (in == null) return "";
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[4096]; int n;
        while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
        in.close();
        return b.toString("UTF-8");
    }
}
