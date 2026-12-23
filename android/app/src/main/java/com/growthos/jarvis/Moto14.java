package com.growthos.jarvis;

import android.content.Context;
import android.content.pm.PackageManager;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Motorola-style helpers, built to stay light: nothing runs in the background, nothing is loaded until asked, no network.
 *
 * - Catch me up: "what did I miss" gives one short summary of new missed calls and messages, grouped by app and person.
 * - Remember this: "remember this" keeps the words on the screen (never from bank or password apps, never codes or
 *   passwords), "what did I save about the hotel" finds them again. At most 50, about 600 letters each, in one small file.
 * - Clean dictation: a message's stutters and spoken corrections go ("meet at 5 no 6" becomes "meet at 6").
 * - Next move: "what can I do here" suggests 2 or 3 steps for the screen, with the screen look that already exists.
 */
final class Moto14 {
    private Moto14() { }

    // ---------- what was said ----------

    private static final String LEAD = "^(?:please |jarvis |hey jarvis |ok |okay |)";
    private static final Pattern CATCH_UP = Pattern.compile(LEAD + "(?:catch me up|catch up|what did i miss|what have i missed|what all did i miss"
            + "|anything new|any updates|any news for me|what's new|whats new|give me a catch up|kya miss hua|kya miss kiya|maine kya miss kiya"
            + "|kuch naya hai|kuch new hai|emi miss ayyanu|emaina kotta undi)(?: for me| today| boss| jarvis| please)*$");
    private static final Pattern SAVE = Pattern.compile(LEAD + "(?:remember (?:this|this screen|this page|what's on (?:the |my |)screen|whats on (?:the |my |)screen|what is on (?:the |my |)screen)"
            + "|save (?:this screen|this page|what's on (?:the |my |)screen|whats on (?:the |my |)screen|the screen)"
            + "|(?:ye |yeh |isse |ise |is screen ko |)yaad rakho|(?:ye |yeh |isse |)yaad rakh lo|(?:idi |ee screen |)gurtu pettuko|(?:idi |)gurthu pettuko)(?: for me| please| boss| jarvis)*$");
    private static final Pattern FIND = Pattern.compile(LEAD + "(?:what did i save|what have i saved|find what i saved|show what i saved|what was saved|find the screen i saved|find my saved screen)"
            + "(?: about| for| on| with)? ?(.*)$");
    private static final Pattern LIST = Pattern.compile(LEAD + "(?:show |read |list |)(?:my |all my |)saved screens?$");
    private static final Pattern FORGET = Pattern.compile(LEAD + "(?:forget|delete|clear|remove|erase) (?:what i saved|everything i saved|my saved screens?|all saved screens?|the saved screens?)$");

    private static final Pattern NEXT_MOVE = Pattern.compile(LEAD + "(?:what can i do (?:here|now|on this (?:screen|page|app))|what (?:should|can) i do (?:next|here|now)|what next|what's next for me|whats next for me"
            + "|(?:suggest|give me|tell me) (?:the |my |some |)next (?:step|steps|move|moves)|what's my next move|whats my next move|my next move|next move"
            + "|(?:ab|aage|yahan) kya karu|ab kya karna hai|aage kya karna hai|ippudu emi cheyali|ikkada emi cheyali)(?: here| boss| jarvis| please)*$");
    /** The question for the screen look ("next move"): a few useful steps for the screen the owner is on. */
    static final String NEXT_MOVE_ASK = "Suggest the 2 or 3 most useful next steps I could take on this screen, most useful first, each in a few words. "
            + "Only steps that fit what is on the screen. Then say: just tell me which one.";

