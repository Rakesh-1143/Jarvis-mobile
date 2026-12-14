package com.growthos.jarvis;

import android.app.Notification;
import android.os.Bundle;
import android.service.notification.StatusBarNotification;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Round 13 voice features:
 * <ul>
 * <li>"read my messages aloud" / "read new whatsapp messages as they come": every new WhatsApp or SMS message is read
 *     out as it arrives ("Message from Ravi: see you at 5"), until "stop reading messages". Off by default; it needs
 *     notification access, and it never talks over a command Jarvis is busy with.</li>
 * <li>"emi for 5 lakh at 9 percent for 3 years": the monthly loan EMI, total interest and total paid.</li>
 * </ul>
 */
final class Voice13 {
    private Voice13() { }

    /** Read new messages aloud as they arrive. Off until the owner asks. */
    static final String KEY_READ_ALOUD = "read_messages_aloud";

    private static final String MSGS = "(?:new |incoming |my |all |my new |my incoming |)(?:whatsapp |whats app |text |sms |)(?:messages?|texts?|chats?|notifications)";
    private static final Pattern ALOUD_ON = Pattern.compile("^(?:please |jarvis |)(?:"
            + "(?:read|announce|speak|say) (?:out |)" + MSGS + " (?:out |)(?:aloud|out loud|loudly|as they come|when they come|as they arrive|when they arrive|automatically|from now on)(?: (?:as they come|when they come|as they arrive|when they arrive|from now on|automatically))?"
            + "|(?:turn on|switch on|start|enable) (?:reading|announcing) " + MSGS + "(?: (?:aloud|out loud|automatically))?"
            + "|(?:turn on|switch on|enable|start) (?:message|messages|whatsapp) (?:announcements?|read ?aloud|reading)"
            + "|(?:keep|start) reading " + MSGS + "(?: (?:aloud|out loud))?"
            + "|(?:naye |nayi |)(?:messages?|message) aate hi (?:padh(?:kar| ke|ke)? |)(?:sunao|bolo|batao)"
            + ")(?: please| boss| jarvis)*$");
    private static final Pattern ALOUD_OFF = Pattern.compile("^(?:please |jarvis |)(?:"
            + "(?:stop|quit) (?:reading|announcing) " + MSGS + "(?: (?:aloud|out loud|automatically))?"
            + "|stop reading (?:out |)(?:messages|texts)(?: (?:aloud|out loud))?"
            + "|(?:don'?t|do not|dont) (?:read|announce) " + MSGS + "(?: (?:aloud|out loud|anymore|any more|automatically))*"
            + "|(?:turn off|switch off|disable) (?:reading|announcing) " + MSGS + "(?: (?:aloud|out loud|automatically))?"
            + "|(?:turn off|switch off|disable|stop) (?:message|messages|whatsapp) (?:announcements?|read ?aloud|reading)"
            + "|(?:messages?|message) (?:padhna|bolna|sunana) band karo"
            + ")(?: please| boss| jarvis)*$");

    // "emi for 5 lakh at 9 percent for 3 years", "what is the emi on a 10 lakh loan at 8.5% for 20 years", "loan emi 2 lakh 12 percent 24 months"
    private static final String AMT = "(?:rs\\.? |rupees |₹ ?|)(\\d+(?:\\.\\d+)?)\\s*(lakhs?|lacs?|lac|crores?|cr|thousand|k|)(?: rupees| rs)?";
    private static final Pattern EMI = Pattern.compile("^(?:what is |what's |whats |tell me |calculate |find |)(?:the |my |)(?:loan |home loan |car loan |personal loan |)emi"
            + "(?: (?:for|on|of))?(?: a| an| my)? " + AMT + "(?: (?:home |car |personal |)loan)?"
            + "(?: (?:at|with|@))? (\\d+(?:\\.\\d+)?)\\s*(?:%|percent|per cent|percentage)(?: (?:interest|rate|interest rate))?(?: (?:a|per) year)?"
            + "(?: (?:for|over|in))? (\\d+(?:\\.\\d+)?)\\s*(years?|yrs?|months?)(?: please| boss| jarvis)*$");

