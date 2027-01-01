package com.growthos.jarvis;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * More short sentences about what was just done, in English, Hindi and Telugu, after {@link AfterThat}: "remove the milk"
 * and "what's on it" after a shopping list, "and another one at 6 30" after an alarm, "and 50 on tea" after a spending,
 * "mute it", "make it full" and "too bright" after the volume or the brightness, "play it on spotify" after a song, "open it
 * again" after closing an app, "read it" and "delete it" after a note, "change it to 10", "make it friday" and "every day"
 * after a reminder, "make it 2 hours" after do not disturb, "how far is it" after directions, "what does it mean" after a
 * spelling. Each gives whole commands, run one after the other; what asks first still asks. Plain Java (ThenThatTest).
 */
final class ThenThat {
    private ThenThat() { }

    private static final String KARO = "(?:karo|kar\\s*do|kardo|kar\\s+dena|kijiye)", CHEY = "(?:chey|cheyi|cheyyi|cheyyandi|chesey|cheseyi|cheseyyi)", DO = "(?:" + KARO + "|" + CHEY + ")";
    private static final String IT = "(?:it|that|this|them|those|these|(?:the|that|this)\\s+(?:last\\s+)?one)", HI_IT = "(?:isko|ise|usko|use|iska|uska|ye|yeh|wo|woh|vo|inko|unko)", TE_IT = "(?:idi|adi|dinni|deenni|dheenni|daanni|danni|vaatini|vatini|ivi|avi)";
    private static final Pattern REMOVE = Pattern.compile("^(?:(?:no|actually|wait)\\s+)?(?:remove|delete|cancel|erase|scrap|discard)\\s+" + IT + "$|^(?:" + HI_IT + "\\s+)?(?:hata\\s*do|hatao|mita\\s*do|(?:delete|cancel|remove)\\s+" + KARO + ")$"
            + "|^(?:" + TE_IT + "\\s+)?(?:t[ei]+se+y+[ei]*|(?:delete|cancel|remove)\\s+" + CHEY + ")$");
    private static final Pattern READ = Pattern.compile("^(?:read|show|tell\\s+me)\\s+" + IT + "(?:\\s+(?:out|back|again|to\\s+me|aloud|once\\s+more))*$|^read\\s+(?:out|back|again|aloud)$|^(?:" + HI_IT + "\\s+)?(?:phir\\s+se\\s+)?(?:padho|padh\\s+do|padh\\s*ke\\s+sunao)$|^(?:" + TE_IT + "\\s+)?(?:malli\\s+)?(?:chaduvu|chadvu|chadivi\\s+cheppu)$");
    private static final String NOW_MAKE = "(?:(?:make|change|move|shift|set|push|put|postpone|delay|reschedule|prepone|bring)\\s+(?:it|that|this|the\\s+(?:reminder|alarm))\\s+(?:to\\s+|for\\s+|on\\s+|at\\s+)?)";

    /** The commands these words mean after {@code last}, or null. heard = the sentence that did it; now = how the words read alone. */
    static List<VoiceCommand> next(VoiceCommand last, String heard, String text, VoiceCommand now, String spoken) { return next(last, heard, text, now, spoken, LocalDate.now()); }

    static List<VoiceCommand> next(VoiceCommand last, String heard, String text, VoiceCommand now, String spoken, LocalDate today) {
        if (last == null || last.target == null || text == null || now == null) return null;
        String t = Reword12.plain(text).replaceFirst("\\s+(?:please|jarvis|boss)$", "");
        if (t.isEmpty() || t.length() > 90) return null;
        String n = Reword13.numbers(t); // "das baje kar do"
        if (n != null) t = n;
        List<VoiceCommand> out = about(last, heard == null ? "" : heard, t, now, spoken == null ? "" : spoken, today);
        if (out == null || !TeluguScript.has(text) && !HindiScript.has(text)) return out;
        List<VoiceCommand> own = new ArrayList<>();
        for (VoiceCommand v : out) own.add(TeluguScript.has(text) ? TeluguScript.ownWords(text, v) : HindiScript.ownWords(text, v));
        return own;
    }

