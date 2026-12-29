package com.growthos.jarvis;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.Toast;

/**
 * Jarvis setup → AI service: pick the service (Gemini, Claude, ChatGPT, Grok, OpenRouter, Groq, DeepSeek, Mistral or
 * an OpenAI-compatible address), its model, and paste its key. Simple dialog lists, like the desktop assistants'
 * provider pickers. The key is saved encrypted (GeminiClient) and sent only to the picked service.
 */
final class AiSetupDialogs {
    private AiSetupDialogs() { }

    /** Step 1: which service. Then its address (own address only), its model and its key. */
    static void chooseService(Activity a, Runnable done) {
        AiProvider now = GeminiClient.hasKey(a) ? AiProvider.currentProvider(a) : null;
        AiProvider[] all = AiProvider.values();
        String[] items = new String[all.length];
        for (int i = 0; i < all.length; i++) items[i] = (all[i] == now ? "✓ " : "") + all[i].title + (all[i] == AiProvider.GEMINI ? " · free, easiest" : "");
        new AlertDialog.Builder(a).setTitle("Which AI should Jarvis use?")
                .setAdapter(Look.choices(a, items), (d, which) -> {
                    AiProvider p = all[which];
                    // An own address is only saved with its key: cancelled halfway, the key in use never goes there.
                    if (p == AiProvider.CUSTOM) askBaseUrl(a, base -> chooseModel(a, p, () -> askKey(a, p, base, done)));
                    else if (now == null) askKey(a, p, done); // the first key: its usual model is fine, and can be changed later
                    else chooseModel(a, p, () -> askKey(a, p, done));
                })
                .setNegativeButton("Cancel", null).show();
    }

    /** The model for this service: its known models, or any other name typed in. */
    static void chooseModel(Activity a, AiProvider p, Runnable then) {
        String cur = a.getSharedPreferences(GeminiClient.PREFS, Activity.MODE_PRIVATE).getString(AiProvider.PREF_MODEL + p.name(), "");
        if (cur.isEmpty()) cur = p.defaultModel();
        if (p.models.length == 0) { typeModel(a, p, cur, then); return; }
        String[] items = new String[p.models.length + 1];
        for (int i = 0; i < p.models.length; i++) items[i] = (p.models[i].equals(cur) ? "✓ " : "") + p.models[i] + (i == 0 ? "  (recommended)" : p == AiProvider.OPENROUTER && !AiProvider.free(p, p.models[i]) ? "  (needs credit)" : "");
        items[p.models.length] = "Type another model name…";
        final String current = cur;
        new AlertDialog.Builder(a).setTitle(p.label + " model")
                .setAdapter(Look.choices(a, items), (d, which) -> {
                    if (which == p.models.length) { typeModel(a, p, current, then); return; }
                    AiProvider.chooseModel(a, p, which == 0 ? "" : p.models[which]);
                    then.run();
                })
                .setNegativeButton("Cancel", null).show();
    }

    private static void typeModel(Activity a, AiProvider p, String cur, Runnable then) {
        SetupBox box = new SetupBox(a).say("The model's exact name from " + p.label + "'s model list.")
                .field("for example " + (p.defaultModel().isEmpty() ? "gpt-6-luna" : p.defaultModel()), false).fill(cur);
        box.show(p.label + " model", "Next", m -> {
            if (m.isEmpty() || m.contains(" ") || m.length() > 120) return "Type the model's exact name, with no spaces.";
            AiProvider.chooseModel(a, p, m);
            then.run();
            return null;
        });
    }

    /** An own OpenAI-compatible address (https only, so the key never travels in plain text). */
    static void askBaseUrl(Activity a, java.util.function.Consumer<String> then) {
        SetupBox box = new SetupBox(a).say("Paste the address before /chat/completions. Your key and what you ask Jarvis will be sent there, so only use an address you trust.")
                .field("https://api.example.com/v1", false)
                .fill(a.getSharedPreferences(GeminiClient.PREFS, Activity.MODE_PRIVATE).getString(AiProvider.PREF_BASE, ""));
        box.show("OpenAI-compatible address", "Next", typed -> {
            String base = AiProvider.cleanBaseUrl(typed);
            if (base == null) return "Use a full https:// address, for example https://api.example.com/v1";
            then.accept(base);
            return null;
        });
    }

    /** The key for this service. Left empty, the saved key stays (when it can belong to this service). */
    static void askKey(Activity a, AiProvider p, Runnable done) { askKey(a, p, null, done); }

