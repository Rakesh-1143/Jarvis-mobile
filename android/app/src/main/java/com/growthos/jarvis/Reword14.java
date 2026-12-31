package com.growthos.jarvis;

import java.time.LocalDate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Fourteenth look at a sentence, found by saying everyday Telugu and Hindi to the app: "whatsapp lo ravi ki hi ani message
 * chey", "loan emi aido tareekhu kattali gurtu cheyyi" (a date said with its Telugu number, or in the middle), "page refresh
 * karo", "video ka link copy karo". Each rule gives a sentence the parser already knows. Plain Java (Reword14Test).
 */
final class Reword14 {
    private Reword14() { }

    private static final String CHEY = "(?:chey|cheyi|cheyyi|cheyyandi|cheyandi|chesey|cheseyi|cheyyava|cheyava|cheyyu)", KARO = "(?:karo|kar do|kardo|kar de|kar dena|karna|kijiye|kar)", DO = "(?:" + KARO + "|" + CHEY + ")";
    private static final String SEND = "(?:pampu|pampinchu|pampandi|pampey|pampinchandi|bhejo|bhej do|bhej de|bhej dena|share " + DO + "|send " + DO + ")", NAME = "([a-z]{2,}?(?:\\s(?!ko\\b|ki\\b|ku\\b)[a-z]{2,}?)?)";
    private static final String CLIP = "(video|reel|song|post|link|short|article|page|product|channel|tweet)";

    /** Nothing understood these. */
    private static final WordRules SAID = new WordRules(new String[][]{
            // a message
            {"^(?:whatsapp\\s+(?:lo|pe|par|mein)\\s+)?" + NAME + "\\s?(?:ki|ku|ko)\\s+(?:whatsapp\\s+(?:lo|pe|par|mein)\\s+)?(.+?)\\s+(?:ani|ane)\\s+(?:message|msg|whatsapp|text)\\s+" + DO + "$", "message $1 saying $2"},
            // reminders, all of them
            {"^(?:(?:naa?|mere|meri|mera|anni|sab|saare|sare|all)\\s+)*(reminders|notes|alarms)\\s+(?:anni\\s+|sab\\s+|all\\s+)?(?:delete|cancel|clear|remove|erase)\\s+" + DO + "$|^(?:(?:naa?|mere|meri|mera|anni|sab|saare|sare|all)\\s+)*(reminders|notes|alarms)\\s+(?:anni\\s+|sab\\s+)?(?:teesey|teeseyi|teesesey|hatao|hata do|hata dena|mita do)$", "delete all my $1$2"},
            // this page, this video
            {"^(?:ee\\s+|ye\\s+|yeh\\s+|is\\s+|this\\s+)?(?:page|site|website|screen)\\s+(?:ni\\s+|ko\\s+)?(?:refresh|reload)\\s+" + DO + "$|^(?:refresh|reload)\\s+" + DO + "$", "refresh the page"},
            {"^(?:(?:ee|ye|yeh|is|this|the)\\s+)?" + CLIP + "\\s+(?:ka\\s+|ki\\s+|yokka\\s+)?link\\s+(?:ni\\s+|ko\\s+)?copy\\s+" + DO + "$|^link\\s+(?:ni\\s+|ko\\s+)?copy\\s+" + DO + "$", "copy the link"},
            {"^" + CLIP + "\\s+(?:ni\\s+|ko\\s+)?(?!(?:naa?k|mujh))" + NAME + "\\s?(?:ki|ku|ko)\\s+" + SEND + "$", "send this $1 to $2"},
            // music
            {"^play\\s+(?:me\\s+)?(?:something|anything)\\s+(?:else|different)$|^(?:vere|inko|inkoka|koi aur|dusra|doosra|koi doosra)\\s+(?:song|paata|pata|gaana)\\s+(?:pettu|play\\s+" + DO + "|lagao|laga do|bajao|baja do|veyyi|vey)$|^(?:last|previous|pichla|pichhla)\\s+(?:song|gaana)\\s+(?:se\\s+)?next$", "next song"},
            {"^play\\s+(?:me\\s+)?(?:something|anything)\\s+(new|latest|fresh|old|romantic|sad|happy|slow|relaxing|calm|devotional|energetic|peppy|soothing|nice|good)$", "play $1 songs"},
            {"^(?:last|previous|pichla|pichhla|mundu|venakati)\\s+(?:song|paata|pata|gaana)\\s+(?:play\\s+" + DO + "|bajao|baja do|lagao|laga do|chalao|chala do|pettu|veyyi|vey)$", "previous song"},
            // the calendar
            {"^(?:set|fix|put|keep|arrange)\\s+(?:up\\s+)?(an?\\s+(?:event|meeting|appointment|interview|calendar event)\\b.+)$", "add $1"},
            {"^(?:put|add|note|save|mark)\\s+(?:a\\s+|an\\s+|the\\s+|my\\s+)?(.+?)\\s+(?:on|in|to|into)\\s+(?:my\\s+|the\\s+)?calendar\\s+(?:for\\s+|on\\s+)?(.+)$", "create event $1 on $2"},
            {"^calendar\\s+(?:mein|me|pe|par|lo)\\s+(.+?)\\s+(meeting|event|appointment)\\s+(?:daalo|dalo|daal do|dal do|likho|lagao|rakho|rakh do|pettu|add\\s+" + DO + "|" + CHEY + ")$", "$1 $2 add karo"},
    });

    static String said(String t) { return SAID.say(t); }

    // ---------- dates ----------

