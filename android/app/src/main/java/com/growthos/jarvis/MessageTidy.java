package com.growthos.jarvis;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A dictated message, ready to send: hesitations ("um", "uh", "hmm"), accidental repeats ("i i will", "मैं मैं", "nenu
 * nenu", "can you can you call me") and spoken corrections ("at 5 no 6") go. English, Hindi and Telugu, in Latin letters
 * or their own script, also mixed. Offline and plain Java (unit-tested); running it twice changes nothing.
 *
 * It only removes what can't carry meaning, and leaves the words alone when in doubt:
 * - Repeats go only for words from a fixed list. "very very good", "bye bye", "dheere dheere", "chinna chinna", "yeh yeh"
 *   (these ones) and a name or a number said twice stay.
 * - A repeated phrase goes only when it starts like a sentence, has no number in it and the sentence goes on after it.
 * - A number is corrected only as a whole ("1,500 no 1,600"), never a part of a phone number or an address ("street 5 no 12").
 */
final class MessageTidy {
    private MessageTidy() { }

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    /** Word edges that also hold for Hindi and Telugu letters and their vowel signs, where \b does not. */
    private static final String START = "(?<![\\p{L}\\p{M}\\p{N}'’-])", END = "(?![\\p{L}\\p{M}\\p{N}'’-])";

    // ---------- hesitations ----------

    /** "uh huh" (yes) and "uh oh" are words, and so is "अम्मा" / "అమ్మ": only whole hesitations are listed. */
    private static final String HESITATION = "(?:u+m+|u+h+m*(?!\\s+(?:huh|oh)" + END + ")|e+r+m+|h+m+|a+h+m+|उम+|उम्म+|उम्म्म|हम्म|हम्म्म|अं|ఉమ్|ఉమ్మ్|హ్మ్|హ్మ్మ్|హమ్మ్)";
    /** With the commas or dots around it. Between two numbers it stays: "500 um 600" must not turn into "500 600". */
    private static final Pattern FILLER = Pattern.compile("(?<!\\d\\s{0,3})(?:,\\s*)?" + START + HESITATION + END + "(?:\\s*(?:,|\\.{2,}|…))?"
            + "|(?:,\\s*)?" + START + HESITATION + END + "(?:\\s*(?:,|\\.{2,}|…))?(?!\\s*\\d)", FLAGS);
    private static final Pattern LEADING_MARKS = Pattern.compile("^[\\s,.…]+(?=[\\p{L}\\p{N}])");

    // ---------- accidental repeats ----------

    private static final String STUTTERS = "i|i'm|i'll|i've|im|ill|we|we're|we'll|you|it|they|the|a|an|to|and|but|are|was|can|my|your|our|me|at|of|for|with|from|if|this|it's|its"
            // Hindi. Not "yeh yeh", "jo jo", "kya kya", "apna apna": said twice on purpose.
            + "|mujhe|mujhko|mera|meri|mere|tumhe|tumhara|tumhari|aapko|aapka|aapki|aapke|usko|unko|humko|humein|ko|ki|ke|aur|lekin|kyunki|agar"
            + "|मुझे|मुझको|मेरा|मेरी|मेरे|तुम्हें|तुम्हारा|तुम्हारी|आपको|आपका|आपकी|आपके|उसको|उनको|हमको|हमें|को|की|के|और|लेकिन|क्योंकि|अगर"
            // Telugu. Not "meeru meeru", "manam manam" (among ourselves), "evari evari".
            + "|nenu|naaku|naku|nuvvu|neeku|niku|kaani|mariyu|నేను|నాకు|నువ్వు|నీకు|కానీ|మరియు";
    private static final Pattern STUTTER = Pattern.compile(START + "(" + STUTTERS + ")(?:,?\\s+\\1" + END + ")+", FLAGS);
    /** "main main hoon" (I am who I am) and "tu tu main main" (a squabble) are said on purpose. */
    private static final Pattern STUTTER_I = Pattern.compile("(?<!tu )(?<!तू )" + START + "(main|tum|aap|मैं|तुम|आप)(?:,?\\s+\\1" + END + ")+(?!\\s+(?:hoon|hun|hu|ho|hain|हूँ|हूं|हो|हैं)" + END + ")", FLAGS);
    /** "he he" alone is a laugh; before a verb it is a stutter. */
    private static final Pattern STUTTER_HE = Pattern.compile(START + "(he|she)(?:,?\\s+\\1" + END + ")+(?=\\s+(?:is|was|will|has|had|said|told|can|does|did|wants|went|came)" + END + ")", FLAGS);
    /** "will will" only after "i", "he"...: Will is also a name. */
    private static final Pattern STUTTER_WILL = Pattern.compile("(?<=" + START + "(?:i|we|you|he|she|it|they)\\s)(will)(?:\\s+will" + END + ")+", FLAGS);
    /** Not after "log in", "move in", "come on": "log in in the morning". */
    private static final Pattern STUTTER_IN = Pattern.compile("(?<!" + START + "(?:log|logged|check|checked|come|came|move|moved|sign|signed|turn|turned|switch|carry|go|going|went|hold|hang|put|get|got|is|are|was)\\s)"
            + START + "(in|on)(?:,?\\s+\\1" + END + ")+", FLAGS);

    /** Words that make a repeated phrase worth keeping: feelings said twice, reported speech, and amounts in words. */
    private static final String KEEP = "love|miss|hate|sorry|thank|thanks|please|really|very|know|swear|promise|said|say|says|think|told|"
            + "one|two|three|four|five|six|seven|eight|nine|ten|hundred|thousand|lakh|crore|half|"
            + "ek|do|teen|char|chaar|paanch|panch|chhe|saat|aath|nau|das|sau|hazaar|hazar|okati|rendu|moodu|mudu|nalugu|aidu|aaru|aru|edu|yedu|enimidi|tommidi|padi|vanda|veyyi|"
            + "एक|दो|तीन|चार|पांच|पाँच|छह|छः|सात|आठ|नौ|दस|सौ|हज़ार|हजार|लाख|ఒకటి|రెండు|మూడు|నాలుగు|ఐదు|ఆరు|ఏడు|ఎనిమిది|తొమ్మిది|పది|వంద|వెయ్యి|లక్ష";
    private static final String WORD = "(?!(?:" + KEEP + ")" + END + ")[\\p{L}\\p{M}'’]+";
    private static final String PHRASE_START = "(?:i|i'm|i'll|i've|im|we|we're|we'll|he|she|they|it|can|could|should|will|are|do|did|is|the|if|when|in|at|on|to|for|my|"
            + "main|mujhe|mera|meri|mere|hum|aap|tum|kya|nenu|naaku|naku|meeru|nuvvu|manam|maa|मैं|मुझे|मेरा|मेरी|मेरे|हम|आप|तुम|क्या|నేను|నాకు|మీరు|నువ్వు|మనం|మా)";
    private static final Pattern PHRASE = Pattern.compile(START + "(" + PHRASE_START + "(?:\\s+" + WORD + "){1,3})(?:,?\\s+\\1" + END + ")+(?=\\s+[\\p{L}\\p{N}])", FLAGS);

    // ---------- spoken corrections ----------

    private static final String SAY_AGAIN = "(?:no no|no|sorry|no sorry|sorry no|no wait|wait no|wait|i mean|sorry i mean|no i mean|i mean to say|actually|actually no|no actually|make that|make it|or rather|rather)";
    /** A whole number with its commas, dot or minutes. Next to more digits it is part of a phone number: left alone. */
    private static final String NUM = "\\d+(?:[,.:]\\d+)*(?:\\s?(?:am|pm)\\b)?";
    private static final String NOT_AFTER_DIGITS = "(?<![\\p{L}\\p{N}])(?<!\\d[\\s,.:/+-])", NOT_BEFORE_DIGITS = "(?!\\p{L}|\\s?\\d|[,.:/-]\\d)";
    private static final Pattern FIX_NUM = Pattern.compile("(?<!" + START + "(?:street|road|gali|sector|block|lane|phase|flat|house|plot|floor|cross|main|door|ward|room|platform|bus|line)\\s)"
            + NOT_AFTER_DIGITS + NUM + ",?\\s+" + SAY_AGAIN + ",?\\s+"
            + "(?!\\d+\\s+(?:are|were|is|was|of|have)\\b)" // "i have 5 actually 2 are broken"
            + "(?<!\\bwait,?\\s{1,3}(?=\\d{1,3}\\s(?:sec|min|hour|day)))(?!\\d+\\s\\p{L}+\\s+late\\b)" // "i paid 100 wait 5 minutes", "by 5 sorry 10 minutes late"
            + "(" + NUM + ")" + NOT_BEFORE_DIGITS, FLAGS);
    private static final String DAY = "(?:monday|tuesday|wednesday|thursday|friday|saturday|sunday|today|tomorrow|tonight)";
    private static final String PART = "(?:morning|afternoon|evening|night)";
    private static final Pattern FIX_DAY = Pattern.compile("\\b" + DAY + ",?\\s+" + SAY_AGAIN + ",?\\s+(" + DAY + ")\\b", FLAGS);
    private static final Pattern FIX_PART = Pattern.compile("\\b" + PART + ",?\\s+" + SAY_AGAIN + ",?\\s+(" + PART + ")\\b", FLAGS);
    /**
     * Words to scratch come first, and a new sentence follows: "please cancel that order" and "let's start over from
     * monday" are the message itself.
     */
    private static final Pattern START_OVER = Pattern.compile("^.*\\S\\s+(?:scratch that|let me start again|(?<!(?:please|pls|to|i|we|you|he|she|they|and|or|don't|dont|didn't|not|let's|lets|just|can|could|should|would|will|must|did|i'll|we'll)\\s)(?:cancel that|start over|delete that)"
            + "(?=[,.]?\\s+(?:i|i'm|i'll|im|we|we're|we'll|he|she|they|it's|its|tell|say|come|call|meet|main|mujhe|nenu|naaku)\\b))[,.]?\\s+(\\S.*)$", FLAGS);
    private static final Pattern SPACES = Pattern.compile("\\s{2,}");

    /** {@code said} without hesitations, accidental repeats and spoken corrections; as said when nothing would be left ("hmm"). */
    static String clean(String said) {
        if (said == null || said.isEmpty()) return said;
        String t = said;
        Matcher over = START_OVER.matcher(t);
        if (over.matches()) t = over.group(1);
        String plain = FILLER.matcher(t).replaceAll(" ");
        if (!plain.equals(t)) t = LEADING_MARKS.matcher(SPACES.matcher(plain).replaceAll(" ").trim()).replaceFirst("");
        for (int i = 0; i < 4; i++) { // one repeat can hide another: "i i will i will come"
            String before = t;
            t = STUTTER.matcher(t).replaceAll("$1");
            t = STUTTER_I.matcher(t).replaceAll("$1");
            t = STUTTER_HE.matcher(t).replaceAll("$1");
            t = STUTTER_WILL.matcher(t).replaceAll("$1");
            t = STUTTER_IN.matcher(t).replaceAll("$1");
            t = PHRASE.matcher(t).replaceAll("$1");
            t = FIX_PART.matcher(FIX_DAY.matcher(FIX_NUM.matcher(t).replaceAll("$1")).replaceAll("$1")).replaceAll("$1");
            if (t.equals(before)) break;
        }
        t = SPACES.matcher(t).replaceAll(" ").trim();
        if (t.isEmpty()) return said.trim();
        // "Um, okay" becomes "Okay": the sentence keeps its capital.
        return Character.isUpperCase(said.charAt(0)) && Character.isLowerCase(t.charAt(0)) ? Character.toUpperCase(t.charAt(0)) + t.substring(1) : t;
    }
}