    /** "is this a scam", "ye message fraud hai kya": a careful look at the message, call or page on the screen. */
    private static final Pattern SCAM = Pattern.compile(LEAD + "(?:is (?:this|that|it) (?:a |an |)(?:scam|fraud|fake|real|genuine|safe|legit|spam)(?: message| link| call| site| website| page| email| mail| offer)?"
            + "|is (?:this|that) (?:message|link|email|mail|site|website|page|offer|call|sms) (?:a |)(?:scam|fraud|fake|real|genuine|safe|legit|spam)"
            + "|check (?:if |whether )?(?:this|that|it) is (?:a )?(?:scam|fraud|fake|safe)|scam check|check (?:this|that) for (?:a )?(?:scam|fraud)"
            + "|(?:ye|yeh) (?:message |link |call |)(?:fraud|scam|fake|asli|sahi) (?:hai|he)(?: kya)?|kya (?:ye|yeh) (?:message |link |)(?:fraud|scam|fake|asli) (?:hai|he)"
            + "|idi (?:scam|fraud|fake|nijama|nijamena)(?: aa| a|)?)(?: boss| jarvis| please)*$");
    static final String SCAM_ASK = "Check the message, call screen or page on this screen for signs of a scam: urgency or threats, prizes, unknown links, "
            + "a sender pretending to be a bank, courier or company, or a request for an OTP, PIN, password or money. Answer in 2 short sentences: "
            + "first say likely safe, not sure, or likely a scam, then the main reason. If it asks for an OTP, PIN or money, tell me not to share or pay.";
    /** "what should I reply", "kya jawab du": two short replies for the chat on the screen. */
    private static final Pattern REPLY_IDEAS = Pattern.compile(LEAD + "(?:what should i (?:reply|say back|answer|write back)(?: to (?:this|him|her|them|this message))?|what do i (?:reply|say back)"
            + "|suggest (?:a |some |)(?:reply|replies|answer)|help me (?:reply|answer|respond)(?: to (?:this|this message|him|her|them))?|give me (?:a |some )?reply ideas"
            + "|kya reply karu|kya reply karun|kya jawab du|kya jawab doon|kya likhu|emi reply ivvali|emi cheppali|emi rayali)(?: boss| jarvis| please)*$");
    static final String REPLY_IDEAS_ASK = "Read the latest message I got in this chat. Suggest 2 short replies I could send, in the same language and tone, "
            + "numbered one and two. Say only the replies.";
    /** "what does this mean", "iska matlab kya hai": the screen explained simply. */
    private static final Pattern EXPLAIN = Pattern.compile(LEAD + "(?:what does (?:this|that|it) (?:mean|say)|explain (?:this|that|it)(?: to me)?(?: simply| in simple words)?"
            + "|(?:ye|yeh|iska|is ka) (?:kya )?(?:matlab|meaning) (?:kya )?(?:hai|he)|(?:ye |yeh |)samjhao|idi ardham enti|deeni ardham enti|deeni meaning enti)(?: boss| jarvis| please)*$");
    /** "who is calling", "kaun call kar raha hai": says who is ringing now, if a call is. */
    private static final Pattern CALLER = Pattern.compile(LEAD + "(?:who(?: is|'s|s) (?:calling|ringing|on the line)(?: me)?(?: now)?|who is this calling|kaun call kar (?:raha|rahi) hai|kiska (?:call|phone) (?:hai|aa raha hai|aaya hai)"
            + "|call (?:pe |par )?kaun hai|evaru call chestunnaru|call evaridi|evaru phone chestunnaru)(?: boss| jarvis| please)*$");
    static final String EXPLAIN_ASK = "Explain simply what this message or screen means, in 2 or 3 short spoken sentences.";

    /** {"INFO", "moto14:...", payload}, a screen look for "what can I do here", or null. */
    /** One quick look first, so the many commands that are none of these skip the rules below (no slowdown). */
    // "set an alarm for 6 every day", "set a weekday alarm for 7 am", "alarm at 6:30 on weekdays".
    private static final Pattern REPEAT_ALARM = Pattern.compile("^(?:please\\s+)?(?:(?:set|put|keep|make|create|add)\\s+(?:me\\s+)?(?:an?\\s+)?)?(?:(daily|everyday|every day|weekday|weekend|repeating)\\s+)?alarm\\s+(?:for|at)\\s+(\\d{1,2})(?:[:. ](\\d{2}))?\\s*(am|pm|a\\.m\\.|p\\.m\\.|in the morning|in the evening|at night)?"
            + "(?:\\s+(every\\s*day|daily|each day|on weekdays|every weekday|weekdays|on weekends|every weekend|weekends|monday to friday|from monday to friday))?$");

    private static final Pattern REPEAT_FIRST = Pattern.compile("^(?:please\\s+)?(?:(?:set|put|keep|make|create|add)\\s+(?:me\\s+)?(?:an?\\s+)?)?(?:repeating\\s+)?alarm\\s+(?:for\\s+|on\\s+)?"
            + "(every\\s*day|daily|each day|weekdays|every weekday|weekends|every weekend|monday to friday)\\s+(?:at\\s+)?(\\d{1,2}(?:[:. ]\\d{2})?(?:\\s*(?:am|pm|in the morning|in the evening|at night))?)$");

    /** {"ALARM", "06:00", "daily" | "weekdays" | "weekends"} for an alarm said to repeat, or null. */
    static String[] repeatingAlarm(String t) {
        Matcher m = REPEAT_ALARM.matcher(t);
        if (!m.matches()) {
            // "set an alarm for weekdays at 6", "alarm every day at 7 am": the repeat said before the time.
            Matcher f = REPEAT_FIRST.matcher(t);
            if (!f.matches() || !(m = REPEAT_ALARM.matcher("alarm at " + f.group(2) + " " + f.group(1))).matches()) return null;
        }
        String said = (m.group(1) == null ? "" : m.group(1)) + " " + (m.group(5) == null ? "" : m.group(5));
        String repeat = said.contains("weekday") || said.contains("friday") ? "weekdays" : said.contains("weekend") ? "weekends" : said.matches(".*\\b(?:day|daily|everyday|repeating)\\b.*") ? "daily" : null;
        if (repeat == null) return null;
        String clock = VoiceCommand.clock(m.group(2), m.group(3), m.group(4));
        return clock == null ? null : new String[]{"ALARM", clock, repeat};
    }

