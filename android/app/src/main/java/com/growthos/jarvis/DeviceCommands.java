package com.growthos.jarvis;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Phone and device commands for {@link VoiceCommand#parse}: quiet hours, toggles, brightness, volume, alarms,
 * timers, torch, calls, notifications, screen and system actions. Pure Java, covered by the unit tests.
 */
final class DeviceCommands {
    private static final Pattern LAST_NOTE = Pattern.compile("^(?:please\\s+)?(?:read|tell me|show me|show|what(?:'s| is| was))\\s+(?:me\\s+)?(?:my\\s+|the\\s+)?(?:last|latest|newest|most recent|recent)\\s+note$"
            + "|^(?:my\\s+)?(?:last|latest)\\s+note$|^what\\s+was\\s+(?:my|the)\\s+last\\s+(?:thing\\s+i\\s+noted|note)$|^(?:aakhri|last)\\s+note\\s+(?:padho|sunao|batao|chaduvu)$");
    private static final Pattern ALL_NOTES = Pattern.compile("^what\\s+(?:did|have)\\s+i\\s+(?:note|noted|write|written|jot|jotted)\\s+down$|^what(?:'s| is)\\s+in\\s+my\\s+notes$"
            + "|^(?:read|show|tell)\\s+(?:me\\s+)?all\\s+(?:of\\s+)?(?:my\\s+|the\\s+)?notes$|^(?:mere|meri|na)\\s+notes?\\s+(?:padho|sunao|batao|chaduvu|cheppu)$");

    /** "phone kab tak chalega", "phone garam hai", "phone is hanging", "phone on avvatledu": something about the phone, never a call. */
    private static final java.util.regex.Pattern NOT_A_CALLEE = java.util.regex.Pattern.compile(
            "^(?:ki|ka|ke|kab|kya|kyu|kyun|kaise|kitna|kitni|kitne|mein|garam|slow|hang|band|ni|ela|enduku|entha|bahut|bohot|itna|chal|chalu|safai|kharab|kaam|switch|swich|off|restart|reboot"
            + "|is|isn't|isnt|was|not|doesn't|doesnt|won't|wont|stopped|keeps|nahi|nahin)(?:\\s|$)"
            + "|(?:^|\\s)\\S*ledh?u(?:\\s+(?:enduku|endukani|emaindi))?$|\\snahin?\\s+(?:ho|lag|aa|baj|chal|kar|mil|rah)\\w*(?:\\s|$)");
    /** "phone ko update karo", "phone charging lo undha", "phone speaker pe daalo": a sentence about the phone, not "phone Ravi". */
    private static final java.util.regex.Pattern PHONE_NOT_NAME = java.util.regex.Pattern.compile(
            "(?:^|\\s)(?:karo|kar do|kardo|kar|cheyi|chey|cheyyi|cheyandi|undha|unda|undi|daalo|dalo|rakho|hai|ho|raha|rahi|pe|par|ko|lo|update|charging|charge|speaker|silent|lock|vibrate)(?:\\s|$)");

    /** "video call", "make a video call", "whatsapp call": nobody is named yet. */
    private static final Pattern WA_CALL_NOBODY = Pattern.compile("^(?:(?:make|start|place|do)\\s+)?(?:an?\\s+)?(?:" + VoiceCommand.WA + "\\s+(?:(video)\\s+|voice\\s+|audio\\s+)?|(?:(video)|voice|audio)\\s+)call$");

    private DeviceCommands() { }

    /** A question about batteries, not about this phone's level: "who invented the battery", "how to save battery", "car battery price". */
    private static final Pattern ABOUT_BATTERIES = Pattern.compile("^(?:who|why|when (?:was|were)|how (?:to|does|do|are|can|should)|which|explain|define|tell me about|what (?:is|are) (?:an? |the (?:use|meaning|difference|best|price|cost|full form|life|lifespan)\\b|(?:\\w+ )?batter(?:y|ies)$))\\b.*|^(?!.*\\b(?:my|phone|left|level|percentage)\\b).*\\b(?:car|bike|inverter|laptop|lithium|solar|ups|scooter|electric|truck|cell|tv remote)\\b.*\\bbatter(?:y|ies)\\b.*|\\bbattery (?:price|cost|shop|acid|backup power)\\b");

    /** "set an alarm in 1 hour", "wake me up in 30 minutes", "alarm for 20 minutes from now". */
    static final Pattern ALARM_IN = Pattern.compile("^(?:set\\s+(?:an?\\s+|the\\s+|my\\s+)?alarm|wake me(?:\\s+up)?|alarm)\\s+(?:for\\s+)?(?:in\\s+|after\\s+)?(?:about\\s+)?(\\d{1,4}|a|an|one)\\s*(minutes?|mins?|hours?|hrs?)(?:\\s+from(?:\\s+now)?)?$"); // "now" is already cut from the end
    /** "weather tomorrow", "what's the weather like tomorrow in delhi", "tomorrow's forecast", "will it rain tomorrow". */
    static final Pattern WEATHER_TOMORROW = Pattern.compile("^(?:what(?:'s|s| is| will be)?\\s+|how(?:'s|s| is| will be)?\\s+)?(?:the\\s+)?(?:weather|forecast)(?:\\s+(?:like|forecast|report))*\\s+(?:for\\s+)?tomorrow(?:\\s+(?:in|at|for)\\s+(.+))?$"
            + "|^(?:what(?:'s|s| is)\\s+|how(?:'s|s| is)\\s+)?(?:the\\s+)?(?:weather|forecast)\\s+(?:in|at|for)\\s+(.+?)\\s+(?:for\\s+)?tomorrow$"
            + "|^(?:what(?:'s|s| is)\\s+|how(?:'s|s| is)\\s+)?tomorrow(?:'s|s)?\\s+(?:weather|forecast)(?:\\s+(?:like|report))?(?:\\s+(?:in|at|for)\\s+(.+))?$"
            + "|^(?:what|how)\\s+will\\s+(?:the\\s+)?weather\\s+be(?:\\s+like)?\\s+tomorrow(?:\\s+(?:in|at)\\s+(.+))?$"
            + "|^(?:will it|is it going to|is it gonna|will there be)\\s+(?:rain|be rainy|be raining|be hot|be cold|be sunny)\\s+tomorrow(?:\\s+in\\s+(.+))?$");

    /** WEATHER with message "tomorrow" (target = city or ""), or null. */
    static VoiceCommand weatherTomorrow(String t) {
        Matcher m = WEATHER_TOMORROW.matcher(t);
        if (!m.matches()) {
            // "is it going to rain in pune tomorrow", "delhi weather tomorrow": other wordings of tomorrow's forecast.
            VoiceCommand ask = WeatherAsk.parse(t);
            return ask != null && "tomorrow".equals(ask.message) ? ask : null;
        }
        String city = null;
        for (int g = 1; g <= m.groupCount() && city == null; g++) city = m.group(g);
        return new VoiceCommand(VoiceCommand.Type.WEATHER, city == null ? "" : city.trim(), "tomorrow");
    }

    /** A command whose third part (a flag such as "12h") rides in {@link VoiceCommand#when}. */
    private static VoiceCommand flagged(VoiceCommand.Type type, String[] p) {
        VoiceCommand v = new VoiceCommand(type, p[0], p[1]);
        v.when = p[2];
        return v;
    }

    /** "read it again", "read that again", "tell me again", "say it once more": what Jarvis said last. */
    static final Pattern REPEAT_MORE = Pattern.compile("^(?:read|say|tell me)\\s+(?:it|that|this)\\s+(?:again|once more|one more time)$"
            + "|^(?:tell me|say)\\s+again$|^repeat(?:\\s+(?:that|it))?\\s+(?:once more|one more time)$|^repeat what you (?:just )?said$");
    /** "read my last message", "read my last WhatsApp message", "what was the latest notification": the newest one only. */
    static final Pattern LAST_MESSAGE = Pattern.compile("^(?:read|tell me|show me|what(?:'s|s| is| was))\\s+(?:out\\s+)?(?:me\\s+)?(?:my|the)\\s+(?:last|latest|most recent|newest)\\s+"
            + "(?:(" + VoiceCommand.WA + "|instagram|telegram|gmail|sms)\\s+)?(?:message|msg|text|notification)(?:\\s+(?:on|in|from)\\s+(" + VoiceCommand.WA + "|instagram|telegram|gmail|sms))?$");
    /** "where am i", "where am i right now", "show my location", "what's my location": the map at the phone's location. */
    static final Pattern WHERE_AM_I = Pattern.compile("^where am i(?:\\s+(?:now|right now|at the moment|currently))?$|^(?:show|open)\\s+(?:me\\s+)?(?:my|the)\\s+(?:current\\s+)?location(?:\\s+on (?:the )?map)?$"
            + "|^what(?:'s|s| is)\\s+my\\s+(?:current\\s+)?location$");

    /**
     * Questions answered on the phone without the AI: the next calendar event, the newest message, where am I.
     * Checked before the "what's my …" memory questions, which would otherwise catch them.
     */
    static VoiceCommand offline(String t) {
        VoiceCommand next = NextEvent.parse(t);
        if (next != null) return next;
        VoiceCommand chat = OpenChat.parse(t);
        if (chat != null) return chat;
        Matcher m = LAST_MESSAGE.matcher(t);
        if (m.matches()) {
            String app = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : "";
            if (app.matches(VoiceCommand.WA)) app = "whatsapp";
            return new VoiceCommand(VoiceCommand.Type.READ_NOTIFICATIONS, app, "last");
        }
        if (WHERE_AM_I.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.MAP_SEARCH, "here");
        return null;
    }

    static VoiceCommand device(String t) {
        Matcher m;
        // "silent for 2 hours", "don't disturb me until 6 pm": before plain DND / ringer, which have no end time.
        String[] quiet = Quiet.parse(t);
        if (quiet != null) return new VoiceCommand(VoiceCommand.Type.QUIET_FOR, quiet[0], quiet[1]);
        // Everyday wordings the rules below miss or misread ("call back the last caller", "phone ko silent karo").
        VoiceCommand everyday = SpokenEveryday.parse(t);
        if (everyday != null) return everyday;
        VoiceCommand rep = VoiceCommand.reply(t);
        if (rep != null) return rep;
        // Alarms, notifications, screens, each volume, "where is my phone", text boxes.
        String[] sys = SystemControl.parse(t);
        if (sys != null) return new VoiceCommand(VoiceCommand.Type.valueOf(sys[0]), sys[1]);
        // The screen like a person: type in a named box, press enter, scroll to the top, zoom, copy what's shown, look at it.
        String[] scr = ScreenControl.parse(t);
        if (scr != null) return new VoiceCommand(VoiceCommand.Type.valueOf(scr[0]), scr[1], scr[2]);
        VoiceCommand vol = SpokenDevice.parse(t);
        if (vol != null) return vol;
        // Phone settings Jarvis changes itself, and switches it flips with Jarvis control.
        String[] dc = DeviceControl.parse(t);
        if (dc != null) return new VoiceCommand(VoiceCommand.Type.valueOf(dc[0]), dc[1]);
        String[] sw = Toggles.parse(t);
        if (sw != null) return new VoiceCommand(VoiceCommand.Type.TOGGLE, sw[0], sw[1]);
        String luck = Quick.chance(t);
        if (luck != null) return new VoiceCommand(VoiceCommand.Type.CHANCE, luck);
        String word = Quick.spellWord(t);
        if (word != null) return new VoiceCommand(VoiceCommand.Type.SPELL, word);
        m = VoiceCommand.NOTE_FIND_P.matcher(t);
        if (m.matches()) return new VoiceCommand(VoiceCommand.Type.NOTE_FIND, (m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3)).trim());
        // "tell me when the battery is full": before the battery-level question, which matches any "battery" sentence.
        String alert = BatteryAlert.parse(t);
        if (alert != null) return new VoiceCommand(VoiceCommand.Type.BATTERY_ALERT, alert);
        if (VoiceCommand.LEARNED.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.LEARNED, "");
        if (VoiceCommand.RESET_LEARNING.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.RESET_LEARNING, "");
        if (VoiceCommand.WRONG.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.CORRECT, "");
        m = VoiceCommand.CORRECT.matcher(t);
        if (m.matches()) return new VoiceCommand(VoiceCommand.Type.CORRECT, m.group(1).trim());
        m = VoiceCommand.TEACH.matcher(t);
        if (m.matches()) {
            String said = (m.group(1) != null ? m.group(1) : m.group(3)).trim(), app = (m.group(2) != null ? m.group(2) : m.group(4)).trim();
            if (said.split(" ").length <= 4) return new VoiceCommand(VoiceCommand.Type.TEACH, said, app.replaceFirst("^(?:the\\s+)", "").replaceFirst("\\s+(?:app|application)$", ""));
        }
        if (VoiceCommand.HELP.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.HELP, "");
        if (VoiceCommand.READINESS_P.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.READINESS, "");
        if (VoiceCommand.WHY_STOPPED_P.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.WHY_STOPPED, "");
        if (VoiceCommand.AGAIN_P.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.AGAIN, "");
        if (VoiceCommand.UNDO_P.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.UNDO, "");
        m = VoiceCommand.IT_SWITCH_P.matcher(t);
        if (m.matches()) return new VoiceCommand(VoiceCommand.Type.IT_SWITCH, m.group(1) != null ? m.group(1) : m.group(2));
        VoiceCommand spend = VoiceCommand.expense(t);
        if (spend != null) return spend;
        VoiceCommand lst = VoiceCommand.list(t);
        if (lst != null) return lst;
        String[] conv = Convert.parse(t);
        if (conv != null) return new VoiceCommand(VoiceCommand.Type.CONVERT, String.join("|", conv));
        VoiceCommand when = VoiceCommand.dates(t);
        if (when != null) return when;
        if (VoiceCommand.ROUTINE_LIST_P.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.ROUTINE_LIST, "");
        m = VoiceCommand.ROUTINE_DELETE_P.matcher(t);
        if (m.matches()) return new VoiceCommand(VoiceCommand.Type.ROUTINE_DELETE, (m.group(1) != null ? m.group(1) : m.group(2)).trim());
        if (VoiceCommand.REPEAT.matcher(t).matches() || REPEAT_MORE.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.REPEAT, "");
        VoiceCommand offline = offline(t);
        if (offline != null) return offline;
        if (VoiceCommand.SCREENSHOT.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.SCREENSHOT, "");
        if (VoiceCommand.LOCK.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.LOCK, "");
        if (VoiceCommand.UNLOCK.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.UNLOCK, "");
        m = VoiceCommand.VOICE.matcher(t);
        if (m.matches()) return new VoiceCommand(VoiceCommand.Type.CHANGE_VOICE, m.group(1) != null ? "default" : "next");
        if (VoiceCommand.BRIEFING.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.BRIEFING, "");
        if (VoiceCommand.NEXT_ALARM.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.NEXT_ALARM, "");
        m = VoiceCommand.CALENDAR.matcher(t);
        if (m.matches()) { String d = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3); return new VoiceCommand(VoiceCommand.Type.CALENDAR, "tomorrow".equals(d) ? "tomorrow" : "today"); }
        m = VoiceCommand.DND.matcher(t);
        if (m.matches()) { String a = m.group(2) != null ? m.group(2) : m.group(1) != null ? m.group(1) : "on"; return new VoiceCommand(VoiceCommand.Type.DND, a.matches("off|disable|stop") ? "off" : "on"); }
        m = VoiceCommand.RINGER.matcher(t);
        if (m.matches()) { String r = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3); return new VoiceCommand(VoiceCommand.Type.RINGER, r.equals("silent") ? "silent" : r.startsWith("vibrat") ? "vibrate" : "normal"); }
        if (VoiceCommand.MISSED.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.MISSED_CALLS, "");
        if (VoiceCommand.CALL_BACK.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.CALL_BACK, "");
        if (VoiceCommand.READ_MEMORY.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.READ_MEMORY, "");
        m = VoiceCommand.REMEMBER.matcher(t);
        if (m.matches()) return new VoiceCommand(VoiceCommand.Type.REMEMBER, "", (m.group(1) != null ? m.group(1) : m.group(2)).trim());
        m = VoiceCommand.FORGET.matcher(t);
        if (m.matches()) { String w = m.group(1).trim(); return new VoiceCommand(VoiceCommand.Type.FORGET, w.matches("(?:everything|all|all of it|it all)") ? "everything" : w); }
        m = VoiceCommand.CALC.matcher(t);
        if (m.matches() && Calc.eval(m.group(1)) != null) return new VoiceCommand(VoiceCommand.Type.CALCULATE, "", m.group(1).trim());
        if (Calc.eval(t) != null) return new VoiceCommand(VoiceCommand.Type.CALCULATE, "", t);
        m = VoiceCommand.SET_CITY.matcher(t);
        if (m.matches()) return new VoiceCommand(VoiceCommand.Type.SET_NAME, m.group(1).trim(), "city");
        m = VoiceCommand.SET_NAME.matcher(t);
        if (m.matches()) return new VoiceCommand(VoiceCommand.Type.SET_NAME, m.group(1).trim());
        m = VoiceCommand.SPEED.matcher(t);
        if (m.matches()) return new VoiceCommand(VoiceCommand.Type.SPEECH_SPEED, m.group(1).startsWith("fast") ? "faster" : m.group(1).startsWith("slow") ? "slower" : "normal");
        m = WA_CALL_NOBODY.matcher(t);
        if (m.matches()) return new VoiceCommand(VoiceCommand.Type.WHATSAPP_CALL, "someone", m.group(1) != null || m.group(2) != null ? "video" : "voice"); // Jarvis asks who
        m = VoiceCommand.WA_CALL.matcher(t);
        if (m.matches()) {
            if (m.group(2) != null) return new VoiceCommand(VoiceCommand.Type.WHATSAPP_CALL, m.group(2).trim(), m.group(1) != null && m.group(1).startsWith("video") ? "video" : "voice");
            if (m.group(4) != null) return new VoiceCommand(VoiceCommand.Type.WHATSAPP_CALL, m.group(4).trim(), m.group(3).equals("video") ? "video" : "voice");
            return new VoiceCommand(VoiceCommand.Type.WHATSAPP_CALL, m.group(5).trim(), m.group(6) != null ? "video" : "voice");
        }
        // Another day or on repeat ("tomorrow at 9", "every day at 8", "on Friday"): before the today-only patterns,
        // which would otherwise drop the "every day" and set a one-time alarm.
        String[] plan = Reminders.parse(t);
        if (plan != null) return new VoiceCommand(VoiceCommand.Type.REMINDER_PLAN, plan[0], plan[1]);
        if (VoiceCommand.REMINDER_LIST_P.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.REMINDER_LIST, "");
        // "delete all reminders", "cancel the reminder at 5 pm": before the delete-by-words pattern ("for 5 pm" is no words).
        String[] gone = Reminders.deleteWhich(t);
        if (gone != null) return flagged(VoiceCommand.Type.REMINDER_DELETE, gone);
        // "stop the reminder", "dismiss the reminder", "snooze the reminder": the one that just rang (or a named guess).
        String[] rang = Reminders.thisOne(t);
        if (rang != null) return flagged(VoiceCommand.Type.REMINDER_DELETE, rang);
        m = VoiceCommand.REMINDER_DELETE_P.matcher(t);
        if (m.matches()) return new VoiceCommand(VoiceCommand.Type.REMINDER_DELETE, (m.group(1) != null ? m.group(1) : m.group(2)).trim());
        // Later today: "remind me at 5 pm to call mom", "after 10 minutes", "tonight at 9", "at 3" (the next 3 o'clock), "tonight".
        String[] soon = Reminders.today(t);
        if (soon != null) return flagged(VoiceCommand.Type.REMINDER, soon);
        m = VoiceCommand.REMIND_AT.matcher(t);
        if (m.matches()) { String c = VoiceCommand.clock(m.group(2), m.group(3), m.group(4)); if (c != null) return new VoiceCommand(VoiceCommand.Type.REMINDER, c, m.group(1).trim()); }
        m = VoiceCommand.REMIND_AT2.matcher(t);
        if (m.matches()) { String c = VoiceCommand.clock(m.group(1), m.group(2), m.group(3)); if (c != null) return new VoiceCommand(VoiceCommand.Type.REMINDER, c, m.group(4).trim()); }
        m = VoiceCommand.REMIND_IN.matcher(t);
        if (m.matches()) {
            if (m.group(1) != null) return new VoiceCommand(VoiceCommand.Type.REMINDER, "+" + VoiceCommand.seconds(m.group(2), m.group(3)), m.group(1).trim());
            String task = m.group(6).trim(); // "remind me in 10 minutes to": a dangling word is no task (a plain "reminder")
            return new VoiceCommand(VoiceCommand.Type.REMINDER, "+" + VoiceCommand.seconds(m.group(4), m.group(5)), task.matches("(?:to|about|that)") ? Reminders.NO_TASK : task);
        }
        if (VoiceCommand.READ_NOTES.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.READ_NOTES, "");
        if (t.contains("note")) { // "read my last note", "what did i note down", "what's in my notes"
            if (LAST_NOTE.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.READ_NOTES, "last");
            if (ALL_NOTES.matcher(t).matches() || NoteWords.counting(t)) return new VoiceCommand(VoiceCommand.Type.READ_NOTES, "");
            String gone1 = NoteWords.deleting(t); // before the note itself: "note delete cheyyi" is no note
            if (gone1 != null) return new VoiceCommand(VoiceCommand.Type.CLEAR_NOTES, gone1);
        }
        if (VoiceCommand.CLEAR_NOTES.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.CLEAR_NOTES, "");
        m = VoiceCommand.NOTE.matcher(t);
        if (m.matches()) {
            String words = (m.group(1) != null ? m.group(1) : m.group(2)).trim();
            if (AskMissing.bare(t) == AskMissing.Kind.NOTE) return new VoiceCommand(VoiceCommand.Type.UNKNOWN, t); // "note banao": asks what to write
            return new VoiceCommand(VoiceCommand.Type.NOTE, "", words);
        }
        m = VoiceCommand.NAVIGATE.matcher(t);
        if (m.matches()) return new VoiceCommand(VoiceCommand.Type.NAVIGATE, (m.group(1) != null ? m.group(1) : m.group(2)).trim());
        VoiceCommand tomorrow = weatherTomorrow(t);
        if (tomorrow != null) return tomorrow;
        // "delhi weather", "weather mumbai", "how's the weather today", "is it raining in pune": everyday wordings,
        // first so "will it rain in chennai today" asks about chennai, not "chennai today".
        VoiceCommand ask = WeatherAsk.parse(t);
        if (ask != null) return ask;
        m = VoiceCommand.WEATHER.matcher(t);
        if (m.matches()) { String city = m.group(1) != null ? m.group(1) : m.group(2); return new VoiceCommand(VoiceCommand.Type.WEATHER, city == null ? "" : city.trim()); }
        if (VoiceCommand.FEELS.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.WEATHER, "");
        m = VoiceCommand.PHOTO.matcher(t);
        if (m.matches()) return new VoiceCommand(VoiceCommand.Type.PHOTO, m.group(1).equals("selfie") ? "selfie" : "photo");
        m = VoiceCommand.MESSAGES_FROM_P.matcher(t);
        if (m.matches()) {
            String who = null;
            for (int g = 1; g <= m.groupCount(); g++) if (m.group(g) != null) { who = m.group(g).trim(); break; }
            if (who != null && !VoiceCommand.APP_SOURCE.matcher(who).matches() && who.split(" ").length <= 3 && !VoiceCommand.PRONOUN.matcher(who).matches())
                return new VoiceCommand(VoiceCommand.Type.MESSAGES_FROM, who.replaceFirst("^(?:the|my)\\s+", "").replaceFirst("\\s+(?:today|now)$", ""));
        }
        m = VoiceCommand.READ_NOTIFS.matcher(t);
        if (m.matches()) return new VoiceCommand(VoiceCommand.Type.READ_NOTIFICATIONS, m.group(1) != null ? m.group(1).replace("whats app", "whatsapp") : m.group(2) != null ? m.group(2) : "");
        if (VoiceCommand.ANSWER.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.CALL_CONTROL, "answer");
        if (VoiceCommand.REJECT.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.CALL_CONTROL, "reject");
        if (VoiceCommand.END_CALL.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.CALL_CONTROL, "end");
        m = VoiceCommand.SPEAKER.matcher(t);
        if (m.matches()) {
            String st = m.group(1) != null ? m.group(1) : m.group(2);
            boolean on = st != null ? st.equals("on") : !t.matches(".*\\boff\\b.*");
            return new VoiceCommand(VoiceCommand.Type.CALL_CONTROL, on ? "speaker_on" : "speaker_off");
        }
        m = VoiceCommand.CALL_MUTE.matcher(t);
        if (m.matches()) {
            // "mute my mic" / "mic off" mute; "unmute" / "mic on" unmute
            boolean mute = m.group(1) != null ? m.group(1).equals("mute") : m.group(2) != null ? m.group(2).equals("off") : m.group(3).equals("off");
            return new VoiceCommand(VoiceCommand.Type.CALL_CONTROL, mute ? "mute" : "unmute");
        }
        if (VoiceCommand.TIME.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.TIME, "");
        if (VoiceCommand.DATE.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.DATE, "");
        m = VoiceCommand.VOLUME.matcher(t);
        if (m.matches()) {
            String v = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3);
            String a = v.matches("up|louder|higher|increase|raise|on") ? "up" : v.matches("down|lower|decrease|reduce|quieter") ? "down"
                    : v.matches("max|full|maximum") ? "max" : v.equals("unmute") ? "unmute" : "mute";
            return new VoiceCommand(VoiceCommand.Type.VOLUME, a);
        }
        m = VoiceCommand.TORCH.matcher(t);
        if (m.matches()) return new VoiceCommand(VoiceCommand.Type.TORCH, m.group(1) != null ? m.group(1) : m.group(2));
        m = ALARM_IN.matcher(t);
        if (m.matches()) { // "wake me up in 30 minutes": a timer that rings then
            int n = m.group(1).matches("\\d+") ? Integer.parseInt(m.group(1)) : 1, secs = VoiceCommand.seconds(String.valueOf(n), m.group(2));
            if (secs >= 60 && secs <= 86400) return new VoiceCommand(VoiceCommand.Type.TIMER, String.valueOf(secs));
        }
        m = VoiceCommand.ALARM.matcher(t);
        if (m.matches()) {
            int h = Integer.parseInt(m.group(1)), min = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
            String ap = m.group(3) == null ? "" : m.group(3);
            if (ap.startsWith("p") || ap.contains("evening") || ap.contains("night")) { if (h < 12) h += 12; }
            else if (ap.startsWith("a") || ap.contains("morning")) { if (h == 12) h = 0; }
            if (h > 23 || min > 59) return null;
            return new VoiceCommand(VoiceCommand.Type.ALARM, String.format(Locale.ROOT, "%02d:%02d", h, min));
        }
        m = VoiceCommand.TIMER.matcher(t);
        if (m.matches()) {
            int n = Integer.parseInt(m.group(1) != null ? m.group(1) : m.group(3));
            String u = m.group(2) != null ? m.group(2) : m.group(4);
            long secs = u.startsWith("h") ? n * 3600L : u.startsWith("m") ? n * 60L : n;
            return secs > 0 && secs <= 359_999 ? new VoiceCommand(VoiceCommand.Type.TIMER, String.valueOf(secs)) : null; // a clock timer holds up to 99:59:59
        }
        m = VoiceCommand.SETTINGS.matcher(t);
        if (m.matches()) return new VoiceCommand(VoiceCommand.Type.SETTINGS, (m.group(1) != null ? m.group(1) : m.group(2)).replace("wi-fi", "wifi").replace("wi fi", "wifi"));
        if (VoiceCommand.BATTERY.matcher(t).matches() && !ABOUT_BATTERIES.matcher(t).find()) return new VoiceCommand(VoiceCommand.Type.BATTERY, "");
        m = VoiceCommand.ASK_APP.matcher(t);
        if (m.matches()) return new VoiceCommand(VoiceCommand.Type.ASK_APP, m.group(1).equals("cloud") ? "claude" : m.group(1), m.group(2).trim());
        if (VoiceCommand.HOME.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.HOME, "");
        if (VoiceCommand.RECENTS.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.RECENTS, "");
        if (VoiceCommand.NOTIFS.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.NOTIFICATIONS, "");
        if (VoiceCommand.READ.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.READ_SCREEN, "");
        m = VoiceCommand.TYPE.matcher(t);
        if (m.matches()) return new VoiceCommand(VoiceCommand.Type.TYPE, "", m.group(1).trim());
        m = VoiceCommand.TAP.matcher(t);
        if (m.matches()) return new VoiceCommand(VoiceCommand.Type.TAP, m.group(1).trim());
        m = VoiceCommand.CALL.matcher(t);
        if (m.matches() && !m.group(1).matches("(?:me|back|later)") && !NOT_A_CALLEE.matcher(m.group(1)).find()
                && !(t.startsWith("phone ") && PHONE_NOT_NAME.matcher(m.group(1)).find())) {
            String who = m.group(1).trim();
            // "call ravi in whatsapp" said some other way: a WhatsApp call only, never also a phone call.
            java.util.regex.Matcher wa = VoiceCommand.WA_WORD.matcher(who);
            if (wa.find()) {
                String name = (who.substring(0, wa.start()) + " " + who.substring(wa.end())).replaceAll("\\s+", " ").trim();
                if (!name.isEmpty()) return new VoiceCommand(VoiceCommand.Type.WHATSAPP_CALL, name, who.contains("video") ? "video" : "voice");
            }
            return new VoiceCommand(VoiceCommand.Type.CALL, who);
        }
        // Last: questions about what the owner told Jarvis (every built-in command above wins).
        m = VoiceCommand.RECALL_P.matcher(t);
        if (m.matches()) {
            for (int g = 1; g <= m.groupCount(); g++) if (m.group(g) != null) return new VoiceCommand(VoiceCommand.Type.RECALL, m.group(g).trim());
        }
        return null;
    }
}
