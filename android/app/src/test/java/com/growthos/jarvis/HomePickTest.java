package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

/** Which things in the house some words mean, and the question when it isn't clear. */
public class HomePickTest {
    private static HomeDevice d(String name, String room, HomeDevice.Kind kind) { return new HomeDevice("wiz", name + room, name, room, kind, ""); }
    private static HomeDevice light(String name, String room) { return d(name, room, HomeDevice.Kind.LIGHT); }
    private static final HomeDevice BED = light("bedroom light", "bedroom"), BEDLAMP = light("bedroom lamp", "bedroom"), HALL = light("hall light", "hall"), ONE = light("light 1", ""), TWO = light("light 2", "kitchen"),
            BEDFAN = d("bedroom fan", "bedroom", HomeDevice.Kind.FAN), HALLFAN = d("ceiling fan", "hall", HomeDevice.Kind.FAN), TABLE = d("table fan", "", HomeDevice.Kind.PLUG), FRIDGE = d("fridge", "kitchen", HomeDevice.Kind.PLUG), TVPLUG = d("tv plug", "hall", HomeDevice.Kind.PLUG);
    private static final List<HomeDevice> HOUSE = Arrays.asList(BED, HALL, ONE, TWO, BEDFAN, HALLFAN, FRIDGE, TVPLUG);

    private static void picks(List<HomeDevice> saved, String which, HomeDevice... want) {
        HomePick p = HomePick.pick(which, saved);
        assertEquals(which, Arrays.asList(want).toString(), p.devices.toString());
        assertNull(which + " " + p.ask, p.ask);
    }

    private static void asks(List<HomeDevice> saved, String which, String question, int many) {
        HomePick p = HomePick.pick(which, saved);
        assertEquals(which, question, p.ask);
        assertEquals(which, many, p.devices.size());
    }

    @Test public void wholeNames() {
        for (String w : new String[]{"bedroom light", "the bedroom light", "Bedroom Light", "bed room light", "bedroom ka light", "bedroom ki batti", "bedroom lo light", "bedroom bulb", "bedroom tube light", "bedrum light", "bedroom lite", "light in the bedroom", "my bedroom lamp", "బెడ్రూమ్ లైట్", "बेडरूम की लाइट", "smart bedroom light", "bedroom lights"}) picks(HOUSE, w, BED);
        for (String w : new String[]{"light 1", "light one", "light number 1", "the light one", "bulb 1"}) picks(HOUSE, w, ONE);
        for (String w : new String[]{"hall fan", "hall ka pankha", "ceiling fan", "hall ceiling fan", "fan in the hall"}) picks(HOUSE, w, HALLFAN);
        picks(HOUSE, "fridge", FRIDGE); picks(HOUSE, "tv", TVPLUG); picks(HOUSE, "kitchen light", TWO); picks(HOUSE, "frigde");
        picks(Arrays.asList(BED, BEDLAMP), "bedroom lamp", BEDLAMP); picks(Arrays.asList(BED, BEDLAMP), "bedroom light", BED);
        picks(Collections.singletonList(light("బెడ్రూమ్ లైట్", "")), "bedroom light", light("బెడ్రూమ్ లైట్", ""));
        picks(Collections.singletonList(light("living room light", "Living Room")), "livingroom light", light("living room light", "Living Room"));
    }

    @Test public void manyAtOnce() {
        for (String w : new String[]{"lights", "all lights", "all the lights", "sab lights", "anni lights", "saari lights", "sab light", "every light", "ghar ki lights", "lights in the house"}) picks(HOUSE, w, BED, HALL, ONE, TWO);
        for (String w : new String[]{"fans", "all fans", "both the fans", "pankhe"}) picks(HOUSE, w, BEDFAN, HALLFAN);
        for (String w : new String[]{"everything", "all devices", "sab kuch", "anni"}) picks(HOUSE, w, BED, HALL, ONE, TWO, BEDFAN, HALLFAN);
        picks(HOUSE, "everything in the bedroom", BED, BEDFAN); picks(HOUSE, "bedroom", BED, BEDFAN); picks(HOUSE, "kitchen", TWO); picks(Arrays.asList(BED, FRIDGE), "kitchen");
        picks(HOUSE, "all plugs", FRIDGE, TVPLUG);
        List<HomeDevice> two = Arrays.asList(light("big light", "bedroom"), light("small light", "bedroom"), HALL);
        picks(two, "bedroom light", two.get(0), two.get(1)); picks(two, "bedroom lights", two.get(0), two.get(1)); picks(two, "small light", two.get(1));
    }