    private static final Pattern MAYBE = Pattern.compile("catch|miss|new|updat|remember|save|yaad|gurt|forget|delete|clear|remove|erase|next|do |do$|karu|karna|cheyali|kotta");
    /** Cheap gate for the screen looks below: they are short and hold one of these words. */
    private static final String[] LOOK_WORDS = {"scam", "fraud", "fake", "real", "safe", "legit", "spam", "genuine", "asli", "sahi", "nijam",
            "reply", "answer", "respond", "back", "jawab", "likhu", "cheppali", "rayali", "mean", "explain", "matlab", "samjhao", "ardham", "call", "ringing", "phone"};

    private static String[] screenLook(String t) {
        if (t.length() > 48) return null;
        boolean maybe = false;
        for (String w : LOOK_WORDS) if (t.contains(w)) { maybe = true; break; }
        if (!maybe) return null;
        if (SCAM.matcher(t).matches()) return new String[]{"SCREEN_LOOK", SCAM_ASK, ""};
        if (REPLY_IDEAS.matcher(t).matches()) return new String[]{"SCREEN_LOOK", REPLY_IDEAS_ASK, ""};
        if (EXPLAIN.matcher(t).matches()) return new String[]{"SCREEN_LOOK", EXPLAIN_ASK, ""};
        if (CALLER.matcher(t).matches()) return new String[]{"INFO", "moto14:caller", ""};
        return null;
    }

    private static final Pattern TORCH_LOW = Pattern.compile("^(?:dim|lower)\\s+(?:the\\s+|my\\s+)?(?:torch|flashlight)$|^(?:make\\s+)?(?:the\\s+)?(?:torch|flashlight)\\s+(?:dimmer|a bit dimmer|less bright|softer|low|lower)$"
            + "|^(?:dim|low|soft)\\s+(?:torch|flashlight)(?:\\s+(?:on|please))?$|^(?:torch|flashlight)\\s+(?:thoda\\s+|thodi\\s+)?(?:kam|dheema|dhima|halka|halki)\\s+(?:karo|kar do|kardo)$|^(?:torch|flashlight)\\s+(?:takkuva|thagginchu|takkuva cheyi)$");
    private static final Pattern TORCH_HIGH = Pattern.compile("^(?:brighten|max)\\s+(?:the\\s+|my\\s+)?(?:torch|flashlight)$|^(?:make\\s+)?(?:the\\s+)?(?:torch|flashlight)\\s+(?:brighter|full brightness|full|max|maximum)$"
            + "|^(?:bright|full|max)\\s+(?:torch|flashlight)(?:\\s+(?:on|please))?$|^(?:torch|flashlight)\\s+(?:full|tez|zyada|jyada|poori|puri)\\s+(?:karo|kar do|kardo)$|^(?:torch|flashlight)\\s+(?:ekkuva|ekkuva cheyi|full cheyi)$");

