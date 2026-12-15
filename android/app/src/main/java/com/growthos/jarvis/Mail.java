package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * E-mails by voice, the way a person reads an inbox: first only who each mail is from and its subject,
 * then the whole mail when asked to open one. Pure Java (unit-tested); {@link MailJobs} does the taps.
 * Commands are MAIL with target "list", "open:N" (N counted from the top), "from:SENDER" or "read" (the open mail).
 */
final class Mail {
    private Mail() { }

    static final String GMAIL = "com.google.android.gm";
    /** How many titles are read out at once. */
    static final int TITLES = 5;

    private static final String MAIL = "(?:e-?mails?|mails?|gmails?|g mails?)";
    private static final String ORD = "(first|second|third|fourth|fifth|sixth|1st|2nd|3rd|4th|5th|6th|one|two|three|four|five|six|[1-6]|top|latest|newest|last|okati|modati|rendo|rendu|moodo|mudo|nalugo|aido)";

    private static final Pattern LIST = Pattern.compile("^(?:read|check|show|open|tell me|what are|go through|see|read out|read me|list)\\s+(?:out\\s+)?(?:all\\s+)?(?:of\\s+)?(?:my\\s+|the\\s+)?"
            + "(?:new\\s+|latest\\s+|recent\\s+|unread\\s+|today'?s\\s+|last\\s+(?:few\\s+|\\d+\\s+)?|top\\s+(?:\\d+\\s+)?)?(?:" + MAIL + "|inbox|gmail inbox|email inbox|mail inbox)"
            + "(?:\\s+(?:titles|subjects|headlines|inbox|list))?(?:\\s+(?:titles|subjects))?$"
            + "|^(?:any|do i have any|did i get any|have i got any|got any)\\s+(?:new\\s+)?(?:e-?mails?|mails?)(?:\\s+today)?$"
            + "|^(?:what(?:'s| is)? in|whats in)\\s+my\\s+(?:inbox|gmail|e-?mail|mail)$"
            + "|^(?:read|check)\\s+(?:my\\s+)?gmail$");
    private static final Pattern OPEN_N = Pattern.compile("^(?:open|read|go (?:in)?to|go inside|enter|show|show me|tap|click|check)\\s+(?:on\\s+)?(?:the\\s+|my\\s+)?" + ORD
            + "\\s+(?:e-?mail|mail|one in (?:my )?(?:inbox|gmail))(?:\\s+(?:fully|in full|completely|full))?$"
            + "|^(?:open|read|go (?:in)?to)\\s+(?:the\\s+)?(?:e-?mail|mail)\\s+(?:number\\s+|no\\s+)?" + ORD + "$"
            + "|^what does (?:the|my)\\s+" + ORD + "\\s+(?:e-?mail|mail) say$");
    private static final Pattern FROM = Pattern.compile("^(?:open|read|go (?:in)?to|show|show me|check|what does)\\s+(?:the\\s+|my\\s+)?(?:latest\\s+|last\\s+|new\\s+|recent\\s+)?(?:e-?mails?|mails?)\\s+(?:from|by|sent by|of)\\s+(.+?)(?:\\s+(?:fully|in full|completely|say|says))?$"
            + "|^(?:open|read)\\s+(?:the\\s+|my\\s+)?(?:latest\\s+|last\\s+|new\\s+)?(.+?)(?:'s)?\\s+(?:e-?mail|mail)$"
            + "|^what did (.+?)\\s+(?:e-?mail|mail)(?:\\s+me)?$"
            + "|^(?:any|do i have any|did i get any|have i got any|got any)?\\s*(?:new\\s+)?(?:e-?mails?|mails?)\\s+from\\s+(.+?)(?:\\s+today)?$|^(?:did|has)\\s+(.+?)\\s+(?:e-?mailed|mailed|e-?mail|mail|written to|write to|replied to)\\s+me(?:\\s+today)?$");
    private static final Pattern READ_OPEN = Pattern.compile("^(?:read|read out|read me)\\s+(?:this|the|that)\\s+(?:full\\s+|whole\\s+|entire\\s+|complete\\s+)?(?:e-?mail|mail)(?:\\s+(?:fully|in full|completely|to me))?$"
            + "|^read (?:the )?(?:full|whole|entire|complete) (?:e-?mail|mail)$|^what does (?:this|that) (?:e-?mail|mail) say$");
    /** Words that are not a sender in "read the X mail". */
    private static final Pattern NOT_SENDER = Pattern.compile("^(?:this|that|the|my|full|whole|entire|complete|new|latest|last|unread|all|g|an|a|send|sent|your|his|her|their|our|junk|spam|"
            + "first|second|third|fourth|fifth|sixth|1st|2nd|3rd|4th|5th|6th|one|two|three|four|five|six|top|newest|\\d+)$");

