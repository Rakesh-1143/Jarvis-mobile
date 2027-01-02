package com.growthos.jarvis;

import java.util.Locale;

/**
 * Turns the Gemini brain's chosen action ("OPEN_APP", "TIMER" ...) and its values into a checked
 * {@link VoiceCommand}. Refuses unknown actions and bad values, so the brain can only pick actions Jarvis allows.
 */
final class BrainCommands {
    private BrainCommands() { }

    /**
     * Turns the brain's (Gemini's) choice into a command, checking every field. Returns null for
     * an unknown action or a bad value, so the brain can only pick actions Jarvis already allows.
     * UNKNOWN from the brain is also refused (null): the caller speaks the brain's answer instead.
     */
    /**
     * A REMINDER whose target names a day ("tomorrow 09:00", "friday 17:30", "in 3 days 08:00", "every day 08:00",
     * "25 december"): saved as a dated reminder, like "remind me tomorrow at 9 to …". Null when it isn't a day.
     */
    static VoiceCommand dated(String when, String what) {
        if (when.isEmpty() || when.startsWith("remind") || what.matches("(?i)(?:to|about)\\b.*")) return null;
        String w = when.replaceAll("(?<!at |by )\\b(\\d{1,2}[:.]\\d{2})\\b", "at $1");
        String[] plan = Reminders.parse("remind me " + w + " to " + what);
        return plan == null || !plan[1].equalsIgnoreCase(what) ? null : new VoiceCommand(VoiceCommand.Type.REMINDER_PLAN, plan[0], what);
    }

    /** One finger swipe, for anything no rule knows: the next or previous thing on screen, or the way the finger moves. */
    private static VoiceCommand swipe(String way) {
        switch (way) {
            case "next": case "forward": return new VoiceCommand(VoiceCommand.Type.SCROLL, "down", ScrollWords.ITEM);
            case "previous": case "prev": case "back": case "last": return new VoiceCommand(VoiceCommand.Type.SCROLL, "up", ScrollWords.ITEM);
            case "up": return new VoiceCommand(VoiceCommand.Type.SCROLL, "down"); // the finger moves up, the page goes on
            case "down": return new VoiceCommand(VoiceCommand.Type.SCROLL, "up");
            case "left": return new VoiceCommand(VoiceCommand.Type.SCREEN_CMD, "scroll_right");
            case "right": return new VoiceCommand(VoiceCommand.Type.SCREEN_CMD, "scroll_left");
            default: return null;
        }
    }

    /** The weather of the day or the hours the brain names ("tomorrow", "sunday evening", "rain friday 17:00"), read as if said aloud; now when it names none or no day anyone knows. */
    private static VoiceCommand weather(String city, String when) {
        boolean rain = when.startsWith("rain");
        String w = Pattern.replaceAll(rain ? when.substring(4) : when, "(?<!at |by )\\b(\\d{1,2}:\\d{2})\\b", "at $1").trim();
        if (!w.isEmpty() && !w.equals("now") && !w.equals("today")) {
            VoiceCommand c = VoiceCommand.parse((rain ? "will it rain " : "weather ") + w + (city.isEmpty() ? "" : " in " + Pattern.replaceFirst(city.toLowerCase(Locale.ROOT), ",.*", "")));
            if (c.type == VoiceCommand.Type.WEATHER || c.type == VoiceCommand.Type.INFO && c.target.equals("moto14:sky")) return c;
        }
        return new VoiceCommand(VoiceCommand.Type.WEATHER, city);
    }

    /** A job in the owner's Google Sheet, said in a way no rule knows. */
    private static VoiceCommand sheet(String what, String words) {
        if (!Pattern.matches("open|fill|set|read|undo", what) || words.length() > 300 || words.indexOf('|') >= 0) return null;
        return new VoiceCommand(VoiceCommand.Type.INFO, SheetWords.TARGET, what + "||" + (what.equals("read") ? "today" : what.equals("fill") || what.equals("set") ? words : ""));
    }