    private static List<VoiceCommand> about(VoiceCommand last, String heard, String t, VoiceCommand now, String spoken, LocalDate today) {
        boolean alone = now.type == VoiceCommand.Type.UNKNOWN || now.type == VoiceCommand.Type.CANCEL;
        switch (last.type) {
            case LIST_ADD: case LIST_READ: case LIST_REMOVE: return list(last, t, now, alone, spoken);
            case ALARM: return alone || ReminderMove.minutes(t) != 0 ? alarm(last, t) : null; // "ek ghanta aage kar do" is no song now
            case NEXT_ALARM: { Matcher m = Pattern.compile("(\\d{1,2}):(\\d{2}) (AM|PM)").matcher(spoken); return m.find() ? alarm(new VoiceCommand(VoiceCommand.Type.ALARM, String.format(java.util.Locale.ENGLISH, "%02d:%s", Integer.parseInt(m.group(1)) % 12 + (m.group(3).equals("PM") ? 12 : 0), m.group(2))), t) : null; }
            case REMINDER: case REMINDER_PLAN: return reminder(last, t, now, alone, today);
            case REMINDER_LIST: case REMINDER_DELETE: { // "delete the second one", then "the first one too"
                Matcher more = last.type == VoiceCommand.Type.REMINDER_DELETE ? NTH_TOO.matcher(t) : null;
                return listed(more != null && more.matches() ? "delete the " + first(more) + " one" : t, spoken);
            }
            case TIMER: return alone && LEFT.matcher(t).matches() ? one(new VoiceCommand(VoiceCommand.Type.INFO, "timer_left")) : null;
            case WORLD_TIME: return alone ? place(t) : null;
            case WEATHER: return alone || now.type == VoiceCommand.Type.INFO ? sky(last, heard, t, today) : null;
            case MEDIA: return alone || now.type == VoiceCommand.Type.BACK || now.type == VoiceCommand.Type.SCROLL ? track(t) : null;
            case CALL: case WHATSAPP_CALL: case CALL_BACK: return alone && (REMOVE.matcher(t).matches() || HANG_UP.matcher(t).matches()) ? one(new VoiceCommand(VoiceCommand.Type.CALL_CONTROL, "end")) : null;
            case PHOTO: return ONE_MORE.matcher(t).matches() ? one(new VoiceCommand(VoiceCommand.Type.AGAIN, "")) : null;
            case REMEMBER: return REMOVE.matcher(t).matches() || t.matches("forget\\s+(?:it|that|this)|(?:isko\\s+|ye\\s+)?bhool\\s+jao|(?:adi\\s+)?marchipo") ? one(new VoiceCommand(VoiceCommand.Type.FORGET, last.message)) : null;
            case BRIEFING: { String day = alone ? day(t, today) : null; return day == null || last.target.isEmpty() ? null : day.matches("today|tomorrow") ? one(new VoiceCommand(VoiceCommand.Type.BRIEFING, day)) : said("what's on my calendar " + day, VoiceCommand.Type.CALENDAR); } // "what's my plan today", "and tomorrow?"
            case CALENDAR: { String day = alone || now.type == VoiceCommand.Type.INFO ? day(t, today) : null; return day == null ? null : said("what's on my calendar " + day, VoiceCommand.Type.CALENDAR); }
            case EXPENSE_TOTAL: { String span = alone ? span(t) : null; return span == null ? null : said("how much did i spend " + span, VoiceCommand.Type.EXPENSE_TOTAL); }
            case NEWS: { Matcher m = TOPIC.matcher(t); return m.matches() && !NOT_PLACE.matcher(m.group(1)).matches() ? said(m.group(1) + " news", VoiceCommand.Type.NEWS) : null; }
            case SEND_LATER: return REMOVE.matcher(t).matches() || t.equals("cancel") ? one(new VoiceCommand(VoiceCommand.Type.SCHEDULED_CANCEL, last.target)) : null;
            case EXPENSE_ADD: return REMOVE.matcher(t).matches() ? one(new VoiceCommand(VoiceCommand.Type.EXPENSE_UNDO, "")) : alone ? spending(last, t) : null;
            case VOLUME: case VOLUME_SET: case BRIGHTNESS: return alone || now.type == VoiceCommand.Type.VOLUME ? level(last, t, now) : null;
            case SEARCH: { List<VoiceCommand> song = VoiceCommand.wantsPlay(heard) && (alone || now.type == VoiceCommand.Type.BACK || now.type == VoiceCommand.Type.SCROLL) ? track(t) : null; return song != null ? song : elsewhere(last, heard, t); }
            case OPEN_APP: case CLOSE_APP: return !last.target.isEmpty() && REOPEN.matcher(t).matches() ? one(new VoiceCommand(VoiceCommand.Type.OPEN_APP, last.target)) : null;
            case NOTE: case READ_NOTES: return note(last, t, now, alone);
            case SPELL: return word(last.target, t, true);
            case INFO: if (last.target.equals(TimeApart.JOB)) { VoiceCommand v = TimeApart.next(last.message, t, city(t)); return v == null ? null : one(v); }
                if (last.target.equals("moto14:remmove") && last.message != null && ReminderMove.minutes(t) != 0) return one(new VoiceCommand(VoiceCommand.Type.INFO, last.target, last.message.split("\\|", 2)[0] + "|||by:" + ReminderMove.minutes(t))); // moved, and once more
                if (last.target.equals("moto14:sky")) return alone || now.type == VoiceCommand.Type.INFO ? sky(last, heard, t, today) : null;
                return last.target.startsWith("handy:every:") ? STOP.matcher(t).matches() || REMOVE.matcher(t).matches() ? said("stop reminding me to " + last.message, VoiceCommand.Type.REMINDER_DELETE) : null : last.target.equals("timer_left") ? STOP.matcher(t).matches() || REMOVE.matcher(t).matches() ? one(new VoiceCommand(VoiceCommand.Type.ALARM_CONTROL, "timer")) : null : last.target.equals("moto14:free") && last.message.startsWith("meaning|") ? word(last.message.substring(8), t, false) : null;
            case QUIET_FOR: case DND: return alone ? quiet(last, t) : null;
            case TORCH: case TOGGLE: case ROTATE: case HOME_DEVICE: { Matcher m = SWITCH.matcher(t); return m.matches() && VoiceCommand.withState(last, true) != null ? one(VoiceCommand.withState(last, "on".equals(first(m)) || "chalu".equals(first(m)))) : null; }
            case NAVIGATE: if (REMOVE.matcher(t).matches() || STOP.matcher(t).matches()) return one(new VoiceCommand(VoiceCommand.Type.INFO, StopWay.ID)); if (alone && BY.matcher(t).matches()) return way(last.target, t); return FAR.matcher(t).matches() ? said("how far is " + last.target, VoiceCommand.Type.MAP_SEARCH) : null;
            case MAP_SEARCH: return !last.target.startsWith("dir:") ? null : alone && BY.matcher(t).matches() ? way(last.target.substring(4), t) : FAR.matcher(t).matches() ? one(last) : null;
            default: return null;
        }
    }

    private static List<VoiceCommand> one(VoiceCommand v) { return v == null ? null : new ArrayList<>(Arrays.asList(v)); }

    /** The command for whole words, when it is of this kind. */
    private static List<VoiceCommand> said(String words, VoiceCommand.Type kind) {
        VoiceCommand v = VoiceCommand.parse(words);
        return v.type == kind ? one(v) : null;
    }

    /** The first group that took part in a match, or null. */
    private static String first(Matcher m) {
        for (int g = 1; g <= m.groupCount(); g++) if (m.group(g) != null) return m.group(g).trim();
        return null;
    }

    // ---------- another day, time or subject, another way to go ----------

    private static final Pattern ONE_MORE = Pattern.compile("^(?:take\\s+)?(?:one\\s+more|another(?:\\s+one)?|again)(?:\\s+(?:photo|picture|pic|selfie))?$|^(?:ek\\s+aur|aur\\s+ek|inkokati|inkoti|inko\\s+photo)(?:\\s+(?:photo|selfie))?(?:\\s+(?:lo|le\\s*lo|kheencho|tiyi|teeyi|tiyyi))?$");
    private static final String AND = "(?:(?:and|aur|inka|mari|then|phir|what\\s+about|how\\s+about)\\s+)*(?:for\\s+|on\\s+)?";
    private static final Pattern DAY = Pattern.compile("^" + AND + "(?:(today|aaj|ivv?ala|ee\\s?roju)|(tomorrow|kal|repu)|(this|next|is|agle|ee|va(?:c+h+)+e)\\s+(week|weekend|month|hafte|vaaram|mahine|nela))(?:\\s+(?:ko|ka|ki|ke|lo))?(?:\\s+(?:bhi|kuda|too))?$");

    /** "and tomorrow", "aur parso", "what about friday", "vacche vaaram": the day in English, or null. */
    static String day(String t, LocalDate today) {
        Matcher m = DAY.matcher(t);
        if (m.matches()) return m.group(1) != null ? "today" : m.group(2) != null ? "tomorrow" : (m.group(3).matches("this|is|ee") ? "this " : "next ") + (m.group(4).matches("month|mahine|nela") ? "month" : m.group(4).equals("weekend") ? "weekend" : "week");
        String w = t.replaceFirst("^" + AND, "").replaceFirst("\\s+(?:bhi|kuda|too|also)$", "").replaceFirst("\\s+(?:ka|ki|ke|lo)$", "");
        LaterDay.Day d = LaterDay.find(w, today, 0);
        return d == null || d.date == null || d.start != 0 || d.end != w.length() ? null : date(d.date);
    }

    private static final Pattern SPAN = Pattern.compile("^" + AND + "(?:(today|aaj|ivv?ala|ee\\s?roju)|(yesterday|kal|ninna)|(this|last|is|pichle|ee|gata|poyina)\\s+(week|month|hafte|mahine|vaaram|nela))(?:\\s+(?:ko|ka|ki|ke|lo|mein|me))?(?:\\s+(?:kitna|entha|how\\s+much))?$");

    private static String span(String t) {
        Matcher m = SPAN.matcher(t);
        return !m.matches() ? null : m.group(1) != null ? "today" : m.group(2) != null ? "yesterday" : (m.group(3).matches("this|is|ee") ? "this " : "last ") + (m.group(4).matches("month|mahine|nela") ? "month" : "week");
    }

