package com.growthos.jarvis;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.TextStyle;
import java.util.Locale;

/**
 * Commands that can be read two ways, or miss one detail, where guessing did the wrong thing: Jarvis asks one short
 * question instead.
 * <ul>
 * <li>"timer for 5": minutes or seconds?</li>
 * <li>"screen timeout set karo", "screen timeout 45 minutes": how long?</li>
 * <li>"kal ravi ko message bhejo happy birthday": what time tomorrow? (It was sent at once.)</li>
 * <li>"set an alarm for monday 7 am": every Monday, or once? (Android's clock has no alarm for one later day.)</li>
 * <li>"remind me at 6 pm": what about? (The reminder was called "reminder".)</li>
 * <li>"i have a meeting tomorrow at 5": shall I remind you? ({@link Plans})</li>
 * </ul>
 * Pure Java (unit-tested); {@link Conversation} asks and listens. {@link AskMissing} does the same for bare commands.
 */
final class AskUnclear {
    private AskUnclear() { }

    /** One question, and what each answer means. */
    abstract static class Ask {
        final String question;
        Ask(String question) { this.question = question; }
        /** The whole command in words made with the answer, or null when the answer doesn't settle it. */
        abstract String complete(String answer);
        /** The finished command, for a question whose answer is the owner's own words; else null. */
        VoiceCommand done(String answer) { return null; }
        /** What is done when nobody answers, or null (nothing is done). */
        VoiceCommand otherwise() { return null; }
    }

    private static final String DO = "(?:karo|kar do|kardo|kar de|kar dena|karna|lagao|laga do|laga dena|lagana|rakho|chalu karo|start karo|set karo|set kar do|pettu|pettandi|pettava|pettey|chey|cheyi|cheyyi|cheyyandi|set chey|set cheyi|set cheyyi|start cheyi|start cheyyi)";
    private static final String SEND = "(?:bhejo|bhej do|bhej de|bhej dena|bhejna|pampu|pampinchu|pampandi|pampey|pettu|pettandi|send karo|send kar do|send cheyi|send cheyyi|karo|kar do|chey|cheyi|cheyyi)";

    /** The question for this sentence, or null when it is clear (or not one of these). c = how it reads now. */
    static Ask of(String heard, VoiceCommand c, LocalDateTime now) {
        if (heard == null || c == null) return null;
        String t = Reword12.plain(heard);
        if (t.isEmpty()) return null;
        Ask a = c.type == VoiceCommand.Type.REMINDER || c.type == VoiceCommand.Type.REMINDER_PLAN ? null : SendWhen.thing(t, now); // "send the pdf to ravi tomorrow at 9"
        if (a == null && (c.type == VoiceCommand.Type.UNKNOWN || c.type == VoiceCommand.Type.OPEN_APP)) a = timer(t);
        if (a == null && (c.type == VoiceCommand.Type.UNKNOWN || "moto14:page".equals(c.target))) a = screenTimeout(t); // it opened the Display page and left the rest to the owner
        if (a == null && (c.type == VoiceCommand.Type.UNKNOWN || c.type == VoiceCommand.Type.SEND_MESSAGE)) a = messageTime(heard, t, c);
        if (a == null) a = LaterDay.ask(heard, t, c, now);
        if (a == null) a = SendWhen.ask(heard, t, c, now); // "priya ki ellundi happy birthday cheppu"
        if (a == null && c.type == VoiceCommand.Type.UNKNOWN) a = LaterDay.alarm(t, now);
        if (a == null && (c.type == VoiceCommand.Type.UNKNOWN || c.type == VoiceCommand.Type.ALARM)) a = MoreAlarms.span(t, now); // "an alarm for the next 3 days at 6 am"
        if (a == null && (c.type == VoiceCommand.Type.UNKNOWN || c.type == VoiceCommand.Type.ALARM)) a = alarmDay(t, now);
        if (a == null && c.type == VoiceCommand.Type.UNKNOWN) a = reminderDay(t);
        if (a == null && (c.type == VoiceCommand.Type.REMINDER || c.type == VoiceCommand.Type.REMINDER_PLAN) && Reminders.NO_TASK.equals(c.message)) a = reminderWhat(c);
        if (a == null) a = RepeatSpan.ask(t, c); // "every day until my exam"
        if (a == null) a = Plans.of(heard, t, c, now);
        return a;
    }

