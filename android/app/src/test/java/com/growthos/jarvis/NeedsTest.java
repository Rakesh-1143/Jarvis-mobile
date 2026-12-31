package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.junit.Test;

/** The quick look for words in front of the pattern engine may only say "no" where the engine says "no" too. */
public class NeedsTest {
    private static String needs(String regex) {
        StringBuilder b = new StringBuilder();
        for (String[] any : Needs.of(regex, 0)) b.append(b.length() == 0 ? "" : " & ").append(String.join("|", any));
        return b.toString();
    }

    @Test public void theWordsAPatternCantDoWithout() {
        assertEquals("switch on |turn on ", needs("^(?:switch|turn) on (.+)$"));
        assertEquals("torch|flash light|flashlight", needs("\\b(?:torch|flash ?light)\\b"));
        assertEquals("send", needs("^(?:please )?send\\s+(.+)$"));
        assertEquals("message & send|sent & to", needs("^(?:send|sent)\\s+(?:a\\s+)?message\\s+to\\s+(.+)$"));
        assertEquals("ghanta|ghante|ganta|gante", needs("\\bgh?ant[ae]\\b"));
        assertEquals("stop", needs("^(?:stop\\s*)+$"));
        assertEquals("every", needs("(?=.*\\bevery\\b)\\w+"));
        assertEquals("a.b & DIGIT", needs("\\Qa.b\\E\\d").replace(Needs.DIGIT, "DIGIT"));
        assertEquals("ఆపు", needs("(?:ఆపు)+"));
        assertEquals(".|!|?", needs("[.!?]+"));
        assertEquals("1 am|2 am|3 am", needs("[1-3] am"));
        assertEquals("a|send", needs("a|send"));
        assertEquals("DIGIT", needs("\\d{1,2}").replace(Needs.DIGIT, "DIGIT"));
        assertEquals("half|DIGIT", needs("(?:half|\\d+)").replace(Needs.DIGIT, "DIGIT"));
    }

    @Test public void nothingIsClaimedWhereNothingIsCertain() {
        for (String r : new String[]{"^(?:please )?(.+)$", "\\d*", "^(?:send|.*)$", "(?i)send", "(?!send)\\w+", "\\w|send", "[a-z]+", "[^a]", "(?:send)?", "(?:send )*", "^$", "", "x{0,2}", "(?i:send)", "(.)\\1", "[a&&[^b]]"})
            assertArrayEquals(r, new String[0][], Needs.of(r, 0));
        assertArrayEquals("letters in any case", new String[0][], Needs.of("send", Pattern.CASE_INSENSITIVE));
    }

    /** Android's engine takes the digits of every script for \\d, so the quick look must too. */
    @Test public void aDigitIsAnyDigit() {
        Pattern p = Pattern.compile("^\\d+ (?:baje|గంటలకు)$");
        assertTrue(p.possible("7 baje"));
        assertTrue(p.possible("७ baje"));
        assertTrue(p.possible("౭ గంటలకు"));
        assertFalse(p.possible("saat baje"));
        assertFalse(p.possible("7 minutes"));
    }

    @Test public void singleSpacesStayAsTheyAre() {
        for (String t : new String[]{"", " ", "a b", " a b ", "a  b", "a\tb", "a\nb", "a\u00a0b", "పాట  పాడు", "a \t b"})
            assertEquals(t, t.replaceAll("\\s+", " "), Pattern.replaceAll(t, "\\s+", " "));
        assertTrue(Pattern.of("\\s+").leaves("one two three", " "));
        assertFalse("other spaces: Android's engine knows them", Pattern.of("\\s+").leaves("one\u2009two", " "));
        assertFalse(Pattern.of("\\s+").leaves("one two", ""));
        assertFalse(Pattern.of("\\s*").leaves("one two", " "));
    }

