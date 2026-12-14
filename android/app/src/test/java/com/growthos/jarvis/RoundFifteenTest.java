package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** Round 15: things on screen, quiet modes, calling back, GST, phone heat, and more Hindi and Telugu wordings. */
public class RoundFifteenTest {
    private static VoiceCommand p(String s) { return VoiceCommand.parse(s); }

    @Test
    public void linksNumbersAndCopyPasteOnScreenInHindiAndTelugu() {
        assertEquals("SHARE_LINK", p("is link ko ravi ko bhejo").type.name());
        assertEquals("ravi", p("is link ko ravi ko bhejo").target);
        for (String s : new String[] {"is number pe call karo", "ye number lagao", "ee number ki call cheyi"}) {
            assertEquals(s, "CALL", p(s).type.name());
            assertEquals(s, "this number", p(s).target);
        }
        assertEquals("ravi", p("ravi ki call cheyi").target);
        for (String s : new String[] {"ye number save karo", "is number ko save kar lo", "ee number save cheyi"}) {
            assertEquals(s, "save_number", p(s).target);
        }
        assertEquals("[copy this, open whatsapp, paste it]", MultiTask.parts("ye copy karke whatsapp mein paste karo").toString());
        assertEquals("[copy this, open whatsapp, paste it]", MultiTask.parts("idi copy chesi whatsapp lo paste cheyi").toString());
        assertEquals("[copy this, open whatsapp, paste it]", MultiTask.parts("copy this and paste it in whatsapp").toString());
    }

    @Test
    public void readingTheScreenTranslatingAndParkingInPlainWords() {
        for (String s : new String[] {"ye page padho", "ye padho", "screen padho", "ye kya likha hai", "what's written here", "what does this say"}) {
            assertEquals(s, "READ_SCREEN", p(s).type.name());
        }
        assertEquals("READ_NOTIFICATIONS", p("message padho").type.name());
        assertEquals("SCREEN_LOOK", p("is page ka summary do").type.name());
        assertTrue(p("isko hindi mein translate karo").target.contains("into Hindi"));
        assertEquals("i parked at level 2", p("i parked at level 2").message);
        assertEquals("i parked near gate 3", p("i've parked my car near gate 3").message);
        assertEquals("i parked at b2", p("gaadi b2 pe park ki hai").message);
        assertEquals("parked", p("gaadi kahan park ki thi").target);
        assertEquals("RECALL", p("where did i park").type.name());
    }

    @Test
    public void photosAnySongWifiSharingAndAlarmForMe() {
        assertEquals("selfie", p("selfie teesuko").target);
        assertEquals("photo", p("oka photo teeyi").target);
        assertEquals("photo", p("photo khincho").target);
        assertEquals("selfie", p("ek selfie le lo").target);
        assertEquals("play", p("edaina paata pettu").target);
        assertEquals("play", p("emaina song play cheyi").target);
        assertEquals("naatu naatu", p("naatu naatu paata pettu").message);
        for (String s : new String[] {"share wifi password", "show wifi qr code", "wifi password batao"}) {
            assertEquals(s, "SETTINGS", p(s).type.name());
            assertEquals(s, "wifi", p(s).target);
        }
        assertEquals("06:00", p("naaku 6 ki alarm pettu").target);
        assertEquals("REMINDER", p("naku 6 gurtu cheyi").type.name());
    }

    @Test
    public void meetingFocusAndBedtimeModesEndByThemselvesOrByWord() {
        for (String s : new String[] {"meeting mode", "turn on focus mode", "i'm in a meeting", "meeting mein hoon", "focus mode on karo", "nenu meeting lo unna"}) {
            assertEquals(s, "QUIET_FOR", p(s).type.name());
            assertEquals(s, "+60", p(s).message);
        }
        assertEquals("+120", p("i'm in a meeting for 2 hours").message);
        for (String s : new String[] {"turn off focus mode", "meeting mode off", "the meeting is over", "meeting khatam ho gayi", "focus mode band karo"}) {
            assertEquals(s, "DND", p(s).type.name());
            assertEquals(s, "off", p(s).target);
        }
        assertEquals("on", p("bedtime mode on").target);
        for (String s : new String[] {"i'm going to sleep", "sone ja raha hoon", "nenu padukuntunna"}) {
            assertEquals(s, "daily12:night", p(s).target);
        }
    }

    @Test
    public void callingBackInHindiAndTelugu() {
        for (String s : new String[] {"missed call wale ko call karo", "jisne abhi call kiya usko call karo", "last number pe call karo",
                "dobara call karo", "wapas call karo", "malli call cheyi", "missed call ki call cheyi"}) {
            assertEquals(s, "CALL_BACK", p(s).type.name());
        }
        assertEquals("ravi", p("ravi ko dobara call karo").target);
        assertEquals("ravi", p("ravi ki malli call cheyi").target);
        assertEquals("CALL", p("ravi ki malli call cheyi").type.name());
    }

    @Test
    public void gstSumsAddedOrTakenOutWithoutTheInternet() {
        for (String s : new String[] {"what's 18% gst on 5000", "18 percent gst on 5000", "5000 pe 18 gst", "5000 par 18 percent gst kitna hoga",
                "5,000 plus 18% gst", "5000 ki meeda 18 gst entha"}) {
            assertEquals(s, "moto14:gst", p(s).target);
            assertEquals(s, "add|5000|18", p(s).message);
        }
        for (String s : new String[] {"5900 including 18% gst", "5900 mein 18 gst kitna hai", "remove 18% gst from 5900"}) {
            assertEquals(s, "inc|5900|18", p(s).message);
        }
        assertEquals("add|1200|5", p("gst on 1200 at 5%").message);
        assertEquals("Boss, 18% GST on 5000 is 900, so the total is 5900.", Gst.answer("add|5000|18"));
        assertEquals("Boss, 5900 including 18% GST is 5000 plus 900 GST.", Gst.answer("inc|5900|18"));
        assertEquals("Boss, 28% GST on 999 is 279.72, so the total is 1278.72.", Gst.answer("add|999|28"));
        assertEquals(null, Gst.parse("what is gst"));
        assertEquals(null, Gst.parse("5000 pe 180 gst"));
    }

    @Test
    public void tipWithNoRateAndHindiBillSplit() {
        assertEquals("more:tip:10:1500", p("tip for 1500").target);
        assertEquals("more:split:1200:4", p("1200 ko 4 mein baanto").target);
        assertEquals("more:split:1200:3", p("1200 rupaye 3 mein baant do").target);
    }

    @Test
    public void phoneHeatQuestionsReadTheBatteryTemperature() {
        for (String s : new String[] {"is my phone hot", "phone temperature", "battery temperature", "battery health", "why is my phone so hot",
                "my phone is heating up", "phone garam ho raha hai", "phone heat avutundi"}) {
            assertEquals(s, "moto14:status", p(s).target);
            assertEquals(s, "heat", p(s).message);
        }
        assertEquals("BATTERY", p("battery kitni hai").type.name());
        assertEquals("Boss, the battery is 33 degrees, that's normal.", PhoneStatus14.heatWords(33.2, false));
        assertTrue(PhoneStatus14.heatWords(39.6, false).contains("40 degrees, a bit warm"));
        assertTrue(PhoneStatus14.heatWords(45, false).contains("hot. Let it cool"));
        assertTrue(PhoneStatus14.heatWords(30, true).contains("hot"));
        assertTrue(PhoneStatus14.heatWords(-100, false).contains("can't read"));
    }

    @Test
    public void searchingInShoppingAndSocialAppsInHindi() {
        assertEquals("myntra|t shirt", p("myntra pe t shirt dikhao").target + "|" + p("myntra pe t shirt dikhao").message);
        assertEquals("makemytrip|flight", p("makemytrip pe flight dhundo").target + "|" + p("makemytrip pe flight dhundo").message);
        assertEquals("instagram|ravi", p("instagram pe ravi ki profile kholo").target + "|" + p("instagram pe ravi ki profile kholo").message);
        assertEquals("SEARCH", p("blinkit pe milk dikhao").type.name());
    }

    @Test
    public void qrScanWithoutAnArticleAndEyeComfortMode() {
        for (String s : new String[] {"scan qr code", "scan barcode", "open qr code reader", "qr code scan karo"}) assertEquals(s, "qr", p(s).target);
        assertEquals("on", p("eye comfort on karo").message);
        assertEquals("night light", p("turn on eye protection mode").target);
        assertEquals("off", p("eye comfort off").message);
    }

    @Test
    public void dailyRemindersInHindiRepeatEveryDay() {
        assertEquals("daily 21:00|dawai", p("roz raat 9 baje dawai yaad dilana").target + "|" + p("roz raat 9 baje dawai yaad dilana").message);
        assertEquals("daily 07:00|walk", p("har din subah 7 baje walk ki yaad dilana").target + "|" + p("har din subah 7 baje walk ki yaad dilana").message);
        assertEquals("daily 18:00|gym", p("rozana sham 6 baje gym ke liye yaad dilana").target + "|" + p("rozana sham 6 baje gym ke liye yaad dilana").message);
        assertEquals("tomorrow 09:00", p("kal subah 9 baje meeting yaad dilana").target);
    }

