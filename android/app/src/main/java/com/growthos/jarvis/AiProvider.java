package com.growthos.jarvis;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Locale;

/**
 * The AI services Jarvis can use with the owner's own key, like the "bring your own key" desktop assistants: Google
 * Gemini, Anthropic Claude, and the services that speak the OpenAI chat format (OpenAI, xAI Grok, OpenRouter, Groq,
 * DeepSeek, Mistral, or any OpenAI-compatible address the owner types). Each has its own address, its own models and
 * its own key; a key is only ever sent to its own service's address. Which service and model to use is not secret
 * and is kept in plain settings; the key itself stays Keystore-encrypted in GeminiClient.
 *
 * Model names come from each service's public model list (December 2026); the owner can also type any other name.
 * xAI's documentation now gives api.grok.com as its API address; api.x.ai, the address it used before, is kept as
 * xAI's second address (see {@link #GROK_OTHER_BASE}).
 */
enum AiProvider {
    GEMINI("Gemini", "Google Gemini", Kind.GEMINI, "https://generativelanguage.googleapis.com/v1beta", "AQ.… or AIza…", "aistudio.google.com/app/apikey",
            "gemini-3.6-flash", "gemini-3.8-flash", "gemini-3.5-flash", "gemini-3.5-flash-lite", "gemini-3.1-flash-lite", "gemini-flash-latest"),
    CLAUDE("Claude", "Anthropic Claude", Kind.CLAUDE, "https://api.anthropic.com/v1", "sk-ant-…", "console.anthropic.com → API keys",
            ClaudeClient.MODEL, "claude-sonnet-5-5", "claude-haiku-5-5"),
    OPENAI("ChatGPT", "OpenAI (ChatGPT)", Kind.OPENAI, "https://api.openai.com/v1", "sk-…", "platform.openai.com/api-keys",
            "gpt-6-luna", "gpt-6.1-terra", "gpt-6.2-sol", "gpt-6.3-astra", "gpt-5.4-mini"),
    GROK("Grok", "xAI Grok", Kind.OPENAI, "https://api.grok.com/v1", "xai-…", "console.x.ai → API keys",
            "grok-4.7", "grok-4.6"),
    /**
     * The free models come first: they work with a key that has no credit. The first one sees screenshots, knows Indian
     * languages and is seldom busy. The free Gemma 4 models are left out: nearly every request to them was refused as
     * busy (tests published in November 2026).
     */
    OPENROUTER("OpenRouter", "OpenRouter (free models, one key)", Kind.OPENAI, "https://openrouter.ai/api/v1", "sk-or-…", "openrouter.ai/keys",
            "nvidia/nemotron-3.5-super-vl:free", "nvidia/nemotron-3-ultra-550b-a55b:free", AiProvider.ANY_FREE,
            "openai/gpt-6-luna", "anthropic/claude-sonnet-5.5", "anthropic/claude-haiku-5.5", "x-ai/grok-4.7", "deepseek/deepseek-v4.1-flash"),
    /** The models a free key can use (December 2026). Each has its own limit a minute and a day, so the next one goes on when one is full. */
    GROQ("Groq", "Groq (very fast)", Kind.OPENAI, "https://api.groq.com/openai/v1", "gsk_…", "console.groq.com/keys",
            "openai/gpt-oss-120b", "qwen/qwen3.8-27b", "openai/gpt-oss-20b"),
    DEEPSEEK("DeepSeek", "DeepSeek", Kind.OPENAI, "https://api.deepseek.com", "sk-…", "platform.deepseek.com/api_keys",
            "deepseek-flash", "deepseek-v4-pro"),
    MISTRAL("Mistral", "Mistral AI", Kind.OPENAI, "https://api.mistral.ai/v1", "your Mistral key", "console.mistral.ai/api-keys",
            "mistral-small-latest", "mistral-large"),
    CUSTOM("your AI", "Other (OpenAI-compatible address)", Kind.OPENAI, "", "the key for that address", "your provider's page");

    /** How the service is spoken to. */
    enum Kind { GEMINI, CLAUDE, OPENAI }

