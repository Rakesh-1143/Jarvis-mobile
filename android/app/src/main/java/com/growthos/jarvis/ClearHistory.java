package com.growthos.jarvis;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import java.util.List;
import java.util.regex.Pattern;

/**
 * "Clear history", "can you clear my chat history", "history clear karo", "history delete cheyyi": forgets what was said to
 * Jarvis, after a yes. That is the conversation the AI remembers, the recent commands with their results, the screen jobs
 * and the chat on KALKI's page. Notes, reminders, lists and the facts the owner asked Jarvis to remember stay.
 * The phone does it, never the AI: the AI has no such action, so it sent the screen agent looking for a button to tap.
 * Only Jarvis's own history: "clear youtube history" and "clear agent history" are other jobs. With a browser, YouTube or a
 * chat app on screen the question says which history is meant, and "no, YouTube's" shows where to clear that one.
 * The words and the question are plain Java (ClearHistoryTest).
 */
final class ClearHistory {
    private ClearHistory() { }

    /** The INFO command for it (EverydayJobs runs it). */
    static final String TARGET = "history:clear";

    // ---- The words ----

    private static final String DO = "(?:karo|karna|karni|kar do|kar de|kardo|karde|kar dena|kar dijiye|kar lo|karlo|kar|kijiye|kariye|kro"
            + "|ch[ei]+y?y?[iua]?|chey+andi|chey+ali|chey+ava|chey+agalava|chese?y+i?|chese?y+andi|chesko|chai)";
    /** Also as the phone writes Hindi and Telugu script in Latin letters ("kliyar", "dileet"). */
    private static final String CLEAR = "(?:clear|clean|cleanup|delete|erase|wipe|remove|reset|empty|kliyar|klear|dileet)";
    private static final String HISTORY = "(?:history|histories|his story|histri|histr?ee|histary|histari|histery|histori|itiha+s|charith?ra)";
    private static final String CHAT = "(?:chats?|chait|conversations?|baa?t ?cheet)";
    private static final String COMMANDS = "(?:commands?(?: (?:log|list|history))?|logs?)";
    /** Words around it that still mean Jarvis's own history. */
    private static final String OWN = "(?:(?:all|of|the|my|our|your|this|that|a|an|old|past|previous|recent|full|whole|entire|complete|jarvis(?:'?s)?|kalki(?:'?s)?"
            + "|chats?|chait|conversations?|baa?t ?cheet|commands?|voice|assistant|ai"
            + "|meri|mera|mere|apni|apna|sari|saari|sara|saara|puri|poori|pura|poora|sab|purani|ki|ka|ke|naa?|nee|ni|mana|maa|mot+h?am|ant[h]?a|anni|total|patha|pata)\\s+)*";
    private static final String WHOLE = "(?:\\s+(?:ko|ku|ni|nu|mot+h?am|ant[h]?a|anni|total|full|sab|sara|saara|sari|saari|puri|poori|pura|poora|all|kuda|bhi|ab|abhi|ippudu))*";
    private static final String END = "(?:\\s+(?:please|now|completely|fully|all|once|too|also|for me|right now|quickly|hai|abhi|ippudu|jaldi|okasari|ek baar|" + DO + "))*";
    private static final String WITH = "(?:\\s+(?:with|of|from|for|in)\\s+(?:you|me|us|jarvis|kalki|this app|my chats?|my conversations?|our chats?))?";

    /** "clear my chat history", "delete our conversation", "clear history karo", "delete everything I said to you". */
    private static final Pattern VERB_FIRST = Pattern.compile("^(?:(?:let's|lets|kindly|quickly|also|and|then|just)\\s+)*(?:" + CLEAR + "(?:\\s+(?:up|out|off))?|wipe out|get rid of|forget)(?:\\s+" + DO + ")?\\s+"
            + OWN + "(?:" + HISTORY + "|" + CHAT + "|" + COMMANDS + ")" + WITH + END + "$|^" + CLEAR + "\\s+(?:everything|all|what)(?:\\s+that)?\\s+(?:i|i've|i have|we|we've|we have)\\s+(?:said|asked|told|talked|spoke|spoken)(?:\\s+(?:(?:to|with)\\s+)?you)?" + END + "$");
    /** "history clear karo", "meri chat history delete kar do", "naa history teeseyi", "history clear". Never with a no in it ("history delete cheyyaku"). */
    private static final Pattern NOUN_FIRST = Pattern.compile("^" + OWN + "(?:" + HISTORY + "|" + CHAT + ")" + WHOLE + "\\s+(?!\\S*(?:aku|akandi|aka|vaddu|oddu)\\b)(?:" + CLEAR + "(?:\\s+" + DO + ")?"
            + "|(?:mita|hata|uda|saa?f|saph|khali|nikaa?l)(?:\\s+(?:do|dena|de|dijiye|daa?lo|" + DO + "))?|(?:mita|hata|uda)(?:o|do|na|iye)"
            + "|th?(?:ee|i)se(?:se)?y\\w*|th?udich\\w*|cher[iu]p\\w*|th?olagin\\w*)" + END + "$");

    /** Another app's or the agent's history: never this command, and never a search for the word "history" either. */
    private static final Pattern OTHER = Pattern.compile("^" + CLEAR + "\\s+(?:(?:my|the|all|of)\\s+)*(?:search|browser|browsing|web|google|internet|watch)\\s+" + HISTORY + "$");

