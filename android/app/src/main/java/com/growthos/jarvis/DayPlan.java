package com.growthos.jarvis;

import android.Manifest;
import android.content.Context;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.Future;
import org.json.JSONObject;

/**
 * "What's my plan for today", "tell me everything I need to know today", "ivala naa plan enti": the whole day in one answer,
 * not only the calendar. Birthdays and holidays, what is still to come on the calendar, reminders, messages waiting to be
 * sent, the to-do list, the alarm, missed calls and the weather; what there is none of is left out. Everything but the
 * weather is read on the phone. The words, and how the day is put together, are plain Java (DayPlanTest).
 */
final class DayPlan {
    private DayPlan() { }

    /** VoiceCommand.Type.BRIEFING with one of these as its target. */
    static final String TODAY = "today", TOMORROW = "tomorrow";
    private static final int MOST = 5;

    // ---------- the words ----------

    private static final String DAY = "(?:\\s+(?:is\\s+)?(?:for\\s+|of\\s+|on\\s+)?(?:(?:today|tomorrow)(?:\\s+(?:morning|afternoon|evening|night))?|tonight|(?:the|this)\\s+(?:day|morning|afternoon|evening)|my\\s+day))?";
    private static final String MY = "(?:(?:all\\s+)?(?:my|the|our|your|a|(?:the\\s+)?(?:today|tomorrow)'?s)\\s+)?(?:(?:full|whole|complete|entire|day|day's|days|daily)\\s+)?";
    private static final Pattern[] ASKED = {
            // what's my plan, tell me the plan for tomorrow, today's plan, what are your plans for today
            Pattern.compile("^(?:(?:so\\s+)?(?:what(?:'s|s| is| are)?|tell(?: me)?|say|read(?: out)?|give(?: me)?|show(?: me)?|explain|let me know|about)\\s+)?(?:me\\s+|about\\s+)?" + MY + "plans?" + DAY + "$"),
            Pattern.compile("^(?:plan|organi[sz]e)\\s+(?:my|the|our)\\s+day" + DAY + "$"),
            // what do I have to do today, what should I do tomorrow, what do I need to know today
            Pattern.compile("^what\\s+(?:all\\s+)?(?:things\\s+)?(?:do i|should i|must i|have i got to|am i supposed to|i have to|i need to|i)\\s+(?:have|need|do|know)(?:\\s+to\\s+(?:do|know|finish|remember))?\\s+(?:for\\s+)?(?:today|tomorrow)$"),
            // tell me everything I need today, all the things for tomorrow, is there anything important today
            Pattern.compile("^(?:(?:tell|give|say|read)(?: me)?\\s+)?(?:about\\s+)?(?:everything|every thing|all(?: the)?(?: things?| stuff)?|whatever|what all)\\s*(?:(?:that\\s+|what\\s+)?i\\s+(?:need|have|should|must|want)(?:\\s+to)?(?:\\s+(?:know|do))?)?(?:\\s+(?:about|for|on|of))?\\s+(?:(?:today|tomorrow)|my\\s+day|the\\s+day)$"),
            Pattern.compile("^(?:is there\\s+|do i have\\s+|have i got\\s+)?(?:anything|something|any thing)\\s+(?:important|pending|planned|to do|i should know|i need to know|i should do)\\s+(?:about\\s+|for\\s+)?(?:today|tomorrow)$"),
            Pattern.compile("^what(?:'s|s| is| are)?\\s+(?:all\\s+)?(?:is\\s+pending|pending|(?:tasks?|works?|jobs?|things?)\\s+(?:do i have|i have|are there|are pending|are left))(?:\\s+(?:for\\s+(?:me\\s+)?)?(?:today|tomorrow))?$"),
            Pattern.compile("^what(?:'s|s| is)\\s+(?:there|pending|planned|important|lined up)\\s+(?:for\\s+(?:me\\s+)?)?(?:today|tomorrow)(?:\\s+for me)?$"),
            // give me a summary of my day, tell me about my day
            Pattern.compile("^(?:(?:give|tell|read)(?: me)?\\s+)?(?:a\\s+|the\\s+|quick\\s+)*(?:summary|overview|rundown)\\s+(?:of|for|about)\\s+(?:(?:my|the)\\s+day|(?:today|tomorrow))(?:\\s+today)?$|^tell me about my day(?: today)?$"),
            // aaj ka plan kya hai, aaj mera kya plan hai, kal ka plan batao, mera plan batao
            Pattern.compile("^(?:mera\\s+|mere\\s+)?(?:aaj|(?:kal))\\s*(?:ka\\s+|ke\\s+|mera\\s+|mere\\s+|kya\\s+|pura\\s+|poora\\s+)*plans?(?:\\s+(?:kya|hai|hain|batao|bata|do|bolo|sunao|mujhe))*$|^(?:aaj\\s+)?mera\\s+(?:pura\\s+|poora\\s+)?plan(?:\\s+(?:kya|hai|batao|bata|do|bolo|sunao))+$|^(?:aaj|(?:kal))\\s+(?:mujhe\\s+)?kya(?:\\s+kya)?\\s+karna\\s+hai$"),
            // what's the plan for me today, what's my plan for the day today, any plans for today, today plan
            Pattern.compile("^(?:what(?:'s|s| is| are)?|tell(?: me)?|give(?: me)?|show(?: me)?|any|(?:do i|have i)(?: have| got)(?: any| a)?|(?:is|are) there(?: any| a)?)\\s+" + MY + "plans?(?:\\s+for\\s+me)?(?:\\s+for\\s+(?:the|my)\\s+day)?(?:\\s+for)?\\s+(?:today|tomorrow|tonight|this evening)(?:\\s+for\\s+me)?$"),
            Pattern.compile("^what\\s+(?:do i have|have i got|have i)\\s+(?:planned|lined up|to do)(?:\\s+for)?\\s+(?:today|tomorrow)$|^what\\s+(?:are\\s+)?(?:all\\s+)?(?:the\\s+|my\\s+)?(?:things|tasks|works?|jobs)\\s+(?:to (?:do|finish|be done)|i have to do)(?:\\s+for)?\\s+(?:today|tomorrow)$"),
            // what does my day look like, what's my day like today, what does tomorrow look like, brief me for the day
            Pattern.compile("^(?!how does my day look$)(?:what|how)\\s+(?:does|will|is)\\s+(?:my\\s+day|(?:my\\s+)?(?:today|tomorrow))\\s+(?:look(?:s|ing)?|be|going)(?:\\s+like)?(?:\\s+(?:today|tomorrow))?$|^(?:what|how)(?:'s|s| is)\\s+my\\s+day(?:\\s+(?:like|looking|looking like))?(?:\\s+(?:today|tomorrow))?$|^brief me(?:\\s+(?:for|on|about)\\s+(?:(?:the|my)\\s+day|today|tomorrow))$"),
            // mixed in any order: mujhe aaj ka plan batao, aaj ke liye kya plan hai, naaku ivala plan cheppu, today naa plan enti
            Pattern.compile("^(?=.*\\bplans?\\b)(?=.*\\b(?:aaj|kal|ivv?ala|iv?vaala|ee ?roju|repu|repati|today|tomorrow)\\b)(?:(?:mujhe|muje|mera|mere|meri|aaj|kal|ka|ke|ki|liye|kya|hai|hain|pura|poora|batao|bata|do|bolo|sunao|din|naa?|naaku|naku|nenu|ivv?ala|iv?vaala|ee|roju|eeroju|repu|repati|mottam|enti|emiti|emi|em|undi|unnayi|unnai|chepp?u|chepp?andi|ki|today|tomorrow|what|is|my|the|plans?)(?:\\s+|$))+$"),
            Pattern.compile("^(?=.*\\b(?:em|emi|emem)\\b)(?=.*\\b(?:ch(?:e|ey)yaa?li|cheyali|cheyaali|panulu|pani)\\b)(?=.*\\b(?:ivv?ala|iv?vaala|ee ?roju|repu|repati|today|tomorrow)\\b)(?:(?:nenu|naaku|naku|ivv?ala|iv?vaala|ee|roju|eeroju|repu|repati|em|emi|emem|cheyali|cheyyali|cheyaali|panulu|pani|unnayi|unnai|undi|today|tomorrow)(?:\\s+|$))+$"),
            // ivala naa plan enti, repu plan cheppu, naa plan enti, ivala em cheyali
            Pattern.compile("^(?:naa?\\s+)?(?:ivv?ala|iv?vaala|ee\\s?roju|(?:repu|repati))\\s*(?:naa?\\s+|na\\s+|mottam\\s+)*plans?(?:\\s+(?:enti|emiti|emi|em|undi|cheppu|cheppandi|unnayi|naaku))*$|^naa?\\s+plan(?:\\s+(?:enti|emiti|cheppu|cheppandi))+$|^(?:nenu\\s+)?(?:ivv?ala|ee\\s?roju|(?:repu))\\s+(?:nenu\\s+)?(?:em|emi|emem)\\s+(?:cheyali|cheyyali|cheyaali|panulu unnayi)$"),
    };