    private static boolean is(String said, VoiceCommand.Type type) { return VoiceCommand.parse(said).type == type; }

    // ---------- timers ----------

    private static final String N = "(\\d{1,3}|[a-z]+(?: [a-z]+)??)";
    private static final Pattern TIMER = Pattern.compile("^(?:(?:set|start|put|make|create|add)\\s+)?(?:an?\\s+|the\\s+|my\\s+)?timer\\s+(?:(?:for|of|to)\\s+)?" + N + "(?:\\s+(?:ka|ki|ke))?(?:\\s+" + DO + ")?$"
            + "|^" + N + "\\s+(?:(?:ka|ki|ke|ku)\\s+)?timer(?:\\s+" + DO + ")?$|^timer\\s+" + DO + "\\s+" + N + "$|^(?:set|start|put)\\s+(?:an?\\s+)?" + N + "\\s+timer$");
    private static final Pattern THEN = Pattern.compile("^(.+?)(\\s+(?:and|aur)\\s+(.+))$");

    private static Ask timer(String t) {
        if (!t.contains("timer")) return null;
        String then = "";
        Matcher m = THEN.matcher(t); // "timer for 5 and turn on the torch": the rest is done after the answer
        if (m.matches() && !is(m.group(3), VoiceCommand.Type.UNKNOWN)) { t = m.group(1); then = m.group(2); }
        if (!(m = TIMER.matcher(t)).matches()) return null;
        final int n = count(first(m));
        if (n <= 0) return null;
        final String rest = then;
        return new Ask(n + (n == 1 ? " minute or 1 second" : " minutes or " + n + " seconds") + ", Boss?") {
            @Override String complete(String answer) {
                String a = latin(answer), unit = unit(a);
                if (unit == null) return null;
                int other = length(a); // "10 minutes": a new length
                return (other > 0 ? "set a timer for " + spoken(other) : "set a timer for " + n + " " + unit) + rest;
            }
        };
    }

    /** "minutes", "second", "nimishalu", "ghante": the unit named in an answer, or null when it names none, or two. */
    private static String unit(String a) {
        boolean min = a.matches(".*\\b(?:min|mins|minute|minutes|minat|minit|minut|nimish[a-z]*)\\b.*");
        boolean sec = a.matches(".*\\b(?:sec|secs|second|seconds|sekand|sekond|secon|kshan[a-z]*)\\b.*");
        boolean hour = a.matches(".*\\b(?:hour|hours|hr|hrs|ghant[a-z]*|gant[a-z]*)\\b.*");
        if ((min ? 1 : 0) + (sec ? 1 : 0) + (hour ? 1 : 0) != 1 || a.matches(".*\\b(?:not|nahi|nahin|mat|kaadu|vaddu)\\b.*")) return null;
        return min ? "minutes" : sec ? "seconds" : "hours";
    }

    /** "5", "five", "paanch", "aidu" as a number, or -1. */
    static int count(String w) {
        if (w.matches("\\d+")) return Integer.parseInt(w);
        int secs = length(w + " minutes");
        if (secs < 0) secs = length(w + " nimishalu");
        return secs > 0 && secs % 60 == 0 ? secs / 60 : -1;
    }

    /** Seconds in "5 minutes", "aadha ghanta", "aidu nimishalu", or -1: read by the timer rules, so all their wordings count. */
    static int length(String a) {
        for (String said : new String[]{"set a timer for " + a, a + " ka timer lagao", a + " timer pettu"}) {
            VoiceCommand v = VoiceCommand.parse(said);
            if (v.type == VoiceCommand.Type.TIMER && Pattern.matches("\\d{1,6}", v.target)) return Integer.parseInt(v.target);
        }
        return -1;
    }

