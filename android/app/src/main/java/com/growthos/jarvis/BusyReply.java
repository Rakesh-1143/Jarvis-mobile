package com.growthos.jarvis;

import java.util.Collections;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * While a call rings: "reject and send a message", "say I'm busy", "busy hoon bolo", "nenu busy ani cheppu".
 * Jarvis cuts the ringing call, then offers a short message to the caller (it still asks "Send it?").
 * Nothing happens when no call is ringing.
 */
final class BusyReply {
    private BusyReply() { }

    static final String DEFAULT = "I'm busy right now, I'll call you back.";

    private static final Pattern ASK = Pattern.compile("^(?:reject|cut|decline|end)\\s+(?:the\\s+call|this\\s+call|it)?\\s*(?:and|then)\\s+(?:send (?:them |him |her )?a message|text (?:them|him|her)|message (?:them|him|her))(?:\\s+saying\\s+(.{3,80}))?$"
            + "|^(?:reject|cut|decline)\\s+(?:the\\s+call\\s+)?(?:and|then)\\s+say\\s+(.{3,80})$|^(?:reject|decline)\\s+with\\s+(?:a\\s+)?message$"
            + "|^say\\s+(i'?m busy.{0,60}|i am busy.{0,60}|i'?ll call (?:you )?back.{0,40}|i will call (?:you )?back.{0,40})$"
            + "|^(?:bolo|bol do|keh do)\\s+(?:ki\\s+)?(?:main\\s+|mai\\s+)?(?:busy hoon|busy hu|baad mein call karunga|baad mein baat karta hoon|meeting mein hoon)$"
            + "|^(?:main\\s+|mai\\s+)?(?:busy hoon|busy hu|baad mein call karunga|baad mein baat karta hoon|meeting mein hoon)\\s+(?:bolo|bol do|keh do)$"
            + "|^(?:nenu\\s+)?(?:busy(?:\\s+ga)?(?:\\s+unnanu)?|taruvata call chestanu)\\s+ani\\s+(?:cheppu|message pampu)$");

    /** {"INFO", "moto14:busy", message} or null. */
    static String[] parse(String t) {
        if (t.length() > 120 || !(t.contains("busy") || t.contains("message") || t.contains("text") || t.contains("call") || t.contains("say") || t.contains("meeting"))) return null;
        Matcher m = ASK.matcher(t);
        if (!m.matches()) return null;
        String said = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3);
        return new String[]{"INFO", "moto14:busy", said == null ? DEFAULT : said.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + said.substring(1)};
    }

    static void run(WakeWordService s, String heard, String text, Runnable done) {
        String who = JarvisNotifications.ringingCaller();
        if (who == null || who.trim().isEmpty()) { s.remember(heard, "busy reply: no ringing call"); s.say("Boss, no call is ringing right now.", done); return; }
        String r = PhoneActions.callControl(s, "reject");
        s.remember(heard, "busy reply to " + who + (r == null ? "" : ": " + r));
        if (r != null) { s.say(r, done); return; }
        s.people.sendMessage(heard, VoiceCommand.message(who, text), Collections.emptyList());
    }
}
