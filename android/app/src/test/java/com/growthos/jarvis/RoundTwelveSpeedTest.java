package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.regex.Pattern;
import org.junit.Test;

/**
 * Round 12, speed of the voice loop: the number, Telugu, Hindi-time and maths rewrites that run on every utterance use
 * patterns compiled once (not per call), numbers() remembers its last answers, and a clear closed command ("turn on the
 * torch") ends the listen after a short pause instead of the full end silence. Behaviour of the rewrites is unchanged.
 */
public class RoundTwelveSpeedTest {

    private static String src(String file) throws Exception {
        Path p = Paths.get("android/app/src/main/java/com/growthos/jarvis/" + file);
        if (!Files.exists(p)) p = Paths.get("src/main/java/com/growthos/jarvis/" + file);
        return new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
    }

    /** The source of one method, from its signature to the next blank-line-separated member. */
    private static String body(String source, String signature) {
        int a = source.indexOf(signature);
        assertTrue("missing " + signature, a >= 0);
        int b = source.indexOf("\n    }\n", a);
        return source.substring(a, b);
    }

    private static final Pattern STRING_REGEX_CALL = Pattern.compile("[\\w\\]]\\.(?:replaceAll|replaceFirst|matches|split)\\(\"");

    private static void assertCompiledOnce(Class<?> c, String... fields) throws Exception {
        for (String name : fields) {
            Field f = c.getDeclaredField(name);
            int mod = f.getModifiers();
            assertTrue(name + " is static final", Modifier.isStatic(mod) && Modifier.isFinal(mod));
            f.setAccessible(true);
            Object v = f.get(null);
            assertTrue(name + " is a compiled pattern", v instanceof Pattern || v instanceof Pattern[]);
        }
    }

    @Test public void hotRewritesUseStaticPatterns() throws Exception {
        assertCompiledOnce(Spoken.class, "NUMBER_WORD", "HOUR_AND_HALF", "COUPLE", "A_BIG", "TIMES_HUNDRED", "TIMES_THOUSAND",
                "TIMES_LAKH", "O_CLOCK", "OH_DIGIT", "SPACES", "TELUGU_NUMBER_WORDS", "TELUGU_ORDINAL_WORDS", "WHATSAPP_LO");
        assertCompiledOnce(ScheduledMessages.class, "NUM_BEFORE_TIME", "AFTER_AN_HOUR", "HALF_GANTA", "SPACES");
        assertCompiledOnce(Hinglish.class, "NUMBER_BEFORE_UNIT", "HALF_HOUR", "SAADE", "SAVA", "PAUNE", "MORNING", "NOON",
                "EVENING", "NIGHT", "ENGLISH_PART", "TOMORROW", "TODAY", "SPACES");
        assertCompiledOnce(Calc.class, "SPACES", "SPACED_POINT", "ONLY_MATHS", "HAS_DIGIT", "HAS_OPERATOR");
    }

    @Test public void noRegexIsCompiledPerCallInHotMethods() throws Exception {
        String[][] hot = {
                {"Spoken.java", "private static String numbersUncached(String t)"},
                {"Spoken.java", "static String telugu(String t)"},
                {"Spoken.java", "private static String multiply(String s, Pattern p, int factor)"},
                {"ScheduledMessages.java", "static String digits(String t)"},
                {"Hinglish.java", "static String times(String text)"},
                {"Hinglish.java", "private static String dayPart(String t, Pattern[] beforeAndAfter, String half)"},
                {"Calc.java", "static String toExpression(String spoken)"}};
        for (String[] h : hot) {
            String b = body(src(h[0]), h[1]);
            assertFalse(h[0] + " " + h[1] + " compiles a pattern", b.contains("Pattern.compile("));
            // String.replaceAll("regex", …) and friends compile their regex on every call (a Matcher's do not).
            assertFalse(h[0] + " " + h[1] + " uses a String regex method", STRING_REGEX_CALL.matcher(b).find());
        }
    }

