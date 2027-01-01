package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

/** Sentences for the lights and fans in the house, in English, Hindi and Telugu, and many that only sound like one. */
public class HomeWordsTest {
    private static HomeDevice d(String name, String room, HomeDevice.Kind kind) { return new HomeDevice("wiz", name + room, name, room, kind, ""); }
    private static final List<HomeDevice> HOUSE = Arrays.asList(d("Bedroom light", "Bedroom", HomeDevice.Kind.LIGHT), d("hall light", "hall", HomeDevice.Kind.LIGHT), d("light 1", "", HomeDevice.Kind.LIGHT), d("kitchen light", "kitchen", HomeDevice.Kind.LIGHT),
            d("bedroom fan", "bedroom", HomeDevice.Kind.FAN), d("hall fan", "hall", HomeDevice.Kind.FAN), d("geyser", "bathroom", HomeDevice.Kind.PLUG), d("tv", "hall", HomeDevice.Kind.PLUG));

    /** "order|which", then the sentences that must give it. */
    private static final String[][] SWITCH = {
            {"on|bedroom light", "turn on the bedroom light", "turn the bedroom light on", "bedroom light on", "Hey Jarvis, turn on the bedroom light please", "can you please turn on the bedroom light for me", "could you switch on my bedroom light", "put on the bedroom light", "bedroom light on karo",
                    "bedroom ka light on karo", "bedroom ki light on kar do", "bedroom ki light jala do", "bedroom lo light on chey", "bedroom light veyyi", "hey kalki bedroom light on cheyyi", "on the bedroom light", "bedroom lite on", "bedrum light on karo", "బెడ్రూమ్ లైట్ ఆన్ చేయి", "బెడ్‌రూమ్‌లో లైట్ ఆన్ చెయ్యి", "बेडरूम की लाइट ऑन करो", "switch the bedroom light on now",
                    "bedroom light ko on kar do", "bedroom light ni on cheyyi", "on karo bedroom light", "please bedroom light on cheyandi", "bedroom light chalu karo", "bedroom light on kar sakte ho kya", "start the bedroom light", "bedroom light jalao yaar"},
            {"off|bedroom light", "turn off the bedroom light", "turn of the bedroom light", "turn the bedroom light of", "bedroom light of karo", "switch off bedroom light", "bedroom ka light band karo", "bedroom light band kar do", "bedroom light bujha do", "bedroom light aarpu", "bedroom light aarpey", "bedroom light aapey", "bedroom light theesey", "bedroom light teeseyi", "బెడ్రూమ్ లైట్ ఆర్పు",
                    "bedroom light ko band kar dena", "band karo bedroom light", "shut off the bedroom light", "can you turn of the bedroom light", "bedroom light katteyi", "బెడ్రూమ్ లైట్ ఆఫ్ చేయండి", "बेडरूम लाइट बंद कर दो"},
            {"on|light", "turn on the light", "light on karo", "light on kar do", "light on kardo", "light jalao", "light jala do", "light veyyi", "light veyi", "light vey", "light veyyi ra", "light on chey", "light on cheyyi", "lite on", "లైట్ ఆన్ చెయ్యి", "లైట్ వెయ్యి", "లైట్ వేయి", "लाइट जला दो", "लाइट ऑन करो"},
            {"off|light", "light off karo", "light band karo", "light bujha do", "light bujhao", "light teesi vey", "light aarpi veyyi", "light aarpu", "light aapey", "light theesey", "light of karo", "turn of the light", "turn off the light", "లైట్ ఆఫ్ చెయ్", "లైట్ తీసెయ్", "लाइट बंद करो"},
            {"on|batti", "batti jalao", "batti jala do", "बत्ती जलाओ"}, {"off|batti", "batti band karo", "बत्ती बुझा दो"},
            {"on|lights", "turn on the lights", "lights on", "lights on karo", "turn the lights on"},
            {"off|lights", "lights off", "switch off the lights", "the lights, please turn off", "లైట్లు ఆఫ్ చెయ్", "లైట్స్ ఆఫ్ చేయి", "लाइटें बंद कर दो", "off the lights"},
            {"off|all lights", "switch off all the lights", "turn all the lights off", "all lights off karo"}, {"off|sab lights", "sab lights band kar do", "sab lights off karo"}, {"off|anni lights", "anni lights off chey", "అన్ని లైట్లు ఆఫ్ చెయ్యి", "anni lights aarpeyi"}, {"on|tube light", "tube light on karo", "ట్యూబ్ లైట్ ఆన్ చెయ్యి"}, {"off|sab light", "सब लाइट बंद करो"},
            {"on|fan", "turn on the fan", "fan on karo", "fan chalu karo", "fan veyyi", "fan on chey", "fan on cheyyi", "fan on cheyi", "start the fan", "pan on karo", "turn on the pan", "fan chala do", "fan chalu kijiye", "ఫ్యాన్ వెయ్యి", "फैन चालू करो"},
            {"off|fan", "put off the fan", "fan aapu", "fan off chey", "fan of", "fan band karo", "stop the fan", "fan aapeyi", "ఫ్యాన్ ఆఫ్ చెయ్", "ఫ్యాన్ ఆపు"},
            {"on|pankha", "pankha chala do", "pankha chalao", "pankha on karo", "पंखा चला दो"}, {"off|pankha", "pankha band karo", "పంఖా ఆపు"}, {"off|pankhe", "पंखे बंद कर दो"},
            {"off|hall fan", "hall lo fan off chey", "hall ka fan band karo", "turn off the hall fan", "హాల్లో ఫ్యాన్ ఆఫ్ చెయ్యి"}, {"off|hall pankha", "हॉल का पंखा बंद करो"}, {"on|hall fan", "హాల్లో ఫ్యాన్ వెయ్యి"}, {"off|kitchen light", "కిచెన్ లైట్ ఆఫ్ చేయండి", "turn off the kichen light"},
            {"off|everything", "turn everything off", "turn off everything", "everything off", "switch off everything please"}, {"off|everything in bedroom", "turn off everything in the bedroom"}, {"off|sab kuch", "sab kuch band karo", "सब कुछ बंद कर दो"}, {"off|anni", "anni off chey"},
            {"off|light and fan", "turn off the light and the fan", "light and fan off karo"}, {"off|lights and fan", "turn off the lights and the fan"}, {"off|light aur fan", "light aur fan band karo"}, {"on|bedroom light and hall light", "turn on the bedroom light and the hall light"},
            {"on|light 1", "turn on light one", "light 1 on karo", "turn on light number 1"}, {"on|geyser", "turn on the geyser", "geyser on karo", "geyser on chey", "గీజర్ ఆన్ చెయ్యి", "गीजर चालू करो"}, {"off|tv", "turn off the tv", "tv band karo"}, {"on|lights in hall", "turn on the lights in the hall"}, {"off|bedroom", "turn off the bedroom"}};
    private static final String[][] LEVELS = {
            {"level:40|bedroom light", "set the bedroom light to 40 percent", "make the bedroom light 40 percent", "bedroom light 40 percent", "bedroom light 40%", "set bedroom light to 40", "set the brightness of the bedroom light to 40 percent", "bedroom light brightness 40", "bedroom light ki brightness 40 karo", "bedroom light forty percent", "dim the bedroom light to 40 percent", "turn down the bedroom light to 40 percent", "bedroom light 40 percent chey", "bedroom light 40 pe karo", "bedroom light ko 40 percent kar do"},
            {"level:40|light", "లైట్ నలభై శాతం", "लाइट चालीस प्रतिशत करो"}, {"level:40|light 1", "set light 1 to 40", "light 1 40 percent", "set light one to 40 percent"}, {"level:25|hall light", "hall light twenty five percent"}, {"off|hall light", "set the hall light to 0 percent"},
            {"level:100|lights", "lights full", "lights full brightness", "set the lights to full brightness", "lights full karo", "lights full brightness pe karo", "set the lights to maximum", "turn on the lights at full brightness", "lights full on karo"}, {"level:50|lights", "set lights to half", "lights half brightness"}, {"level:50|light", "light aadha karo"},
            {"speed:3|fan", "fan speed 3", "set the fan to 3", "fan 3 pe karo", "fan number 3", "set the fan speed to 3", "set the speed of the fan to three", "fan speed 3 karo", "fan speed 3 lo pettu", "fan ki speed teen karo", "fan speed moodu pettu", "fan at speed 3", "turn on the fan at speed 3", "ఫ్యాన్ స్పీడ్ మూడు పెట్టు", "फैन की स्पीड तीन करो", "fan ko 3 pe chalao"},
            {"speed:4|fan", "fan on speed four", "fan speed four"}, {"speed:2|fan", "fan speed 2", "fan speed do karo"}, {"speed:5|hall fan", "set the hall fan to speed 5", "hall fan speed 5"}, {"level:100|fan", "fan full speed", "fan full speed pe karo", "fan full speed mein chalao", "fan full on karo", "set the fan to full speed", "fan full"}, {"level:50|fan", "fan 50 percent", "fan speed 50"},
            {"down|lights", "dim the lights", "dim down the lights", "make the lights dimmer", "turn down the lights", "lights dim karo"}, {"up|lights", "brighten the lights", "turn up the lights"}, {"up|light", "make the light brighter", "light brightness penchu", "light brightness badhao", "light zyada karo", "increase the light brightness", "increase the brightness of the light", "light ekkuva chey"},
            {"down|light", "light thoda kam karo", "light brightness thagginchu", "light kam karo", "light konchem thagginchu", "light ki brightness kam karo", "light dheemi karo", "लाइट थोड़ी कम करो", "make the light a little dimmer", "light takkuva chey"},
            {"up|fan", "fan speed badhao", "fan speed penchu", "increase the fan speed", "increase the speed of the fan", "make the fan faster", "fan tez karo", "fan speed up", "speed up the fan", "fan fast karo", "ఫ్యాన్ స్పీడ్ పెంచు", "फैन की स्पीड बढ़ाओ"}, {"up|pankha", "पंखा तेज करो"}, {"down|pankha", "पंखा धीमा करो"},
            {"down|fan", "fan speed kam karo", "fan speed thagginchu", "reduce the fan speed", "make the fan slower", "fan slow karo", "slow down the fan", "fan slow chey", "fan speed thoda kam karo", "fan dheere karo", "ఫ్యాన్ స్పీడ్ తగ్గించు"}, {"down|hall fan", "hall lo fan slow chey"}, {"down|hall light", "hall light konchem dim chey", "hall light kam karo"}, {"up|hall light", "increase the hall light by 20 percent"}};
    private static final String[][] ASKED = {
            {"status|bedroom light", "is the bedroom light on", "is the bedroom light off", "bedroom light on hai kya", "kya bedroom light on hai", "is the bedroom light on or off", "bedroom light status", "what's the status of the bedroom light", "did I leave the bedroom light on", "check if the bedroom light is on", "బెడ్రూమ్ లైట్ ఆన్ ఉందా"},
            {"status|fan", "fan on hai kya", "fan on undha", "is the fan running", "fan chal raha hai kya", "fan tiruguthundha", "fan band hai kya"}, {"status|light", "light on undha", "light on unda", "light jal rahi hai kya", "లైట్ ఆన్ ఉందా", "लाइट चालू है क्या"}, {"status|kitchen light", "किचन की लाइट बंद है क्या"}, {"status|pankha", "पंखा चल रहा है क्या"},
            {"status|lights", "which lights are on", "are the lights on", "what lights are still on", "kaunsi light on hai", "is any light on", "are any lights on", "lights on unnaya"}, {"status|everything", "which devices are on", "is everything off"}, {"status|geyser", "is the geyser on", "geyser on hai kya"},
            {"rename|light 1 > bedroom light", "rename light one to bedroom light", "rename light 1 to bedroom light", "call light 1 bedroom light", "call light one the bedroom light", "light 1 ka naam bedroom light rakho", "light 1 ki bedroom light ani peru pettu", "change the name of light 1 to bedroom light", "light 1 ka naam bedroom light kar do", "light 1 peru bedroom light ga marchu"},
            {"rename|hall light > big light", "rename the hall light to big light"}, {"forget|light 1", "remove light 1 from smart home", "forget light one from my smart devices", "delete light 1 from my smart home"},
            {"forget|bedroom light", "remove the bedroom light from smart home", "smart home se bedroom light hatao", "smart home nunchi bedroom light teesey", "bedroom light ko smart home se hata do"}};
    /** These work with nothing saved too. */
    private static final String[][] SETUP = {
            {"find|", "find my smart lights", "set up smart lights", "connect my smart lights", "add a smart bulb", "scan for smart devices", "search for smart lights", "search for new smart devices", "set up smart home", "set up my smart home", "connect smart plug", "add smart fan", "connect my lights and fans", "smart lights connect karo", "smart light connect chey", "please find my smart bulbs", "connect my smart lights and fans",
                    "setup the smart home", "look for smart plugs", "smart bulb add karo", "naa smart lights connect chey", "mere smart lights dhundo", "add a new light", "connect to my smart lights", "set up my wiz lights", "connect smart home to jarvis", "i want to add a smart light", "స్మార్ట్ లైట్ కనెక్ట్ చెయ్యి", "स्मार्ट लाइट कनेक्ट करो"},
            {"list|", "what smart lights do I have", "what smart devices do I have", "which smart devices are connected", "list my smart devices", "show my smart home", "open smart home", "how many smart lights do I have", "show me my smart lights", "list my lights", "what lights do I have", "smart home kholo", "smart home chupinchu", "my smart devices", "smart home", "show my lights"}};

