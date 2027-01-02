package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Everyday phone jobs said in one sentence, done on the phone without Gemini: storage left, e-mail, places near me,
 * how far, the news, calendar events, booking a cab, ordering in an app, recorder/wallpaper/ringtone/QR screens,
 * connecting to a Wi-Fi network or a Bluetooth device. Parsing and wording are plain Java (unit-tested).
 */
final class Everyday {
    private Everyday() { }

    private static final Pattern STORAGE = Pattern.compile("^(?:how much|what(?:'s|s| is) my|check(?: my)?|show(?: my)?)\\s+(?:free\\s+|phone\\s+|internal\\s+)?(?:storage|space)(?:\\s+(?:is\\s+)?(?:left|free|available|remaining|do i have|have i got))?$"
            + "|^how much (?:free )?(?:space|storage) do i have(?: left)?$|^is (?:my|the) (?:phone|storage) (?:full|almost full)$");
    /** "how much time is left on the timer", "how long until my timer rings", "time left": answered from Jarvis's own log (TimerLeft). */
    private static final Pattern TIMER_LEFT = Pattern.compile("^(?:how much|what(?:'s|s| is)(?: the)?) (?:time|longer)(?: is| do i have)? (?:left|remaining)(?: (?:on|in|for) (?:the |my |that )?timer)?$"
            + "|^how (?:long|many minutes)(?: is| are)? (?:left|remaining)(?: (?:on|in|for) (?:the |my |that )?timer)?$|^(?:time|minutes) (?:left|remaining)(?: (?:on|in) (?:the |my )?timer)?$"
            + "|^how long (?:until|till|before|for) (?:the |my |that )?timer (?:ends|rings|goes off|is done|finishes)$|^(?:check|show)(?: me)? (?:the |my )?timer$"
            + "|^how much (?:time )?(?:is )?(?:left|remaining) (?:on|in) (?:the |my |that )?timer$|^(?:the |my )?timer (?:status|time left|kitna bacha)$");
    /** "shuffle music", "turn on shuffle", "play on shuffle", "shuffle off": shuffle in the app that is playing (NewMediaShuffle). */
    private static final Pattern SHUFFLE = Pattern.compile("^(?:turn |switch )?(on|off) (?:the )?shuffle(?: mode)?$|^(?:turn |switch )?(?:the )?shuffle(?: mode)? (on|off)$|^(enable|disable) shuffle(?: mode)?$"
            + "|^(shuffle)(?: (?:the|my|all|all the|all my))?(?: (?:music|songs?|playlist|tracks|it|this|this playlist|play))?$|^(?:play|put)(?: (?:the|my|some))?(?: (?:music|songs|playlist|it))? on (shuffle)$"
            + "|^(stop|no) shuffl(?:e|ing)$|^(unshuffle)(?: (?:the|my))?(?: (?:music|songs|playlist))?$");
    /** "repeat this song" (one), "repeat the playlist" / "repeat on" (all), "repeat off": never a bare "repeat" (say that again). */
    private static final Pattern REPEAT_ONE = Pattern.compile("^(?:repeat|loop)(?: this| the| that| current)? (?:song|track|gaana|gana)$|^(?:put|play|keep|set)(?: this| the)? (?:song|track) on (?:repeat|loop)$|^play it again$");
    private static final Pattern REPEAT_ALL = Pattern.compile("^(?:repeat|loop)(?: the| this| my)? (?:playlist|album|all songs|songs)$|^(?:turn |switch )?on (?:the )?repeat(?: mode)?$|^(?:turn |switch )?(?:the )?repeat mode on$|^(?:turn |switch )?repeat on$|^enable repeat(?: mode)?$");
    private static final Pattern REPEAT_OFF = Pattern.compile("^(?:turn |switch )?off (?:the )?repeat(?: mode)?$|^(?:turn |switch )?(?:the )?repeat(?: mode)? off$|^disable repeat(?: mode)?$|^stop (?:repeating|looping)(?: (?:the |this )?(?:song|track|playlist))?$");
    private static final Pattern EMAIL = Pattern.compile("^(?:send|write|compose|draft)\\s+(?:an?\\s+)?(?:e-?mail|mail)(?:\\s+to\\s+(.+?))?(?:\\s+(?:saying|that says|about|with subject|telling (?:him|her|them))\\s+(.+))?$"
            + "|^e-?mail\\s+(?!me\\b)(.+?)(?:\\s+(?:saying|that|about)\\s+(.+))?$");
    private static final Pattern READ_MAIL = Pattern.compile("^(?:read|check|show|any|do i have any|open)\\s+(?:me\\s+)?(?:my\\s+)?(?:new\\s+|latest\\s+|last\\s+|unread\\s+|recent\\s+)?(?:e-?mails?|mails?|inbox)$");
    // "take me to the nearest …" stays navigation and "search for … near me" a web search (as before).
    private static final Pattern NEAREST = Pattern.compile("^(?:find|show me|where is|where's|locate)?\\s*(?:the\\s+|a\\s+|an\\s+)?(?:nearest|closest|nearby)\\s+(.+)$"
            + "|^(?:find|look up|look for|check|google|show me|show|any|are there any|is there an?)?\\s*(?:a\\s+|an\\s+|the\\s+|some\\s+)?(?!search\\b)(.+?)\\s+(?:near me|nearby|around me|close to me|near here|around here)$");
    private static final Pattern HOW_FAR = Pattern.compile("^(?:how far is it(?: from here)? to|how far is|how far away is|what(?:'s| is) the distance to|distance to|how long (?:will it take |would it take |does it take )?to (?:get to|reach|go to|drive to|(?:get|go)(?: back)?(?=\\s+home(?:\\s+from here)?$))|how long to(?!\\s+(?:boil|cook|make|bake|fry|heat|steam|grill|roast|microwave|charge|learn|lose|recover|digest|sleep|brew|soak|marinate|freeze|defrost|dry|cure)\\b))\\s+(.+?)(?:\\s+from here)?$");
    private static final Pattern NEWS = Pattern.compile("^(?:what(?:'s|s| is) (?:in )?the |tell me the |read (?:me )?the |give me the |any |play the |read |the )?(?:latest |top |today's |todays |breaking |current |morning )?(?:news|headlines|news headlines)(?: today| now| please| for today)?$"
            + "|^(?:what(?:'s|s| is) the |any |latest |read the |tell me the )?(?:latest )?news (?:about|on|from|in|regarding) (.+)$|^(?:latest |today's )?([a-z]+(?: [a-z]+)?) news(?: today| headlines)?$");
    private static final String EVENT = "(meeting|event|appointment|calendar event|call|interview|class|session)";
    private static final Pattern CAL = Pattern.compile("^(?:add|create|schedule|set up|setup|put|make|book)\\s+(?:a\\s+|an\\s+)?(?:new\\s+)?" + EVENT + "(?:\\s+(.+?))?(?:\\s+(?:to|in|on) (?:my )?calendar)?$"
            + "|^(?:add|put)\\s+(.+?)\\s+(?:to|in|on)\\s+(?:my\\s+)?calendar$");
    private static final Pattern RIDE = Pattern.compile("^(?:book|get|call|order)\\s+(?:me\\s+)?(?:an?\\s+)?(uber|ola|rapido)(?:\\s+(?:cab|auto|bike|car|taxi|ride|moto))?(?:\\s+(?:to|for|till)\\s+(.+))?$"
            + "|^(?:book|get|call|order|i need|i want)\\s+(?:me\\s+)?(?:a\\s+|an\\s+)?(?:cab|taxi|auto|ride|auto rickshaw)(?:\\s+(?:to|for|till)\\s+(.+))?$");
    private static final String SHOPS = "(swiggy|zomato|amazon|flipkart|blinkit|zepto|instamart|swiggy instamart|bigbasket|big basket|myntra|meesho|ajio|nykaa|dominos|domino's|jiomart|dunzo)";
    private static final Pattern ORDER = Pattern.compile("^(?:order|buy|get|find)\\s+(?:me\\s+)?(?:some\\s+|a\\s+|an\\s+)?(.+?)\\s+(?:from|on|in|using|at)\\s+" + SHOPS + "$");
    private static final Pattern RECORDER = Pattern.compile("^(?:record|start recording)\\s+(?:audio|my voice|a voice (?:note|recording|memo)|voice|sound|a recording)$|^start (?:a )?(?:voice|audio) (?:recording|memo|note)$|^open (?:the )?(?:voice |sound |audio )?recorder$");
    private static final Pattern SCREEN_REC = Pattern.compile("^(?:record|start recording)\\s+(?:my |the |this )?screen$|^start (?:a )?screen ?(?:recording|record|recorder)$|^screen ?record(?:ing)?$|^open (?:the )?screen recorder$");
    private static final Pattern WALLPAPER = Pattern.compile("^(?:set|change)\\s+(?:my\\s+|the\\s+|a\\s+|a new\\s+)?(?:home screen |lock screen )?wallpaper$");
    private static final Pattern APP_NOTIF = Pattern.compile("^(?:(?:turn|switch|shut)\\s+off|stop|mute|disable|block)\\s+(?:the\\s+|my\\s+)?(\\S.*?)\\s+(?:app\\s+)?notifications?$"
            + "|^(\\S.*?)\\s+(?:app\\s+)?(?:ke\\s+|ki\\s+)?notifications?\\s+(?:band|bandh|off|mute)\\s+(?:karo|kar do|kardo|karna)$");
    private static final Pattern RINGTONE = Pattern.compile("^(?:change|set)\\s+(?:my\\s+|the\\s+)?(?:ringtone|ring tone|notification sound|notification tone|alarm sound|alarm tone)$");
    /** "show my screen time", "how much time did I spend on my phone today": the Digital Wellbeing page. */
    private static final Pattern SCREEN_TIME = Pattern.compile("^(?:show|open|check)(?: me)?\\s+(?:my\\s+)?(?:screen time|phone usage|app usage|digital wellbeing)(?:\\s+today)?$"
            + "|^how much (?:screen time|time (?:did i spend|have i spent|i spent) on (?:my |the )?phone)(?: today)?(?: do i have| have i used)?$|^(?:my\\s+)?screen time(?:\\s+today)?$");
    /** "open my downloads", "open the last downloaded file". */
    private static final Pattern DOWNLOADS = Pattern.compile("^(?:open|show)(?: me)?\\s+(?:my\\s+|the\\s+)?(?:(?:last|latest|recent)\\s+)?(?:downloads|downloaded files?|download folder|downloads folder)$");
    private static final Pattern FONT = Pattern.compile("^(?:increase|decrease|change|reduce)\\s+(?:the\\s+)?(?:font|text)\\s+size$|^make (?:the )?(?:font|text) (?:bigger|smaller|larger)$|^(?:bigger|smaller|larger) (?:font|text)$");
    private static final Pattern QR = Pattern.compile("^(?:scan|read)\\s+(?:(?:a|the|this|my)\\s+)?(?:qr|qr code|barcode|bar code)$|^open (?:the )?(?:qr|qr code) (?:scanner|reader)$|^qr (?:code )?scan(?:ner)?$");
    private static final Pattern LAST_PHOTO = Pattern.compile("^(?:show|open)\\s+(?:me\\s+)?(?:my\\s+)?(?:last|latest|recent|newest)\\s+(?:photo|photos|picture|pictures|pics|pic|screenshot)$");
    private static final Pattern WIFI = Pattern.compile("^connect\\s+(?:to\\s+)?(?:my\\s+|the\\s+)?(.+?)\\s+(?:wi-?fi|wifi|wi fi|network)$|^connect\\s+to\\s+(?:the\\s+)?(?:wi-?fi|wifi|wi fi)\\s+(?:network\\s+)?(?:called\\s+|named\\s+)?(.+)$");
    private static final Pattern BT = Pattern.compile("^connect\\s+(?:to\\s+)?(?:my\\s+|the\\s+)?(.+?)(?:\\s+(?:on|via|over|with)\\s+bluetooth)?$");
    private static final Pattern BT_THING = Pattern.compile(".*\\b(?:earbuds|buds|earphones|headphones|headset|airpods|airdopes|speaker|soundbar|watch|band|car|neckband|pods|jbl|boat|bose|sony|noise|realme|oneplus)\\b.*");

