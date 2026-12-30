package com.growthos.jarvis;

import static com.growthos.jarvis.Streams.read;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * One client for every service that speaks the OpenAI chat-completions format: OpenAI (ChatGPT), xAI Grok,
 * OpenRouter, Groq, DeepSeek, Mistral and any OpenAI-compatible address. The Gemini-shaped requests Jarvis builds are
 * translated here (like ClaudeClient does), so the brain, the screen agent, "what am I looking at" and live answers
 * work with whichever service the owner picked. The key is sent only to that service's address, as a Bearer token.
 * Streaming (stream=true, server-sent events) lets the screen agent act on the first step while the reply arrives.
 * The translation and the stream reading are plain Java and unit-tested.
 */
final class OpenAiClient {
    private OpenAiClient() { }

    /** Request settings a service refused once (e.g. "temperature" on a reasoning model): left out from then on. */
    private static final Set<String> refused = ConcurrentHashMap.newKeySet();
    /** Models that refused pictures: asked with the screen's text only from then on. */
    private static final Set<String> blind = ConcurrentHashMap.newKeySet();

    static final String NO_IMAGE_NOTE = "(A screenshot was taken, but this model can't see pictures: use the screen text.)";
    static final String NO_SEARCH_NOTE = "You can't search the web: if the answer needs facts newer than what you know, say so in one short sentence.";

    /** Options for one request. */
    static final class Opts {
        AiProvider provider = AiProvider.OPENAI;
        String model = "";
        boolean images = true, stream;
        Set<String> drop = java.util.Collections.emptySet();
        /** The most reply tokens this model takes (learned from a refused request), or 0 = no known cap. */
        int cap;
    }

    /**
     * The chat-completions request for a Gemini generateContent request: system instruction (with a JSON-only note
     * when JSON was asked for), turns ("model" becomes "assistant"), pictures as data URLs (or a note when the model
     * can't see them), the reply length (with room for thinking) and the temperature.
     */
    static JSONObject fromGemini(JSONObject g, Opts o) throws Exception {
        JSONObject out = new JSONObject().put("model", o.model);
        StringBuilder sys = new StringBuilder();
        JSONObject si = g.optJSONObject("systemInstruction");
        JSONArray sp = si == null ? null : si.optJSONArray("parts");
        if (sp != null) for (int i = 0; i < sp.length(); i++) add(sys, sp.getJSONObject(i).optString("text", ""));
        JSONObject cfg = g.optJSONObject("generationConfig");
        boolean json = cfg != null && "application/json".equals(cfg.optString("responseMimeType"));
        if (json) add(sys, "Reply with only the JSON object: no other words and no code fences.");
        if (wantsSearch(g)) add(sys, NO_SEARCH_NOTE);

        JSONArray messages = new JSONArray();
        if (sys.length() > 0) messages.put(new JSONObject().put("role", "system").put("content", sys.toString()));
        JSONArray contents = g.optJSONArray("contents");
        String lastRole = null;
        JSONArray lastParts = null;
        for (int i = 0; contents != null && i < contents.length(); i++) {
            JSONObject turn = contents.getJSONObject(i);
            String role = "model".equals(turn.optString("role")) ? "assistant" : "user";
            JSONArray parts = parts(turn.optJSONArray("parts"), o.images && !"assistant".equals(role), o.provider == AiProvider.MISTRAL);
            if (parts.length() == 0) continue;
            if (role.equals(lastRole)) { for (int b = 0; b < parts.length(); b++) lastParts.put(parts.get(b)); continue; }
            messages.put(new JSONObject().put("role", role).put("content", parts));
            lastRole = role;
            lastParts = parts;
        }
        // Some services refuse a conversation that ends with the assistant: the reply is always the next turn.
        if ("assistant".equals(lastRole)) messages.remove(messages.length() - 1);
        for (int i = 0; i < messages.length(); i++) simplify(messages.getJSONObject(i));
        out.put("messages", messages);

        int visible = cfg == null ? 1024 : cfg.optInt("maxOutputTokens", 1024);
        Think think = think(o.provider, o.model);
        boolean deep = GeminiClient.deep(g);
        // Newer models think before answering, and thinking counts toward the limit: leave room above the reply, more
        // for a model that always thinks (a reply cut off while thinking has no words at all). A cap costs no time.
        int room = think == Think.NONE ? Math.max(2048, visible * 3) : Math.max(4096, visible * 4);
        // A free model writes slowly, so thinking first would hold a voice answer back for up to a minute: it is told not to
        // think. It then needs no extra room, and OpenRouter only asks models that can write as much as the limit says.
        boolean noThinking = AiProvider.free(o.provider, o.model) && !o.drop.contains(MUST_THINK);
        if (noThinking) room = Math.max(2048, visible);
        // Groq counts the length asked for against a free key's few tokens a minute. A command or a spoken answer is short, so
        // asking for less keeps room for the next question; code (CodeWriter) needs all of it.
        if (o.provider == AiProvider.GROQ && think == Think.EFFORT && (json || visible <= PageChat.USUAL)) room = !json && visible <= AskAi.LENGTH ? 1536 : json || visible <= 1024 ? 2048 : 4096;
        if (o.cap > 0) room = Math.min(room, o.cap);
        // OpenAI's own service and its reasoning models elsewhere (an own address such as Azure) take only
        // max_completion_tokens; every other service takes max_tokens.
        boolean newField = o.provider == AiProvider.OPENAI || think == Think.OPENAI;
        String lengthField = (newField && !o.drop.contains("max_completion_tokens")) || o.drop.contains("max_tokens") ? "max_completion_tokens" : "max_tokens";
        // Both length settings refused: the service's own limit applies.
        if (!(o.drop.contains("max_tokens") && o.drop.contains("max_completion_tokens"))) out.put(lengthField, room);
        // A voice reply must be quick: models that think get the lowest effort that still reads requests well.
        String effort = noThinking ? "none" : effort(think, o.provider, o.model, deep);
        if (think == Think.ROUTER && !o.drop.contains("reasoning")) out.put("reasoning", new JSONObject().put("effort", effort));
        else if (effort != null && !o.drop.contains("reasoning_effort")) out.put("reasoning_effort", effort);
        // OpenAI's reasoning models refuse any temperature but the default.
        if (think != Think.OPENAI && cfg != null && cfg.has("temperature") && !o.drop.contains("temperature")) out.put("temperature", cfg.optDouble("temperature", 0.3));
        if (o.stream) out.put("stream", true);
        return out;
    }