    private static final Pattern TOPIC = Pattern.compile("^(?:(?:and|aur|inka|mari|what\\s+about|how\\s+about)\\s+)+(?:the\\s+)?([a-z]+(?:\\s[a-z]+)?)(?:\\s+(?:news|ki|ka|ke\\s+baare\\s+(?:mein|me)|gurinchi))?$");
    private static final Pattern BY = Pattern.compile("^(?:(?:no|and|actually)\\s+)?(?:(?:by|on|via|using)\\s+(?:a\\s+|the\\s+)?)?(bus|metro|train|local\\s+train|walk|walking|foot|cycle|bicycle|bike|scooty|scooter|car|auto)(?:\\s+(?:se|pe|par|lo|meeda|mida|instead))?$|^(paidal|nadichi|nadustu|nadusthu|chal\\s*ke)$");

    /** "by bike", "bus lo", "paidal" after directions: the same place that way. */
    private static List<VoiceCommand> way(String place, String t) {
        Matcher m = BY.matcher(t);
        if (!m.matches()) return null;
        return one(new VoiceCommand(VoiceCommand.Type.NAVIGATE, TravelMode.split(place)[0] + (m.group(1) == null || m.group(1).matches("walk|walking|foot") ? " on foot" : " by " + m.group(1))));
    }

    // ---------- a shopping list ----------

    private static final Pattern STOP = Pattern.compile("^(?:stop|cancel|stop\\s+it|ruko|roko|rok\\s*do|aapu|aapey|aapeyi|aapeyyi|aapesey|aapeseyi|(?:band|stop|off)\\s+" + DO + ")$");
    private static final Pattern LEFT = Pattern.compile("^(?:how\\s+(?:much|long)(?:\\s+(?:time|more|is))*\\s+(?:left|to\\s+go|remaining)|how\\s+much\\s+(?:more|longer)|(?:inka|inkaa)\\s+(?:entha|yentha|enni)\\s+(?:time|sepu|samayam|nimishalu)(?:\\s+(?:undi|migilindi|unnayi|padutundi))?|(?:aur\\s+|abhi\\s+)?(?:kitna|kitne)\\s+(?:time|samay|minute|der)(?:\\s+(?:bacha|baaki|baki|aur|hai|hain|bache))*)$");
    private static final Pattern HANG_UP = Pattern.compile("^(?:cancel|cut|cut\\s+it|stop|stop\\s+it|end\\s+it|kaato|kaat\\s*do|kat\\s*do|(?:cut|band|end)\\s+" + DO + ")$");
    private static final Pattern TRACK_ON = Pattern.compile("^(?:agla|agle|agli|next|tarvatidi|tarvata\\s*di|tarvatha\\s*di|mundu\\s*di|tarvati)(?:\\s+(?:wala|wali|one|gaana|gana|song|pata|paata|di))?$"), TRACK_BACK = Pattern.compile("^(?:pichla|pichle|pichli|venakki|venakkidi|venakati|mundati|mundatidi|munupatidi)(?:\\s+(?:wala|wali|one|gaana|gana|song|pata|paata|di))?$");

    /** "agla", "venakki", "next one" after a song: the next or the one before. */
    private static List<VoiceCommand> track(String t) {
        return TRACK_ON.matcher(t).matches() ? one(new VoiceCommand(VoiceCommand.Type.MEDIA, "next")) : TRACK_BACK.matcher(t).matches() ? one(new VoiceCommand(VoiceCommand.Type.MEDIA, "previous")) : null;
    }

    private static final Pattern THERE = Pattern.compile("^(?:(?:and|aur|inka|mari|then|phir|what\\s+about|how\\s+about)\\s+)*(?:in\\s+)?([a-z]+(?:\\s[a-z]+)??)(\\s+(?:lo|mein|me|ka|ki|di|dhi|ke))?(?:\\s+(?:kuda|kooda|bhi|too|also))?(?:\\s+(?:time|weather|mausam|vatavaranam))?(\\s+(?:kya|kitna|kitne|kaisa|kaisi|entha|yentha|ela|yela|how\\s+much|baje))?(?:\\s+(?:hai|hoga|undi|untundi|ayindi|ayyindi|baje\\s+hai))*$");

    /** "new york lo", "dubai lo kuda", "tokyo": the time there. */
    private static List<VoiceCommand> place(String t) {
        String city = city(t);
        return city == null ? null : said("what time is it in " + city, VoiceCommand.Type.WORLD_TIME);
    }

    private static String city(String t) {
        Matcher m = THERE.matcher(t);
        return !m.matches() || NOT_PLACE.matcher(m.group(1)).matches() || WorldClock.zone(m.group(1)) == null ? null : m.group(1);
    }

    /** "and on sunday", "aur mumbai mein", "in the evening", "ellundi", "vizag lo" after the weather: what is not said stays as it was asked (the place, the day, whether it is about rain). */
    static List<VoiceCommand> sky(VoiceCommand last, String heard, String t, LocalDate today) {
        boolean now = last.type == VoiceCommand.Type.WEATHER;
        String[] p = now ? null : last.message.split("\\|", -1);
        if (!now && (p.length < 3 || p[0].matches("sun.*|aqi"))) return null;
        String city = now ? last.target : p[2], in = city.isEmpty() ? "" : " in " + city;
        String topic = (now ? WeatherWords.asksRain(heard) : p[1].equals("1")) ? "rain " : "weather ";
        String when = now ? last.message : p[0].matches("(?:on|at):.*") ? date(LocalDate.parse(p[0].substring(3, 13))) : "";
        String w = t.replaceFirst("^" + AND, "").replaceFirst("\\s+(?:bhi|kuda|kooda|too|also)$", "");
        if (w.isEmpty() || NOT_PLACE.matcher(w.replaceAll("\\b(?:today|tomorrow|aaj|kal|repu|ivala|then)\\b", "").trim()).matches()) return null;
        for (String s : new String[]{topic + w + " " + when + in, topic + w + in, topic + w + " " + when}) {
            VoiceCommand v = WeatherWords.parse(s.replaceAll("\\s+", " ").trim(), new VoiceCommand(VoiceCommand.Type.UNKNOWN, s), today);
            if (v != null) return v.type == last.type && v.target.equals(last.target) && v.message.equals(last.message) ? null : one(v);
        }
        return null;
    }