    /** BRIEFING "today" or "tomorrow" when the plan of the day is asked for, else null. t: small plain letters. */
    static VoiceCommand command(String t) {
        if (t.length() > 70 || !NEEDED.matcher(t).find()) return null;
        String asked = HELLO.matcher(t).replaceFirst("");
        for (Pattern p : ASKED) {
            if (p.matcher(asked).matches()) return new VoiceCommand(VoiceCommand.Type.BRIEFING, TOMORROW_SAID.matcher(t).find() ? TOMORROW : TODAY);
        }
        return null;
    }

    private static final Pattern HELLO = Pattern.compile("^(?:(?:good (?:morning|afternoon|evening)|hello|hi|hey|so|okay|ok|and)\\s+)+(?=\\S)");
    private static final Pattern NEEDED = Pattern.compile("\\b(?:plans?|today|tomorrow|pending|tasks?|works?|jobs?|things?|my day|the day|karna hai|ch(?:e|ey)yaa?li|cheyali|panulu)\\b"), TOMORROW_SAID = Pattern.compile("\\b(?:tomorrow|kal|repu|repati)\\b");

    // ---------- the day ----------

    /** What the phone knows about one day. Lists are in order of time; null = may not be read. */
    static final class Day {
        boolean tomorrow;
        String special = ""; // "Today is Diwali. Tomorrow is Priya's birthday."
        List<String> events = new ArrayList<>(), reminders = new ArrayList<>(), messages = new ArrayList<>(), todo = new ArrayList<>(), missed = new ArrayList<>(), unread = new ArrayList<>();
        /** Events of today that are over. */
        int over;
        String alarm = ""; // "6:30 AM tomorrow"
    }

