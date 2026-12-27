package com.growthos.jarvis;

import android.content.Context;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Several AI keys at once (Gemini, Claude, ChatGPT, Grok, ...): each service keeps its own key (Keystore-encrypted in
 * GeminiClient) and its own model. By voice the owner asks which one is in use ("what model are you using", "kaunsa
 * model use kar rahe ho") or switches ("switch to Claude", "Claude pe switch karo", "change the model to gpt 6 luna").
 * Jarvis says which key it uses once per session, after a switch, and when another saved key stands in for one that
 * failed (NextKey). A key only ever goes to its own service (AiProvider.Choice from that service's own address).
 * Phrase parsing, the choice of service and the words are plain Java (unit-tested).
 */
final class AiVoice {
    private AiVoice() { }

    // ---- What was said ----

    private static final String NAME = "(chat\\s?gpt|chat g p t|open\\s?ai|gpt|claude|claud|cloud|clod|anthropic|gemini|jemini|google gemini|grok|grock|groq|x ai|xai"
            + "|open\\s?router|deep\\s?seek|mistral)";
    private static final String TAIL = "(?:\\s+(?:model|ai|key|api|api key|instead|please|now|from now on|for now))*";
    private static final Pattern ASK = Pattern.compile(
            "^(?:what|which|wich)(?:'s|s|\\s+is)?\\s+(?:ai\\s+|api\\s+)?(?:model|ai|key|api key|llm|ai service|ai model|service)\\s+(?:are\\s+|r\\s+)?(?:you|u|jarvis)\\s+(?:using|use|running|on)(?:\\s+(?:now|right now|currently|today))?$"
            + "|^(?:what|which)(?:'s|s|\\s+is)\\s+your\\s+(?:ai\\s+|api\\s+)?(?:model|ai|key|api key|llm|ai service|ai model)$"
            + "|^(?:what|which)\\s+(?:ai|model|key|api key|ai model)\\s+is\\s+(?:this|in use|being used|answering)$"
            + "|^(?:are\\s+you|you are|r u)\\s+using\\s+(?:my\\s+)?(?:gemini|claude|chat\\s?gpt|grok|gpt)(?:\\s+(?:key|model))?$"
            + "|^(?:kaunsa|kaun sa|konsa|kon sa|kounsa|kaun se|konse)\\s+(?:ai\\s+)?(?:model|ai|key|api key)\\s+(?:use\\s+)?(?:kar rahe ho|kar rahe hain|kar raha hai|kar rahi ho|kar rahi hai|chal raha hai|use ho raha hai|hai|lagaya hai)$"
            + "|^(?:tum|aap|tu)\\s+(?:kaunsa|kaun sa|konsa|kon sa)\\s+(?:ai\\s+)?(?:model|ai|key)\\s+(?:use\\s+)?(?:kar rahe ho|kar rahe hain|kar raha hai)$");
    private static final String WHAT = "(?:ai|model|brain|key|api key|ai model|ai service|service)";
    private static final Pattern SWITCH = Pattern.compile(
            // "go to Claude" / "move to cloud" open an app or move a file: "go" and "move" count only with "the AI", "the model"...
            "^(?:(?:change|switch|shift)(?:\\s+(?:the\\s+|your\\s+)?" + WHAT + ")?|(?:move|go)\\s+(?:the\\s+|your\\s+)?" + WHAT + ")\\s+(?:back\\s+)?(?:to|over to)\\s+(?:using\\s+)?(?:my\\s+)?" + NAME + TAIL + "$"
            + "|^(?:use|try|start using)\\s+(?:the\\s+)?(?:my\\s+)?" + NAME + TAIL + "$"
            + "|^" + NAME + "(?:\\s+(?:model|ai|key))?\\s+(?:pe|par|per|mein|me|ko|pai)\\s+(?:switch|change|shift)\\s+(?:karo|kar do|kardo|karein|kariye|kar)$"
            + "|^" + NAME + "(?:\\s+(?:model|ai|key))?\\s+(?:use\\s+(?:karo|kar do|kardo|karein|kariye|kar)|lagao|chalao)$");
    private static final Pattern MODEL = Pattern.compile(
            "^(?:change|switch|set|make)\\s+(?:the\\s+|your\\s+)?(?:ai\\s+)?model\\s+(?:to|as|into)\\s+(.+?)(?:\\s+model)?$"
            + "|^use\\s+(?:the\\s+)?model\\s+(.+)$"
            + "|^(?:use|switch to|change to)\\s+(.+?)(?:\\s+model)?$"
            + "|^(.+?)\\s+model\\s+(?:use\\s+)?(?:karo|kar do|kardo|lagao|chalao)$");

    /** {"INFO", "moto14:ai", "ask" | "use:PROVIDER" | "model:spoken name"}, or null. */
    static String[] parse(String t) {
        String s = t == null ? "" : t.trim().toLowerCase(Locale.ROOT).replaceAll("[?!.,]+$", "").trim();
        if (s.isEmpty() || s.length() > 80) return null;
        if (ASK.matcher(s).matches()) return info("ask");
        Matcher m = SWITCH.matcher(s);
        if (m.matches()) {
            AiProvider p = providerNamed(first(m));
            if (p != null) return info("use:" + p.name());
        }
        m = MODEL.matcher(s);
        if (m.matches()) {
            String spoken = first(m);
            boolean saidModel = !s.matches("^(?:use|switch to|change to)\\s+.*") || s.startsWith("use model") || s.startsWith("use the model");
            // "use whatsapp" is not a model: without the word "model", only a model Jarvis knows counts.
            if (spoken != null && (saidModel || findModel(spoken, null) != null)) return info("model:" + spoken.trim());
        }
        return null;
    }

    private static String[] info(String what) { return new String[]{"INFO", "moto14:ai", what}; }

    private static String first(Matcher m) {
        for (int i = 1; i <= m.groupCount(); i++) if (m.group(i) != null) return m.group(i);
        return null;
    }

    /** The service a spoken name means ("cloud" is how "Claude" is often heard), or null. */
    static AiProvider providerNamed(String said) {
        String n = said == null ? "" : said.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
        switch (n) {
            case "chatgpt": case "openai": case "gpt": return AiProvider.OPENAI;
            case "claude": case "claud": case "cloud": case "clod": case "anthropic": return AiProvider.CLAUDE;
            case "gemini": case "jemini": case "googlegemini": return AiProvider.GEMINI;
            case "grok": case "grock": case "xai": return AiProvider.GROK;
            case "groq": return AiProvider.GROQ;
            case "openrouter": return AiProvider.OPENROUTER;
            case "deepseek": return AiProvider.DEEPSEEK;
            case "mistral": return AiProvider.MISTRAL;
            default: return null;
        }
    }

    /** Letters and digits only, so "gpt 6.1 terra" and "gpt-6.1-terra" compare equal. */
    static String norm(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("\\bpoint\\b", "").replaceAll("[^a-z0-9]", "");
    }

    /** Order in which services are looked at for a model name, and tried as a backup key. */
    static final AiProvider[] ORDER = {AiProvider.GEMINI, AiProvider.CLAUDE, AiProvider.OPENAI, AiProvider.GROK, AiProvider.OPENROUTER,
            AiProvider.GROQ, AiProvider.DEEPSEEK, AiProvider.MISTRAL};

    /** {service, exact model} for a spoken model name (the current service first), or null when no known model fits. */
    static Object[] findModel(String spoken, AiProvider current) {
        String n = norm(spoken);
        if (n.length() < 3) return null;
        if (current != null && current != AiProvider.CUSTOM) { String m = modelIn(current, n); if (m != null) return new Object[]{current, m}; }
        for (AiProvider p : ORDER) { String m = modelIn(p, n); if (m != null) return new Object[]{p, m}; }
        return null;
    }

    private static String modelIn(AiProvider p, String n) {
        for (String m : p.models) {
            String said = norm(spoken(m));
            if (norm(m).equals(n) || said.equals(n) || said.equals(n + "model")) return m; // "change the model to any free model": "model" isn't part of the name
        }
        return null;
    }

    /** A model's name as it is said: without OpenRouter's "vendor/" and ":free" ("nvidia/nemotron-3.5-super-vl:free"). */
    static String spoken(String model) {
        if (AiProvider.ANY_FREE.equals(model)) return "any free model";
        return model == null ? "" : model.substring(model.lastIndexOf('/') + 1).replaceFirst(":free$", "");
    }

    /** "model gemini-3.6-flash", or "any free model". */
    private static String named(String model) { return AiProvider.ANY_FREE.equals(model) ? spoken(model) : "model " + spoken(model); }

    // ---- What to do and say ----

    /** What a command comes to: the words, and the service and model to switch to (null = no change). */
    static final class Plan {
        final String words; final AiProvider to; final String model;
        Plan(String words, AiProvider to, String model) { this.words = words; this.to = to; this.model = model; }
    }

    /**
     * @param current the service in use (null = no key at all)
     * @param models  each service's model (saved or its default)
     * @param saved   the services with a saved key
     */
    static Plan decide(String what, AiProvider current, Map<AiProvider, String> models, List<AiProvider> saved) {
        if (current == null && (saved == null || saved.isEmpty())) return new Plan("You haven't saved an AI key yet, Boss. Add one in setup under AI service and key.", null, null);
        String w = what == null ? "" : what;
        if (w.equals("ask")) return new Plan(usingWords(current, models.get(current)) + others(current, saved), null, null);
        if (w.startsWith("use:")) {
            AiProvider p = AiProvider.byId(w.substring(4));
            if (p == null) return new Plan("Boss, I don't know that AI.", null, null);
            if (p == current) return new Plan("I'm already using your " + p.label + " key, Boss, " + named(models.get(p)) + ".", null, null);
            if (!saved.contains(p)) return new Plan(noKeyWords(p), null, null);
            return new Plan(switchedWords(p, models.get(p)), p, null);
        }
        if (w.startsWith("model:")) {
            String spoken = w.substring(6).trim();
            Object[] hit = findModel(spoken, current);
            if (hit == null) return new Plan("Boss, I don't know a model called " + spoken + ". Pick one in setup under AI service and key.", null, null);
            AiProvider p = (AiProvider) hit[0];
            String model = (String) hit[1];
            if (p == current) return new Plan("Done, Boss. Using " + named(model) + " with your " + p.label + " key.", p, model);
            if (!saved.contains(p)) return new Plan(noKeyWords(p), null, null);
            return new Plan(switchedWords(p, model), p, model);
        }
        return new Plan(usingWords(current, models.get(current)), null, null);
    }

    static String usingWords(AiProvider p, String model) {
        return p == null ? "You haven't saved an AI key yet, Boss. Add one in setup under AI service and key."
                : "I'm using your " + p.label + " key, " + named(model) + ".";
    }

    private static String others(AiProvider current, List<AiProvider> saved) {
        List<AiProvider> more = new ArrayList<>();
        for (AiProvider p : saved) if (p != current && p != AiProvider.CUSTOM) more.add(p);
        return more.isEmpty() ? "" : " You also have " + names(more) + (more.size() == 1 ? " key" : " keys") + " saved.";
    }

    /** "Gemini", "Gemini and Claude", "Gemini, Claude and Groq". */
    static String names(List<AiProvider> ps) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < ps.size(); i++) b.append(i == 0 ? "" : i == ps.size() - 1 ? " and " : ", ").append(ps.get(i).label);
        return b.toString();
    }

    static String switchedWords(AiProvider p, String model) { return "Switched to " + p.label + ", using your " + p.label + " key, " + named(model) + "."; }

    static String noKeyWords(AiProvider p) { return "You haven't saved " + article(p.label) + " " + p.label + " key yet, Boss. Add it in setup under AI service and key."; }

    private static String article(String word) { return word.matches("(?i)^[aeio].*") ? "an" : "a"; }

    static String sessionWords(AiProvider p) { return "Using your " + p.label + " key."; }

    /** On screen: "AI: Gemini (your key)". */
    static String label(AiProvider p) { return p == null ? "AI: no key yet" : "AI: " + p.label + " (your key)"; }

    /** Setup: "Saved keys: Gemini, Claude (too slow) · say "switch to Claude" to change". Nothing is decrypted. */
    static String savedLine(Context c, AiProvider current) {
        List<AiProvider> saved = new ArrayList<>();
        for (AiProvider p : AiProvider.values()) if (p == current || GeminiClient.hasKeyFor(c, p)) saved.add(p);
        return savedLine(current, saved);
    }

    static String savedLine(AiProvider current, List<AiProvider> saved) {
        List<String> names = new ArrayList<>();
        AiProvider other = null;
        for (AiProvider p : saved) {
            GeminiClient.Problem why = NextKey.restsBecause(p);
            names.add(p.label + (why == null ? "" : " (" + reason(why) + ")"));
            if (other == null && p != current && p != AiProvider.CUSTOM) other = p;
        }
        return "Saved keys: " + String.join(", ", names) + (other == null
                ? " · say \"which model are you using\". Save another AI's key too, and it answers when this one fails."
                : " · say \"switch to " + other.label + "\" to change. If a key is busy or fails, your question goes to your next saved key by itself (Gemini first).");
    }

    /** Plain reason for a key that failed. */
    static String reason(GeminiClient.Problem p) {
        if (p == null) return "it didn't answer";
        switch (p) {
            case BAD_KEY: return "it was refused";
            case UNVERIFIED: return AiKeys.VERIFY;
            case NO_CREDIT: return "the account is out of credit";
            case RATE_LIMIT: return "too many requests right now";
            case DAILY_LIMIT: return "today's limit is used up";
            case NO_MODEL: return "the picked model isn't available";
            case PRIVACY: return "your privacy settings there block the picked model";
            case TIMEOUT: return "it's too slow";
            case BUSY: return "it's busy or down";
            default: return "it didn't answer";
        }
    }

    /** Said when another key stands in for one that needs the owner ("check it in setup"); a busy one is passed over silently. */
    static String fallbackWords(AiProvider failed, GeminiClient.Problem why, AiProvider used) {
        String using = " Using your " + used.label + " key for now.";
        switch (why) {
            case UNVERIFIED: return "Boss, " + reason(why) + "." + using;
            case BAD_KEY: case NO_CREDIT: case NO_MODEL: case PRIVACY:
                return "Boss, your " + failed.label + " key isn't working: " + reason(why) + "." + using + " Check the " + failed.label + " key in setup under AI service and key.";
            default: return "Boss, " + failed.label + " isn't answering: " + reason(why) + "." + using;
        }
    }

    // ---- Said once: the key in use at the start, or a fallback ----

    private static String pending = "";
    /** When it was last said that this key stands in for that one ("OPENROUTER GEMINI"), or is the only one ("only GROQ"). */
    private static final Map<String, Long> notedAt = new HashMap<>();
    static final long NOTE_AGAIN_MS = 10 * 60 * 1000L;

    /** The words to say: a waiting note about the key first, once. */
    static synchronized String withNote(String text) {
        if (pending.isEmpty() || text == null || text.trim().isEmpty()) return text;
        String n = pending;
        pending = "";
        return text.startsWith(n) ? text : n + " " + text;
    }

    static synchronized void clearNote() { pending = ""; }

    /** The keys changed (NextKey.startOver): a key that fails from now on is worth telling again. */
    static synchronized void tellAgain() { notedAt.clear(); }

    private static synchronized void note(String words, boolean replace) { if (replace || pending.isEmpty()) pending = words; }

    /**
     * Another saved key answered for the one in use (NextKey). Nothing is said about a limit, a busy or a slow service: that
     * is what the other keys are for. A key the owner has to fix is told with the answer, at most every {@link #NOTE_AGAIN_MS}.
     */
    static synchronized void standsIn(AiProvider inUse, GeminiClient.Problem why, AiProvider used) {
        if (!NextKey.passes(why) && now(inUse + " " + used)) note(fallbackWords(inUse, why, used), true);
    }

    /** Added now and then when the only saved key is at its limit; else "". */
    static synchronized String addAnother(AiProvider only, GeminiClient.Problem why) {
        if (why != GeminiClient.Problem.RATE_LIMIT && why != GeminiClient.Problem.DAILY_LIMIT || !now("only " + only)) return "";
        return " Only " + (only == AiProvider.CUSTOM ? "one AI" : "your " + only.label) + " key is saved. Add another AI's key in Jarvis setup, and I'll switch to it by myself.";
    }

    /** True when this wasn't said in the last {@link #NOTE_AGAIN_MS}; it then counts as said. */
    private static boolean now(String what) {
        long now = System.currentTimeMillis();
        Long was = notedAt.get(what);
        if (was != null && now - was <= NOTE_AGAIN_MS) return false;
        notedAt.put(what, now);
        return true;
    }

    /** Jarvis started listening: the key in use is named in the first reply. Off the main thread. */
    static void sessionStarted(Context c) {
        new Thread(() -> {
            try {
                GeminiClient.keepActiveKeySlot(c);
                if (GeminiClient.hasKey(c)) note(sessionWords(AiProvider.currentProvider(c)), false);
            } catch (RuntimeException e) { ErrorLog.ignored("AiVoice.sessionStarted", e); }
        }, "ai-key-note").start();
    }

    /** The services with a saved key (the one in use included). */
    static List<AiProvider> saved(Context c) {
        GeminiClient.keepActiveKeySlot(c);
        List<AiProvider> out = new ArrayList<>();
        for (AiProvider p : AiProvider.values()) if (GeminiClient.hasKeyFor(c, p)) out.add(p);
        return out;
    }

    /** Each service's model: the one picked for it, else its default. */
    static Map<AiProvider, String> models(Context c) {
        Map<AiProvider, String> m = new EnumMap<>(AiProvider.class);
        android.content.SharedPreferences p = c.getSharedPreferences(GeminiClient.PREFS, Context.MODE_PRIVATE);
        for (AiProvider a : AiProvider.values()) {
            String s = p.getString(AiProvider.PREF_MODEL + a.name(), "");
            m.put(a, s.isEmpty() ? a.defaultModel() : s);
        }
        return m;
    }

    /** "moto14:ai": answer or switch, off the main thread (keys are decrypted). */
    static void run(WakeWordService s, String heard, String what, Runnable done) {
        clearNote(); // the reply names the key itself
        final int myTurn = s.turn;
        new Thread(() -> {
            String words;
            try { words = handle(s, what); }
            catch (RuntimeException e) { ErrorLog.ignored("AiVoice.run", e); words = "Boss, I couldn't change the AI right now. Try it in setup under AI service and key."; }
            final String say = words;
            s.main.post(() -> {
                s.remember(heard, "ai " + what);
                if (s.mode == WakeWordService.Mode.RESPONDING && myTurn == s.turn) s.say(say, done); // else a newer command is being answered
            });
        }, "ai-voice").start();
    }

    /** "Which model are you using" while another key answers: "OpenRouter isn't answering: it's too slow, so your Gemini key answers for now." */
    static String standInWords(AiProvider current, AiProvider now) {
        GeminiClient.Problem why = NextKey.restsBecause(current);
        return now == current || why == null ? "" : " " + current.label + " isn't answering: " + reason(why) + ", so your " + now.label + " key answers for now.";
    }

    private static String handle(Context c, String what) {
        AiProvider current = GeminiClient.hasKey(c) ? AiProvider.currentProvider(c) : null;
        Plan plan = decide(what, current, models(c), saved(c));
        if (what.equals("ask")) return plan.words + (current == null ? "" : standInWords(current, NextKey.first(c).provider));
        NextKey.startOver(); // the owner named a service or model: it is asked first again, also after it failed
        if (plan.to != null && plan.to != current && !AiProvider.switchTo(c, plan.to)) return noKeyWords(plan.to);
        if (plan.to != null && plan.model != null) AiProvider.chooseModel(c, plan.to, plan.model.equals(plan.to.defaultModel()) ? "" : plan.model);
        return plan.words;
    }
}
