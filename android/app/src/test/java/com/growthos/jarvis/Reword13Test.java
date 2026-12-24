package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import org.junit.Test;

/** Fresh everyday Telugu, Hinglish and Indian English commands ({@link Reword13}). */
public class Reword13Test {
    private static void is(String said, VoiceCommand.Type type, String target, String message) {
        VoiceCommand v = VoiceCommand.parse(said);
        assertEquals(said, type, v.type);
        if (target != null) assertEquals(said, target, v.target);
        if (message != null) assertEquals(said, message, v.message);
    }

    @Test public void noMeansNothingIsDone() {
        for (String t : new String[]{"wifi band mat karo", "wifi off cheyyaku", "don't turn off wifi", "amma ki call cheyyaku", "ravi ko abhi call mat karna", "alarm pettaku", "gaana mat badlo", "don't call amma"})
            is(t, VoiceCommand.Type.CANCEL, null, null);
        assertNotEquals(VoiceCommand.Type.SEND_MESSAGE, VoiceCommand.parse("ravi ko message mat bhejo").type);
        // Telling somebody not to is a message.
        is("ravi ko bolo call mat karna", VoiceCommand.Type.SEND_MESSAGE, "ravi", "call mat karna");
        is("ravi ki cheppu call cheyyaku ani", VoiceCommand.Type.SEND_MESSAGE, "ravi", "call cheyyaku");
    }

    @Test public void theRightPerson() {
        is("ravi kaadu priya ki call chey", VoiceCommand.Type.CALL, "priya", null);
        is("ravi nahi priya ko call karo", VoiceCommand.Type.CALL, "priya", null);
        is("ravi ki vaddu priya ki message pettu hi ani", VoiceCommand.Type.SEND_MESSAGE, "priya", "hi");
        assertEquals("call amma and message amma saying i am late", Reword13.callAndTell("call amma and tell her i am late"));
        VoiceCommand reply = VoiceCommand.parse("reply ravi ok");
        assertEquals("ravi", Reword13.replyTo("reply ravi ok", reply, "ravi"::equals).target);
        assertEquals(VoiceCommand.Type.REPLY, Reword13.replyTo("reply ravi ok", reply, n -> false).type);
        assertEquals(Arrays.asList("ravi ko thank you bolo", "priya ko sorry bolo"), Reword13.jobs("ravi ko thank you bolo aur priya ko sorry bolo"));
    }

    @Test public void laterIsNotNow() {
        is("10 minute baad ravi ko call karna", VoiceCommand.Type.REMINDER, null, "call ravi");
        is("repu 9 ki ravi ki call chey", VoiceCommand.Type.REMINDER_PLAN, null, "call ravi");
        for (String t : new String[]{"ravi ko 1 ghante baad hi bhejna", "ravi ki 5 nimishallo hi pampu", "sayantram ravi ki hi pampu", "shaam ko ravi ko hi bhej dena"}) is(t, VoiceCommand.Type.SEND_LATER, "ravi", "hi");
        // The time is in the words.
        assertNotEquals(VoiceCommand.Type.SEND_LATER, VoiceCommand.parse("ravi ki 10 nimishallo vastunna ani pampu").type);
        is("roz 9 baje ravi ko good morning bhejo", VoiceCommand.Type.SEND_LATER, "ravi", "good morning");
        is("message family group at 8 pm dinner is ready", VoiceCommand.Type.SEND_LATER, "family group", "dinner is ready");
    }

    @Test public void heardALittleWrong() {
        for (String t : new String[]{"ravi ki call che", "ravi ki phone chai", "ravi ko kaal karo", "ravi ki cal chey", "ravi ki call chesthava"}) is(t, VoiceCommand.Type.CALL, "ravi", null);
        is("sade paanch baje alarm lagao", VoiceCommand.Type.ALARM, "05:30", null);
        is("sawa saat baje alarm lagao", VoiceCommand.Type.ALARM, "07:15", null);
        is("yedu mupavu ki alarm pettu", VoiceCommand.Type.ALARM, "07:45", null);
        assertNull(Reword13.quarters("7 baje alarm lagao"));
    }

    @Test public void words() {
        is("message ravi saying 5 baje aaja", VoiceCommand.Type.SEND_MESSAGE, "ravi", "5 baje aaja");
        is("ravi ko pucho kab aa raha hai", VoiceCommand.Type.SEND_MESSAGE, "ravi", "kab aa raha hai");
        is("main late ho jaunga mummy ko bata do", VoiceCommand.Type.SEND_MESSAGE, "mummy", "main late ho jaunga");
        is("papa ko paise bhej do", VoiceCommand.Type.MONEY, "papa", null);
        is("shopping list lo paalu guddlu bread add chey", VoiceCommand.Type.LIST_ADD, "shopping", "paalu | guddlu | bread");
        is("shopping list lo toor dal add chey", VoiceCommand.Type.LIST_ADD, "shopping", "toor dal");
    }