    private static String spoken(int secs) { return secs % 60 == 0 ? secs / 60 + " minutes" : secs + " seconds"; }

    // ---------- screen timeout ----------

    private static final Pattern TIMEOUT = Pattern.compile("^(?:(?:please\\s+)?(?:set|change|make|adjust|edit)\\s+)?(?:the\\s+|my\\s+|my phone's\\s+)?(?:screen|display)\\s+(?:timeout|time out|off time)(?:\\s+(?:ko\\s+)?(?:" + DO + "|change " + DO + "|badlo|badal do|marchu|maarchu))?$"
            + "|^(?:set\\s+|change\\s+|make\\s+)?(?:the\\s+|my\\s+)?(?:screen|display)\\s+(?:timeout|time out|off time)\\s+(?:to\\s+)?\\d{1,3}\\s*[a-z]+(?:\\s+(?:ka\\s+)?" + DO + ")?$");

    private static Ask screenTimeout(String t) {
        if (!TIMEOUT.matcher(t).matches()) return null;
        return new Ask("How long should the screen stay on, Boss? From 15 seconds to 30 minutes.") {
            @Override String complete(String answer) {
                String a = latin(answer).replaceFirst("^(?:for|to)\\s+", "");
                // "2" alone can only be minutes: the shortest is 15 seconds. "30" could be both.
                int secs = a.matches("\\d{1,2}") ? (Integer.parseInt(a) < 15 ? Integer.parseInt(a) * 60 : -1) : length(a);
                String said = "screen timeout " + spoken(secs);
                return secs > 0 && is(said, VoiceCommand.Type.SCREEN_TIMEOUT) ? said : null;
            }
        };
    }

    // ---------- a message for tomorrow ----------