    static String[] parse(String t) {
        String[] care = CareLine.parse(t); if (care != null) return care; // "i want to die": kind words and the 14416 line, before anything else
        if (t == null || t.isEmpty()) return null;
        if (t.contains("alarm")) { String[] a = repeatingAlarm(t); if (a != null) return a; }
        String[] sos = EmergencyDial.parse(t); if (sos != null) return sos; // "call an ambulance", "police ko call karo": the dialer at once
        String[] busy = BusyReply.parse(t); if (busy != null) return busy; // "reject and send a message", "busy hoon bolo"
        String[] ai = AiVoice.parse(t); if (ai != null) return ai; // "which model are you using", "switch to claude", "gemini use karo"
        String[] lang = AnswerLanguage.parse(t); if (lang != null) return lang; // "speak in hindi", "telugu lo matladu"
        String[] nt = NoTrade.parse(t); if (nt != null) return nt; // "buy 10 reliance shares": refused, the step stays yours
        String[] cb = CallBits.parse(t); if (cb != null) return cb; // "block the last caller", "record this call", "how long has my phone been on"
        String[] md = MonthDays.parse(t); if (md != null) return md; // "how many days in february"
        String[] fq = FactsAndQuotes.parse(t); if (fq != null) return fq; // "tell me a fun fact", "quote of the day" (no internet needed)
        String[] joke = Jokes.parse(t); if (joke != null) return joke; // "tell me a joke", "ek joke sunao" (no internet needed)
        String[] free = FreeAnswers.parse(t); if (free != null) return free; // "meaning of serendipity", "100 dollars in rupees", "bitcoin price", "generate a password"
        String[] gst = Gst.parse(t); if (gst != null) return gst; // "18% gst on 5000", "5900 including 18 gst"
        String[] numSend = ContactNumber.parseSend(t); if (numSend != null) return numSend; // "send ravi's number to amma"
        String[] num = ContactNumber.parse(t); if (num != null) return num; // "what's ravi's number", "ravi ka number batao"
        String[] flip = FlipToSilence.parse(t); if (flip != null) return flip; // "turn off flip to silence"
        String[] flipDnd = FlipForDnd.parse(t); if (flipDnd != null) return flipDnd; // "turn on flip for dnd"
        String[] chop = ChopTorch.parse(t); if (chop != null) return chop; // "turn on chop for torch"
        String[] twist = TwistCamera.parse(t); if (twist != null) return twist; // "turn on twist for camera"
        String[] moves = MotoGestures.parse(t); if (moves != null) return moves; // "which gestures are on"
        String[] upd = SystemUpdate.parse(t); if (upd != null) return upd; // "check for updates", "is there a software update"
        String[] appUpd = AppUpdate.parse(t); if (appUpd != null) return appUpd; // "update whatsapp", "update my apps"
        String[] timed = TimedPhoto.parse(t); if (timed != null) return timed; // "take a selfie in 3 seconds"
        String[] cook = CookTimer.parse(t); if (cook != null) return cook; // "set a timer for pasta", "maggi timer"
        String[] monthly = MonthlyReminder.parse(t); if (monthly != null) return monthly; // "remind me on the 1st of every month"
        String[] news = NewFeatures.parse(t); if (news != null) return news; // "what's new in jarvis"
        String[] fix = FixIt.parse(t); if (fix != null) return fix; // "wifi is not working", "my internet is slow"
        String[] secret = SecretShare.parse(t); if (secret != null) return secret; // "send ravi the otp": never
        String[] ann = CallAnnounce.parse(t); if (ann != null) return ann; // "announce calls", "stop announcing calls"
        String[] later = TimeLater.parse(t); if (later != null) return later; // "what time will it be in 3 hours"
        String[] water = WaterLog.parse(t); if (water != null) return water; // "i drank a glass of water"
        String[] life = LifeLog.parse(t); if (life != null) return life; // "i lent ravi 500", "did i take my medicine", "whose birthday is next"
        String[] move = ReminderMove.parse(t); if (move != null) return move; // "move my 5 pm reminder to 6"
        String[] shop = Groceries.parse(t); if (shop != null) return shop; // "order groceries", "sabzi mangao"
        String[] food = FoodOrder.parse(t); if (food != null) return food; // "order biryani", "khana order karo"
        String[] fest = Festivals.parse(t); if (fest != null) return fest; // "how many days until diwali", "holi kab hai"
        String[] sky = SkyInfo.parse(t); if (sky != null) return sky; // "what time is sunset", "air quality", "weather this week"
        String[] page = PhonePages.parse(t); if (page != null) return page; // "always on display", "long screenshot", "is my phone secure"
        String[] place = PlaceReminder.parse(t); if (place != null) return place; // "remind me to call ravi when i reach home"
        String[] song = SongSearch.parse(t); if (song != null) return song; // "identify this song", "shazam this", "ye gaana pehchano"
        String[] data = DataUsage.parse(t); if (data != null) return data; // "how much data have i used today", "aaj kitna data use hua"
        String[] use = AppUsage.parse(t); if (use != null) return use; // "how long have i used instagram today"
        String[] st = PhoneStatus14.parse(t); if (st != null) return st; // "am i on wifi", "how much ram is free", "which phone is this"
        if (t.contains("torch") || t.contains("flashlight")) { // "dim the torch", "torch full karo" (Android 13+ phones with a dimmable torch)
            if (TORCH_LOW.matcher(t).matches()) return new String[]{"INFO", "moto14:torch", "low"};
            if (TORCH_HIGH.matcher(t).matches()) return new String[]{"INFO", "moto14:torch", "high"};
        }
        String[] look = screenLook(t);
        if (look != null) return look;
        if (!MAYBE.matcher(t).find()) return null;
        if (CATCH_UP.matcher(t).matches()) return new String[]{"INFO", "moto14:catchup", ""};
        if (SAVE.matcher(t).matches()) return new String[]{"INFO", "moto14:save", ""};
        if (FORGET.matcher(t).matches()) return new String[]{"INFO", "moto14:forget", ""};
        if (LIST.matcher(t).matches()) return new String[]{"INFO", "moto14:find", ""};
        if (NEXT_MOVE.matcher(t).matches()) return new String[]{"SCREEN_LOOK", NEXT_MOVE_ASK, ""};
        Matcher m = FIND.matcher(t);
        if (m.matches()) return new String[]{"INFO", "moto14:find", m.group(1).replaceFirst("^(?:the|my|a) ", "").trim()};
        return null;
    }

