package com.growthos.jarvis;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Seventh look at a sentence, for wordings found with {@code VoiceAccuracy8ProbeTest}:
 * <ul>
 * <li>A message whose own words hold a command word stays a message, with every word: "message priya search for the
 * hotel", "text priya delete that message", "tell rahul after that we will go home", "message rohit can you call me back".</li>
 * <li>Groups and family words: "message the family group good night", "message my wife i am on the way", "tell my
 * brother to call me" (the contact look-up already knows "my wife", "my brother").</li>
 * <li>A search named in a bank, UPI, wallet or password app ("search recharge on paytm") searches the web with every
 * word; the payment app is never opened by a search.</li>
 * <li>Questions for the AI never become commands: "how to search on google", "how do i search for a contact",
 * "call option kya hota hai".</li>
 * </ul>
 * Messages, calls and payments are never made here: a message still asks before it is sent. Pure Java.
 */
final class Reword7 {
    private Reword7() { }

    /** Set while a reworded sentence is read, so a rewording is never reworded again. */
    private static final ThreadLocal<Boolean> BUSY = ThreadLocal.withInitial(() -> false);

    private static final String VERB = "(?:message|msg|text|whatsapp|tell|ping)";
    /** Family and other words a contact is saved under or remembered by; "friend" is left out ("my friend rahul hi"). */
    private static final String REL = "(?:wife|wifey|husband|hubby|brother|bro|sister|sis|mom|mother|mum|mummy|mommy|mamma|dad|father|daddy|papa|son|daughter"
            + "|boss|manager|bestie|uncle|aunt|aunty|auntie|grandma|grandpa|grandmother|grandfather|granny|cousin|bhai|didi|bhaiya|nani|dadi|nana|dada"
            + "|girlfriend|boyfriend|teacher|landlord|doctor|(?:elder|younger|big|little)\\s+(?:brother|sister)|(?:brother|sister)\\s+in\\s+law)";
    private static final String BODY = "(?:\\s+(?:that|saying))?(?:\\s+(.+))?$";
    /** "message the family group good night", "tell the office group i am running late". */
    private static final Pattern GROUP = Pattern.compile("^" + VERB + "\\s+(?:to\\s+)?(?:the\\s+|my\\s+|our\\s+)?((?:[a-z0-9']+\\s+){1,3}?group)" + BODY);
    /** "message my wife i am on the way", "tell my brother to call me", "message my brother". */
    private static final Pattern FAMILY = Pattern.compile("^" + VERB + "\\s+(?:to\\s+)?(my\\s+" + REL + ")" + BODY);
    /** "message priya search for the hotel": the verb, one name, then the message. */
    private static final Pattern NAME_FIRST = Pattern.compile("^(?:message|msg|text|whatsapp)\\s+([a-z]+)\\s+(.+)$");
    /** "text rahul send me 500 rupees", "text papa paid 1,500": a message whose words are about money, never a payment. */
    private static final Pattern MONEY_BODY = Pattern.compile("^(?:message|msg|text|whatsapp|tell)\\s+([a-z]+)\\s+((?:pay|paid|send|sent|transfer|transferred|give|gave)\\b.+)$");
    /** Words a message starts with but a name never holds: "priya delete", "rahul after", "rohit can you". */
    private static final Pattern SPLIT_WORD = Pattern.compile("(?:delete|open|send|pay|paid|call|search|play|book|after|before|can|could|will|would|please|don't|dont|do|did"
            + "|turn|switch|bring|buy|get|come|go|check|close|cancel|remove|clear|share|forward|transfer|tell|ask|i|i'm|im|we|you|the|my|your|is|are|am|was)");
    /** "message ravi after 10 minutes saying hi": a time to send it, read by {@link ScheduledMessages}, never the message. */
    private static final Pattern LATER = Pattern.compile("(?:after|before|in|at)\\s+(?:\\d|an?\\s|half|one|two|three|four|five|six|seven|eight|nine|ten|fifteen|twenty|thirty|forty|fifty)");
    /** Not a person after "message": the words of other commands. */
    private static final Pattern NOT_A_NAME = Pattern.compile("(?:me|us|him|her|them|it|this|that|the|a|an|my|your|to|and|for|on|in|all|everyone|everybody|someone|somebody|back|again|last|latest)");
    /** A question: what, why, how to, how do I... ("can you tell me how" too). */
    private static final Pattern QUESTION = Pattern.compile("^(?:what|what's|whats|why|how|which|explain|is\\s+it|should\\s+i|does|do\\s+you\\s+know|tell\\s+me\\s+(?:how|what|why))\\b");
    /** "How to get a job in google", "how to earn money on youtube", "what is new in whatsapp": a question about it, not words to search for there. */
    private static final Pattern ABOUT_APP = Pattern.compile("^(?:who|why|when|is|are|does|how (?:many|do|does|old|long)|how to (?:get|earn|make money|become|join|apply|work|grow|gain|increase|go|start)|what (?:is|are) (?:new|the (?:salary|package|use|difference|age limit|minimum age)))\\b");
    /** A Hindi question at the end: "call option kya hota hai", "upi kaise kaam karta hai", "ye kyun hota hai". */
    private static final Pattern HINDI_QUESTION = Pattern.compile("\\b(?:kya|kaise|kaisa|kyu|kyun|kyon)\\s+(?:hota|hoti|hote|hai|hain|he|karta|karti|karte|kaam\\s+karta|kaam\\s+karti)(?:\\s+(?:hai|hain|he))?$|\\bkya\\s+(?:hai|he|hota\\s+hai)$");
    /** "instagram pe rahul ko search karo": "ko" says who is searched for, it is no part of the name. */
    private static final Pattern KO_SEARCH = Pattern.compile("\\sko\\s+(?:search|dhundo|dhoondo|dhundho|khojo|find|dhund\\s+do|search\\s+karo|search\\s+kar\\s+do)");