    // "send …" that is not a text message
    private static final Pattern MONEY = Pattern.compile("^(?:send|transfer|give)\\s+(?:rs\\.?\\s*|rupees\\s+|₹\\s*)?(\\d[\\d,]*)\\s*(?:rupees|rs|bucks|inr)?\\s+(?:to)\\s+(.+)$"
            + "|^(?:send|transfer)\\s+(.+?)\\s+(?:rs\\.?\\s*|₹\\s*)?(\\d[\\d,]*)\\s*(?:rupees|rs|bucks|inr)$|^(?:send|transfer) money to (.+)$");
    /**
     * "send a message to papa saying i sent 1,500 rupees": a message about money is a message, never a payment. The
     * words before "saying" hold no amount: "send 500 rupees to rahul saying thanks for 2 tickets" is a payment.
     */
    private static final Pattern ABOUT_MONEY = Pattern.compile("^(?:send|transfer)\\s+(?:an?\\s+)?(?:whatsapp\\s+)?(?:message|msg|text|massage|sms|note|reply)\\b|^send\\s+[^\\d₹]*?\\s(?:saying|that)\\s.*\\d");
    private static final String NUM_WORD = "(?:a|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|fifteen|twenty|twenty five|thirty|forty|fifty|sixty|seventy|eighty|ninety)";
    private static final String SCALE = "(?:hundred|thousand|lakhs?|lacs?|crores?)";
    /** An amount said in words or with a scale: "2 thousand", "1 lakh", "5k", "five hundred", "fifty rupees". */
    private static final String SPOKEN = "(?:rs\\.?\\s*|rupees\\s+|₹\\s*)?(\\d[\\d,]*(?:\\.\\d+)?\\s*(?:k|" + SCALE + ")|(?:" + NUM_WORD + "\\s+)*" + SCALE + "(?:\\s+(?:and\\s+)?(?:" + NUM_WORD + "|" + SCALE + "))*"
            + "|" + NUM_WORD + "(?=\\s*(?:rupees|rs|bucks)\\b))\\s*(?:rupees|rs|bucks|inr)?";
    private static final String DIGITS = "(?:rs\\.?\\s*|rupees\\s+|₹\\s*)?(\\d[\\d,]*(?:\\.\\d+)?)\\s*(?:rupees|rs|bucks|inr)?";
    private static final String WALLET = "(?:gpay|g pay|google pay|phonepe|phone pe|paytm|upi|bhim)";
    /**
     * Payments said other ways, all refused: "send 2 thousand rupees to rahul", "pay 500 to rahul", "pay rahul 500",
     * "gpay 500 to rahul". Each is {amount, who} or {who, amount} by its group order below.
     */
    private static final Pattern MONEY_SAID = Pattern.compile("^(?:send|transfer|give)\\s+" + SPOKEN + "\\s+to\\s+(.+)$"
            + "|^(?:pay|" + WALLET + ")\\s+" + DIGITS + "\\s+to\\s+(.+)$"
            + "|^(?:pay|transfer|" + WALLET + ")\\s+(?!the\\b|my\\b|for\\b|bill|pin\\b|mpin\\b)([a-z']+(?:\\s+[a-z']+)?)\\s+" + DIGITS + "$");
    /** Words after the person in a refused payment ("rahul on gpay", "papa saying happy birthday"): not part of the name. */
    private static final Pattern AFTER_WHO = Pattern.compile("\\s+(?:saying|that|for|on|via|through|using|with)\\s.*$");
    /** Bills, recharges, bank balance and "send money": the owner does these in their UPI or bank app. */
    private static final Pattern PAY = Pattern.compile("^(?:pay|clear)\\s+(?:my\\s+|the\\s+|this month'?s?\\s+)?(?:(electricity|current|power|light|water|gas|phone|mobile|postpaid|internet|wifi|wi-fi|broadband|dth|credit card|card|rent|maintenance)\\s+)?(?:bills?|dues?|emi)$"
            + "|^(?:pay|clear)\\s+(?:my\\s+)?(rent|emi|credit card)$|^(?:do\\s+(?:a\\s+)?|make\\s+(?:a\\s+)?)?(recharge)(?:\\s+(?:my|the))?(?:\\s+(?:phone|mobile|number|sim|jio|airtel|vi|bsnl|dth|fastag|tata play))*(?:\\s+(?:for|with)\\s+\\d+)?$"
            + "|^recharge\\s+(?:my\\s+|the\\s+)?(?:phone|mobile|number|sim|jio|airtel|vi|bsnl|dth|fastag|tata play)(?:\\s+(?:number|connection))?(?:\\s+(?:for|with)\\s+\\d+)?$"
            + "|^(?:send|transfer|pay)\\s+(?:some\\s+)?money$|^(?:check|what(?:'s| is)|tell me|show)\\s+(?:my\\s+)?(?:bank\\s+|account\\s+|upi\\s+)?(balance)(?:\\s+in (?:my )?(?:bank|account))?$|^(?:my\\s+)?(bank balance)$");

