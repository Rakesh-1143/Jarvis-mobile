package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.Test;

/**
 * Round 12, speed part 2: Phrasings and SpokenEveryday only try the rules whose first letter fits the sentence
 * (RuleFirstChars), and VoiceCommand / WeatherAsk / NextEvent no longer compile regexes for every sentence
 * (VoicePatterns). Every answer is the same as trying all rules in order.
 */
public class RoundTwelveSpeed2Test {

    private static final String[] PHRASES = {
            "give amma a call", "give ravi a ring", "let ravi know i reached home", "let me know", "put some music on",
            "make it louder", "make the music quieter", "set brightness to max", "the brightness to max", "brightness to max",
            "torch", "the torch light", "flashlight", "tell me the date today", "which date is today", "whatsapp to ravi i'm late",
            "send whatsapp to ravi kumar i am coming", "message ravi kumar i'm late", "text mom and dad we reached",
            "sms ravi i'll call later", "send sms to ravi on my way", "reminder for tomorrow at 9 to call amma",
            "set a reminder at 6 pm to take medicine", "abhi time batao", "time batao", "aaj ki date batao", "date bolo",
            "paas mein hospital", "nazdeek ka atm", "nearest petrol pump dikhao", "mera ghar ki taraf navigate karo",
            "ammaku phone chey", "ravi ko sms karo", "2 ghante ka timer", "3 ghante ka timer lagao", "sare alarms delete karo",
            "note karo ki milk lena hai", "phone ki battery kitni hai", "missed calls dikhao", "alarm set for 6 am",
            "show me all my alarms", "show me the nearby atm", "how's the traffic to office", "traffic to my office",
            "is there any traffic on the way to airport", "weather kaisa hai kal", "kal barish hogi kya", "barish hogi",
            "humidity", "what's the humidity today", "today is which day", "restart the phone", "take a note to buy milk",
            "what song is this", "turn on the torch", "call amma", "open youtube", "", "a", "123", "9 baje alarm",
            "ok", "hello there", "zzz", "'s", "é café", "what is the weather", "will it rain tomorrow in pune"};

    private static Object field(Class<?> c, String name) throws Exception {
        Field f = c.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(null);
    }

    /** What the rule loop gave before: try every rule in order. */
    private static String bruteRewrite(String t) throws Exception {
        String[][] rules = (String[][]) field(Phrasings.class, "RULES");
        Pattern[] patterns = (Pattern[]) field(Phrasings.class, "PATTERNS");
        for (int i = 0; i < rules.length; i++) {
            Matcher m = patterns[i].matcher(t);
            if (m.matches()) return m.replaceFirst(rules[i][1]).trim();
        }
        return SaidInIndia.reminder(t);
    }

    private static int bruteEverydayRule(String t) throws Exception {
        Pattern[] patterns = (Pattern[]) field(SpokenEveryday.class, "PATTERNS");
        for (int i = 0; i < patterns.length; i++) if (patterns[i].matcher(t).matches()) return i;
        return -1;
    }

    private static String src(String file) throws Exception {
        Path p = Paths.get("android/app/src/main/java/com/growthos/jarvis/" + file);
        if (!Files.exists(p)) p = Paths.get("src/main/java/com/growthos/jarvis/" + file);
        return new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
    }