    /** "Boss, Ravi is calling. Say answer the call or reject the call." when a call rings; null = none. */
    static String callerWords(String who) {
        return who == null ? "Boss, no call is ringing right now. Say: who called me, for the last calls."
                : "Boss, " + who + " is calling. Say: answer the call, or reject the call.";
    }

    /** Runs a "moto14:" job on the main thread. */
    static void run(WakeWordService s, String heard, String target, String payload, Runnable done) {
        String what = target.substring(7);
        if (what.equals("status")) { s.remember(heard, "phone status " + payload); s.say(PhoneStatus14.answer(s, payload), done); return; }
        if (what.equals("free")) { FreeAnswers.run(s, heard, payload, done); return; }
        if (what.equals("ai")) { AiVoice.run(s, heard, payload, done); return; }
        if (what.equals("sos")) { EmergencyDial.run(s, heard, payload, done); return; }
        if (what.equals("care")) { CareLine.run(s, heard, done); return; }
        if (what.equals("appupdate")) { AppUpdate.run(s, heard, payload, done); return; }
        if (what.equals("update")) { SystemUpdate.run(s, heard, done); return; }
        if (what.equals("timedphoto")) { TimedPhoto.run(s, heard, payload, done); return; }
        if (what.equals("song")) { SongSearch.run(s, heard, done); return; }
        if (what.equals("monthly")) { s.remember(heard, "monthly reminder: not yet"); s.say(MonthlyReminder.words(payload), done); return; }
        if (what.equals("newfeatures")) { s.remember(heard, "what's new"); s.say(NewFeatures.WORDS, done); return; }
        if (what.equals("fix")) { FixIt.run(s, heard, payload, done); return; }
        if (what.equals("food")) { FoodOrder.run(s, heard, payload, done); return; }
        if (what.equals("grocery")) { Groceries.run(s, heard, payload, done); return; }
        if (what.equals("remmove")) { ReminderMove.run(s, heard, payload, done); return; }
        if (what.equals("nosecret")) { s.remember(heard, "refused to send a secret"); s.say(SecretShare.WORDS, done); return; }
        if (what.equals("callannounce")) { boolean on = "on".equals(payload); WakeWordService.prefs(s).edit().putBoolean(IncomingCalls.KEY_ANNOUNCE, on).apply(); s.remember(heard, "call announcements " + payload); s.say(CallAnnounce.words(on), done); return; }
        if (what.equals("later")) { s.remember(heard, "time later"); s.say(TimeLater.words(Integer.parseInt(payload), java.time.LocalDateTime.now()), done); return; }
        if (what.equals("water")) { WaterLog.run(s, payload, w -> { s.remember(heard, "water log"); s.say(w, done); }); return; }
        if (what.equals("life")) { LifeLog.run(s, heard, payload, done); return; }
        if (what.equals("fest")) { s.remember(heard, "days until " + payload); s.say(Festivals.words(payload, System.currentTimeMillis()), done); return; }
        if (what.equals("sky")) { SkyInfo.run(s, heard, payload, done); return; }
        if (what.equals("page")) { PhonePages.run(s, heard, payload, done); return; }
        if (what.equals("place")) { s.remember(heard, "place reminder: needs a time"); s.say(PlaceReminder.words(payload), done); return; }
        if (what.equals("data")) { DataUsage.run(s, heard, payload, done); return; }
        if (what.equals("usage")) { AppUsage.run(s, heard, payload, done); return; }
        if (what.equals("notrade")) { s.remember(heard, "refused a trade or bet"); s.say(NoTrade.WORDS, done); return; }
        if (what.equals("callrecord")) { s.remember(heard, "call recording"); s.say(CallBits.RECORD_WORDS, done); return; }
        if (what.equals("uptime")) { s.remember(heard, "phone uptime"); s.say(CallBits.uptime(android.os.SystemClock.elapsedRealtime()), done); return; }
        if (what.equals("blocked")) {
            android.content.Intent page = CallBits.blockedPage(s);
            s.remember(heard, "blocked numbers");
            if (page == null) { s.say("Boss, I couldn't find the blocked numbers page. Open your phone app, then its settings, then Blocked numbers.", done); return; }
            s.say("Opening your blocked numbers, Boss. Only your phone app can block or unblock a number, so the tap is yours.", () -> { AppOpener.open(s, page); done.run(); });
            return;
        }
        if (what.equals("monthdays")) { s.say(MonthDays.words(payload, java.time.LocalDate.now().getYear()), done); return; }
        if (what.equals("fact")) { s.remember(heard, "a fun fact"); s.say(FactsAndQuotes.fact(), done); return; }
        if (what.equals("quote")) { s.remember(heard, "a quote"); s.say(FactsAndQuotes.quote(), done); return; }
        if (what.equals("joke")) { s.remember(heard, "a joke"); s.say(Jokes.next(), done); return; }
        if (what.equals("gst")) { s.remember(heard, "gst sum"); s.say(Gst.answer(payload), done); return; }
        if (what.equals("numsend")) { ContactNumber.send(s, heard, payload, done); return; }
        if (what.equals("num")) { s.remember(heard, "contact number"); s.say(ContactNumber.answer(s, payload), done); return; }
        if (what.equals("busy")) { BusyReply.run(s, heard, payload, done); return; }
        if (what.equals("lang")) { s.remember(heard, "answer language " + payload); s.say(AnswerLanguage.set(s, payload), done); return; }
        if (what.equals("torch")) { s.remember(heard, "torch " + payload); s.say(PhoneActions.torchLevel(s, payload.equals("high")), done); return; }
        if (what.equals("caller")) { s.remember(heard, "who is calling"); s.say(callerWords(JarvisNotifications.ringingCaller()), done); return; }
        if (what.equals("gestures")) { s.remember(heard, "which gestures are on"); s.say(MotoGestures.words(WakeWordService.prefs(s)), done); return; }
        if (what.equals("twist")) { s.remember(heard, "twist for camera " + payload); s.say(TwistCamera.set(s, payload.equals("on")), done); return; }
        if (what.equals("flipdnd")) { s.remember(heard, "flip for dnd " + payload); s.say(FlipForDnd.set(s, payload.equals("on")), done); return; }
        if (what.equals("chop")) { s.remember(heard, "chop for torch " + payload); s.say(ChopTorch.set(s, payload.equals("on")), done); return; }
        if (what.equals("lift")) { s.remember(heard, "pick up to stop ringing " + payload); s.say(FlipToSilence.setLift(s, payload.equals("on")), done); return; }
        if (what.equals("flip")) { s.remember(heard, "flip to silence " + payload); s.say(FlipToSilence.set(s, payload.equals("on")), done); return; }
        if (what.equals("catchup")) { s.remember(heard, "catch me up"); s.say(catchUp(s), done); return; }
        File f = new File(s.getFilesDir(), FILE);
        if (what.equals("forget")) {
            boolean had = f.exists() && f.delete();
            s.remember(heard, "forgot saved screens");
            s.say(had ? "Done Boss, I've deleted the screens you saved." : "Boss, you haven't saved any screens.", done);
            return;
        }
        if (what.equals("find")) {
            s.remember(heard, "find saved screen");
            s.say(findAnswer(load(f), payload, System.currentTimeMillis()), done);
            return;
        }
        // save
        if (!WhatsAppSender.running()) { s.remember(heard, "Jarvis control is off"); s.say(WakeWordService.CONTROL_OFF, done); return; }
        String seen = WhatsAppSender.readScreen(), pkg = WhatsAppSender.foregroundApp();
        if (seen == null || pkg == null) { s.remember(heard, "save screen: app not allowed"); s.say("Boss, I don't save from this app.", done); return; }
        String text = keepable(seen);
        if (text.isEmpty()) { s.remember(heard, "save screen: nothing to keep"); s.say("Boss, there's nothing on this screen I can keep.", done); return; }
        List<String[]> all = load(f);
        add(all, new String[]{String.valueOf(System.currentTimeMillis()), label(s, pkg), text});
        store(f, all);
        s.remember(heard, "saved screen");
        s.say("Saved, Boss. Ask me what you saved about it any time.", done);
    }

