package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * "message rahul and priya I'm running late": the people or chats in one spoken message, and the words Jarvis says
 * around sending to them. Pure text logic, no Android, so it is unit tested; {@link ChatSend} does the sending.
 */
final class Recipients {
    private Recipients() { }

    /** Most chats one spoken message goes to. More is easy to mishear and slow to confirm. */
    static final int MAX = 3;

    private static final Pattern JOIN = Pattern.compile("\\s*,\\s*(?:and\\s+|aur\\s+)?|\\s+(?:and|aur|&|plus|mariyu)\\s+|\\s*&\\s*", Pattern.CASE_INSENSITIVE);
    private static final Pattern LEAD = Pattern.compile("(?i)^(?:to|the|my)\\s+(?=\\S)");

    /**
     * The names in the spoken target, in order, each once: "rahul and priya" → [rahul, priya]; "rahul, priya and amit"
     * → three; "rahul and the family group" → [rahul, family group]; "family group" → [family group]. One name when
     * there is no "and", or when a part names nothing ("rahul and group"). May hold more than {@link #MAX}: the caller says so.
     */
    static List<String> split(String target) {
        List<String> out = new ArrayList<>();
        if (target == null || target.trim().isEmpty()) return out;
        String t = target.trim();
        String[] parts = JOIN.split(t);
        if (parts.length > 1 && ChatNames.key(parts[parts.length - 1]).isEmpty()) { out.add(t); return out; }
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String p : parts) {
            String name = LEAD.matcher(p.trim()).replaceFirst("").trim();
            if (name.isEmpty() || ChatNames.key(name).isEmpty()) continue;
            if (seen.add(AppMatcher.norm(name))) out.add(name);
        }
        if (out.isEmpty()) out.add(t);
        return out;
    }

    /**
     * As {@link #split(String)}, with the saved contacts' names: "amma nanna and ravi" → [amma, nanna, ravi], because Amma
     * and Nanna are two contacts and nobody is called "Amma Nanna" (Nanna got nothing before). Names run together are only
     * taken apart when every word of them is a saved name.
     */
    static List<String> split(String target, List<String> labels) {
        List<String> out = new ArrayList<>();
        for (String name : split(target)) {
            List<String> apart = labels == null ? null : apart(name.toLowerCase(java.util.Locale.ROOT).split("\\s+"), 0, labels);
            if (apart == null) apart = java.util.Collections.singletonList(name);
            for (String n : apart) if (!out.contains(n)) out.add(n);
        }
        return out;
    }

    /** The words from i on as saved names, the longest first ("mohammed ali" before "mohammed"), or null when they are not. */
    private static List<String> apart(String[] words, int i, List<String> labels) {
        if (i > 0 && i < words.length && words[i].equals("ko")) i++; // "amma ko nanna ko aur ravi ko"
        if (i >= words.length) return new ArrayList<>();
        for (int end = words.length; end > i; end--) {
            String name = String.join(" ", java.util.Arrays.asList(words).subList(i, end));
            if (!saved(name, labels)) continue;
            List<String> rest = apart(words, end, labels);
            if (rest != null) { rest.add(0, name); return rest; }
        }
        return null;
    }

    /**
     * {"amma and nanna", "happy anniversary"} from {"amma", "and nanna happy anniversary"}: saved names joined by "and" at
     * the start, then the words. Null when there is no second saved name after an "and", or no words.
     */
    static String[] namesThenWords(String[] split, List<String> labels) {
        String[] w = (split[0] + " " + split[1]).toLowerCase(java.util.Locale.ROOT).split("\\s+");
        List<String> names = new ArrayList<>();
        int i = 0;
        boolean joined = false;
        while (i < w.length && !joined) {
            if (!names.isEmpty() && w[i].matches("and|aur|&|mariyu")) { joined = true; i++; }
            int end = Math.min(w.length, i + 3);
            while (end > i && !saved(String.join(" ", java.util.Arrays.asList(w).subList(i, end)), labels)) end--;
            if (end == i) return null;
            names.add(String.join(" ", java.util.Arrays.asList(w).subList(i, end)));
            i = end;
        }
        if (!joined || i >= w.length) return null;
        String[] own = (split[0] + " " + split[1]).split("\\s+");
        return new String[]{String.join(" and ", names), String.join(" ", java.util.Arrays.asList(own).subList(i, own.length)).replaceFirst("^(?:that|saying|ki)\\s+", "")};
    }

    private static boolean saved(String name, List<String> labels) {
        String n = AppMatcher.norm(name);
        for (String l : labels) if (!n.isEmpty() && AppMatcher.norm(l).equals(n)) return true;
        return false;
    }

    /**
     * True when one saved contact is called the whole target, "and" included ("Tom and Jerry"): then it is one person,
     * not two, and is not split.
     */
    static boolean wholeName(String target, List<String> labels) {
        String t = AppMatcher.norm(target).replaceFirst("^(?:to|the|my)\\s+", "");
        if (t.isEmpty() || labels == null) return false;
        String ct = t.replace(" and ", " ").replace(" ", "");
        for (String l : labels) {
            String n = AppMatcher.norm(l);
            if (!n.isEmpty() && (n.equals(t) || n.replace(" and ", " ").replace(" ", "").equals(ct))) return true;
        }
        return false;
    }

    /**
     * The owner's answer to "Send it?" over the recognizer's guesses, best first: the first guess that is a yes or a no
     * decides. A "no" heard best is never overruled by a lower guess that happens to read "yes". A higher guess that
     * mixes in a no or a wait ("ok wait", "yes no", "haan nahi") is a doubt, never a yes, so a lower plain "ok" or
     * "yes" (often the same words cut short) does not send either. True only for a yes.
     */
    static boolean saidYes(List<String> guesses) {
        if (guesses == null) return false;
        for (String g : guesses) {
            if (g == null) continue;
            if (VoiceCommand.isNo(g)) return false;
            if (VoiceCommand.isYes(g)) return true;
            if (DOUBT.matcher(VoicePatterns.plain(g)).find()) return false;
        }
        return false;
    }

    /** A no or a wait anywhere in an answer that is neither a plain yes nor a plain no. */
    private static final Pattern DOUBT = Pattern.compile("(?i)\\b(?:no|nope|nah|not|never|don't|dont|do not|nahi|nahin|nai|mat|wait|ruko|ruk|hold|stop|cancel|later|baad mein|abhi nahi)\\b");

    /** "A", "A and B", "A, B and C" (with {@code last} in place of " and " before the last name). */
    static String join(List<String> names, String last) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < names.size(); i++) b.append(i == 0 ? "" : i == names.size() - 1 ? last : ", ").append(names.get(i));
        return b.toString();
    }

    /**
     * The question before anything is sent. Every chat is named exactly as its title reads (or the contact as saved),
     * so the owner knows exactly where the words go: "Send 'good night' to Family ❤️, Boss?",
     * "Send 'I'm running late' to Rahul Sharma and Priya, Boss?".
     */
    static String confirm(String text, List<String> titles) {
        return "Send '" + text.trim() + "' to " + join(titles, " and ") + ", Boss?";
    }

    /** After sending to several chats: "Sent to A and B, Boss." / "Sent to A. Not sent to B, Boss." / "Boss, nothing was sent." */
    static String summary(List<String> sent, List<String> notSent) {
        if (sent.isEmpty()) return notSent.isEmpty() ? "Boss, nothing was sent." : "Boss, nothing was sent to " + join(notSent, " or ") + ".";
        if (notSent.isEmpty()) return "Sent to " + join(sent, " and ") + ", Boss.";
        return "Sent to " + join(sent, " and ") + ". Not sent to " + join(notSent, " and ") + ", Boss.";
    }

    /** "Boss, I can message up to 3 chats at a time. Please name fewer." */
    static String tooMany() { return "Boss, I can message up to " + MAX + " chats at a time. Please name fewer."; }

    /** "Boss, I couldn't find X in your contacts or WhatsApp chats." */
    static String notFound(String name) { return "Boss, I couldn't find " + name.trim() + " in your contacts or WhatsApp chats."; }
}