    private static final String PART = "(?:subah|savere|udayam|poddunna|poddunne|dopahar|madhyahnam|shaam|sham|saayantram|sayantram|raat|raatri|ratri|morning|afternoon|evening|night)";
    private static final String DAY = "(?:kal|repu|tomorrow)(?:\\s+(" + PART + "))?(?:\\s+ko)?";
    private static final String NAME = "((?:[a-z]{2,}\\s+){1,3}(?:aur|mariyu|and)\\s+[a-z]{2,}?|[a-z]{2,}?(?:\\s(?!ko\\b|ki\\b|ku\\b|gariki\\b)[a-z]{2,}?)?)(?:\\s?gari)?(?:\\s?(?:ki|ku)|\\s(?:ko|ni))";
    private static final String MSG = "(?:whatsapp\\s+(?:pe\\s+|par\\s+|lo\\s+)?)?(?:message|msg|whatsapp)";
    /** Each rule: 1 = part of the day, 2 = who, 3 = the words. The day is said outside the words, so it is not part of them. */
    private static final Pattern[] TOMORROW = {
            Pattern.compile("^" + DAY + "\\s+" + NAME + "\\s+" + MSG + "\\s+" + SEND + "\\s+(?:ki\\s+)?(.+?)(?:\\s+ani)?$"),
            Pattern.compile("^" + DAY + "\\s+" + NAME + "\\s+(.+?)\\s+(?:(?:ani|ka)\\s+)?(?:" + MSG + "\\s+" + SEND + "|bhejo|bhej do|bhej dena|bhejna|pampu|pampinchu|pampandi)$"),
            Pattern.compile("^(?:tomorrow)(?:\\s+(" + PART + "))?\\s+(?:send|message|text|whatsapp|wish)\\s+(?!(?:a|an|the|my|me|it|this|that|message|email|mail|to)\\b)([a-z]+)\\s+(?:a\\s+message\\s+)?(?:saying\\s+|that\\s+)?(.+)$"),
            Pattern.compile("^(?:send\\s+(?=[a-z]+\\s+a\\s+(?:message|text|msg)\\s+tomorrow))()([a-z]+)\\s+a\\s+(?:message|text|msg)\\s+tomorrow\\s+(?:saying|that)\\s+(.+)$"),
            Pattern.compile("^(?:message|text|send\\s+a\\s+(?:message|text|msg)\\s+to)\\s+([a-z]+(?:\\s[a-z]+)?)\\s+tomorrow(?:\\s+(" + PART + "))?\\s+saying\\s+(.+)$"),
            Pattern.compile("^send\\s+([a-z]+(?:\\s[a-z]+)?)\\s+tomorrow(?:\\s+(" + PART + "))?\\s+(?:saying\\s+|that\\s+)?(happy .+|good .+|hi|hello)$"),
            Pattern.compile("^" + NAME + "\\s+" + DAY + "\\s+" + MSG + "\\s+" + SEND + "\\s+(?:ki\\s+)?(.+?)(?:\\s+ani)?$"),
    };
    private static final String WHO_EN = "((?!(?:me|myself|it|this|that)\\b)[a-z]+(?:\\s[a-z]+)?(?:(?:\\s[a-z]+)?\\s(?:and|aur|mariyu)\\s[a-z]+)?)";
    /** The day after the name ("send happy birthday to amma tomorrow" lost it and went at once): 1 = the words, 2 = who, 3 = part of the day. */
    private static final Pattern NAME_THEN_DAY = Pattern.compile("^send\\s+(.+?)\\s+to\\s+(?:my\\s+)?" + WHO_EN + "\\s+tomorrow(?:\\s+(" + PART + "))?(?:\\s+on whatsapp)?$");
    /** No words yet: "message amma tomorrow", "kal amma ko message bhejo". */
    private static final Pattern NO_WORDS = Pattern.compile("^(?:message|text|whatsapp|(?:send|schedule)\\s+(?:an?\\s+)?(?:whatsapp\\s+)?(?:message|text|msg)\\s+(?:to|for))\\s+(?:my\\s+)?([a-z]+(?:\\s(?:and|aur|mariyu)\\s[a-z]+)?|(?<=(?:to|for) )[a-z]+\\s[a-z]+)\\s+tomorrow(?:\\s+(" + PART + "))?$");
    private static final Pattern NO_WORDS_IN = Pattern.compile("^" + DAY + "\\s+" + NAME + "\\s+" + MSG + "\\s+" + SEND + "$");
    private static final Pattern NOT_WORDS = Pattern.compile("(?:(?:a |ek |oka )?(?:message|msg|whatsapp|sms|mail|email|photo|video)|(?:(?:na|naa|meri|my|apni) )?location|\\d+.*)");

    static Ask messageTime(String heard, String t, VoiceCommand c) {
        if (!t.matches(".*\\b(?:kal|repu|tomorrow)\\b.*")) return null;
        Matcher day = NO_WORDS.matcher(t);
        if (day.matches()) return messageAt(day.group(1), day.group(2), "");
        if ((day = NO_WORDS_IN.matcher(t)).matches()) return messageAt(day.group(2), day.group(1), "");
        // Only when it is read as these words to this person: "send ravi i am going to goa tomorrow" is for Ravi.
        if ((day = NAME_THEN_DAY.matcher(t)).matches() && c.type == VoiceCommand.Type.SEND_MESSAGE && c.target.toLowerCase(Locale.ROOT).replaceFirst("^(?:to )?(?:my )?", "").startsWith(day.group(2)) && !day.group(1).matches("[a-z]+ (?:i|i'm|im|we|he|she|they|is|are) .*") && !NOT_WORDS.matcher(day.group(1)).matches()) return messageAt(day.group(2), day.group(3), day.group(1));
        for (int i = 0; i < TOMORROW.length; i++) {
            Matcher m = TOMORROW[i].matcher(t);
            if (!m.matches()) continue;
            boolean nameFirst = i >= 4;
            final String who = m.group(nameFirst ? 1 : 2), part = m.group(nameFirst ? 2 : 1);
            String words = m.group(3);
            if (Reword12.nobody(who) || NOT_WORDS.matcher(words).matches()) return null;
            // The owner's own script goes to the other person, not our spelling of it.
            final String own = HindiScript.has(heard) ? HindiScript.original(heard, words) : TeluguScript.has(heard) ? TeluguScript.original(heard, words) : words;
            return messageAt(who, part, own);
        }
        return null;
    }

