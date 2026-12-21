package com.growthos.jarvis;

import static org.junit.Assert.*;

import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/**
 * Second sweep (about 530 new sentences): Indian English mishearings, screen commands said naturally, steps joined with
 * "after that" / "phir" / "tarvata", long sentences with filler, and the screen agent's own words ({@link Reword2},
 * {@link Understand}, {@link VoiceCommand#stepTexts}, {@link MultiTask#parts}).
 */
public class Reword2Test {
    private static String p(String s) { VoiceCommand c = VoiceCommand.parse(s); return c.type + "|" + c.target + "|" + (c.message == null ? "" : c.message); }

    private static List<String> steps(String s) { return VoiceCommand.stepTexts(s); }

    @Test public void misheardDeviceWords() {
        assertEquals("TOGGLE|mobile data|on", p("turn on mobile date"));
        assertEquals("TOGGLE|airplane mode|on", p("turn on air plane mode"));
        assertEquals("TOGGLE|wifi|on", p("switch on why fi"));
        assertEquals("TOGGLE|hotspot|on", p("turn on hot spot"));
        assertEquals("TORCH|on|", p("switch on the tourch"));
    }

    @Test public void misheardApps() {
        assertEquals("OPEN_APP|gmail|", p("open gee mail"));
        assertEquals("OPEN_APP|gmail|", p("open g mail"));
        assertEquals("SEND_MESSAGE|ravi|hi", p("send what's up message to ravi saying hi"));
        assertEquals("SEND_MESSAGE|ravi|", p("message ravi on whats app"));
    }

    @Test public void hindiPhoneAndScreen() {
        assertEquals("RINGER|silent|", p("phone ko silent pe dalo"));
        assertEquals("REMINDER|+300|reminder", p("yaad dila dena 5 minute mein"));
        assertEquals("BACK||", p("back dabao"));
        assertEquals("PLAY_ITEM|2|one", p("doosra wala tap karo"));
        assertEquals("PLAY_ITEM|1|one", p("pehla wala tap karo"));
    }

    @Test public void screenCommandsSaidNaturally() {
        assertEquals("SCREEN_CMD|scroll_top|", p("back to top"));
        assertEquals("TAP|more options|", p("open the three dots menu"));
        assertEquals("TAP|more options|", p("tap the three dots"));
        assertEquals("TAP|more options|", p("click on the three dots"));
        assertEquals("PLAY_ITEM|1|one", p("press the first one"));
        assertEquals("TEXT_EDIT|clear|", p("select all and delete"));
        assertEquals("SCROLL|down|", p("page down"));
        assertEquals("SCROLL|down|", p("scroll down fast"));
        assertEquals("SETTINGS|wifi|", p("go to wifi"));
        assertEquals("VOLUME_SET|100|", p("volume hundred percent"));
    }

    @Test public void fillerAroundACommand() {
        assertEquals("TOGGLE|wifi|on", p("hey jarvis can you please just quickly turn on the wifi for me"));
        assertEquals("TORCH|on|", p("would you mind turning on the flashlight"));
        assertEquals("ALARM|06:00|", p("i need you to set an alarm for 6 am"));
        assertEquals("TIMER|300|", p("hey can you just set a timer for like five minutes"));
        assertEquals("CALL|papa|", p("can you quickly call papa"));
        assertEquals("TOGGLE|wifi|off", p("can you just switch off wifi real quick"));
        assertEquals("TOGGLE|wifi|on", p("turn on wifi quickly"));
        assertEquals("TOGGLE|wifi|on", p("i think you should turn on the wifi"));
        assertEquals("TOGGLE|wifi|on", p("jarvis bhai wifi on kar do na"));
        assertEquals("TORCH|on|", p("yaar torch on kar do"));
        assertEquals("VOLUME|up|", p("bhai zara volume badha do"));
        assertEquals("MEDIA|play|", p("let's play some music"));
    }

    @Test public void questionsWrappedInTalk() {
        assertEquals("TIME||", p("could you tell me what time it is"));
        assertEquals("TIME||", p("do you know what time it is"));
        assertEquals("WEATHER||", p("tell me what the weather is going to be today"));
        assertEquals("WEATHER||", p("i'd like to know the weather"));
        assertEquals("BRIGHTNESS|up|", p("make it brighter"));
        assertEquals("MEDIA|play|", p("play something nice"));
    }

    @Test public void neverMindAndAgain() {
        for (String s : new String[]{"leave it", "chhodo", "rehne do", "vaddu", "forget it"}) assertEquals(s, "CANCEL||", p(s));
        assertEquals("FORGET|that|", p("forget that")); // still forgets what was just remembered
        assertEquals("AGAIN||", p("run it again"));
        assertEquals("AGAIN||", p("try that again"));
    }

    @Test public void screenAgentWordsAreNotStolen() {
        // Handled by the screen agent when Jarvis control is on; otherwise never an app called "the last job again".
        for (String s : new String[]{"run the last job again", "run the last task again", "show me the agent history", "show my job history",
                "forget the job history", "start agent mode", "start live mode", "live mode band karo"}) {
            assertEquals(s, VoiceCommand.Type.UNKNOWN, VoiceCommand.parse(s).type);
        }
        assertEquals("OPEN_APP|youtube|", p("open youtube"));
        assertEquals("FORGET|my name|", p("forget my name"));
    }

    @Test public void stepsAfterACommaOrFirst() {
        assertEquals(Arrays.asList("turn on wifi", "open chrome"), steps("turn on wifi, after that open chrome"));
        assertEquals(Arrays.asList("turn on wifi", "open youtube"), steps("first turn on wifi then open youtube"));
        assertEquals(Arrays.asList("wifi on karo", "youtube kholo"), steps("pehle wifi on karo phir youtube kholo"));
        assertEquals(Arrays.asList("open settings", "go to wifi"), steps("open settings then go to wifi"));
        assertEquals(Arrays.asList("wifi on chey", "youtube open chey"), steps("wifi on chey tarvata youtube open chey"));
    }

    @Test public void batteryInAChainRunsEveryStep() {
        assertTrue(VoiceCommand.runsAsSteps("turn on hotspot and then tell me the battery"));
        assertEquals(Arrays.asList("check the battery", "the weather"), steps("check the battery and then the weather"));
        assertFalse(VoiceCommand.runsAsSteps("how much battery is left"));
    }

    @Test public void bothSwitchesWithBoth() {
        assertEquals(Arrays.asList("turn on wifi", "turn on bluetooth"), MultiTask.parts("turn on wifi and bluetooth both"));
        assertEquals(2, MultiTask.parts("wifi aur bluetooth dono on karo").size());
    }

    @Test public void unfillIsNullWhenThereIsNoFiller() {
        assertNull(Reword2.unfill("turn on the wifi"));
        assertEquals("turn on the wifi", Reword2.unfill("please just quickly turn on the wifi for me"));
        assertEquals("turn on the torch", Reword2.unfill("would you mind turning on the torch"));
    }
}