    @Test
    public void teluguDailyRemindersAndCancellingAlarms() {
        assertEquals("daily 21:00|mandulu", p("roju raatri 9 ki mandulu ani gurtu cheyi").target + "|" + p("roju raatri 9 ki mandulu ani gurtu cheyi").message);
        assertEquals("daily 07:00|walk", p("prati roju udayam 7 ki walk ani gurtu cheyi").target + "|" + p("prati roju udayam 7 ki walk ani gurtu cheyi").message);
        assertEquals("daily 09:00", p("roju 9 ki gurtu cheyi mandulu").target);
        assertEquals("REMINDER_LIST", p("gurtulu chupinchu").type.name());
        assertEquals("all", p("alarms anni teeseyi").target);
        assertEquals("cancel:06:00", p("6 ki alarm teeseyi").target);
        assertEquals("cancel:06:00", p("udayam 6 ki alarm teeseyi").target);
        assertEquals("06:00", p("6 ki alarm pettu").target);
    }

    @Test
    public void sendingTheVideoOnScreenAndSkippingAheadOrBack() {
        assertEquals("SHARE_SCREEN|ravi", p("ye video ravi ko bhejo").type.name() + "|" + p("ye video ravi ko bhejo").target);
        assertEquals("ravi", p("is reel ko ravi ko bhejo").target);
        for (String s : new String[] {"video aage karo 10 second", "video aage karo", "10 seconds munduki", "video munduki jarupu", "skip forward", "fast forward this song"}) {
            assertEquals(s, "forward", p(s).target);
        }
        for (String s : new String[] {"video peeche karo", "venakki tippu", "10 seconds venakki", "skip back", "rewind the video", "go back the video"}) {
            assertEquals(s, "rewind", p(s).target);
        }
        assertEquals("BACK", p("venakki").type.name());
        assertEquals("BACK", p("go back").type.name());
    }

    @Test
    public void hindiCalendarEntriesEmailChecksAndJacketWeather() {
        assertEquals("tomorrow 15:00|Meeting", p("kal 3 baje meeting add karo").target + "|" + p("kal 3 baje meeting add karo").message);
        assertEquals("tomorrow 10:00|dentist", p("kal subah 10 baje dentist calendar mein daalo").target + "|" + p("kal subah 10 baje dentist calendar mein daalo").message);
        assertEquals("today 18:00|gym", p("aaj sham 6 baje gym add karo").target + "|" + p("aaj sham 6 baje gym add karo").message);
        assertEquals("list", p("mera email check karo").target);
        assertEquals("list", p("naya email aaya kya").target);
        assertEquals("MAIL|open:1", p("email padho").type.name() + "|" + p("email padho").target);
        assertEquals("WEATHER", p("do i need a jacket").type.name());
    }

    @Test
    public void weatherTimeCalendarAndDistanceInPlainHindiAndTelugu() {
        for (String s : new String[] {"mausam batao", "aaj ka weather batao", "weather kaisa hai", "weather batao", "weather cheppu"}) {
            assertEquals(s, "WEATHER|", p(s).type.name() + "|" + p(s).target); // "batao" is not a city
        }
        assertEquals("tomorrow", p("kal ka mausam batao").message);
        assertEquals("", p("weather kya hoga").target);
        assertEquals("delhi", p("delhi ka weather batao").target);
        assertEquals("mumbai", p("mumbai mein mausam kaisa hai").target);
        assertEquals("TIME", p("time cheppu").type.name());
        assertEquals("DATE", p("date cheppu").type.name());
        assertEquals("today", p("ivala na calendar lo emundi").target);
        assertEquals("tomorrow", p("repu naku em pani undi").target);
        assertEquals("list", p("kotha mail vachinda").target);
        assertEquals("dir:office", p("ikkadi nundi office entha dooram").target);
        assertEquals("tomorrow 15:00|Meeting", p("repu 3 ki meeting calendar lo pettu").target + "|" + p("repu 3 ki meeting calendar lo pettu").message);
    }

    @Test
    public void brightnessAndVolumeLevelsInPlainHindiAndTelugu() {
        assertEquals("BRIGHTNESS|set:50", p("brightness 50 percent karo").type.name() + "|" + p("brightness 50 percent karo").target);
        assertEquals("set:30", p("brightness ko 30 pe karo").target);
        assertEquals("set:50", p("brightness 50 cheyi").target);
        assertEquals("max", p("brightness full cheyi").target);
        assertEquals("VOLUME_SET|30", p("volume ko 30 pe karo").type.name() + "|" + p("volume ko 30 pe karo").target);
        assertEquals("40", p("awaaz 40 karo").target);
        assertEquals("up", p("screen bright karo").target);
        assertEquals("down", p("screen dim karo").target);
    }

    @Test
    public void teluguPutOnAndTakeOffSettings() {
        assertEquals("airplane mode|on", p("flight mode pettu").target + "|" + p("flight mode pettu").message);
        assertEquals("dark mode|on", p("dark mode pettu").target + "|" + p("dark mode pettu").message);
        assertEquals("battery saver|on", p("battery saver pettu").target + "|" + p("battery saver pettu").message);
        assertEquals("hotspot|off", p("hotspot teeseyi").target + "|" + p("hotspot teeseyi").message);
        assertEquals("bluetooth|off", p("bluetooth aapeyi").target + "|" + p("bluetooth aapeyi").message);
        assertEquals("DND", p("dnd pettu").type.name());
    }

    @Test
    public void wakeMeAndRemindMeAfterAWhileInTeluguAndHindi() {
        assertEquals("TIMER|1800", p("30 nimishala tarvata nannu lepu").type.name() + "|" + p("30 nimishala tarvata nannu lepu").target);
        assertEquals("3600", p("ganta tarvata lepu").target);
        assertEquals("7200", p("2 gantala tarvata lepu").target);
        assertEquals("3600", p("1 ghante baad uthana").target);
        assertEquals("1800", p("aadhe ghante baad uthana").target);
        assertEquals("1200", p("20 minute baad mujhe jaga dena").target);
        assertEquals("REMINDER|+600", p("10 nimishala tarvata gurtu cheyi").type.name() + "|" + p("10 nimishala tarvata gurtu cheyi").target);
        assertEquals("+3600", p("oka ganta tarvata gurtu cheyi").target);
        assertEquals("pani gurinchi", p("10 nimishala tarvata pani gurinchi gurtu cheyi").message);
    }

    @Test
    public void contactNumbersAreReadOutDigitByDigit() {
        assertEquals("moto14:num|ravi", p("what's ravi's number").target + "|" + p("what's ravi's number").message);
        assertEquals("ravi", p("show ravi's number").message);
        assertEquals("amma", p("amma ka mobile number kya hai").message);
        assertEquals("nanna", p("nanna phone number enti").message);
        assertEquals("amma", p("tell me the number of amma").message);
        assertTrue(!"moto14:num".equals(p("what's my number").target));
        assertTrue(!"moto14:num".equals(p("service center ka number do").target)); // still asks the AI
        assertEquals("9 8 7 6 5, 4 3 2 1 0", ContactNumber.digits("+91 98765 43210"));
        assertEquals("1 0 0", ContactNumber.digits("100"));
        assertEquals("not saved", ContactNumber.digits(""));
    }

    @Test
    public void keepTheScreenOnWhileReadingInEnglishHindiAndTelugu() {
        for (String s : new String[]{"keep the screen on", "keep screen awake while i read", "don't let the screen turn off",
                "screen on rakho", "screen band mat hone do", "screen on lo unchu"}) {
            assertEquals(s, "SCREEN_TIMEOUT|1800", p(s).type.name() + "|" + p(s).target);
        }
        assertEquals("120", p("screen off timer 2 minutes").target);
        assertEquals("60", p("lock screen after 1 minute").target);
    }

    @Test
    public void splitScreenRoutesTrafficAndNearbyPlacesInHindiAndTelugu() {
        assertEquals("split_screen", p("split screen karo").target);
        assertEquals("split_screen", p("screen ko do hisson mein baanto").target);
        assertEquals("NAVIGATE|home", p("ghar ka rasta dikhao").type.name() + "|" + p("ghar ka rasta dikhao").target);
        assertEquals("office", p("office jaane ka rasta batao").target);
        assertEquals("dir:home", p("ghar kitni der mein pahunchunga").target);
        assertEquals("dir:office", p("traffic kaisa hai office tak").target);
        assertEquals("dir:office", p("office tak traffic kaisa hai").target);
        assertEquals("MAP_SEARCH|hospital", p("dagarlo hospital ekkada undi").type.name() + "|" + p("dagarlo hospital ekkada undi").target);
        assertEquals("petrol bunk", p("ikkada daggara petrol bunk").target);
    }