    /** What {@link VoiceCommand#parse} made of {@code text} ({@code c}), made better when a wording above was read wrongly. */
    static VoiceCommand fix(String text, VoiceCommand c) {
        if (c == null || text == null || BUSY.get()) return c;
        String t = VoicePatterns.stripRepeated(VoicePatterns.WAKE_START.matcher(HeardCleanup.tidy(text)).replaceFirst(""), VoiceCommand.POLITE_START);
        if (t.isEmpty()) return c;
        BUSY.set(true);
        try {
            VoiceCommand v = better(t, c);
            return v == null ? c : v;
        } finally {
            BUSY.set(false);
        }
    }

    private static VoiceCommand better(String t, VoiceCommand c) {
        VoiceCommand.Type type = c.type;
        // A question for the AI: never a call, a message, a payment or an app opened.
        // A question said in Hindi may be a message's own words ("rahul ko bolo khana kya hai"), so a message stays one.
        boolean question = QUESTION.matcher(t).find() || type != VoiceCommand.Type.SEND_MESSAGE && HINDI_QUESTION.matcher(t).find();
        if (question && asksNotDoes(type, c)) return new VoiceCommand(VoiceCommand.Type.UNKNOWN, t);
        if (type == VoiceCommand.Type.SEARCH) {
            if (!c.target.isEmpty() && ABOUT_APP.matcher(t).find()) return new VoiceCommand(VoiceCommand.Type.UNKNOWN, t);
            if (SearchPlace.moneyApp(c.target)) return VoiceCommand.search("", c.message + " " + prep(t, c.target) + " " + c.target.trim());
            if (c.message.endsWith(" ko") && KO_SEARCH.matcher(t).find()) return VoiceCommand.search(c.target, c.message.substring(0, c.message.length() - 3).trim());
        }
        Matcher m;
        if (type == VoiceCommand.Type.UNKNOWN || type == VoiceCommand.Type.SEND_MESSAGE && c.target.contains(" ")) {
            if ((m = GROUP.matcher(t)).matches() && !m.group(1).matches(".*\\b(?:my|to|and)\\b.*")) return message(m.group(1), m.group(2));
            if ((m = FAMILY.matcher(t)).matches()) return message(m.group(1), m.group(2));
        }
        // "message priya search for the hotel": the message's own words held a search, read as a search in the app "message priya".
        if (type == VoiceCommand.Type.SEARCH && c.target.matches("(?:message|msg|text|whatsapp)\\s+\\S+") && (m = NAME_FIRST.matcher(t)).matches()
                && !NOT_A_NAME.matcher(m.group(1)).matches() && !SPLIT_WORD.matcher(m.group(1)).matches() && !AppMatcher.isKnownApp(m.group(1))
                && !m.group(2).matches("(?:on|in|via|using|from)\\s.*")) return message(m.group(1), m.group(2));
        // "text rahul send me 500 rupees" went to the AI, which could take it for a payment: a message with every word.
        if (type == VoiceCommand.Type.UNKNOWN && (m = MONEY_BODY.matcher(t)).matches() && !NOT_A_NAME.matcher(m.group(1)).matches()
                && !SPLIT_WORD.matcher(m.group(1)).matches() && !AppMatcher.isKnownApp(m.group(1)) && !SearchPlace.moneyApp(m.group(1))
                && !m.group(1).matches("google|g|phone|amazon|samsung|whatsapp|jio|airtel")) return message(m.group(1), m.group(2)); // "message google pay 500": a wallet, no person
        // "text priya delete that message" read as the person "priya delete": one name, then every word as said.
        if (type == VoiceCommand.Type.SEND_MESSAGE) {
            String[] w = c.target.trim().split("\\s+");
            if (w.length >= 2 && !w[0].matches("(?:my|the|our)") && SPLIT_WORD.matcher(w[1]).matches()) {
                int at = (" " + t + " ").indexOf(" " + w[0] + " " + w[1] + " ");
                if (at >= 0) {
                    String words = t.substring(Math.min(t.length(), at + w[0].length() + 1)).trim().replaceFirst("\\s+(?:on|in|via|through|using)\\s+whatsapp$", "");
                    if (!words.isEmpty() && !LATER.matcher(words).lookingAt()) return VoiceCommand.message(w[0], words); // "after 10 minutes": sent later, elsewhere
                }
            }
        }
        return null;
    }