    private static Ask messageAt(String who, String part, String words) {
        if (Reword12.nobody(who)) return null;
        return new Ask("What time tomorrow, Boss?") {
            @Override String complete(String answer) {
                String at = clock(latin(answer), part);
                if (at == null) return null;
                String said = words.isEmpty() ? "send a message to " + who + " tomorrow at " + at : "schedule a message to " + who + " tomorrow at " + at + " saying " + words;
                return is(said, VoiceCommand.Type.SEND_LATER) ? said : null;
            }
        };
    }

    private static final Pattern CLOCK = Pattern.compile("^(?:tomorrow\\s+)?(?:at\\s+)?(\\d{1,2}(?:[: ]\\d{2})?)(?:\\s*(am|pm))?(?:\\s+(?:o'?clock|baje|ki|ku|gantalaku|gantalaki))?$");

    /** "9 am", "subah 9 baje", "udayam 9 ki", "morning" as a time ("9 am"), or null. part = the part of the day already said. */
    static String clock(String a, String part) {
        String w = Reword12.whenAnswer(a);
        if (w.equals(a)) w = ReminderWhen.partOfDay(a);
        Matcher m = CLOCK.matcher(w);
        if (!m.matches()) return null;
        String at = m.group(1).replace(' ', ':'), half = m.group(2);
        if (half != null) return at + " " + half;
        if (part == null || part.isEmpty()) return at;
        String in = part.equals("morning") ? "subah" : part.equals("afternoon") ? "dopahar" : part.equals("evening") ? "shaam" : part.equals("night") ? "raat" : part;
        String when = Reword12.when(in + " " + at);
        return when == null ? null : when.replaceFirst("^at ", "");
    }

    // ---------- an alarm on one day ----------

    private static final String[] DAYS = {"monday|mon|somvaa?r|somwaa?r|somavaa?ram", "tuesday|tue|mangalvaa?r|mangalwaa?r|mangalavaa?ram", "wednesday|wed|budhvaa?r|budhwaa?r|budhavaa?ram",
            "thursday|thu|guruvaa?r|guruwaa?r|guruvaa?ram", "friday|fri|shukravaa?r|shukrawaa?r|s(?:h)?ukravaa?ram", "saturday|sat|shanivaa?r|shaniwaa?r|s(?:h)?anivaa?ram", "sunday|sun|ravivaa?r|raviwaa?r|itvaa?r|itwaa?r|aa?divaa?ram"};
    private static final String ANY_DAY = "(?:(?:next|this|coming|agle|is|vache|vachhe|ee)\\s+)?(" + String.join("|", DAYS) + ")";
    private static final String TIME = "(\\d{1,2}(?:[: ]\\d{2})?(?:\\s*(?:am|pm))?(?:\\s+o'?clock)?)";
    private static final String ALARM = "(?:set\\s+|put\\s+|keep\\s+)?(?:an?\\s+|the\\s+|my\\s+)?alarm";
    /** "subah 7 baje", "udayam 6 ki", "7 pm ko". */
    private static final String SPOKEN = "((?:" + PART + "\\s+)?\\d{1,2}(?:[: ]\\d{2})?\\s+(?:gantalaku|gantalaki|ki|ku|baje))";
    private static final String RING = "(?:(?:ka\\s+|ke\\s+)?alarm\\s+" + DO + "|jagao|jaga do|jaga dena|jagana|uthao|utha do|utha dena|uthana|(?:nidra\\s+)?(?:lepu|lepandi|lepava|lepey))";
    private static final Pattern DAY_TIME = Pattern.compile("^(?:" + ALARM + "\\s+(?:for\\s+|on\\s+)?|wake me(?: up)?\\s+(?:on\\s+)?)" + ANY_DAY + "\\s+(?:at\\s+)?" + TIME + "$");
    private static final Pattern TIME_DAY = Pattern.compile("^(?:" + ALARM + "\\s+(?:for\\s+|at\\s+)?|wake me(?: up)?\\s+(?:at\\s+)?)" + TIME + "\\s+(?:on\\s+|for\\s+)?" + ANY_DAY + "$");
    private static final Pattern DAY_SPOKEN = Pattern.compile("^(?:mujhe\\s+|nannu\\s+|naku\\s+)?" + ANY_DAY + "\\s+(?:ko\\s+|roju\\s+)?(?:mujhe\\s+|nannu\\s+)?" + SPOKEN + "\\s+(?:nannu\\s+)?" + RING + "$");
    private static final Pattern DAY_ONLY = Pattern.compile("^(?:" + ALARM + "\\s+(?:for|on)\\s+|wake me(?: up)?\\s+(?:on\\s+)?)" + ANY_DAY + "$|^" + ANY_DAY + "\\s+(?:ko\\s+|ka\\s+|ki\\s+)?alarm\\s+" + DO + "$");
    private static final Pattern EVERY = Pattern.compile("^(?:mujhe\\s+|nannu\\s+)?(?:har|prathi|prati|every)\\s+(.+)$");