    @Test public void numbersReadTheSame() {
        assertEquals("set a timer for 25 minutes", Spoken.numbers("set a timer for twenty five minutes"));
        assertEquals("wake me at 6:30", Spoken.numbers("wake me at half past six"));
        assertEquals("2500", Spoken.numbers("two thousand five hundred"));
        assertEquals("remind me in 90 minutes", Spoken.numbers("remind me in an hour and a half"));
        assertEquals("6:45", Spoken.numbers("quarter to seven"));
        assertEquals("90 minutes", Spoken.numbers("one hour thirty minutes"));
        assertEquals("17 is 17", Spoken.numbers("seventeen is seventeen"));
        assertEquals("", Spoken.numbers(null));
        // Asked again (as one utterance does many times), the same answer.
        for (int i = 0; i < 3; i++) assertEquals("call 10 people", Spoken.numbers("call ten people"));
    }

    @Test public void numbersCacheStaysSmall() throws Exception {
        for (int i = 0; i < 500; i++) Spoken.numbers("set a timer for " + i + " minutes");
        Field f = Spoken.class.getDeclaredField("NUMBERS_CACHE");
        f.setAccessible(true);
        assertTrue(((java.util.Map<?, ?>) f.get(null)).size() <= 32);
    }

    @Test public void teluguHindiAndMathsReadTheSame() {
        assertEquals("10 nimishala tarvata amma ki hi pampu", ScheduledMessages.digits("padi nimishala tarvata amma ki hi pampu"));
        assertEquals("oka sari ravi ki pampu", ScheduledMessages.digits("oka sari ravi ki pampu"));
        assertEquals("after 1 hour send hi", ScheduledMessages.digits("after an hour send hi"));
        assertEquals("tomorrow 7 am alarm laga do", Hinglish.times("kal subah 7 baje alarm laga do"));
        assertEquals("in 5 minutes yaad dilana", Hinglish.times("paanch minute baad yaad dilana"));
        assertEquals("6:30 pm", Hinglish.times("saade 6 shaam"));
        assertEquals("9 pm", Hinglish.times("raat 9 baje"));
        assertEquals("10 nimishalu", Spoken.telugu("padi nimishalu"));
        assertEquals("first photo", Spoken.telugu("modati photo"));
        assertEquals("5+3*2", Calc.toExpression("5 Plus 3 times 2"));
        assertEquals("3.5*2", Calc.toExpression("3 point 5 into 2"));
        assertNull(Calc.toExpression("12"));
    }

    @Test public void clearClosedCommandsEndEarly() {
        assertTrue(ClearCommand.complete("Turn on the torch."));
        assertTrue(ClearCommand.complete("torch off"));
        assertTrue(ClearCommand.complete("go home"));
        assertTrue(ClearCommand.complete("next song"));
        assertTrue(ClearCommand.complete("lock the phone"));
        assertTrue(ClearCommand.complete("take a screenshot"));
        // Can go on: keep the normal wait.
        assertFalse(ClearCommand.complete("turn on the torch for"));
        assertFalse(ClearCommand.complete("volume up"));
        assertFalse(ClearCommand.complete("play music"));
        assertFalse(ClearCommand.complete("what time is it"));
        assertFalse(ClearCommand.complete("call"));
        assertFalse(ClearCommand.complete(null));
        assertFalse(ClearCommand.complete(""));
        assertFalse("words still changing", ClearCommand.endEarly("go home", ClearCommand.STABLE_CHUNKS - 1));
        assertTrue(ClearCommand.endEarly("go home", ClearCommand.STABLE_CHUNKS));
        // Shorter than the normal end silences, so it is actually faster.
        assertTrue(ClearCommand.PARTIAL_STABLE_MS < PhoneRecognizer.END_SILENCE_MS);
        assertTrue(ClearCommand.STABLE_CHUNKS * 80 < 800);
    }

    @Test public void clearCommandWiredIntoBothListenPaths() throws Exception {
        String phone = src("PhoneRecognizer.java"), ears = src("FastEars.java");
        assertTrue(phone.contains("shortAnswer ? ShortAnswer.complete(words) : ClearCommand.complete(words)"));
        assertTrue(phone.contains("ClearCommand.PARTIAL_STABLE_MS"));
        assertTrue(ears.contains("commandListen && !shortAnswer && ClearCommand.endEarly(text, stableChunks)"));
        // Interrupt listening (feed without the flag) keeps the normal end.
        assertTrue(ears.contains("boolean feed(short[] pcm) { return feed(pcm, false, false); }"));
    }
}
