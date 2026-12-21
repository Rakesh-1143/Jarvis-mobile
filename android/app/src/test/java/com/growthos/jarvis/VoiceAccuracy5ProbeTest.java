package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

/**
 * Leading words heard before a command ("hey", "listen", "achha") must never become the app or the person, and
 * slightly wrong app and contact names ("open insta", "open settigns", "call rahool") must still find the right one,
 * through the same steps as {@link IndianPhrasingsProbeTest#route} and then the app or contact look-up that
 * OPEN_APP, CALL and SEND_MESSAGE use.
 * <p>
 * An expectation is written as in {@link VoiceAccuracy4ProbeTest}, plus:
 * <ul>
 * <li>"APP:Label": an OPEN_APP whose words find the installed app with that label ({@link AppMatcher#matchSpoken}).</li>
 * <li>"MONEY:Label": the same money or password app as before; the new tolerant look-up never picks one, so the
 * existing refusals by package (screen agent, typed commands, early open, learning) apply unchanged.</li>
 * <li>"CALL>Label" / "SEND_MESSAGE>Label": that command, and the contact found is that one, with no question.</li>
 * <li>"CALL?A/B": two contacts fit about as well, so Jarvis asks which one ({@link AppMatcher#sameNameChoices}).</li>
 * </ul>
 */
public class VoiceAccuracy5ProbeTest {

    static final List<AppMatcher.App> APPS = new ArrayList<>(), PEOPLE = new ArrayList<>();
    static {
        String[][] a = {{"WhatsApp", "com.whatsapp"}, {"YouTube", "com.google.android.youtube"}, {"YT Music", "com.google.android.apps.youtube.music"},
                {"Instagram", "com.instagram.android"}, {"Gmail", "com.google.android.gm"}, {"Chrome", "com.android.chrome"}, {"Settings", "com.android.settings"},
                {"Google Pay", "com.google.android.apps.nbu.paisa.user"}, {"PhonePe", "com.phonepe.app"}, {"Paytm", "net.one97.paytm"},
                {"Camera", "com.android.camera"}, {"Photos", "com.google.android.apps.photos"}, {"Play Store", "com.android.vending"},
                {"Maps", "com.google.android.apps.maps"}, {"Spotify", "com.spotify.music"}, {"Calculator", "com.google.android.calculator"},
                {"Clock", "com.google.android.deskclock"}, {"Phone", "com.google.android.dialer"}, {"Messages", "com.google.android.apps.messaging"},
                {"Contacts", "com.google.android.contacts"}, {"Facebook", "com.facebook.katana"}, {"Snapchat", "com.snapchat.android"},
                {"Amazon Shopping", "in.amazon.mShop.android.shopping"}, {"Flipkart", "com.flipkart.android"}, {"Swiggy", "in.swiggy.android"},
                {"Zomato", "com.application.zomato"}, {"Uber", "com.ubercab"}, {"Ola", "com.olacabs.customer"}, {"JioHotstar", "in.startv.hotstar"},
                {"Netflix", "com.netflix.mediaclient"}, {"Telegram", "org.telegram.messenger"}, {"Calendar", "com.google.android.calendar"},
                {"Files by Google", "com.google.android.apps.nbu.files"}, {"Truecaller", "com.truecaller"}, {"SBI YONO", "com.sbi.lotusintouch"},
                {"Bitwarden", "com.x8bit.bitwarden"}, {"Google", "com.google.android.googlequicksearchbox"}, {"Keep Notes", "com.google.android.keep"},
                {"Drive", "com.google.android.apps.docs"}, {"Meet", "com.google.android.apps.tachyon"}, {"LinkedIn", "com.linkedin.android"},
                {"Blinkit", "com.grofers.customerapp"}, {"Rapido", "com.rapido.passenger"}, {"JioSaavn", "com.jio.media.jiobeats"},
                {"Myntra", "com.myntra.android"}, {"Zepto", "com.zeptoconsumerapp"}, {"Gallery", "com.android.gallery3d"}};
        for (String[] x : a) APPS.add(new AppMatcher.App(x[0], x[1]));
        String[] p = {"Rahul", "Rohit", "Mummy", "Papa", "Priya", "Priyanka", "Amit", "Ammaa", "Ravi Kumar", "Ravi Teja", "Suresh", "Ramesh", "Boss",
                "Didi", "Bhaiya", "Sneha", "Deepak", "Vikram", "Anjali", "Kiran", "Karan", "Pooja", "Neha", "Arjun", "Shreya", "Sanjay", "Manoj",
                "Shiva", "Siva"};
        int i = 0;
        for (String x : p) PEOPLE.add(new AppMatcher.App(x, "+91987650" + (1000 + i++)));
    }