    @Test public void alarmsAndReminders() {
        is("repu 5 ki levali", VoiceCommand.Type.ALARM, "05:00", null);
        is("mujhe kal 5 baje uthna hai", VoiceCommand.Type.ALARM, "05:00", null);
        is("prathi somavaram gym gurthu chey", VoiceCommand.Type.REMINDER_PLAN, "weekly:1 09:00", "gym");
        is("prathi nela 5 na rent gurthu chey", VoiceCommand.Type.REMINDER_PLAN, "monthly:5 09:00", "rent");
        assertTrue(VoiceCommand.parse("2 gantalaki okasari neellu gurthu chey").target.contains("2 hours"));
        is("shaam ko doodh lana yaad dilana", VoiceCommand.Type.REMINDER, "18:00", "doodh lana");
    }

    @Test public void notThatOne() {
        assertEquals("remind me to call ravi", Reword13.asks("abhi nahi baad mein ravi ko call karna"));
        assertEquals("remind me to call ravi", Reword13.asks("ippudu kaadu taruvata ravi ki call chey"));
        assertEquals("delete alarm", Reword13.asks("repu alarm vaddu"));
        assertEquals("ravi ko call karo", Reword13.asks("ravi ko call karo"));
        for (String t : new String[]{"ravi ko kuch mat bhejo", "reply mat karo", "call uthana mat", "call ethaku", "don't answer the call", "mat bhejo"}) is(t, VoiceCommand.Type.CANCEL, null, null);
        is("video call kaadu normal call ravi ki", VoiceCommand.Type.CALL, "ravi", null);
        is("ravi ko message likho lekin bhejna mat", VoiceCommand.Type.OPEN_CHAT, "ravi", null);
        is("battery 20 ho to bata dena", VoiceCommand.Type.BATTERY_ALERT, "down:20", null);
        is("reply chey vastunna ani", VoiceCommand.Type.REPLY, null, "vastunna");
    }

    /** Telugu joins "ki" to the name, and says the hour as a word. */
    @Test public void asTeluguIsWritten() {
        is("raviki vastanu ani message pettu", VoiceCommand.Type.SEND_MESSAGE, "ravi", "vastanu");
        is("రవికి ఐదు నిమిషాల్లో వస్తాను అని మెసేజ్ పెట్టు", VoiceCommand.Type.SEND_MESSAGE, "ravi", "ఐదు నిమిషాల్లో వస్తాను");
        is("రేపు ఉదయం ఆరు గంటలకు అలారం పెట్టు", VoiceCommand.Type.ALARM, "06:00", null);
        VoiceCommand v = VoiceCommand.parse("రవికి రేపు ఉదయం తొమ్మిది గంటలకు గుడ్ మార్నింగ్ పంపు");
        assertEquals("ravi|గుడ్ మార్నింగ్|tomorrow 09:00", v.target + "|" + v.message + "|" + v.when);
        assertNull(Reword13.nameKi("repu 9 gantalaki intiki vellali"));
        assertNull(Reword13.numbers("ravi ki call chey"));
    }

    @Test public void aWishWaitsForItsTime() {
        for (String t : new String[]{"ravi ko 9 baje good morning bhejna", "ravi ki 9 ki good morning pampu", "ravi ko nau baje good morning bhej do"}) is(t, VoiceCommand.Type.SEND_LATER, "ravi", "good morning");
        assertTrue(VoiceCommand.parse("kal ravi ko 9 baje good morning bhejna").when.startsWith("tomorrow"));
        is("ravi ki 9 ki meeting undi ani pampu", VoiceCommand.Type.SEND_MESSAGE, "ravi", "9 ki meeting undi");
    }

    @Test public void moneyTimersAndThings() {
        is("gantannara timer pettu", VoiceCommand.Type.TIMER, "5400", null);
        is("dhai ghante baad jagana", VoiceCommand.Type.TIMER, "9000", null);
        is("auto ki 80 ichanu", VoiceCommand.Type.EXPENSE_ADD, "80", "auto");
        is("ravi naaku 500 ivvali", VoiceCommand.Type.INFO, "moto14:life", "owed|lent|ravi|500.0");
        is("ravi 500 ichesadu", VoiceCommand.Type.INFO, "moto14:life", "owed|theypaid|ravi|500.0");
        is("naa bike number gurthu pettuko ts09 1234", VoiceCommand.Type.REMEMBER, null, "my bike number is ts09 1234");
        is("naa bike number enti", VoiceCommand.Type.RECALL, "bike number", null);
        is("10 nimishallo gas off cheyyamani gurthu chey", VoiceCommand.Type.REMINDER, "+600", null);
    }