    @Test
    public void sendingAContactsNumberToSomeoneSendsTheRealNumber() {
        assertEquals("moto14:numsend|ravi|amma", p("send ravi's number to amma").target + "|" + p("send ravi's number to amma").message);
        assertEquals("ravi|amma", p("share ravi's contact with amma").message);
        assertEquals("ravi|amma", p("ravi ka number amma ko bhejo").message);
        assertEquals("ravi|amma", p("ravi number amma ki pampu").message);
        assertEquals("moto14:num", p("send ravi's number to me").target);
        assertEquals("+91 98765 43210", ContactNumber.written("919876543210"));
        assertEquals("98765 43210", ContactNumber.written("9876543210"));
    }

    @Test
    public void questionsAboutThePhoneAreNeverCalls() {
        for (String s : new String[]{"phone kab tak chalega", "phone ki safai karo", "phone kaam nahi kar raha"}) {
            assertTrue(s, !"CALL".equals(p(s).type.name()));
        }
        assertEquals("CALL|ravi", p("phone ravi").type.name() + "|" + p("phone ravi").target);
        assertEquals("kiran", p("call kiran").target);
        assertEquals("BATTERY", p("phone kab tak chalega").type.name());
        assertEquals("BATTERY", p("charge entha sepu vastundi").type.name());
        assertEquals("SETTINGS|storage", p("junk files saaf karo").type.name() + "|" + p("junk files saaf karo").target);
        assertEquals("storage", p("phone ki safai karo").target);
        assertEquals("storage", p("memory full hai kya").target);
    }

    @Test
    public void callingASaidNumberOrOnSpeakerInHindiAndTelugu() {
        assertEquals("CALL|9876543210", p("9876543210 pe call karo").type.name() + "|" + p("9876543210 pe call karo").target);
        assertEquals("98765 43210", p("98765 43210 ko call karo").target);
        assertEquals("9876543210", p("9876543210 ki call cheyi").target);
        assertEquals("amma", p("speaker pe amma ko call karo").target);
        assertEquals("amma", p("speaker lo amma ki call cheyi").target);
    }

    @Test
    public void oneTimeActionsAWhileFromNowLikeASleepTimer() {
        assertEquals("AUTOMATION_SAVE|once:in:300|turn off the torch", p("after 5 minutes turn off the torch").type.name() + "|"
                + p("after 5 minutes turn off the torch").target + "|" + p("after 5 minutes turn off the torch").message);
        assertEquals("once:in:1800", p("in 30 minutes stop the music").target);
        assertEquals("once:in:600", p("turn off wifi after 10 minutes").target);
        assertEquals("once:in:300", p("5 minute baad torch band karo").target);
        assertEquals("once:in:600", p("10 nimishala tarvata torch aapu").target);
        assertEquals("once:in:3600", p("1 ghante baad gaana band karo").target);
        // Not for messages, reminders, alarms or calls: those keep their own meaning.
        assertEquals("SEND_LATER", p("after 10 minutes send a whatsapp message to ravi saying hi").type.name());
        assertEquals("REMINDER", p("call ravi in 10 minutes").type.name());
        assertEquals("TIMER", p("set an alarm in 10 minutes").type.name());
        assertEquals("SCREEN_TIMEOUT", p("lock screen after 1 minute").type.name());
        assertTrue(Automations.onceIn("after 2 days turn off wifi") == null);
        assertTrue(Automations.onceIn("in 30 hours turn off wifi") == null); // more than a day
        assertEquals("in 5 minutes", Automations.describe("once:in:300"));
        assertEquals("in 1 hour", Automations.describe("once:in:3600"));
        assertEquals("in 2 hours", Automations.describe("once:in:7200"));
    }

    @Test
    public void turnItOffLaterAfterTurningItOnInTheSameSentence() {
        assertEquals("[torch on karo, after 5 minutes turn off the torch]", MultiTask.parts("torch on karo aur 5 minute baad band karo").toString());
        assertEquals("[turn on the torch, after 5 minutes turn off the torch]", MultiTask.parts("turn on the torch and turn it off after 5 minutes").toString());
        assertEquals("[wifi on karo, after 1 hour turn off wifi]", MultiTask.parts("wifi on karo aur 1 ghante baad band karo").toString());
        assertEquals("[play music, after 30 minutes stop the music]", MultiTask.parts("play music and stop it after 30 minutes").toString());
    }

    @Test
    public void torchHeardAsTouchAndOtherMisheardCommandWords() {
        assertEquals("TORCH|on", p("turn on the touch").type.name() + "|" + p("turn on the touch").target);
        assertEquals("off", p("turn off touch light").target);
        assertEquals("on", p("touch on karo").target);
        assertEquals("bluetooth|on", p("blue tooth on").target + "|" + p("blue tooth on").message);
        assertEquals("down", p("volume dawn").target);
        assertEquals("down", p("brightness done").target);
        assertEquals("spotify", p("open spot if i").target);
        assertEquals("blue tooth is broken", p("send ravi a message saying blue tooth is broken").message); // a message keeps its words
    }

    @Test
    public void birthdaysAndAnniversariesAreRememberedInEnglishHindiAndTelugu() {
        for (String[] c : new String[][] {
                {"my birthday is on 5 march", "my birthday is 5 march"},
                {"my anniversary is june 12", "my anniversary is june 12"},
                {"mera birthday 5 march ko hai", "my birthday is 5 march"},
                {"meri anniversary 12 june ko hai", "my anniversary is 12 june"},
                {"naa birthday march 5", "my birthday is march 5"}}) {
            assertEquals(c[0], "REMEMBER", p(c[0]).type.name());
            assertEquals(c[0], c[1], p(c[0]).message);
        }
        assertEquals("my birthday", p("mera birthday kab hai").target);
        assertEquals("my birthday", p("naa birthday eppudu").target);
        assertEquals("amma birthday", p("amma birthday eppudu").target);
        assertEquals("UNKNOWN", p("my birthday is today").type.name()); // not a date, so nothing to save
    }

    @Test
    public void routinesWithHindiAndTeluguStepsAreSaved() {
        for (String[] c : new String[][] {
                {"jab main gaming bolu to dnd on karo aur bgmi kholo", "gaming", "dnd on karo | bgmi kholo"},
                {"jab main bolu gaming to dnd on karo aur bgmi kholo", "gaming", "dnd on karo | bgmi kholo"},
                {"when i say gaming, dnd on karo aur bgmi kholo", "gaming", "dnd on karo | bgmi kholo"},
                {"nenu gaming ante dnd on cheyi mariyu bgmi open cheyi", "gaming", "dnd on cheyi | bgmi open cheyi"}}) {
            VoiceCommand v = p(c[0]);
            assertEquals(c[0], "ROUTINE_SAVE|" + c[1] + "|" + c[2], v.type.name() + "|" + v.target + "|" + v.message);
        }
        assertEquals("DND", p("dnd on karo").type.name());
        assertEquals("OPEN_APP", p("bgmi kholo").type.name());
    }

    @Test
    public void teachingStartsInHindiAndTeluguToo() {
        for (String s : new String[] {"main tumhe kuch sikhata hoon", "tumhe ek nayi command sikhata hoon", "ye seekh lo", "kuch naya seekho",
                "neeku okati nerpista", "nenu neeku kotha command nerpistanu", "idi nerchuko"}) {
            Lessons.Talk t = Lessons.talk(s);
            assertTrue(s, t != null && t.ask == Lessons.Ask.TEACH && t.about.isEmpty());
        }
        assertEquals(null, Lessons.talk("mujhe cooking sikhao")); // asking to be taught is a question, not a lesson
    }

    @Test
    public void flippingTheRingingPhoneFaceDownSilencesIt() {
        FlipToSilence.Watch w = new FlipToSilence.Watch();
        assertEquals(false, w.feed(9.8f)); // face up on the table
        assertEquals(false, w.feed(-9.6f));
        assertEquals(false, w.feed(-9.7f));
        assertEquals(true, w.feed(-9.7f)); // face down for three readings: silence
        assertEquals(false, w.feed(-9.7f)); // only once
        FlipToSilence.Watch already = new FlipToSilence.Watch();
        for (int i = 0; i < 6; i++) assertEquals(false, already.feed(-9.7f)); // lying face down already: not a flip
        FlipToSilence.Watch shaky = new FlipToSilence.Watch();
        shaky.feed(5f); shaky.feed(-9f); shaky.feed(-9f); shaky.feed(-5f);
        assertEquals(false, shaky.feed(-9f)); // a half turn starts the count again
        assertEquals("INFO|moto14:flip|off", String.join("|", FlipToSilence.parse("turn off flip to silence")));
        assertEquals("on", FlipToSilence.parse("flip to mute on karo")[2]);
        assertEquals("moto14:flip", p("turn on flip to silence").target);
        assertEquals(null, FlipToSilence.parse("flip a coin"));
    }