    /** Which day a word names ("somvar", "friday"), or null. */
    static DayOfWeek day(String w) {
        for (int i = 0; i < DAYS.length; i++) if (w.matches(DAYS[i])) return DayOfWeek.of(i + 1);
        return null;
    }

    private static String name(DayOfWeek d) { return d.getDisplayName(TextStyle.FULL, Locale.ENGLISH); }

    /** "har somvar 7 baje alarm lagao", "prathi somavaram 6 ki alarm pettu": the alarm for every Monday, or null. */
    static String everyWeek(String t) {
        Matcher e = EVERY.matcher(t);
        Matcher m = e.matches() ? DAY_SPOKEN.matcher(e.group(1)) : null;
        String at = m != null && m.matches() ? Reword12.when(m.group(2)) : null;
        return at == null ? null : "set an alarm for " + at.replaceFirst("^at ", "") + " every " + name(day(m.group(1))).toLowerCase(Locale.ROOT);
    }

    private static Ask alarmDay(String t, LocalDateTime now) {
        Matcher m = DAY_ONLY.matcher(t);
        if (m.matches()) {
            final String on = name(day(first(m)));
            return new Ask("What time on " + on + ", Boss?") {
                @Override String complete(String answer) {
                    String at = clock(latin(answer), null);
                    return at == null ? null : "set an alarm for " + on.toLowerCase(Locale.ROOT) + " at " + at;
                }
            };
        }
        final DayOfWeek day;
        final String at;
        if ((m = DAY_TIME.matcher(t)).matches()) { day = day(m.group(1)); at = m.group(2); }
        else if ((m = TIME_DAY.matcher(t)).matches()) { day = day(m.group(2)); at = m.group(1); }
        else if ((m = DAY_SPOKEN.matcher(t)).matches()) {
            String w = Reword12.when(m.group(2));
            if (w == null) return null;
            day = day(m.group(1));
            at = w.replaceFirst("^at ", "");
        } else return null;
        VoiceCommand once = VoiceCommand.parse("set an alarm for " + at);
        if (day == null || once.type != VoiceCommand.Type.ALARM || !once.target.matches("\\d{2}:\\d{2}")) return null;
        final LocalTime clock = LocalTime.parse(once.target);
        // The clock's next 7 AM is on that day already: a plain alarm, nothing to ask.
        LocalDate next = clock.isAfter(now.toLocalTime()) ? now.toLocalDate() : now.toLocalDate().plusDays(1);
        final boolean soon = next.getDayOfWeek() == day;
        final String on = name(day).toLowerCase(Locale.ROOT);
        // The hour the alarm would ring, said in full: a reminder reads a bare "7" as the evening.
        final String exact = (clock.getHour() + 11) % 12 + 1 + String.format(Locale.ROOT, ":%02d", clock.getMinute()) + (clock.getHour() < 12 ? " am" : " pm");
        return new Ask(soon ? null : "Every " + name(day) + ", Boss, or a reminder just once?") {
            @Override String complete(String answer) {
                if (soon) return "set an alarm for " + at;
                String a = latin(answer);
                boolean every = a.matches(".*\\b(?:every|each|weekly|repeat|always|har|roz|hamesha|prathi|prati|prathee|anni)\\b.*");
                boolean one = a.matches(".*\\b(?:once|one time|only|just|this|reminder|next|coming|sirf|bas|ek baar|ek hi|ek bar|isi|is|oka|okka|okkasari|okasari|ee|matrame)\\b.*");
                if (every == one) return null;
                return every ? "set an alarm for " + at + " every " + on
                        : "remind me on " + on + " at " + exact + (clock.getHour() < 11 ? " to wake up" : " about my alarm");
            }
            /** No answer (the owner has put the phone down): it still rings that day, and Jarvis says it repeats. */
            @Override VoiceCommand otherwise() { return VoiceCommand.parse("set an alarm for " + at + " every " + on); }
        };
    }