    @Test public void theTimeIsNotLost() {
        assertEquals("send happy birthday to ravi tomorrow", Reword13.asks("wish ravi happy birthday tomorrow")); // then asks the time
        VoiceCommand v = VoiceCommand.parse("message ravi on sunday morning that we will meet");
        assertTrue(v.when, v.when.startsWith("date:") || v.when.startsWith("today") || v.when.startsWith("tomorrow"));
        assertEquals("we will meet", v.message);
        assertEquals(java.time.DayOfWeek.SUNDAY, java.time.Instant.ofEpochMilli(ScheduledMessages.at(v.when, System.currentTimeMillis())).atZone(java.time.ZoneId.systemDefault()).getDayOfWeek());
        is("remind me tomorrow morning 7 to call plumber", VoiceCommand.Type.REMINDER_PLAN, "tomorrow 07:00", "call plumber");
        is("roju ratri 9 ki mandulu vesukovali ani gurthu chey", VoiceCommand.Type.REMINDER_PLAN, "daily 21:00", "mandulu vesukovali");
        is("రోజూ రాత్రి తొమ్మిది గంటలకు మందులు వేసుకోవాలని గుర్తు చెయ్యి", VoiceCommand.Type.REMINDER_PLAN, "daily 21:00", null);
        is("సాయంత్రం ఆరు గంటలకు పాలు తేవాలని గుర్తు చెయ్యి", VoiceCommand.Type.REMINDER, "18:00", "పాలు తేవాలని");
        is("పొద్దున్నే ఐదున్నరకి అలారం పెట్టు", VoiceCommand.Type.ALARM, "05:30", null);
        is("ravi ko shaam 5 baje bolna meeting cancel hai", VoiceCommand.Type.SEND_LATER, "ravi", "meeting cancel hai");
        is("ratri 10 ki silent lo pettu", VoiceCommand.Type.AUTOMATION_SAVE, "once:at:22:00", null);
    }

    @Test public void amountsAndQuestions() {
        is("పెట్రోల్ కి ఐదు వందలు ఖర్చు అయ్యింది", VoiceCommand.Type.EXPENSE_ADD, "500", "petrol");
        is("पेट्रोल पर पांच सौ खर्च हुए", VoiceCommand.Type.EXPENSE_ADD, "500", "petrol");
        assertNull(Reword13.numbers("do sau pachas"));
        is("रवि से पूछो कहां हो", VoiceCommand.Type.SEND_MESSAGE, "ravi", "कहां हो");
        is("ravini ekkada unnavo adugu", VoiceCommand.Type.SEND_MESSAGE, "ravi", "ekkada unnavo");
    }

    @Test public void indianEnglish() {
        is("drop ravi a message saying i am leaving", VoiceCommand.Type.SEND_MESSAGE, "ravi", "i am leaving");
        is("close the wifi", VoiceCommand.Type.TOGGLE, "wifi", "off");
        is("play one good song", VoiceCommand.Type.MEDIA, "play", null);
        is("i have to give ravi 500", VoiceCommand.Type.INFO, "moto14:life", "owed|borrowed|ravi|500.0");
    }

    @Test public void theVerbFirst() {
        is("pampu ravi ki hi ani", VoiceCommand.Type.SEND_MESSAGE, "ravi", "hi");
        is("hi pampu ravi ki", VoiceCommand.Type.SEND_MESSAGE, "ravi", "hi");
        is("cheppu ravi ki nenu vastunna ani", VoiceCommand.Type.SEND_MESSAGE, "ravi", "nenu vastunna");
        is("kholo whatsapp", VoiceCommand.Type.OPEN_APP, "whatsapp", null);
        is("band karo gaana", VoiceCommand.Type.MEDIA, "pause", null);
        is("mujhe alarm chahiye 6 baje", VoiceCommand.Type.ALARM, "06:00", null);
    }

    @Test public void nobodyIsCalled() {
        is("ring volume penchu", VoiceCommand.Type.STREAM_VOLUME, "ring:up", null);
        is("cancel call", VoiceCommand.Type.CALL_CONTROL, "end", null);
        VoiceCommand c = VoiceCommand.parse("ravi call");
        assertEquals(VoiceCommand.Type.CALL, Reword13.replyTo("ravi call", c, "ravi"::equals).type);
        assertEquals(VoiceCommand.Type.UNKNOWN, Reword13.replyTo("ravi call", c, n -> false).type);
    }

    private static void reads(String said, String type, String target, String message) {
        VoiceCommand c = VoiceCommand.parse(said);
        assertEquals(said, type + "|" + target + "|" + message, c.type + "|" + c.target + "|" + c.message);
    }

    @Test public void everydaySecondRound() {
        reads("timer 10 minutes pettu", "TIMER", "600", "");
        reads("bees minute baad jagana", "TIMER", "1200", "");
        reads("subah saadhe paanch ka alarm", "ALARM", "05:30", "");
        reads("flight mode se nikalo", "TOGGLE", "airplane mode", "off");
        reads("repu doctor appointment 4 ki undi gurthu chey", "REMINDER_PLAN", "tomorrow 16:00", "doctor appointment");
        reads("pressure cooker 10 minute baad band karna yaad dila", "REMINDER", "+600", "pressure cooker band karna");
        reads("song 30 minutes tarvata aapu", "AUTOMATION_SAVE", "once:in:1800", "stop the music");
        reads("ravi 300 wapas kar diya", "INFO", "moto14:life", "owed|theypaid|ravi|300.0");
        reads("petrol 500 ka dala", "EXPENSE_ADD", "500", "petrol");
        reads("hyderabad to vijayawada entha dooram", "MAP_SEARCH", "dir:vijayawada from hyderabad", "");
        reads("naa keys table meeda unnayi", "REMEMBER", "", "my keys is table meeda");
        reads("naa tala noppi ga undi", "UNKNOWN", "naa tala noppi ga undi", "");
        reads("nearest atm chupinchu", "MAP_SEARCH", "atm", "");
    }

