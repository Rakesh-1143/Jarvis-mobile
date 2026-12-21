package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "message rahul, priya and amit I'm late": three or more people named with commas before the words of one message.
 * The commas are what tell the names apart, and the usual clean-up drops them ("rahul priya and amit" reads as one
 * name), so the list is rewritten with "and" between the names first: "message rahul and priya and amit i'm late",
 * which {@link Recipients} then splits into one message per person (still confirmed before anything is sent).
 * Two names with a comma ("tell mom, dad is here") stay as they are: the comma may end the name. Pure Java.
 */
final class NameList {
    private NameList() { }

    private static final Pattern LEAD = Pattern.compile("^((?:(?:hey|ok|okay)\\s+)?(?:jarvis\\s*,?\\s+)?(?:(?:please|pls|can you|could you)\\s+)*"
            + "(?:message|msg|text|tell|whatsapp|whats app|ping|send (?:a |an )?(?:whatsapp |text )?(?:message|msg|text|whatsapp) to))\\s+(.+)$");
    private static final Pattern NAME = Pattern.compile("[a-z][a-z.']*");
    /** Words that start a message or a question, never a name in a list ("tell rahul, hi, how are you"). */
    private static final Pattern NOT_NAME = Pattern.compile("i|i'm|im|me|my|we|us|you|your|he|she|they|it|it's|the|a|an|to|that|this|so|but|or|and|aur|please|pls"
            + "|saying|say|hi|hello|hey|how|what|where|when|why|who|ok|okay|yes|no|sorry|thanks|thank|good|happy|are|is|am|was|do|did|can|will|call"
            + "|come|bring|send|get|go|dear|guys|all|everyone|sir|madam|bro|also|too|then|now|just|group");

    /** A time said first in the words ("in 10 minutes i'm late", "at 5 pm saying hi", "tomorrow wish him"). */
    private static final Pattern LATER = Pattern.compile("^(?:(?:in|after)\\s+(?:\\d+|an?|one|two|five|ten|half an?)\\s+(?:minutes?|mins?|hours?|hrs?)"
            + "|at\\s+\\d{1,2}(?:[:.]\\d{2})?(?:\\s*(?:am|pm|a m|p m|o'?clock))?|tomorrow|tonight|kal|today)\\b");

    /** Words that plainly start the message right after the last name of a list ("…, amit i'm late"). */
    private static final Pattern OPENER = Pattern.compile("i|i'm|im|i'll|i've|i'd|we|we're|we'll|we've|to|that|saying|ki|,");

    /**
     * The message to every person named in a comma list, or null when it is not such a message. The words are read as
     * for one person ("tell rahul, priya and amit to call me" → "please call me", as "tell rahul to call me"), and
     * kept exactly as said otherwise; the names go into the target joined by "and".
     */
    static VoiceCommand command(String text, boolean later) {
        String[] p = parts(text);
        if (p == null) return null;
        String one = p[0] + " " + p[2] + (p[3].isEmpty() ? "" : " " + p[3]);
        VoiceCommand v = later ? VoiceCommand.parse(one) : VoiceCommand.parseNow(one);
        if (v.type == VoiceCommand.Type.SEND_MESSAGE && v.target.trim().equals(p[2])) return new VoiceCommand(VoiceCommand.Type.SEND_MESSAGE, p[1], v.message);
        // "…, priya and amit i'm late after 10 minutes": a message for later is never turned into one sent now with
        // the time inside its words; the sentence is read as before (one message for later, which asks first).
        if (v.type == VoiceCommand.Type.SEND_LATER || !v.when.isEmpty()) return null;
        String words = p[3].replaceFirst("^(?:that|saying|to say|ki)\\s+", "").trim();
        if (words.matches("to\\s+[a-z].*")) words = "please " + words.substring(3);
        if (LATER.matcher(words).find()) return null; // "…, amit in 10 minutes i'm late": a time first means later, not now
        return VoiceCommand.message(p[1], words);
    }

    /** {the verb with what came before it, the names joined by "and", the first name, the words}, or null. */
    private static String[] parts(String text) {
        if (text == null || text.indexOf(',') < 0) return null;
        String t = text.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        Matcher m = LEAD.matcher(t);
        if (!m.matches()) return null;
        List<String> tokens = new ArrayList<>();
        for (String w : m.group(2).replaceAll("(?<!\\d),|,(?!\\d)", " , ").trim().split("\\s+")) tokens.add(w);
        List<String> names = new ArrayList<>();
        boolean comma = false, open = false; // open: the last name had no comma after it and no "and" before it
        int i = 0;
        while (i < tokens.size()) {
            String w = tokens.get(i);
            if (!NAME.matcher(w).matches() || NOT_NAME.matcher(w).matches()) break;
            names.add(w);
            i++;
            boolean afterComma = i < tokens.size() && tokens.get(i).equals(",");
            if (afterComma) { comma = true; i++; }
            String next = i < tokens.size() ? tokens.get(i) : "";
            if (comma && next.matches("and|aur|&")) {
                // "…, priya and amit": the last name.
                if (i + 1 >= tokens.size()) return null;
                String last = tokens.get(i + 1);
                if (!NAME.matcher(last).matches() || NOT_NAME.matcher(last).matches()) return null;
                names.add(last);
                i += 2;
                break;
            }
            if (!afterComma) { open = true; break; }
        }
        // "message mom, dad, dinner is ready": a last name with no comma after it and no "and" before it counts only
        // when the message plainly starts after it ("…, amit i'm late") or nothing follows; otherwise it is the
        // message's first word, never a recipient.
        if (open && names.size() >= 3 && i < tokens.size() && !OPENER.matcher(tokens.get(i)).matches()) { names.remove(names.size() - 1); i--; }
        if (!comma || names.size() < 3) return null;
        while (i < tokens.size() && tokens.get(i).equals(",")) i++;
        StringBuilder rest = new StringBuilder();
        for (int k = i; k < tokens.size(); k++) {
            String w = tokens.get(k);
            if (w.equals(",")) rest.append(',');
            else rest.append(rest.length() == 0 ? "" : " ").append(w);
        }
        return new String[]{m.group(1), String.join(" and ", names), names.get(0), rest.toString()};
    }

    /** "message rahul the bill is high": one name, then words that read as a sentence of their own. */
    private static final Pattern SENTENCE = Pattern.compile("^(?:message|msg|text|tell|whatsapp|whats app)\\s+([a-z]+)\\s+((?:the|my|your|our|his|her|their|this|it|it's|its|everything|nothing)\\s+"
            + "(?:\\S+\\s+){0,4}?(?:is|was|are|were|has|have|had|will|needs|said|says|starts|looks|got|isn't|wasn't)\\b.*)$");

    /**
     * A message to one person whose words start right after the name and read as a sentence ("message rahul the bill
     * is high", "tell priya the rent is 15,000"), every word kept; null otherwise. Used only when nothing else read the
     * sentence (otherwise {@code parsed} is returned), so the contacts need not say where the name ends (sending still asks first).
     */
    static VoiceCommand orSentence(String text, VoiceCommand parsed) {
        if (parsed.type != VoiceCommand.Type.UNKNOWN || text == null) return parsed;
        String t = VoicePatterns.stripRepeated(VoicePatterns.WAKE_START.matcher(HeardCleanup.tidy(text)).replaceFirst(""), VoiceCommand.POLITE_START);
        Matcher m = SENTENCE.matcher(t.trim());
        if (!m.matches() || NOT_NAME.matcher(m.group(1)).matches()) return parsed;
        return VoiceCommand.message(m.group(1), m.group(2));
    }
}