    // ---------- catch me up ----------

    /** The whole spoken summary: new missed calls, then messages by app and person. */
    static String catchUp(Context c) {
        List<String[]> calls = Extras.newMissedCalls(c);
        List<String[]> items = new ArrayList<>();
        int hidden = JarvisNotifications.unseen(c, items);
        String r = digest(calls, items, hidden);
        if (hidden < 0) r = (r.isEmpty() ? "Boss," : r) + " To hear your messages too, " + lowerFirst(JarvisNotifications.unavailable(c));
        return r.isEmpty() ? "Boss, nothing new. No missed calls and no new messages." : r.trim();
    }

    private static String lowerFirst(String s) {
        String t = s.replaceFirst("^Boss,?\\s*", "");
        return t.isEmpty() ? t : Character.toLowerCase(t.charAt(0)) + t.substring(1);
    }

    /**
     * Pure: calls = {name, number, clock} newest first (null = no call-history permission); items = {app, who, count};
     * hidden = private ones skipped (-1 = notification reading off). "" when there is nothing to say.
     */
    static String digest(List<String[]> calls, List<String[]> items, int hidden) {
        StringBuilder b = new StringBuilder();
        if (calls != null && !calls.isEmpty()) {
            List<String> who = new ArrayList<>();
            for (String[] call : calls) if (!who.contains(call[0])) who.add(call[0]);
            b.append(calls.size()).append(calls.size() == 1 ? " missed call" : " missed calls").append(", from ").append(names(who, 3)).append(". ");
        }
        List<String> apps = new ArrayList<>();
        for (String[] it : items) if (!apps.contains(it[0])) apps.add(it[0]);
        int spoken = 0;
        for (String app : apps) {
            if (spoken == 4) { b.append("And ").append(apps.size() - 4).append(apps.size() - 4 == 1 ? " more app. " : " more apps. "); break; }
            int total = 0;
            List<String> who = new ArrayList<>();
            List<Integer> counts = new ArrayList<>();
            for (String[] it : items) {
                if (!it[0].equals(app)) continue;
                int n = Math.max(1, count(it[2]));
                total += n;
                int at = who.indexOf(it[1]);
                if (at < 0) { who.add(it[1]); counts.add(n); } else counts.set(at, counts.get(at) + n);
            }
            List<String> top = new ArrayList<>();
            for (int k = 0; k < who.size() && top.size() < 3; k++) { // busiest first
                int best = 0;
                for (int i = 1; i < who.size(); i++) if (counts.get(i) > counts.get(best)) best = i;
                String w = who.get(best);
                if (!w.isEmpty()) top.add(counts.get(best) > 1 ? w + " (" + counts.get(best) + ")" : w);
                counts.set(best, -1);
            }
            b.append(app).append(": ").append(total).append(total == 1 ? " message" : " messages");
            if (!top.isEmpty()) b.append(", from ").append(names(top, 3)).append(who.size() > 3 ? " and others" : "");
            b.append(". ");
            spoken++;
        }
        if (hidden > 0) b.append("I skipped ").append(hidden).append(hidden == 1 ? " private one" : " private ones").append(", like codes or bank messages. ");
        if (b.length() == 0) return "";
        return ("Boss, here's what you missed. " + b).trim();
    }