    @Test public void monthEndIsTheLastDay() {
        java.time.LocalDate feb = java.time.LocalDate.of(2027, 2, 3);
        assertEquals("remind me on the 28th to rent", Reword13.monthEnd("month end ki rent gurthu chey", feb));
        assertEquals("remind me on the 28th to pay rent", Reword13.monthEnd("remind me at the end of the month to pay rent", feb));
        assertEquals("remind me on the 31st to rent", Reword13.monthEnd("mahine ke end mein rent yaad dilana", feb.minusMonths(1)));
        assertEquals(null, Reword13.monthEnd("remind me every month end to pay rent", feb));
    }

    @Test public void twoPeopleAreAskedAbout() {
        assertEquals("call", Reword13.asks("ravi ya priya ko call karo"));
        assertEquals("call", Reword13.asks("call ravi or priya"));
        assertEquals("move my 6 alarm to 7", Reword13.asks("alarm ni 6 nunchi 7 ki marchu"));
    }

    @Test public void bossIsAPersonToo() {
        reads("boss ki call chey", "CALL", "boss", "");
        reads("boss ko bolo main late aaunga", "SEND_MESSAGE", "boss", "main late aaunga");
        reads("boss ki message pettu leave kavali ani", "SEND_MESSAGE", "boss", "leave kavali");
        reads("boss torch on chey", "TORCH", "on", "");
        reads("boss ravi ki call chey", "CALL", "ravi", "");
        reads("anna torch veyyi", "TORCH", "on", "");
        reads("anna ki call chey", "CALL", "anna", "");
    }

    @Test public void hoursJoinedToKi() {
        VoiceCommand c = VoiceCommand.parse("రవికి రేపు ఉదయం తొమ్మిదికి గుడ్ మార్నింగ్ పంపు"); // went out at once
        assertEquals(VoiceCommand.Type.SEND_LATER, c.type);
        assertEquals("tomorrow 09:00", c.when);
        reads("రాత్రి తొమ్మిదింటికి మందులు గుర్తు చెయ్", "REMINDER", "21:00", "మందులు");
        reads("aarintiki alarm pettu", "ALARM", "06:00", "");
        reads("ravi ki aarintiki vasthanu ani cheppu", "SEND_MESSAGE", "ravi", "aarintiki vasthanu"); // their own words
        reads("raviki aidondalu ichchanu", "EXPENSE_ADD", "500", "ravi");
    }

    @Test public void helpAndMoney() {
        reads("kaapadandi", "INFO", "moto14:sos", "112");
        reads("google pay se ravi ko 100 bhejo", "MONEY", "ravi", "100"); // refused, never a web search
        reads("spelling of necessary cheppu", "SPELL", "necessary", "");
        reads("ravi whatsapp chat kholo", "OPEN_CHAT", "ravi", "");
    }

    @Test public void minutesBeforeSomething() {
        reads("naku 5 ki meeting undi 10 minutes mundu gurthu chey", "REMINDER", "16:50", "meeting"); // was set for 5
        reads("remind me 10 minutes before my 5 pm meeting", "REMINDER", "16:50", "meeting");
        reads("kal 11 baje meeting hai 15 minute pehle yaad dilana", "REMINDER_PLAN", "tomorrow 10:45", "meeting");
        reads("paanch baje meeting hai das minute pehle yaad dilana", "REMINDER", "16:50", "meeting");
        assertEquals("remind me at 11:50 am to lunch", Reword13.before("12 ki lunch undi 10 minutes mundu gurthu chey"));
    }

    @Test public void messagesAndCallsThirdRound() {
        reads("ravi ki message chesi repu meeting undi ani cheppu", "SEND_MESSAGE", "ravi", "repu meeting undi");
        reads("amma nanna iddariki message pettu vastunna ani", "SEND_MESSAGE", "amma and nanna", "vastunna");
        reads("telegram pe ravi ko hi bhejo", "SEND_MESSAGE", "ravi on telegram", "hi"); // said to be impossible, not sent on WhatsApp
        assertTrue(PeopleActions.OTHER_CHAT_APP.matcher("ravi on telegram").matches());
        assertFalse(PeopleActions.OTHER_CHAT_APP.matcher("ravi on time").matches());
        assertEquals("send the same to ravi", Reword13.asks("ravi ki malli adhe message pampu"));
        assertEquals(VoiceCommand.Type.REMINDER, VoiceCommand.parse("ravi ki 6 ki call chey").type);
        reads("phone model enti", "INFO", "moto14:status", "model"); // called "model enti"
        reads("battery full hone par batana", "BATTERY_ALERT", "up:100", "");
        reads("battery 20 kante takkuva ayithe cheppu", "BATTERY_ALERT", "down:20", "");
        reads("prathi roju ratri 10 ki phone silent chey", "AUTOMATION_SAVE", "time:daily 22:00", "phone silent chey");
    }