    /** What Jarvis says for {@link VoiceCommand.Type#MONEY}: it never pays, and never reads a bank balance. Plain Java (unit-tested). */
    static String moneyWords(String target, String message) {
        if ("balance".equals(message)) return "Boss, I never open bank or UPI apps. Check your balance in your bank app, Google Pay or PhonePe yourself.";
        if ("bill".equals(message)) return "Boss, I never pay bills or recharges. Open Google Pay, PhonePe or Paytm and do it yourself; I can remind you later if you like.";
        return "Boss, I never send money. Open Google Pay, PhonePe or Paytm and pay " + (target == null || target.isEmpty() ? "" : target + " ") + "yourself.";
    }

    private static final String THIS = "(?:this|that|it)(?:\\s+(?:photo|picture|pic|image|page|screen|post|video|screenshot|message|reel|short|clip|song|track|playlist|album|movie|tweet|story|article|news|product|item|app|place))?";
    private static final Pattern SEND_THIS = Pattern.compile("^(?:send|share|forward)\\s+" + THIS + "\\s+(?:to|with)\\s+(.+?)(?:\\s+on whatsapp)?$");
    /** "Share this on WhatsApp": with no name, the owner picks the person there. */
    private static final Pattern SHARE_ON = Pattern.compile("^(?:send|share|post|forward)\\s+" + THIS + "\\s+(?:on|in|via|through|using|to|with)\\s+(whatsapp|instagram|telegram|facebook|messenger|snapchat|twitter|gmail|messages|bluetooth|quick share)$");
    private static final Pattern SEND_LINK = Pattern.compile("^(?:send|share|forward)\\s+(?:this|the|that)\\s+(?:link|url|website)\\s+(?:to|with)\\s+(.+?)(?:\\s+on whatsapp)?$|^send\\s+(.+?)\\s+(?:this|the|that)\\s+(?:link|url)$");
    private static final Pattern SEND_THING = Pattern.compile("^(?:send|share)\\s+(?:my\\s+|the\\s+|a\\s+|an\\s+)?(live location|current location|location|voice note|voice message|audio message|audio|sticker|gif|photo|photos|picture|pic|selfie|video|videos|document|file|pdf|contact)\\s+(?:to|with)\\s+(.+?)(?:\\s+on whatsapp)?$");

