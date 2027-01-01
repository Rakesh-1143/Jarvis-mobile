package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** Smart lights and fans inside the rest of Jarvis: routines, timers, several jobs at once, follow-ups; and nothing changes without any. */
public class HomeJarvisTest {
    private static final List<HomeDevice> HOUSE = Arrays.asList(new HomeDevice("wiz", "a", "bedroom light", "", HomeDevice.Kind.LIGHT, "x"),
            new HomeDevice("wiz", "b", "hall light", "", HomeDevice.Kind.LIGHT, "x"), new HomeDevice("atomberg", "c", "fan", "bedroom", HomeDevice.Kind.FAN, ""));

    @Before public void house() { HomeStore.know(HOUSE); }
    @After public void empty() { HomeStore.know(Collections.emptyList()); }

    private static String one(VoiceCommand c) { return c == null ? "null" : c.type + "|" + c.target + "|" + c.message; }
    private static String read(String t) { return one(VoiceCommand.parse(t)); }
    private static String all(String t) { StringBuilder b = new StringBuilder(); for (VoiceCommand c : VoiceCommand.steps(t)) b.append(b.length() == 0 ? "" : " ; ").append(one(c)); return b.toString(); }

    @Test public void lightsAreLightsAndTheTorchStaysTheTorch() {
        assertEquals("HOME_DEVICE|on|bedroom light", read("turn on the bedroom light"));
        assertEquals("HOME_DEVICE|on|bedroom light", read("hey jarvis please turn on the bedroom light"));
        assertEquals("HOME_DEVICE|off|fan", read("ఫ్యాన్ ఆఫ్ చెయ్"));
        assertEquals("TORCH|on|", read("turn on the torch"));
        assertEquals("TORCH|off|", read("torch band karo"));
        assertEquals("TOGGLE|wifi|on", read("turn on wifi"));
        assertEquals(VoiceCommand.Type.BRIGHTNESS, VoiceCommand.parse("brightness 50 percent").type);
        assertEquals("REMINDER|09:00|turn off the lights", read("remind me to turn off the lights at 9"));
    }

    @Test public void aDeviceNamedLikeSomethingOnThePhoneLosesToThePhone() {
        java.util.ArrayList<HomeDevice> odd = new java.util.ArrayList<>(HOUSE);
        for (String n : "Do Not Disturb,Silent Mode,Dark Mode,Spotify,Battery Saver,Recording,Eye comfort,Power,TV,Coffee maker".split(",")) odd.add(new HomeDevice("ha", "switch." + n, n, "", HomeDevice.Kind.PLUG, ""));
        HomeStore.know(odd);
        for (String t : new String[]{"turn on do not disturb", "silent mode on karo", "dark mode on", "start spotify", "turn on battery saver", "start recording", "eye comfort off", "power off", "is do not disturb on"}) assertTrue(t + " " + read(t), !read(t).startsWith("HOME_DEVICE") && !read(t).startsWith("UNKNOWN"));
        assertEquals("HOME_DEVICE|on|tv", read("turn on the tv"));
        assertEquals("HOME_DEVICE|off|coffee maker", read("turn off the coffee maker"));
    }

    @Test public void withoutAnyEverythingIsAsBefore() {
        empty();
        assertEquals("TORCH|on|", read("turn on the light"));
        assertEquals("TORCH|on|", read("light on karo"));
        assertEquals(VoiceCommand.Type.UNKNOWN, VoiceCommand.parse("turn on the bedroom light").type);
        assertEquals("HOME_DEVICE|find|", read("find my smart lights"));
    }

    @Test public void timersRoutinesAndAutomations() {
        assertEquals("AUTOMATION_SAVE|time:daily 22:00|turn off the lights", read("every day at 10 pm turn off the lights"));
        assertEquals("AUTOMATION_SAVE|once:in:600|turn off the fan", read("turn off the fan after 10 minutes"));
        assertEquals("AUTOMATION_SAVE|once:at:22:00|turn off the lights", read("turn off the lights at 10 pm"));
        assertEquals("AUTOMATION_SAVE|charger_on|turn on the hall light", read("when i plug in the charger turn on the hall light"));
        assertEquals("ROUTINE_SAVE|good night|turn off the lights | lock the phone", read("when i say good night turn off the lights and lock the phone"));
    }

    @Test public void severalJobsInOneSentence() {
        assertEquals("HOME_DEVICE|on|fan ; HOME_DEVICE|off|light", all("turn on the fan and turn off the light"));
        assertEquals("HOME_DEVICE|on|fan ; TIMER|300|", all("turn on the fan and set a timer for 5 minutes"));
        assertEquals("HOME_DEVICE|on|bedroom light ; HOME_DEVICE|off|fan", all("bedroom light on karo aur fan band karo"));
        assertEquals("HOME_DEVICE|off|lights ; LOCK||", all("turn off the lights and lock the phone"));
    }

    private static String then(String t) { return one(AfterThat.next(VoiceCommand.parse("turn on the fan"), "turn on the fan", t, VoiceCommand.parse(t), "Fan on, Boss.")); }

    @Test public void whatIsSaidNext() {
        for (String t : new String[]{"band karo", "turn it off", "off", "aarpu"}) assertEquals(t, "HOME_DEVICE|off|fan", then(t));
        assertEquals("HOME_DEVICE|speed:3|fan", then("make it 3"));
        assertEquals("HOME_DEVICE|level:50|fan", then("make it 50 percent"));
        assertEquals("HOME_DEVICE|up|fan", then("a bit faster"));
        assertEquals("HOME_DEVICE|on|hall light", then("and the hall light too"));
        for (String t : new String[]{"what is this", "play it on spotify", "call him", "what time is it", "and then call amma", "send it to ravi", "and the bluetooth too"}) assertEquals(t, "null", then(t));
        assertEquals("HOME_DEVICE|off|fan", one(VoiceCommand.inverse(VoiceCommand.parse("turn on the fan"))));
        assertNull(VoiceCommand.inverse(VoiceCommand.parse("fan speed 3")));
        assertEquals("HOME_DEVICE|off|fan", one(VoiceCommand.withState(VoiceCommand.parse("is the fan on"), false)));
        assertNull(VoiceCommand.withState(VoiceCommand.parse("find my smart lights"), false));
    }

    @Test public void whatJarvisIsAboutToDo() {
        assertEquals("turn off the bedroom light", PlanCheck.describe(VoiceCommand.parse("bedroom light band karo")));
        assertEquals("set the fan to speed 3", PlanCheck.describe(VoiceCommand.parse("fan speed 3")));
        assertEquals("turn off everything", PlanCheck.describe(VoiceCommand.parse("turn off everything")));
    }

    @Test public void theOneThatWasMeant() {
        List<HomeDevice> lights = HOUSE.subList(0, 2);
        for (String t : new String[]{"hall", "the hall light", "hall light", "the second one", "number 2", "turn on the hall light", "hall wala"}) assertEquals(t, Collections.singletonList(HOUSE.get(1)), HomeControl.chosen(Collections.singletonList(t), lights));
        for (String t : new String[]{"both", "all of them", "dono"}) assertEquals(t, lights, HomeControl.chosen(Collections.singletonList(t), lights));
        for (String t : new String[]{"no", "cancel", "nothing", "what's the weather", "kitchen"}) assertTrue(t, HomeControl.chosen(Collections.singletonList(t), lights).isEmpty());
        assertTrue(HomeControl.chosen(Collections.emptyList(), lights).isEmpty());
    }
}