    @Test
    public void firstCharsOfSimpleRules() {
        assertEquals("g", RuleFirstChars.of("^give\\s+(.+?)\\s+a\\s+call$"));
        assertEquals("0123456789", RuleFirstChars.of("^(\\d+)\\s+ghante$"));
        // an optional start: the group's letters and what follows it
        String f = RuleFirstChars.of("^(?:send\\s+(?:an?\\s+)?)?(?:message|msg|text)\\s+(.+)$");
        assertEquals("mst", f.chars().distinct().sorted().collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append).toString());
        // alternatives at the top
        String g = RuleFirstChars.of("^today\\s+is\\s+which\\s+day$|^kal\\s+x$");
        assertTrue(g.contains("t") && g.contains("k") && g.length() == 2);
        // a look-ahead takes no letters
        assertEquals("ab", RuleFirstChars.of("^(?!me\\b)(?:a|b)x$"));
    }

    @Test
    public void unknownStartsAreAlwaysTried() {
        assertNull(RuleFirstChars.of("^(\\S+a)ku\\s+phone$"));
        assertNull(RuleFirstChars.of("^[a-z]+$"));
        assertNull(RuleFirstChars.of("^(?:the\\s+)?$"));
        assertNull(RuleFirstChars.of("^(?:mera\\s+)?(.+?)\\s+tak$"));
        assertNull(RuleFirstChars.of("^s?ms$"));
        assertNull(RuleFirstChars.of("^(?i)call$"));
        assertNull(RuleFirstChars.of("call$")); // not anchored
        assertNull(RuleFirstChars.of("^(?:a|)b$")); // an empty choice
        assertNull(RuleFirstChars.of("^(?:a|b){0,2}c?$"));
    }

    @Test
    public void indexKeepsRuleOrderAndUnknownRulesEverywhere() {
        int[][] idx = RuleFirstChars.index(new String[]{"g", null, "gt", "0123456789"});
        assertEquals("[0, 1, 2]", java.util.Arrays.toString(RuleFirstChars.rulesFor(idx, "give amma a call")));
        assertEquals("[1, 2]", java.util.Arrays.toString(RuleFirstChars.rulesFor(idx, "torch")));
        assertEquals("[1, 3]", java.util.Arrays.toString(RuleFirstChars.rulesFor(idx, "2 ghante")));
        assertEquals("[1]", java.util.Arrays.toString(RuleFirstChars.rulesFor(idx, "")));
        assertEquals("[1]", java.util.Arrays.toString(RuleFirstChars.rulesFor(idx, "é")));
    }

    @Test
    public void phrasingsGivesTheSameAnswersAsTryingEveryRule() throws Exception {
        for (String p : PHRASES) assertEquals(p, bruteRewrite(p), Phrasings.rewrite(p));
    }

    @Test
    public void everyRuleWithAKnownStartReallyStartsThatWay() throws Exception {
        String[][] rules = (String[][]) field(Phrasings.class, "RULES");
        Pattern[] patterns = (Pattern[]) field(Phrasings.class, "PATTERNS");
        int known = 0;
        for (int i = 0; i < rules.length; i++) {
            String f = RuleFirstChars.of(rules[i][0]);
            if (f == null) continue;
            known++;
            for (String p : PHRASES) {
                if (patterns[i].matcher(p).matches()) assertTrue(rules[i][0] + " / " + p, f.indexOf(p.charAt(0)) >= 0);
            }
        }
        assertTrue("most rules get a first-letter check", known * 2 > rules.length);
    }

    @Test
    public void spokenEverydaySkipsOnlyRulesThatCannotMatch() throws Exception {
        String[][] rules = (String[][]) field(SpokenEveryday.class, "RULES");
        Pattern[] patterns = (Pattern[]) field(SpokenEveryday.class, "PATTERNS");
        String[] more = {"silent", "lock", "lock the phone", "phone silent karo", "vibrate mode", "volume full", "screenshot lo",
                "wifi on karo", "bluetooth band karo", "kitne baje hai", "go home", "ring mode", "torch jalao", "mute"};
        int known = 0;
        for (int i = 0; i < rules.length; i++) {
            String f = RuleFirstChars.of(rules[i][0]);
            if (f == null) continue;
            known++;
            for (String[] list : new String[][]{PHRASES, more}) {
                for (String p : list) {
                    if (patterns[i].matcher(p).matches()) assertTrue(rules[i][0] + " / " + p, f.indexOf(p.charAt(0)) >= 0);
                }
            }
        }
        assertTrue(known > 0);
        assertEquals(VoiceCommand.Type.INFO, SpokenEveryday.parse("what song is this").type);
        assertNull(SpokenEveryday.parse(""));
    }

    @Test
    public void plainMatchesTheOldReplaceAllChain() {
        String[] s = {"Hey Jarvis, Turn ON the torch!!", "  stop   jarvis. ", "6.30 pm?", "a,b,,c", "", "  ", "Ok, thanks!"};
        for (String x : s) {
            assertEquals(x, x.toLowerCase(Locale.ROOT).replaceAll("[.!?,]+", " ").replaceAll("\\s+", " ").trim(), VoicePatterns.plain(x));
            assertEquals(x, x.toLowerCase(Locale.ROOT).replaceAll("[.!?]+", " ").replaceAll("\\s+", " ").trim(), VoicePatterns.plainWithCommas(x));
            assertEquals(x, x.replaceAll("\\s+", " "), VoicePatterns.oneSpace(x));
        }
        assertEquals("turn on the torch", VoicePatterns.WAKE_START.matcher("hey jarvis turn on the torch").replaceFirst(""));
        assertEquals("torch on", VoicePatterns.WAKE_START_COMMA.matcher("jarvis, torch on").replaceFirst(""));
        assertEquals("louder", VoicePatterns.EMPTY_ENDING.matcher("louder please now").replaceFirst(""));
    }

    @Test
    public void politeStartsStillComeOff() {
        Pattern polite = Pattern.compile("^(?:please|can you|just)\\s+");
        assertEquals("call amma", VoicePatterns.stripRepeated("please can you just call amma", polite));
        assertEquals("call amma", VoicePatterns.stripRepeated("call amma", polite));
        assertEquals(VoiceCommand.parse("please call amma").type, VoiceCommand.parse("call amma").type);
        assertEquals(VoiceCommand.parse("can you please just turn on the torch").type, VoiceCommand.parse("turn on the torch").type);
        assertEquals(VoiceCommand.Type.END_SESSION, VoiceCommand.parse("Stop, Jarvis!").type);
        assertTrue(VoiceCommand.isTurnOff("Hey Jarvis, turn off listening."));
        assertTrue(VoiceCommand.endsWithStop("ok so that was it. stop jarvis"));
        assertFalse(VoiceCommand.isEndSession("stop the music"));
    }

    @Test
    public void noRegexIsCompiledPerSentenceInTheseSpots() throws Exception {
        String vc = src("VoiceCommand.java");
        assertEquals(922, vc.split("\n", -1).length - (vc.endsWith("\n") ? 1 : 0));
        assertFalse(vc.contains("replaceAll(\"[.!?,]+\""));
        assertFalse(vc.contains("replaceFirst(\"^\" + POLITE"));
        assertFalse(vc.contains("replaceFirst(\"^(?:hey\\\\s+)?(?:jarvis|kalki)"));
        String w = src("WeatherAsk.java");
        assertFalse(w.contains(".replaceAll(\"\\\\s+\"") || w.contains(".replaceAll(\"[?!.,]+\""));
        assertFalse(w.contains(".matches(\""));
        String n = src("NextEvent.java");
        assertTrue(n.contains("WITH_PERSON.matcher(t)"));
        assertTrue(src("Phrasings.java").contains("RuleFirstChars.rulesFor(BY_FIRST, t)"));
        assertTrue(src("SpokenEveryday.java").contains("RuleFirstChars.rulesFor(BY_FIRST, t)"));
    }

    @Test
    public void weatherAsksStillWork() {
        assertNull(WeatherAsk.parse("turn on the torch"));
        assertNull(WeatherAsk.parse(null));
        VoiceCommand w = WeatherAsk.parse("Will it rain in Pune today?");
        VoiceCommand w2 = WeatherAsk.parse("will it rain in pune today");
        assertEquals(w == null, w2 == null);
        if (w != null) assertEquals(w2.target + "|" + w2.message, w.target + "|" + w.message);
    }

    @Test
    public void heardCleanupClockWordsAreUnchanged() throws Exception {
        assertEquals("set an alarm for 12:30 am", HeardCleanup.tidy("Set an alarm for 12:30 tonight."));
        assertEquals("wake me up at 6 tomorrow", HeardCleanup.tidy("wake me at 6 tomorrow!"));
        assertEquals("set an alarm for 7", HeardCleanup.tidy("set my alarm on 7"));
        assertEquals("alarm for 5 30", HeardCleanup.tidy("alarm on 5 30"));
        assertEquals("remind me at 9 pm to call mom", HeardCleanup.tidy("remind me tonight at 9 to call mom"));
        assertEquals("set alarm tomorrow at 6:30 am", HeardCleanup.tidy("set alarm tomorrow morning at 6:30"));
        assertEquals("alarm tomorrow at 10 pm", HeardCleanup.tidy("alarm tomorrow night at 10"));
        assertEquals("alarm at 12 am", HeardCleanup.tidy("alarm at midnight"));
        assertEquals("alarm at 12 pm", HeardCleanup.tidy("alarm at noon"));
        assertEquals("call ravi okay", HeardCleanup.tidy("um, call... ravi, okay?"));
        assertEquals("set alarm at 12 am", HeardCleanup.tidy("set alarm at 12 at night"));
        assertEquals("set an alarm for 7 am", HeardCleanup.tidy("set me an alarm for 7 am"));
        assertFalse(src("HeardCleanup.java").contains("t.replaceAll(\""));
    }

    @Test
    public void spokenNumberIdiomsAreUnchanged() {
        assertEquals("90 minutes", Spoken.numbers("an hour and a half"));
        assertEquals("30 minutes", Spoken.numbers("half an hour"));
        assertEquals("90 minutes later", Spoken.numbers("one and a half hours later"));
        assertEquals("15 minutes", Spoken.numbers("a quarter of an hour"));
        assertEquals("2 minutes", Spoken.numbers("a couple of minutes"));
        assertEquals("in 1 hour", Spoken.numbers("in an hour"));
        assertEquals("wait 1 minute", Spoken.numbers("wait a minute"));
        assertEquals("25 minutes", Spoken.numbers("twenty five minutes"));
        assertEquals("90 seconds", Spoken.numbers("a minute and a half"));
        assertEquals("30", Spoken.numbers("thirty"));
        assertEquals("66", Spoken.numbers("sixty six"));
        assertEquals("120", Spoken.numbers("a hundred and twenty"));
        assertEquals("150 minutes", Spoken.numbers("two and a half hours"));
        assertEquals("no numbers here", Spoken.numbers("no numbers here"));
    }

    @Test
    public void stopwatchStillHeardAndOtherWordsSkipIt() {
        assertEquals("fun:sw:start", FunVoice.parse("start the stopwatch")[1]);
        assertEquals("fun:sw:stop", FunVoice.parse("stop watch band karo")[1]);
        assertEquals("fun:sw:check", FunVoice.parse("how long has the stopwatch been running")[1]);
        assertEquals("fun:sw:reset", FunVoice.parse("reset my stop watch")[1]);
        String[] r = FunVoice.parse("start the timer");
        assertTrue(r == null || !r[1].startsWith("fun:sw:"));
    }

    @Test
    public void teluguRulesSkipOnlyRulesThatCannotMatch() throws Exception {
        Object[][] rules = (Object[][]) field(Spoken.class, "RULES");
        Pattern[] patterns = (Pattern[]) field(Spoken.class, "RULE_PATTERNS");
        String[] said = {"amma ki call cheyyi", "venakki vellu", "back vellu", "youtube lo songs vetuku", "spotify lo arijit songs pettu",
                "shopping list lo milk add cheyyi", "naa shopping list chadhuvu", "home ki vellu", "vinadam aapu", "torch on cheyyi",
                "volume penchu", "5 nimishalu timer pettu", "ravi ki hi ani message pampu", "hyderabad ki dari chupinchu", "navigate cheyyi office ki"};
        for (int i = 0; i < rules.length; i++) {
            String f = RuleFirstChars.of((String) rules[i][0]);
            if (f == null) continue;
            for (String[] list : new String[][]{PHRASES, said}) {
                for (String p : list) {
                    if (patterns[i].matcher(p).matches()) assertTrue(rules[i][0] + " / " + p, f.indexOf(p.charAt(0)) >= 0);
                }
            }
        }
        assertEquals("go back", Spoken.telugu("venakki vellu"));
    }
}