    private static int count(String n) { try { return Integer.parseInt(n); } catch (RuntimeException e) { return 1; } }

    private static String names(List<String> l, int max) {
        List<String> n = l.size() > max ? l.subList(0, max) : l;
        if (n.size() == 1) return n.get(0);
        return String.join(", ", n.subList(0, n.size() - 1)) + " and " + n.get(n.size() - 1);
    }

    // ---------- remember this ----------

    static final String FILE = "saved_screens.tsv";
    static final int MAX = 50, LETTERS = 600;

    /** The screen's words minus anything private (codes, passwords, bank lines), at most 600 letters. Pure. */
    static String keepable(String seen) {
        StringBuilder b = new StringBuilder();
        for (String part : seen.split("\\.\\s+|\\n")) {
            String p = part.replaceAll("[\\t\\r]", " ").trim();
            if (p.isEmpty() || Memory.secret(p) || JarvisNotifications.secret(p)) continue;
            if (b.length() + p.length() + 2 > LETTERS) break;
            b.append(p).append(". ");
        }
        return b.toString().trim();
    }

    /** Adds the newest at the end and keeps the last 50. Pure. */
    static void add(List<String[]> all, String[] entry) {
        all.add(entry);
        while (all.size() > MAX) all.remove(0);
    }

    private static final java.util.Set<String> SMALL = new java.util.HashSet<>(java.util.Arrays.asList(
            "the", "and", "for", "about", "with", "what", "that", "this", "from", "screen", "saved", "save", "was", "you", "your", "my", "a", "an", "on", "in", "of", "to", "it"));

    /** The newest saved entry that best matches the words (all entries when the words are empty), or -1. Pure. */
    static int find(List<String[]> all, String words) {
        List<String> want = new ArrayList<>();
        for (String w : words.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) if (w.length() > 1 && !SMALL.contains(w)) want.add(w);
        int best = -1, bestScore = 0;
        for (int i = all.size() - 1; i >= 0; i--) {
            String hay = (all.get(i)[1] + " " + all.get(i)[2]).toLowerCase(Locale.ROOT);
            int score = want.isEmpty() ? 1 : 0;
            for (String w : want) if (hay.contains(w)) score++;
            if (score > bestScore) { best = i; bestScore = score; }
        }
        return best;
    }

    /** What Jarvis says for "what did I save (about …)". Pure apart from the clock. */
    static String findAnswer(List<String[]> all, String words, long now) {
        if (all.isEmpty()) return "Boss, you haven't saved any screens yet. Say remember this on any screen.";
        int i = find(all, words);
        if (i < 0) return "Boss, I couldn't find anything you saved about " + words + ".";
        String[] e = all.get(i);
        String text = e[2].length() > 300 ? e[2].substring(0, 300) : e[2];
        String head = words.isEmpty() ? "Boss, you saved " + all.size() + (all.size() == 1 ? " screen" : " screens") + ". The newest, from " : "From ";
        return head + e[1] + ", " + when(parseLong(e[0]), now) + ": " + text;
    }