    /** Short name used in speech ("your Grok key was refused"). */
    final String label;
    /** Name in the setup list. */
    final String title;
    final Kind kind;
    /** API address (OpenAI-compatible services: the part before /chat/completions). Empty for CUSTOM. */
    final String baseUrl;
    final String keyHint, keyWhere;
    /** Known models, the default first. */
    final String[] models;

    AiProvider(String label, String title, Kind kind, String baseUrl, String keyHint, String keyWhere, String... models) {
        this.label = label; this.title = title; this.kind = kind; this.baseUrl = baseUrl;
        this.keyHint = keyHint; this.keyWhere = keyWhere; this.models = models;
    }

    /** The page where the owner makes a key, or null (an own address). */
    String keyPage() { return this == CUSTOM ? null : "https://" + keyWhere.split(" ")[0]; }

    String defaultModel() { return models.length == 0 ? "" : models[0]; }

    /** OpenRouter's own pick among the models that are free today, so it keeps working when a free model is withdrawn. */
    static final String ANY_FREE = "openrouter/free";
    /** What a busy or withdrawn paid model on OpenRouter falls back to. */
    static final String PAID_BACKUP = "openai/gpt-6-luna";

    /** True for an OpenRouter model that needs no credit. Plain Java. */
    static boolean free(AiProvider p, String model) {
        return p == OPENROUTER && model != null && (model.endsWith(":free") || model.equals(ANY_FREE));
    }

    /** xAI's earlier API address, still xAI's own: used when api.grok.com can't be reached or points elsewhere. */
    static final String GROK_OTHER_BASE = "https://api.x.ai/v1";
    /** True after api.grok.com couldn't be reached (and api.x.ai is used); flips back the same way. */
    private static volatile boolean grokOther;

    /**
     * Moves Grok off the address that just failed, to xAI's other one (both are xAI's own, so the key never leaves
     * xAI). Named by the address that failed rather than flipped, so two requests failing at once both move to the
     * other address instead of flipping it back to the one that failed.
     */
    static void leaveGrokAddress(String failed) { grokOther = !GROK_OTHER_BASE.equals(failed); }

    /** Where the key may go, for the setup screen ("api.grok.com or api.x.ai (both xAI's)"). */
    static String keyHosts(AiProvider p, String host) { return p == GROK ? "api.grok.com or api.x.ai (both xAI's own)" : host; }

    /** False when the model can't take pictures, so the screenshot is left out and only the screen's text is sent. */
    static boolean seesImages(AiProvider p, String model) {
        String m = model == null ? "" : model.toLowerCase(Locale.ROOT);
        if (p.kind == Kind.OPENAI && p != GROQ && p != DEEPSEEK && textOnly(m.substring(m.lastIndexOf('/') + 1))) return false;
        switch (p) {
            case GROQ: return m.contains("qwen3.8") || m.contains("llama-4") || m.contains("vision") || m.contains("scout") || m.contains("maverick");
            case DEEPSEEK: return !m.contains("pro") && !m.contains("reasoner") && !m.equals("deepseek-chat");
            case MISTRAL: return !m.contains("codestral") && !m.contains("ministral-3b");
            default: return true;
        }
    }

    /**
     * Models served through the OpenAI format that are known to take text only, whichever service hosts them
     * (OpenRouter, an own address, OpenAI's older small reasoners, Grok's code model). Plain Java.
     */
    static boolean textOnly(String bareModel) {
        String m = bareModel == null ? "" : bareModel.toLowerCase(Locale.ROOT);
        for (String t : new String[]{"gpt-oss", "gpt-3.5", "o1-mini", "o3-mini", "grok-3", "grok-code", "llama-3", "qwq", "deepseek-r1",
                "deepseek-chat", "deepseek-reasoner", "deepseek-v3", "deepseek-v4-pro", "mixtral", "codestral", "nemotron-3-ultra", "nemotron-3.5-lightning"}) if (m.startsWith(t)) return true;
        return false;
    }

    static AiProvider byId(String id) {
        if (id != null) for (AiProvider p : values()) if (p.name().equalsIgnoreCase(id.trim())) return p;
        return null;
    }

    // ---- Which service a key belongs to ----