    @Test public void aReasonAroundTheJob() {
        reads("exam undi repu 5 ki lepu", "ALARM", "05:00", "");
        reads("train 6 ki undi 4 ki lepu", "ALARM", "04:00", "");
        reads("awaaz badhao sunai nahi de raha", "VOLUME", "up", "");
        reads("sound penchu vinapadatledu", "VOLUME", "up", "");
        reads("wifi off chey battery takkuva undi", "TOGGLE", "wifi", "off"); // read the battery out
        reads("naa battery entha undi", "BATTERY", "", "");
        reads("jab main ghar pe hoon wifi on karo", "UNKNOWN", "jab main ghar pe hoon wifi on karo", ""); // a condition, not a reason
    }

    @Test public void speechSlips() {
        reads("elarm lagao 6 baje", "ALARM", "06:00", "");
        reads("teemer pettu 5 minutes", "TIMER", "300", "");
        reads("walyum badhao", "VOLUME", "up", "");
        reads("bye fye off karo", "TOGGLE", "wifi", "off");
        reads("blutooth band karo", "TOGGLE", "bluetooth", "off"); // looked for an app called blutooth
        reads("torch veyyara", "TORCH", "on", "");
        reads("ravi ko coal karo", "CALL", "ravi", "");
        reads("remaind me tomorrow 9 to pay bill", "REMINDER_PLAN", "tomorrow 09:00", "pay bill");
    }

    @Test public void ordinaryTalkDoesNothing() {
        for (String t : new String[]{"phone gir gaya", "phone kinda padindi", "phone kotthadi konali", "call vachindi", "call kat gaya", "call pe hoon", "phone fell down", "message vachindi",
                "open ho gaya", "close ayyinda", "play avvatledu", "search chesava", "ravi ki call chesanu", "wifi raavatledu", "call waiting on chey"})
            assertEquals(t, VoiceCommand.Type.UNKNOWN, VoiceCommand.parse(t).type);
        reads("phone ravi ki", "CALL", "ravi", "");
        reads("play tum hi ho", "SEARCH", "youtube", "tum hi ho");
        reads("play kya hua tera wada", "SEARCH", "youtube", "kya hua tera wada");
        java.util.List<AppMatcher.App> apps = Arrays.asList(new AppMatcher.App("Swiggy", "in.swiggy.android"), new AppMatcher.App("Camera", "camera"));
        assertNull(AppMatcher.bareName("save ho gaya", apps)); // opened Swiggy
        assertNull(AppMatcher.bareName("come here", apps)); // opened the camera
        assertEquals("Swiggy", AppMatcher.bareName("swigi", apps).label);
    }

    @Test public void withoutTellingHim() {
        reads("priya ki cheppakunda ravi ki message pettu nenu vasthunna ani", "SEND_MESSAGE", "ravi", "nenu vasthunna"); // went to Priya
        reads("ravi ki kakunda priya ki call chey", "CALL", "priya", "");
        reads("don't call ravi call priya", "CALL", "priya", "");
        reads("torch on chey vaddu", "CANCEL", "", "");
        reads("alarm 6 ki kaadu 7 ki pettu", "ALARM", "07:00", "");
        reads("timer 5 kaadu 10 minutes", "TIMER", "600", "");
    }

    @Test public void midnightIsNotNoon() {
        reads("ratri 12 ki lepu", "ALARM", "00:00", "");
        VoiceCommand c = VoiceCommand.parse("ratri 12 ki ravi ki happy birthday pampu"); // was noon
        assertEquals(VoiceCommand.Type.SEND_LATER, c.type);
        assertEquals("today 00:00", c.when);
    }

    @Test public void aDateIsNobody() {
        assertEquals("send happy new year to ravi on january 1", Reword13.asks("january 1 ki happy new year ravi ki pampu"));
        assertEquals("send happy new year to ravi on new year", Reword13.asks("new year ki ravi ki happy new year pampu"));
        assertEquals("january 1 ki 9 ki ravi ki happy new year pampu", Reword13.asks("january 1 ki 9 ki happy new year ravi ki pampu")); // was today at 9
        assertEquals(VoiceCommand.Type.UNKNOWN, VoiceCommand.parse("new year ki andariki wishes pampu").type);
    }