    private static final String[][] ORDINAL = {{"okato|okatava|modati|pehli|pehla", "1"}, {"rendo|rendava|doosri|dusri|do", "2"}, {"moo?do|moodava|teesri|tisri|teen", "3"}, {"naa?lugo|nalugava|chauthi|chaar|char", "4"}, {"aido|aidava|paanchvi|paanch|panch", "5"},
            {"aaro|aarava|aro|chhathi|chhe|che|cheh", "6"}, {"y?edo|yedava|edava|saatvi|saat|sat", "7"}, {"enimido|enimidava|aathvi|aath", "8"}, {"th?ommido|th?ommidava|nauvi|nau", "9"}, {"pado|padava|dasvi|das", "10"}, {"padakondo|padakondava|gyaarah|gyarah", "11"},
            {"pannendo|pannendava|baarah|barah", "12"}, {"padamoo?do|terah", "13"}, {"padh?naa?lugo|chaudah", "14"}, {"padihen[oa]|padihenava|pandrah", "15"}, {"padahaa?ro|solah", "16"}, {"padih[ey]+do|satrah", "17"}, {"paddhenimido|padhenimido|padde?nimido|atharah|athaarah", "18"},
            {"pant?h?ommido|pandommido|unnees|unnis", "19"}, {"iravayyo|iravaiyo|iravayo|iravo|bees|bis", "20"}, {"iravai\\s*okato|ikkees|ikkis", "21"}, {"iravai\\s*rendo|baees|bais", "22"}, {"iravai\\s*moo?do|tees\\s*teen|teis|teyis", "23"}, {"iravai\\s*naa?lugo|chaubees|chaubis", "24"},
            {"iravai\\s*aido|pachees|pachis", "25"}, {"iravai\\s*aaro|chhabbees|chabbis", "26"}, {"iravai\\s*y?edo|sattaees|sattais", "27"}, {"iravai\\s*enimido|atthaees|atthais", "28"}, {"iravai\\s*th?ommido|untees|untis", "29"}, {"muppayyo|muppaiyo|muppayo|tees|tis", "30"}, {"muppai\\s*okato|ikattees|ikattis", "31"}};
    private static final Pattern DATE = Pattern.compile("\\b((?:iravai|muppai)\\s+[a-z]+|[a-z]+)\\s+(?:va\\s+)?(" + LaterDay.DATE_WORD + ")\\b");

    /** "aido tareekhu", "paanch tarikh ko": "5 tareekhu", "5 tarikh ko"; null when there is none. */
    static String dates(String t) {
        Matcher m = DATE.matcher(t);
        for (int from = 0; m.find(from); from = m.start() + 1) {
            for (String w : new String[]{m.group(1), m.group(1).replaceFirst("^.*\\s", "")}) for (String[] o : ORDINAL)
                if (w.matches(o[0])) return t.substring(0, m.start(2)).replaceFirst("\\b" + Pattern.quote(w) + "\\s+(?:va\\s+)?$", "") + o[1] + " " + t.substring(m.start(2));
        }
        return null;
    }

    private static final Pattern DATE_FIRST = Pattern.compile("^(?!date\\b)" + LaterDay.DATE_WORD + "\\s+(.*)");
    /** "5 tareekhu loan emi kattali ani gurtu cheyyi", read as "at 5" with "tareekhu loan emi kattali" for the words. */
    static boolean dateAsHour(VoiceCommand c) { return (c.type == VoiceCommand.Type.REMINDER || c.type == VoiceCommand.Type.REMINDER_PLAN) && !c.target.startsWith("monthly:") && !c.target.startsWith("date:") && DATE_FIRST.matcher(c.message).matches(); }

    /** "prathi nela 5 tareekhu rent kattali": without "tareekhu", which belongs to the day. */
    static String withoutDate(String message) { Matcher m = DATE_FIRST.matcher(message); return m.matches() ? m.group(1) : message; }

    /** A reminder or calendar question whose date is a word ("har mahine paanch tarikh ko rent bharna yaad dilana"), read with its number; else null. */
    static VoiceCommand worded(String t, java.util.function.Function<String, VoiceCommand> read) {
        String said = dates(t);
        VoiceCommand v = said == null ? null : read.apply(said);
        return v != null && (v.type == VoiceCommand.Type.REMINDER_PLAN || v.type == VoiceCommand.Type.REMINDER || v.type == VoiceCommand.Type.CALENDAR || v.type == VoiceCommand.Type.CAL_ADD) ? v : null;
    }

    private static final Pattern REMIND = Pattern.compile("^(.+?)\\s+((?:ani\\s+)?(?:gurth?u\\s*" + CHEY + "|yaad\\s+(?:dilana|dila dena|dila do|dilao)))$"), DAY = Pattern.compile("\\b(?:repu|kal)\\b");
    /** "loan emi 5 tareekhu kattali gurtu cheyyi": the day said first, where the rules for reminders look for it; null when it is there or there is none. */
    static String dayFirst(String t, LocalDate today) {
        Matcher m = REMIND.matcher(t);
        if (!m.matches()) return null;
        String job = m.group(1), day, rest;
        Matcher near = DAY.matcher(job);
        LaterDay.Day d = LaterDay.find(job, today, 0);
        if (near.find()) { day = near.group(); rest = job.substring(0, near.start()) + job.substring(near.end()); if (near.start() == 0) return null; }
        else if (d != null && d.date != null && d.start > 0) { day = job.substring(d.start, d.end); rest = job.substring(0, d.start) + job.substring(d.end); }
        else return null;
        rest = VoicePatterns.oneSpace(rest).trim().replaceFirst("^(?:naa?ku|naaku|mujhe|muje)\\s+", "");
        return rest.isEmpty() ? null : day + " " + rest + " " + m.group(2);
    }
}