    /** {"INFO", "voice13:...", payload} or null. */
    /** "pause youtube", "resume spotify", "pause the reel": the playing media, whatever the app (MediaKeys). */
    static final Pattern PAUSE_APP = Pattern.compile("^(?:please |jarvis |)(pause|stop|resume|unpause) (?:the |my |)(?:youtube|spotify|instagram|netflix|hotstar|jiohotstar|prime video|jiocinema|jiosaavn|saavn|gaana|wynk|mx player|vlc|reel|reels|short|shorts|podcast|audiobook|movie|film|episode|playback)(?: please)?$");

    static String[] parse(String t) {
        if (t == null || t.isEmpty()) return null;
        if (ALOUD_OFF.matcher(t).matches()) return new String[]{"INFO", "voice13:aloud_off", ""};
        if (ALOUD_ON.matcher(t).matches()) return new String[]{"INFO", "voice13:aloud_on", ""};
        Matcher pm = PAUSE_APP.matcher(t);
        if (pm.matches()) return new String[]{"MEDIA", pm.group(1).startsWith("p") || pm.group(1).startsWith("s") ? "pause" : "play", ""};
        String app = closeApp(t);
        if (app != null) return new String[]{"CLOSE_APP", app, ""};
        Matcher m = EMI.matcher(t.replace(",", ""));
        if (m.matches()) return new String[]{"INFO", "voice13:emi", m.group(1) + " " + m.group(2) + "|" + m.group(3) + "|" + m.group(4) + " " + m.group(5)};
        return null;
    }

    /** The rupee amount of "5 lakh", "1.2 crore", "50 thousand", "50000"; -1 when unreadable. */
    static double rupees(String spoken) {
        String[] p = spoken.trim().split("\\s+");
        double n;
        try { n = Double.parseDouble(p[0]); } catch (NumberFormatException e) { ErrorLog.ignored("Voice13.rupees", e); return -1; }
        String unit = p.length > 1 ? p[1] : "";
        if (unit.startsWith("la")) n *= 100000;
        else if (unit.startsWith("cr")) n *= 10000000;
        else if (unit.equals("thousand") || unit.equals("k")) n *= 1000;
        return n;
    }

    /** Months in "3 years" / "36 months"; -1 when unreadable. */
    static int months(String spoken) {
        String[] p = spoken.trim().split("\\s+");
        double n;
        try { n = Double.parseDouble(p[0]); } catch (NumberFormatException e) { ErrorLog.ignored("Voice13.months", e); return -1; }
        long m = Math.round(p.length > 1 && p[1].startsWith("m") ? n : n * 12);
        return m < 1 || m > 600 ? -1 : (int) m;
    }

    /** The monthly EMI for principal p at a yearly rate (percent) over n months: p·r·(1+r)^n / ((1+r)^n − 1). */
    static double emi(double p, double yearlyPercent, int n) {
        double r = yearlyPercent / 12 / 100;
        if (r == 0) return p / n;
        double f = Math.pow(1 + r, n);
        return p * r * f / (f - 1);
    }

    /** "about 15,900 rupees" (whole rupees, Indian grouping: 1,58,000). */
    static String money(double v) {
        long n = Math.round(v);
        String s = Long.toString(Math.abs(n));
        if (s.length() > 3) {
            String last = s.substring(s.length() - 3), head = s.substring(0, s.length() - 3);
            StringBuilder b = new StringBuilder();
            while (head.length() > 2) { b.insert(0, "," + head.substring(head.length() - 2)); head = head.substring(0, head.length() - 2); }
            s = head + b + "," + last;
        }
        return s + " rupees";
    }

    /** The spoken answer for "voice13:emi" with payload "5 lakh|9|3 years". */
    static String emiAnswer(String payload) {
        String[] p = payload == null ? new String[0] : payload.split("\\|");
        if (p.length != 3) return "Sorry Boss, say it like: EMI for 5 lakh at 9 percent for 3 years.";
        double amount = rupees(p[0]);
        int n = months(p[2]);
        double rate;
        try { rate = Double.parseDouble(p[1]); } catch (NumberFormatException e) { ErrorLog.ignored("Voice13.emiAnswer", e); rate = -1; }
        if (amount <= 0 || amount > 1e11 || n < 1 || rate < 0 || rate > 60) return "Sorry Boss, I couldn't work that out. Say it like: EMI for 5 lakh at 9 percent for 3 years.";
        double e = emi(amount, rate, n), total = e * n;
        String term = n % 12 == 0 ? (n / 12) + (n == 12 ? " year" : " years") : n + (n == 1 ? " month" : " months");
        return String.format(Locale.ROOT, "Your EMI is about %s a month for %s. You pay about %s in interest, %s in all.",
                money(e), term, money(total - amount), money(total));
    }