    /** The service a key's prefix clearly names, or null when the prefix is shared (plain "sk-") or missing. */
    static AiProvider strongDetect(String key) {
        String k = key == null ? "" : key.trim();
        if (k.startsWith("sk-ant-")) return CLAUDE;
        if (k.startsWith("AIza") || k.startsWith("AQ.")) return GEMINI;
        if (k.startsWith("xai-")) return GROK;
        if (k.startsWith("gsk_")) return GROQ;
        if (k.startsWith("sk-or-")) return OPENROUTER;
        if (k.startsWith("sk-proj-") || k.startsWith("sk-svcacct-")) return OPENAI;
        return null;
    }

    /** The best guess for a key: the clear prefix, else DeepSeek's shape (sk- and 32 hex digits), else OpenAI for sk-, else null. */
    static AiProvider guess(String key) {
        AiProvider p = strongDetect(key);
        if (p != null) return p;
        String k = key == null ? "" : key.trim();
        if (k.matches("sk-[0-9a-f]{32}")) return DEEPSEEK;
        if (k.startsWith("sk-")) return OPENAI;
        return null;
    }

    /** True when a key of this shape may belong to p (a key with a clear prefix belongs only to its own service). */
    static boolean fits(String key, AiProvider p) {
        if (p == CUSTOM) return true;
        AiProvider strong = strongDetect(key);
        if (strong != null) return strong == p;
        String k = key == null ? "" : key.trim();
        if (k.startsWith("sk-")) return p == OPENAI || p == DEEPSEEK;
        return p == MISTRAL; // a key with no prefix: Mistral's style
    }

    /**
     * Which service to send this key to. chosenForThisKey = the owner picked `saved` in setup for this very key (then
     * it wins, even for an own address). Otherwise a clear prefix decides; a shared prefix keeps a saved service it
     * fits, never an own address (a key copied from KALKI's page must not go to an address picked for another key).
     * Pure Java, unit-tested.
     */
    static AiProvider resolve(String key, AiProvider saved, boolean chosenForThisKey) {
        if (saved != null && chosenForThisKey && fits(key, saved)) return saved;
        AiProvider strong = strongDetect(key);
        if (strong != null) return strong;
        if (saved != null && saved != CUSTOM && fits(key, saved)) return saved;
        AiProvider g = guess(key);
        return g != null ? g : GEMINI; // unknown shapes: as before, Gemini (which then says the key was refused)
    }

    // ---- The owner's choice (plain settings next to the encrypted key) ----

    static final String PREF_PROVIDER = "ai_provider", PREF_FOR = "ai_provider_for", PREF_MODEL = "ai_model_", PREF_BASE = "ai_base_url";

    /** The service, model and address in use. */
    static final class Choice {
        final AiProvider provider;
        final String model, baseUrl;
        Choice(AiProvider provider, String model, String baseUrl) { this.provider = provider; this.model = model; this.baseUrl = baseUrl; }
        /** Where requests go: the service's address, or the owner's own (CUSTOM). */
        String base() { return provider == CUSTOM ? baseUrl : provider == GROK && grokOther ? GROK_OTHER_BASE : provider.baseUrl; }
    }

    /** The choice and the key it was worked out for, kept together so a reader never pairs one key's choice with another key. */
    private static final class Cached {
        final Choice choice; final String forKey;
        Cached(Choice choice, String forKey) { this.choice = choice; this.forKey = forKey; }
    }

    private static volatile Cached cached;

    /** The choice for the saved key. Cheap after the first call. */
    static Choice current(Context c) {
        String key = GeminiClient.getKey(c);
        String fp = AiKeys.fingerprint(key);
        Cached was = cached;
        if (was != null && fp.equals(was.forKey)) return was.choice;
        Choice ch;
        SharedPreferences p = c.getSharedPreferences(GeminiClient.PREFS, Context.MODE_PRIVATE);
        AiProvider saved = byId(p.getString(PREF_PROVIDER, ""));
        boolean forThis = !fp.isEmpty() && fp.equals(p.getString(PREF_FOR, ""));
        AiProvider prov = resolve(key, saved, forThis);
        String base = prov == CUSTOM ? p.getString(PREF_BASE, "") : prov.baseUrl;
        if (prov == CUSTOM && base.isEmpty()) prov = guess(key) != null ? guess(key) : GEMINI;
        String model = p.getString(PREF_MODEL + prov.name(), "");
        if (model.isEmpty()) model = prov.defaultModel();
        ch = new Choice(prov, model, base);
        cached = new Cached(ch, fp);
        NextKey.startOver();
        return ch;
    }