    private static final Pattern GMAIL_APP = Pattern.compile("^(?:open|launch|start)\\s+(?:the\\s+|my\\s+)?g ?mail(?:\\s+app)?$");
    private static final Pattern NEWEST = Pattern.compile("^(?:open|read|read out|read me|show me|check)\\s+(?:the\\s+|my\\s+)?(?:latest|newest|last|most recent|recent|new)\\s+(?:e-?mail|mail)$");

    /** The MAIL command in these words, or null. */
    static VoiceCommand parse(String t) {
        if (t == null || GMAIL_APP.matcher(t).matches()) return null; // "open gmail" opens the app
        if (NEWEST.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.MAIL, "open:1");
        if (READ_OPEN.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.MAIL, "read");
        if (LIST.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.MAIL, "list");
        Matcher m = OPEN_N.matcher(t);
        if (m.matches()) {
            String o = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3);
            return new VoiceCommand(VoiceCommand.Type.MAIL, "open:" + ordinal(o));
        }
        m = FROM.matcher(t);
        if (m.matches()) {
            String who = null;
            for (int g = 1; g <= 5 && who == null; g++) who = m.group(g);
            who = who.trim();
            if (!who.isEmpty() && !NOT_SENDER.matcher(who).matches() && who.split(" ").length <= 4) return new VoiceCommand(VoiceCommand.Type.MAIL, "from:" + who);
        }
        return null;
    }

    /** "second" or "rendo" → 2; "top", "latest" → 1. "last" means the newest too, the way people say "my last mail". */
    static int ordinal(String o) {
        switch (o == null ? "" : o) {
            case "rendo": case "rendu": return 2;
            case "moodo": case "mudo": return 3;
            case "nalugo": return 4;
            case "aido": return 5;
            default: return VoiceCommand.ordinal(o);
        }
    }

    // ---------- reading the inbox rows ----------

    private static final Pattern TIME = Pattern.compile("(?i)^(?:\\d{1,2}[:.]\\d{2}\\s*(?:am|pm|a\\.m\\.|p\\.m\\.)?|\\d{1,2}\\s*(?:am|pm)|yesterday|today|now|just now|\\d+\\s*(?:min|mins|minutes|h|hr|hrs|hours|d|days)(?:\\s+ago)?"
            + "|(?:mon|tue|wed|thu|fri|sat|sun)[a-z]*|\\d{1,2}\\s+(?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*(?:\\s+\\d{2,4})?|(?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\\s+\\d{1,2}(?:,?\\s+\\d{2,4})?"
            + "|\\d{1,2}/\\d{1,2}(?:/\\d{2,4})?)$");
    /** Bits of an inbox row that are not the sender or subject: counts, labels, buttons, section names. */
    private static final Pattern NOISE = Pattern.compile("(?i)^(?:\\d{1,3}|\\(\\d{1,3}\\)|unread|read|starred|not starred|important|inbox|primary|promotions|social|updates|forums|"
            + "attachment|has attachment|draft|drafts|sent|me|to me|search in mail|search in emails|compose|meet|chat|spaces|mail|mails|ad|sponsored|"
            + "(?:\\d+\\s+)?new|\\d+\\s+new|select|archive|delete|more options|.*\\bnew messages?\\b.*)$");

    /**
     * {sender, subject} of one inbox row from its texts in screen order (sender, time, subject, snippet in Gmail),
     * or null when the row is not a mail (a section header, a button, an ad bar).
     */
    static String[] title(List<String> texts) {
        List<String> keep = new ArrayList<>();
        for (String raw : texts) {
            if (raw == null) continue;
            String x = raw.replaceAll("\\s+", " ").trim();
            if (x.length() < 2 || TIME.matcher(x).matches() || NOISE.matcher(x).matches()) continue;
            if (!keep.contains(x)) keep.add(x);
        }
        if (keep.size() == 1 && keep.get(0).contains(", ")) { // one content description: "Unread, Amazon, Your order shipped, …"
            String[] p = keep.get(0).split(",\\s+");
            keep.clear();
            for (String x : p) { x = x.trim(); if (x.length() >= 2 && !TIME.matcher(x).matches() && !NOISE.matcher(x).matches()) keep.add(x); }
        }
        if (keep.size() < 2) return null;
        String sender = keep.get(0), subject = keep.get(1);
        if (sender.length() > 60) return null; // a sentence, not a name: not an inbox row
        sender = sender.replaceAll("\\s*\\(\\d+\\)$", "").replaceAll("\\s+\\d+$", "").trim(); // "Amazon (3)": a thread count
        if (subject.length() > 120) subject = subject.substring(0, 120).replaceFirst("\\s+\\S*$", "") + "…";
        return new String[]{sender, subject};
    }

    /** Titles of the rows that are mails, each with its row number (1 = top) on screen: {sender, subject, row}. */
    static List<String[]> titles(List<List<String>> rows) {
        List<String[]> out = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            String[] t = title(rows.get(i));
            if (t != null) out.add(new String[]{t[0], t[1], String.valueOf(i + 1)});
        }
        return out;
    }

    /** What Jarvis says for the inbox: senders and subjects only, never the body. */
    static String speakTitles(List<String[]> titles, int max) {
        if (titles.isEmpty()) return "Boss, I don't see any mails in your inbox.";
        int n = Math.min(max, titles.size());
        StringBuilder b = new StringBuilder("Boss, your latest ").append(n == 1 ? "mail. " : n + " mails. ");
        for (int i = 0; i < n; i++) {
            String[] t = titles.get(i);
            b.append(n == 1 ? "" : ORDINALS[i] + ", ").append("from ").append(t[0]).append(": ").append(t[1].replaceAll("[.!?…]+$", "")).append(". ");
        }
        b.append(n == 1 ? "Say open it to hear the full mail." : "Say open the first mail, or open the mail from a sender, to hear it in full.");
        return b.toString();
    }

    private static final String[] ORDINALS = {"First", "Second", "Third", "Fourth", "Fifth", "Sixth"};

    /** Index in titles of the newest mail from this sender (or about it in the subject), or -1. */
    static int from(List<String[]> titles, String who) {
        String w = who.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ").trim();
        if (w.isEmpty()) return -1;
        for (int i = 0; i < titles.size(); i++) { // the sender's name has the words
            String s = titles.get(i)[0].toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", " ");
            if ((" " + s + " ").contains(" " + w + " ") || s.replace(" ", "").contains(w.replace(" ", ""))) return i;
        }
        List<String> senders = new ArrayList<>();
        for (String[] t : titles) senders.add(t[0]);
        List<String> close = NameSuggest.similar(w, senders, 1); // misheard: "amajon"
        if (!close.isEmpty()) return senders.indexOf(close.get(0));
        for (int i = 0; i < titles.size(); i++) { // "the mail about my order": words of the subject
            String s = titles.get(i)[1].toLowerCase(Locale.ROOT);
            if (w.length() >= 4 && s.contains(w)) return i;
        }
        return -1;
    }
}
