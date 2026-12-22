package com.growthos.jarvis;

import java.util.List;
import java.util.regex.Pattern;

/**
 * "reply to Rahul saying yes" while Rahul's message waits in a notification that has a Reply box (Messages, Telegram,
 * Signal, WhatsApp and most chat apps): the reply is read back and asked first ("Send it, Boss?"), then typed into
 * that notification's Reply box, so it goes to the very chat the message came from and no app has to open. Without
 * such a notification the usual message path runs as before. Called from {@link CommandRunner} for SEND_MESSAGE.
 */
final class NotificationReply {
    private NotificationReply() { }

    /** The owner said "reply" (or "jawab do"), not just "message". */
    private static final Pattern REPLY = Pattern.compile("(?i)(?:^|\\s)(?:reply|respond|jawab|javab)(?:\\s|$)");

    /** True when the words ask to reply to someone with words already said ("reply to rahul saying yes"). */
    static boolean asksReply(String heard, VoiceCommand c) {
        return c != null && c.type == VoiceCommand.Type.SEND_MESSAGE && c.target != null && !c.target.trim().isEmpty()
                && c.message != null && !c.message.trim().isEmpty() && heard != null && REPLY.matcher(heard).find();
    }

    /** True when Jarvis took the reply (asked first, then sent only after a yes); false to go on the usual way. */
    static boolean offer(WakeWordService s, String heard, VoiceCommand c) {
        if (!asksReply(heard, c) || !JarvisNotifications.connected()) return false;
        final List<String[]> all = JarvisNotifications.replyableFrom(s, c.target);
        if (all == null || all.isEmpty()) return false;
        final String words = c.message.trim();
        if (all.size() == 1) { confirm(s, heard, all.get(0), words); return true; }
        // Two people (or one name in two apps) have a notification that fits: ask which, never guess.
        s.say(whichOne(all), () -> s.listen(r -> {
            int i = -1;
            for (String g : r == null ? java.util.Collections.<String>emptyList() : r) if ((i = pick(g, all)) >= 0) break;
            if (i < 0) {
                s.remember(heard, "reply to " + c.target + " not sent (which one unclear)");
                s.say("Okay Boss, not sent.", s::endInteraction);
                return;
            }
            confirm(s, heard, all.get(i), words);
        }));
        return true;
    }

    /** Reads the reply back and asks; sends only after a yes, and only to that very notification. */
    private static void confirm(WakeWordService s, String heard, String[] n, String words) {
        s.say("Reply to " + n[1] + " on " + n[2] + ": " + words + ". Send it, Boss?", () -> s.listen(r -> {
            if (!Recipients.saidYes(r)) {
                s.remember(heard, "reply to " + n[1] + " not sent");
                s.say("Okay Boss, not sent.", s::endInteraction);
                return;
            }
            boolean sent = JarvisNotifications.replyByKey(s, n[0], n[1], words);
            s.remember(heard, sent ? "replied to " + n[1] + " in the notification: " + words : "reply to " + n[1] + " failed (notification gone)");
            if (sent) s.notePerson(n[1]); // "call him" right after means this person
            s.say(sent ? "Sent, Boss." : "Boss, I couldn't reply there. " + n[1] + "'s notification is gone, so I sent nothing.", s::endInteraction);
        }));
    }

    // ---------- plain Java (NotificationReplyTest) ----------

    /**
     * The name of a one-to-one chat from a notification's title and conversation title, or null for a group chat:
     * "Rahul (2 messages)" is "Rahul"; "Family: Rahul", "Rahul @ Family" or a conversation title that isn't the
     * sender's name are groups.
     */
    static String chatTitle(String title, String conversation) {
        String t = title == null ? "" : title.replaceAll("\\(\\d+ (?:new )?messages?\\)", "").trim();
        if (t.isEmpty() || t.equals("null")) return null;
        if (conversation != null && !conversation.isEmpty() && !ScheduledMessages.sameChat(conversation, t)) return null;
        if (t.contains(" @ ") || t.matches(".+:\\s.+")) return null; // older group notifications: "Rahul @ Family", "Family: Rahul"
        return t;
    }

    /** True when the notification still shows the chat the owner said yes to (now null: gone, a group or a code now). */
    static boolean samePerson(String askedTitle, String nowTitle) {
        return askedTitle != null && nowTitle != null && ScheduledMessages.sameChat(nowTitle, askedTitle);
    }

    /** Adds {key, name, app} unless that name in that app is already there (newest first: the first one stays). */
    static void addChoice(List<String[]> out, String[] n) {
        for (String[] o : out) if (o[1].equalsIgnoreCase(n[1]) && o[2].equalsIgnoreCase(n[2])) return;
        out.add(n);
    }

    /** "Boss, Rahul Sharma on WhatsApp, or Rahul Verma on Messages. Which one should I reply to?" */
    static String whichOne(List<String[]> all) {
        StringBuilder b = new StringBuilder("Boss, I see ");
        int n = Math.min(all.size(), 3);
        for (int i = 0; i < n; i++) b.append(i == 0 ? "" : i == n - 1 ? ", or " : ", ").append(all.get(i)[1]).append(" on ").append(all.get(i)[2]);
        return b.append(". Which one should I reply to?").toString();
    }

    private static final String[][] ORDINALS = {{"first", "1st", "pehla", "pehli", "pahla", "pehle"}, {"second", "2nd", "dusra", "doosra", "dusri", "dusre"}, {"third", "3rd", "teesra", "tisra", "teesri"}};

    /** Which choice the answer names (a name word or app only one of them has, or first/second), or -1 when unclear. */
    static int pick(String answer, List<String[]> all) {
        if (answer == null || all == null || all.isEmpty()) return -1;
        String a = " " + norm(answer) + " ";
        if (a.matches(".* (?:no|nahi|cancel|stop|none|neither|leave it) .*")) return -1;
        int found = -1;
        for (int i = 0; i < all.size(); i++) {
            boolean hit = i < ORDINALS.length && hitsAny(a, ORDINALS[i]);
            if (!hit) for (String w : (all.get(i)[1] + " " + all.get(i)[2]).split("\\s+")) {
                String x = norm(w);
                if (x.length() > 1 && a.contains(" " + x + " ") && !sharedByAll(x, all)) { hit = true; break; }
            }
            if (!hit) continue;
            if (found >= 0) return -1; // names two of them
            found = i;
        }
        return found;
    }

    private static boolean hitsAny(String a, String[] words) {
        for (String w : words) if (a.contains(" " + w + " ")) return true;
        return false;
    }

    private static boolean sharedByAll(String word, List<String[]> all) {
        for (String[] o : all) if (!(" " + norm(o[1] + " " + o[2]) + " ").contains(" " + word + " ")) return false;
        return true;
    }

    private static String norm(String s) { return s.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9\\u0900-\\u0d7f ]", " ").replaceAll("\\s+", " ").trim(); }
}