    /** {type, target, message} or null. */
    static String[] parse(String t) {
        Matcher m;
        String[] emoji = EmojiSend.parse(t); if (emoji != null) return emoji; // "send ravi a heart emoji"
        String[] comment = Comments.parse(t); if (comment != null) return new String[]{"SCREEN_CMD", comment[0], comment[1]};
        if ((m = MONEY.matcher(t)).matches() && !ABOUT_MONEY.matcher(t).find()) {
            String who = m.group(2) != null ? m.group(2) : m.group(3) != null ? m.group(3) : m.group(5);
            String amount = m.group(1) != null ? m.group(1) : m.group(4) != null ? m.group(4) : "";
            return new String[]{"MONEY", AFTER_WHO.matcher(who.trim()).replaceFirst(""), amount};
        }
        if ((m = MONEY_SAID.matcher(t)).matches()) {
            String who = m.group(2) != null ? m.group(2) : m.group(4) != null ? m.group(4) : m.group(5);
            String amount = m.group(1) != null ? m.group(1) : m.group(3) != null ? m.group(3) : m.group(6);
            return new String[]{"MONEY", AFTER_WHO.matcher(who.trim()).replaceFirst(""), amount.trim()};
        }
        if ((m = PAY.matcher(t)).matches()) return new String[]{"MONEY", "", t.contains("balance") ? "balance" : t.contains("money") ? "" : "bill"};
        if ((m = SEND_LINK.matcher(t)).matches()) return new String[]{"SHARE_LINK", (m.group(1) != null ? m.group(1) : m.group(2)).trim(), ""};
        if ((m = SHARE_ON.matcher(t)).matches()) return new String[]{"SCREEN_CMD", "share:" + m.group(1), ""};
        if ((m = SEND_THIS.matcher(t)).matches()) return new String[]{"SHARE_SCREEN", m.group(1).trim(), ""};
        if ((m = SEND_THING.matcher(t)).matches()) {
            String kind = m.group(1);
            String hint = kind.contains("location") ? "location" : Pattern.matches("voice note|voice message|audio message|audio", kind) ? "voice" : Pattern.matches("sticker|gif", kind) ? "sticker"
                    : Pattern.matches("document|file|pdf", kind) ? "document" : kind.equals("contact") ? "contact" : "photo";
            return new String[]{"OPEN_CHAT", m.group(2).trim(), hint};
        }
        String[] m14 = Moto14.parse(t); if (m14 != null) return m14; // "catch me up", "remember this", "what did i save about the hotel"
        String[] r13 = Voice13.parse(t); if (r13 != null) return r13; // "read my messages aloud", "stop reading messages", "emi for 5 lakh at 9 percent for 3 years"
        String[] fun = FunVoice.parse(t); // stopwatch, countdown, "what did I ask last", "pick a number between 1 and 10"
        if (fun != null) return fun;
        String[] more = MoreAnswers.parse(t); // tip, split a bill, age, days since, days left, world time/conversions in Hindi and Telugu
        if (more != null) return more;
        String[] handy = HandyVoice.parse(t); if (handy != null) return handy; // Hindi/Telugu shopping list, "light on karo", "pause the timer", "every 2 hours"
        String[] help = SpokenHelp.parse(t); if (help != null) return new String[]{help[0], help[1], ""}; // "what commands do you know", "setup check", "open jarvis setup"
        String[] daily = Daily12.parse(t); if (daily != null) return daily; // "good night jarvis", "shubh ratri", "alarm kitne baje hai", "give me some examples"
        String[] extra = Extra12.parse(t); if (extra != null) return extra; // "what date is next friday", "6 baje mein kitna time hai", "what day was 15 august 1947", "is 2028 a leap year"
        String[] talk = Talk12.parse(t); if (talk != null) return talk; // "abhi kitne baje hain", "ivvala e vaaram", "say that slower"
        if (STORAGE.matcher(t).matches()) return new String[]{"INFO", "storage", ""};
        if (TIMER_LEFT.matcher(t).matches()) return new String[]{"INFO", "timer_left", ""};
        if (t.contains(" timer") && TimerLeft.named(t) != null) return new String[]{"INFO", "timer_left", TimerLeft.named(t)}; // "how much time is left on the rice timer"
        if (REPEAT_ONE.matcher(t).matches()) return new String[]{"INFO", "repeat_song:one", ""};
        if (REPEAT_ALL.matcher(t).matches()) return new String[]{"INFO", "repeat_song:all", ""};
        if (REPEAT_OFF.matcher(t).matches()) return new String[]{"INFO", "repeat_song:off", ""};
        if ((m = SHUFFLE.matcher(t)).matches()) {
            String w = "";
            for (int g = 1; g <= m.groupCount() && w.isEmpty(); g++) if (m.group(g) != null) w = m.group(g);
            // "shuffle music" / "play songs on shuffle" also start a paused player; "shuffle on" / "enable shuffle" only flip the mode.
            return new String[]{"INFO", w.matches("off|disable|stop|no|unshuffle") ? "shuffle:off" : NewMediaShuffle.startsPlayback(t) ? "shuffle:play" : "shuffle:on", ""};
        }
        if ((m = EMAIL.matcher(t)).matches()) {
            String who = m.group(1) != null ? m.group(1) : m.group(3), body = m.group(2) != null ? m.group(2) : m.group(4);
            return new String[]{"EMAIL", who == null ? "" : who.trim(), body == null ? "" : body.trim()};
        }
        if (READ_MAIL.matcher(t).matches()) return new String[]{"READ_NOTIFICATIONS", "gmail", ""};
        // "how long to go" / "how long to get there" name no place, and "how long does it take to get ready / a passport" is
        // no trip: left for the fallbacks. A bare "get" / "go" is a route only to home ("how long to get home").
        if ((m = HOW_FAR.matcher(t)).matches() && !Pattern.matches("(?:go|get|reach|there|it|this|that|here|back|(?:get|go|be|become)\\s.*|(?:the )?(?:moon|sun|stars?|sky|space|mercury|venus|mars|jupiter|saturn|uranus|neptune|pluto|(?:nearest|closest) (?:star|planet|galaxy)|andromeda.*|proxima.*|chand|chanda mama|suraj|chandrudu|suryudu)(?: from (?:the )?earth)?)", m.group(1).trim())) return new String[]{"MAP_SEARCH", "dir:" + SpokenSearch.way(m.group(1)), ""};
        if ((m = NEAREST.matcher(t)).matches()) {
            String what = (m.group(1) != null ? m.group(1) : m.group(2)).trim();
            if (!what.isEmpty() && what.split(" ").length <= 5 && !Pattern.matches("(?:me|my .*|it|this|that|you|(?:planet|star|galaxy|country|continent)\\b.*)", what)) return new String[]{"MAP_SEARCH", what, ""};
        }
        if ((m = NEWS.matcher(t)).matches()) {
            String topic = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : "";
            if (!topic.matches("(?:good|bad|the|fake|any|some|no)")) return new String[]{"NEWS", topic.trim(), ""};
        }
        if ((m = CAL.matcher(t)).matches()) {
            String kind = m.group(1), rest = m.group(1) != null ? m.group(2) : m.group(3);
            String[] ev = event(kind, rest == null ? "" : rest);
            if (ev != null) return new String[]{"CAL_ADD", ev[0], ev[1]};
        }
        if ((m = RIDE.matcher(t)).matches()) {
            String app = m.group(1) == null ? "" : m.group(1), to = m.group(2) != null ? m.group(2) : m.group(3);
            return new String[]{"RIDE", app, to == null ? "" : to.trim()};
        }
        if ((m = ORDER.matcher(t)).matches()) return new String[]{"SEARCH", m.group(2).replace("big basket", "bigbasket").replace("domino's", "dominos"), m.group(1).trim()};
        if (RECORDER.matcher(t).matches()) return new String[]{"OPEN_SCREEN", "recorder", ""};
        if (SCREEN_REC.matcher(t).matches()) return new String[]{"OPEN_SCREEN", "screen_record", ""};
        if (WALLPAPER.matcher(t).matches()) return new String[]{"OPEN_SCREEN", "wallpaper", ""};
        if ((m = APP_NOTIF.matcher(t)).matches()) {
            String app = (m.group(1) != null ? m.group(1) : m.group(2)).trim();
            if (app.split(" ").length <= 3 && !app.matches("(?:.*\\b)?(?:all|the|my|these|those|every|any|some|phone|this|that|it|its|your|of|other|annoying|group|email|mail|app|apps)(?:\\b.*)?")) return new String[]{"OPEN_SCREEN", "notif:" + app, ""};
        }
        if (RINGTONE.matcher(t).matches()) return new String[]{"OPEN_SCREEN", "sound", ""};
        if (FONT.matcher(t).matches()) return new String[]{"OPEN_SCREEN", "font", ""};
        if (SCREEN_TIME.matcher(t).matches()) return new String[]{"OPEN_SCREEN", "screen_time", ""};
        if (DOWNLOADS.matcher(t).matches()) return new String[]{"OPEN_SCREEN", "downloads", ""};
        if (QR.matcher(t).matches()) return new String[]{"OPEN_SCREEN", "qr", ""};
        if (LAST_PHOTO.matcher(t).matches()) return new String[]{"OPEN_SCREEN", "gallery", ""};
        if ((m = WIFI.matcher(t)).matches()) {
            String name = (m.group(1) != null ? m.group(1) : m.group(2)).trim();
            if (!name.isEmpty() && name.split(" ").length <= 5) return new String[]{"CONNECT", "wifi", name};
        }
        if ((m = BT.matcher(t)).matches() && (BT_THING.matcher(m.group(1)).matches() || t.contains("bluetooth")) && !Pattern.matches("(?:to )?(?:the )?(?:internet|wi-?fi|wifi|bluetooth)", m.group(1))) {
            return new String[]{"CONNECT", "bluetooth", m.group(1).trim()};
        }
        return null;
    }

