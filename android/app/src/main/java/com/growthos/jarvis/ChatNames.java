package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Matching a spoken chat name ("family group", "the office wala group") to WhatsApp chat titles as they appear
 * ("Family ❤️", "Office Friends"). Pure text logic, no Android: {@link WhatsAppChats} reads the titles off the screen.
 * The word "group" may be said or not, and may be in the title or not. Only whole words count; nothing is guessed
 * from a name that merely sounds alike, so a chat is never picked by a speech slip.
 */
final class ChatNames {
    private ChatNames() { }

    /** Words that say what kind of chat it is, not which one. */
    private static final Pattern FILLER = Pattern.compile("^(?:the|my|our|group|grp|groups|whatsapp|chat|wala|waala|vala|and|aur|ka|ki|ke)$");
    private static final Pattern GROUP = Pattern.compile("(?i)(?:^|.*\\s)(?:group|grp)(?:\\s+(?:chat|pe|par|mein|me|lo|ko))?\\s*$");

    /** True when the spoken name says it is a group ("family group", "office grp", "family group ko"). */
    static boolean saysGroup(String spoken) {
        return spoken != null && GROUP.matcher(spoken.trim()).matches();
    }

    /** The words that name the chat: lowercase, no emoji or punctuation, without "the", "group", "whatsapp" and the like. */
    static String key(String name) {
        String n = AppMatcher.norm(name);
        if (n.isEmpty()) return "";
        StringBuilder b = new StringBuilder();
        for (String w : n.split(" ")) if (!w.isEmpty() && !FILLER.matcher(w).matches()) b.append(b.length() == 0 ? "" : " ").append(w);
        return b.toString();
    }

    /**
     * What to type into WhatsApp's search box for a spoken name or a title: its words in any script, without emoji or
     * the filler words. Falls back to the plain text when nothing is left (a title made only of emoji).
     */
    static String query(String name) {
        if (name == null) return "";
        String t = name.trim();
        StringBuilder b = new StringBuilder();
        for (String w : t.split("[^\\p{L}\\p{M}\\p{N}]+")) { // marks kept: Hindi vowel signs are part of the word
            if (!w.matches(".*[\\p{L}\\p{N}].*") || FILLER.matcher(w.toLowerCase(Locale.ROOT)).matches()) continue; // a lone emoji modifier is no word
            b.append(b.length() == 0 ? "" : " ").append(w);
        }
        return b.length() == 0 ? t : b.toString();
    }

    /**
     * The chat titles that the spoken name means, in screen order, each once. Exact names first: when some title is
     * exactly the name (ignoring case, emoji, punctuation and the word "group"), only those count. Otherwise every
     * title that holds all the spoken words as whole words ("family" in "Sharma Family" and "Family Trip": two, so the
     * caller asks which). Empty when nothing fits.
     */
    static List<String> matches(String spoken, List<String> titles) {
        List<String> out = new ArrayList<>();
        String q = key(spoken);
        if (q.isEmpty() || titles == null) return out;
        String cq = q.replace(" ", "");
        LinkedHashSet<String> exact = new LinkedHashSet<>(), words = new LinkedHashSet<>();
        for (String t : titles) {
            if (t == null || t.trim().isEmpty()) continue;
            String title = t.trim(), k = key(title);
            if (k.isEmpty()) continue; // only emoji or another script: can't be matched safely by spoken words
            if (k.equals(q) || k.replace(" ", "").equals(cq)) exact.add(title);
            else if (hasAllWords(k, q)) words.add(title);
        }
        out.addAll(exact.isEmpty() ? words : exact);
        return out;
    }

    private static boolean hasAllWords(String key, String q) {
        String padded = " " + key + " ";
        for (String w : q.split(" ")) if (w.length() < 2 || !padded.contains(" " + w + " ")) return false;
        return true;
    }

    /** True when two of the titles read the same once emoji and case are gone ("Family ❤️" and "Family 💙"). */
    static boolean lookAlike(List<String> titles) {
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String t : titles) if (!seen.add(AppMatcher.norm(t))) return true;
        return false;
    }

    /** Most chats offered in one question; more than this and the owner is asked to say more of the name. */
    static final int MAX_CHOICES = 3;

    /** "Boss, 2 WhatsApp chats match family: Family ❤️ or Family Trip? Say the name, or say first or second." */
    static String whichChat(String spoken, List<String> titles) {
        String who = spoken == null ? "" : spoken.trim();
        if (titles.size() > MAX_CHOICES) return "Boss, " + titles.size() + " WhatsApp chats match " + who + ". Please say more of the name.";
        StringBuilder b = new StringBuilder("Boss, ").append(titles.size()).append(" WhatsApp chats match ").append(who).append(": ");
        b.append(Recipients.join(titles, " or ")).append("? Say ");
        String order = titles.size() == 2 ? "first or second." : "first, second or third.";
        return b.append(lookAlike(titles) ? order : "the name, or say " + order).toString();
    }

    /**
     * Which title the answer picks, or -1 (no, cancel, unclear). When two titles read the same out loud, only "first",
     * "second" or "third" can tell them apart, so a spoken name picks nothing then.
     */
    static int pickChat(String answer, List<String> titles) {
        if (answer == null || titles == null || titles.isEmpty()) return -1;
        if (lookAlike(titles)) return ordinal(answer, titles.size());
        List<String> keys = new ArrayList<>();
        for (String t : titles) keys.add(AppMatcher.norm(t));
        return NameSuggest.pick(answer, keys);
    }

    private static final Pattern FIRST = Pattern.compile("first|1st|1|pehla|pehli|pehle|pahla|pahli|okati|modati|modatidi");
    private static final Pattern SECOND = Pattern.compile("second|2nd|two|2|doosra|dusra|doosri|dusri|doosre|dusre|rendu|rendodi");
    private static final Pattern THIRD = Pattern.compile("third|3rd|three|3|teesra|tisra|teesri|tisri|teesre|moodu|muddodi");

    /** "the second one", "doosra wala", "last": 0-based place among n, or -1 (also for "no" or two places in one answer). */
    static int ordinal(String answer, int n) {
        String a = AppMatcher.norm(answer);
        if (a.isEmpty() || VoiceCommand.isNo(a)) return -1;
        int found = -1;
        for (String w : a.split(" ")) {
            int i = FIRST.matcher(w).matches() ? 0 : SECOND.matcher(w).matches() ? 1 : THIRD.matcher(w).matches() ? 2 : w.matches("last|final") ? n - 1 : -1;
            if (i < 0) continue;
            if (found >= 0 && found != i) return -1;
            found = i;
        }
        if (found < 0 && a.matches("(?:(?:number|option)\\s+)?one")) found = 0; // "one" alone; in "the second one" it is just a word
        return found < n ? found : -1;
    }
}
