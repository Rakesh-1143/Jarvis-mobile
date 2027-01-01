package com.growthos.jarvis;

import android.graphics.Rect;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The WhatsApp chat that is open: "what's the last message", "what did he say", "read the last three messages" and "read this
 * chat" read it from the screen, with who wrote what. The first two looked into the notifications, where a message of an
 * open chat never is, and reading the chat ran everything together. The words are plain Java (OpenChatTest).
 */
final class OpenChat {
    private OpenChat() { }

    private static final int CHAT_ROWS = 8;
    private static final String LAST = "(?:last|latest|newest|recent|most recent|aakh?ri|aakhiri|akh?iri|chivari|chivara)", MESSAGE = "(?:messages?|msgs?|texts?)", HERE = "(?:\\s+(?:here|in\\s+(?:this|the)\\s+(?:chat|conversation|group)|on\\s+(?:the\\s+|this\\s+)?screen))?";
    private static final String COUNT = "(?:\\s+(\\d{1,2}|two|three|four|five|six|ten|do|teen|rendu|moodu))?";
    private static final Pattern ASKED = Pattern.compile("^(?:(?:read|read out|tell me|show me|what(?:'s|s| is| are| was| were))\\s+)?(?:(?:the|my|is chat ka|is chat ke|ee chat lo)\\s+)?" + LAST + COUNT + "\\s+" + MESSAGE + HERE
            + "(?:\\s+(?:kya\\s+(?:hai|tha|aaya)|enti|emiti|emi|em\\s+undi|em\\s+vachindi|padho|padh\\s*do|sunao|batao|chaduvu|chadhuvu|cheppu|vinipinchu))?$");
    private static final Pattern THEIRS = Pattern.compile("^(?:read|read out|tell me|show me)\\s+(?:his|her|their)\\s+(?:(?:last|latest|new|recent)\\s+)?" + MESSAGE + HERE + "$|^what\\s+(?:has|have|did)\\s+(?:he|she|they)\\s+(?:said|sent|written|replied|reply|write|text|texted)(?:\\s+(?:me|back|here))?$"
            + "|^(?:usne|unhone|unone)\\s+kya\\s+(?:bola|likha|bheja|kaha|reply\\s+kiya)(?:\\s+hai)?$|^(?:atanu|ame|aame|vaadu|vadu|vaallu|vallu)\\s+(?:em|emi)\\s*(?:annadu|annaru|andi|anindi|cheppadu|cheppindi|chepparu|pampadu|pampindi|pampinchadu|pettadu|pettindi)$");

    private static final Pattern THESE = Pattern.compile("^(?:read|read out|tell me|show me)\\s+(?:me\\s+)?(?:these|all(?:\\s+(?:the|these|my))?|this\\s+chat'?s?|(?:the\\s+)?chat'?s?)\\s+" + MESSAGE + HERE + "$|^(?:ye|yeh|ee|ii)\\s+(?:messages?|msgs?|chat)\\s+(?:padho|padh\\s*do|sunao|chaduvu|chadhuvu|vinipinchu)$");
    private static final Pattern NEW = Pattern.compile("^(?:em|emaina|emanna|kotha|konni)\\s+" + MESSAGE + "\\s+(?:vachindi|vachayi|vachaya|vachinda|unnaya|unnayi)$|^(?:kya|koi|kaunsa|kaun\\s+sa|kiska|naya|koi\\s+naya|kya\\s+koi)\\s+(?:naya\\s+)?" + MESSAGE + "\\s+(?:aaya|aaye|aya|aye)(?:\\s+(?:hai|kya|hai\\s+kya|hain))?$|^(?:what|which)\\s+(?:new\\s+)?" + MESSAGE + "\\s+(?:came|did\\s+i\\s+get|have\\s+i\\s+got|do\\s+i\\s+have)$");
    private static final Pattern WHO_LAST = Pattern.compile("^who\\s+(?:messaged|texted|wrote\\s+to|wrote)\\s+me\\s+(?:last|just\\s+now|now)$|^who\\s+(?:sent|wrote)\\s+(?:me\\s+)?(?:this|that|(?:this|that|the|my)\\s+(?:" + LAST.substring(3, LAST.length() - 1) + ")?\\s*" + MESSAGE + ")" + HERE + "$"
            + "|^(?:" + LAST + "\\s+|ye\\s+|yeh\\s+|ee\\s+)" + MESSAGE + "\\s+(?:kisne\\s+(?:bheja|likha|kiya)(?:\\s+hai)?|kiska\\s+(?:hai|tha|aaya)|evaru\\s+(?:pamparu|pampinaru|pampincharu|pettaru|chesaru|rasaru)|evaridi)$");
    private static final Pattern NAMED = Pattern.compile("^(?:what(?:'s|s| is| was)|tell me|show me)\\s+(\\p{L}+(?:\\s\\p{L}+)?)'s?\\s+" + LAST + "\\s+" + MESSAGE + "$");
    /** Words before "message" that are no name: "chivari message chaduvu", "last message enti". */
    static final Pattern NOT_A_NAME = Pattern.compile("(?:my\\s+|the\\s+)?(?:" + LAST.substring(3, LAST.length() - 1) + "|ye|yeh|ee|em|kya|koi|kotha)");

