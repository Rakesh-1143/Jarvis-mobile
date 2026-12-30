package com.growthos.jarvis;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The words of live typing ({@link LiveTyping}): which ones start it, and what a sentence said meanwhile is: text, or
 * something to do with the text ("new line", "delete that", "send it", "stop typing"). Such words count only when they are
 * the whole sentence, so a message can hold them ("please delete that photo"). English, Hindi and Telugu. Plain Java,
 * unit-tested.
 */
final class TypingWords {
    private TypingWords() { }

    enum Say { TEXT, NEW_LINE, NEW_PARAGRAPH, DELETE_LAST, DELETE_WORD, CLEAR, UNDO, SEND, STOP, /** "Start typing" again. */ START, /** "Hey Jarvis ...": a command. */ JARVIS }

    /** What a sentence is. text = the words to type, also those before "... stop typing"; the whole sentence for JARVIS. */
    static final class Said {
        final Say what; final String text;
        Said(Say what, String text) { this.what = what; this.text = text; }
    }

    /** "taiping", "dikteshan": how the words come out of Hindi and Telugu letters. */
    private static final String TYPING = "(?:typing|taiping|dictation|dictating|dikteshan|dicteshan)", DO = "(?: (?:karo|kar do|kardo|karna|kariye|cheyyi|chey|cheyi|pettu))?";
    private static final String TYPE = "(?:type|taip|likho|likh|write|rayi|raayi)";
    private static final String I = "(?:main |mai |mein )?", SAYING = "(?:bolu|bolun|boloon|bolta hoon|bolti hoon|bolta hu|bolti hu|bol raha hoon|bol rahi hoon|bolunga|bolungi|kahu|kahun|kahoon|kehta hoon|kehti hoon)";
    private static final Pattern START = Pattern.compile("^(?:start|begin|turn on|switch on) (?:the |live |voice )*(?:" + TYPING + "|writing)(?: mode)?(?: here| now)?$|^open (?:the )?(?:live|voice) " + TYPING + "$"
            + "|^(?:live|voice) " + TYPING + "(?: mode)?(?: on)?$|^" + TYPING + " mode(?: on)?$|^(?:take|start) (?:a )?dictation$|^dictate(?: here)?$|^(?:i want to|let me|i'll|i will) dictate(?: here| it)?$"
            + "|^(?:start |keep )?(?:type|typing|write|writing) (?:down )?(?:exactly |only |all |live )*(?:what|whatever|everything|all|that|as|while) (?:i'm|i am|i will|i'll|i) (?:say|saying|speak|speaking|talk|talking|tell|telling|dictate|dictating)(?: you)?(?: here| now| in (?:the|this) box)?$"
            + "|^(?:live |voice )?" + TYPING + " (?:shuru|shuroo|start|chalu|chaloo|on|modalu)" + DO + "$"
            + "|^" + I + "(?:jo|jaisa|jaise)(?: bhi| kuch| kuch bhi)? " + I + SAYING + " (?:wo |woh |vo |use |wahi |vahi |waisa |vaisa )?" + TYPE + "(?: karo| karna| kar do| do| karte jao| karte raho)?$"
            + "|^main " + SAYING + "(?: tum| aap)? " + TYPE + "(?: karo| karna)?$|^(?:bolke|bol ke|bolkar|bol kar) " + TYPE + "(?: karo| karna| karna hai)?$"
            + "|^nenu (?:cheppedi|cheppe di|cheppinadi|cheppindi|cheppinattu|cheppinatlu|matladedi|matladindi|matladinattu|matladutunte|cheptunte)(?: antha| anta| motham| mottam)? " + TYPE + "(?: cheyyi| chey| cheyi)?$");