    static AiProvider currentProvider(Context c) { return current(c).provider; }

    /** Setup: use this service for the key saved with it (call after GeminiClient.saveKeyInSetup). */
    static void choose(Context c, AiProvider p, String key) {
        c.getSharedPreferences(GeminiClient.PREFS, Context.MODE_PRIVATE).edit()
                .putString(PREF_PROVIDER, p.name()).putString(PREF_FOR, AiKeys.fingerprint(key)).apply();
        cached = null;
    }

    /** Setup: the model to use with this service ("" = its default). */
    static void chooseModel(Context c, AiProvider p, String model) {
        c.getSharedPreferences(GeminiClient.PREFS, Context.MODE_PRIVATE).edit().putString(PREF_MODEL + p.name(), model == null ? "" : model.trim()).apply();
        cached = null;
        if (p == GEMINI) GeminiClient.pinModel(model);
    }

    /** Setup: the owner's own OpenAI-compatible address (already checked with {@link #cleanBaseUrl}). */
    static void chooseBaseUrl(Context c, String base) {
        c.getSharedPreferences(GeminiClient.PREFS, Context.MODE_PRIVATE).edit().putString(PREF_BASE, base).apply();
        cached = null;
    }

    /** The choice for this service with its own address and saved model (a backup key, used without switching). */
    static Choice choiceFor(Context c, AiProvider p) {
        SharedPreferences sp = c.getSharedPreferences(GeminiClient.PREFS, Context.MODE_PRIVATE);
        String model = sp.getString(PREF_MODEL + p.name(), "");
        return new Choice(p, model.isEmpty() ? p.defaultModel() : model, p == CUSTOM ? sp.getString(PREF_BASE, "") : p.baseUrl);
    }

    /**
     * Voice: "switch to Claude". Uses the key saved for that service (it keeps its own model); false when none is
     * saved or it doesn't fit the service. The key in use stays saved under its own service, to switch back.
     */
    static boolean switchTo(Context c, AiProvider p) {
        GeminiClient.keepActiveKeySlot(c);
        String key = GeminiClient.keyFor(c, p);
        if (key.isEmpty() || !fits(key, p)) return false;
        if (p == CUSTOM && c.getSharedPreferences(GeminiClient.PREFS, Context.MODE_PRIVATE).getString(PREF_BASE, "").isEmpty()) return false;
        GeminiClient.saveKeyInSetup(c, key);
        choose(c, p, key);
        return true;
    }

    static void forget() { cached = null; }

    /**
     * An own address as typed, made ready to use: https only (the key must not travel in plain text), a real host,
     * no spaces, without a trailing slash or "/chat/completions". Null when it can't be used. Pure Java.
     */
    static String cleanBaseUrl(String typed) {
        String u = typed == null ? "" : typed.trim();
        if (u.isEmpty() || u.contains(" ")) return null;
        if (!u.contains("://")) u = "https://" + u;
        if (!u.toLowerCase(Locale.ROOT).startsWith("https://")) return null;
        while (u.endsWith("/")) u = u.substring(0, u.length() - 1);
        if (u.endsWith("/chat/completions")) u = u.substring(0, u.length() - "/chat/completions".length());
        String host = u.substring("https://".length());
        int slash = host.indexOf('/');
        if (slash >= 0) host = host.substring(0, slash);
        if (host.contains("@") || !host.matches("[A-Za-z0-9.-]+(:\\d{1,5})?") || !host.contains(".")) return null;
        return u;
    }

    /** The host requests for this choice go to (for the setup screen: "sent only to api.x.ai"). */
    static String host(Choice ch) {
        String b = ch.base();
        int s = b.indexOf("://");
        String h = s < 0 ? b : b.substring(s + 3);
        int slash = h.indexOf('/');
        return slash < 0 ? h : h.substring(0, slash);
    }
}
