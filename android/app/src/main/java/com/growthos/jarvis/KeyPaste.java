package com.growthos.jarvis;

import android.app.Activity;
import android.widget.Toast;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Jarvis setup → Paste all my AI keys: several keys pasted together, each kept under its own service, so one answers when
 * another is busy. A key is only ever sent to its own service, so it is filed only where its start ("AIza", "gsk_",
 * "sk-or-") or the service's name written before it says it belongs; anything else is not saved.
 */
final class KeyPaste {
    private KeyPaste() { }

    /** What was found: one key for each service, and how many more look like keys but don't say whose they are. */
    static final class Found {
        final Map<AiProvider, String> keys = new EnumMap<>(AiProvider.class);
        int unknown;
    }

    /** How keys start that name their service: two keys pasted without a space between them are told apart by it. */
    private static final Pattern START = Pattern.compile("(?=(?:sk-ant-|sk-or-|sk-proj-|sk-svcacct-|AIza|AQ\\.|xai-|gsk_))");
    private static final Pattern WORD = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_.-]*");

    /** The keys in this text: with spaces, commas, new lines or labels between them ("Groq: gsk_…"). Plain Java (KeyPasteTest). */
    static Found read(String text) {
        Found f = new Found();
        AiProvider named = null; // the service whose name was written last
        Matcher m = WORD.matcher(START.matcher(text == null ? "" : text).replaceAll(" "));
        while (m.find()) {
            String w = m.group().replaceAll("\\.+$", ""); // the end of a sentence
            AiProvider p = AiProvider.strongDetect(w), name = service(w);
            if (p == null && name != null) { named = name; continue; }
            if (p == null && w.length() >= 20 && w.matches(".*\\d.*") && (w.startsWith("sk-") || w.matches("[A-Za-z0-9]+"))) { // no start of its own: the name before it decides
                p = named != null && AiProvider.fits(w, named) ? named : w.matches("sk-[0-9a-f]{32}") ? AiProvider.DEEPSEEK : null;
                if (p == null) { f.unknown++; continue; }
            }
            if (p == null) continue; // a plain word
            if (AiKeys.problem(w, p) == null) { f.keys.put(p, w); named = null; } else f.unknown++;
        }
        return f;
    }

    private static AiProvider service(String word) {
        switch (word.toLowerCase(Locale.ROOT)) {
            case "gemini": case "google": return AiProvider.GEMINI;
            case "claude": case "anthropic": return AiProvider.CLAUDE;
            case "chatgpt": case "openai": case "gpt": return AiProvider.OPENAI;
            case "grok": case "xai": return AiProvider.GROK;
            case "groq": return AiProvider.GROQ;
            case "openrouter": case "router": return AiProvider.OPENROUTER;
            case "deepseek": return AiProvider.DEEPSEEK;
            case "mistral": return AiProvider.MISTRAL;
            default: return null;
        }
    }

    /** "Saved: Gemini, OpenRouter and Groq." and what couldn't be filed. */
    static String saved(Found f) {
        return "Saved: " + AiVoice.names(new java.util.ArrayList<>(f.keys.keySet())) + "." + (f.unknown == 0 ? "" : f.unknown == 1 ? " One more doesn't say whose key it is: add it with Change AI service."
                : " " + f.unknown + " more don't say whose keys they are: add them with Change AI service.");
    }

    /** Why nothing could be saved, or null. */
    static String problem(String typed, Found f) {
        if (typed.isEmpty()) return "Paste your keys first. Nothing was saved.";
        if (!f.keys.isEmpty()) return null;
        String one = typed.matches("\\S+") ? AiKeys.problem(typed) : null;
        return one != null ? one : f.unknown > 0 ? "I can't tell which AI this key is for. Use Change AI service and pick it there. Nothing was saved."
                : "There is no AI key in this text. Gemini keys start with AIza or AQ., Groq's with gsk_, OpenRouter's with sk-or-, Claude's with sk-ant-. Nothing was saved.";
    }

    /** The box in setup. The service in use stays in use; without one, the first of the new keys is used (Gemini first). */
    static void ask(Activity a, Runnable done) {
        show(a, "Paste all my AI keys", new SetupBox(a).say("Copy all your keys at once (from a note, one below the other is fine), tap Paste, then Save. Jarvis puts each key under its own AI.")
                .field("Gemini, Groq, OpenRouter… keys", true)
                .note("When one AI is busy or at its limit, the next one answers by itself."), done);
    }

    /** The box for the one key that everything live needs. The service in use stays in use. */
    static void askGemini(Activity a, Runnable done) {
        show(a, "Your free Gemini key", new SetupBox(a).say("1. Tap the button, sign in with your Google account, make a key and copy it.\n2. Come back here, tap Paste, then Save.")
                .button("Get a free key", () -> AiSetupDialogs.openKeyPage(a, AiProvider.GEMINI)) // the box stays open meanwhile
                .field(AiProvider.GEMINI.keyHint, true)
                .note("It is for everything live: hearing you, real-time talk, the translator, the eyes and typing." + (GeminiClient.hasKey(a) ? " " + AiProvider.currentProvider(a).label + " goes on answering your questions." : "")), done);
    }

    private static void show(Activity a, String title, SetupBox box, Runnable done) {
        box.note("The keys stay on this phone, encrypted. Each one is sent only to its own AI.")
                .note("With a Gemini key Jarvis hears your commands live: your voice goes to Google from \"Hey Jarvis\" until you stop talking. Setup, Real-time voice, turns it off.");
        box.show(title, "Save", typed -> {
            Found f = read(typed);
            String why = problem(typed, f);
            if (why != null) return why;
            keep(a, f.keys, null);
            Toast.makeText(a, saved(f), Toast.LENGTH_LONG).show();
            done.run();
            return null;
        });
    }

    /** Saves the keys, each under its service. use = the service to use from now on, or null (the one in use stays; the first key ever saved is used). */
    static void keep(Activity a, Map<AiProvider, String> keys, AiProvider use) {
        GeminiClient.keepActiveKeySlot(a); // the key in use stays saved under its own service
        AiProvider now = use != null ? use : GeminiClient.hasKey(a) ? AiProvider.currentProvider(a) : null;
        for (Map.Entry<AiProvider, String> k : keys.entrySet()) GeminiClient.rememberKeyFor(a, k.getKey(), k.getValue());
        if (now == null) { for (AiProvider p : AiVoice.ORDER) if (keys.containsKey(p) && AiProvider.switchTo(a, p)) break; }
        else if (keys.containsKey(now)) AiProvider.switchTo(a, now); // this service's new key
        NextKey.startOver();
    }
}