    /**
     * {spec, title} for a calendar event: spec like Reminders ("tomorrow 10:00", "dow:5 15:00", "date:12-25 18:00", "today 15:30",
     * or "" for no time), and "+90" behind it when it was said how many minutes it lasts. The day words (tomorrow, a weekday, "on the 15th") are read first and left out of the title, even
     * when nothing else is said ("add a meeting tomorrow at 3 pm" is "Meeting" tomorrow at 15:00).
     */
    static String[] event(String kind, String rest) {
        String r = rest.trim();
        Matcher until = UNTIL.matcher(r), lasts = LASTS.matcher(r); // "from 5 to 6", "for 2 hours"
        int minutes = 0;
        if (until.find()) {
            String half = until.group(3) == null ? until.group(6) : until.group(3);
            int from = clock(until.group(1), until.group(2), half), to = clock(until.group(4), until.group(5), until.group(6) == null ? half : until.group(6));
            if (from >= 0 && to >= 0) {
                minutes = ((to - from) % 720 + 720) % 720;
                r = (r.substring(0, until.start()) + "at " + until.group(1) + (until.group(2) == null ? "" : ":" + until.group(2)) + (half == null ? "" : " " + half) + r.substring(until.end())).trim();
            }
        } else if (lasts.find()) {
            minutes = Math.max(0, AskUnclear.length(lasts.group(1)) / 60);
            if (minutes > 0) r = (r.substring(0, lasts.start()) + r.substring(lasts.end())).trim();
        }
        String[] dated = r.isEmpty() ? null : Reminders.parseWhen("remind me " + r, true);
        String spec = "", left = r;
        if (dated != null) {
            spec = dated[0]; left = dated[1];
            // "a meeting tomorrow at 3": parseWhen puts a bare hour of 1 to 7 in the afternoon (as for today below).
        }
        else {
            String r2 = " " + Spoken.numbers(r) + " ";
            Matcher tm = TIME_AP.matcher(r2);
            boolean ap = tm.find();
            if (!ap) { tm = TIME_AT.matcher(r2); if (!tm.find()) tm = null; }
            if (tm != null) {
                int h = Integer.parseInt(tm.group(1)), mi = tm.group(2) == null ? 0 : Integer.parseInt(tm.group(2));
                if (ap) {
                    String a = tm.group(3);
                    if (a.startsWith("p") && h < 12) h += 12;
                    if (a.startsWith("a") && h == 12) h = 0;
                } else if (h >= 1 && h <= 7) h += 12; // "a meeting at 3" is in the afternoon
                if (h > 23 || mi > 59) return null;
                spec = String.format(Locale.ROOT, "today %02d:%02d", h, mi);
                left = Pattern.replaceFirst(Pattern.replaceAll(r2.replace(tm.group(), " "), "\\s+", " ").trim(), "\\s*\\btoday$", "", "^today\\s*", "");
            }
        }
        left = Pattern.replaceFirst(left, "^(?:called|named|about|for|titled)\\s+", "").trim();
        String title;
        if (kind == null) title = left.replaceFirst("^(?:an?|the)\\s+(?=\\S)", ""); // "add dentist on friday to my calendar"
        else if (kind.equals("calendar event") || kind.equals("event")) title = left.isEmpty() ? "" : cap(left);
        else title = cap(kind) + (left.isEmpty() ? "" : " " + left);
        if (kind == null && title.isEmpty()) return null;
        return new String[]{spec.isEmpty() || minutes == 0 ? spec : spec + "+" + minutes, title};
    }

