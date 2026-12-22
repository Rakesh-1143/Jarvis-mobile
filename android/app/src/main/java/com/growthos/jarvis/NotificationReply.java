package com.growthos.jarvis;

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
        final String[] n = JarvisNotifications.replyableFrom(s, c.target);
        if (n == null) return false;
        final String words = c.message.trim();
        s.say("Reply to " + n[1] + " on " + n[2] + ": " + words + ". Send it, Boss?", () -> s.listen(r -> {
            if (!Recipients.saidYes(r)) {
                s.remember(heard, "reply to " + n[1] + " not sent");
                s.say("Okay Boss, not sent.", s::endInteraction);
                return;
            }
            boolean sent = JarvisNotifications.replyByKey(s, n[0], words);
            s.remember(heard, sent ? "replied to " + n[1] + " in the notification: " + words : "reply to " + n[1] + " failed (notification gone)");
            if (sent) s.notePerson(n[1]); // "call him" right after means this person
            s.say(sent ? "Sent, Boss." : "Boss, I couldn't reply there. The notification may be gone.", s::endInteraction);
        }));
        return true;
    }
}