    private static final String WHOLE_STOP = "(?:stop|end|finish|close|exit|quit|turn off|switch off) (?:the |live |voice )*" + TYPING + "(?: mode)?(?: now| here)?|" + TYPING + " (?:band|bandh|off|stop|aapu|apu|aapey|aapeyi|aapandi|vaddu)" + DO
            + "|(?:i'm|i am) done (?:typing|dictating)|stop";
    private static final Pattern STOP = Pattern.compile("^(?:" + WHOLE_STOP + ")$");
    /** At the end of a longer sentence, as it was written down; "tell her to stop typing" is a message. */
    private static final Pattern THEN_STOP = Pattern.compile("^(.*?)[\\s,.;:!?\\u0964]*(?<!\\b(?:to|not|don't|dont|can't|cannot|won't|never|didn't|must|should|will|would|i|you|we|they|he|she|or)[\\s,]{1,3})\\b(?:stop|end) (?:typing|dictation|dictating)[\\s.!]*$",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern AND = Pattern.compile("(?:[\\s,.]*\\b(?:and|then|ok|okay|now|please|jarvis))+$|^(?:ok|okay|now)$", Pattern.CASE_INSENSITIVE);
    /** Said before any of these commands. */
    private static final String LEAD = "^(?:(?:ok|okay|now|and|so|please|jarvis) )+";
    private static final Pattern SEND = Pattern.compile("^send(?: it| this| that| the message| this message| message)?$|^(?:isko |ise |ye |yeh |wo |message )?(?:bhejo|bhej do|bhej dena|send karo|send kar do)$|^(?:idi |message |adi )?(?:pampu|pampinchu|pampey|pampeyi|pampandi|send cheyyi|send chey|send cheyi)$");
    private static final String THAT = "(?:that|this|it|that one|the last (?:line|sentence|part|one)|last (?:line|sentence|part)|what i (?:just )?said)";
    private static final Pattern LAST = Pattern.compile("^(?:delete|remove|erase|scratch) " + THAT + "$|^(?:wo |woh |ye |yeh |usko |isko |aakhri line |last line )?(?:hatao|hata do|mitao|mita do|delete karo|delete kar do)$"
            + "|^(?:adi |idi |chivari line |last line )?(?:teesey|teeseyi|teeseyyi|tiseyi|thisey|theesey|theeseyi|delete cheyyi|delete chey|delete cheyi)$");
    private static final Pattern WORD = Pattern.compile("^(?:delete|remove|erase) (?:the )?last word$|^(?:aakhri|akhri|last|pichla) (?:word|shabd) (?:hatao|hata do|delete karo|delete kar do|mitao)$|^(?:chivari|last) (?:padam|word) (?:teesey|teeseyi|teeseyyi|delete cheyyi|delete chey)$|^backspace$");
    private static final Pattern CLEAR = Pattern.compile("^(?:clear|delete|erase|remove) (?:everything|all|all of it|it all|the text|all the text|the whole text|the box)$|^clear(?: it| that| this)?$|^(?:sab|sab kuch|pura|poora) (?:hatao|hata do|mitao|mita do|delete karo|delete kar do|clear karo|clear kar do)$"
            + "|^(?:mottam|motham|antha|anta|anni) (?:teesey|teeseyi|teeseyyi|delete cheyyi|delete chey|clear cheyyi|clear chey)$|^clear (?:karo|kar do|cheyyi|chey)$");
    private static final Pattern UNDO = Pattern.compile("^undo(?: that| this| it)?$|^(?:bring|put) (?:it|that) back$|^(?:wapas|vapas) (?:lao|le aao|karo|kar do)$|^(?:malli|tirigi) pettu$");
    private static final Pattern LINE = Pattern.compile("^(?:(?:new|next|nayi|nai|agli|kotta|kottha|kotha|tarvatha|tarvata) (?:line|lain)|(?:go to |start )?(?:a |the )?(?:new|next) line|press enter|enter)$");
    private static final Pattern PARAGRAPH = Pattern.compile("^(?:start )?(?:a )?(?:new|next|naya|nayi|kotta|kotha) (?:paragraph|para|peragraph)$");
    private static final Pattern NAME = Pattern.compile("^(?:hey|hi|ok|okay|hello) jarvis\\b *");

    /** Lower case, Latin letters, no marks. */
    private static String plain(String heard) {
        return heard == null ? "" : TeluguScript.latin(HindiScript.latin(heard)).toLowerCase(Locale.ROOT).replace('\u2019', '\'').replaceAll("[.,!?;:\"\u2026\u0964]+", " ").replaceAll("\\s+", " ").trim();
    }

    /** "Start typing", "type what I say", "typing shuru karo", "nenu cheppedi type cheyyi". */
    static boolean starts(String heard) {
        String t = plain(heard).replaceAll("^(?:(?:please|jarvis|okay|ok|now|hey) )*(?:(?:can|could|will|would) you (?:please )?)?(?:please )?", "").replaceAll("(?: (?:please|jarvis|boss|na))+$", "");
        return t.length() < 80 && START.matcher(t).matches();
    }

    /** "Stop typing" (not "stop" alone, which is for whatever goes on). */
    static boolean stops(String heard) {
        String t = plain(heard).replaceAll("(?: (?:please|jarvis|boss|na))+$", "");
        return !t.equals("stop") && STOP.matcher(t).matches();
    }

    /** True when the whole sentence is one of these commands: it needs no long pause after it. */
    static boolean complete(String heard) { return heard.length() < 80 && read(heard).what != Say.TEXT; }

    /** What a sentence said while typing is. */
    static Said read(String heard) {
        String all = plain(heard), t = NAME.matcher(all).replaceFirst("");
        boolean named = !t.equals(all); // "Hey Jarvis, new line" is still for the text
        if (all.contains("jarvis") && (VoiceCommand.endsWithStop(all) || VoiceCommand.isTurnOff(all))) return new Said(Say.JARVIS, heard);
        t = t.replaceAll(LEAD, "").replaceAll("(?: (?:please|jarvis|now))+$", "");
        if (t.length() < 60) {
            if (STOP.matcher(t).matches()) return new Said(Say.STOP, "");
            if (SEND.matcher(t).matches()) return new Said(Say.SEND, "");
            if (CLEAR.matcher(t).matches()) return new Said(Say.CLEAR, "");
            if (WORD.matcher(t).matches()) return new Said(Say.DELETE_WORD, "");
            if (LAST.matcher(t).matches()) return new Said(Say.DELETE_LAST, "");
            if (UNDO.matcher(t).matches()) return new Said(Say.UNDO, "");
            if (PARAGRAPH.matcher(t).matches()) return new Said(Say.NEW_PARAGRAPH, "");
            if (LINE.matcher(t).matches()) return new Said(Say.NEW_LINE, "");
            if (START.matcher(t).matches()) return new Said(Say.START, "");
        }
        if (named) return new Said(Say.JARVIS, heard);
        Matcher m = THEN_STOP.matcher(heard == null ? "" : heard);
        return m.matches() ? new Said(Say.STOP, AND.matcher(m.group(1).trim()).replaceFirst("")) : new Said(Say.TEXT, heard == null ? "" : heard.trim());
    }

    // ---- The text ----

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    /** "a new line of products", "the comma key": then it is the thing itself. */
    private static final String NOT_A = "(?<!\\b(?:a|an|the|this|that|my|our|your|his|her|their|each|every|one|another|no|with)\\s)";
    private static final Pattern NEW_LINE = Pattern.compile("[\\s,.;]*\\b" + NOT_A + "(?:new|next) line\\b(?!\\s(?:of|in|for|is|was|with|up|at|on)\\b)[\\s,.;]*", FLAGS);
    private static final Pattern NEW_PARAGRAPH = Pattern.compile("[\\s,.;]*\\b" + NOT_A + "(?:new|next) paragraph\\b(?!\\s(?:of|in|for|is|was|with|on)\\b)[\\s,.;]*", FLAGS);
    private static final Pattern[] MARKS = {mark("comma"), mark("(?:full stop|fullstop)"), mark("question mark"), mark("(?:exclamation mark|exclamation point)")};
    /** The mark, and that the next sentence begins after it. */
    private static final String BEGINS = "\u0001";
    private static final String[] AS = {",", "." + BEGINS, "?" + BEGINS, "!" + BEGINS};
    private static final Pattern FIRST = Pattern.compile(BEGINS + "(\\s*)(\\p{Ll}?)");

    /** Nothing but "um". */
    private static final Pattern HUM = Pattern.compile("[\\s,.]*(?:u+m+|u+h+m*|e+r+m*|h+m+|a+h+)[\\s,.]*", FLAGS);

    private static Pattern mark(String said) { return Pattern.compile("[\\s,.?!]*\\b" + NOT_A + said + "\\b[,.?!]*", FLAGS); }

    /** A sentence as it is typed: without "um" and slips ({@link MessageTidy}), and with the marks and new lines that were said. */
    static String written(String sentence) {
        String t = MessageTidy.clean(sentence);
        if (t == null || t.isEmpty() || HUM.matcher(t).matches()) return "";
        boolean capitals = Character.isUpperCase(t.charAt(0));
        t = NEW_LINE.matcher(NEW_PARAGRAPH.matcher(t).replaceAll("\n\n" + BEGINS)).replaceAll("\n" + BEGINS);
        for (int i = 0; i < MARKS.length; i++) t = MARKS[i].matcher(t).replaceAll(AS[i]);
        StringBuffer b = new StringBuffer();
        Matcher m = FIRST.matcher(t);
        while (m.find()) m.appendReplacement(b, m.group(1) + (capitals ? m.group(2).toUpperCase(Locale.ROOT) : m.group(2)));
        return m.appendTail(b).toString().replace(BEGINS, "");
    }
}