    /**
     * How a model thinks, which decides the request's settings. OPENAI: OpenAI's reasoning models (o-series, gpt-5 and
     * newer; also on an own address): max_completion_tokens and reasoning_effort, no temperature. EFFORT: thinks by
     * default and takes reasoning_effort (Grok 4.5 and newer, which think at "high" unless told; DeepSeek, which thinks
     * at "high" unless told; gpt-oss and Qwen on Groq). ROUTER: OpenRouter's own "reasoning" setting, which it passes to models
     * that think and ignores for the rest. NONE: none of these. Plain Java.
     */
    enum Think { NONE, OPENAI, EFFORT, ROUTER }

    static Think think(AiProvider p, String model) {
        String m = bare(model);
        switch (p) {
            case OPENAI: case CUSTOM: return openAiReasoner(m) ? Think.OPENAI : Think.NONE;
            case GROK: return grokThinks(m) ? Think.EFFORT : Think.NONE;
            case DEEPSEEK: return m.startsWith("deepseek-chat") ? Think.NONE : Think.EFFORT; // deepseek-chat: the old name for not thinking
            case GROQ: return m.startsWith("gpt-oss") || m.startsWith("qwen3") ? Think.EFFORT : Think.NONE;
            case OPENROUTER: return Think.ROUTER;
            default: return Think.NONE;
        }
    }

    /** The model's own name, without a service's "vendor/" part, in lower case. */
    static String bare(String model) {
        String m = model == null ? "" : model.trim().toLowerCase(Locale.ROOT);
        return m.substring(m.lastIndexOf('/') + 1);
    }

    private static final java.util.regex.Pattern GPT = java.util.regex.Pattern.compile("gpt-(\\d+).*");
    private static final java.util.regex.Pattern GROK = java.util.regex.Pattern.compile("grok-(\\d+)(?:\\.(\\d+))?");

    /** OpenAI's reasoning models: o1, o3, o4-mini, …, and gpt-5 and newer (not the "-chat" ones, which don't reason). */
    static boolean openAiReasoner(String bare) {
        if (bare.matches("o\\d+.*")) return true;
        java.util.regex.Matcher m = GPT.matcher(bare);
        if (!m.matches() || bare.contains("-chat")) return false;
        try { return Integer.parseInt(m.group(1)) >= 5; } catch (NumberFormatException e) { return false; }
    }

    /** Grok models that take reasoning_effort: grok-3-mini, and grok-4.5 and newer ("grok-4.7", "grok-5"). */
    static boolean grokThinks(String bare) {
        if (bare.startsWith("grok-3-mini")) return true;
        java.util.regex.Matcher m = GROK.matcher(bare);
        if (!m.lookingAt()) return false;
        // "grok-4-0709" and "grok-4-1-fast" (dashes, older) count as 4.0.
        try {
            int major = Integer.parseInt(m.group(1)), minor = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
            return major > 4 || (major == 4 && minor >= 5);
        } catch (NumberFormatException e) { return false; }
    }