    /** "You have Standup at 10:00 AM and Dentist at 4:00 PM. Reminder: gym at 6:00 PM. On your to-do list: milk and rent. …" Plain Java. */
    static String words(Day d) {
        String on = d.tomorrow ? "tomorrow" : "today";
        StringBuilder b = new StringBuilder(d.special);
        if (b.length() > 0) b.append(' ');
        boolean busy = d.events != null && !d.events.isEmpty() || !d.reminders.isEmpty() || !d.messages.isEmpty() || !d.todo.isEmpty();
        if (d.events != null && !d.events.isEmpty()) b.append(d.tomorrow ? "Tomorrow you have " : d.over > 0 ? "You still have " : "You have ").append(list(d.events)).append(". ");
        else if (d.events != null && d.over > 0) b.append("Everything on your calendar for today is over. ");
        else if (d.events != null && busy) b.append("Nothing on your calendar ").append(on).append(". ");
        else if (d.events != null) b.append("Nothing is planned ").append(on).append(": no events, reminders or tasks. ");
        if (!d.reminders.isEmpty()) b.append(d.reminders.size() == 1 ? "Reminder: " : "Reminders: ").append(list(d.reminders)).append(". ");
        for (int i = 0; i < Math.min(3, d.messages.size()); i++) b.append("Your message to ").append(d.messages.get(i)).append(". ");
        if (!d.todo.isEmpty()) b.append("On your to-do list: ").append(list(d.todo)).append(". ");
        if (!d.alarm.isEmpty()) b.append("Your next alarm is at ").append(d.alarm).append(". ");
        if (!d.missed.isEmpty()) b.append("You missed ").append(d.missed.size() == 1 ? "a call" : "calls").append(" from ").append(list(d.missed)).append(". ");
        if (!d.unread.isEmpty()) b.append(d.unread.size() == 1 ? "There is a new message from " : "There are new messages from ").append(list(d.unread)).append(". ");
        if (d.events == null) b.append("I can't see your calendar until you allow it in Jarvis setup. ");
        return b.toString().trim();
    }

