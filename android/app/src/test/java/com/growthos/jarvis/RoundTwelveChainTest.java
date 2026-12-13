package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

/** Round 12: chained commands in Hindi / Telugu, and follow-ups said right after a reply ("bluetooth too", "cancel that"). */
public class RoundTwelveChainTest {
    private static void parts(String text, String... expected) {
        assertEquals(text, Arrays.asList(expected), MultiTask.parts(text));
    }

    private static void whole(String text) {
        assertEquals(text, Collections.emptyList(), MultiTask.parts(text));
    }

    private static final VoiceCommand WIFI_ON = new VoiceCommand(VoiceCommand.Type.TOGGLE, "wifi", "on");
    private static final VoiceCommand ALARM_6 = new VoiceCommand(VoiceCommand.Type.ALARM, "06:00");

    @Test public void englishChainsStillSplit() {
        parts("turn on wifi and set an alarm for 6", "turn on wifi", "set an alarm for 6");
        parts("call amma then open youtube", "call amma", "open youtube");
    }

    @Test public void hindiChainsSplit() {
        parts("torch on aur volume full karo", "torch on", "volume full karo");
        parts("torch on karo phir youtube kholo", "torch on karo", "youtube kholo");
        parts("wifi on karo phir alarm 6 baje lagao", "wifi on karo", "alarm 6 baje lagao");
        List<String> p = MultiTask.parts("torch on aur volume full karo");
        assertEquals(VoiceCommand.Type.TORCH, VoiceCommand.parse(p.get(0)).type);
        assertEquals(VoiceCommand.Type.VOLUME, VoiceCommand.parse(p.get(1)).type);
    }

    @Test public void teluguChainsSplit() {
        parts("wifi on chesi 6 ki alarm pettu", "wifi on", "6 ki alarm pettu");
        parts("wifi on chesi tarvata torch on chey", "wifi on", "torch on chey");
        parts("bluetooth on chey tarvata torch on chey", "bluetooth on chey", "torch on chey");
    }

    @Test public void messageWordsAreNeverCut() {
        whole("message ravi saying call me and bring milk");
        whole("ravi ko message karo ki main aa raha hoon aur khana lao");
        whole("send message to ravi saying lets meet and have lunch");
        // "aur" inside one job is no join.
        whole("volume aur badhao");
        whole("torch on karo phir se");
    }

    @Test public void oneOnOffAtTheEndIsForEverySwitch() {
        parts("wifi aur bluetooth on karo", "turn on wifi", "turn on bluetooth");
        parts("torch aur wifi band karo", "turn off torch", "turn off wifi");
        parts("turn wifi and bluetooth off", "turn off wifi", "turn off bluetooth");
        parts("wifi mariyu bluetooth on chey", "turn on wifi", "turn on bluetooth");
        assertEquals(VoiceCommand.Type.TORCH, VoiceCommand.parse(MultiTask.parts("torch aur wifi band karo").get(0)).type);
        assertEquals("off", VoiceCommand.parse(MultiTask.parts("torch aur wifi band karo").get(0)).target);
        // Not all switches: left as said.
        assertEquals("call amma and ravi off", ChainSplit.shareTail("call amma and ravi off"));
        assertEquals("send hi to ravi and turn the music on", ChainSplit.shareTail("send hi to ravi and turn the music on"));
    }

    @Test public void twoCallsStayTwoSeparateJobsThatEachAsk() {
        List<String> p = MultiTask.parts("amma ko call karo aur ravi ko call karo");
        assertEquals(Arrays.asList("amma ko call karo", "ravi ko call karo"), p);
        assertEquals("amma", VoiceCommand.parse(p.get(0)).target);
        assertEquals("ravi", VoiceCommand.parse(p.get(1)).target);
        List<String> mixed = MultiTask.parts("wifi on karo aur ravi ko message karo ki main aa raha hoon aur torch on karo");
        assertEquals(3, mixed.size());
        assertEquals("main aa raha hoon", VoiceCommand.parse(mixed.get(1)).message);
    }

    @Test public void joinKeepsTheWordAsSaid() {
        assertEquals("a aur b", ChainSplit.join("a", " aur ", "b"));
        assertEquals("a, b", ChainSplit.join("a", ", ", "b"));
        assertEquals("a and b", ChainSplit.join("a", null, "b"));
        assertEquals(Arrays.asList("torch on", " aur ", "volume full"), ChainSplit.split("torch on aur volume full"));
    }

