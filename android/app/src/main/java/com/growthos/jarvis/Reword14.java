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
            {"^(?:idi|ye|yeh)\\s+(?:enti|emiti|kya\\s+hai|kya)\\s+(?:cheppu|cheppandi|chudu|batao|bata\\s+do|dekho|dekh\\s+ke\\s+batao)$", "what is this"},
            {"^(?:chaa?lu|inka chaa?lu|ika chaa?lu|bas|bus)\\s+(?:aapu|aapey|aapandi|karo|kar do)$", "stop"},
            {"^play\\s+(?:me\\s+)?(?:something|anything)\\s+(?:else|different)$|^(?:vere|inko|inkoka|koi aur|dusra|doosra|koi doosra)\\s+(?:song|paata|pata|gaana)\\s+(?:pettu|play\\s+" + DO + "|lagao|laga do|bajao|baja do|veyyi|vey)$|^(?:last|previous|pichla|pichhla)\\s+(?:song|gaana)\\s+(?:se\\s+)?next$", "next song"},
            {"^play\\s+(?:me\\s+)?(?:something|anything)\\s+(new|latest|fresh|old|romantic|sad|happy|slow|relaxing|calm|devotional|energetic|peppy|soothing|nice|good)$", "play $1 songs"},
            {"^(?:last|previous|pichla|pichhla|mundu|venakati)\\s+(?:song|paata|pata|gaana)\\s+(?:play\\s+" + DO + "|bajao|baja do|lagao|laga do|chalao|chala do|pettu|veyyi|vey)$", "previous song"},
            {"^(?:add|save|put)\\s+(?:this|the)\\s+(song|video)\\s+(?:to|in|into|on)\\s+(?:my\\s+|the\\s+)?(?:playlist|library|favou?rites?|liked\\s+songs|watch\\s+later|collection)$|^(?:ee|ye|yeh|is)\\s+(?:song|video|gaana|paata)\\s+(?:ni\\s+|ko\\s+)?(?:playlist\\s+(?:lo|mein|me)\\s+)?(?:save|add)\\s+" + DO + "$", "save this song"},
            {"^(?:please\\s+)?(?:speak|talk|say it)\\s+(?:up|louder|loudly|loud|more loudly)$", "volume up"},
            // money
            {"^(?:what(?:'s|\\s+is)\\s+(?:the\\s+)?)?(usd|dollars?|us dollars?|euros?|eur|pounds?|gbp|dirhams?|aed|riyals?|sar|yen|singapore dollars?|sgd|canadian dollars?|cad|australian dollars?|aud)\\s+(?:to|in|into)\\s+(?:inr|rupees?|indian rupees?)(?:\\s+(?:rate|today|now))?$", "convert 1 $1 to rupees"},
            {"^(.+?)\\s+(?:ki|ku|kosam|ke\\s+liye|par|pe|meeda)\\s+(?:rs\\.?\\s+)?(\\d+)\\s*(?:rs|rupees|rupayalu|rupaye|rupay)?\\s+(?:kharch[ua]?|karchu|khar?cha)\\s*(?:ayindi|aindi|ayyindi|ayyayi|chesanu|chesa|chesaanu|pettanu|ayipoyindi|hua|hue|huye|kiya|kiye|kar diya|ho gaya|ho gaye)?$", "i spent $2 on $1"},
            {"^(\\d+)\\s*(?:rs|rupees|rupayalu|rupaye|rupay)?\\s+(.+?)\\s+(?:ki|ku|kosam|ke\\s+liye|par|pe|meeda)\\s+(?:kharch[ua]?|karchu|khar?cha)\\s*(?:ayindi|aindi|ayyindi|ayyayi|chesanu|chesa|chesaanu|pettanu|ayipoyindi|hua|hue|huye|kiya|kiye|kar diya|ho gaya|ho gaye)?$", "i spent $1 on $2"},
            // the calendar
            {"^(?:set|fix|put|keep|arrange)\\s+(?:up\\s+)?(an?\\s+(?:event|meeting|appointment|interview|calendar event)\\b.+)$", "add $1"},
            {"^(?:put|add|note|save|mark)\\s+(?:a\\s+|an\\s+|the\\s+|my\\s+)?(.+?)\\s+(?:on|in|to|into)\\s+(?:my\\s+|the\\s+)?calendar\\s+(?:for\\s+|on\\s+)?(.+)$", "create event $1 on $2"},
            {"^calendar\\s+(?:mein|me|pe|par|lo)\\s+(.+?)\\s+(meeting|event|appointment)\\s+(?:daalo|dalo|daal do|dal do|likho|lagao|rakho|rakh do|pettu|add\\s+" + DO + "|" + CHEY + ")$", "$1 $2 add karo"},
    });

    static String said(String t) { return SAID.say(t); }

    /** Understood, but as something else: "save battery" and "what's using my battery" read out the battery level. */
    private static final WordRules SURE = new WordRules(new String[][]{
            // "ravi ki ok ani reply ivvu" would have typed "ravi ki ok"
            {"^" + NAME + "\\s?(?:ki|ku|ko)\\s+(.+?)\\s+(?:ani|ane|ka|bolke|bol\\s?ke|bol\\s?kar|keh\\s?ke|keh\\s?kar)\\s+(?:reply|riply|riplai)\\s+(?:ivvu|ivvandi|iyyi|pettu|pampu|do|dedo|de do|" + DO + ")$", "message $1 saying $2"},
            {"^(.+?)\\s+(?:ani|ane|ka|bolke|bol\\s?ke|bol\\s?kar|keh\\s?ke|keh\\s?kar)\\s+(?:reply|riply|riplai)\\s+(?:ivvu|ivvandi|iyyi|pettu|pampu|do|dedo|de do|" + DO + ")$", "reply $1"},
            // "isko telugu mein batao" was a message to someone called "is"
            {"^(?:isko|ise|isse|is\\s+ko|iska|ye|yeh|deenni|dinni|dini|idi|ivi)\\s+(hindi|telugu|english|tamil|kannada|malayalam|marathi|bengali|gujarati|urdu|punjabi)\\s*(?:mein|me|main|mai|lo|loki)\\s+(?:batao|bata\\s+do|bolo|bol\\s+do|translate\\s+" + DO + "|anuvad\\s+" + KARO + "|badlo|cheppu|cheppandi|marchu|maarchu)$", "translate this to $1"},
            // "mujhe paani peene ki yaad dilao har 2 ghante mein" was a message to "paani peene"
            {"^(?:mujhe\\s+|muje\\s+)?(.+?)\\s+(?:ki\\s+|ka\\s+|ke\\s+liye\\s+)?yaad\\s+(?:dilao|dilana|dila\\s+do|dila\\s+dena)\\s+(har\\s+(?:\\d+|ek|do|teen|char|chaar|paanch|chhe|aadhe|din|roz|subah|shaam|raat|hafte|mahine|ghante|somvar|mangalvar|budhvar|guruvar|shukravar|shanivar|ravivar).*)$", "$2 $1 yaad dilana"},
            {"^(?:naa?ku\\s+)?(.+?)\\s+(?:ani\\s+)?gurth?u\\s*" + CHEY + "\\s+((?:prathi|prati)\\s+.+)$", "$2 $1 gurthu chey"},
            {"^(?:ye|yeh|is|ee|this)\\s+(video|post|reel|photo|song|gaana|short|story)\\s+(?:ko\\s+|ni\\s+)?like\\s+" + DO + "$", "like this $1"},
            {"^(?:whatsapp\\s+(?:par|pe|mein|me)\\s+)?(?:kisi\\s+ne|kisne)\\s+(?:mujhe\\s+)?(?:message|msg|whatsapp)\\s+(?:kiya|bheja|kiya\\s+hai|bheja\\s+hai)(?:\\s+kya)?$", "who messaged me"},
            {"^whatsapp\\s+(?:par|pe|mein|me|lo)\\s+(?:koi\\s+|em\\s+|emaina\\s+)?(?:naye?\\s+|kotha\\s+|new\\s+)?(?:messages?|msgs?)\\s+(?:aaya|aaye|hai|hain|aaya\\s+hai|aaye\\s+hain|vachaya|vachayi|vachinda|unnaya|unda)(?:\\s+kya)?$", "read my whatsapp messages"},
            {"^missed\\s+calls?\\s+(?:hai|hain|aaya|aaye|unda|unnaya|vachaya|vachinda)(?:\\s+(?:kya|hai|hain))*$", "any missed calls"},
            {"^(?:malli\\s+|phir\\s+se\\s+|fir\\s+se\\s+)?(?:ide|idhe|ade|adhe|same|yahi|yehi|wahi)\\s+(?:paata|pata|song|gaana)\\s+(?:malli\\s+|phir\\s+se\\s+|fir\\s+se\\s+|dobara\\s+)?(?:pettu|pettandi|veyyi|vey|play\\s+" + DO + "|bajao|baja\\s+do|chalao|chala\\s+do|lagao|laga\\s+do)$", "repeat this song"},
            {"^(?:ee\\s?roju|ivv?ala|nedu|aaj\\s+ki|aaj\\s+ke|aaj|today'?s?)\\s+(?:taaza\\s+|taja\\s+|mukhya\\s+)?(?:vaa?rth?alu|news|khabar(?:ein|en)?|samachar)(?:\\s+(?:cheppu|cheppandi|chaduvu|enti|vinipinchu|batao|bata\\s+do|sunao|suna\\s+do|kya\\s+hai|kya\\s+hain))?$", "tell me the news"},
            {"^(?:please\\s+)?(?:save|preserve|conserve)\\s+(?:my\\s+|the\\s+|some\\s+)?(?:phone(?:'s)?\\s+)?(?:battery|charge|power)(?:\\s+(?:please|now))?$|^battery\\s+(?:bachao|bacha\\s+lo|save\\s+" + DO + "|aada\\s+" + CHEY + ")$", "turn on battery saver"},
            {"^(?:which|what)\\s+apps?\\s+(?:is|are|was|were)\\s+(?:using|draining|eating|consuming|taking)\\s+(?:up\\s+)?(?:the\\s+most\\s+|most\\s+of\\s+|more\\s+|all\\s+|so\\s+much\\s+|too\\s+much\\s+)?(?:my\\s+|the\\s+)?battery(?:\\s+the\\s+most)?$"
                    + "|^what(?:'s|\\s+is)\\s+(?:using|draining|eating|consuming)\\s+(?:up\\s+)?(?:my\\s+|the\\s+)?(?:phone's\\s+)?battery$|^(?:show\\s+(?:me\\s+)?|open\\s+|check\\s+)?(?:my\\s+|the\\s+)?battery\\s+usage$"
                    + "|^(?:why\\s+(?:is|does)\\s+(?:my\\s+|the\\s+)?(?:phone(?:'s)?\\s+)?battery\\s+(?:draining|dying|drain|die|going down|finishing|run out|running out|going)(?:\\s+(?:so|too|very))?(?:\\s+(?:fast|quickly|quick|soon))?)$"
                    + "|^(?:meri\\s+|mera\\s+)?battery\\s+(?:itni\\s+|bahut\\s+)?jaldi\\s+(?:kyun?\\s+|kyo\\s+|kyon\\s+)?(?:khatam|khtm|down|drain)\\s+(?:kyun?\\s+)?(?:ho\\s+(?:rahi|jati|jaati|raha)\\s+hai|hoti\\s+hai)$|^(?:naa\\s+)?battery\\s+(?:enduku\\s+)?(?:chaala\\s+|chala\\s+)?(?:tondaraga|thondaraga|twaraga|fast ga)\\s+(?:enduku\\s+)?(?:aipotundi|aipothundi|ayipotundi|ayipothundi|down avutundi|drain avutundi|thaggipotundi)$"
                    + "|^(?:kaun\\s*sa|konsa|ye|kaunsi)\\s+app\\s+(?:zyada\\s+|sabse\\s+zyada\\s+)?battery\\s+(?:kha|use kar|le)\\s+raha\\s+hai$|^(?:ye|e|ey|ee)\\s+app\\s+(?:ekkuva\\s+)?battery\\s+(?:vaadutundi|vadutondi|tintondi|tintundi)$", "open battery usage page"},
    });

    static String sure(String t) { String s = SURE.say(t); return s != null ? s : daily(t); }

    private static final Pattern DAILY = Pattern.compile("^(?:roz|har\\s+roz|rozana|har\\s+din|daily|roju|rojoo|prathi\\s+roju|har(?=\\s+(?:subah|shaam|sham|raat|dopahar)\\b)|prathi(?=\\s+(?:udayam|sayantram|saayantram|ratri)\\b))\\s+"
            + "((?:(?:subah|savere|udayam|poddunna|poddunne|dopahar|madhyahnam|shaam|sham|saayantram|sayantram|raat|raatri|ratri)\\s+)?(?:ko\\s+)?\\d{1,2}(?:[: ]\\d{2})?\\s+(?:baje|ki|ku|gantalaku|gantalaki))\\s+(.+)$");
    private static final java.util.Set<VoiceCommand.Type> EACH_DAY = java.util.EnumSet.of(VoiceCommand.Type.NEWS, VoiceCommand.Type.WEATHER, VoiceCommand.Type.BRIEFING, VoiceCommand.Type.TOGGLE, VoiceCommand.Type.RINGER, VoiceCommand.Type.TORCH, VoiceCommand.Type.OPEN_APP, VoiceCommand.Type.SEARCH, VoiceCommand.Type.MEDIA,
            VoiceCommand.Type.READ_NOTIFICATIONS, VoiceCommand.Type.CALENDAR, VoiceCommand.Type.REMINDER_LIST, VoiceCommand.Type.VOLUME, VoiceCommand.Type.VOLUME_SET, VoiceCommand.Type.BRIGHTNESS, VoiceCommand.Type.DND, VoiceCommand.Type.BATTERY);

    /** "roz subah 7 baje news sunao" searched YouTube for "roz 7 am news": every day at that time. Null for anything else. */
    private static String daily(String t) {
        String n = Reword13.numbers(t);
        Matcher m = DAILY.matcher(n == null ? t : n);
        if (!m.matches() || m.group(2).matches(".*\\b(?:alarm|yaad|gurth?u|jaga\\w*|utha\\w*|lepu|timer|reminder|bhej\\w*|pampu|message|call|phone)\\b.*")) return null;
        String at = Reword12.when(m.group(1));
        return at == null || !EACH_DAY.contains(VoiceCommand.parse(m.group(2)).type) ? null : "every day " + at + " " + m.group(2);
    }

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