    /** Commands that do something rather than tell something: a question that reads as one goes to the AI instead. */
    private static boolean asksNotDoes(VoiceCommand.Type type, VoiceCommand c) {
        switch (type) {
            case CALL: case SEND_MESSAGE: case MONEY: case SMS: case EMAIL: // an app opened to answer ("what is the traffic like": Maps) is fine
                return true;
            case SEARCH: // "how to search on google" read as a search in the app "how to"
                return QUESTION.matcher(c.target.trim()).find();
            default:
                return false;
        }
    }

    /** The word said before the app ("on", "in"), so the web search keeps it: "recharge on paytm". */
    private static String prep(String t, String app) {
        Matcher m = Pattern.compile("\\b(on|in|inside|using|at|from|pe|par|mein|me)\\s+(?:the\\s+)?" + Pattern.quote(app.trim().toLowerCase(Locale.ROOT)) + "\\b").matcher(t);
        return m.find() ? m.group(1) : "on";
    }

    /** A message to that person or group; "to call me" is said "please call me", as elsewhere. */
    private static VoiceCommand message(String who, String words) {
        String w = words == null ? "" : words.trim().replaceFirst("\\s+(?:on|in|via|through|using)\\s+whatsapp$", "")
                .replaceFirst("^(?:on|in|via|through|using)\\s+whatsapp\\s+(?:(?:that|saying|to\\s+say)\\s+)?(?=\\S)", ""); // "message my wife on whatsapp i am on the way"
        if (w.startsWith("to ")) w = "please " + w.substring(3);
        return VoiceCommand.message(who.trim(), w);
    }
}
