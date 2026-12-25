package com.growthos.jarvis;

import java.util.EnumSet;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Words meant for somebody else that are a command themselves: "tell ravi amma ki call chey" called Ravi, "message ravi
 * saying battery entha undi" read the battery out, "remind me at 5 pm to amma ko call karo" called Amma. What comes after
 * "tell ravi", "ravi ko bolo" or "remind me at 5 to" is only ever words. Pure Java (unit-tested).
 */
final class Framed {
    private Framed() { }

    /** Readings that keep the words as words, and ones about the messages themselves. */
    private static final Set<VoiceCommand.Type> KEPT = EnumSet.of(VoiceCommand.Type.SEND_MESSAGE, VoiceCommand.Type.SEND_LATER, VoiceCommand.Type.SMS, VoiceCommand.Type.EMAIL, VoiceCommand.Type.REPLY,
            VoiceCommand.Type.REMINDER, VoiceCommand.Type.REMINDER_PLAN, VoiceCommand.Type.AUTOMATION_SAVE, VoiceCommand.Type.UNKNOWN);

    private static final String NAME = "((?:my\\s+)?[a-z]{2,}(?:\\s[a-z]+)?)";
    private static final String TELL = "(?:cheppu|cheppandi|bolo|bol do|bol dena|bolna|batao|bata do|bata dena)";
    private static final Pattern SAYING = Pattern.compile("^(?:message|msg|text|whatsapp|tell|send (?:a )?(?:message|msg|text) to)\\s+" + NAME + "\\s+saying\\s+(.+)$");
    private static final Pattern NAME_TELL = Pattern.compile("^" + NAME + "\\s?(?:ko|ki|ku)\\s+" + TELL + "\\s+(?:ki\\s+)?(.+)$");
    private static final Pattern NAME_THAT = Pattern.compile("^" + NAME + "\\s?(?:ko|ki|ku)\\s+(.+?)\\s+ani\\s+(?:" + TELL + "|(?:message|msg)\\s+(?:pettu|pampu|cheyyi|chey))$");
    private static final Pattern REMIND = Pattern.compile("^remind me\\s+((?:at|in|on|after|tomorrow|today|tonight|every)\\b.*?)\\s+to\\s+(.+)$");
    /** Said about the message, not in it: "message ravi cancel". */
    private static final Pattern NOT_WORDS = Pattern.compile("(?:mat (?:bhejo|bhejna|karo|karna)|pampaku|pampakandi|cancel.*|vaddu|oddu|cheyyaku|(?:video|voice|audio) call)");

    /** "raviki ammaki call cheyyi ani cheppu": to Ravi, about Amma. Janaki and Devaki are names of their own. */
    private static final Pattern TWO_KI = Pattern.compile("^(?!janaki|jaanaki|devaki)([a-z]{3,}?)(?:ki|ku)\\s+([a-z]{3,}?)\\s?(ki|ku)\\s+(.+?)\\s+ani\\s+" + TELL + "$");

    private static final Pattern IN_LENGTH = Pattern.compile("\\bin (\\d+) (?:minutes|hours|seconds)\\b");