    // ---------- a reminder of nothing ----------

    private static final Pattern NOTHING = Pattern.compile("^(?:no|nothing|nahi|nahin|kuch nahi|kuch bhi nahi|kuch nahin|emi ledu|em ledu|ledu|anything|just remind me|bas yaad dilana)$");

    private static final Pattern REMIND_DAY = Pattern.compile("^remind me\\s+(?:on\\s+)?(tomorrow|" + ANY_DAY + ")$|^(?:mujhe\\s+|naku\\s+|naaku\\s+)?(kal|repu)\\s+(?:mujhe\\s+|naku\\s+)?(?:yaad\\s+(?:dilana|dila dena|dila do|dilao)|gurth?u\\s+(?:chey|cheyi|cheyyi|cheyandi|cheyyandi))$");

    /** "remind me tomorrow": what about? With no other time said, the reminder is at 9 AM, and Jarvis says so. */
    private static Ask reminderDay(String t) {
        Matcher m = REMIND_DAY.matcher(t);
        if (!m.matches()) return null;
        DayOfWeek d = m.group(2) == null ? null : day(m.group(2));
        final String on = d == null ? "tomorrow" : "on " + name(d);
        return new Ask("What should I remind you about " + on + ", Boss?") {
            @Override String complete(String answer) { return null; }
            @Override VoiceCommand done(String answer) {
                String task = task(answer);
                if (task.isEmpty() || NOTHING.matcher(latin(task)).matches() || is(task, VoiceCommand.Type.CANCEL)) return null;
                VoiceCommand v = VoiceCommand.parse("remind me " + on.toLowerCase(Locale.ROOT) + " to call");
                return v.type == VoiceCommand.Type.REMINDER_PLAN ? VoiceCommand.withMessage(v, task) : null;
            }
        };
    }

    /** The owner's answer to "what about?" without the words around it ("to call amma" → "call amma"). */
    private static String task(String answer) {
        String a = answer == null ? "" : answer.trim().replaceFirst("[.!?।]+$", "");
        return a.replaceFirst("(?i)^(?:remind me\\s+)?(?:to|about|that|ki)\\s+", "").replaceFirst("(?i)\\s+(?:ani|అని)$", "").trim();
    }

    private static Ask reminderWhat(VoiceCommand c) {
        return new Ask("What should I remind you about, Boss?") {
            @Override String complete(String answer) { return null; }
            @Override VoiceCommand done(String answer) {
                String task = task(answer);
                if (task.isEmpty() || NOTHING.matcher(latin(task)).matches()) return c;
                return is(task, VoiceCommand.Type.CANCEL) ? null : VoiceCommand.withMessage(c, task);
            }
            /** Never lost: with no answer it is set as it always was. */
            @Override VoiceCommand otherwise() { return c; }
        };
    }

    // ---------- answers ----------

    private static String latin(String answer) { return answer == null ? "" : Reword12.plain(answer); }

    private static String first(Matcher m) {
        for (int g = 1; g <= m.groupCount(); g++) if (m.group(g) != null) return m.group(g);
        return "";
    }
}