    private static long parseLong(String n) { try { return Long.parseLong(n); } catch (RuntimeException e) { return 0; } }

    static String when(long at, long now) {
        java.time.ZoneId z = java.time.ZoneId.systemDefault();
        java.time.LocalDateTime t = java.time.LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(at), z);
        java.time.LocalDate today = java.time.LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(now), z).toLocalDate();
        String clock = String.format(Locale.ENGLISH, "%d:%02d %s", t.getHour() % 12 == 0 ? 12 : t.getHour() % 12, t.getMinute(), t.getHour() < 12 ? "AM" : "PM");
        if (t.toLocalDate().equals(today)) return "today at " + clock;
        if (t.toLocalDate().equals(today.minusDays(1))) return "yesterday at " + clock;
        return t.getDayOfMonth() + " " + t.getMonth().getDisplayName(java.time.format.TextStyle.FULL, Locale.ENGLISH) + " at " + clock;
    }

    static List<String[]> load(File f) {
        List<String[]> out = new ArrayList<>();
        if (!f.exists()) return out;
        try {
            for (String line : java.nio.file.Files.readAllLines(f.toPath(), java.nio.charset.StandardCharsets.UTF_8)) {
                String[] p = line.split("\t", 3);
                if (p.length == 3) out.add(p);
            }
        } catch (Exception e) { ErrorLog.ignored("Moto14.load", e); }
        return out;
    }

    static void store(File f, List<String[]> all) {
        StringBuilder b = new StringBuilder();
        for (String[] e : all) b.append(e[0]).append('\t').append(e[1].replaceAll("[\\t\\n]", " ")).append('\t').append(e[2].replaceAll("[\\t\\n]", " ")).append('\n');
        try { java.nio.file.Files.write(f.toPath(), b.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)); }
        catch (Exception e) { ErrorLog.ignored("Moto14.store", e); }
    }

    private static String label(Context c, String pkg) {
        try { PackageManager pm = c.getPackageManager(); return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString(); }
        catch (Exception e) { return pkg; }
    }

    // ---------- clean dictation ----------

    private static final Pattern STUTTER = Pattern.compile("\\b(i|i'm|i'll|im|ill|we|you|he|she|it|they|the|a|an|to|and|but|so|are|was|will|can|my|me|in|on|at|of|for|this|it's|its)(?:\\s+\\1\\b)+", Pattern.CASE_INSENSITIVE);
    private static final String SAY_AGAIN = "(?:no no|no|sorry|no sorry|sorry no|no wait|wait no|wait|i mean|sorry i mean|no i mean|i mean to say|actually|actually no|no actually|make that|make it|or rather|rather)";
    private static final String NUM = "(?:\\d{1,2}(?::\\d{2})?(?:\\s?(?:am|pm))?|\\d+(?:\\.\\d+)?)";
    private static final String DAY = "(?:monday|tuesday|wednesday|thursday|friday|saturday|sunday|today|tomorrow|tonight)";
    private static final String PART = "(?:morning|afternoon|evening|night)";
    private static final Pattern FIX_NUM = Pattern.compile("\\b" + NUM + "\\s+" + SAY_AGAIN + "\\s+(" + NUM + ")\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern FIX_DAY = Pattern.compile("\\b" + DAY + "\\s+" + SAY_AGAIN + "\\s+(" + DAY + ")\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern FIX_PART = Pattern.compile("\\b" + PART + "\\s+" + SAY_AGAIN + "\\s+(" + PART + ")\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern START_OVER = Pattern.compile("^.*\\S\\s+(?:scratch that|cancel that|start over|let me start again|delete that)\\s+(\\S.*)$", Pattern.CASE_INSENSITIVE); // words to scratch come first: "delete that message" alone is the message

    /**
     * A dictated message without stutters ("i i will" → "i will") or spoken corrections ("at 5 no 6" → "at 6",
     * "monday sorry tuesday" → "tuesday", "… scratch that i'm on my way" → "i'm on my way"). Only numbers, days and
     * parts of the day are corrected, so ordinary words like "no" stay. Pure, and running it twice changes nothing.
     */
    static String dictation(String m) {
        if (m == null || m.isEmpty()) return m;
        String t = m;
        Matcher so = START_OVER.matcher(t);
        if (so.matches()) t = so.group(1);
        t = STUTTER.matcher(t).replaceAll("$1");
        for (int i = 0; i < 3; i++) {
            String before = t;
            t = FIX_PART.matcher(FIX_DAY.matcher(FIX_NUM.matcher(t).replaceAll("$1")).replaceAll("$1")).replaceAll("$1");
            if (t.equals(before)) break;
        }
        return t.replaceAll("\\s{2,}", " ").trim();
    }
}