    /** Package names of money and password apps, as {@code WhatsAppSender.blocked} and {@code payApp} refuse them. */
    private static final List<String> MONEY_PACKAGES = Arrays.asList("com.google.android.apps.nbu.paisa.user", "com.phonepe.app", "net.one97.paytm",
            "com.sbi.lotusintouch", "com.x8bit.bitwarden");

    static final String[][] SAID = {
            // leading words heard before the command: never the app, the search or the person
            {"hey search kesariya na", "SEARCH: | SEARCH:youtube"},
            {"listen search flights now", "SEARCH:"},
            {"achha search flights to goa", "SEARCH:"},
            {"arre search kesariya song", "SEARCH: | SEARCH:youtube"},
            {"bhai search ipl score", "SEARCH:"},
            {"bro search cheap flights", "SEARCH:"},
            {"yaar search train timings", "SEARCH:"},
            {"hey can you search kesariya", "SEARCH: | SEARCH:youtube"},
            {"okay listen search hotels in goa", "SEARCH:"},
            {"hey search arijit singh on youtube", "SEARCH:youtube"},
            {"listen search best biryani recipe", "SEARCH:"},
            {"hmm search train to pune", "SEARCH:"},
            {"so search cheap hotels in goa", "SEARCH:"},
            {"look open youtube", "OPEN_APP:youtube"},
            {"oh call papa", "CALL:papa"},
            {"hey whatsapp kholo", "OPEN_APP:whatsapp"},
            {"listen youtube kholo", "OPEN_APP:youtube"},
            {"hey youtube pe kesariya search karo", "SEARCH:youtube"},
            {"well call mummy", "CALL:mummy"},
            {"uh open camera", "OPEN_APP:camera"},
            {"hey listen call rahul", "CALL:rahul"},
            {"hey turn on wifi and bluetooth", "TOGGLE:wifi + TOGGLE:bluetooth"},
            {"listen to arijit singh", "SEARCH:youtube"},
            {"hey message rahul i am coming", "SEND_MESSAGE:rahul"},
            // "boss" said as the person, not as a word to Jarvis
            {"can you call boss", "CALL>Boss"},
            {"please call boss", "CALL>Boss"},
            {"call boss now", "CALL>Boss"},
            {"call boss please", "CALL>Boss"},
            {"call my boss", "CALL>Boss"},
            {"call the boss", "CALL>Boss"},
            {"jarvis call boss", "CALL>Boss"},
            {"and call boss", "CALL>Boss"},
            {"message boss i am running late", "SEND_MESSAGE>Boss"},
            {"call papa boss", "CALL>Papa"},
            // app names said with speech slips
            {"open insta", "APP:Instagram"},
            {"open whatsup", "APP:WhatsApp"},
            {"open you tube", "APP:YouTube"},
            {"open g mail", "APP:Gmail"},
            {"open chrome browser", "APP:Chrome"},
            {"open setting", "APP:Settings"},
            {"open settigns", "APP:Settings"},
            {"open seting", "APP:Settings"},
            {"open phone settings", "APP:Settings"},
            {"open mobile settings", "APP:Settings"},
            {"open goggle maps", "APP:Maps"},
            {"open gogle chrome", "APP:Chrome"},
            {"open ola cabs", "APP:Ola"},
            {"open uber cabs", "APP:Uber"},
            {"open spotify music", "APP:Spotify"},
            {"open fone", "APP:Phone"},
            {"open calci", "APP:Calculator"},
            {"open calculater", "APP:Calculator"},
            {"open calender", "APP:Calendar"},
            {"open youtub", "APP:YouTube"},
            {"open whatsap", "APP:WhatsApp"},
            {"open instagramm", "APP:Instagram"},
            {"open insta gram", "APP:Instagram"},
            {"open crome", "APP:Chrome"},
            {"open krome", "APP:Chrome"},
            {"open gmal", "APP:Gmail"},
            {"open telegrm", "APP:Telegram"},
            {"open flip kart", "APP:Flipkart"},
            {"open swigy", "APP:Swiggy"},
            {"open zomatto", "APP:Zomato"},
            {"open hot star", "APP:JioHotstar"},
            {"open net flix", "APP:Netflix"},
            {"open snap chat", "APP:Snapchat"},
            {"open face book", "APP:Facebook"},
            {"open linked in", "APP:LinkedIn"},
            {"open play stor", "APP:Play Store"},
            {"open camra", "APP:Camera"},
            {"open galary", "APP:Gallery"},
            {"open truecaler", "APP:Truecaller"},
            {"open mintra", "APP:Myntra"},
            {"open blink it", "APP:Blinkit"},
            {"open rapedo", "APP:Rapido"},
            {"open you tube music", "APP:YT Music"},
            {"open jio saavn", "APP:JioSaavn"},
            {"launch insta", "APP:Instagram"},
            {"insta kholo", "APP:Instagram"},
            {"whatsup kholo", "APP:WhatsApp"},
            {"open the you tube app", "APP:YouTube"},
            {"start spotifi", "APP:Spotify"},
            {"open massages", "APP:Messages"},
            {"open zepto app", "APP:Zepto"},
            {"hey open insta", "APP:Instagram"},
            // money and password apps: the same app as before, so the same refusals by package; never a tolerant guess
            {"open g pay", "MONEY:Google Pay"},
            {"open phone pay", "MONEY:PhonePe"},
            {"open phone pe", "MONEY:PhonePe"},
            {"open pay tm", "MONEY:Paytm"},
            {"open gpay", "MONEY:Google Pay"},
            {"open google pe", "MONEY:Google Pay"},
            {"open yono", "MONEY:SBI YONO"},
            {"open bit warden", "MONEY:Bitwarden"},
            {"phone pay kholo", "MONEY:PhonePe"},
            {"open paytem", "MONEY:Paytm"},
            // contact names said with speech slips
            {"call rahool", "CALL>Rahul"},
            {"message rahool i am coming", "SEND_MESSAGE>Rahul"},
            {"rahool ko call karo", "CALL>Rahul"},
            {"call puja", "CALL>Pooja"},
            {"call deedee", "CALL>Didi"},
            {"message amma hi", "SEND_MESSAGE>Ammaa"},
            {"message ammaa good night", "SEND_MESSAGE>Ammaa"},
            {"call raahul", "CALL>Rahul"},
            {"call rohith", "CALL>Rohit"},
            {"call priyanca", "CALL>Priyanka"},
            {"call sanjey", "CALL>Sanjay"},
            {"call manooj", "CALL>Manoj"},
            {"call arjoon", "CALL>Arjun"},
            {"call vikrum", "CALL>Vikram"},
            {"call dipak", "CALL>Deepak"},
            {"call amith", "CALL>Amit"},
            {"call nehaa", "CALL>Neha"},
            {"message sreya see you soon", "SEND_MESSAGE>Shreya"},
            {"call mumy", "CALL>Mummy"},
            {"call papaa", "CALL>Papa"},
            // two contacts fit about as well: ask which one, never guess
            {"call ravee", "CALL?Ravi Kumar/Ravi Teja"},
            {"call sheeva", "CALL?Shiva/Siva"},
            {"message ravee hello", "SEND_MESSAGE?Ravi Kumar/Ravi Teja"},
    };