    /** newBase = an own address typed just now (CUSTOM), saved together with the key; null keeps the saved one. */
    static void askKey(Activity a, AiProvider p, String newBase, Runnable done) {
        String active = GeminiClient.getKey(a), earlier = GeminiClient.keyFor(a, p);
        // Empty box: this service's key saved earlier, else the key in use when it can belong to this service.
        String saved = !earlier.isEmpty() ? earlier : AiProvider.fits(active, p) && p != AiProvider.CUSTOM ? active : "";
        boolean canKeep = !saved.isEmpty();
        String where = p == AiProvider.CUSTOM && newBase != null ? newBase : p == AiProvider.CUSTOM ? a.getSharedPreferences(GeminiClient.PREFS, Activity.MODE_PRIVATE).getString(AiProvider.PREF_BASE, "") : p.baseUrl;
        boolean own = p == AiProvider.CUSTOM;
        SetupBox box = new SetupBox(a);
        if (p.keyPage() == null) box.say("Get a key from " + p.keyWhere + ", copy it and paste it here.");
        else box.say("1. Tap the button, sign in, make a key and copy it.\n2. Come back here, tap Paste, then Save.")
                .button(AiProvider.free(p, p.defaultModel()) || p == AiProvider.GEMINI ? "Get a free key" : "Get a key", () -> openKeyPage(a, p)); // the box stays open meanwhile
        box.field(p.keyHint, true);
        if (canKeep) box.note("Leave empty to use your saved key" + (tail(saved).isEmpty() ? "." : " (…" + tail(saved) + ")."));
        if (!keyNote(p).isEmpty()) box.note(keyNote(p));
        box.note("The key stays on this phone, encrypted, and is sent only to " + AiProvider.keyHosts(p, hostOf(where)) + ".");
        box.show(own ? "Key for your AI" : "Your " + p.label + " key", "Save", typed -> {
            KeyPaste.Found all = KeyPaste.read(own ? "" : typed);
            if (all.keys.size() > 1) { // all the keys pasted here at once: each goes to its own service
                KeyPaste.keep(a, all.keys, all.keys.containsKey(p) ? p : null);
                Toast.makeText(a, KeyPaste.saved(all), Toast.LENGTH_LONG).show();
                done.run();
                return null;
            }
            String key = typed.isEmpty() && canKeep ? saved : typed;
            String why = AiKeys.problem(key, p);
            if (why != null) return why;
            if (!active.isEmpty() && !active.equals(key)) GeminiClient.rememberKeyFor(a, AiProvider.currentProvider(a), active); // to switch back later
            GeminiClient.saveKeyInSetup(a, key);
            GeminiClient.rememberKeyFor(a, p, key);
            if (own && newBase != null) AiProvider.chooseBaseUrl(a, newBase);
            AiProvider.choose(a, p, key);
            Toast.makeText(a, own ? "Key saved on this phone" : p.label + " key saved on this phone", Toast.LENGTH_SHORT).show();
            done.run();
            return null;
        });
    }

    static void openKeyPage(Activity a, AiProvider p) {
        try { a.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(p.keyPage()))); }
        catch (android.content.ActivityNotFoundException e) { Toast.makeText(a, "Open " + p.keyWhere + " in your browser.", Toast.LENGTH_LONG).show(); }
    }

    /** What a free key gives and costs, said before it is saved; "" for a service with nothing to add. */
    static String keyNote(AiProvider p) {
        if (p == AiProvider.GEMINI) return "Jarvis also uses this key to hear your commands live: your voice then goes to Google from \"Hey Jarvis\" until you stop talking. "
                + "With a free key Google may use what you send to improve its products. Turn live listening off under Real-time voice.";
        return p != AiProvider.OPENROUTER ? "" : "A free key gives 50 requests a day, 20 a minute (1,000 a day after you buy $10 of credit). A question uses one or two, a job on the screen "
                + "one for each step. The companies running the free models may keep what Jarvis sends them, your screen included, to improve their AI.";
    }

    /** Services other than the one in use that have their own saved key (nothing is decrypted). */
    static java.util.List<AiProvider> otherSaved(android.content.Context c, AiProvider current) {
        java.util.List<AiProvider> out = new java.util.ArrayList<>();
        for (AiProvider p : AiProvider.values()) if (p != current && GeminiClient.hasKeyFor(c, p)) out.add(p);
        return out;
    }

    /** Setup → Switch to another saved key: the same switch as saying "switch to Claude" (each service keeps its key and model). */
    static void switchSaved(Activity a, Runnable done) {
        AiProvider now = GeminiClient.hasKey(a) ? AiProvider.currentProvider(a) : null;
        java.util.List<AiProvider> saved = otherSaved(a, now);
        if (saved.isEmpty()) { Toast.makeText(a, "No other AI key is saved. Use Change AI service to add one.", Toast.LENGTH_LONG).show(); return; }
        String[] items = new String[saved.size()];
        for (int i = 0; i < items.length; i++) items[i] = saved.get(i).title + " · model " + AiProvider.choiceFor(a, saved.get(i)).model;
        new AlertDialog.Builder(a).setTitle(now == null ? "Use which saved key?" : "Switch from " + now.label + " to")
                .setAdapter(Look.choices(a, items), (d, which) -> {
                    AiProvider p = saved.get(which);
                    boolean ok = AiProvider.switchTo(a, p);
                    Toast.makeText(a, ok ? AiVoice.switchedWords(p, AiProvider.choiceFor(a, p).model)
                            : "The saved " + p.label + " key can't be used. Paste it again with Change AI service.", Toast.LENGTH_LONG).show();
                    done.run();
                })
                .setNegativeButton("Cancel", null).show();
    }

    /** The last 4 characters, so the owner can tell keys apart without the key being shown. */
    static String tail(String key) { return key.length() <= 8 ? "" : key.substring(key.length() - 4); }

    static String hostOf(String url) {
        String h = url == null ? "" : url.replaceFirst("^[a-zA-Z]+://", "");
        int s = h.indexOf('/');
        return s < 0 ? h : h.substring(0, s);
    }
}