    @Test
    public void readingSomeonesLastMessageIsNeverASend() {
        for (String s : new String[] {"read ravi's last whatsapp message", "read my last message from ravi", "what did ravi say on whatsapp",
                "ravi ka last message padho", "whatsapp pe ravi ka message padho", "whatsapp lo ravi message chaduvu", "whatsapp pe ravi ka last message padho"}) {
            VoiceCommand v = p(s);
            assertEquals(s, "MESSAGES_FROM|ravi", v.type.name() + "|" + v.target);
        }
        assertEquals("SEND_MESSAGE|ravi|hello", p("whatsapp ravi saying hello").type.name() + "|" + p("whatsapp ravi saying hello").target + "|" + p("whatsapp ravi saying hello").message);
        assertEquals("ravi", p("whatsapp pe ravi ko message karo ki main late hoon").target);
    }

    @Test
    public void bookingARideWithTheAppNamedFirstInHindiAndTelugu() {
        for (String[] c : new String[][] {{"uber book karo airport ke liye", "uber", "airport"}, {"rapido book karo", "rapido", ""},
                {"ola book karo", "ola", ""}, {"cab book karo station ke liye", "", "station"}, {"ola book cheyi office ki", "ola", "office"}}) {
            VoiceCommand v = p(c[0]);
            assertEquals(c[0], "RIDE|" + c[1] + "|" + c[2], v.type.name() + "|" + v.target + "|" + v.message);
        }
    }

    @Test
    public void switchingOffThePhoneIsNeverACallAndOtherEverydayPhoneWords() {
        for (String s : new String[] {"phone switch off karo", "phone off cheyi", "mobile switch off cheyi", "phone restart karo"})
            assertEquals(s, "PHONE_ACTION|power_menu", p(s).type.name() + "|" + p(s).target);
        for (String s : new String[] {"how much data did i use", "data usage", "aaj kitna data use hua", "data entha use ayyindi"})
            assertEquals(s, "SETTINGS|data usage", p(s).type.name() + "|" + p(s).target);
        assertEquals("gallery", p("gallery mein last photo dikhao").target);
        assertEquals("gallery", p("chivari photo chupinchu").target);
        assertEquals("RINGER|normal", p("general mode pe daalo").type.name() + "|" + p("general mode pe daalo").target);
        assertEquals("sound", p("ringtone badlo").target);
        assertEquals("hotspot", p("hotspot ka password kya hai").target);
        assertEquals("CALL", p("ravi ko call karo").type.name());
    }

    @Test
    public void sentencesAboutThePhoneAreNotCallsToSomeoneNamedLikeThem() {
        for (String s : new String[] {"phone ko update karo", "phone silent at 10 pm", "phone lock in 5 minutes", "phone pe"})
            assertTrue(s, !p(s).type.name().equals("CALL"));
        assertEquals("BATTERY", p("phone charging lo undha").type.name());
        assertEquals("speaker_on", p("phone speaker pe daalo").target);
        assertEquals("speaker_on", p("speaker on karo").target);
        assertEquals("CALL|ravi", p("phone ravi").type.name() + "|" + p("phone ravi").target);
        assertEquals("CALL|ravi", p("phone ravi on speaker").type.name() + "|" + p("phone ravi on speaker").target);
    }

    @Test
    public void oneTimeActionsAtAClockTime() {
        for (String[] c : new String[][] {{"turn on silent mode at 10 pm", "once:at:22:00"}, {"at 10 pm put the phone on silent", "once:at:22:00"},
                {"raat 10 baje phone silent karo", "once:at:22:00"}, {"at 11 turn on dnd", "once:at:11:00:either"}, {"lock the phone at 11:30 pm", "once:at:23:30"},
                {"subah 6 baje wifi on karo", "once:at:06:00"}, {"rathri 10 gantalaki dnd on cheyi", "once:at:22:00"}}) {
            VoiceCommand v = p(c[0]);
            assertEquals(c[0], "AUTOMATION_SAVE|" + c[1], v.type.name() + "|" + v.target);
        }
        assertEquals("ALARM", p("set an alarm at 6 am").type.name()); // alarms and reminders stay as they were
        assertEquals("REMINDER", p("remind me at 5 to call ravi").type.name());
        assertEquals("UNKNOWN", p("meet ravi at 5").type.name());
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.set(2026, 11, 14, 21, 0, 0); c.set(java.util.Calendar.MILLISECOND, 0);
        long nine = c.getTimeInMillis();
        assertEquals(2 * 3600_000L, Automations.atTime("11:00:either", nine) - nine); // at 9 PM, "at 11" is 11 PM tonight
        assertEquals(14 * 3600_000L, Automations.atTime("11:00", nine) - nine); // "at 11 am" is tomorrow
        assertTrue(Automations.describe("once:at:22:00").startsWith("at 10:00 PM"));
    }

    @Test
    public void messagesWithTheWordsSaidFirstInTeluguAndHindi() {
        for (String[] c : new String[][] {{"ela unnav ani ravi ki message pampu", "ravi", "ela unnav"},
                {"nenu vastunna ani amma ki message pettu", "amma", "nenu vastunna"},
                {"nenu late ga vastanu ani amma ki cheppu", "amma", "nenu late ga vastanu"},
                {"amma ki cheppu nenu late ga vastanu ani", "amma", "nenu late ga vastanu"},
                {"main late aaunga ye amma ko bolo", "amma", "main late aaunga"}}) {
            VoiceCommand v = p(c[0]);
            assertEquals(c[0], "SEND_MESSAGE|" + c[1] + "|" + c[2], v.type.name() + "|" + v.target + "|" + v.message);
        }
        assertEquals("hi", p("ravi ki hi ani message pampu").message);
    }

    @Test
    public void amIFreeReadsTheCalendarInEnglishHindiAndTelugu() {
        for (String s : new String[] {"am i free at 3", "am i free today", "do i have any meetings at 3", "aaj meri koi meeting hai kya", "ivvala naaku meetings unnaya"})
            assertEquals(s, "CALENDAR|today", p(s).type.name() + "|" + p(s).target);
        for (String s : new String[] {"am i free tomorrow", "do i have any meetings tomorrow", "kal main free hoon kya", "repu nenu free ga unnana"})
            assertEquals(s, "CALENDAR|tomorrow", p(s).type.name() + "|" + p(s).target);
    }

    @Test
    public void movingAnAlarmDeletesTheOldOneAndSetsTheNewOne() {
        assertEquals("[delete the 6 am alarm, set an alarm for 7 am]", MultiTask.parts("move my 6 am alarm to 7 am").toString());
        assertEquals("[delete the 6:30 alarm, set an alarm for 7]", MultiTask.parts("change the 6:30 alarm to 7").toString());
        assertEquals("[delete the 6 alarm, set an alarm for 6:30]", MultiTask.parts("change my alarm from 6 to 6:30").toString());
        assertEquals("[delete the 6 alarm, set an alarm for 7]", MultiTask.parts("6 baje ka alarm 7 baje kar do").toString());
        assertEquals("[delete the 6 alarm, set an alarm for 7]", MultiTask.parts("6 alarm ni 7 ki marchu").toString());
        assertEquals("ALARM_CONTROL|cancel:06:30", p("delete the 6:30 alarm").type.name() + "|" + p("delete the 6:30 alarm").target);
        assertEquals("[]", MultiTask.parts("move my alarm to 7").toString()); // which alarm? not guessed
    }

    @Test
    public void plainHindiForVolumeAndSpending() {
        assertEquals("up", p("thoda tez karo").target);
        assertEquals("up", p("aawaz thodi tez karo").target);
        assertEquals("down", p("thoda kam karo").target);
        assertEquals("max", p("full volume karo").target);
        for (String s : new String[] {"500 petrol pe kharch kiye", "maine 500 rupaye petrol pe kharch kiye"})
            assertEquals(s, "EXPENSE_ADD|500|petrol", p(s).type.name() + "|" + p(s).target + "|" + p(s).message);
        assertEquals("today", p("aaj maine kitna kharch kiya").target);
        assertEquals("week", p("is hafte kitna kharch hua").target);
        assertEquals("month", p("is mahine maine kitna kharch kiya").target);
    }

    @Test
    public void teluguWakeUpTimesLittleChangesAndWhatsAppCalls() {
        assertEquals("up", p("konchem volume penchu").target);
        assertEquals("BRIGHTNESS|down", p("screen brightness thagginchu").type.name() + "|" + p("screen brightness thagginchu").target);
        assertEquals("ALARM|06:00", p("repu poddunna 6 ki lepu").type.name() + "|" + p("repu poddunna 6 ki lepu").target);
        assertEquals("ALARM|22:00", p("ratri 10 ki nannu lepu").type.name() + "|" + p("ratri 10 ki nannu lepu").target);
        assertEquals("WHATSAPP_CALL|amma|video", p("whatsapp lo amma ki video call").type.name() + "|" + p("whatsapp lo amma ki video call").target + "|" + p("whatsapp lo amma ki video call").message);
        assertEquals("WHATSAPP_CALL|amma|voice", p("whatsapp lo amma ki call cheyi").type.name() + "|" + p("whatsapp lo amma ki call cheyi").target + "|" + p("whatsapp lo amma ki call cheyi").message);
        assertEquals("WHATSAPP_CALL|ravi|video", p("whatsapp pe ravi ko video call karo").type.name() + "|" + p("whatsapp pe ravi ko video call karo").target + "|" + p("whatsapp pe ravi ko video call karo").message);
        assertEquals("ravi|hi", p("whatsapp lo ravi ki hi pampu").target + "|" + p("whatsapp lo ravi ki hi pampu").message);
    }