    /**
     * The command for words said to Jarvis (lower case, without "can you", "please" or its name): INFO "history:clear", UNKNOWN
     * for another app's history that would read as a search, or null when it is something else.
     */
    static VoiceCommand command(String t) {
        if (asked(t)) return new VoiceCommand(VoiceCommand.Type.INFO, TARGET, "");
        return t != null && OTHER.matcher(t).matches() ? new VoiceCommand(VoiceCommand.Type.UNKNOWN, t) : null;
    }

    static boolean asked(String t) { return t != null && (VERB_FIRST.matcher(t).matches() || NOUN_FIRST.matcher(t).matches()); }

    // ---- The question ----

    private static final Pattern APPS = Pattern.compile("com\\.google\\.android\\.(?:youtube|apps\\.youtube\\.music|googlequicksearchbox)|com\\.whatsapp(?:\\.w4b)?|org\\.telegram\\.messenger|com\\.google\\.android\\.apps\\.messaging|com\\.instagram\\.android|com\\.facebook\\.orca|com\\.discord|com\\.openai\\.chatgpt|com\\.google\\.android\\.apps\\.bard");

    /** True when the app on screen keeps a history or chats of its own, so "clear history" could mean that one. */
    static boolean hasOwn(String pkg) {
        return pkg != null && (WebSafe.browser(pkg) || APPS.matcher(pkg).matches());
    }

    /** app = the label of the app on screen when {@link #hasOwn}, else null. */
    static String question(String app) {
        String kept = " Your notes, reminders and saved facts stay.";
        return app == null ? "Clear everything you said to me, Boss?" + kept : "I'll clear only my own history with you, Boss, not " + app + "'s." + kept + " Shall I?";
    }

    /** "No, YouTube's", "the Chrome one", "browser history": the other history was meant. */
    static boolean meansApp(List<String> answer, String app) {
        if (app == null || answer == null) return false;
        String name = Pattern.quote(app.toLowerCase(java.util.Locale.ROOT).split(" ")[0]);
        Pattern p = Pattern.compile("\\b(?:" + name + "|browser|browsing|website|watch|search|that app|this app)\\b");
        for (String a : answer) if (a != null && p.matcher(a.toLowerCase(java.util.Locale.ROOT).replace("you tube", "youtube").replace("whats app", "whatsapp")).find()) return true;
        return false;
    }

    /** Where the other history is cleared. The owner taps it: Jarvis never deletes anything in another app. */
    static String whereWords(String pkg, String app) {
        if (WhatsAppSender.YOUTUBE.equals(pkg)) return "Here is YouTube's history, Boss. Tap the three dots at the top, then Clear all watch history.";
        if ("com.android.chrome".equals(pkg)) return "In Chrome, tap the three dots, then Delete browsing data, Boss.";
        if (WebSafe.browser(pkg)) return "In " + app + ", open the menu, then History, and delete it there, Boss.";
        return "I don't delete chats in " + app + ", Boss. Open the chat's menu to clear it.";
    }

    // ---- Doing it ----

    /** Asks first, then clears. Main thread. */
    static void ask(WakeWordService s, String heard, Runnable done) {
        if (s.phoneLocked()) { s.remember(heard, "clear history: phone locked"); s.say("Boss, please unlock the phone first, then ask me again.", done); return; }
        String pkg = WhatsAppSender.foregroundApp();
        String app = hasOwn(pkg) ? s.appLabel(pkg) : null;
        s.remember(heard, "clear history: asking" + (app == null ? "" : " (" + app + " is open)"));
        s.say(question(app), () -> s.listen(r -> {
            if (meansApp(r, app)) {
                s.remember(heard, "clear history: " + app + "'s own was meant");
                if (WhatsAppSender.YOUTUBE.equals(pkg)) AppOpener.open(s, new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/feed/history")).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                s.say(whereWords(pkg, app), done);
            } else if (Recipients.saidYes(r)) {
                clear(s);
                s.lastAction = null;
                s.lastActionHeard = "";
                s.lastResult = "";
                s.notePerson(null);
                s.say("Done, Boss. My history is cleared.", done);
            } else {
                s.remember(heard, "clear history: not confirmed");
                s.say("Okay Boss, I kept it.", done);
            }
        }));
    }

    /** Everything that was said. The command itself isn't written down again after this. */
    static void clear(Context c) {
        GeminiClient.forgetConversation();
        AgentHistory.clear(c);
        CommandLog.clear(c);
        Learning.forgetMisses(c);
        WakeWordService.prefs(c).edit().putBoolean(PAGE_WAITS, true).apply();
        Runnable open = page;
        if (open != null) WhatsAppSender.main.post(open);
    }

    // ---- The chat on KALKI's page ----

    /** Set until the page has cleared its chat: now when it is open, else the next time it opens. */
    private static final String PAGE_WAITS = "clear_page_chat";
    /** Clears the chat on the open page (MainActivity sets it while its page is loaded). */
    static volatile Runnable page;
    /** Run on the page: its own "clear" button (chat on screen and saved chat), then the saved chat on pages without one. */
    static final String ON_PAGE = "(function(){try{var b=document.getElementById('clear-btn');if(b)b.click();localStorage.removeItem('jarvis_chat_memory')}catch(e){/* storage is blocked: nothing is kept there */}})()";

    static boolean pageWaits(Context c) { return WakeWordService.prefs(c).getBoolean(PAGE_WAITS, false); }
    static void pageCleared(Context c) { WakeWordService.prefs(c).edit().remove(PAGE_WAITS).apply(); }
}
