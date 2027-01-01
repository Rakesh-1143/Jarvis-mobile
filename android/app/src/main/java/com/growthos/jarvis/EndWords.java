package com.growthos.jarvis;

import java.util.EnumSet;
import java.util.Set;

/**
 * Small Telugu and Hindi words at the end of a part of the sentence, which were taken for a part of the name or of the
 * message: "camera ni open chey" looked for an app called "camera ni", "torch ni on chey" was not understood, and "whatsapp lo
 * ravi ki hi ani message pampu" sent "hi ani message". Plain Java (EndWordsTest).
 */
final class EndWords {
    private EndWords() { }

    /** "ni" and "nu" mark what something is done to, as "ko" does in Hindi: "wifi ni off chey". */
    private static final Pattern OBJECT = Pattern.compile("(?<=\\S)\\s+(?:ni|nu)(?=\\s+\\S)"), ENDS = Pattern.compile("\\s+(?:ni|nu)$"), STARTS = Pattern.compile("^(?:ni|nu)\\s+");
    private static final String MESSAGE = "(?:message|msg|మెసేజ్|मैसेज|मेसेज)";
    private static final Pattern THAT_MESSAGE = Pattern.compile("(?i)^(.+?)\\s+(?:(?:ani|ane|anna|अनि|అని|అనే|ka|का)\\s+" + MESSAGE + "|ani|అని)$"),
            GREETING = Pattern.compile("(?i)^((?:hi+|hello|hey|bye|ok|okay|sorry|thank(?:s| you)|good (?:morning|night|evening|afternoon)|happy [a-z]+(?: [a-z]+)?|congrat[a-z]+|హాయ్|హలో|गुड मॉर्निंग|हाय|हेलो))\\s+" + MESSAGE + "$");
    private static final Set<VoiceCommand.Type> WORDS = EnumSet.of(VoiceCommand.Type.SEND_MESSAGE, VoiceCommand.Type.SEND_LATER, VoiceCommand.Type.SMS, VoiceCommand.Type.REPLY),
            PEOPLE = EnumSet.of(VoiceCommand.Type.SEND_MESSAGE, VoiceCommand.Type.SEND_LATER, VoiceCommand.Type.SMS, VoiceCommand.Type.CALL, VoiceCommand.Type.WHATSAPP_CALL, VoiceCommand.Type.OPEN_CHAT, VoiceCommand.Type.SHARE_SCREEN, VoiceCommand.Type.SHARE_LINK);

    /** The sentence without "ni" and "nu", or null when it has none: read again when nothing understood it. */
    static String withoutObject(String t) {
        Matcher m = OBJECT.matcher(t);
        return m.find() ? m.replaceAll("") : null;
    }

    /** {@code c} without them in the app's or person's name, and the message without "ani message". */
    static VoiceCommand tidy(String text, VoiceCommand c) {
        if (c == null) return null;
        VoiceCommand more = RemindMore.fix(text, c); if (more != c) return more; // "remind me on 5 and 10 january …", "kal subah 7 baje yaad dilao"
        if (c.type == VoiceCommand.Type.MESSAGES_FROM && OpenChat.NOT_A_NAME.matcher(c.target.trim()).matches()) { // "chivari message chaduvu": nobody is called "last"
            VoiceCommand last = OpenChat.parse(HeardCleanup.tidy(TeluguScript.latin(text)).toLowerCase(java.util.Locale.ROOT).replaceAll("[?.!,]+", " ").replaceAll("\\s+", " ").trim());
            if (last != null) return last;
        }
        if ((c.type == VoiceCommand.Type.OPEN_APP || c.type == VoiceCommand.Type.CLOSE_APP) && ENDS.matcher(c.target).find()) {
            String t = withoutObject(HeardCleanup.tidy(TeluguScript.latin(text)));
            VoiceCommand again = t == null ? null : VoiceCommand.parse(t);
            return again == null || again.type == VoiceCommand.Type.UNKNOWN ? with(c, ENDS.matcher(c.target).replaceFirst(""), c.message) : again;
        }
        if (c.type == VoiceCommand.Type.REMINDER_PLAN && !Reword14.withoutDate(c.message).equals(c.message)) return with(c, c.target, Reword14.withoutDate(c.message));
        String target = PEOPLE.contains(c.type) ? STARTS.matcher(c.target).replaceFirst("") : c.target, message = c.message;
        if (WORDS.contains(c.type)) {
            Matcher m = THAT_MESSAGE.matcher(message);
            if (m.matches()) message = m.group(1);
            m = GREETING.matcher(message);
            if (m.matches()) message = m.group(1);
        }
        return target.equals(c.target) && message.equals(c.message) ? c : with(c, target, message);
    }

    private static VoiceCommand with(VoiceCommand c, String target, String message) {
        VoiceCommand v = new VoiceCommand(c.type, target, message);
        v.when = c.when;
        v.loose = c.loose;
        v.askBrain = c.askBrain;
        return v;
    }
}