    @Test public void twoThings() {
        picks(HOUSE, "bedroom light and hall light", BED, HALL); picks(HOUSE, "bedroom light and fan", BED, BEDFAN); picks(HOUSE, "light and fan in the hall", HALL, HALLFAN); picks(HOUSE, "bedroom and hall lights", BED, HALL);
        picks(HOUSE, "light 1 and 2", ONE, TWO); picks(HOUSE, "lights and the bedroom fan", BED, HALL, ONE, TWO, BEDFAN); picks(HOUSE, "lights aur fans", BED, HALL, ONE, TWO, BEDFAN, HALLFAN);
        picks(Arrays.asList(BED, BEDFAN), "light and fan", BED, BEDFAN);
        picks(HOUSE, "bedroom light and geyser"); picks(Collections.singletonList(BED), "light and fan"); picks(HOUSE, "light and"); picks(HOUSE, "and");
    }

    @Test public void theOnlyOneOrAQuestion() {
        picks(Arrays.asList(BED, BEDFAN), "light", BED); picks(Arrays.asList(BED, BEDFAN), "batti", BED); picks(Arrays.asList(BED, BEDFAN), "room light", BED); picks(Arrays.asList(BED, TABLE), "fan", TABLE); picks(Arrays.asList(d("lamp plug", "", HomeDevice.Kind.PLUG), BEDFAN), "light", d("lamp plug", "", HomeDevice.Kind.PLUG));
        asks(Arrays.asList(BED, HALL), "light", "Which light, Boss: bedroom light or hall light?", 2);
        asks(HOUSE, "the light", "Which light, Boss: bedroom light, hall light, light 1 or light 2?", 4);
        asks(HOUSE, "fan", "Which fan, Boss: bedroom fan or ceiling fan?", 2);
        asks(Arrays.asList(BED, HALL, ONE, TWO, BEDLAMP, light("porch light", "")), "light", "Which light, Boss: bedroom light, hall light, light 1, light 2 and 2 more?", 6);
        asks(Arrays.asList(BED, HALL, BEDFAN), "light and fan", "Which light, Boss: bedroom light or hall light?", 2);
        picks(Arrays.asList(light("light", ""), BED), "light", light("light", ""));
        List<HomeDevice> same = Arrays.asList(light("wiz bulb", ""), new HomeDevice("wiz", "other", "wiz bulb", "", HomeDevice.Kind.LIGHT, ""));
        assertNull("the same name twice: no use asking", HomePick.pick("light", same).ask);
        assertEquals(2, HomePick.pick("light", same).devices.size());
    }

    @Test public void nothingThatIsNotThere() {
        for (String w : new String[]{"garden light", "light 3", "geyser", "lights at 10 pm", "light bill", "night light", "light mode", "flash light", "exhaust fan", "ravi", "", "the", null, "everything except the fan", "fan songs", "lights in my video", "traffic lights"}) picks(HOUSE, w);
        picks(Collections.emptyList(), "light"); picks(null, "light");
        picks(Collections.singletonList(light("tv light", "hall")), "tv");
        picks(Arrays.asList(light("light 1", "")), "light 2");
    }

    @Test public void saidBack() {
        assertEquals("bedroom light and fan", HomePick.names(Arrays.asList(BED, d("fan", "", HomeDevice.Kind.FAN))));
        assertEquals("bedroom light, hall light and light 1", HomePick.names(Arrays.asList(BED, HALL, ONE)));
        assertEquals("bedroom light, hall light, light 1, light 2 and 2 more", HomePick.names(Arrays.asList(BED, HALL, ONE, TWO, BEDFAN, HALLFAN)));
        assertEquals("light", HomePick.names(Collections.singletonList(light("", "")))); assertEquals("", HomePick.names(Collections.emptyList())); assertEquals("", HomePick.names(null));
        assertNotNull(HomePick.pick("lights", HOUSE).devices);
        assertTrue(HomePick.fan(TABLE) && !HomePick.light(TABLE) && !HomePick.fan(FRIDGE));
    }
}