    private static String date(LocalDate d) { return "on " + d.getDayOfMonth() + " " + d.getMonth().getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH).toLowerCase(java.util.Locale.ROOT); }

    private static final Pattern NOT_PLACE = Pattern.compile("(?:.*\\s)?(?:me|you|him|her|it|this|that|us|them|i|we|yes|no|ok|okay|thanks|thank|please|sorry|good|fine|now|then|today|tomorrow|aaj|kal|repu|ivala|main|mujhe|tum|aap|nenu|nuvvu|naaku|what|why|how|who|when|stop|bye|english|hindi|telugu|tamil|kannada|phone|app|list|note|screen|song|video|alarm|timer|play|open|call|send|add|set|turn|show|tell|read)(?:\\s.*)?");
    private static final Pattern ON_IT = Pattern.compile("^what(?:'s|s|\\s+is|\\s+all\\s+is|\\s+do\\s+i\\s+have)\\s+(?:on|in|there\\s+(?:on|in))\\s+(?:it|that|the\\s+list)(?:\\s+now)?$|^(?:isme|usme|list\\s+(?:mein|me))\\s+(?:abhi\\s+)?kya(?:\\s+kya)?\\s+hai$|^(?:andulo|indulo|list\\s+lo)\\s+(?:em|emi|emem|enti|entiti)?\\s*(?:undi|unnayi|unnai|emunnayi|emunnai|emundi)$|^kya\\s+kya\\s+hai$|^(?:em|emem)\\s+unnayi$");
    private static final Pattern TAKE_OFF = Pattern.compile("^(?:remove|delete|take\\s+off|take\\s+out|cross\\s+off|strike\\s+off)\\s+(?:the\\s+)?(.+?)(?:\\s+(?:from\\s+(?:it|that|the\\s+list|there)|off))?$|^take\\s+(?:the\\s+)?(.+?)\\s+(?:off|out)(?:\\s+(?:of\\s+)?(?:it|the\\s+list))?$"
            + "|^(.+?)\\s+(?:ko\\s+)?(?:hata\\s*do|hatao|nikaal\\s*do|nikal\\s*do|nikalo|(?:delete|remove)\\s+" + KARO + ")$|^(.+?)\\s+(?:ni\\s+)?(?:t[ei]+se+y+[ei]*|(?:delete|remove)\\s+" + CHEY + ")$|^(?:i\\s+)?(?:don'?t|do\\s+not)\\s+(?:need|want)\\s+(?:the\\s+)?(.+?)(?:\\s+(?:any\\s?more|now))?$");
    private static final Pattern PUT_ON = Pattern.compile("^(?:(?:and|also|aur|inka|mariyu|plus)\\s+)*(?:add\\s+|put\\s+)?(.+?)(?:\\s+(?:too|also|as\\s+well|bhi|kuda|kooda))?(?:\\s+(?:add\\s+" + DO + "|daalo|daal\\s+do|likho|rayi|raayi|pettu))?$"), JOINS = Pattern.compile("^(?:and|also|aur|inka|mariyu|plus|add|put)\\s.+|.+\\s(?:too|also|as\\s+well|bhi|kuda|kooda|add\\s+" + DO + "|daalo|daal\\s+do)$");
    /** Not things to buy: talk, and other jobs' words. */
    private static final Pattern NOT_ITEM = Pattern.compile("(?:.*\\s)?(?:me|you|him|her|it|this|that|us|them|i|we|yes|no|ok|okay|thanks|please|sorry|now|then|today|tomorrow|what|why|how|who|when|where|stop|bye|alarm|alarms|timer|reminder|reminders|note|notes|message|messages|call|email|wifi|bluetooth|torch|volume|brightness|app|video|song|screen|event|meeting|contact|number|percent|rupees|everything|all|sab|anni|naaku|mujhe|main|nenu|hai|undi|karna|cheyyali)(?:\\s.*)?");

    private static List<VoiceCommand> list(VoiceCommand last, String t, VoiceCommand now, boolean alone, String spoken) {
        String list = last.target;
        List<String> items = last.type == VoiceCommand.Type.LIST_READ ? items(spoken) : null;
        int which = items == null ? 0 : nth(t, items.size());
        if (which > 0) return one(new VoiceCommand(VoiceCommand.Type.LIST_REMOVE, list, items.get(which - 1)));
        if (items != null && items.size() == 1 && REMOVE.matcher(t).matches()) return one(new VoiceCommand(VoiceCommand.Type.LIST_REMOVE, list, items.get(0)));
        if (ON_IT.matcher(t).matches() || READ.matcher(t).matches() || t.matches("(?:read|show)\\s+(?:me\\s+)?the\\s+list(?:\\s+again)?")) return one(new VoiceCommand(VoiceCommand.Type.LIST_READ, list));
        if (t.matches("(?:clear|empty)\\s+" + IT + "|(?:clear|empty|delete)\\s+(?:the\\s+)?(?:whole\\s+)?list") || ALL_GONE.matcher(t).matches()) return said("clear my " + list + " list", VoiceCommand.Type.LIST_CLEAR);
        if (REMOVE.matcher(t).matches()) return last.type == VoiceCommand.Type.LIST_ADD ? one(new VoiceCommand(VoiceCommand.Type.LIST_REMOVE, list, last.message)) : null;
        if (!alone) return null;
        Matcher m = TAKE_OFF.matcher(t);
        String item = m.matches() ? first(m) : null;
        if (item != null && item.split(" ").length <= 4 && !NOT_ITEM.matcher(item).matches()) return one(new VoiceCommand(VoiceCommand.Type.LIST_REMOVE, list, item));
        if (!JOINS.matcher(t).matches() || !(m = PUT_ON.matcher(t)).matches()) return null;
        item = m.group(1).trim();
        if (item.split(" ").length > 6 || NOT_ITEM.matcher(item).matches() || VoiceCommand.parse(item).type != VoiceCommand.Type.UNKNOWN) return null;
        return said("add " + item + " to my " + list + " list", VoiceCommand.Type.LIST_ADD);
    }

    /** The things a list was read out with: "Boss, your shopping list has 3 items: eggs, milk and bread." */
    private static List<String> items(String spoken) {
        Matcher m = Pattern.compile("^Boss, your .* list has \\d+ items?: (.+?)\\.?$").matcher(spoken);
        return m.matches() ? new ArrayList<>(Arrays.asList(m.group(1).split(", | and "))) : null;
    }

    private static final String WALA = "(?:\\s+(?:wala|wali|waala|waali|one|item|note|reminder|di|dhi|vati))?(?:\\s+(?:ko|ni|nu))?";
    private static final String[] NTH = {"first|1st|pehla|pehle|pehli|pahla|pahle|modati|modatidi|modatadi", "second|2nd|doosra|doosre|doosri|dusra|dusre|dusri|rendo|rendodi|rendava|rendavadi", "third|3rd|teesra|teesre|teesri|tisra|moodo|moodava|moodavadi|mudo", "fourth|4th|chautha|chauthe|naalugo|nalugo|naalugava", "fifth|5th|paanchva|panchva|aido|aidava"};
    private static final Pattern NTH_GONE = Pattern.compile("^(?:remove|delete|cancel|erase)\\s+(?:the\\s+)?([a-z0-9]+)" + WALA + "$|^([a-z0-9]+)" + WALA + "\\s+(?:hata\\s*do|hatao|mita\\s*do|t[ei]+se+y+[ei]*|(?:delete|cancel|remove)\\s+" + DO + ")$");

    private static final Pattern NTH_TOO = Pattern.compile("^(?:(?:and|also|aur|inka)\\s+)*(?:the\\s+)?([a-z0-9]+)" + WALA + "(?:\\s+(?:too|also|as\\s+well|bhi|kuda))?$");

    /** Which of n things read out "delete the second one", "pehla wala hata do", "rendodi teeseyi" names; 0 for none. */
    private static int nth(String t, int n) {
        Matcher m = NTH_GONE.matcher(t);
        if (!m.matches()) return 0;
        String w = first(m);
        for (int i = 0; i < NTH.length; i++) if (w.matches(NTH[i])) return i < n ? i + 1 : 0;
        return w.matches("last|aakhri|aakhiri|akhri|chivari|chivaridi") ? n : 0;
    }

    private static final Pattern ALL_GONE = Pattern.compile("^(?:remove|delete|cancel|clear|erase)\\s+(?:all\\s+(?:of\\s+)?)?(?:them|those|these)(?:\\s+all)?$|^(?:remove|delete|cancel|clear)\\s+(?:all|everything)$|^(?:sab|sabhi|saare|sare|anni|annee)\\s+(?:hata\\s*do|hatao|t[ei]+se+y+[ei]*|(?:delete|cancel|remove|clear)\\s+" + DO + ")$");

    /** "Boss, you have 2 reminders. Call amma, today at 6:00 PM. Pay the bill, tomorrow at 9:00 AM.": "delete that", "the first one hata do". */
    private static List<VoiceCommand> listed(String t, String spoken) {
        Matcher m = Pattern.compile("^Boss, you have (\\d+) reminders?\\. (.+)$").matcher(spoken);
        if (!m.matches()) return null;
        if (ALL_GONE.matcher(t).matches()) return one(new VoiceCommand(VoiceCommand.Type.REMINDER_DELETE, "", "all"));
        List<String> texts = new ArrayList<>(), whens = new ArrayList<>();
        for (String r : m.group(2).split("(?<=(?:AM|PM))(?:, (?:next|paused|skipping)[^.]*)?\\. ?")) {
            Matcher one = Pattern.compile("^(.*), ((?:today|tomorrow|every|on|in|at|the|[A-Z][a-z]+day)\\b.*)$").matcher(r);
            texts.add(one.matches() ? one.group(1).trim() : r.trim());
            whens.add(one.matches() ? "told:" + one.group(2) : "");
        }
        int which = m.group(1).equals("1") && REMOVE.matcher(t).matches() ? 1 : nth(t, Integer.parseInt(m.group(1)));
        if (which == 0) return REMOVE.matcher(t).matches() ? one(new VoiceCommand(VoiceCommand.Type.REMINDER_DELETE, "")) : null; // asks which one
        if (which > texts.size() || texts.get(which - 1).isEmpty()) return null;
        String text = texts.get(which - 1);
        return text.equals("Your daily briefing") ? one(new VoiceCommand(VoiceCommand.Type.DAILY_BRIEFING, "off")) : one(new VoiceCommand(VoiceCommand.Type.REMINDER_DELETE, text.toLowerCase(java.util.Locale.ROOT), whens.get(which - 1)));
    }

    // ---------- alarms ----------

    private static final String TIME = "(\\d{1,2}(?:[:. ]\\d{2})?\\s*(?:am|pm)?)", BAJE = "\\s*(?:baje|ki|ku|gantalaku|gantalaki)";
    private static final Pattern ANOTHER = Pattern.compile("^(?:(?:and|also|then|plus)\\s+)*(?:set\\s+|add\\s+)?(?:another(?:\\s+(?:one|alarm))?|one\\s+more(?:\\s+alarm)?|a\\s+second\\s+(?:one|alarm))\\s+(?:at|for)\\s+" + TIME + "$|^(?:and|also|and\\s+also|plus)\\s+(?:one\\s+)?(?:at|for)\\s+" + TIME + "$|^(?:(?:and|also)\\s+)?(?:at|for)\\s+" + TIME + "\\s+(?:too|also|as\\s+well)$"
            + "|^(?:aur\\s+)?(?:ek\\s+aur\\s+)?" + TIME + BAJE + "?\\s+(?:ka\\s+|ke\\s+liye\\s+)?(?:bhi|kuda|kooda)(?:\\s+(?:lagao|laga\\s*do|set\\s+" + DO + "|pettu|pettandi))?$|^(?:aur\\s+)?ek\\s+aur\\s+(?:alarm\\s+)?" + TIME + BAJE + "(?:\\s+(?:ka|ke\\s+liye))?(?:\\s+(?:lagao|laga\\s*do|set\\s+" + KARO + "))?$"
            + "|^(?:inkokati|inkoti|inko\\s+alarm|inkoka\\s+alarm)\\s+" + TIME + BAJE + "(?:\\s+(?:pettu|pettandi|set\\s+" + CHEY + "))?$");
    private static final Pattern NOT_THIS = Pattern.compile("^(?:no\\s+)?not\\s+(?:at\\s+)?[\\d:. ]+(?:am|pm)?\\s*(?:but\\s+|make\\s+it\\s+|it'?s\\s+|change\\s+it\\s+to\\s+|at\\s+)" + TIME + "$|^[\\d:. ]+" + BAJE + "?\\s+(?:nahi|nahin|kaadu|kadu)\\s+" + TIME + BAJE + "?(?:\\s+(?:" + DO + "|lagao|pettu|marchu))?$");
    private static final Pattern DAILY = Pattern.compile("^(?:and\\s+)?(?:make\\s+it\\s+|repeat\\s+it\\s+|do\\s+it\\s+|set\\s+it\\s+)?(?:for\\s+)?(?:every\\s?day|daily|each\\s+day)(?:\\s+(?:please|also))?$|^(?:aur\\s+)?(?:roz|har\\s+roz|rozana|har\\s+din|roju|rojoo|prathi\\s*roju)(?:\\s+(?:ka|ke\\s+liye|ki))?(?:\\s+(?:" + DO + "|lagao|pettu|yaad\\s+dilana|gurth?u\\s+" + CHEY + "))?$");
    private static final Pattern WEEKDAYS = Pattern.compile("^(?:and\\s+)?(?:make\\s+it\\s+|repeat\\s+it\\s+|only\\s+)?(?:for\\s+|on\\s+|every\\s+)?week\\s?days?(?:\\s+only)?$"), EVERY_WEEK = Pattern.compile("^(?:and\\s+)?(?:make\\s+it\\s+|repeat\\s+it\\s+)?every\\s+((?:mon|tues|wednes|thurs|fri|satur|sun)day)$");

    private static String amPm(String hhmm) {
        int h = Integer.parseInt(hhmm.substring(0, 2));
        return (h % 12 == 0 ? 12 : h % 12) + ":" + hhmm.substring(3) + (h < 12 ? " am" : " pm");
    }

    private static List<VoiceCommand> alarm(VoiceCommand last, String t) {
        if (!last.target.matches("\\d{2}:\\d{2}")) return null;
        if (REMOVE.matcher(t).matches() || t.equals("cancel")) return one(new VoiceCommand(VoiceCommand.Type.ALARM_CONTROL, "cancel:" + last.target));
        Matcher m = ANOTHER.matcher(t);
        if (m.matches()) { String at = FollowUps.clock(first(m), last.target); return at == null || at.equals(last.target) ? null : one(new VoiceCommand(VoiceCommand.Type.ALARM, at, last.message)); }
        VoiceCommand off = new VoiceCommand(VoiceCommand.Type.ALARM_CONTROL, "cancel:" + last.target);
        int by = ReminderMove.minutes(t); // "postpone it by 30 minutes"
        if (by % 1440 != 0) {
            int at = Math.floorMod(Integer.parseInt(last.target.substring(0, 2)) * 60 + Integer.parseInt(last.target.substring(3)) + by, 1440);
            return new ArrayList<>(Arrays.asList(off, new VoiceCommand(VoiceCommand.Type.ALARM, String.format(java.util.Locale.ROOT, "%02d:%02d", at / 60, at % 60), last.message)));
        }
        String value = FollowUps.value(t); // "make it 7" after "your next alarm is at 6:00 AM" too
        if ((m = NOT_THIS.matcher(t)).matches() || value != null) { String at = FollowUps.clock(m.matches() ? first(m) : value, last.target); return at == null || at.equals(last.target) ? null : new ArrayList<>(Arrays.asList(off, new VoiceCommand(VoiceCommand.Type.ALARM, at, last.message))); }
        String often = DAILY.matcher(t).matches() ? "every day" : WEEKDAYS.matcher(t).matches() ? "on weekdays" : (m = EVERY_WEEK.matcher(t)).matches() ? "every " + m.group(1) : null;
        VoiceCommand v = often == null ? null : VoiceCommand.parse("set an alarm for " + amPm(last.target) + " " + often);
        return v == null || v.type != VoiceCommand.Type.ALARM || v.message.equals(last.message) ? null : new ArrayList<>(Arrays.asList(off, v));
    }

    // ---------- reminders ----------

    /** The reminder with these words that was set last: "take tablets" may ring at 8, at 2 and at 9, and "make it 10" is about the one just set. */
    static final String NEWEST = "newest";
    private static final Pattern AT = Pattern.compile("^(?:(.*)\\s)?(\\d{2}:\\d{2})$"), IN_INSTEAD = Pattern.compile("^(?:no\\s+)?(?:" + NOW_MAKE + ")?in\\s+(\\d{1,3}\\s+(?:minutes?|hours?))(?:\\s+instead)?$");
    private static final String MOVE = "(?:" + KARO + "|rakho|rakh\\s*do|marchu|maarchu|pettu|change\\s+" + DO + ")";
    private static final Pattern NEAR = Pattern.compile("^(?:no\\s+)?" + NOW_MAKE + "(today|tomorrow)(?:\\s+instead)?$|^(?:no\\s+)?(today|tomorrow)\\s+instead$|^(?:nahi\\s+|kaadu\\s+)?(aaj|kal|repu|ivv?ala|ee\\s?roju)\\s+(?:ko\\s+|ki\\s+)?" + MOVE + "$");
    private static final Pattern MOVE_DAY = Pattern.compile("^(?:no\\s+)?" + NOW_MAKE + "(.+)$|^(?:no\\s+)?(.+?)\\s+(?:instead|" + MOVE + ")$");
    private static final Pattern NEW_WORDS = Pattern.compile("^(?:no\\s+)?(?:change|set|make)\\s+(?:it|that|the\\s+(?:text|words|note|reminder))\\s+to\\s+(?!\\d)(.+)$|^it\\s+should\\s+(?:be|say)\\s+(?!\\d)(.+)$");

    private static List<VoiceCommand> reminder(VoiceCommand last, String t, VoiceCommand now, boolean alone, LocalDate today) {
        int by = ReminderMove.minutes(t);
        if (last.message == null || last.message.isEmpty() || !alone && by == 0 && now.type != VoiceCommand.Type.TAP && now.type != VoiceCommand.Type.READ_SCREEN) return null;
        VoiceCommand gone = new VoiceCommand(VoiceCommand.Type.REMINDER_DELETE, last.message, NEWEST);
        if (REMOVE.matcher(t).matches() || t.equals("cancel") || t.matches("(?:cancel|delete|remove)\\s+(?:the|that)\\s+reminder")) return one(gone);
        if (READ.matcher(t).matches()) return one(new VoiceCommand(VoiceCommand.Type.REMINDER_LIST, ""));
        if (by != 0 && last.target.matches("\\+\\d{1,6}")) { // "in 10 minutes" is a timer of the Clock app: a new one
            int secs = Integer.parseInt(last.target.substring(1)) + by * 60;
            return secs <= 0 ? null : new ArrayList<>(Arrays.asList(gone, new VoiceCommand(VoiceCommand.Type.REMINDER, "+" + secs, last.message)));
        }
        if (by != 0) return one(new VoiceCommand(VoiceCommand.Type.INFO, "moto14:remmove", last.message + "|||by:" + by)); // "postpone it by 1 hour"
        Matcher at = AT.matcher(last.target), m = IN_INSTEAD.matcher(t);
        if (m.matches()) return new ArrayList<>(Arrays.asList(gone, new VoiceCommand(VoiceCommand.Type.REMINDER, "+" + FollowUps.seconds(m.group(1)), last.message)));
        String day = null, clock = null;
        if (at.matches()) { day = at.group(1) == null ? "" : at.group(1); clock = at.group(2); }
        String value = FollowUps.value(t);
        if (value != null && clock != null && last.type == VoiceCommand.Type.REMINDER_PLAN) {
            String to = FollowUps.clock(value, clock);
            return to == null || to.equals(clock) ? null : again(gone, last, day, to);
        }
        if (clock != null && value == null) {
            String often = DAILY.matcher(t).matches() ? "every day" : WEEKDAYS.matcher(t).matches() ? "every weekday" : (m = EVERY_WEEK.matcher(t)).matches() ? "every " + m.group(1) : null;
            if (often != null) {
                VoiceCommand v = VoiceCommand.parse("remind me " + often + " at " + amPm(clock) + " to do it");
                return v.type != VoiceCommand.Type.REMINDER_PLAN || v.target.equals(last.target) ? null : new ArrayList<>(Arrays.asList(gone, new VoiceCommand(VoiceCommand.Type.REMINDER_PLAN, v.target, last.message)));
            }
            if ((m = NEAR.matcher(t)).matches()) return again(gone, last, first(m).matches("today|aaj|ivv?ala|ee\\s?roju") ? "" : "tomorrow", clock);
            String on = t.matches(".*(?:week|month|hafte|vaaram|mahine|nela|weekend)") ? null : day(t, today); // "next monday", "repu"; "and tomorrow" is one more
            if (on != null) {
                LaterDay.Day d = LaterDay.find(on, today, 0);
                long days = on.equals("today") ? 0 : on.equals("tomorrow") ? 1 : d == null || d.date == null ? -1 : java.time.temporal.ChronoUnit.DAYS.between(today, d.date);
                List<VoiceCommand> moved = days < 0 ? null : again(gone, last, ahead(days, d), clock);
                if (moved != null && t.matches("(?:and|also|aur|inka|mariyu)\\s.*|.*\\s(?:too|also|bhi|kuda)")) moved.remove(0);
                return moved;
            }
            if ((m = MOVE_DAY.matcher(t)).matches()) {
                String w = first(m);
                LaterDay.Day d = LaterDay.find(w, today, 0);
                if (d != null && d.date != null && d.start == 0 && d.end == w.length()) { long days = java.time.temporal.ChronoUnit.DAYS.between(today, d.date); return days < 0 ? null : again(gone, last, ahead(days, d), clock); }
            }
        }
        if (value == null && (m = NEW_WORDS.matcher(t)).matches()) {
            VoiceCommand v = new VoiceCommand(last.type, last.target, first(m).replaceFirst("^(?:to|that)\\s+", ""));
            v.when = last.when;
            return new ArrayList<>(Arrays.asList(gone, v));
        }
        return null;
    }

    /** "" for today, "tomorrow", "dow:1" for the coming Monday, "in:12" further on: the day of a reminder. */
    private static String ahead(long days, LaterDay.Day d) { return days == 0 ? "" : days == 1 ? "tomorrow" : days < 7 && d != null && d.date != null ? "dow:" + d.date.getDayOfWeek().getValue() : "in:" + days; }

    /** The reminder taken off and set again for this day and time. */
    private static List<VoiceCommand> again(VoiceCommand gone, VoiceCommand last, String day, String clock) {
        VoiceCommand v = day.isEmpty() ? new VoiceCommand(VoiceCommand.Type.REMINDER, clock, last.message) : new VoiceCommand(VoiceCommand.Type.REMINDER_PLAN, day + " " + clock, last.message);
        if (last.type == v.type && last.target.startsWith(day + " ")) v.when = last.when; // "make it 10" of one "until friday": still until Friday
        return v.target.equals(last.target) ? null : new ArrayList<>(Arrays.asList(gone, v));
    }

    // ---------- money ----------

    private static final String RS = "\\s*(?:rs|rupees?|rupaye|rupay|rupayalu)?";
    private static final Pattern AND_SPENT = Pattern.compile("^(?:(?:and|also|aur|inka|plus|mariyu)\\s+)+(?:rs\\.?\\s+)?(\\d{1,7})" + RS + "\\s+(?:on\\s+|for\\s+|in\\s+)?([a-z].*?)(?:\\s+(?:pe|par|ke\\s+liye|ki|ku|kosam)(?:\\s+(?:kharch.*|pettanu|ayindi|kiye|kiya))?|\\s+(?:too|also|bhi|kuda))?$");
    private static final Pattern AND_SPENT_LAST = Pattern.compile("^(?:(?:and|also|aur|inka|plus|mariyu)\\s+)+([a-z].*?)\\s+(?:pe|par|ke\\s+liye|ki|ku|kosam|for)?\\s*(?:rs\\.?\\s+)?(\\d{1,7})" + RS + "$");
    private static final Pattern AMOUNT = Pattern.compile("^(?:(?:no|sorry|actually)\\s+)*(?:" + NOW_MAKE + "|it\\s+was\\s+|it's\\s+)(?:rs\\.?\\s+)?(\\d{1,7})" + RS + "$|^(?:(?:nahi|nahin|kaadu|kadu)\\s+)?(\\d{1,7})" + RS + "\\s+(?:" + KARO + "|marchu|maarchu)$|^(?:no|sorry|actually|nahi|nahin|kaadu|kadu)\\s+(\\d{1,7})" + RS + "$");

    private static List<VoiceCommand> spending(VoiceCommand last, String t) {
        Matcher m = AND_SPENT.matcher(t);
        if (m.matches() && !m.group(2).matches("(?:minutes?|hours?|percent|baje|am|pm)(?:\\s.*)?")) return said("i spent " + m.group(1) + " on " + m.group(2), VoiceCommand.Type.EXPENSE_ADD);
        if ((m = AND_SPENT_LAST.matcher(t)).matches()) return said("i spent " + m.group(2) + " on " + m.group(1), VoiceCommand.Type.EXPENSE_ADD);
        VoiceCommand undo = new VoiceCommand(VoiceCommand.Type.EXPENSE_UNDO, "");
        if (!(m = AMOUNT.matcher(t)).matches() || first(m).equals(last.target)) return null;
        return new ArrayList<>(Arrays.asList(undo, new VoiceCommand(VoiceCommand.Type.EXPENSE_ADD, first(m), last.message)));
    }

    // ---------- volume and brightness ----------

    private static final String BIT = "(?:\\s+(?:more|up|down|a\\s+(?:bit|little)(?:\\s+more)?|further))*", AUR = "(?:(?:thoda|thodi|zara|aur|inka|konchem|kaastha|inkonchem)\\s+)*";
    private static final Pattern UP = Pattern.compile("^(?:increase|raise|turn\\s+up|boost|pump\\s+up)\\s+" + IT + BIT + "$|^turn\\s+" + IT + "\\s+up" + BIT + "$|^(?:it'?s\\s+|still\\s+)*(?:too|very|so)\\s+(?:low|quiet|soft|dark|dim|less)$|^not\\s+(?:loud|bright)\\s+enough$|^(?:make\\s+it\\s+)?higher$|^up$"
            + "|^" + AUR + "(?:" + HI_IT + "\\s+)?(?:badhao|badha\\s*do|zyada\\s+karo|penchu|penchandi|pencheyyi|ekkuva\\s+" + CHEY + ")$|^(?:bahut|bohot|chaa?la)\\s+(?:kam|dheere|dheema|takkuva|thakkuva)\\s+(?:hai|undi)$");
    private static final Pattern DOWN = Pattern.compile("^(?:decrease|reduce|lower|turn\\s+down|dim)\\s+" + IT + BIT + "$|^turn\\s+" + IT + "\\s+down" + BIT + "$|^(?:it'?s\\s+|still\\s+)*(?:too|very|so)\\s+(?:loud|high|bright|much)$|^(?:make\\s+it\\s+)?lower$|^down$"
            + "|^" + AUR + "(?:" + HI_IT + "\\s+)?(?:kam\\s+" + KARO + "|ghatao|ghata\\s*do|th?agg?inchu|th?agg?inchandi|th?agg?incheyyi|th?akkuva\\s+" + CHEY + ")$|^(?:bahut|bohot|chaa?la)\\s+(?:zyada|jyada|tez|ekkuva)\\s+(?:hai|undi)$");
    private static final Pattern MAX = Pattern.compile("^(?:make\\s+it\\s+|set\\s+it\\s+(?:to\\s+)?|put\\s+it\\s+(?:on\\s+|to\\s+)?|turn\\s+it\\s+)?(?:full|max|maximum|(?:the\\s+)?highest|all\\s+the\\s+way(?:\\s+up)?)$|^(?:full|poora|max)\\s+(?:" + DO + "|pettu)$");
    private static final Pattern HALF = Pattern.compile("^(?:make\\s+it\\s+|set\\s+it\\s+(?:to\\s+)?|put\\s+it\\s+(?:on\\s+|to\\s+)?)?half(?:\\s?way)?$|^(?:aadha|adha|sagam|sagaaniki)(?:\\s+(?:" + DO + "|pettu))?$"), MIN = Pattern.compile("^(?:make\\s+it\\s+|set\\s+it\\s+(?:to\\s+)?)?(?:(?:the\\s+)?lowest|minimum|min)$");
    private static final Pattern MUTE = Pattern.compile("^(?:mute|silence)\\s+" + IT + "$|^mute\\s+" + DO + "$"), UNMUTE = Pattern.compile("^unmute\\s+" + IT + "$|^unmute\\s+" + DO + "$");

    private static List<VoiceCommand> level(VoiceCommand last, String t, VoiceCommand now) {
        boolean light = Pattern.matches(".*\\b(?:bright|dark|dim)\\b.*", t) || last.type == VoiceCommand.Type.BRIGHTNESS && !Pattern.matches(".*\\b(?:loud|quiet|soft)\\b.*", t); // "too bright" after the volume is about the screen
        VoiceCommand.Type type = light ? VoiceCommand.Type.BRIGHTNESS : VoiceCommand.Type.VOLUME;
        if (!light && now.type == VoiceCommand.Type.VOLUME) return null; // read right already
        String to = UP.matcher(t).matches() ? "up" : DOWN.matcher(t).matches() ? "down" : MAX.matcher(t).matches() ? "max" : light && MIN.matcher(t).matches() ? "min" : null;
        if (to != null) return one(new VoiceCommand(type, to));
        if (HALF.matcher(t).matches()) return one(light ? new VoiceCommand(type, "set:50") : new VoiceCommand(VoiceCommand.Type.VOLUME_SET, "50"));
        return light ? null : MUTE.matcher(t).matches() ? one(new VoiceCommand(type, "mute")) : UNMUTE.matcher(t).matches() ? one(new VoiceCommand(type, "unmute")) : null;
    }

    // ---------- the same words in another app ----------

    private static final String APP = "(youtube|yt|spotify|jio\\s?saavn|gaana|wynk|youtube\\s+music|yt\\s+music|amazon\\s+music|amazon|flipkart|google|instagram|play\\s+store|maps|google\\s+maps|zomato|swiggy|myntra|meesho|netflix|hotstar|prime\\s+video)";
    private static final Pattern ELSEWHERE = Pattern.compile("^(?:play|search|find|open|watch|look|put|try|check)\\s+(?:for\\s+)?(?:it|that|this|the\\s+same|(?:the|that|this)\\s+song)\\s+(?:on|in)\\s+" + APP + "(?:\\s+instead)?$|^(?:and\\s+|now\\s+|try\\s+)?(?:on|in)\\s+" + APP + "(?:\\s+instead)?$"
            + "|^(?:" + HI_IT + "\\s+|" + TE_IT + "\\s+)?" + APP + "\\s+(?:pe|par|mein|me|lo)(?:\\s+(?:chalao|chala\\s*do|bajao|baja\\s*do|lagao|laga\\s*do|dhundo|dhoondo|dekho|pettu|vetuku|chudu|(?:play|search)\\s+" + DO + "))?$");

    private static List<VoiceCommand> elsewhere(VoiceCommand last, String heard, String t) {
        if (last.message == null || last.message.isEmpty()) return null;
        Matcher m = ELSEWHERE.matcher(t);
        if (!m.matches()) return null;
        String app = first(m);
        return said((VoiceCommand.wantsPlay(heard) || t.startsWith("play") ? "play " : "search ") + last.message + " on " + app, VoiceCommand.Type.SEARCH);
    }

    /** The words a command is run with: "on spotify" after a song that was asked to play still plays it. */
    static String words(VoiceCommand v, String heard, String text) {
        return v.type == VoiceCommand.Type.SEARCH && heard != null && VoiceCommand.wantsPlay(heard) && !VoiceCommand.wantsPlay(text) ? "play " + v.message + " on " + v.target : text;
    }

    private static final Pattern REOPEN = Pattern.compile("^(?:open|start|launch)\\s+(?:it|that)(?:\\s+(?:again|back|up))*$|^reopen(?:\\s+(?:it|that))?$|^(?:" + HI_IT + "\\s+|" + TE_IT + "\\s+)?(?:phir\\s+se|fir\\s+se|dobara|wapas|malli)\\s+(?:kholo|khol\\s*do|open\\s+" + DO + "|teruvu)$");

    // ---------- notes ----------

    private static List<VoiceCommand> note(VoiceCommand last, String t, VoiceCommand now, boolean alone) {
        if (REMOVE.matcher(t).matches() && !ALL_GONE.matcher(t).matches()) return one(new VoiceCommand(VoiceCommand.Type.CLEAR_NOTES, "last"));
        if (last.type == VoiceCommand.Type.READ_NOTES) {
            int which = nth(t, 9); // counted as they were read out: the newest first
            return which > 0 ? one(new VoiceCommand(VoiceCommand.Type.CLEAR_NOTES, which == 1 ? "last" : which == 9 ? "oldest" : String.valueOf(which))) : ALL_GONE.matcher(t).matches() ? one(new VoiceCommand(VoiceCommand.Type.CLEAR_NOTES, "")) : null;
        }
        if (READ.matcher(t).matches()) return one(new VoiceCommand(VoiceCommand.Type.READ_NOTES, "last"));
        Matcher m = NEW_WORDS.matcher(t);
        return alone && m.matches() ? new ArrayList<>(Arrays.asList(new VoiceCommand(VoiceCommand.Type.CLEAR_NOTES, "last!"), new VoiceCommand(VoiceCommand.Type.NOTE, "", first(m)))) : null;
    }

    // ---------- a word ----------

    private static final Pattern SPELL_IT = Pattern.compile("^(?:how\\s+(?:do\\s+you\\s+|to\\s+)?)?spell\\s+(?:it|that)(?:\\s+(?:again|out|once\\s+more))*$|^(?:iska|uska|iski|uski)\\s+spelling(?:\\s+(?:kya\\s+hai|batao))?$|^(?:daani|dani|deeni|dini)\\s+spelling(?:\\s+(?:enti|cheppu))?$");
    private static final Pattern MEAN = Pattern.compile("^(?:and\\s+)?what\\s+does\\s+(?:it|that|this)\\s+mean$|^(?:and\\s+)?what(?:'s|s|\\s+is)\\s+(?:its|the|it's)\\s+meaning$|^(?:and\\s+)?(?:its\\s+|the\\s+)?meaning$|^(?:iska|uska)\\s+(?:matlab|arth|meaning)(?:\\s+(?:kya\\s+hai|batao))?$|^(?:daani|dani|deeni|dini)\\s+(?:arth?h?am|ardham|meaning)(?:\\s+(?:enti|cheppu))?$");

    private static List<VoiceCommand> word(String w, String t, boolean spelled) {
        if (SPELL_IT.matcher(t).matches()) return one(new VoiceCommand(VoiceCommand.Type.SPELL, w));
        return spelled && w.indexOf(' ') < 0 && MEAN.matcher(t).matches() ? said("what is the meaning of " + w, VoiceCommand.Type.INFO) : null;
    }

    // ---------- quiet for a while ----------

    private static final Pattern FOR = Pattern.compile("^(?:no\\s+)?(?:" + NOW_MAKE + ")?(?:for\\s+)?(\\d{1,3})\\s*(minutes?|mins?|hours?|hrs?|ghante|ghanta|gantalu|ganta|nimishalu|minute)(?:\\s+(?:instead|only|ke\\s+liye|kosam|varaku|" + DO + "|pettu))*$"), UNTIL = Pattern.compile("^(?:make\\s+it\\s+)?(?:until|till)\\s+(\\d{1,2}(?:[: ]\\d{2})?\\s*(?:am|pm)?)$");

    private static List<VoiceCommand> quiet(VoiceCommand last, String t) {
        String kind = last.type == VoiceCommand.Type.DND ? "on".equals(last.target) ? "dnd" : null : last.target;
        if (kind == null) return null;
        if (REMOVE.matcher(t).matches() || STOP.matcher(t).matches()) return one(kind.equals("dnd") ? new VoiceCommand(VoiceCommand.Type.DND, "off") : new VoiceCommand(VoiceCommand.Type.RINGER, "normal"));
        Matcher m = FOR.matcher(t);
        if (m.matches()) return one(new VoiceCommand(VoiceCommand.Type.QUIET_FOR, kind, "+" + Integer.parseInt(m.group(1)) * (m.group(2).matches("m.*|n.*") ? 1 : 60)));
        return (m = UNTIL.matcher(t)).matches() ? said((kind.equals("dnd") ? "do not disturb" : kind) + " until " + m.group(1), VoiceCommand.Type.QUIET_FOR) : null;
    }

    private static final Pattern SWITCH = Pattern.compile("^(?:turn|switch|put)\\s+(?:it|that)\\s+(on|off)\\s+(?:again|back)$|^(?:turn|switch|put)\\s+(?:it|that)\\s+back\\s+(on|off)$|^(?:" + HI_IT + "\\s+|" + TE_IT + "\\s+)?(?:phir\\s+se|fir\\s+se|dobara|wapas|malli)\\s+(on|off|band|chalu)\\s+" + DO + "$");
    private static final Pattern FAR = Pattern.compile("^how\\s+(?:far|long|much\\s+time)(?:\\s+(?:is|will|does|would)(?:\\s+(?:it|that))?(?:\\s+(?:take|away|from\\s+here|to\\s+(?:reach|get\\s+there)))*)?$|^(?:kitni|kitna)\\s+(?:door|dur|time\\s+lagega|samay\\s+lagega)(?:\\s+hai)?$|^entha\\s+(?:dooram|duram|time\\s+(?:padutundi|paduthundi|padthundi)|sepu\\s+(?:padutundi|paduthundi))(?:\\s+undi)?$");
}