    private static final String[] OTHER = {
            "turn on the torch", "torch on karo", "turn on the flashlight", "flash light on", "flash light off", "flash light chalu karo", "phone light on", "phone light off", "phone ki light jalao", "turn on the phone light", "turn off touch light", "torch light on", "turn on the torch light", "టార్చ్ ఆన్ చెయ్యి", "turn on night light", "night light on", "night light on karo", "turn off night light", "turn on eye comfort",
            "turn on blue light filter", "light mode", "turn on light mode", "light mode on karo", "switch to light mode", "turn on dark mode", "turn on the lights in my video", "play fan songs", "play light music", "play lights by ellie goulding", "play the song lights", "turn off the alarm", "turn on wifi", "wifi band karo", "turn on bluetooth", "turn off mobile data", "turn on hotspot", "turn on the radio", "turn off the music", "turn off the screen", "turn off the phone", "turn off the camera",
            "remind me to turn off the lights", "remind me to switch off the geyser", "set a reminder to turn off the fan", "set a reminder for the light bill", "fan off karna yaad dilana", "light off cheyyali ani gurthu chey", "message ravi turn on the fan", "tell ravi to turn off the lights", "tell amma fan off chey", "ask ravi to turn on the light", "call ravi and turn on the fan", "ravi ko bolo light band karo", "amma ki cheppu light off cheyyamani", "send message to ravi saying turn off the light", "whatsapp ravi light on hai kya",
            "type turn on the light", "type lights off", "search turn on the light", "search smart lights", "search google for smart lights", "search for smart lights on amazon", "find smart lights under 1000", "buy smart lights", "order a smart bulb", "how much does a fan cost", "what is a light year", "what is a smart home", "what is the speed of light", "light bill", "pay the light bill", "is the light bill paid", "light bill kitna hai", "traffic lights", "what do traffic lights mean", "open lights", "open the light app", "open the fan app", "close the lights", "open smart things",
            "turn off the lights at 10 pm", "turn off the lights after 10 minutes", "turn off the lights in 5 minutes", "turn on the fan for 5 minutes", "turn on the lights every day at 7", "every day turn on the lights", "raat ko light band karo", "10 baje light band karo", "light 10 minutes baad off karo", "10 nimishala tarvata fan off chey", "when I say good night, turn off the lights", "whenever I say lights out turn off the torch", "remember when I say lights turn on the torch", "turn on the geyser at 6 am", "kal subah geyser on karo",
            "don't turn off the lights", "do not turn on the fan", "light off mat karo", "light band mat karo", "fan off cheyyaku", "I turned off the light", "I turned on the fan", "who turned on the light", "who switched off the fan", "why is the light on", "light on kar diya", "light off chesanu", "the light is on", "light kisne on kiya", "should I turn off the lights", "how do I turn on the light", "why are the lights off",
            "set brightness to 50", "brightness 50", "brightness kam karo", "increase brightness", "set phone brightness to 40 percent", "screen brightness full", "full brightness", "volume", "volume 50", "increase the volume", "volume badhao", "make it brighter", "make it louder", "turn it off", "turn it on", "dim it", "on karo", "band karo", "sab band karo", "stop everything", "delete everything", "clear everything", "anni teesey", "anni aapu", "is everything okay", "is everything working", "turn on the lights at 7", "turn on the fan at 3", "turn off the kitchen and the geyser shop", "turn on the bathroom", "geyser kam karo", "geyser full", "set the tv to 50 percent", "increase the tv volume", "turn on hall mode", "turn off all lights except bedroom", "turn off the other light", "how do I connect my smart lights", "search for lights", "light 1 ka naam kya hai", "call geyser repair", "is everything set up",
            "turn on the fan and turn off the light", "light on karo fan off karo", "turn the light on and the fan off", "light off karo aur fan on karo", "turn off the light and the torch", "turn on the light and play music", "turn on the heater", "turn on the ac", "turn on the garden light", "turn off the light in ravi's house", "call lighthouse", "call light 2 garden light", "call ravi", "call bedroom", "call fan shop", "rename my file to light", "rename light 7 to light 8",
            "remove the bedroom light", "forget the light", "delete the light photo", "remove everything from smart home", "remove bedroom light from my shopping list", "add light bulb to my shopping list", "add smart bulb to cart", "find my phone", "find my keys", "connect to wifi", "connect my phone", "find light songs", "what fans do in summer", "i am a big fan", "I am a fan of ravi", "fan following", "fan club", "light", "lights", "lights please", "fan", "pan card", "where is my pan card", "pan card on hai kya", "speed 3", "slow down", "light rain today", "is it light outside", "lights out",
            "turn on the smart watch", "connect smart watch", "find my smart tv remote", "a light breakfast", "light weight", "set light to blue", "lightning", "fan the flames", "open fan page", "lights camera action", "delhi ki traffic light", "set the fan to 300", "fan brightness 30", "bedroom light speed 3", "light ki speed kitni hai", "turn on the lamp post picture", "translate light to telugu", "light ante enti", "fan ko hindi mein kya kehte hain", "note light bill 500", "light bill 500 kharcha", "navigate to light house", "turn on the lights app", "లైట్ బిల్లు ఎంత", "లైట్ ఆఫ్ చెయ్యమని రవికి చెప్పు", "टॉर्च ऑन करो", "लाइट बिल कितना है", "रवि को बोलो लाइट बंद करो"};