    /** Runs a "voice13:" answer on the main thread. */
    static void run(WakeWordService s, String heard, String target, String payload, Runnable done) {
        String what = target.substring(8);
        if (what.equals("emi")) { s.remember(heard, "loan emi"); s.say(emiAnswer(payload), done); return; }
        boolean on = what.equals("aloud_on");
        WakeWordService.prefs(s).edit().putBoolean(KEY_READ_ALOUD, on).apply();
        s.remember(heard, on ? "read messages aloud: on" : "read messages aloud: off");
        if (!on) { s.say("Okay Boss, I'll stop reading new messages aloud.", done); return; }
        if (!JarvisNotifications.connected()) { s.say("I'll read new messages aloud, Boss, but first " + JarvisNotifications.unavailable(s), done); return; }
        s.say("Okay Boss, I'll read new WhatsApp and text messages aloud as they come. Say stop reading messages to turn it off.", done);
    }

    // ---------- Hindi / Telugu "hang up" ----------

    private static final String DO = "(?: (?:karo|kar do|kardo|kar dijiye|kar dena|kar|do|de do|dedo|dijiye|dena|de|chey|cheyi|cheyyi|cheyyandi|cheyandi|chesey|chey ra|pettu|pettey|pettandi))*";
    private static final String DO1 = DO.substring(0, DO.length() - 1) + "+";
    private static final Pattern END_CALL_SAID = Pattern.compile("^(?:hey jarvis |jarvis |please |)(?:(?:ye |yeh |is |ee |)(?:"
            + "(?:call|phone|kol) (?:cut|cut off|disconnect|end|kaato|katto)" + DO
            + "|(?:call|phone|kol) (?:kat|kaat|katt|khatam|khatm)" + DO1 // "call kat" alone may be a friend called Kat
            + "|(?:call|phone) (?:band|bandh|rakh|rakho)" + DO1 // "phone band karo": hang up
            + "|phone (?:rakh|rakho|neeche rakh)" + DO1
            + "))(?: please| jarvis| boss| na)*$");

    /** "call cut karo", "call kaat do", "phone rakh do", "call cut cheyi": "end the call"; other words come back as they were. */
    static String endCall(String t) {
        if (t == null || t.isEmpty() || !(t.contains("call") || t.contains("phone") || t.contains("kol"))) return t;
        return END_CALL_SAID.matcher(t).matches() ? "end the call" : t;
    }

    // ---------- Hindi / Telugu "close the app" ----------

    private static final Pattern CLOSE_SAID = Pattern.compile("^(?:please |jarvis |)(?:ye |yeh |ee |)(.{2,30}?)(?: app)?(?: ko| ni| nu)? (?:band|bandh|close|exit|kill|quit)" + DO1 + "(?: please| jarvis| boss| na)*$");
    /** Things that turn off rather than close ("wifi band karo" is a switch, never an app). */
    private static final Pattern NOT_AN_APP = Pattern.compile(".*\\b(?:wifi|wi fi|bluetooth|torch|flash|flashlight|light|lights|data|mobile data|internet|net|hotspot|dnd|do not disturb|alarm|alarms|music|gaana|gana|song|songs|video|tv|fan|ac|call|phone|location|gps|volume|sound|awaaz|timer|stopwatch|stop watch|countdown|count down|reminder|notification|notifications|screen|rotation|auto rotate|airplane|flight mode|aeroplane|mic|camera flash|vibration|ringer|silent|jarvis|listening|sab|sabhi|all apps|saare|everything|tab|tabs|this|isse|ise|yeh|ye|it|door|gate|window)\\b.*");

    /** "whatsapp band karo", "youtube ko band kar do", "whatsapp close cheyi": the app to close, or null. */
    static String closeApp(String t) {
        if (t == null || t.isEmpty()) return null;
        Matcher m = CLOSE_SAID.matcher(t);
        if (!m.matches()) return null;
        String app = m.group(1).trim().replaceFirst("^(?:the|my|meri|mera|mere|na)\\s+", "");
        if (app.matches("(?:(?:ye|yeh|is|iss|ish|ee|this|current|abhi wala|ye wala)\\s+)?app(?:\\s+ko)?|is|iss|ye|yeh|ee")) return ""; // "ye app band karo": the app on screen
        if (app.isEmpty() || app.matches("(?:play|turn|switch|open|start|put|set|call)\\b.*") || NOT_AN_APP.matcher(app).matches() || app.split(" ").length > 3) return null;
        return app;
    }