    static boolean fits(String said, String expected) {
        for (String one : expected.split(" \\| ")) {
            if (one.startsWith("APP:") || one.startsWith("MONEY:")) {
                AppMatcher.App app = appFor(said);
                if (app == null || !app.label.equals(one.substring(one.indexOf(':') + 1))) continue;
                boolean money = MONEY_PACKAGES.contains(app.packageName);
                if (one.startsWith("MONEY:") != money) continue;
                if (money && AppMatcher.tolerant(target(said), APPS) != null) continue;
                return true;
            }
            int who = one.indexOf('>'), ask = one.indexOf('?');
            if (who > 0 || ask > 0) {
                int at = who > 0 ? who : ask;
                List<VoiceCommand> got = IndianPhrasingsProbeTest.route(said);
                if (got.size() != 1 || !got.get(0).type.name().equals(one.substring(0, at))) continue;
                List<AppMatcher.App> choices = AppMatcher.sameNameChoices(got.get(0).target, PEOPLE);
                if (who > 0) {
                    AppMatcher.App p = AppMatcher.matchName(got.get(0).target, PEOPLE);
                    if (choices.isEmpty() && p != null && p.label.equals(one.substring(at + 1))) return true;
                    continue;
                }
                List<String> labels = new ArrayList<>();
                for (AppMatcher.App c : choices) labels.add(c.label);
                java.util.Collections.sort(labels);
                List<String> want = new ArrayList<>(Arrays.asList(one.substring(at + 1).split("/")));
                java.util.Collections.sort(want);
                if (labels.equals(want)) return true;
                continue;
            }
            if (VoiceAccuracy4ProbeTest.fits(said, one)) return true;
        }
        return false;
    }