    /** {@code null} for other sentences; else the reading of "last message kya hai", "read the last 3 messages", "read his message". t = plain small letters. */
    static VoiceCommand parse(String t) {
        Matcher m = ASKED.matcher(t);
        if (m.matches() && (m.group(1) != null || !t.matches(".*\\b(?:messages|msgs|texts)\\b.*"))) return new VoiceCommand(VoiceCommand.Type.READ_NOTIFICATIONS, "", m.group(1) == null ? "last" : "last:" + number(m.group(1)));
        if (THESE.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.READ_SCREEN, "");
        if (WHO_LAST.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.READ_NOTIFICATIONS, "", "last");
        m = NAMED.matcher(t);
        if (m.matches()) return new VoiceCommand(VoiceCommand.Type.MESSAGES_FROM, m.group(1));
        if (NEW.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.READ_NOTIFICATIONS, "");
        return THEIRS.matcher(t).matches() ? new VoiceCommand(VoiceCommand.Type.MESSAGES_FROM, "he") : null;
    }

    private static int number(String w) {
        String[] n = {"two|do|rendu", "three|teen|moodu", "four", "five", "six"};
        for (int i = 0; i < n.length; i++) if (w.matches(n[i])) return i + 2;
        return w.equals("ten") ? 10 : Math.max(1, Integer.parseInt(w));
    }

    /** How many of the newest messages {@link #parse} asked for. */
    static int count(String message) { return message.startsWith("last:") ? Integer.parseInt(message.substring(5)) : message.equals("last") ? 1 : 0; }

    /** Reads the newest n messages of the open chat (0: what is on the screen). False when no WhatsApp chat is open. */
    static boolean read(WakeWordService s, String heard, int n) {
        String who = WhatsAppSender.running() && !s.phoneLocked() ? WhatsAppChats.openPerson() : null;
        List<String[]> rows = who == null ? Collections.emptyList() : rows(who);
        if (rows.isEmpty()) return false;
        s.remember(heard, "read " + (n == 0 ? "the chat" : n + " of the chat") + " with " + who);
        s.say(marked(rows, n == 0 ? CHAT_ROWS : n), s::endInteraction);
        return true;
    }

    /** "What did Ravi say" with Ravi's chat open: everything Ravi wrote since the owner's last message, else the last thing. */
    static boolean theirs(WakeWordService s, String heard, String who) {
        String open = WhatsAppSender.running() && !s.phoneLocked() ? WhatsAppChats.openPerson() : null, asked = AppMatcher.norm(who);
        if (open == null) return false;
        List<String[]> rows = rows(open), their = asked.matches("he|she|they|him|her|them") || named(open, asked) ? since(rows) : by(rows, asked);
        if (their.isEmpty()) return false;
        s.remember(heard, "read what " + open + " wrote");
        s.say(marked(their, 4), s::endInteraction);
        return true;
    }

    /** What the others wrote after the owner's last message, else the last thing they wrote. rows: {who, words}, "" for the owner. Pure. */
    static List<String[]> since(List<String[]> rows) {
        List<String[]> out = new ArrayList<>();
        for (int i = rows.size() - 1; i >= 0 && !(rows.get(i)[0].isEmpty() && !out.isEmpty()); i--) if (!rows.get(i)[0].isEmpty()) out.add(0, rows.get(i));
        return out;
    }

    /** What one person of a group wrote. Pure. */
    static List<String[]> by(List<String[]> rows, String asked) {
        List<String[]> out = new ArrayList<>();
        for (String[] r : rows) if (!r[0].isEmpty() && named(r[0], asked)) out.add(r);
        return out;
    }

    private static boolean named(String name, String asked) { return !asked.isEmpty() && (" " + AppMatcher.norm(name) + " ").contains(" " + asked + " "); }