    @Test public void toldToDoSomething() {
        reads("ravi ki call cheyyamani cheppu", "SEND_MESSAGE", "ravi", "call cheyyi");
        reads("ravi ni 5 ki rammani cheppu", "SEND_MESSAGE", "ravi", "5 ki raa");
        reads("ravi ki ratri 9 ki call cheyyamani cheppu", "SEND_MESSAGE", "ravi", "ratri 9 ki call cheyyi"); // called Ravi
        reads("udayam 6 ki walking gurthu chey roju", "REMINDER_PLAN", "daily 06:00", "walking"); // was only tomorrow
        reads("roju walking gurthu chey udayam 6 ki", "REMINDER_PLAN", "daily 06:00", "walking");
        reads("ravi ki repu raavaddani cheppu", "SEND_MESSAGE", "ravi", "repu raavaddu");
        reads("prathi nela 5 ki rent gurthu chey", "REMINDER_PLAN", "monthly:5 09:00", "rent"); // was today at 5
        reads("15 minutes lo gas off cheyyali", "REMINDER", "+900", "gas off cheyyali");
    }

    @Test public void inTeluguScript() {
        VoiceCommand c = VoiceCommand.parse("అమ్మకి రోజూ రాత్రి తొమ్మిది గంటలకు గుడ్ నైట్ పంపు"); // went out at once
        assertEquals(VoiceCommand.Type.SEND_LATER, c.type);
        assertEquals("daily 21:00", c.when);
        c = VoiceCommand.parse("రాత్రి పన్నెండు గంటలకు రవికి హ్యాపీ బర్త్డే పంపు");
        assertEquals("ravi|today 00:00", c.target + "|" + c.when);
        c = VoiceCommand.parse("अम्मा को रोज रात नौ बजे गुड नाइट भेजो");
        assertEquals("daily 21:00", c.when);
        reads("బాస్ కి కాల్ చెయ్యి", "CALL", "boss", "");
        reads("doodh khatm ho gaya list mein dalo", "LIST_ADD", "shopping", "doodh");
    }

    private static void at(String say, VoiceCommand.Type type, String target, String message) {
        VoiceCommand c = VoiceCommand.parse(say);
        assertEquals(say, type + "|" + target + "|" + message, c.type + "|" + c.target + "|" + c.message);
    }

    /** The hour stood between the name and "call": Ravi was rung at once. */
    @Test public void aCallForLaterIsNotNow() {
        at("ravi ki ratri 10 ki call cheyyi", VoiceCommand.Type.REMINDER, "22:00", "call ravi");
        at("ravi ki ratri padi gantalaku call cheyyi", VoiceCommand.Type.REMINDER, "22:00", "call ravi");
        at("padi gantalaku ravi ki call cheyyi", VoiceCommand.Type.REMINDER, "10:00", "call ravi");
        at("repu ravi ki call chey", VoiceCommand.Type.REMINDER_PLAN, "tomorrow 09:00", "call ravi");
        at("ravi ki repu 10 ki call chey", VoiceCommand.Type.REMINDER_PLAN, "tomorrow 10:00", "call ravi");
        at("ravi ko call karo raat 10 baje", VoiceCommand.Type.REMINDER, "22:00", "call ravi");
        at("ippudu kaadu 5 ki call chey ravi ki", VoiceCommand.Type.REMINDER, "05:00", "call ravi");
        at("ravi ki call chey", VoiceCommand.Type.CALL, "ravi", "");
        VoiceCommand c = VoiceCommand.parse("send hi to ravi tonight");
        assertEquals("ravi|hi|today 21:00", c.target + "|" + c.message + "|" + c.when);
        c = VoiceCommand.parse("amma ki ratri good night pampu");
        assertEquals("amma|good night|today 21:00", c.target + "|" + c.message + "|" + c.when);
        at("ravi ki ratri vastha ani pampu", VoiceCommand.Type.SEND_MESSAGE, "ravi", "ratri vastha"); // their words
    }

    @Test public void theSecondThingIsMeant() {
        at("youtube kaadu spotify teruvu", VoiceCommand.Type.OPEN_APP, "spotify", "");
        at("6 kaadu 7 ki alarm pettu", VoiceCommand.Type.ALARM, "07:00", "");
        at("ravi ki hi kaadu hello pampu", VoiceCommand.Type.SEND_MESSAGE, "ravi", "hello");
        at("main nahi aaunga ravi ko bolo", VoiceCommand.Type.SEND_MESSAGE, "ravi", "main nahi aaunga");
        at("call nahi aaya ravi ko bolo", VoiceCommand.Type.SEND_MESSAGE, "ravi", "call nahi aaya");
    }

    @Test public void askedOrToldNotDone() {
        assertEquals(VoiceCommand.Type.UNKNOWN, VoiceCommand.parse("message gaya kya ravi ko").type);
        for (String[] sp : Everyday.messageSplits("tell me when ravi messages")) assertNull(sp[0]);
        for (String say : new String[]{"ravi ki vanda pampu", "ravi ki aidu vandalu pampu", "100 rupees ravi ki pampu"}) assertEquals(say, VoiceCommand.Type.MONEY, VoiceCommand.parse(say).type);
        at("whatsapp lo amma ki hi pettu", VoiceCommand.Type.SEND_MESSAGE, "amma", "hi");
        at("send one message to ravi", VoiceCommand.Type.SEND_MESSAGE, "ravi", "");
        at("nanna ki missed call ivvu", VoiceCommand.Type.CALL, "nanna", "");
        at("amma ki miss call ichha", VoiceCommand.Type.MISSED_CALLS, "", "");
        at("bread list mein likho", VoiceCommand.Type.LIST_ADD, "shopping", "bread");
        assertEquals("delete alarm", Reword13.asks("repu holiday alarm vaddu"));
    }