    @Test
    public void theNthOneOnScreenAndTypingInTheSearchBarInHindiAndTelugu() {
        assertEquals("PLAY_ITEM|2", p("dusra wala kholo").type.name() + "|" + p("dusra wala kholo").target);
        assertEquals("PLAY_ITEM|3", p("teesra wala chalao").type.name() + "|" + p("teesra wala chalao").target);
        assertEquals("PLAY_ITEM|2", p("rendodi play cheyi").type.name() + "|" + p("rendodi play cheyi").target);
        assertEquals("1|video", p("pehla video chalao").target + "|" + p("pehla video chalao").message);
        assertEquals("TYPE_IN|search|biryani", p("search bar mein biryani likho").type.name() + "|" + p("search bar mein biryani likho").target + "|" + p("search bar mein biryani likho").message);
        assertEquals("shoes", p("search mein shoes type karo").message);
    }

    @Test
    public void tellSomeoneAFewWordsWithBoloAtTheEnd() {
        assertEquals("SEND_MESSAGE|ravi|hi", p("ravi ko hi bolo").type.name() + "|" + p("ravi ko hi bolo").target + "|" + p("ravi ko hi bolo").message);
        assertEquals("good night", p("amma ko good night bol do").message);
        assertEquals("ravi|hi", p("whatsapp pe ravi ko hi bolo").target + "|" + p("whatsapp pe ravi ko hi bolo").message);
        assertEquals("main aa raha hoon", p("ravi ko bolo ki main aa raha hoon").message);
        for (String s : new String[] {"sabko good morning bolo", "phone ko silent bolo", "ravi ko call karke bolo"})
            assertTrue(s, !p(s).type.name().equals("SEND_MESSAGE"));
    }

    @Test
    public void pickingUpARingingPhoneLyingFaceUpStopsTheRinging() {
        assertEquals("moto14:lift", p("turn off pick up to stop ringing").target);
        assertEquals("off", p("turn off pick up to stop ringing").message);
        assertEquals("on", p("lift to silence on").message);
        assertEquals("off", p("pick up to stop ringing off karo").message);
        assertEquals(VoiceCommand.Type.CALL_CONTROL, p("pick up the call").type);
        FlipToSilence.Lift l = new FlipToSilence.Lift();
        assertTrue(!l.feed(0.1f, 0.2f, 9.8f) && !l.feed(0.1f, 0.1f, 9.8f) && !l.feed(0.0f, 0.2f, 9.7f)); // lying flat
        assertTrue(!l.feed(0.5f, 5f, 6.5f)); // one tilted reading is not enough
        assertTrue(l.feed(0.5f, 6f, 5.5f)); // picked up
        assertTrue(!l.feed(0.5f, 6f, 5.5f)); // only once
        FlipToSilence.Lift buzzing = new FlipToSilence.Lift(); // lying on a table, shaken by its own vibration: not a pick-up
        assertTrue(!buzzing.feed(0f, 0f, 9.8f) && !buzzing.feed(0.2f, 0.1f, 9.8f) && !buzzing.feed(0f, 0.3f, 9.7f));
        for (int i = 0; i < 10; i++) assertTrue(!buzzing.feed(i % 2 == 0 ? 1.4f : -1.2f, i % 2 == 0 ? 1.1f : -1.3f, i % 2 == 0 ? 6.5f : 12.5f));
        FlipToSilence.Lift pocket = new FlipToSilence.Lift(); // never lay flat: walking around with it is not a pick-up
        for (int i = 0; i < 10; i++) assertTrue(!pocket.feed(3f, 7f, 5f));
    }

    @Test
    public void songsAskedForAfterOpeningAMusicAppPlayThereAndReelsInHindi() {
        assertEquals(java.util.Arrays.asList("spotify kholo", "spotify pe arijit ke gaane lagao"), MultiTask.parts("spotify kholo aur arijit ke gaane lagao"));
        assertEquals(java.util.Arrays.asList("open spotify", "play believer on spotify"), MultiTask.parts("open spotify and play believer"));
        assertEquals(java.util.Arrays.asList("spotify open", "spotify lo telugu songs pettu"), MultiTask.parts("spotify open chesi telugu songs pettu"));
        assertEquals(java.util.Arrays.asList("youtube kholo", "arijit ke gaane lagao"), MultiTask.parts("youtube kholo aur arijit ke gaane lagao"));
        assertEquals(java.util.Arrays.asList("open spotify", "play the first one"), MultiTask.parts("open spotify and play the first one"));
        assertEquals("instagram reels", p("reels dikhao").target);
        assertEquals("instagram reels", p("instagram pe reels dikhao").target);
        assertEquals("youtube shorts", p("shorts chalao").target);
        assertEquals(2, MultiTask.parts("instagram kholo aur reels dikhao").size());
    }

    @Test
    public void chopTwiceForTheTorchIsOffUntilTurnedOnAndNeedsTwoRealChops() {
        assertEquals("moto14:chop", p("turn on chop for torch").target);
        assertEquals("on", p("chop chop torch on karo").message);
        assertEquals("off", p("fast flashlight off").message);
        assertEquals(VoiceCommand.Type.UNKNOWN, p("chop the onions").type);
        assertEquals(VoiceCommand.Type.TORCH, p("turn on torch").type);
        ChopTorch.Chops c = new ChopTorch.Chops();
        assertTrue(!c.feed(9.8f, 0) && !c.feed(30f, 100) && !c.feed(9f, 200)); // one chop
        assertTrue(c.feed(31f, 450)); // the second, in time: torch
        assertTrue(!c.feed(9f, 500) && !c.feed(30f, 700) && !c.feed(9f, 800) && !c.feed(30f, 1000)); // resting after the change
        ChopTorch.Chops walk = new ChopTorch.Chops(); // walking and bumps stay well under a chop
        for (int i = 0; i < 50; i++) assertTrue(!walk.feed(i % 2 == 0 ? 18f : 6f, i * 150L));
        ChopTorch.Chops slow = new ChopTorch.Chops(); // two chops far apart are not a chop chop
        assertTrue(!slow.feed(30f, 0) && !slow.feed(9f, 100) && !slow.feed(30f, 2000));
        ChopTorch.Chops held = new ChopTorch.Chops(); // one long shake is one chop
        assertTrue(!held.feed(30f, 0) && !held.feed(30f, 200) && !held.feed(30f, 400));
    }

    @Test
    public void twistTwiceForTheCameraIsOffUntilTurnedOnAndNeedsABackAndForthTwist() {
        assertEquals("moto14:twist", p("turn on twist for camera").target);
        assertEquals("on", p("twist twist camera on karo").message);
        assertEquals("off", p("turn off quick capture").message);
        assertEquals(VoiceCommand.Type.UNKNOWN, p("twist the cap").type);
        TwistCamera.Twists t = new TwistCamera.Twists();
        assertTrue(!t.feed(0.2f, 0) && !t.feed(7f, 100) && !t.feed(-1f, 200) && !t.feed(-7f, 300) && !t.feed(1f, 400));
        assertTrue(t.feed(7.5f, 500)); // out, back, out: the camera opens
        assertTrue(!t.feed(-1f, 600) && !t.feed(-7f, 700) && !t.feed(1f, 800) && !t.feed(7f, 900) && !t.feed(0f, 1000) && !t.feed(-7f, 1100)); // resting
        TwistCamera.Twists sameWay = new TwistCamera.Twists(); // turning the same way again and again (spinning it) is not a twist
        for (int i = 0; i < 10; i++) assertTrue(!sameWay.feed(i % 2 == 0 ? 7f : 0.5f, i * 100L));
        TwistCamera.Twists slow = new TwistCamera.Twists(); // too slow: back and forth over seconds
        assertTrue(!slow.feed(7f, 0) && !slow.feed(0f, 100) && !slow.feed(-7f, 900) && !slow.feed(0f, 1000) && !slow.feed(7f, 2500));
        TwistCamera.Twists walk = new TwistCamera.Twists(); // walking turns the phone only gently
        for (int i = 0; i < 40; i++) assertTrue(!walk.feed(i % 2 == 0 ? 3f : -3f, i * 150L));
    }

    @Test
    public void whichMotorolaGesturesAreOnIsOneShortAnswer() {
        for (String w : new String[]{"which gestures are on", "show motorola features", "what are the moto actions", "gestures dikhao", "motorola features enti"})
            assertEquals(w, "moto14:gestures", p(w).target);
        assertEquals(VoiceCommand.Type.OPEN_APP, p("open moto app").type);
    }

