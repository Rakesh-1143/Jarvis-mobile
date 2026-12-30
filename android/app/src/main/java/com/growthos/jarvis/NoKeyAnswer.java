package com.growthos.jarvis;

import android.content.Intent;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Words Jarvis doesn't know, with no AI key saved. "Who is Virat Kohli", "what is photosynthesis", "tell me about the
 * Taj Mahal": the first lines of Wikipedia are spoken. Other questions open a Google search, as before; anything else
 * gets the usual "I didn't understand". Only the subject is sent, to Wikipedia; nothing is kept.
 */
final class NoKeyAnswer {
    private NoKeyAnswer() { }

    private static final Pattern ASK = Pattern.compile("^(?:who|what)\\s+(?:is|was|are|were)\\s+(?:a\\s+|an\\s+|the\\s+)?(.{2,40}?)(?:\\s+exactly)?$"
            + "|^(?:who(?:'s| s)|what(?:'s| s))\\s+(?:a\\s+|an\\s+|the\\s+)?(.{2,40})$|^tell\\s+me\\s+(?:something\\s+|a\\s+little\\s+|more\\s+)?about\\s+(?:a\\s+|an\\s+|the\\s+)?(.{2,40})$");
    /** Questions about the user, the moment or a relation ("the capital of", "my name"): Wikipedia's first lines don't answer them. */
    private static final Pattern NOT_SUBJECT = Pattern.compile(".*\\b(?:my|your|you|me|i|this|that|these|those|it|there|here|now|today|tonight|tomorrow|time|date|day|weather|news|happening|going|up|wrong|best|better|price|cost|rate|difference|between|of|in|on|for|with|to|from|vs|versus|and|or|how|why|when|where|which|calling|playing|next|last)\\b.*");