    /** The effort to ask for, in each service's own words, or null to send none. */
    static String effort(Think think, AiProvider p, String model, boolean deep) {
        switch (think) {
            case OPENAI: case ROUTER: return deep ? "medium" : "low";
            case EFFORT:
                if (p == AiProvider.DEEPSEEK) return deep ? "high" : "low"; // DeepSeek takes low, high or max
                if (bare(model).startsWith("grok-3-mini")) return deep ? "high" : "low"; // grok-3-mini takes low or high
                if (bare(model).startsWith("qwen")) return "none"; // it would write its thinking into the answer
                return deep ? "medium" : "low";
            default: return null;
        }
    }

    private static void add(StringBuilder b, String t) { if (t != null && !t.isEmpty()) b.append(b.length() > 0 ? "\n" : "").append(t); }

    static boolean wantsSearch(JSONObject g) {
        JSONArray tools = g.optJSONArray("tools");
        for (int i = 0; tools != null && i < tools.length(); i++) {
            JSONObject t = tools.optJSONObject(i);
            if (t != null && (t.has("google_search") || t.has("googleSearch"))) return true;
        }
        return false;
    }

    private static JSONArray parts(JSONArray parts, boolean images, boolean plainUrl) throws Exception {
        JSONArray out = new JSONArray();
        boolean noted = false;
        for (int i = 0; parts != null && i < parts.length(); i++) {
            JSONObject p = parts.getJSONObject(i);
            if (p.optBoolean("thought", false)) continue;
            if (p.has("text")) { String t = p.optString("text", ""); if (!t.isEmpty()) out.put(new JSONObject().put("type", "text").put("text", t)); continue; }
            JSONObject data = p.optJSONObject("inlineData");
            if (data == null) data = p.optJSONObject("inline_data");
            if (data == null) continue;
            String mime = data.optString("mimeType", data.optString("mime_type", ""));
            if (images && mime.startsWith("image/")) {
                String url = "data:" + mime + ";base64," + data.optString("data", "");
                // Mistral takes the picture's address as a plain string; the others as {"url": ...}.
                out.put(new JSONObject().put("type", "image_url").put("image_url", plainUrl ? url : new JSONObject().put("url", url)));
            } else if (!noted) {
                out.put(new JSONObject().put("type", "text").put("text", NO_IMAGE_NOTE));
                noted = true;
            }
        }
        return out;
    }