    @Test
    public void isBluetoothOrLocationOnAndWhereAmIInHindiAndTelugu() {
        for (String w : new String[]{"is bluetooth on", "is my bluetooth on", "bluetooth on hai kya", "bluetooth unda"}) assertEquals(w, "bluetooth", p(w).message);
        for (String w : new String[]{"is location on", "is gps on", "location on hai kya", "gps on lo unda"}) assertEquals(w, "location", p(w).message);
        assertEquals(VoiceCommand.Type.TOGGLE, p("turn on bluetooth").type);
        assertEquals("Boss, Bluetooth is on.", PhoneStatus14.onOffWords("Bluetooth", true));
        assertTrue(PhoneStatus14.onOffWords("Location", false).contains("turn on location"));
        for (String w : new String[]{"main kahan hoon", "abhi main kahan hoon", "nenu ekkada unnanu", "ippudu nenu ekkada unnanu"}) assertEquals(w, VoiceCommand.Type.MAP_SEARCH, p(w).type);
    }

    @Test
    public void aCabWithNoPlaceSaidOpensTheCabApp() {
        for (String w : new String[]{"book a cab", "book an auto", "get me a cab", "i need a cab", "cab book karo", "auto bulao", "auto pilu"}) {
            assertEquals(w, VoiceCommand.Type.RIDE, p(w).type);
            assertEquals(w, "", p(w).message);
        }
        assertEquals("airport", p("book a cab to airport").message);
    }

    @Test
    public void politeKarDenaIsTheSameJobAsKarDoButAMessagesWordsStay() {
        assertEquals(VoiceCommand.Type.RINGER, p("silent kar dena").type);
        assertEquals(VoiceCommand.Type.TORCH, p("torch on kar dena").type);
        assertEquals(VoiceCommand.Type.CALL, p("ravi ko call kar dena").type);
        assertEquals(VoiceCommand.Type.OPEN_APP, p("youtube khol dena").type);
        assertEquals(VoiceCommand.Type.AUTOMATION_SAVE, p("10 baje silent kar dena").type);
        VoiceCommand m = p("amma ko message kar dena ki main aa raha hoon");
        assertEquals(VoiceCommand.Type.SEND_MESSAGE, m.type);
        assertEquals("main aa raha hoon", m.message);
        assertEquals("paise bhej dena", p("ravi ko bolo ki paise bhej dena").message);
        assertEquals("call kar dena", p("send ravi a message saying call kar dena").message);
    }

    @Test
    public void friendlyWordsLikeYaarNaAndRaAddNothingToTheJobButStayInMessages() {
        assertEquals(VoiceCommand.Type.TORCH, p("torch on karo yaar").type);
        assertEquals("youtube", p("youtube kholo na").target);
        assertEquals("off", p("wifi band kar do bhai").message);
        assertEquals(VoiceCommand.Type.TORCH, p("light veyyi ra").type);
        assertEquals("youtube", p("youtube open cheyyi raa").target);
        assertEquals(VoiceCommand.Type.VOLUME, p("zara volume badhao").type);
        assertEquals("aa jao na", p("send ravi a message saying aa jao na").message);
        assertEquals("jaldi aao na", p("ravi ko bolo ki jaldi aao na").message);
    }

    @Test
    public void theWayHomeInTelugu() {
        for (String w : new String[]{"intiki dari chupinchu", "intiki navigate cheyi", "intiki route", "maa intiki dari chupinchu"}) {
            assertEquals(w, VoiceCommand.Type.NAVIGATE, p(w).type);
            assertEquals(w, "home", p(w).target);
        }
    }

    @Test
    public void movingTheAlarmWithNoOldTimeMovesTheNextAlarm() {
        assertEquals("move my 6:30 am alarm to 7", Voice13.moveNextAlarm("move my alarm to 7", "6:30 am"));
        assertEquals("move my 6:30 am alarm to 7", Voice13.moveNextAlarm("mera alarm 7 baje kar do", "6:30 am"));
        assertEquals("move my 6:30 am alarm to 7", Voice13.moveNextAlarm("alarm ni 7 ki marchu", "6:30 am"));
        assertEquals("move my alarm to 7", Voice13.moveNextAlarm("move my alarm to 7", null)); // no alarm on the phone: nothing to move
        assertEquals("set my alarm to 7", Voice13.moveNextAlarm("set my alarm to 7", "6:30 am"));
        assertEquals(java.util.Arrays.asList("delete the 6:30 am alarm", "set an alarm for 7"), MultiTask.parts(Voice13.moveNextAlarm("change my alarm to 7", "6:30 am")));
        assertEquals("cancel:06:30", p("delete the 6:30 am alarm").target);
    }

    @Test
    public void aJobSaidAfterPhirInAMessageIsItsOwnJobAndScreenshotsAreShared() {
        assertEquals(java.util.Arrays.asList("ravi ko message karo ki main late hoon", "amma ko call karo"),
                MultiTask.parts("ravi ko message karo ki main late hoon aur phir amma ko call karo"));
        assertEquals(0, MultiTask.parts("ravi ko bolo ki main late hoon aur phir ghar aaunga").size()); // all one message
        assertEquals(0, MultiTask.parts("ravi ko message karo ki main aa raha hoon aur khana lao").size());
        for (String w : new String[]{"take a screenshot and share it on whatsapp", "screenshot leke whatsapp pe bhejo", "screenshot teesi share cheyi"})
            assertEquals(w, VoiceCommand.Type.SHARE_SCREEN, p(w).type);
        assertEquals("ravi", p("take a screenshot and send it to ravi").target);
    }

    @Test
    public void whoCalledLastAndTheListOfRecentCalls() {
        for (String w : new String[]{"who called me last", "last call kisne kiya", "last call kiska tha", "chivari call evaridi"})
            assertEquals(w, VoiceCommand.Type.MISSED_CALLS, p(w).type);
        assertEquals("call log", p("recent calls dikhao").target);
        assertEquals("call log", p("call log open karo").target);
    }

    @Test
    public void whatSomeoneWroteLastInHindiAndTelugu() {
        for (String w : new String[]{"ravi ka last message kya tha", "ravi last message enti", "ravi message enti"}) {
            assertEquals(w, VoiceCommand.Type.MESSAGES_FROM, p(w).type);
            assertEquals(w, "ravi", p(w).target);
        }
        assertEquals("ravi kumar", p("ravi kumar last message enti").target);
        assertTrue(p("naa last message enti").type != VoiceCommand.Type.MESSAGES_FROM);
    }

    @Test
    public void aOneTimeTeluguReminderForTomorrowAndClearingAllRemindersInHindi() {
        VoiceCommand c = p("repu 7 ki gym ki vellali ani gurtu cheyi");
        assertEquals(VoiceCommand.Type.REMINDER_PLAN, c.type);
        assertTrue(c.target, c.target.startsWith("tomorrow"));
        assertEquals("gym ki vellali", c.message);
        assertEquals("tomorrow 07:00", p("repu poddunna 7 am ki walk ani gurtu cheyi").target);
        assertEquals("walk", p("repu poddunna 7 am ki walk ani gurtu cheyi").message);
        assertEquals("tomorrow 21:00", p("repu raatri 9 ki amma ki call cheyali ani gurtu cheyi").target);
        for (String w : new String[]{"saare reminders hatao", "sab reminders delete karo", "anni reminders teeseyi"}) {
            assertEquals(w, VoiceCommand.Type.REMINDER_DELETE, p(w).type);
            assertEquals(w, "all", p(w).message);
        }
    }

    @Test
    public void silentModeOffAndTheNextMeetingInHindiAndTelugu() {
        for (String w : new String[]{"silent mode off karo", "silent hatao", "vibrate mode off cheyi", "ringer normal karo"}) {
            assertEquals(w, VoiceCommand.Type.RINGER, p(w).type);
            assertEquals(w, "normal", p(w).target);
        }
        assertEquals("silent", p("silent mode on karo").target);
        assertEquals("vibrate", p("vibrate mode on karo").target);
        for (String w : new String[]{"agli meeting kab hai", "naa next meeting eppudu"}) {
            assertEquals(w, VoiceCommand.Type.CALENDAR, p(w).type);
            assertEquals(w, "next", p(w).target);
        }
        assertEquals("today", p("ivala plan enti").target);
        assertEquals("tomorrow", p("repu plan enti").target);
        assertEquals("tomorrow", p("kal ka plan batao").target);
    }

    @Test
    public void screenTimeoutInHindiAndTeluguAndAThreeFingerScreenshot() {
        assertEquals("300", p("screen timeout 5 minutes karo").target);
        assertEquals("120", p("screen timeout 2 nimishalu pettu").target);
        assertEquals(VoiceCommand.Type.SCREEN_TIMEOUT, p("timeout 2 minute rakho").type);
        assertEquals(VoiceCommand.Type.SCREENSHOT, p("take a three finger screenshot").type);
    }