    /** The subject to look up ("virat kohli"), or null. Plain Java (unit-tested). */
    static String subject(String heard) {
        if (heard == null) return null;
        String t = heard.toLowerCase(java.util.Locale.ROOT).replaceAll("[?.!,]+", " ").replaceAll("\\s+", " ").trim();
        Matcher m = ASK.matcher(t);
        if (!m.matches()) return null;
        String q = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3);
        q = q.trim();
        if (q.length() < 2 || NOT_SUBJECT.matcher(q).matches() || q.split(" ").length > 5) return null;
        return q;
    }

    private static final String LANG = "(hindi|telugu|tamil|kannada|malayalam|marathi|bengali|bangla|gujarati|punjabi|urdu|odia|english|french|spanish|german|arabic|japanese|chinese|korean|russian|italian|portuguese)";
    private static final Pattern TRANSLATE = Pattern.compile("^translate\\s+(.{1,80}?)\\s+(?:to|into|in)\\s+" + LANG + "$"
            + "|^how\\s+(?:do\\s+(?:you|i|we)|to)\\s+say\\s+(.{1,80}?)\\s+in\\s+" + LANG + "$|^what(?:'s| is)\\s+(.{1,60}?)\\s+in\\s+" + LANG + "$");
    private static final String[][] CODES = {{"hindi", "hi"}, {"telugu", "te"}, {"tamil", "ta"}, {"kannada", "kn"}, {"malayalam", "ml"}, {"marathi", "mr"},
            {"bengali", "bn"}, {"bangla", "bn"}, {"gujarati", "gu"}, {"punjabi", "pa"}, {"urdu", "ur"}, {"odia", "or"}, {"english", "en"}, {"french", "fr"},
            {"spanish", "es"}, {"german", "de"}, {"arabic", "ar"}, {"japanese", "ja"}, {"chinese", "zh-CN"}, {"korean", "ko"}, {"russian", "ru"},
            {"italian", "it"}, {"portuguese", "pt"}};

    /** Google Translate's address for "translate hello to hindi", or null. Plain Java (unit-tested). */
    static String translateLink(String heard) {
        if (heard == null) return null;
        String t = heard.toLowerCase(java.util.Locale.ROOT).replaceAll("[?.!,]+", " ").replaceAll("\\s+", " ").trim();
        Matcher m = TRANSLATE.matcher(t);
        if (!m.matches()) return null;
        String text = m.group(1) != null ? m.group(1) : m.group(3) != null ? m.group(3) : m.group(5);
        String lang = m.group(2) != null ? m.group(2) : m.group(4) != null ? m.group(4) : m.group(6);
        text = text.replaceAll("^[\"']|[\"']$", "").trim();
        if (text.isEmpty() || text.matches("(?:this|that|it|the time|the weather)")) return null;
        String code = "en";
        for (String[] c : CODES) if (c[0].equals(lang)) code = c[1];
        try { return "https://translate.google.com/?sl=auto&tl=" + code + "&op=translate&text=" + java.net.URLEncoder.encode(text, "UTF-8").replace("+", "%20"); }
        catch (java.io.UnsupportedEncodingException e) { return null; }
    }

    private static final String[][] MOODS = {
            {"^i(?:'m| am)\\s+(?:so\\s+|very\\s+|really\\s+)?bored$|^i\\s+have\\s+nothing\\s+to\\s+do$", "Let's fix that, Boss. Say: tell me a joke, or play some music, or open YouTube."},
            {"^i(?:'m| am)\\s+(?:so\\s+|very\\s+|really\\s+)?(?:hungry|starving)$", "Say: order biryani on Swiggy, or find restaurants near me, Boss."},
            {"^i\\s+(?:can't|cannot|cant)\\s+sleep$|^i\\s+have\\s+insomnia$|^(?:i(?:'m| am)\\s+)?not\\s+(?:able|getting)\\s+to\\s+sleep$", "Try slow breathing, Boss: in for four, out for six, and keep the screen away. Say: play rain sounds, and I'll put them on."},
            {"^i(?:'m| am)\\s+(?:feeling\\s+)?(?:so\\s+|very\\s+|really\\s+|a\\s+bit\\s+)?(?:sad|low|down|lonely|upset|depressed)$|^i\\s+feel\\s+(?:so\\s+|very\\s+|really\\s+)?(?:sad|low|down|lonely|upset)$", "I'm sorry you're feeling low, Boss. Talking to someone you trust often helps; say call and their name. Or say: play some calm music."},
            {"^i(?:'m| am)\\s+(?:feeling\\s+)?(?:so\\s+|very\\s+|really\\s+|a\\s+bit\\s+)?(?:stressed|anxious|tense|worried|overwhelmed)(?:\\s+out)?$", "Let's slow down a minute, Boss. Breathe in for four, hold for four, out for six. Say: play relaxing music, if that helps."},
            {"^i\\s+have\\s+(?:a\\s+)?(?:headache|head ache)$|^my\\s+head\\s+(?:hurts|is paining)$", "Sorry, Boss. Some water and a break from the screen can help. If it's bad or keeps coming back, please see a doctor."},
            {"^i(?:'m| am)\\s+(?:home|back|back home)$", "Welcome back, Boss."},
            {"^(?:hi|hello|hey|hey there|namaste|namaskaram|namaskar)(?: jarvis)?$", "Hello, Boss. What should I do?"},
            {"^(?:hi |hey |hello )?(?:jarvis )?how are you(?: doing| today)?(?: jarvis)?$|^(?:kaise ho|kya haal hai|ela unnav|ela unnavu|ela unnaru|what are you doing|em chestunnav|em chestunnavu|kya kar rahe ho|kya kar raha hai)(?: jarvis)?$", "I'm good and ready, Boss. What should I do?"},
            {"^(?:what(?:'s| is) your name|who are you|what are you)$|^(?:nuvvu evaru|nuvvevaru|nee peru enti|nee peru em ?iti|nee peru cheppu|tum kaun ho|aap kaun ho|tumhara naam kya hai|tera naam kya hai|aapka naam kya hai)$", "I'm Jarvis, your voice assistant on this phone, Boss. Say: what can you do."},
            {"^(?:you(?:'re| are) (?:awesome|amazing|the best|great|smart)|good job|well done|nice work|great job)(?: jarvis)?$", "Thank you, Boss."},
            {"^i(?:'m| am)\\s+(?:at\\s+the\\s+gym|working\\s+out|going\\s+for\\s+a\\s+(?:run|walk))$", "Have a good one, Boss. Say: start a stopwatch, or play workout music."}};

    /** A short, kind answer for how the user feels ("i'm bored", "i can't sleep") when there's no AI key, or null. Plain Java (unit-tested). */
    static String mood(String heard) {
        if (heard == null) return null;
        String t = heard.toLowerCase(java.util.Locale.ROOT).replaceAll("[?.!,]+", " ").replaceAll("\\s+", " ").trim();
        for (String[] m : MOODS) if (t.matches(m[0])) return m[1];
        return null;
    }

    /** The no-key path for a request Jarvis didn't understand. Main thread. */
    static void handle(WakeWordService s, String heard) {
        boolean ready = GeminiClient.online(s) && !s.phoneLocked();
        String feel = mood(heard);
        if (feel != null) { s.remember(heard, "mood answer (no AI key)"); s.say(feel, s::endInteraction); return; }
        String tr = ready ? translateLink(heard) : null;
        if (tr != null) { // "translate hello to hindi": Google Translate (its app opens the link where installed)
            s.remember(heard, "opened Google Translate (no AI key)");
            AppOpener.open(s, new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(tr)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            s.say("Here it is in Google Translate, Boss.", s::endInteraction);
            return;
        }
        // "Save your AI key" would send the owner after the wrong thing: the question needs the internet first.
        if (!GeminiClient.online(s) && (Everyday.isQuestion(heard) || Questions.general(heard, false) || subject(heard) != null || translateLink(heard) != null)) {
            s.remember(heard, "a question (offline, no AI key)");
            s.say("Boss, internet is unavailable, so I can't look that up. I can still perform offline actions.", s::endInteraction);
            return;
        }
        String q = ready ? subject(heard) : null;
        if (q != null) {
            s.updateNotification("Looking it up…", false);
            NetAnswer.ask(s, "jarvis-no-key-answer", () -> {
                try {
                    String words = FreeAnswers.wiki(q);
                    return words.startsWith("Boss, from ") ? words : null;
                } catch (java.io.IOException e) {
                    ErrorLog.ignored("NoKeyAnswer", e);
                    return Weather.offline(e) ? NetAnswer.NO_INTERNET : null; // Google can't open either
                }
            }, said -> {
                if (said == null) { google(s, heard); return; }
                s.remember(heard, NetAnswer.NO_INTERNET.equals(said) ? "a question (no internet, no AI key)" : "answered from Wikipedia (no AI key)");
                s.say(said, s::endInteraction);
            });
            return;
        }
        if (ready && (Everyday.isQuestion(heard) || Questions.general(heard, false))) { // the headlines or Wikipedia, else the Google page
            s.updateNotification("Looking it up…", false);
            final String city = WakeWordService.prefs(s).getString(WakeWordService.KEY_CITY, "Hyderabad");
            NetAnswer.ask(s, "jarvis-no-key-answer", () -> Questions.general(heard, false) ? LookUp.spoken(heard, city) : "", said -> {
                if (said == null || said.isEmpty()) { google(s, heard); return; }
                s.remember(heard, "answered from the web (no AI key)");
                s.say(said, s::endInteraction);
            });
            return;
        }
        s.remember(heard, "not a known command (no AI key)");
        s.say("Boss, I didn't understand that. Save your AI key (Gemini, ChatGPT, Claude, Grok or another) under AI service and key in Jarvis setup so I can understand more.", s::endInteraction);
    }

    /** True when Wikipedia's answer is one clear page (not "not found" or a list of meanings). Plain Java (unit-tested). */
    static boolean found(String json) {
        if (json == null) return false;
        try {
            org.json.JSONObject o = new org.json.JSONObject(json);
            return !o.optString("extract", "").trim().isEmpty() && !"disambiguation".equals(o.optString("type"));
        } catch (Exception e) { return false; }
    }

    // No Gemini: a question is still looked up, like a person would.
    private static void google(WakeWordService s, String heard) {
        s.remember(heard, "looked up on Google (no AI key)");
        AppOpener.open(s, new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com/search?q=" + android.net.Uri.encode(heard))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        s.say("Here's what Google says, Boss. Save your AI key and I'll answer myself.", s::endInteraction);
    }
}