    private static String said(String text, List<HomeDevice> saved) {
        VoiceCommand c = HomeWords.command(text, saved);
        if (c != null) assertEquals(text, VoiceCommand.Type.HOME_DEVICE, c.type);
        return c == null ? null : c.target + "|" + c.message;
    }

    private static int check(String[][] table, List<HomeDevice> saved, boolean works, List<String> wrong) {
        int n = 0;
        for (String[] row : table) for (int i = 1; i < row.length; i++, n++) {
            String got = said(row[i], saved), want = works ? row[0] : null;
            if (want == null ? got != null : !want.equals(got)) wrong.add("\n" + row[i] + " -> " + got + ", not " + want);
        }
        return n;
    }

    @Test public void ordersForTheHouse() {
        List<String> wrong = new ArrayList<>();
        int n = check(SWITCH, HOUSE, true, wrong) + check(LEVELS, HOUSE, true, wrong) + check(ASKED, HOUSE, true, wrong) + check(SETUP, HOUSE, true, wrong);
        assertTrue(wrong.toString(), wrong.isEmpty());
        assertTrue("only " + n, n >= 250);
        for (String[][] t : new String[][][]{SWITCH, LEVELS}) for (String[] row : t) { String order = row[0].substring(0, row[0].indexOf('|')); assertEquals(order, String.valueOf(HomeOrder.of(order))); }
    }