    private static String target(String said) {
        List<VoiceCommand> got = IndianPhrasingsProbeTest.route(said);
        return got.size() == 1 && got.get(0).type == VoiceCommand.Type.OPEN_APP ? got.get(0).target : null;
    }

    private static AppMatcher.App appFor(String said) {
        String t = target(said);
        return t == null ? null : AppMatcher.matchSpoken(t, APPS);
    }

    static List<String> wrong() {
        List<String> wrong = new ArrayList<>();
        for (String[] s : SAID) {
            if (fits(s[0], s[1])) continue;
            List<VoiceCommand> got = IndianPhrasingsProbeTest.route(s[0]);
            AppMatcher.App app = appFor(s[0]);
            String extra = app != null ? "  [app: " + app.label + "]" : "";
            if (got.size() == 1 && (got.get(0).type == VoiceCommand.Type.CALL || got.get(0).type == VoiceCommand.Type.SEND_MESSAGE)) {
                AppMatcher.App p = AppMatcher.matchName(got.get(0).target, PEOPLE);
                extra = "  [contact: " + (p == null ? "none" : p.label) + ", asks " + AppMatcher.sameNameChoices(got.get(0).target, PEOPLE).size() + "]";
            }
            wrong.add(s[0] + "  =>  " + IndianPhrasingsProbeTest.shown(got) + extra + "   (want " + s[1] + ")");
        }
        return wrong;
    }

    @Test
    public void everyPhrasingLandsOnTheRightCommand() {
        assertTrue("at least 80 phrasings", SAID.length >= 80);
        List<String> wrong = wrong();
        assertEquals(wrong.size() + " of " + SAID.length + " routed wrong:\n" + String.join("\n", wrong), 0, wrong.size());
    }