    @Test public void moreEverydayWords() {
        VoiceCommand c = VoiceCommand.parse("ravi ko shaam ko bol dena ki main aaunga");
        assertEquals("ravi|main aaunga|today 18:00", c.target + "|" + c.message + "|" + c.when);
        at("oka note rayi repu market ki vellali", VoiceCommand.Type.NOTE, "", "repu market ki vellali"); // started directions
        assertEquals(VoiceCommand.Type.READ_NOTES, VoiceCommand.parse("note padho").type); // saved a note "padho"
        at("ravi ki hindi lo message pampu", VoiceCommand.Type.SEND_MESSAGE, "ravi", ""); // sent "hindi lo message"
        at("naku 8 gantala nidra kavali alarm pettu", VoiceCommand.Type.TIMER, "28800", "");
        at("sabzi 200 ki kharidi", VoiceCommand.Type.EXPENSE_ADD, "200", "sabzi");
        at("bluetooth lo car connect chey", VoiceCommand.Type.CONNECT, "bluetooth", "car");
        at("wake me by 6", VoiceCommand.Type.ALARM, "06:00", "");
    }

    @Test public void heardWrongOrNotWanted() {
        at("call cheyyaku ravi ki", VoiceCommand.Type.CANCEL, "", "");
        for (String[] sp : Everyday.messageSplits("message pampesava ravi ki")) assertNull(sp[0]);
        for (String[] sp : Everyday.messageSplits("message ravi and call suresh")) assertNull(sp[0]);
        at("wife off karo", VoiceCommand.Type.TOGGLE, "wifi", "off");
        at("remainder set chey 5 pm call ravi", VoiceCommand.Type.REMINDER, "17:00", "call ravi");
        at("youtube lo cooking videos", VoiceCommand.Type.SEARCH, "youtube", "cooking videos");
    }

    @Test public void askedAfterTheVerb() {
        for (String say : new String[]{"call ayyinda ravi ki", "phone chesada ravi", "message pettava ravi ki"}) assertEquals(say, VoiceCommand.Type.UNKNOWN, VoiceCommand.parse(say).type);
        at("message chaduvu ravi di", VoiceCommand.Type.MESSAGES_FROM, "ravi", "");
        at("call ravi vaddu suresh ki chey", VoiceCommand.Type.CALL, "suresh", "");
        at("send hi to ravi no wait to suresh", VoiceCommand.Type.SEND_MESSAGE, "suresh", "hi");
        at("open youtube no spotify", VoiceCommand.Type.OPEN_APP, "spotify", "");
        at("ravi ko abhi nahi raat ko call karna", VoiceCommand.Type.REMINDER, "21:00", "call ravi");
        at("open chey whatsapp", VoiceCommand.Type.OPEN_APP, "whatsapp", "");
    }

    @Test public void someoneElsesFamily() {
        java.util.List<AppMatcher.App> people = java.util.Arrays.asList(new AppMatcher.App("Priya", "1"), new AppMatcher.App("Nanna", "2"), new AppMatcher.App("Ravi", "3"), new AppMatcher.App("Ravi Mother", "4"));
        for (String who : new String[]{"priya's dad", "priya ke papa", "priya vaalla nanna", "priya nanna", "suresh's dad"}) assertNull(who, AppMatcher.matchName(who, people)); // was Priya, or the owner's own dad
        assertEquals("Ravi Mother", AppMatcher.matchName("ravi's mom", people).label);
        assertEquals("Ravi", AppMatcher.matchName("ravi anna", people).label);
        assertNull(SomeonesKin.of("mummy papa")); // two people
        assertEquals("Nanna", AppMatcher.matchName("my dad", people).label);
        java.util.List<String[]> sp = Everyday.messageSplits("tell priya's dad i will be late");
        assertEquals(1, sp.size());
        assertEquals("priya's dad|i will be late", sp.get(0)[0] + "|" + sp.get(0)[1]);
    }

    @Test public void saidAnotherWay() {
        at("ravi gaadiki phone kottu", VoiceCommand.Type.CALL, "ravi", ""); // typed the words
        at("repu morning 5 ki lepu nannu", VoiceCommand.Type.ALARM, "05:00", "");
        at("nannu 5 ki lepaku", VoiceCommand.Type.CANCEL, "", "");
        at("mummy ko mat bolo ki main late aaunga", VoiceCommand.Type.CANCEL, "", "");
        at("sound ekkuvaga undi tagginchu", VoiceCommand.Type.VOLUME, "down", "");
        at("home ki velladaniki daari chupinchu", VoiceCommand.Type.NAVIGATE, "home", "");
        at("torch on chey bro", VoiceCommand.Type.TORCH, "on", "");
        assertEquals("delete alarm", Reword13.asks("alarm off chey repati di"));
    }