    private static final Pattern UNTIL = Pattern.compile("\\b(?:from\\s+|between\\s+)(\\d{1,2})(?:[: .](\\d{2}))?\\s*(am|pm)?\\s+(?:to|till|until|and)\\s+(\\d{1,2})(?:[: .](\\d{2}))?\\s*(am|pm)?(?!\\S)"), LASTS = Pattern.compile("(?:^|\\s+)for\\s+((?:an?|one|two|three|half an|\\d{1,3})\\s+(?:hours?|minutes?))(?!\\S)");

    /** Minutes since midnight or noon ("6", "30", "pm"): only for how long it lasts; -1 when it is no time. */
    private static int clock(String h, String m, String half) {
        int hour = Integer.parseInt(h), min = m == null ? 0 : Integer.parseInt(m);
        return hour > 23 || min > 59 ? -1 : hour % 12 * 60 + min;
    }

    private static final Pattern TIME_AP = Pattern.compile("\\s(?:at\\s+)?(\\d{1,2})(?:[:.](\\d{2}))?\\s*(am|pm|a m|p m)(?=\\s)");
    private static final Pattern TIME_AT = Pattern.compile("\\sat\\s+(\\d{1,2})(?:[:.](\\d{2}))?(?=\\s)");

    private static String cap(String w) { return w.isEmpty() ? w : Character.toUpperCase(w.charAt(0)) + w.substring(1); }