    /** "Ravi: where are you? You: on the way.": the name only where the writer changes. Pure. */
    static String say(List<String[]> rows, int n) { return Quoted.plain(marked(rows, n)); }

    /** The same, with everyone's words marked as theirs, so that they are heard in another voice. Pure. */
    static String marked(List<String[]> rows, int n) {
        StringBuilder b = new StringBuilder();
        String last = null;
        for (String[] r : rows.subList(Math.max(0, rows.size() - n), rows.size())) {
            String words = r[1].length() > 300 ? r[1].substring(0, 297) + "..." : r[1];
            if (b.length() > 0) b.append(Quoted.plain(b.toString()).matches("(?s).*[.!?…]") ? " " : ". ");
            if (!r[0].equals(last)) b.append(r[0].isEmpty() ? "You" : r[0]).append(": ");
            b.append(Quoted.by(r[0], words.replaceAll("https?://\\S+", "a link").trim()));
            last = r[0];
        }
        return b.toString();
    }

    // ---------- on the phone ----------

    /** The messages on the screen, oldest first: {who, words}, who "" for the owner's own. */
    private static List<String[]> rows(String title) {
        List<String[]> out = new ArrayList<>();
        AccessibilityNodeInfo root = WhatsAppSender.controlRoot();
        String pkg = root == null || root.getPackageName() == null ? "" : root.getPackageName().toString();
        if (pkg.isEmpty()) return out;
        List<AccessibilityNodeInfo> times = root.findAccessibilityNodeInfosByViewId(pkg + ":id/date"); // every message has its time
        List<Object[]> found = new ArrayList<>();
        Set<AccessibilityNodeInfo> seen = new HashSet<>();
        boolean group = false;
        for (AccessibilityNodeInfo time : times) {
            AccessibilityNodeInfo row = time.isVisibleToUser() ? row(time) : null;
            if (row == null || !seen.add(row)) continue;
            String words = first(row, pkg, "message_text"), name = first(row, pkg, "name_in_group_tv");
            if (words.isEmpty()) words = first(row, pkg, "caption");
            if (words.isEmpty()) words = kind(row, 0);
            if (words.isEmpty()) continue;
            group |= !name.isEmpty();
            boolean mine = !none(row.findAccessibilityNodeInfosByViewId(pkg + ":id/status"));
            Rect at = new Rect(); row.getBoundsInScreen(at);
            found.add(new Object[]{at.top, mine ? "" : name.isEmpty() ? null : name, words});
        }
        found.sort((a, b) -> Integer.compare((Integer) a[0], (Integer) b[0]));
        String who = group ? "Someone" : title;
        for (Object[] f : found) { // a group shows the name on the first of several messages only
            String name = (String) f[1];
            if (name != null && !name.isEmpty()) who = name;
            out.add(new String[]{name != null && name.isEmpty() ? "" : who, (String) f[2]});
        }
        return out;
    }

    /** The message this time belongs to: the part of the list it is in. */
    private static AccessibilityNodeInfo row(AccessibilityNodeInfo n) {
        for (int i = 0; i < 12 && n != null; i++) {
            AccessibilityNodeInfo up = n.getParent();
            if (up == null) return null;
            if (up.isScrollable() || String.valueOf(up.getClassName()).matches(".*(?:ListView|RecyclerView)")) return n;
            n = up;
        }
        return null;
    }

    private static boolean none(List<AccessibilityNodeInfo> l) { return l == null || l.isEmpty(); }

    private static String first(AccessibilityNodeInfo row, String pkg, String id) {
        List<AccessibilityNodeInfo> l = row.findAccessibilityNodeInfosByViewId(pkg + ":id/" + id);
        return none(l) || l.get(0).getText() == null ? "" : l.get(0).getText().toString().trim();
    }

    /** A message without words: "a photo", "a voice message". */
    private static String kind(AccessibilityNodeInfo n, int depth) {
        if (n == null || depth > 12) return "";
        for (CharSequence l : new CharSequence[]{n.getContentDescription(), n.getText()}) {
            Matcher m = l == null ? null : KIND.matcher(l.toString().toLowerCase(Locale.ROOT));
            if (m != null && m.find()) return "a " + m.group(1).replace("audio", "voice message").replace("voice note", "voice message").replace("image", "photo");
        }
        for (int i = 0; i < n.getChildCount(); i++) { String k = kind(n.getChild(i), depth + 1); if (!k.isEmpty()) return k; }
        return "";
    }
    private static final Pattern KIND = Pattern.compile("\\b(voice message|voice note|audio|photo|image|video|sticker|gif|document|contact|location|poll)\\b");
}