    public static VoiceCommand fromBrain(String action, String target, String message) {
        if (action == null) return null;
        if (action.trim().equalsIgnoreCase("SWIPE")) return swipe(target == null ? "" : target.trim().toLowerCase(Locale.ROOT));
        if (action.trim().equalsIgnoreCase("SHEET")) return sheet(target == null ? "" : target.trim().toLowerCase(Locale.ROOT), message == null ? "" : message.trim());
        VoiceCommand.Type type;
        try { type = VoiceCommand.Type.valueOf(action.trim().toUpperCase(Locale.ROOT)); } catch (IllegalArgumentException e) { return null; }
        String t = target == null ? "" : target.trim(), m = message == null ? "" : message.trim();
        String tl = t.toLowerCase(Locale.ROOT);
        if (t.length() > 80 || m.length() > 500) return null;
        switch (type) {
            case OPEN_APP: case CALL: case TAP: case NAVIGATE:
                return t.isEmpty() ? null : new VoiceCommand(type, t);
            case SEND_MESSAGE:
                return t.isEmpty() ? null : new VoiceCommand(type, t, m);
            case SEARCH:
                return m.isEmpty() ? null : new VoiceCommand(type, t, m);
            case WHATSAPP_CALL:
                return t.isEmpty() ? null : new VoiceCommand(type, t, m.equalsIgnoreCase("video") ? "video" : "voice");
            case ASK_APP:
                if (tl.equals("cloud")) tl = "claude";
                return tl.isEmpty() || m.isEmpty() ? null : new VoiceCommand(type, tl, m);
            case TYPE: case NOTE: case SCREEN_TASK:
                return m.isEmpty() || type == VoiceCommand.Type.TYPE && AgentRules.saysSecret(m) ? null : new VoiceCommand(type, "", m);
            case SCROLL:
                return tl.equals("up") || tl.equals("down") ? new VoiceCommand(type, tl) : tl.isEmpty() ? new VoiceCommand(type, "down") : null;
            case PLAY_ITEM: {
                int n = VoiceCommand.number(tl);
                return n >= 1 && n <= 6 ? new VoiceCommand(type, String.valueOf(n), m.toLowerCase(Locale.ROOT).matches("[a-z]{2,12}") ? m.toLowerCase(Locale.ROOT) : "") : null;
            }
            case MEDIA:
                return tl.matches("play|pause|next|previous|forward|rewind|length|left|seek:[+=-]\\d{1,5}|speed:(?:[+-]|0?\\.[2-9]\\d?|[1-3](?:\\.\\d{1,2})?)") ? new VoiceCommand(type, tl) : null;
            case WORLD_TIME:
                return tl.isEmpty() || WorldClock.zone(tl) == null ? null : new VoiceCommand(type, tl);
            case INFO:
                return tl.equals("storage") ? new VoiceCommand(type, tl) : null;
            case EMAIL: case CAL_ADD: case RIDE:
                return new VoiceCommand(type, tl, m);
            case SMS:
                return t.isEmpty() ? null : new VoiceCommand(type, t, m);
            case CONTACT_ADD:
                return new VoiceCommand(type, t, PhoneJobs.digits(m));
            case VIDEO:
                return tl.matches("back|selfie|stop") ? new VoiceCommand(type, tl) : null;
            case MAIL:
                if (tl.equals("list") || tl.equals("read") || tl.matches("open:[1-6]")) return new VoiceCommand(type, tl);
                return tl.startsWith("from:") && tl.length() > 5 ? new VoiceCommand(type, tl) : null;
            case MAP_SEARCH:
                return tl.isEmpty() ? null : new VoiceCommand(type, tl);
            case NEWS:
                return new VoiceCommand(type, tl);
            case OPEN_SCREEN:
                return tl.matches("recorder|screen_record|wallpaper|sound|font|qr|gallery") ? new VoiceCommand(type, tl) : null;
            case CONNECT:
                return tl.matches("wifi|bluetooth") && !m.isEmpty() ? new VoiceCommand(type, tl, m) : null;
            case CALL_CONTROL:
                return tl.matches("answer|reject|end|speaker_on|speaker_off|mute|unmute") ? new VoiceCommand(type, tl) : null;
            case VOLUME:
                return tl.matches("up|down|mute|unmute|max") ? new VoiceCommand(type, tl) : null;
            case TORCH:
                return tl.matches("on|off") ? new VoiceCommand(type, tl) : null;
            case SETTINGS:
                tl = tl.replace("wi-fi", "wifi").replace("wi fi", "wifi");
                return VoiceCommand.SETTING_PAGES.matcher(tl).matches() ? new VoiceCommand(type, tl) : null;
            case ALARM: {
                String c = VoiceCommand.hhmm(tl);
                return c == null ? null : new VoiceCommand(type, c, AlarmDays.named(m));
            }
            case TIMER: {
                int s = VoiceCommand.number(tl);
                return s >= 1 && s <= 86400 ? new VoiceCommand(type, String.valueOf(s)) : null;
            }
            case REMINDER: {
                if (m.isEmpty()) return null;
                if (tl.startsWith("+")) { int s = VoiceCommand.number(tl.substring(1)); return s >= 1 && s <= 86400 ? new VoiceCommand(type, "+" + s, m) : null; }
                String c = VoiceCommand.hhmm(tl);
                return c != null ? new VoiceCommand(type, c, m) : dated(tl, m);
            }
            case PHOTO:
                return new VoiceCommand(type, tl.equals("selfie") ? "selfie" : "photo");
            case CALENDAR:
                VoiceCommand day = tl.isEmpty() ? null : CalendarDays.parse(m.matches("\\d{1,2}(?::\\d{2})?") ? "am i free " + tl + " at " + m : "calendar " + tl, java.time.LocalDate.now());
                return day != null ? day : new VoiceCommand(type, tl.equals("tomorrow") ? "tomorrow" : "today");
            case CHANGE_VOICE:
                return new VoiceCommand(type, VoiceAsk.target(tl));
            case ROUTINE_LIST: case AUTOMATION_LIST:
                return new VoiceCommand(type, "");
            case EXPENSE_ADD: {
                double v;
                try { v = Double.parseDouble(t); } catch (Exception e) { return null; }
                return v > 0 && v < Expenses.MAX_AMOUNT && !m.isEmpty() ? new VoiceCommand(type, t, m) : null;
            }
            case EXPENSE_TOTAL:
                return tl.matches("today|yesterday|week|last week|month|last month|all") ? new VoiceCommand(type, tl, Expenses.isCategory(m) ? m : "") : null;
            case EXPENSE_UNDO:
                return new VoiceCommand(type, "");
            case LIST_ADD:
                return t.isEmpty() || Lists.items(m).isEmpty() ? null : new VoiceCommand(type, Lists.canonical(t), String.join(" | ", Lists.items(m)));
            case LIST_READ: case LIST_CLEAR:
                return t.isEmpty() ? null : new VoiceCommand(type, Lists.canonical(t));
            case REMINDER_LIST:
                return new VoiceCommand(type, "");
            case MESSAGES_FROM:
                return t.isEmpty() || t.split(" ").length > 3 ? null : new VoiceCommand(type, t);
            case REPLY:
                return new VoiceCommand(type, "", m);
            case ALARM_CONTROL:
                return tl.matches("dismiss|snooze|snooze:\\d{1,2}|timer|all|cancel:[0-2]\\d:[0-5]\\d") ? new VoiceCommand(type, tl) : null;
            case NOTIF_CLEAR: case FIND_PHONE: case READINESS:
                return new VoiceCommand(type, "");
            case TYPE_IN:
                return m.isEmpty() || AgentRules.saysSecret(m) ? null : new VoiceCommand(type, tl, m);
            case SCREEN_CMD:
                if (tl.equals(Comments.POST)) return new VoiceCommand(type, tl, m.trim());
                return tl.matches(Comments.READ + "|share:[a-z ]{2,20}|enter:[a-z]+|scroll_top|scroll_bottom|scroll_left|scroll_right|zoom_in|zoom_out|hide_keyboard|refresh|(?:long|double):[^:]{0,40}|(?:find|findtap|paste):[^:]{1,40}|dismiss|which_app|app_info|uninstall|wa_number|open_link|read_all|save_number(?::[^:]{1,30})?") ? new VoiceCommand(type, tl) : null;
            case COPY_TEXT:
                return tl.isEmpty() ? null : new VoiceCommand(type, tl);
            case OPEN_CHAT:
                return tl.isEmpty() || tl.split(" ").length > 4 ? null : new VoiceCommand(type, tl, m.matches("location|voice|sticker|document|contact|photo") ? m : "");
            case SHARE_LINK:
                return tl.isEmpty() || tl.split(" ").length > 4 ? null : new VoiceCommand(type, tl);
            case MONEY:
                return new VoiceCommand(type, tl, m);
            case SHARE_SCREEN: case OPEN_NOTIF:
                return tl.split(" ").length > 4 ? null : new VoiceCommand(type, tl);
            case SCREEN_LOOK:
                return new VoiceCommand(type, t);
            case PHONE_ACTION:
                return tl.matches("quick_settings|power_menu|split_screen|last_app|close_all") ? new VoiceCommand(type, tl) : null;
            case CLOSE_APP:
                return tl.length() > 40 ? null : new VoiceCommand(type, tl);
            case STREAM_VOLUME:
                return tl.matches("(?:ring|alarm|notification|call|media):(?:up|down|unmute|\\d{1,2}|100)") ? new VoiceCommand(type, tl) : null;
            case TEXT_EDIT:
                return tl.matches("select_all|copy|cut|paste|clear|backspace|delete_word") ? new VoiceCommand(type, tl) : null;
            case BRIGHTNESS:
                return tl.matches("set:(?:\\d|[1-9]\\d|100)|up|down|max|min|auto:on|auto:off") ? new VoiceCommand(type, tl) : null;
            case VOLUME_SET:
                return tl.matches("\\d|[1-9]\\d|100") ? new VoiceCommand(type, tl) : null;
            case ROTATE:
                return tl.matches("on|off") ? new VoiceCommand(type, tl) : null;
            case SCREEN_TIMEOUT: {
                int sec = VoiceCommand.number(tl);
                return sec >= 15 && sec <= 1800 ? new VoiceCommand(type, String.valueOf(sec)) : null;
            }
            case TOGGLE: {
                String k = Toggles.key(tl);
                return k != null && m.toLowerCase(Locale.ROOT).matches("on|off") ? new VoiceCommand(type, k, m.toLowerCase(Locale.ROOT)) : null;
            }
            case BATTERY_ALERT:
                return tl.matches("up:(?:[1-9]\\d?|100)|down:[1-9]\\d?|off") ? new VoiceCommand(type, tl) : null;
            case QUIET_FOR:
                return tl.matches("dnd|silent|vibrate") && m.matches("\\+\\d{1,4}|[0-2]\\d:[0-5]\\d") ? new VoiceCommand(type, tl, m) : null;
            case REMINDER_DELETE:
                return t.isEmpty() ? null : new VoiceCommand(type, t);
            case LIST_REMOVE:
                return Lists.items(m).isEmpty() ? null : new VoiceCommand(type, t.isEmpty() ? "" : Lists.canonical(t), String.join(" | ", Lists.items(m)));
            case DAILY_BRIEFING: {
                if (tl.matches("off|" + MorningBrief.WAKE)) return new VoiceCommand(type, tl);
                String c = VoiceCommand.hhmm(tl);
                return c == null ? null : new VoiceCommand(type, c);
            }
            case DND:
                return tl.matches("on|off") ? new VoiceCommand(type, tl) : null;
            case RINGER:
                return tl.matches("silent|vibrate|normal") ? new VoiceCommand(type, tl) : null;
            case CALCULATE:
                return Calc.eval(m) == null ? null : new VoiceCommand(type, "", m);
            case REMEMBER:
                return m.isEmpty() ? null : new VoiceCommand(type, "", m);
            case FORGET:
                return t.isEmpty() ? null : new VoiceCommand(type, tl.matches("everything|all") ? "everything" : t);
            case SET_NAME:
                return t.isEmpty() || t.length() > 40 ? null : new VoiceCommand(type, t, m.equalsIgnoreCase("city") ? "city" : "");
            case SPEECH_SPEED:
                return tl.matches("faster|slower|normal") ? new VoiceCommand(type, tl) : null;
            case READ_NOTIFICATIONS:
                return new VoiceCommand(type, t);
            case WEATHER:
                return weather(t, m.toLowerCase(Locale.ROOT));
            case BRIEFING:
                return briefing(tl);
            case CLEAR_NOTES: // always after a yes
                return new VoiceCommand(type, tl.matches("|all|everything") ? NoteWords.ALL : tl.matches("last|[1-9]\\d?|about:.+") ? tl : "about:" + tl);
            case BACK: case HOME: case RECENTS: case NOTIFICATIONS: case READ_SCREEN: case TIME: case DATE: case BATTERY:
            case READ_NOTES: case HELP: case STOP_LISTENING: case END_SESSION: case CANCEL: case REPEAT: case SCREENSHOT: case LOCK:
            case NEXT_ALARM: case MISSED_CALLS: case CALL_BACK: case READ_MEMORY:
                return new VoiceCommand(type, "");
            default:
                return null;
        }
    }

    /** The plan of "today" or "tomorrow", or the good-morning summary. */
    static VoiceCommand briefing(String day) { return new VoiceCommand(VoiceCommand.Type.BRIEFING, day.matches("today|tomorrow") ? day : ""); }
}