    @Test public void itWorksLikeTheEngine() {
        Pattern p = Pattern.compile("(\\d+) (?:minutes?|mins)");
        Matcher m = p.matcher("in 10 minutes and 5 mins");
        assertTrue(m.find());
        assertEquals("10", m.group(1));
        assertTrue(m.find());
        assertEquals("5", m.group(1));
        assertFalse(m.find());
        assertEquals("in N and N", p.matcher("in 10 minutes and 5 mins").replaceAll("N"));
        assertEquals("in N and 5 mins", p.matcher("in 10 minutes and 5 mins").replaceFirst("N"));
        assertEquals("nothing here", p.matcher("nothing here").replaceAll("N"));
        assertEquals("nothing here", p.matcher("nothing here").replaceFirst("N"));
        assertEquals("tail", p.matcher("tail").appendTail(new StringBuffer()).toString());
        assertTrue(p.matcher("nothing").reset("3 mins").matches());
        assertFalse(p.matcher("3 mins").reset("nothing").matches());
        assertEquals("b d", Pattern.replaceAll("a c", "a", "b", "c", "d"));
        assertEquals("b a", Pattern.replaceFirst("a a", "a", "b"));
        assertTrue(Pattern.matches("(?:yes|no)", "yes"));
        assertFalse(Pattern.matches("(?:yes|no)", "yes!"));
        assertArrayEquals(new String[]{"a", "b"}, Pattern.of("\\s+").split("a  b"));
    }

    /** Every pattern of the app against the sentences of its own word lists and of this list. */
    @Test public void itNeverSaysNoWhereTheEngineSaysYes() throws Exception {
        Set<String> texts = new LinkedHashSet<>(Arrays.asList(SENTENCES));
        for (String[] row : SpokenHelp.CARD) for (String cell : row) for (String said : cell.split("[\\n\"|,.]")) if (!said.trim().isEmpty()) texts.add(said.trim());
        texts.addAll(Arrays.asList(NewFeatures.WORDS.split("[.,]\\s*")));
        List<String> all = new ArrayList<>();
        for (String t : texts) all.add(t.toLowerCase(Locale.ROOT));
        int patterns = 0, matches = 0;
        for (String line : PatternsForAndroidTest.all()) {
            String[] f = line.split("\t");
            String regex = new String(Base64.getDecoder().decode(f[2]), StandardCharsets.UTF_8);
            int flags = Integer.parseInt(f[1]);
            Pattern ours = Pattern.compile(regex, flags);
            java.util.regex.Pattern engine = java.util.regex.Pattern.compile(regex, flags);
            patterns++;
            for (String t : all) if (engine.matcher(t).find()) { matches++; assertTrue(regex + " is in: " + t, ours.possible(t)); }
        }
        assertTrue(patterns + " patterns, " + matches + " matches", patterns > 5000 && matches > 5000);
    }

    private static final String[] SENTENCES = {
            "what's the time", "turn on the torch", "volume up", "battery", "open youtube and play believer", "call amma on speaker", "set an alarm for 6:30 am tomorrow", "torch on chey", "wifi off karo",
            "message ravi saying i will be late, traffic is bad", "who is the prime minister of india", "scroll down a little", "go back", "will it rain tomorrow evening in hyderabad", "remind me at 5 to call ravi",
            "tell me a joke in telugu", "ravi ko call karo", "amma ki phone chey", "set a timer for 10 minutes", "repu udayam 7 gantalaku alarm pettu", "kal subah saadhe paanch baje jagana", "delete the reminder about milk",
            "every monday at 9 pm turn on do not disturb", "when i say good night, turn off wifi, mute and lock the phone", "move my meeting to 5 pm", "what time is it in dubai when it is 5 pm here", "convert 100 dollars to rupees",
            "what is 25 percent of 400", "add milk, eggs and bread to my shopping list", "read my last whatsapp message from priya", "reply saying thanks", "navigate to charminar", "book an uber to the airport", "take a selfie",
            "how much battery does youtube use", "clear my history", "turn off the 6 pm alarm", "sayantram aaru gantalaku amma ki call chey ani gurtu chey", "bees minute baad gaana band karo", "aidu vandalu ravi ki pampu",
            "photo ravi ko bhejo", "translate good morning to hindi", "spell necessary", "search for shoes on amazon", "take me to bluetooth settings", "పాట ప్లే చెయ్యి", "टॉर्च चालू करो", "అమ్మకి ఫోన్ చెయ్యి"};
}