    @Test public void everyWeekAndLaterAreKept() {
        VoiceCommand c = VoiceCommand.parse("prathi somavaram 8 ki gym gurthu chey"); // was once, tonight
        assertEquals("weekly:1 08:00|gym", c.target + "|" + c.message);
        for (int h = 1; h <= 12; h++) assertEquals(VoiceCommand.parse("remind me every friday at " + h + " to pay").target, VoiceCommand.parse("prathi shukravaram " + h + " ki rent kattali gurthu chey").target); // 6 and 7: evening in both
        c = VoiceCommand.parse("har mangalwar shaam 6 baje mandir jana hai yaad dilana");
        assertEquals("weekly:2 18:00|mandir jana hai", c.target + "|" + c.message);
        c = VoiceCommand.parse("prathi shanivaram ravi ki 5 ki call cheyali gurthu chey");
        assertEquals("weekly:6 17:00|ravi ki call cheyali", c.target + "|" + c.message);
        at("oka 5 nimishalu tarvata ravi ki phone chey", VoiceCommand.Type.REMINDER, "+300", "call ravi"); // rang Ravi at once
        assertEquals("remind me to call ravi", Reword13.asks("thodi der baad ravi ko call karna"));
        at("ek ghante ke liye silent karo", VoiceCommand.Type.QUIET_FOR, "silent", "+60");
        at("reply karo haan theek hai", VoiceCommand.Type.REPLY, "", "haan theek hai"); // looked for "last message" in the contacts
    }

    @Test public void theRightDayAndMinutes() {
        at("udayam 7 30 ki walk gurthu chey", VoiceCommand.Type.REMINDER, "07:30", "walk"); // was 8 AM, "7 30 ki walk"
        at("shaam 7 30 baje match yaad dilana", VoiceCommand.Type.REMINDER, "19:30", "match");
        for (String say : new String[]{"sunday amma ki call chey", "amma ko sunday ko call karna"}) at(say, VoiceCommand.Type.REMINDER_PLAN, "dow:7 09:00", "call amma"); // rang at once
        at("lunch tarvata ravi ki call chey", VoiceCommand.Type.REMINDER, "13:00", "call ravi");
        assertEquals("remind me to call amma", Reword13.asks("office ayyaka amma ki call chey"));
        assertEquals("ravi ki repu happy birthday pampu", Reword13.asks("ravi ki repu birthday wishes pampu")); // sent the words at once
        assertEquals("send happy sankranti to amma on 14 january", Reword13.asks("amma ki 14 january na sankranti wishes pampu"));
        at("ravi ki vastha ani kaadu raanu ani cheppu", VoiceCommand.Type.SEND_MESSAGE, "ravi", "raanu");
        assertEquals(VoiceCommand.Type.UNKNOWN, VoiceCommand.parse("ravi ki message pettu ani priya cheppindi").type); // sent "ani priya cheppindi"
        at("ravi ko bolo ravi ki email pampu", VoiceCommand.Type.SEND_MESSAGE, "ravi", "ravi ki email pampu"); // started an e-mail
        assertNull(AppMatcher.matchName("ravi friend", java.util.Collections.singletonList(new AppMatcher.App("Ravi", "1"))));
    }

    @Test public void noonAndTheirOwnWords() {
        java.util.Calendar c = java.util.Calendar.getInstance(); c.set(2026, 11, 24, 12, 40, 0);
        java.util.Calendar at = java.util.Calendar.getInstance(); at.setTimeInMillis(Reminders.todayAt("12:30", "12h", c.getTimeInMillis()));
        assertEquals("25 12", at.get(java.util.Calendar.DAY_OF_MONTH) + " " + at.get(java.util.Calendar.HOUR_OF_DAY)); // was half past midnight
        c.set(java.util.Calendar.HOUR_OF_DAY, 21);
        at.setTimeInMillis(Reminders.todayAt("12:00", "12h", c.getTimeInMillis()));
        assertEquals(0, at.get(java.util.Calendar.HOUR_OF_DAY));
        at("ravi ki 10 minutes tarvata vastunna ani pettu", VoiceCommand.Type.SEND_MESSAGE, "ravi", "10 minutes tarvata vastunna");
        at("ravi ki phone cheyamani cheppu", VoiceCommand.Type.SEND_MESSAGE, "ravi", "phone cheyi");
        at("ravi ko hindi mein bolo", VoiceCommand.Type.SEND_MESSAGE, "ravi", ""); // sent "hindi mein"
        at("kal subah 5 30 ka alarm", VoiceCommand.Type.ALARM, "05:30", "");
        at("ravi ki vatsap lo hi pettu", VoiceCommand.Type.SEND_MESSAGE, "ravi", "hi");
    }
}