    /** A turn of text only is sent as one plain string, which every compatible service takes. */
    private static void simplify(JSONObject msg) throws Exception {
        Object c = msg.get("content");
        if (!(c instanceof JSONArray)) return;
        JSONArray a = (JSONArray) c;
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < a.length(); i++) {
            JSONObject part = a.getJSONObject(i);
            if (!"text".equals(part.optString("type"))) return;
            add(b, part.optString("text", ""));
        }
        msg.put("content", b.toString());
    }

    /** The reply's text. Throws when refused or empty. */
    static String replyText(JSONObject r) throws Exception {
        JSONObject msg = r.getJSONArray("choices").getJSONObject(0).getJSONObject("message");
        String refusal = msg.optString("refusal", "");
        if (!refusal.isEmpty() && !"null".equals(refusal)) throw new Exception("refused");
        String text = textOf(msg.opt("content"));
        if (text.trim().isEmpty()) throw new Exception("empty");
        return text;
    }

    /** Content as a string, or as a list of parts (Mistral can send parts; thinking parts are skipped). */
    private static String textOf(Object c) {
        if (c instanceof String) return (String) c;
        if (!(c instanceof JSONArray)) return "";
        JSONArray a = (JSONArray) c;
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < a.length(); i++) {
            JSONObject p = a.optJSONObject(i);
            if (p != null && "text".equals(p.optString("type", "text"))) b.append(p.optString("text", ""));
        }
        return b.toString();
    }

    /** The answer words in one streamed event ("data: {...}" without "data:"), or "" (thinking, the end marker, errors). */
    static String streamedText(String data) {
        if (data == null || data.isEmpty() || data.equals("[DONE]")) return "";
        try {
            JSONArray ch = new JSONObject(data).optJSONArray("choices");
            JSONObject first = ch == null || ch.length() == 0 ? null : ch.optJSONObject(0);
            JSONObject delta = first == null ? null : first.optJSONObject("delta");
            return delta == null ? "" : textOf(delta.opt("content"));
        } catch (Exception e) { return ""; }
    }

    /** True when a streamed event is an error the service sent after the stream began. */
    static boolean streamedError(String data) {
        if (data == null || !data.startsWith("{")) return false;
        try { return new JSONObject(data).has("error"); } catch (Exception e) { return false; }
    }

    /** Which problem an error reply means (null = try again). */
    static GeminiClient.Problem problemFor(int code, String body) {
        String b = body == null ? "" : body.toLowerCase(Locale.ROOT);
        if (code == 429 && freeLimit(body)) return b.contains("per-day") ? GeminiClient.Problem.DAILY_LIMIT : GeminiClient.Problem.RATE_LIMIT;
        if (code == 404 && b.contains("data policy")) return GeminiClient.Problem.PRIVACY;
        if (b.contains("insufficient_quota") || b.contains("insufficient balance") || b.contains("credit") || code == 402) return GeminiClient.Problem.NO_CREDIT;
        if (code == 401 || code == 403 || b.contains("invalid_api_key") || b.contains("incorrect api key") || b.contains("invalid api key")) return GeminiClient.Problem.BAD_KEY;
        if (code == 429) return b.contains("per day") || b.contains("tokens per day") || b.contains("requests per day") || b.contains("(rpd)") || b.contains("(tpd)") ? GeminiClient.Problem.DAILY_LIMIT : GeminiClient.Problem.RATE_LIMIT;
        if (modelMissing(code, b)) return GeminiClient.Problem.NO_MODEL;
        if (code == -2) return GeminiClient.Problem.TIMEOUT;
        if (code == 400 || code == 413 || code == 422) return GeminiClient.Problem.EMPTY; // a request the service won't take: retrying won't help
        return null; // 500, 502, 503 busy, network hiccup
    }

    /**
     * True when OpenRouter says the account's free requests are used up ("free-models-per-min", "free-models-per-day. Add
     * 10 credits to unlock 1000 free model requests per day"). That counts for every free model, so asking another one
     * doesn't help; one busy free model ("temporarily rate-limited upstream") is not this.
     */
    static boolean freeLimit(String body) { return body != null && body.contains("free-models-per-"); }

    static boolean modelMissing(int code, String lowerBody) {
        return code == 404 || lowerBody.contains("model_not_found") || lowerBody.contains("does not exist") || lowerBody.contains("invalid model") || lowerBody.contains("not a valid model")
                || lowerBody.contains("no endpoints found") || lowerBody.contains("unknown model") || lowerBody.contains("model not found") || lowerBody.contains("decommissioned");
    }

    /** A request setting this 400 reply complains about, which can be left out and asked again, or null. */
    static String refusedSetting(int code, String body) {
        if (code != 400 && code != 422) return null;
        String b = body == null ? "" : body.toLowerCase(Locale.ROOT);
        if (b.contains("reasoning is mandatory")) return MUST_THINK;
        if (!(b.contains("unsupported") || b.contains("not supported") || b.contains("unrecognized") || b.contains("unknown") || b.contains("extra") || b.contains("invalid"))) return null;
        // "'max_tokens' is not supported. Use 'max_completion_tokens' instead": the setting named first is the refused one.
        // A setting in quotes counts first ("Argument not supported: `reasoning_effort`"), so a plain word in the
        // message ("reasoning models don't take 'temperature'") isn't taken for the setting; "reasoning" (OpenRouter's
        // own setting) counts only in quotes, as the word alone is common in these messages.
        String found = null;
        int at = Integer.MAX_VALUE;
        for (String s : SETTINGS) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("['\"`]" + s + "['\"`\\\\]").matcher(b);
            if (m.find() && m.start() < at) { at = m.start(); found = s; }
        }
        if (found != null) return found;
        for (String s : SETTINGS) {
            if (s.equals("reasoning")) continue;
            int i = b.indexOf(s);
            if (i >= 0 && i < at) { at = i; found = s; }
        }
        return found;
    }

    /** Remembered like a refused setting: this free model can't be told not to think ("Reasoning is mandatory for this endpoint"). */
    static final String MUST_THINK = "no_thinking";

    /** Request settings that can be left out when refused; a longer name before one it contains, which wins a tie. */
    private static final String[] SETTINGS = {"max_completion_tokens", "max_tokens", "reasoning_effort", "reasoning", "temperature"};

    /**
     * True when a refused request says the model can't take pictures: a 400 that names pictures, or OpenRouter's 404
     * "No endpoints found that support image input" for a text-only model.
     */
    static boolean refusedImages(int code, String body) {
        String b = body == null ? "" : body.toLowerCase(Locale.ROOT);
        if (code == 404) return b.contains("image input") || b.contains("support image");
        if (code != 400 && code != 422) return false;
        return b.contains("image") || b.contains("vision") || b.contains("multimodal") || b.contains("image_url");
    }

    private static final java.util.regex.Pattern LIMIT = java.util.regex.Pattern.compile(
            "(?:<=|less than or equal to|at most|can only afford|maximum value for `?max_[a-z_]*`? is|range of max_[a-z_]* is \\[1, ?|\\[1, ?)\\s*`?(\\d{3,7})");

    /**
     * The reply length a 400 reply says this model allows at most ("`max_tokens` must be less than or equal to
     * `8192`", "the valid range of max_tokens is [1, 8192]", "supports at most 16384 completion tokens"), or
     * OpenRouter's 402 "requires more credits, or fewer max_tokens ... can only afford 3000", or -1. Asking for more
     * than that is refused every time, so the next request asks for that much. Plain Java.
     */
    static int lengthLimit(int code, String body) {
        if (code != 400 && code != 422 && code != 402) return -1;
        String b = body == null ? "" : body.toLowerCase(Locale.ROOT);
        if (!(b.contains("max_tokens") || b.contains("max_completion_tokens") || b.contains("completion tokens"))) return -1;
        java.util.regex.Matcher m = LIMIT.matcher(b);
        if (!m.find()) return -1;
        try { int n = Integer.parseInt(m.group(1)); return n >= 256 ? n : -1; } catch (NumberFormatException e) { return -1; }
    }

    private static final java.util.regex.Pattern TOO_LARGE = java.util.regex.Pattern.compile("request too large.*?limit (\\d{3,7}), requested (\\d{3,8})");

    /**
     * Groq counts the reply length asked for against a key's tokens a minute, and a free key has few: "Request too large
     * for model ... on tokens per minute (TPM): Limit 8000, Requested 20300". The length that would have fitted, or -1
     * when the question itself is too long. asked = the length asked for. Plain Java.
     */
    static int lengthLeft(int code, String body, int asked) {
        java.util.regex.Matcher m = TOO_LARGE.matcher(code != 413 || body == null ? "" : body.toLowerCase(Locale.ROOT));
        if (!m.find()) return -1;
        int left = asked - 100 + Integer.parseInt(m.group(1)) - Integer.parseInt(m.group(2));
        return left >= 1024 ? left : -1;
    }

    /** Learned reply-length caps, per service and model. */
    private static final java.util.Map<String, Integer> caps = new ConcurrentHashMap<>();

    /**
     * The models to try: the chosen one, then the service's default (when the chosen one doesn't exist or is busy). On
     * OpenRouter a free one is followed by free ones only, which never cost money, and a paid one by a paid one only:
     * the companies behind free models may keep what they are sent, and the owner didn't pick one of those. On Groq every
     * other model follows, because each has its own free limit: a key answers about three times as many questions.
     */
    static String[] models(AiProvider p, String chosen) {
        String first = chosen == null || chosen.isEmpty() ? p.defaultModel() : chosen;
        java.util.LinkedHashSet<String> ms = new java.util.LinkedHashSet<>();
        ms.add(first);
        ms.add(p == AiProvider.OPENROUTER && !AiProvider.free(p, first) ? AiProvider.PAID_BACKUP : p.defaultModel());
        if (AiProvider.free(p, first)) ms.add(AiProvider.ANY_FREE);
        if (p == AiProvider.GROQ) ms.addAll(java.util.Arrays.asList(p.models));
        ms.remove("");
        return ms.toArray(new String[0]);
    }

    /** Models that were just busy, too slow, at their limit or gone, and until when: they are asked last so nobody waits for them again. */
    static final java.util.Map<String, Long> resting = new ConcurrentHashMap<>(); // package-private for OpenRouterFreeKeyTest
    static final long REST_MS = 60_000, REST_DAY_MS = 60 * 60_000L;

    /** The same models, the resting ones last. Plain Java. */
    static String[] restedLast(String[] ms, java.util.Map<String, Long> resting, long now) {
        java.util.List<String> first = new java.util.ArrayList<>(), last = new java.util.ArrayList<>();
        for (String m : ms) { Long until = resting.get(m); (until != null && until > now ? last : first).add(m); }
        first.addAll(last);
        return first.toArray(new String[0]);
    }

    /**
     * True when the next model is asked at once: the service doesn't have this one, the owner's privacy settings on
     * OpenRouter leave it out, or it is busy, too slow or at its own limit. A free model then rests for a minute; one of
     * Groq's that is gone, or has used up its day, for an hour.
     */
    private static boolean moveOn(AiProvider who, String model, GeminiClient.Problem p, int code, String body) {
        boolean next = gone(p) || fallsBack(p, code, body), groq = who == AiProvider.GROQ;
        if (next && (groq || AiProvider.free(who, model)))
            resting.put(model, android.os.SystemClock.elapsedRealtime() + (groq && (gone(p) || p == GeminiClient.Problem.DAILY_LIMIT) ? REST_DAY_MS : REST_MS));
        return next;
    }

    /** True when this model can't answer this key at all, now or later. */
    static boolean gone(GeminiClient.Problem p) { return p == GeminiClient.Problem.NO_MODEL || p == GeminiClient.Problem.PRIVACY; }

    /** True when another model may answer now although this one can't (see AiRoute.fallsBack): not when the limit is the account's. */
    static boolean fallsBack(GeminiClient.Problem p, int code, String body) { return AiRoute.fallsBack(p, code) && !freeLimit(body); }

    /** True when the model in use takes pictures: not a text-only model, and not one that refused a picture before. */
    static boolean seesImages(AiProvider.Choice ch) {
        String model = ch.model == null || ch.model.isEmpty() ? ch.provider.defaultModel() : ch.model;
        return AiProvider.seesImages(ch.provider, model) && !blind.contains(ch.provider + "/" + model);
    }

    /** True when a picture can be looked at with this key: by the model in use, or on Groq by another of its models. */
    static boolean looks(AiProvider.Choice ch) { return ch.provider == AiProvider.GROQ ? seeing(ch).length > 0 : seesImages(ch); }

    /** The models of this key that take pictures and haven't refused one. */
    private static String[] seeing(AiProvider.Choice ch) {
        java.util.List<String> see = new java.util.ArrayList<>();
        for (String m : models(ch.provider, ch.model)) if (seesImages(new AiProvider.Choice(ch.provider, m, ch.baseUrl))) see.add(m);
        return see.toArray(new String[0]);
    }

    /** The models to ask for this request, the resting ones last. Groq's models for words can't see, so a picture goes only to the one that can. */
    static String[] asked(AiProvider.Choice ch, JSONObject gemini) {
        String file = ch.provider == AiProvider.GROQ ? PageChat.fileType(gemini) : null;
        String[] see = file != null && file.startsWith("image/") ? seeing(ch) : new String[0];
        return restedLast(see.length > 0 ? see : models(ch.provider, ch.model), resting, android.os.SystemClock.elapsedRealtime());
    }

    private static Opts opts(AiProvider.Choice ch, String model, boolean stream) {
        Opts o = new Opts();
        o.provider = ch.provider;
        o.model = model;
        o.images = AiProvider.seesImages(ch.provider, model) && !blind.contains(ch.provider + "/" + model);
        o.stream = stream;
        java.util.HashSet<String> drop = new java.util.HashSet<>();
        for (String s : refused) if (s.startsWith(ch.provider + "/" + model + "/")) drop.add(s.substring(s.lastIndexOf('/') + 1));
        o.drop = drop;
        Integer cap = caps.get(ch.provider + "/" + model);
        o.cap = cap == null ? 0 : cap;
        return o;
    }

    /** Learns from a refusal of the request sent; true when it should simply be asked again (now without the refused part). */
    private static boolean adapt(AiProvider.Choice ch, String model, int code, String body, boolean hadImages, JSONObject sent) {
        int limit = Math.max(lengthLimit(code, body), lengthLeft(code, body, sent.optInt("max_tokens", sent.optInt("max_completion_tokens"))));
        if (limit > 0) {
            Integer was = caps.put(ch.provider + "/" + model, limit);
            if (was == null || was > limit) return true; // ask again for no more than that
        }
        String s = refusedSetting(code, body);
        if (s != null && refused.add(ch.provider + "/" + model + "/" + s)) return true;
        if (hadImages && refusedImages(code, body)) { blind.add(ch.provider + "/" + model); return true; }
        return false;
    }

    static final class Reply { int code = -1; String body = ""; long retryAfterMs = -1; boolean unreachable, offline; }

    /** One id for this run of the app, so xAI sends a conversation's requests to the server that has its start cached. */
    private static final String GROK_CONVERSATION = java.util.UUID.randomUUID().toString();

    /**
     * True when Grok's address should be switched to xAI's other one (api.grok.com and api.x.ai are both xAI's): the
     * host couldn't be found or reached, or it answered with a redirect, which is never followed with the key. Plain Java.
     */
    static boolean otherGrokAddress(AiProvider p, int code, boolean unreachable) {
        return p == AiProvider.GROK && (unreachable || (code >= 300 && code < 400) || code == 421);
    }

    private static boolean unreachable(Exception e) {
        return e instanceof java.net.UnknownHostException || e instanceof java.net.ConnectException || e instanceof java.net.NoRouteToHostException;
    }

    private static HttpURLConnection open(AiProvider.Choice ch, String key, JSONObject body, int readMs) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(ch.base() + "/chat/completions").openConnection();
        h.setConnectTimeout(8000); h.setReadTimeout(readMs);
        h.setInstanceFollowRedirects(false); // the key goes only to this address, never on to wherever a reply points
        h.setRequestMethod("POST"); h.setDoOutput(true);
        h.setRequestProperty("Content-Type", "application/json");
        h.setRequestProperty("Authorization", "Bearer " + key);
        if (body.optBoolean("stream", false)) h.setRequestProperty("Accept", "text/event-stream");
        if (ch.provider == AiProvider.GROK) h.setRequestProperty("x-grok-conv-id", GROK_CONVERSATION); // a random id, nothing about the owner
        try (OutputStream o = h.getOutputStream()) { o.write(body.toString().getBytes(StandardCharsets.UTF_8)); }
        return h;
    }

    private static Reply post(AiProvider.Choice ch, String key, JSONObject body, int readMs) {
        Reply r = new Reply();
        HttpURLConnection h = null;
        try {
            h = open(ch, key, body, readMs);
            r.code = h.getResponseCode();
            String ra = h.getHeaderField("retry-after");
            if (ra != null) { try { r.retryAfterMs = (long) (Double.parseDouble(ra.trim()) * 1000); } catch (NumberFormatException ignored) { /* an HTTP date: use our own wait */ } }
            r.body = read(r.code >= 400 ? h.getErrorStream() : new Awaited(h.getInputStream(), readMs));
            if (r.code == 200) r.code = codeInside(r.body);
            Speed.lastNetAt = android.os.SystemClock.elapsedRealtime();
        } catch (java.net.SocketTimeoutException e) {
            r.code = -2;
        } catch (Exception e) {
            r.code = -1;
            r.unreachable = unreachable(e);
            r.offline = Weather.offline(e);
        } finally {
            // A reply read to the end keeps the connection open for the next request; only a failed one is dropped.
            if (h != null && r.code < 0) h.disconnect();
        }
        return r;
    }

    /**
     * A reply that has sent only blanks for readMs is given up as too slow: a service keeps the line of a waiting model
     * open with them, so the read time limit alone would never end the wait.
     */
    private static final class Awaited extends java.io.FilterInputStream {
        private final long until;
        private boolean words;

        Awaited(java.io.InputStream in, int readMs) { super(in); until = android.os.SystemClock.elapsedRealtime() + readMs; }

        @Override public int read(byte[] b, int off, int len) throws java.io.IOException {
            int n = super.read(b, off, len);
            for (int i = off; !words && i < off + n; i++) words = b[i] > ' ' || b[i] < 0;
            if (!words && n > 0 && android.os.SystemClock.elapsedRealtime() > until) throw new java.net.SocketTimeoutException("only blanks");
            return n;
        }
    }

    /** The code of an error sent inside a normal reply (OpenRouter does that when a model fails after it began), or 200. */
    static int codeInside(String body) {
        if (body == null || !body.contains("\"error\"")) return 200;
        try {
            JSONObject r = new JSONObject(body), e = r.optJSONObject("error");
            if (e == null || r.has("choices")) return 200;
            int code = e.optInt("code", 502);
            return code >= 400 ? code : 502;
        } catch (Exception e) { return 200; } // not JSON: the caller finds that out itself
    }

    /**
     * Sends a Gemini-shaped request, retrying busy and rate-limited replies within budgetMs and trying the service's
     * default model when the chosen one doesn't exist. Returns text that passes check, or null with
     * GeminiClient.lastProblem set. Blocking; never call on the main thread.
     */
    static String generate(AiProvider.Choice ch, String key, JSONObject gemini, int readMs, long budgetMs, GeminiClient.Check check, GeminiClient.WaitListener onWait) {
        long deadline = android.os.SystemClock.elapsedRealtime() + budgetMs;
        GeminiClient.Problem worst = GeminiClient.Problem.BUSY;
        String[] ms = asked(ch, gemini);
        int mi = 0, fixes = 0;
        boolean moved = false;
        for (int attempt = 0; attempt < 3 && mi < ms.length; attempt++) {
            long now = android.os.SystemClock.elapsedRealtime();
            if (now > deadline - 1500) break;
            String model = ms[mi];
            Opts o = opts(ch, model, false);
            JSONObject body;
            try { body = fromGemini(gemini, o); } catch (Exception e) { GeminiClient.lastProblem = GeminiClient.Problem.EMPTY; return null; }
            String sentTo = ch.base();
            Reply r = post(ch, key, body, (int) Math.max(4000, Math.min(readMs, deadline - now)));
            if (r.code == 200) {
                try {
                    String text = replyText(new JSONObject(r.body));
                    if (check == null || check.ok(text)) { GeminiClient.lastProblem = GeminiClient.Problem.NONE; return text; }
                } catch (Exception ex) { ErrorLog.ignored("OpenAiClient.generate", ex); }
                worst = GeminiClient.Problem.EMPTY;
                if (NextKey.goesOn(onWait, 0)) break;
                continue;
            }
            if (!moved && otherGrokAddress(ch.provider, r.code, r.unreachable)) { moved = true; AiProvider.leaveGrokAddress(sentTo); attempt--; continue; }
            if (fixes < 4 && adapt(ch, model, r.code, r.body, o.images, body)) { fixes++; attempt--; continue; }
            GeminiClient.Problem p = problemFor(r.code, r.body);
            // Not there, too many requests, too slow or busy: the service's next model is asked at once, instead of waiting.
            if (mi + 1 < ms.length && moveOn(ch.provider, model, p, r.code, r.body)) {
                mi++;
                if (gone(p)) attempt--; else if (p != null) worst = p;
                continue;
            }
            if (p != null && p != GeminiClient.Problem.RATE_LIMIT && p != GeminiClient.Problem.TIMEOUT) { GeminiClient.lastProblem = p; return null; }
            if (p != null) worst = p;
            else worst = r.offline ? GeminiClient.Problem.OFFLINE : GeminiClient.Problem.BUSY;
            long wait = r.retryAfterMs > 0 ? r.retryAfterMs : 1500L * (attempt + 1);
            if (NextKey.goesOn(onWait, wait)) break; // another saved key is asked now
            now = android.os.SystemClock.elapsedRealtime();
            if (now + wait > deadline - 3000) break;
            if (onWait != null && wait >= 3000) onWait.waiting(wait);
            try { Thread.sleep(wait); } catch (InterruptedException e) { break; }
        }
        GeminiClient.lastProblem = worst;
        return null;
    }

    /**
     * A streamed answer: the words go into out as they arrive. A free model often refuses within a second, so on
     * OpenRouter and Groq the next one is streamed at once; elsewhere, and when the time is up, the usual call that
     * follows asks the other model. Never finishes out; the caller does.
     */
    static GeminiClient.Streamed stream(AiProvider.Choice ch, String key, JSONObject gemini, LiveText out, int readMs) {
        if (ch.provider != AiProvider.OPENROUTER && ch.provider != AiProvider.GROQ) return stream(ch, ch.model.isEmpty() ? ch.provider.defaultModel() : ch.model, key, gemini, out, readMs);
        long start = android.os.SystemClock.elapsedRealtime();
        String[] ms = asked(ch, gemini);
        for (int i = 0; ; i++) {
            GeminiClient.Streamed res = stream(ch, ms[i], key, gemini, out, readMs);
            if (res.code == 200 || res.got || out.cancelled() || i + 1 == ms.length) return res;
            if (!moveOn(ch.provider, ms[i], problemFor(res.code, res.error), res.code, res.error)) return res;
            if (android.os.SystemClock.elapsedRealtime() - start > readMs / 2) return res;
        }
    }

    /**
     * One streamed request (stream=true) to this model. A refused request is read to the end and what it taught is
     * remembered (a setting or pictures the model doesn't take), so the usual call that follows doesn't repeat it.
     */
    private static GeminiClient.Streamed stream(AiProvider.Choice ch, String model, String key, JSONObject gemini, LiveText out, int readMs) {
        GeminiClient.Streamed res = new GeminiClient.Streamed();
        res.model = model;
        // A request refused for a setting or a picture the model doesn't take (or Grok's address moved) is streamed
        // once more without it, so the screen agent's early first step still works on this step.
        for (int tries = 0; tries < 2; tries++) {
            HttpURLConnection h = null;
            boolean failed = true, again = false;
            res.code = -1;
            String sentTo = ch.base();
            try {
                Opts o = opts(ch, res.model, true);
                JSONObject body = fromGemini(gemini, o);
                h = open(ch, key, body, readMs);
                res.code = h.getResponseCode();
                if (res.code != 200) {
                    String err = res.error = read(h.getErrorStream());
                    failed = false;
                    if (otherGrokAddress(ch.provider, res.code, false)) { AiProvider.leaveGrokAddress(sentTo); again = true; }
                    else again = adapt(ch, res.model, res.code, err, o.images, body);
                    if (again && tries == 0 && !out.cancelled()) continue;
                    return res;
                }
                try (java.io.BufferedReader in = new java.io.BufferedReader(new java.io.InputStreamReader(h.getInputStream(), StandardCharsets.UTF_8))) {
                    long heard = android.os.SystemClock.elapsedRealtime();
                    for (String line; (line = in.readLine()) != null; ) {
                        if (out.cancelled()) { res.got = true; return res; }
                        if (!line.startsWith("data:")) { // comments (": keep-alive") and event names
                            // A stuck model's line stays busy with comments, so the read time limit alone would never end the wait.
                            if (android.os.SystemClock.elapsedRealtime() - heard > readMs) throw new java.net.SocketTimeoutException("only keep-alives");
                            continue;
                        }
                        heard = android.os.SystemClock.elapsedRealtime();
                        String data = line.substring(5).trim();
                        if (data.equals("[DONE]")) break;
                        if (streamedError(data)) { res.code = 500; res.error = data; break; }
                        String piece = streamedText(data);
                        if (!piece.isEmpty()) { out.add(piece); res.got = true; }
                    }
                }
                Speed.lastNetAt = android.os.SystemClock.elapsedRealtime();
                failed = false;
                return res;
            } catch (java.net.SocketTimeoutException e) {
                res.code = -2;
                return res;
            } catch (Exception e) {
                res.code = -1;
                ErrorLog.ignored("OpenAiClient.stream", e);
                if (tries == 0 && !res.got && otherGrokAddress(ch.provider, -1, unreachable(e))) { AiProvider.leaveGrokAddress(sentTo); continue; }
                return res;
            } finally {
                if (h != null && (failed || out.cancelled())) h.disconnect();
            }
        }
        return res;
    }
}