    @Test
    public void aBareAlarmTimerOrReminderInHindiOrTeluguAsksForTheTime() {
        assertEquals(AskMissing.Kind.ALARM, AskMissing.bare("alarm pettu"));
        assertEquals(AskMissing.Kind.ALARM, AskMissing.bare("alarm laga dena"));
        assertEquals(AskMissing.Kind.TIMER, AskMissing.bare("timer pettu"));
        assertEquals(AskMissing.Kind.REMINDER, AskMissing.bare("gurtu cheyi"));
        assertNull(AskMissing.bare("alarm pettu 6 ki"));
        assertEquals("06:00", p(AskMissing.complete(AskMissing.Kind.ALARM, "6 ki")).target);
        VoiceCommand r = p(AskMissing.complete(AskMissing.Kind.REMINDER, "repu 7 ki gym ani"));
        assertEquals(VoiceCommand.Type.REMINDER_PLAN, r.type);
        assertEquals("gym", r.message);
    }

    @Test
    public void aRideHomeAndACabToAPlaceInHindi() {
        for (String w : new String[]{"i need a ride home", "get me a cab home", "ghar ke liye cab book karo", "ghar jaane ke liye cab book karo"}) {
            assertEquals(w, VoiceCommand.Type.RIDE, p(w).type);
            assertEquals(w, "home", p(w).message);
        }
        assertEquals("station", p("station tak auto bulao").message);
        assertEquals("airport", p("airport ke liye taxi mangao").message);
    }

    @Test
    public void aCallAskedOnSpeakerIsPlacedAndThenPutOnSpeaker() {
        for (String w : new String[]{"amma ko speaker pe call karo", "amma ki speaker lo call cheyi", "speaker pe amma ko call karo", "call amma on speaker", "call amma and put it on speaker"}) {
            assertEquals(w, VoiceCommand.Type.CALL, p(w).type);
            assertEquals(w, "amma", p(w).target);
            assertTrue(w, SpeakerAfterCall.asked(w));
        }
        for (String w : new String[]{"call amma", "amma ko call karo", "connect my bluetooth speaker", "speaker volume badhao"}) assertTrue(w, !SpeakerAfterCall.asked(w));
    }

    @Test
    public void replyMissedCallsAndUnreadMessagesInHindiAndTelugu() {
        VoiceCommand r = p("ravi ko reply karo ki ok");
        assertEquals(VoiceCommand.Type.SEND_MESSAGE, r.type);
        assertEquals("ravi", r.target);
        assertEquals("ok", r.message);
        assertEquals("main aa raha hoon", p("ravi kumar ko reply bhejo ki main aa raha hoon").message);
        assertEquals("ok", p("ravi ki reply ivvu ok ani").message);
        for (String w : new String[]{"koi missed call aaya", "missed calls unnaya", "kitne missed calls hain"}) assertEquals(w, VoiceCommand.Type.MISSED_CALLS, p(w).type);
        for (String w : new String[]{"kitne unread messages hain", "how many unread messages"}) assertEquals(w, VoiceCommand.Type.READ_NOTIFICATIONS, p(w).type);
    }

    @Test
    public void aTeluguWhatsAppMessageLeavesOutAniAndTagguLowersTheVolume() {
        for (String w : new String[]{"whatsapp lo amma ki hi ani pampu", "whatsapp lo amma ki message pampu hi ani", "amma ki hi ani pampu"}) {
            assertEquals(w, VoiceCommand.Type.SEND_MESSAGE, p(w).type);
            assertEquals(w, "amma", p(w).target);
            assertEquals(w, "hi", p(w).message);
        }
        assertEquals("down", p("volume taggu").target);
        assertEquals("down", p("sound taggu").target);
        assertEquals("down", p("brightness taggu").target);
    }

    @Test
    public void storageLeftAskedInHindiAndTelugu() {
        for (String w : new String[]{"phone ki memory kitni bachi hai", "storage kitna hai", "storage entha undi", "phone lo storage entha migilindi", "how much space is left on my phone", "storage left"}) {
            assertEquals(w, VoiceCommand.Type.INFO, p(w).type);
            assertEquals(w, "storage", p(w).target);
        }
        assertEquals("ram", p("ram kitni free hai").message);
    }

    @Test
    public void aPhotoOrVideoAskedForIsPickedInTheChatNotSentAsAWord() {
        for (String w : new String[]{"ravi ki photo pampu", "ravi ki last photo pampu", "ravi ki video pampu", "ravi ko video bhejo", "send a video to ravi", "send ravi a photo"}) {
            assertEquals(w, VoiceCommand.Type.OPEN_CHAT, p(w).type);
            assertEquals(w, "ravi", p(w).target);
            assertEquals(w, "photo", p(w).message);
        }
        assertEquals("document", p("ravi ki file pampu").message);
        assertEquals("location", p("send amma my location").message);
        assertEquals(VoiceCommand.Type.SHARE_SCREEN, p("ravi ki screenshot pampu").type);
        assertEquals("photo baagundi", p("ravi ki photo baagundi ani pampu").message);
    }

    @Test
    public void aTeluguCallThenAMessageJoinedByChesiIsTwoJobs() {
        assertEquals(java.util.Arrays.asList("amma ki call cheyi", "ravi ki hi ani pampu"), MultiTask.parts("amma ki call chesi ravi ki hi ani pampu"));
        assertEquals(java.util.Arrays.asList("amma ki call cheyi", "ravi ki hi ani pampu"), MultiTask.parts("amma ki call chesi tarvata ravi ki hi ani pampu"));
        assertEquals(VoiceCommand.Type.CALL, p("amma ki call cheyi").type);
        assertEquals(java.util.Arrays.asList("torch on", "alarm 6 ki pettu"), MultiTask.parts("torch on chesi alarm 6 ki pettu"));
    }

    @Test
    public void stickersLinksContactsAndThisAreSharedNotTextedAsWords() {
        for (String w : new String[]{"ravi ko sticker bhejo", "ravi ki sticker pampu", "ravi ko gif bhejo"}) assertEquals(w, "sticker", p(w).message);
        assertEquals("contact", p("ravi ko contact bhejo").message);
        for (String w : new String[]{"ravi ko link bhejo", "ravi ki link pampu"}) assertEquals(w, VoiceCommand.Type.SHARE_LINK, p(w).type);
        for (String w : new String[]{"ravi ko ye bhejo", "ravi ki idi pampu", "ravi ko yeh wala bhejo"}) assertEquals(w, VoiceCommand.Type.SHARE_SCREEN, p(w).type);
        for (String w : new String[]{"ravi ko amma ka number bhejo", "ravi ki amma number pampu"}) assertEquals(w, "amma|ravi", p(w).message);
        assertEquals("good morning", p("ravi ko good morning bhejo").message);
        assertEquals("good morning", p("ravi ki good morning pampu").message);
    }

    @Test
    public void sendRaviAPhotoOrThisWithThePersonFirst() {
        for (String w : new String[]{"text ravi the photo", "message ravi a photo", "whatsapp ravi a photo"}) {
            assertEquals(w, VoiceCommand.Type.OPEN_CHAT, p(w).type);
            assertEquals(w, "photo", p(w).message);
        }
        assertEquals("sticker", p("send ravi a sticker").message);
        assertEquals("voice", p("send ravi a voice note").message);
        for (String w : new String[]{"send ravi this", "send ravi the screenshot", "send ravi this photo"}) assertEquals(w, VoiceCommand.Type.SHARE_SCREEN, p(w).type);
    }

    @Test
    public void drivingModeReadsNewMessagesAloud() {
        for (String w : new String[]{"turn on driving mode", "i am driving", "start driving mode", "driving mode on karo", "main gaadi chala raha hoon", "nenu drive chestunna"}) {
            assertEquals(w, VoiceCommand.Type.INFO, p(w).type);
            assertEquals(w, "voice13:aloud_on", p(w).target);
        }
        for (String w : new String[]{"turn off driving mode", "driving mode off karo", "i'm done driving"}) assertEquals(w, "voice13:aloud_off", p(w).target);
    }

    @Test public void flipForDoNotDisturbTurnsOnAndOffByVoiceAndByLayingThePhoneDown() {
        for (String on : new String[]{"turn on flip for dnd", "enable flip to do not disturb", "flip for dnd on karo", "turn on face down for dnd"})
            assertEquals(on, "moto14:flipdnd|on", p(on).target + "|" + p(on).message);
        assertEquals("moto14:flipdnd|off", p("turn off flip for do not disturb").target + "|" + p("turn off flip for do not disturb").message);
        assertEquals("moto14:flipdnd|off", p("flip for dnd band karo").target + "|" + p("flip for dnd band karo").message);
        assertNull(FlipForDnd.parse("flip a coin"));
        FlipForDnd.Flips f = new FlipForDnd.Flips();
        assertEquals(0, f.feed(-9.6f, 0));
        assertEquals(0, f.feed(-9.6f, 1500)); // turned over in the hand: not yet
        assertEquals(1, f.feed(-9.7f, 2100)); // lying face down: Do Not Disturb on
        assertEquals(0, f.feed(-9.7f, 5000)); // only once
        assertEquals(0, f.feed(2f, 6000));
        assertEquals(-1, f.feed(5f, 6800)); // picked up: off again
        assertEquals(0, f.feed(9.8f, 9000));
        FlipForDnd.Flips g = new FlipForDnd.Flips();
        g.feed(-9.6f, 0); assertEquals(0, g.feed(-1f, 1900)); assertEquals(0, g.feed(-9.6f, 2100)); // lifted before 2 s: starts over
    }