    /** "Boss, 23.4 GB free of 128 GB. That's 18% free." */
    static String storageWords(long free, long total) {
        if (total <= 0) return "Boss, I couldn't read the storage.";
        double gb = 1024.0 * 1024 * 1024;
        int pct = (int) Math.round(free * 100.0 / total);
        String f = free >= 10 * gb ? String.valueOf(Math.round(free / gb)) : String.format(Locale.ROOT, "%.1f", free / gb);
        return "Boss, " + f + " GB free of " + Math.round(total / gb) + " GB. That's " + pct + "% free." + (pct < 10 ? " It's almost full; clearing big videos or app caches helps." : "");
    }

    /** Headlines from a Google News RSS page, without the "- Source" endings, at most max. */
    static List<String> headlines(String xml, int max) {
        List<String> out = new ArrayList<>();
        if (xml == null) return out;
        Matcher m = Pattern.compile("(?s)<item>.*?<title>(.*?)</title>").matcher(xml);
        while (m.find() && out.size() < max) {
            String h = m.group(1).replaceAll("(?s)<!\\[CDATA\\[(.*?)]]>", "$1").replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'")
                    .replace("&lt;", "<").replace("&gt;", ">").replaceAll("\\s+-\\s+[^-]{2,40}$", "").trim();
            if (!h.isEmpty() && !out.contains(h)) out.add(h);
        }
        return out;
    }

    /** The visible row to tap for a spoken Wi-Fi or Bluetooth name ("home" → "Home_5G", "my earbuds" → "boAt Airdopes 141"). Null if none. */
    static String pickRow(List<String> shown, String name, boolean bluetooth) {
        String want = name.toLowerCase(Locale.ROOT).replaceAll("\\b(?:my|the|wi-?fi|wifi|network|bluetooth)\\b", " ").replaceAll("\\s+", " ").trim();
        String best = null;
        for (String s : shown) {
            String l = s.toLowerCase(Locale.ROOT).replace('_', ' ').replace('-', ' ');
            if (s.length() > 40 || l.matches("(?:on|off|connected|saved|paired devices|available devices|pair new device|see all|settings|wi-?fi|bluetooth|use wi-?fi|use bluetooth)")) continue;
            boolean all = !want.isEmpty();
            for (String w : want.split(" ")) if (w.length() > 1 && !l.contains(w)) { all = false; break; }
            if (all) return s;
            if (bluetooth && best == null && want.matches(".*\\b(?:earbuds|buds|earphones|headphones|headset|pods|neckband)\\b.*")
                    && l.matches(".*\\b(?:buds|airdopes|pods|airpods|earbuds|headphones|headset|wh-|wf-|nord|rockerz|neckband|bassheads|jbl|soundcore)\\b.*")) best = s;
            if (bluetooth && best == null && want.matches(".*\\bspeaker\\b.*") && l.matches(".*\\b(?:speaker|stone|jbl|flip|charge|soundbar|echo)\\b.*")) best = s;
            if (bluetooth && best == null && want.matches(".*\\bwatch\\b.*") && l.matches(".*\\b(?:watch|band|fit)\\b.*")) best = s;
        }
        return best;
    }

    /** What to tap in WhatsApp after opening the chat, for things Jarvis can't attach by itself. */
    static String attachHint(String kind) {
        switch (kind == null ? "" : kind) {
            case "location": return "Tap the clip, then Location, and send your current location, Boss.";
            case "voice": return "Hold the mic button while you speak, then let go to send, Boss.";
            case "sticker": return "Tap the emoji button for stickers and GIFs, Boss.";
            case "document": return "Tap the clip, then Document, Boss.";
            case "contact": return "Tap the clip, then Contact, Boss.";
            case "photo": return "Tap the clip, then Gallery or Camera, Boss.";
            default: return "";
        }
    }

    // ---------- "message Amma I'm coming", "tell Ravi I'll be late": where the name ends is found with the contacts ----------
    private static final Pattern NAME_THEN_TEXT = Pattern.compile("^(?:message|msg|text|tell|whatsapp|whats app|ping|send)\\s+(.+)$");

    private static final Pattern SPLIT_LEAD = Pattern.compile("^(?:(?:a|an)\\s+)?(?:(?:whatsapp|whats app)\\s+)?(?:(?:message|msg|text)\\s+)?(?:to\\s+)?");
    private static final Pattern SPLIT_APP_START = Pattern.compile("^(?:an?\\s+(?:message|msg|text)\\s+)?(?:on|in|via|through|over|using)\\s+(?:whatsapp|whats app)\\s+(?=\\S)");
    /** "message ravi on telegram are you coming": not for WhatsApp, and "on telegram" is no part of the words. */
    private static final Pattern SPLIT_OTHER_APP = Pattern.compile("^\\S+(?:\\s+\\S+){0,2}?\\s+(?:on|in|via|through|over|using)\\s+(?:telegram|instagram|insta|signal|messenger|facebook|snapchat|discord)\\b.*");
    private static final Pattern SPLIT_APP_END = Pattern.compile("\\s+(?:on|in|via|through|over|using)\\s+(?:whatsapp|whats app)$");

    /** "whatsapp open chesi priya ki hi cheppu": the app is opened, nobody is called "open chesi priya". */
    private static final Pattern WHATSAPP_OPENED = Pattern.compile("^whats\\s?app\\s+(?:open|kholo|khol|kholke|kholkar|teruvu|teruv|terichi|terchi)\\b");