    @Test
    public void noneRepeatsAnEarlierProbe() {
        java.util.Set<String> earlier = new java.util.HashSet<>();
        for (String[] s : IndianPhrasingsProbeTest.SAID) earlier.add(s[0]);
        for (String[] s : VoiceAccuracy4ProbeTest.SAID) earlier.add(s[0]);
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String[] s : SAID) {
            assertTrue("already in an earlier probe: " + s[0], !earlier.contains(s[0]));
            assertTrue("said twice: " + s[0], seen.add(s[0]));
        }
    }
    @Test
    public void tolerantLookUpNeverPicksAMoneyOrPasswordApp() {
        // Words about money never start a tolerant guess, whatever is installed.
        for (String w : new String[]{"g pay", "phone pay", "phone pe", "fone pe", "pay tm", "paytem", "google pe", "gpay", "bank", "my bank",
                "wallet", "upi", "password", "yono", "sbi", "payment", "bit warden"})
            assertNull(w, AppMatcher.tolerant(w, APPS));
        // Every money or password app on the list is off-limits to it.
        for (AppMatcher.App a : APPS) if (MONEY_PACKAGES.contains(a.packageName)) assertTrue(a.label, AppMatcher.offLimits(a));
        // Close spellings of a money app's name never land on it, even when it is the only app.
        List<AppMatcher.App> only = Arrays.asList(new AppMatcher.App("PhonePe", "com.phonepe.app"), new AppMatcher.App("Bitwarden", "com.x8bit.bitwarden"));
        for (String w : new String[]{"fonepe", "phonpay", "bitwardn", "bit wardon"}) assertNull(w, AppMatcher.tolerant(w, only));
        // With PhonePe not installed, "phone pay" is no other app.
        List<AppMatcher.App> noPhonePe = new ArrayList<>(APPS);
        noPhonePe.removeIf(a -> a.label.equals("PhonePe"));
        AppMatcher.App got = AppMatcher.matchSpoken("phone pay", noPhonePe);
        assertTrue(got == null || !got.label.equals("Phone") && !got.label.equals("Paytm"));
        // Everyday apps keep their exact matches: "open phone" is the dialer, never PhonePe.
        assertEquals("Phone", AppMatcher.matchSpoken("phone", APPS).label);
        assertEquals("Google Pay", AppMatcher.matchSpoken("g pay", APPS).label);
        assertEquals("PhonePe", AppMatcher.matchSpoken("phone pay", APPS).label);
    }

    @Test
    public void tolerantLookUpOnlyTakesOneClearApp() {
        assertEquals("Settings", AppMatcher.tolerant("settigns", APPS).label);
        assertEquals("Maps", AppMatcher.tolerant("goggle maps", APPS).label);
        assertEquals("Ola", AppMatcher.tolerant("ola cabs", APPS).label);
        // Two apps about as close: no guess (the AI or the owner says which).
        List<AppMatcher.App> two = Arrays.asList(new AppMatcher.App("Meet", "com.google.android.apps.tachyon"), new AppMatcher.App("Meat Shop", "a.b"),
                new AppMatcher.App("Melt", "c.d"));
        assertNull(AppMatcher.tolerant("meit", two));
        // Too short to guess from.
        assertNull(AppMatcher.tolerant("yt", Arrays.asList(new AppMatcher.App("Ytx", "x.y"))));
        assertNull(AppMatcher.tolerant("", APPS));
    }

    @Test
    public void closeContactsAreAskedAboutNeverGuessed() {
        List<AppMatcher.App> people = Arrays.asList(new AppMatcher.App("Rahul", "+911"), new AppMatcher.App("Raahul Verma", "+912"));
        // "rahool" sounds like both: ask, and matchName picks nobody by itself.
        assertEquals(2, AppMatcher.sameNameChoices("rahool", people).size());
        assertNull(AppMatcher.matchName("rahool", people));
        // A relation word or a longer phrase is no sound guess.
        assertTrue(AppMatcher.soundChoices("mom", PEOPLE).isEmpty());
        assertTrue(AppMatcher.soundChoices("rahool kumar", PEOPLE).isEmpty());
        // An exact name never asks.
        assertTrue(AppMatcher.sameNameChoices("rahul", PEOPLE).isEmpty());
        assertEquals("Rahul", AppMatcher.matchName("rahul", PEOPLE).label);
        // A name far from everyone is no guess: Jarvis says it couldn't find them.
        assertNull(AppMatcher.matchName("zubair", PEOPLE));
    }

    @Test
    public void sensitiveStepsStillAskFirst() {
        // A slip in the name still gives a call or a message, which ask "Call Rahul, Boss?" / "Send it, Boss?" before acting.
        assertEquals(VoiceCommand.Type.CALL, IndianPhrasingsProbeTest.route("call rahool").get(0).type);
        assertEquals(VoiceCommand.Type.SEND_MESSAGE, IndianPhrasingsProbeTest.route("message rahool i am coming").get(0).type);
        assertEquals("i am coming", IndianPhrasingsProbeTest.route("message rahool i am coming").get(0).message);
        assertEquals(VoiceCommand.Type.CALL, IndianPhrasingsProbeTest.route("can you call boss").get(0).type);
        // Leading words never reach a message's own words.
        assertEquals("i am coming", IndianPhrasingsProbeTest.route("hey message rahul i am coming").get(0).message);
        // "listen to" and "look for" are commands, not filler; "oh no" is an answer, not "no" said after filler.
        assertEquals(VoiceCommand.Type.SEARCH, IndianPhrasingsProbeTest.route("listen to kesariya").get(0).type);
        assertTrue(IndianPhrasingsProbeTest.route("oh no").get(0).type != VoiceCommand.Type.CANCEL);
        // "call me boss" still sets the name, and "call papa boss" still calls papa.
        assertEquals(VoiceCommand.Type.SET_NAME, VoiceCommand.parse("call me boss").type);
        assertEquals("papa", VoiceCommand.parse("call papa boss").target);
    }
}