    @Test public void aScreenshotSentToSomeoneAndNotificationsSilencedInHindiAndTelugu() {
        for (String x : new String[]{"screenshot chesi ravi ki pampu", "screenshot lekar ravi ko bhejo", "ek screenshot le ke ravi ko bhejo"})
            assertEquals(x, "SHARE_SCREEN|ravi", p(x).type + "|" + p(x).target);
        for (String x : new String[]{"notification band karo", "notifications off karo", "turn off all notifications"})
            assertEquals(x, "DND|on", p(x).type + "|" + p(x).target);
        assertEquals("DND|off", p("notifications on karo").type + "|" + p("notifications on karo").target);
        assertEquals("READ_NOTIFICATIONS", String.valueOf(p("read my notifications").type));
    }

    @Test public void shareMyLocationWithNobodyNamedAsksWhoThenSendsIt() {
        for (String x : new String[]{"share my location", "send my live location", "location bhejo", "mera location bhejo", "naa location pampu", "location share karo"}) {
            assertEquals(x, VoiceCommand.Type.UNKNOWN, p(x).type);
            assertEquals(x, AskMissing.Kind.LOCATION, AskMissing.bare(x));
        }
        assertEquals("send my location to ravi", AskMissing.complete(AskMissing.Kind.LOCATION, "Ravi"));
        assertEquals("send my location to amma", AskMissing.complete(AskMissing.Kind.LOCATION, "amma ko"));
        assertEquals("send my location to ravi kumar", AskMissing.complete(AskMissing.Kind.LOCATION, "to ravi kumar"));
        assertNull(AskMissing.complete(AskMissing.Kind.LOCATION, "nobody"));
        assertNull(AskMissing.complete(AskMissing.Kind.LOCATION, "i don't know who should get it"));
        assertEquals("OPEN_CHAT|ravi|location", p("send my location to ravi").type + "|" + p("send my location to ravi").target + "|" + p("send my location to ravi").message);
        assertNull(AskMissing.bare("share my location with ravi"));
    }

    @Test public void yeMessageBhejoKiAndEeMessagePampuAniSendTheWordsAfterIt() {
        assertEquals("SEND_MESSAGE|ravi|aa jao", p("ravi ko ye message bhejo ki aa jao").type + "|" + p("ravi ko ye message bhejo ki aa jao").target + "|" + p("ravi ko ye message bhejo ki aa jao").message);
        assertEquals("amma|main late hoon", p("amma ko ek message bhejo ki main late hoon").target + "|" + p("amma ko ek message bhejo ki main late hoon").message);
        assertEquals("ravi|aa jao", p("ravi ki ee message pampu aa jao ani").target + "|" + p("ravi ki ee message pampu aa jao ani").message);
    }

    @Test public void aSongAskedForRightAfterOpeningYouTubePlaysThereNotAsAnAppName() {
        assertEquals("[youtube kholo, youtube pe kesariya chalao]", String.valueOf(MultiTask.parts("youtube kholo aur kesariya chalao")));
        assertEquals("[youtube open, youtube lo kesariya pettu]", String.valueOf(MultiTask.parts("youtube open chesi kesariya pettu")));
        assertEquals("[spotify open, spotify lo believer pettu]", String.valueOf(MultiTask.parts("spotify open chesi believer pettu")));
        assertEquals("[youtube kholo, torch on karo]", String.valueOf(MultiTask.parts("youtube kholo aur torch on karo")));
        assertEquals("SEARCH|youtube|kesariya", p("youtube pe kesariya chalao").type + "|" + p("youtube pe kesariya chalao").target + "|" + p("youtube pe kesariya chalao").message);
    }

    @Test public void aNamedEmojiIsSentAsTheEmojiAndANamelessOneIsNotGuessed() {
        for (String x : new String[]{"send ravi a heart emoji", "ravi ko heart emoji bhejo", "ravi ki heart emoji pampu", "send a heart emoji to ravi"})
            assertEquals(x, "SEND_MESSAGE|ravi|\u2764\uFE0F", p(x).type + "|" + p(x).target + "|" + p(x).message);
        assertEquals("\uD83D\uDC4D", p("ravi ko thumbs up emoji bhejo").message);
        assertEquals("\uD83D\uDE4F", p("amma ko namaste emoji bhejo").message);
        for (String x : new String[]{"ravi ki emoji pampu", "ravi ko emoji bhejo", "send an emoji to ravi"})
            assertEquals(x, VoiceCommand.Type.UNKNOWN, p(x).type);
    }

    @Test public void aJokeIsToldAtOnceWithoutTheInternetAndDoesNotRepeatTooSoon() {
        for (String x : new String[]{"tell me a joke", "ek joke sunao", "oka joke cheppu", "another joke", "make me laugh"})
            assertEquals(x, "moto14:joke", p(x).target);
        java.util.Set<String> heard = new java.util.HashSet<>();
        for (int i = 0; i < Jokes.count(); i++) assertTrue(heard.add(Jokes.next()));
        assertNull(Jokes.parse("send a joke to ravi"));
    }

    @Test public void liveNumbersLikeTheScoreOrGoldRateComeFromAGoogleSearch() {
        assertEquals("SEARCH|cricket score today", p("cricket score batao").type + "|" + p("cricket score batao").message);
        assertEquals("cricket score today", p("what's the cricket score").message);
        assertEquals("dollar rate today", p("dollar ka rate kya hai").message);
        assertEquals("gold rate today", p("sone ka bhav kya hai").message);
        assertEquals("gold rate today", p("bangaram rate entha").message);
        assertEquals("petrol price today", p("petrol price entha").message);
        assertEquals("PHONE_ACTION|power_menu", p("restart karo").type + "|" + p("restart karo").target);
        assertEquals("moto14:catchup", p("mere paas kitne messages hain").target);
    }

    @Test public void aNoteWithNothingToWriteAsksWhatNeverSavesTheWordBanao() {
        for (String x : new String[]{"note banao", "ek note banao", "take a note", "make a note", "note likho", "oka note raasko"}) {
            assertEquals(x, VoiceCommand.Type.UNKNOWN, p(x).type);
            assertEquals(x, AskMissing.Kind.NOTE, AskMissing.bare(x));
        }
        String whole = AskMissing.complete(AskMissing.Kind.NOTE, "doodh lana hai");
        assertEquals("NOTE|doodh lana hai", p(whole).type + "|" + p(whole).message);
        assertNull(AskMissing.complete(AskMissing.Kind.NOTE, "rehne do"));
        assertEquals("buy milk", p("take a note buy milk").message);
        assertEquals("doodh lana hai", p("note likho doodh lana hai").message);
    }

    @Test public void phoneRingKaroFindsThePhoneAndWifiPasswordOpensWifiSettings() {
        for (String x : new String[]{"phone ring karo", "mera phone dhundo", "naa phone ekkada undi"})
            assertEquals(x, VoiceCommand.Type.FIND_PHONE, p(x).type);
        for (String x : new String[]{"wifi password kya hai", "wifi ka password batao"})
            assertEquals(x, "SETTINGS|wifi", p(x).type + "|" + p(x).target);
        assertEquals(VoiceCommand.Type.RECALL, p("what's my wifi password").type);
    }

    @Test public void hindiRemindersToCallBirthdaysThingsToKeepAndEarphones() {
        assertEquals("REMINDER|+300|call ravi", p("ravi ko 5 minute baad call karna yaad dilana").type + "|" + p("ravi ko 5 minute baad call karna yaad dilana").target + "|" + p("ravi ko 5 minute baad call karna yaad dilana").message);
        assertEquals("+7200|message ravi", p("ravi ko 2 ghante baad message karna yaad dilana").target + "|" + p("ravi ko 2 ghante baad message karna yaad dilana").message);
        assertEquals("tomorrow 08:00|call amma", p("kal subah amma ko call karne ka reminder").target + "|" + p("kal subah amma ko call karne ka reminder").message);
        assertEquals("RECALL|ravi's birthday", p("ravi ka birthday kab hai").type + "|" + p("ravi ka birthday kab hai").target);
        assertEquals("RECALL|my birthday", p("mera birthday kab hai").type + "|" + p("mera birthday kab hai").target);
        assertEquals("ravi's birthday is 5 june", p("ravi ka birthday 5 june hai yaad rakhna").message);
        assertEquals("my locker code is 1234", p("mera locker code 1234 yaad rakhna").message);
        assertEquals("VOLUME|down", p("gaana thoda dheere").type + "|" + p("gaana thoda dheere").target);
        assertEquals("whatsapp status", p("whatsapp pe status dekho").target);
        assertEquals("CONNECT|earphones", p("earphones connect karo").type + "|" + p("earphones connect karo").message);
    }
}