    /** {name, words} splits to try, longest name first (at most 3 words of name). Empty when it isn't that kind of sentence. */
    static List<String[]> messageSplits(String t) {
        List<String[]> out = new ArrayList<>();
        // "jarvis message to amit bring milk", "please text papa i'm coming": the name and the polite start are no part of it.
        String said = t == null ? "" : VoicePatterns.stripRepeated(VoicePatterns.WAKE_START.matcher(t.trim()).replaceFirst(""), VoiceCommand.POLITE_START);
        Matcher m = NAME_THEN_TEXT.matcher(said);
        if (!m.matches() || WHATSAPP_OPENED.matcher(said).find()) return out;
        // "tell ravi good morning on whatsapp", "send whatsapp message to ravi hello": the app and "message to" are no part of it.
        String rest = SPLIT_APP_END.matcher(SPLIT_LEAD.matcher(m.group(1)).replaceFirst("")).replaceFirst("");
        if (rest.isEmpty() || SPLIT_OTHER_APP.matcher(rest).matches()) return out;
        String[] w = rest.split("\\s+");
        for (int n = Math.min(3, w.length); n >= 1; n--) {
            StringBuilder name = new StringBuilder(), text = new StringBuilder();
            for (int i = 0; i < w.length; i++) (i < n ? name : text).append(i == 0 || i == n ? "" : " ").append(w[i]);
            String words = SPLIT_APP_START.matcher(text).replaceFirst("").replaceFirst("^(?:that|saying|to say|ki)\\s+", "").trim();
            if (words.matches("to\\s+[a-z].*")) words = "please " + words.substring(3); // "text ravi to pick up milk": "please pick up milk"
            if (rest.matches("[a-z]+\\s+(?:and|aur|mariyu)\\s+(?:call|phone|message|text|open|set|play|turn)\\s.*")) continue; // "message ravi and call suresh"
            if (n != 2 && SomeonesKin.cutShort(w)) continue; // "tell priya's dad ...": not Priya
            if (words.matches("ki|ko|ku|ka|di|nunchi|se")) { if (n > 1) continue; words = ""; } // "message pampesava ravi ki", "message ravi ki"
            if (name.toString().matches("(?:me|us|him|her|them|my|the|a|an|about|you)|(?:me|us)\\s.*|.*\\b(?:gaya|kya|vellinda|pahuncha|vachinda|vachindi|chaduvu|aaya|chesada|chesava|pettava|pampava|pampesava|kaadu|nahi)\\b.*")) continue; // "tell me when ravi messages"
            out.add(new String[]{name.toString(), words});
        }
        return out;
    }

    private static final Pattern QUESTION = Pattern.compile("^(?:who|what|whats|what's|when|where|why|how|which|whose|is|are|was|were|can|could|does|do|did|will|should|define|meaning of|tell me about|explain|translate)\\b.{3,}");

    /** True for a question worth looking up ("who is the prime minister of india", "what does serendipity mean"). */
    static boolean isQuestion(String t) {
        String q = t == null ? "" : t.trim().toLowerCase(Locale.ROOT);
        return QUESTION.matcher(q).matches() && q.split("\\s+").length >= 3;
    }

    /** A short e-mail subject from what to write: its first few words. */
    static String subject(String body) {
        String b = body == null ? "" : body.trim().replaceFirst("^(?:that|about)\\s+", "");
        if (b.isEmpty()) return "";
        String[] w = b.split("\\s+");
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < Math.min(6, w.length); i++) s.append(i == 0 ? "" : " ").append(w[i]);
        return cap(s.toString().replaceAll("[.,!?]+$", ""));
    }

    /** The page as text (up to 256 KB), or null. Call off the main thread. */
    static String fetch(String url) {
        try { return page(url); } catch (Exception e) { ErrorLog.ignored("Everyday.fetch", e); return null; }
    }

    /** The page as text (up to 256 KB). Throws why it couldn't be read ({@link NetAnswer.NotThere} for a 404). Off the main thread. */
    static String page(String url) throws java.io.IOException {
        long started = System.nanoTime();
        java.net.HttpURLConnection h = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
        h.setConnectTimeout(8000); h.setReadTimeout(10000);
        try {
            h.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) KALKI");
            int code = h.getResponseCode();
            if (code == 404) throw new NetAnswer.NotThere();
            if (code < 200 || code >= 300) throw new java.io.IOException("HTTP " + code); // an error page is not news
            try (java.io.InputStream in = h.getInputStream()) {
                java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream(); byte[] buf = new byte[8192]; int n;
                while ((n = in.read(buf)) > 0 && b.size() < 256 * 1024) { b.write(buf, 0, n); NetAnswer.checkTime(started); }
                return b.toString("UTF-8");
            }
        } finally { h.disconnect(); }
    }

    /** Google News address for the top stories (India, English) or one topic. */
    static String newsUrl(String topic) {
        try {
            return topic == null || topic.isEmpty() ? "https://news.google.com/rss?hl=en-IN&gl=IN&ceid=IN:en"
                    : "https://news.google.com/rss/search?q=" + java.net.URLEncoder.encode(topic, "UTF-8") + "&hl=en-IN&gl=IN&ceid=IN:en";
        } catch (Exception e) { return "https://news.google.com/rss?hl=en-IN&gl=IN&ceid=IN:en"; }
    }

    /** What to say for the headlines. */
    static String newsWords(String topic, List<String> heads) {
        if (heads.isEmpty()) return "Boss, I couldn't get the news right now.";
        StringBuilder b = new StringBuilder(topic == null || topic.isEmpty() ? "Here's the top news. " : "Here's the latest about " + topic + ". ");
        for (int i = 0; i < heads.size(); i++) b.append(heads.get(i)).append(". ");
        return b.toString().trim();
    }
}
