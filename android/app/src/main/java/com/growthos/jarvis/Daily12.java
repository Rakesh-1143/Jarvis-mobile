package com.growthos.jarvis;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Round 12 everyday answers, used by {@link Everyday#parse} (run by {@link Daily12Jobs}). Nothing here changes a setting:
 * <ul>
 * <li>"good night jarvis" / "shubh ratri" / "good night cheppu": good night and when the next alarm rings (a routine
 * the owner named "good night" still wins, it is looked up before any command);</li>
 * <li>"subh prabhat" / "suprabhat" / "good morning cheppu": the morning briefing, like "good morning";</li>
 * <li>"how long until my alarm" / "alarm kitne baje hai" / "next alarm eppudu": when the next alarm rings and how long
 * from now (Android's own next alarm, no permission);</li>
 * <li>"give me some examples" / "kya kya kar sakte ho" / "nuvvu emi cheyagalavu": six things to try, round 12 ones too.</li>
 * </ul>
 * Whole-sentence rules only, for sentences that were not understood before. Plain Java (RoundTwelveDailyTest).
 */
final class Daily12 {
    private Daily12() { }

    private static final String HEY = "(?:\\s+(?:jarvis|boss|ji|sir))?";

    private static final Pattern NIGHT = Pattern.compile("^(?:good\\s*night|gud\\s*night|shubh\\s*ratri|shubh\\s*raatri|subh\\s*ratri|shub\\s*ratri|shubh\\s*rathri|subha\\s*ratri)" + HEY + "$"
            + "|^(?:jarvis\\s+)?(?:good\\s*night|shubh\\s*ratri|subh\\s*ratri)" + HEY + "\\s+(?:cheppu|chepu|cheppandi|bolo|bol do|kaho)$");

    private static final Pattern MORNING = Pattern.compile("^(?:subh\\s*prabhat|shubh\\s*prabhat|shub\\s*prabhat|suprabhat|su\\s*prabhat|shubhodayam|subhodayam|subhodhayam|shubhodhayam)" + HEY + "$"
            + "|^(?:jarvis\\s+)?(?:good\\s*morning|subh\\s*prabhat|shubh\\s*prabhat|suprabhat|shubhodayam|subhodayam)" + HEY + "\\s+(?:cheppu|chepu|cheppandi|bolo|bol do|kaho)$");

    private static final String MY_ALARM = "(?:my\\s+|the\\s+)?(?:next\\s+)?alarm";
    private static final String HI_ALARM = "(?:(?:mera|meri|mere)\\s+)?(?:(?:agla|agle|next)\\s+)?alarm";
    private static final String TE_ALARM = "(?:(?:naa|na)\\s+)?(?:(?:next|tarvati|taruvati|taruvata|tarvata)\\s+)?alarm";
    private static final Pattern ALARM_IN = Pattern.compile("^how (?:long|much time)(?: is it| is there| do i have| left)? (?:until|till|til|to|before) " + MY_ALARM + "(?: rings?| goes off| go off)?$"
            + "|^how much time (?:is )?left (?:for|until|till|before) " + MY_ALARM + "$"
            + "|^when (?:is|will|does) " + MY_ALARM + "(?: ring| go off| going to ring)?$"
            + "|^what time (?:is|will|does) " + MY_ALARM + "(?: set for| ring| go off| for)?$"
            + "|^what time (?:is|did i set) " + MY_ALARM + "(?: set)?(?: for)?$"
            + "|^" + HI_ALARM + "\\s+(?:kitne|kitni|kitney)\\s+baje\\s+(?:ka\\s+)?(?:hai|he|h|bajega|lagega|set hai|laga hai|lagaya hai)$"
            + "|^" + HI_ALARM + "\\s+kab\\s+(?:hai|he|h|bajega|baj(?:e)?ga|baje ga)$"
            + "|^" + HI_ALARM + "\\s+(?:bajne|bajney)\\s+(?:mein|me|main)\\s+(?:kitna|kitni der|kitna time|kitna samay)(?:\\s+(?:hai|he|baki hai|baaki hai|bacha hai))?$"
            + "|^" + TE_ALARM + "\\s+(?:eppudu|epudu|enni\\s+gantalaku|enni\\s+gantala\\s*ki|entha\\s+sepati\\s*lo)(?:\\s+(?:undi|mogutundi|mrogutundi|mogtundi|ringavutundi|ring avutundi))?$"
            + "|^" + TE_ALARM + "\\s*ki\\s+(?:inka\\s+)?(?:entha|enta)\\s+(?:time|sepu|samayam)(?:\\s+undi)?$");

    private static final Pattern EXAMPLES = Pattern.compile("^(?:give me|tell me|show me)\\s+(?:some\\s+|a few\\s+)?(?:examples|example commands|commands to try|things to (?:try|say))$"
            + "|^what are some (?:examples|commands|things i can (?:say|ask))$|^what (?:else|new things|all) can you do(?: now)?$"
            + "|^(?:tum\\s+|aap\\s+|jarvis\\s+)?kya\\s+(?:kya\\s+)?(?:kar sakte ho|kar sakta hai|kar sakti ho|kar sakte hain|karte ho|kar lete ho)$"
            + "|^(?:nuvvu\\s+|meeru\\s+|jarvis\\s+)?(?:emi|em|emem|emi emi|enti|yemi|yem)\\s+(?:cheyagalavu|cheyyagalavu|cheyagalaru|cheyyagalaru|chestavu|chestav|chestaru)$");

    /** "are you there", "can you hear me", "sun rahe ho", "vintunnava": a quick yes, with no network. */
    private static final Pattern HERE = Pattern.compile("^(?:are you (?:there|listening|awake|with me)|you there|(?:can you )?hear me(?: now)?|do you hear me|are you hearing me"
            + "|(?:kya\\s+)?(?:tum|aap)?\\s*(?:sun rahe ho|sun rahi ho|sun raha hai|sun rahe hain)(?:\\s+kya)?|(?:jarvis\\s+)?(?:hai kya|ho kya)"
            + "|(?:nenu\\s+)?(?:vintunnava|vintunnara|vinipistunda|vinpistunda|unnava|unnara))$");

    /** {type, target, message} for {@link Everyday#parse}, or null. */
    static String[] parse(String t) {
        if (t == null || t.isEmpty()) return null;
        if (NIGHT.matcher(t).matches()) return new String[]{"INFO", "daily12:night", ""};
        String wish = Wished.back(t);
        if (wish != null) return new String[]{"INFO", "daily12:wish:" + wish, ""}; // "happy new year jarvis"
        if (MORNING.matcher(t).matches()) return new String[]{"BRIEFING", "", ""};
        if (VoiceCommand.NEXT_ALARM.matcher(t).matches()) return null; // "when is my next alarm" stays NEXT_ALARM
        if (ALARM_IN.matcher(t).matches()) return new String[]{"INFO", "daily12:alarm_in", ""};
        if ((t.contains("sleep") || t.contains("neend") || t.contains("nidra") || t.contains("padukovachu")) && SLEEP.matcher(t).matches()) return new String[]{"INFO", "daily12:sleep", ""};
        if (EXAMPLES.matcher(t).matches()) return new String[]{"INFO", "daily12:examples", ""};
        if (HERE.matcher(t).matches()) return new String[]{"INFO", "daily12:here", ""};
        return null;
    }

    /**
     * True for a bare "good night" / "shubh ratri" / "happy new year" heard in conversation mode without Jarvis's name: at bedtime that is
     * people saying it to each other or the TV, so it is not answered there ("good night jarvis" still is).
     */
    static boolean overheard(VoiceCommand c, String heard) {
        if (c == null || c.type != VoiceCommand.Type.INFO || !"daily12:night".equals(c.target) && !c.target.startsWith("daily12:wish:")) return false;
        String h = heard == null ? "" : heard.toLowerCase(Locale.ROOT);
        return !h.matches(".*\\b(?:jarvis|kalki)\\b.*");
    }

    static final String HERE_ANSWER = "Yes Boss, I'm here and listening.";

    /** Six things to try, round 12 ones among them. */
    static final String EXAMPLES_ANSWER = "Boss, try these: start a stopwatch. Count down from 10. Set a pasta timer for 15 minutes. "
            + "What is the tip on 800 at 10 percent. Split 1200 between 4. Add milk to my shopping list. "
            + "In Hindi or Telugu too, like list mein anda add karo. Say what can you do for everything.";

    /** "Good night, Boss. Your alarm rings at 6:30 AM tomorrow, in 7 hours 20 minutes." (alarmAt 0 = none set). */
    static String night(long alarmAt, long now) {
        if (alarmAt <= now) return "Good night, Boss. You have no alarm set for the morning.";
        return "Good night, Boss. Your alarm rings at " + when(alarmAt, now) + ", in " + span(alarmAt - now) + ". Sleep well.";
    }

    /** "Boss, your next alarm is at 6:30 AM tomorrow, 7 hours 20 minutes from now." (alarmAt 0 = none set). */
    /** "how much sleep will I get": "Boss, if you sleep now you'll get about 7 hours 20 minutes before your 6:30 AM alarm." */
    static String sleep(long alarmAt, long now) {
        if (alarmAt <= now) return "Boss, you have no alarm set, so you can sleep as long as you like.";
        return "Boss, if you sleep now you'll get about " + span(alarmAt - now) + " before your alarm at " + when(alarmAt, now) + ".";
    }

    private static final Pattern SLEEP = Pattern.compile("^how (?:much|many hours of|many hours)\\s+(?:sleep|hours)\\s+(?:will|can|do)\\s+i\\s+(?:get|have)(?:\\s+(?:tonight|if i sleep now))?$|^if i (?:sleep|go to sleep|go to bed) now how (?:many hours|much sleep)(?: will i get| do i get| can i get)?$"
            + "|^how long can i sleep(?: tonight)?$|^(?:abhi|ab)\\s+(?:soun|sou|so jaun|so jau|soya)\\s+to\\s+kitne\\s+ghante\\s+(?:ki\\s+)?(?:neend|sou paunga|so paunga|neend milegi)$|^kitne ghante (?:ki )?neend (?:milegi|mil payegi)$"
            + "|^ippudu padukunte enni gantalu nidra(?: vastundi| untundi)?$|^enni gantalu (?:padukovachu|nidra)$");

    static String alarmIn(long alarmAt, long now) {
        if (alarmAt <= now) return "Boss, you have no alarms set.";
        return "Boss, your next alarm is at " + when(alarmAt, now) + ", " + span(alarmAt - now) + " from now.";
    }

    /** "6:30 AM tomorrow", "7:00 AM today", "9:00 AM on Monday 21 December". */
    static String when(long at, long now) {
        Calendar a = Calendar.getInstance(), n = Calendar.getInstance();
        a.setTimeInMillis(at); n.setTimeInMillis(now);
        String clock = new SimpleDateFormat("h:mm a", Locale.ENGLISH).format(new Date(at));
        Calendar next = (Calendar) n.clone(); next.add(Calendar.DAY_OF_YEAR, 1);
        boolean today = a.get(Calendar.YEAR) == n.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == n.get(Calendar.DAY_OF_YEAR);
        boolean tomorrow = a.get(Calendar.YEAR) == next.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == next.get(Calendar.DAY_OF_YEAR);
        return clock + (today ? " today" : tomorrow ? " tomorrow" : " on " + new SimpleDateFormat("EEEE d MMMM", Locale.ENGLISH).format(new Date(at)));
    }

    /** "7 hours 20 minutes", "1 hour", "45 minutes", "less than a minute"; whole minutes, rounded up. */
    static String span(long ms) {
        long mins = (ms + 59_999) / 60_000;
        if (ms < 60_000) return "less than a minute";
        long d = mins / (24 * 60), h = mins / 60 % 24, m = mins % 60;
        StringBuilder b = new StringBuilder();
        if (d > 0) b.append(d).append(d == 1 ? " day" : " days");
        if (h > 0) b.append(b.length() > 0 ? " " : "").append(h).append(h == 1 ? " hour" : " hours");
        if (m > 0 && d == 0) b.append(b.length() > 0 ? " " : "").append(m).append(m == 1 ? " minute" : " minutes");
        return b.toString();
    }
}