    // ---------- copy here, paste there ----------

    private static final Pattern COPY_PASTE = Pattern.compile("^(copy .+?)\\s+and\\s+(?:then\\s+)?paste(?:\\s+(?:it|this|that|them))?\\s+(?:in|into|on|to|inside|in to)\\s+(?:the\\s+|my\\s+)?(.+?)(?:\\s+app)?$");
    /** Hindi and Telugu: "ye copy karke whatsapp mein paste karo", "idi copy chesi whatsapp lo paste cheyi". */
    private static final Pattern COPY_PASTE_HI = Pattern.compile("^(?:ye|yeh|isko|is|iss|ee|idi|deenni)\\s+(?:text\\s+|message\\s+)?(?:ko\\s+)?copy\\s+(?:karke|kar ke|karo aur|kar|chesi)\\s+([a-z][a-z ]{0,20}?)\\s+(?:mein|me|main|pe|par|lo)\\s+paste\\s+(?:karo|kar do|cheyi|cheyyi|chey)$");
    private static final Pattern BOXY = Pattern.compile(".*\\b(?:box|bar|field|search|here|chat|message)$");

    private static final String CLOCK = "(\\d{1,2}(?:[:. ]\\d{2})?(?:\\s*(?:am|pm|a m|p m|o'clock))?)";
    private static final Pattern MOVE_ALARM = Pattern.compile("^(?:move|change|shift|reschedule|push|make)\\s+(?:my|the)\\s+" + CLOCK + "\\s+alarm\\s+(?:to|for)\\s+" + CLOCK + "$"
            + "|^(?:move|change|shift)\\s+(?:my|the)\\s+alarm\\s+from\\s+" + CLOCK + "\\s+to\\s+" + CLOCK + "$"
            + "|^" + CLOCK + "\\s+(?:baje\\s+)?(?:ka|ki|wala|wali)\\s+alarm\\s+" + CLOCK + "\\s+(?:baje\\s+)?(?:ka\\s+|pe\\s+|par\\s+)?(?:kar do|karo|kardo|rakho|set karo)$"
            + "|^" + CLOCK + "\\s+(?:gantala\\s+)?alarm\\s*(?:ni)?\\s+" + CLOCK + "\\s+(?:gantalaki\\s+|ki\\s+)?(?:marchu|maarchu|pettu|change cheyi)$");

    /** "move my 6 am alarm to 7": "delete the 6 am alarm and set an alarm for 7" (two steps); other words as they were. */
    static String moveAlarm(String t) {
        if (t == null || !t.contains("alarm")) return t;
        Matcher m = MOVE_ALARM.matcher(t);
        if (!m.matches()) return t;
        for (int g = 1; g < m.groupCount(); g += 2)
            if (m.group(g) != null) return "delete the " + m.group(g) + " alarm and set an alarm for " + m.group(g + 1);
        return t;
    }

    private static final Pattern MOVE_NEXT = Pattern.compile("^(?:move|change|shift|reschedule|push|make)\\s+(?:my|the)\\s+(?:next\\s+)?alarm\\s+(?:to|for)\\s+" + CLOCK + "$"
            + "|^(?:mera|meri)\\s+alarm\\s+" + CLOCK + "\\s+(?:baje\\s+)?(?:pe\\s+|par\\s+|ka\\s+)?(?:kar do|karo|kardo|shift karo|move karo)$"
            + "|^(?:naa\\s+)?alarm\\s*(?:ni)?\\s+" + CLOCK + "\\s+(?:gantalaki\\s+|ki\\s+)(?:marchu|maarchu|change cheyi)$");

    /**
     * "move my alarm to 7" with no old time said: the next alarm on the phone ("6:30 am", or null when none) is the one
     * that moves, so it reads as "move my 6:30 am alarm to 7". Other words, or no next alarm, come back as they were.
     */
    static String moveNextAlarm(String t, String next) {
        if (t == null || next == null || !t.contains("alarm")) return t;
        Matcher m = MOVE_NEXT.matcher(t);
        if (!m.matches()) return t;
        for (int g = 1; g <= m.groupCount(); g++) if (m.group(g) != null) return "move my " + next + " alarm to " + m.group(g);
        return t;
    }