    /** "a", "a and b", "a, b, c and 4 more". */
    static String list(List<String> all) {
        int n = all.size() <= MOST ? all.size() : MOST - 1;
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n; i++) b.append(i == 0 ? "" : i == all.size() - 1 ? " and " : ", ").append(all.get(i));
        return all.size() > n ? b + " and " + (all.size() - n) + " more" : b.toString();
    }

    /** The events as they are said, without the ones of today that are over. Plain Java. */
    static void events(Day d, List<NextEvent.Ev> all, long now, ZoneId zone) {
        for (NextEvent.Ev e : all) {
            long end = e.allDay ? Long.MAX_VALUE : e.end > e.begin ? e.end : e.begin + 1800_000L;
            if (end <= now) d.over++; else d.events.add(CalendarDays.event(e, zone) + (!e.allDay && e.begin <= now ? ", on now" : ""));
        }
    }

    /** Messages that go out on that day: "Priya goes out at 6:00 PM". Plain Java. */
    static List<String> messages(List<JSONObject> pending, LocalDate day, long now, ZoneId zone) {
        List<String> out = new ArrayList<>();
        for (JSONObject o : pending) {
            java.time.ZonedDateTime at = Instant.ofEpochMilli(o.optLong("at")).atZone(zone);
            String to = o.optString("to").trim();
            if (!to.isEmpty() && at.toLocalDate().equals(day) && o.optLong("at") > now) out.add(to + " goes out at " + CLOCK.format(at));
        }
        return out;
    }

    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);

    private static Day read(Context c, boolean tomorrow) {
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now(zone), day = tomorrow ? today.plusDays(1) : today;
        long now = System.currentTimeMillis();
        Day d = new Day();
        d.tomorrow = tomorrow;
        String holiday = Festivals.isHoliday(tomorrow, now);
        d.special = ((holiday.startsWith("Yes Boss. ") ? holiday.substring(10) + " " : "") + Birthdays.briefing(Memory.all(c), day).replace("Tomorrow is", tomorrow ? "The day after is" : "Tomorrow is").replace("Today is", tomorrow ? "Tomorrow is" : "Today is")).trim();
        if (Extras.has(c, Manifest.permission.READ_CALENDAR))
            events(d, CalendarDays.on(NextEvent.read(c, day.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(), day.plusDays(2).atStartOfDay(zone).toInstant().toEpochMilli()), day, 1, zone), now, zone);
        else d.events = null;
        d.reminders = CalendarDays.reminders(AutomationStore.reminders(c), day, 1, TimeZone.getDefault(), now);
        d.reminders.removeIf(r -> r.startsWith("Daily briefing at "));
        d.messages = messages(ScheduledSender.pending(c), day, now, zone);
        List<String> todo = Lists.load(c).get("to-do");
        if (todo != null) d.todo.addAll(todo);
        LocalDateTime alarm = Extras.nextAlarmAt(c);
        if (alarm != null && !alarm.toLocalDate().isAfter(tomorrow ? day : today.plusDays(1)) && !(tomorrow && alarm.toLocalDate().isBefore(day))) d.alarm = Extras.nextAlarmDay(c);
        List<String[]> calls = tomorrow ? null : Extras.newMissedCalls(c);
        if (calls != null) for (String[] x : calls) if (!d.missed.contains(x[0])) d.missed.add(x[0]);
        List<String[]> unseen = new ArrayList<>();
        if (!tomorrow && JarvisNotifications.connected() && JarvisNotifications.unseen(c, unseen) >= 0) d.unread = MorningBrief.writers(unseen);
        return d;
    }

    /** The day in words, without the weather. Reads the phone. */
    static String say(Context c, boolean tomorrow) { return words(read(c, tomorrow)); }

    /** Says the plan at once; the weather is fetched while Jarvis speaks and follows when it has come. Main thread. */
    static void run(WakeWordService s, String heard, boolean tomorrow) {
        s.remember(heard, "the plan for " + (tomorrow ? "tomorrow" : "today"));
        if (!tomorrow) MorningBrief.told(s);
        final String day = "Okay Boss. " + say(s, tomorrow);
        if (!GeminiClient.online(s)) { s.say(day, s::endInteraction); return; }
        final String city = WakeWordService.prefs(s).getString(WakeWordService.KEY_CITY, "Hyderabad");
        final Future<String> sky = Speed.AI.submit(() -> Weather.dayOrNull(city, tomorrow));
        final int turn = s.turn;
        s.say(day, () -> weather(s, sky, turn, WEATHER_MS / STEP_MS));
    }

    /** The plan is said: now the weather, when it is there or comes soon. */
    private static void weather(WakeWordService s, Future<String> sky, int turn, long tries) {
        if (turn != s.turn || s.mode != WakeWordService.Mode.RESPONDING) return; // interrupted by a new command
        if (!sky.isDone() && tries > 0) { s.main.postDelayed(() -> weather(s, sky, turn, tries - 1), STEP_MS); return; }
        String w = sky.isDone() ? Speed.result(sky, 1) : null;
        if (w == null) s.endInteraction(); else s.say(w, s::endInteraction);
    }

    /** After the plan Jarvis waits no longer than this for the weather. */
    private static final long WEATHER_MS = 2_000, STEP_MS = 50;
}
