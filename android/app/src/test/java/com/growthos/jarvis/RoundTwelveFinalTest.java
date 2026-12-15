package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.file.Files;
import java.nio.file.Paths;
import org.junit.Test;

/** Round 12: Hindi/Telugu time and date asks, and "say that slower" (slow down and say it again). See {@link Talk12}. */
public class RoundTwelveFinalTest {
    private static VoiceCommand p(String s) { return VoiceCommand.parse(s); }

    @Test public void hindiAndTeluguTimeAsks() {
        for (String s : new String[]{"abhi kitne baje hain", "kitne baj gaye", "abhi kitne baj gaye", "ippudu enni gantalu",
                "enni gantalu ayyindi", "kitne baje hain", "abhi kya time hua", "time entha", "ippudu time entha", "samayam entha"})
            assertEquals(s, VoiceCommand.Type.TIME, p(s).type);
    }

    @Test public void hindiAndTeluguDateAsks() {
        for (String s : new String[]{"ivvala e vaaram", "ivvala ye vaaram", "ee roju e vaaram", "ivala e varam", "ivvala emi vaaram",
                "ivvala thedi enti", "aaj din kya hai", "aaj kitni tarikh hai", "aaj kya date hai", "ivvala date entha", "aaj kaunsa din hai"})
            assertEquals(s, VoiceCommand.Type.DATE, p(s).type);
    }

    @Test public void sayThatSlowerSlowsDownAndRepeats() {
        for (String s : new String[]{"say that slower", "say that again slowly", "repeat that slowly", "can you say that slower",
                "phir se dheere bolo", "dobara dheere bolo", "malli nemmadiga cheppu", "nemmadiga malli cheppu"}) {
            VoiceCommand c = p(s);
            assertEquals(s, VoiceCommand.Type.INFO, c.type);
            assertEquals(s, "talk12:again:slower", c.target);
        }
        assertEquals("talk12:again:faster", p("say that faster").target);
        assertEquals("talk12:again:faster", p("phir se jaldi bolo").target);
        assertEquals("talk12:again:faster", p("malli tondaraga cheppu").target);
    }

    @Test public void plainSpeedWordsStayAsTheyWere() {
        assertEquals(VoiceCommand.Type.SPEECH_SPEED, p("speak faster").type);
        assertEquals(VoiceCommand.Type.SPEECH_SPEED, p("speak slower").type);
        assertNull(Talk12.parse("dheere bolo"));
        assertNull(Talk12.parse("jaldi bolo"));
        assertNull(Talk12.parse("tondaraga cheppu"));
        assertEquals(VoiceCommand.Type.SPEECH_SPEED, SayAgainOrSlower.command("dheere bolo", null).type);
        assertEquals("faster", SayAgainOrSlower.command("tondaraga cheppu", null).target);
    }

    @Test public void notOtherSentences() {
        assertNull(Talk12.parse("alarm kitne baje hai"));
        assertNull(Talk12.parse("ivvala e vaaram kharchu entha"));
        assertNull(Talk12.parse("say that to ravi"));
        assertNull(Talk12.parse(""));
        assertNull(Talk12.parse(null));
    }

    @Test public void rateStaysInBounds() {
        assertEquals(0.8f, Talk12.nextRate(1.0f, true), 0.001f);
        assertEquals(1.2f, Talk12.nextRate(1.0f, false), 0.001f);
        assertEquals(0.6f, Talk12.nextRate(0.6f, true), 0.001f);
        assertEquals(2.0f, Talk12.nextRate(2.0f, false), 0.001f);
        assertEquals(0.8f, Talk12.nextRate(Float.NaN, true), 0.001f);
    }

    @Test public void repliesWithTheLastAnswer() {
        assertEquals("It's 5 PM, Boss.", Talk12.reply("It's 5 PM, Boss.", true, false));
        assertEquals("Okay Boss, I'll speak slower.", Talk12.reply("", true, false));
        assertEquals("This is my fastest, Boss.", Talk12.reply(null, false, true));
    }

    @Test public void hookedInOneLineEach() throws Exception {
        String base = "src/main/java/com/growthos/jarvis/";
        if (!Files.exists(Paths.get(base))) base = "android/app/" + base;
        assertTrue(new String(Files.readAllBytes(Paths.get(base + "Everyday.java")), "UTF-8").contains("Talk12.parse(t)"));
        assertTrue(new String(Files.readAllBytes(Paths.get(base + "EverydayJobs.java")), "UTF-8").contains("Talk12.run(s, heard, c, done)"));
    }
}