    @Test public void everythingElseIsLeftAlone() {
        List<String> wrong = new ArrayList<>();
        for (String t : OTHER) if (said(t, HOUSE) != null) wrong.add("\n" + t + " -> " + said(t, HOUSE));
        assertTrue(wrong.toString(), wrong.isEmpty());
        assertTrue("only " + OTHER.length, OTHER.length >= 200);
        for (String t : new String[]{null, "", " ", "jarvis", "%", "light %", "on", "పంఖా", "?!"}) assertNull(t, said(t, HOUSE));
    }

    @Test public void withNothingSavedOnlyFindAndList() {
        for (List<HomeDevice> none : Arrays.asList(Collections.<HomeDevice>emptyList(), null)) {
            List<String> wrong = new ArrayList<>();
            check(SETUP, none, true, wrong); check(SWITCH, none, false, wrong); check(LEVELS, none, false, wrong); check(ASKED, none, false, wrong);
            for (String t : OTHER) if (said(t, none) != null) wrong.add("\n" + t);
            assertTrue(wrong.toString(), wrong.isEmpty());
        }
    }

    @Test public void onlyWhatIsSaved() {
        List<HomeDevice> bulb = Collections.singletonList(d("light 1", "", HomeDevice.Kind.LIGHT));
        assertEquals("on|light", said("turn on the light", bulb));
        for (String t : new String[]{"turn on the geyser", "turn on the fan", "pan on karo", "fan speed 3", "turn off the tv", "turn off the light and the fan", "is the fan on", "turn on the bedroom light"}) assertNull(t, said(t, bulb));
        List<HomeDevice> night = Arrays.asList(bulb.get(0), d("night light", "bedroom", HomeDevice.Kind.LIGHT), d("fan 3", "", HomeDevice.Kind.FAN));
        assertEquals("on|night light", said("turn on night light", night));
        assertNull("the phone's own", said("turn on night light", Arrays.asList(bulb.get(0), d("night lamp", "", HomeDevice.Kind.LIGHT))));
        assertNull("the name of a fan, and no order", said("fan 3", night));
        assertEquals("off|fan 3", said("fan 3 off", night));
        assertEquals("speed:2|fan 3", said("fan 3 speed 2", night));
        List<HomeDevice> odd = Arrays.asList(d("wifi", "", HomeDevice.Kind.PLUG), d("alarm", "", HomeDevice.Kind.PLUG), d("phone light", "", HomeDevice.Kind.LIGHT), d("music lamp", "", HomeDevice.Kind.LIGHT), d("ravi", "", HomeDevice.Kind.LIGHT));
        for (String t : new String[]{"turn off wifi", "wifi band karo", "turn off the alarm", "phone light on", "call ravi now", "call ravi office"}) assertNull(t, said(t, odd));
        assertEquals("on|music lamp", said("turn on the music lamp", odd));
    }

    @Test public void fastEnoughForEverySentence() {
        List<String> all = new ArrayList<>(Arrays.asList(OTHER));
        for (String[][] t : new String[][][]{SWITCH, LEVELS, ASKED, SETUP}) for (String[] row : t) all.addAll(Arrays.asList(row).subList(1, row.length));
        for (int round = 0; round < 4; round++) for (String t : all) said(t, HOUSE);
        long start = System.nanoTime();
        for (int i = 0; i < 2000; i++) said(all.get(i % all.size()), HOUSE);
        long ms = (System.nanoTime() - start) / 1_000_000;
        assertTrue("2000 sentences took " + ms + " ms", ms < 1500);
        start = System.nanoTime();
        for (int i = 0; i < 20000; i++) said("what is the weather in hyderabad tomorrow", HOUSE);
        ms = (System.nanoTime() - start) / 1_000_000;
        assertTrue("a sentence about something else: " + ms + " ms for 20000", ms < 700);
    }
}