    /**
     * "copy this and paste it in whatsapp" / "copy the link and paste in chrome": copy, open the other app, paste: the same
     * as "copy the link and then open chrome and then paste it". "...paste it in the search bar" stays in this app. Other
     * words come back as they were.
     */
    static String copyPaste(String t) {
        if (t == null) return t;
        Matcher h = t.contains(" paste ") ? COPY_PASTE_HI.matcher(t) : null;
        if (h != null && h.matches()) t = "copy this and paste it in " + h.group(1);
        if (!t.startsWith("copy ")) return t;
        Matcher m = COPY_PASTE.matcher(t);
        if (!m.matches()) return t;
        String place = m.group(2).trim();
        if (place.isEmpty() || place.split(" ").length > 3) return t;
        if (BOXY.matcher(place).matches()) return m.group(1) + " and then paste it in the " + place;
        return m.group(1) + " and then open " + place + " and then paste it";
    }

    // ---------- reading new messages as they arrive ----------

    private static volatile String lastSaid = "";
    private static volatile long lastAt;

    /** WhatsApp, WhatsApp Business and the common SMS apps. */
    static boolean messageApp(String pkg) {
        return pkg != null && (pkg.equals("com.whatsapp") || pkg.equals("com.whatsapp.w4b") || pkg.equals("com.google.android.apps.messaging")
                || pkg.equals("com.samsung.android.messaging") || pkg.equals("com.android.mms") || pkg.equals("com.oneplus.mms")
                || pkg.equals("com.android.messaging"));
    }

    /**
     * The words to read for a new message, or null to stay quiet: a summary ("5 new messages"), a call, an empty or
     * "checking for new messages" line, or the same message again within a minute (apps repost the same notification).
     */
    static String line(String title, String text, long now) {
        String who = title == null ? "" : title.trim(), what = text == null ? "" : text.trim();
        if (who.isEmpty() || what.isEmpty()) return null;
        String lw = what.toLowerCase(Locale.ROOT);
        if (lw.matches("\\d+ (?:new )?messages?(?: from \\d+ chats?)?") || lw.startsWith("checking for new messages") || lw.contains("calling")
                || lw.matches("(?:missed )?(?:voice |video )?call") || lw.startsWith("incoming ")) return null;
        if (who.toLowerCase(Locale.ROOT).matches("whatsapp|messages|\\d+ new messages")) return null;
        String key = who + "\u0000" + what;
        if (key.equals(lastSaid) && now - lastAt < 60000) return null;
        lastSaid = key;
        lastAt = now;
        if (what.length() > 220) what = what.substring(0, 220).replaceFirst("\\s+\\S*$", "") + ", and more";
        if (lw.matches("(?:📷 |🎤 |)(?:photo|image|video|voice message|audio|sticker|gif|document)(?: \\(.*\\))?")) return "New " + lw.replaceAll("[^a-z ]", "").trim() + " from " + who + ".";
        return "Message from " + who + ": " + what;
    }

    /** From the notification listener (any thread): a new notification. Reads it when it is a new message and the owner asked. */
    static void posted(StatusBarNotification n) {
        if (n == null || !messageApp(n.getPackageName()) || n.isOngoing()) return;
        WakeWordService w = WakeWordService.running();
        if (w == null || !WakeWordService.prefs(w).getBoolean(KEY_READ_ALOUD, false)) return;
        Notification no = n.getNotification();
        if (no == null || (no.flags & Notification.FLAG_GROUP_SUMMARY) != 0 || Notification.CATEGORY_CALL.equals(no.category)) return;
        Bundle x = no.extras;
        String title = x == null ? "" : String.valueOf(x.getCharSequence(Notification.EXTRA_TITLE, ""));
        String text = x == null ? "" : String.valueOf(x.getCharSequence(Notification.EXTRA_TEXT, ""));
        String said = line(title, text, System.currentTimeMillis());
        if (said == null) return;
        w.main.post(() -> {
            if (!w.startOwnTurn("New message")) return; // busy with a command: don't talk over it
            w.remember("", "new message read aloud");
            w.say(said, w::endInteraction);
        });
    }
}