    @Test public void sameActionOnAnotherThing() {
        for (String s : new String[] {"and the bluetooth too", "bluetooth too", "bluetooth bhi", "aur bluetooth bhi", "bluetooth kuda", "same for bluetooth"}) {
            VoiceCommand c = Follow12.too(WIFI_ON, s);
            assertEquals(s, VoiceCommand.Type.TOGGLE, c.type);
            assertEquals(s, "bluetooth", c.target);
            assertEquals(s, "on", c.message);
        }
        VoiceCommand off = Follow12.too(new VoiceCommand(VoiceCommand.Type.TOGGLE, "wifi", "off"), "and the bluetooth too");
        assertEquals("off", off.message);
        assertEquals(VoiceCommand.Type.TORCH, Follow12.too(WIFI_ON, "the torch too").type);
        assertNull(Follow12.too(WIFI_ON, "me too"));
        assertNull(Follow12.too(WIFI_ON, "you too"));
        assertNull(Follow12.too(ALARM_6, "bluetooth too"));
        assertNull(Follow12.too(null, "bluetooth too"));
    }

    @Test public void leadingAndIsDropped() {
        assertEquals("turn off the torch", Follow12.afterLead("also turn off the torch"));
        assertEquals("turn off the torch", Follow12.afterLead("and turn off the torch"));
        assertEquals("volume full", Follow12.afterLead("aur volume full"));
        assertEquals("set an alarm", Follow12.afterLead("and set an alarm"));
        assertNull(Follow12.afterLead("and what about you"));
        assertNull(Follow12.afterLead("and the bluetooth too"));
        assertNull(Follow12.afterLead("turn off the torch"));
    }

    @Test public void cancelThatTakesBackTheAlarmOrReminder() {
        for (String s : new String[] {"cancel that", "cancel it", "cancel the alarm", "woh cancel karo", "alarm cancel karo", "adi cancel cheyyi"}) {
            VoiceCommand c = Follow12.cancelThat(ALARM_6, s);
            assertEquals(s, VoiceCommand.Type.ALARM_CONTROL, c.type);
            assertEquals(s, "cancel:06:00", c.target);
        }
        VoiceCommand rem = new VoiceCommand(VoiceCommand.Type.REMINDER, "+600", "call amma");
        VoiceCommand del = Follow12.cancelThat(rem, "cancel that");
        assertEquals(VoiceCommand.Type.REMINDER_DELETE, del.type);
        assertEquals("call amma", del.target);
        assertNull(Follow12.cancelThat(ALARM_6, "cancel the reminder"));
        assertEquals("off", Follow12.cancelThat(WIFI_ON, "cancel that").message);
        assertNull(Follow12.cancelThat(ALARM_6, "cancel"));
        assertNull(Follow12.cancelThat(null, "cancel that"));
    }

    @Test public void hindiAgain() {
        assertTrue(Follow12.again("phir se karo"));
        assertTrue(Follow12.again("dobara karo"));
        assertTrue(Follow12.again("ek baar aur"));
        assertFalse(Follow12.again("phir se")); // may be "say it again"
        assertFalse(Follow12.again("phir se bolo"));
    }

    @Test public void insteadAfterABareValue() {
        assertEquals("7", FollowUps.value("7 instead"));
        assertEquals("7", FollowUps.value("no 7 instead"));
        List<VoiceCommand> moved = FollowUps.adjust(ALARM_6, "7 instead");
        assertEquals("07:00", moved.get(1).target);
        assertEquals("07:00", FollowUps.adjust(ALARM_6, "make it 7 instead").get(1).target);
        assertNull(FollowUps.value("instead"));
    }

    @Test public void conversationUsesTheNewFollowUps() throws Exception {
        java.nio.file.Path p = Paths.get("android/app/src/main/java/com/growthos/jarvis/Conversation.java");
        if (!Files.exists(p)) p = Paths.get("src/main/java/com/growthos/jarvis/Conversation.java");
        String src = new String(Files.readAllBytes(p), "UTF-8");
        assertTrue(src.contains("Follow12.afterLead(text)"));
        assertTrue(src.contains("Follow12.next(last, text)"));
        assertTrue(src.contains("Follow12.again(text)"));
    }
}