    /** The command read again as words for somebody, or null when it was read right. t is lower-case Latin. */
    static VoiceCommand fix(String t, VoiceCommand c) {
        if (c.target.startsWith("moto14:nag")) return null; // "remind me at 5 to pay until i do it"
        boolean email = c.type == VoiceCommand.Type.EMAIL && c.target.matches("(?:message|msg|text|tell|remind me)\\s.*|.+\\s(?:ko|ki|ku)\\s.+"); // "message ravi saying amma ki email pampu"
        Matcher m = REMIND.matcher(t);
        if (m.matches() && (email || !KEPT.contains(c.type) || c.type == VoiceCommand.Type.SEND_MESSAGE || c.type == VoiceCommand.Type.SEND_LATER || c.type == VoiceCommand.Type.SMS)) {
            VoiceCommand r = VoiceCommand.parse("remind me " + m.group(1) + " to something");
            if (r.type != VoiceCommand.Type.REMINDER && r.type != VoiceCommand.Type.REMINDER_PLAN || !"something".equals(r.message)) return null;
            VoiceCommand v = new VoiceCommand(r.type, r.target, m.group(2));
            v.when = r.when;
            return v;
        }
        if (c.type == VoiceCommand.Type.SEND_MESSAGE && (m = TWO_KI.matcher(t)).matches() && c.target.startsWith(m.group(1) + "k") && !Reword12.nobody(m.group(1)))
            return VoiceCommand.message(m.group(1), m.group(2) + " " + m.group(3) + " " + m.group(4));
        boolean inReminder = c.type == VoiceCommand.Type.REMINDER && c.message != null && NAME_TELL.matcher(c.message).matches() && t.startsWith(c.message);
        if (c.type == VoiceCommand.Type.SEND_MESSAGE && c.message != null) { // "ravi ki 10 minutes tarvata vastunna ani pettu" was sent as "in 10 minutes vastunna"
            Matcher in = IN_LENGTH.matcher(c.message), own;
            if (in.find() && (own = Pattern.compile("\\b" + in.group(1) + "\\s+[a-z]+\\s+(?:ke baad|baad|mein|me|lo|tarvata|taruvata)\\b").matcher(t)).find())
                return VoiceCommand.message(c.target, c.message.substring(0, in.start()) + own.group() + c.message.substring(in.end()));
        }
        if (KEPT.contains(c.type) && !inReminder && !email) return null;
        for (Pattern p : new Pattern[]{SAYING, NAME_TELL, NAME_THAT}) {
            if (!(m = p.matcher(t)).matches()) continue;
            String who = m.group(1), words = m.group(2);
            if (Reword12.nobody(who) || !name(who) || NOT_WORDS.matcher(words).matches() || c.type != VoiceCommand.Type.SEARCH && !MultiTask.parts(t).isEmpty()) return null;
            return VoiceCommand.message(who, words);
        }
        return null;
    }

    private static final Pattern PLAIN = Pattern.compile("^(?:message|msg|text|tell|whatsapp|inform)\\s+((?:my\\s+)?[a-z]{2,}(?:\\s[a-z]+)?)\\s+(?!(?:ko|ki|ku|ka|ke|ne|and|aur|mariyu)\\b)(.+)$");

    /**
     * "tell ravi amma ki call chey" with a contact Ravi, as "message ravi saying amma ki call chey" (which {@link #fix}
     * reads as words); any other sentence as it is. contact = this name is in the contacts.
     */
    static String saying(String text, VoiceCommand c, Predicate<String> contact) {
        if (KEPT.contains(c.type)) return text;
        String t = Reword12.plain(text);
        Matcher m = PLAIN.matcher(t);
        if (!m.matches() || SAYING.matcher(t).matches()) return text;
        String two = m.group(1), who = two, words = m.group(2);
        if (two.matches("me(?:\\s.*)?")) return text; // "tell me when ravi messages" sent "messages" to Ravi
        if (!contact.test(two.replaceFirst("^my ", ""))) { // "ravi amma ki call chey": the name is one word
            int i = two.lastIndexOf(' ');
            if (i < 0 || two.startsWith("my ") && two.indexOf(' ') == i || !contact.test(two.substring(0, i).replaceFirst("^my ", ""))) return text;
            who = two.substring(0, i);
            words = two.substring(i + 1) + " " + words;
            if (words.matches("(?:ko|ki|ku|ka|ke|ne|and|aur|mariyu)\\b.*")) return text;
        }
        return NOT_WORDS.matcher(words).matches() || c.type != VoiceCommand.Type.SEARCH && !MultiTask.parts(text).isEmpty() ? text : "message " + who + " saying " + words.replaceFirst("^(?:that|ki)\\s+(?=\\S+\\s)", "");
    }

    private static boolean name(String who) { return !who.matches("(?:.*\\s)?(?:battery|time|weather|news|phone|a|an|the|me|us|message|messages|list|alarm|timer|at|in|on|to|saying)(?:\\s.*)?"); }
}
