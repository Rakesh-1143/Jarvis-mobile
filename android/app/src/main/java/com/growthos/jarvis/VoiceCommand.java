package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Turns recognized words into one allowed action. Pure Java, unit-tested. */
public final class VoiceCommand {
    public enum Type { OPEN_APP, SEND_MESSAGE, SEARCH, SCROLL, PLAY_ITEM, MEDIA, BACK, CALL, CALL_CONTROL, TIME, DATE, BATTERY, VOLUME, TORCH, ALARM, TIMER, SETTINGS, ASK_APP,
        READ_NOTIFICATIONS, WHATSAPP_CALL, REMINDER, NOTE, READ_NOTES, CLEAR_NOTES, NAVIGATE, WEATHER, PHOTO, HELP, SET_NAME, SPEECH_SPEED, TAP, TYPE, HOME, RECENTS, NOTIFICATIONS, READ_SCREEN, REPEAT, SCREENSHOT, LOCK, UNLOCK, CHANGE_VOICE,
        BRIEFING, NEXT_ALARM, CALENDAR, DND, RINGER, CALCULATE, MISSED_CALLS, CALL_BACK, REMEMBER, FORGET, READ_MEMORY, SCREEN_TASK,
        LEARNED, RESET_LEARNING, TEACH, CORRECT, STOP_LISTENING, END_SESSION, CANCEL, DAILY_BRIEFING,
        ROUTINE_SAVE, ROUTINE_LIST, ROUTINE_DELETE, EXPENSE_ADD, EXPENSE_TOTAL, EXPENSE_UNDO, RECALL,
        LIST_ADD, LIST_READ, LIST_REMOVE, LIST_CLEAR, REMINDER_PLAN, REMINDER_LIST, REMINDER_DELETE,
        CONVERT, DAYS_UNTIL, DAY_OF, MESSAGES_FROM, QUIET_FOR, BATTERY_ALERT, REPLY, CHANCE, SPELL, NOTE_FIND,
        BRIGHTNESS, VOLUME_SET, ROTATE, SCREEN_TIMEOUT, TOGGLE,
        AUTOMATION_SAVE, AUTOMATION_LIST, AUTOMATION_DELETE,
        ALARM_CONTROL, NOTIF_CLEAR, PHONE_ACTION, CLOSE_APP, STREAM_VOLUME, FIND_PHONE, TEXT_EDIT, READINESS,
        AGAIN, UNDO, IT_SWITCH, TYPE_IN, SCREEN_CMD, COPY_TEXT, SCREEN_LOOK, OPEN_CHAT, SHARE_SCREEN, OPEN_NOTIF, WORLD_TIME,
        INFO, EMAIL, MAP_SEARCH, NEWS, CAL_ADD, RIDE, OPEN_SCREEN, CONNECT, MONEY, SHARE_LINK, UNKNOWN }

    public final Type type;
    /** For OPEN_APP the app name; for SEND_MESSAGE the person's name; for SEARCH the app ("" = web). */
    public final String target;
    /** For SEND_MESSAGE the words to send (may be empty); for SEARCH what to search for. */
    public final String message;

    private VoiceCommand(Type type, String target) { this(type, target, ""); }
    /** The same command with other words (e.g. "this" filled in with what's on screen). */
    static VoiceCommand withMessage(VoiceCommand c, String message) { return new VoiceCommand(c.type, c.target, message); }

    /** A tap on whatever on screen carries these words (used after Jarvis scrolled to it). */
    static VoiceCommand tap(String target) { return new VoiceCommand(Type.TAP, target); }
    private VoiceCommand(Type type, String target, String message) { this.type = type; this.target = target; this.message = message; }

    private static final String SAYING = "(?:\\s*,?\\s*(?:by\\s+)?(?:saying|say|says|that|telling|tell|as|with|message)\\s+)";
    // "send (a) (whatsapp) message to Ravi (by) saying hi", "message Ravi saying hi", "tell Ravi that hi"
    private static final Pattern SEND_TO = Pattern.compile("^(?:please\\s+)?(?:send|sent|write)\\s+(?:a\\s+)?(?:whatsapp\\s+|whats app\\s+)?(?:message|msg|text|massage|messages)\\s+(?:to|for)\\s+(.+?)(?:" + SAYING + "(.+))?$");
    private static final Pattern VERB_TO = Pattern.compile("^(?:please\\s+)?(?:message|text|whatsapp|whats app|tell|ping)\\s+(?:to\\s+)?(.+?)" + SAYING + "(.+)$");
    private static final String IN_APP = "\\s+(?:in|on|from|at|using|inside)\\s+(?:the\\s+)?(.+?)(?:\\s+(?:app|application))?";
    // "search latest movies on YouTube", "play Leo songs on YouTube", "find pizza near me in maps"
    private static final Pattern SEARCH_IN = Pattern.compile("^(?:please\\s+)?(?:can you\\s+)?(?:search|search for|find|look up|look for|play|show me|show|watch)\\s+(?:for\\s+)?(.+?)" + IN_APP + "$");
    // "open YouTube and search latest movies", "YouTube search latest movies"
    private static final Pattern OPEN_AND_SEARCH = Pattern.compile("^(?:(?:open|go to|launch)\\s+)?(.+?)(?:\\s+and\\s+(?:search|find|play|look for)|\\s+search)\\s+(?:for\\s+)?(.+)$");
    // "search latest movies" (web)
    private static final Pattern SEARCH_WEB = Pattern.compile("^(?:please\\s+)?(?:search|search for|google|look up)\\s+(?:for\\s+)?(.+)$");
    /** Apps where "X in <app>" alone clearly means a search. */
    private static final Pattern SEARCHABLE = Pattern.compile("^(?:youtube|you tube|google|chrome|play store|maps|google maps|spotify|amazon|flipkart)$");
    // "search", "search something on WhatsApp": Jarvis asks what to search
    private static final Pattern SEARCH_ASK = Pattern.compile("^(?:search|search for|find|search something|do a search)(?:" + IN_APP + ")?$");
    private static final Pattern BARE_IN_APP = Pattern.compile("^(.+?)" + IN_APP + "$");
    private static final String POLITE = "(?:please|pls|can you|could you|will you|would you|can u|i want to|i want you to|i need to|i would like to|just|boss|now|ok|okay)";
    private static final Pattern OPEN_WHATSAPP_THEN = Pattern.compile("^(?:open|go to|launch|start)\\s+(?:whatsapp|whats app)\\s+(?:and\\s+|then\\s+|and then\\s+)?(.+)$");
    // after "open WhatsApp and": "find the name Ravi", "open Ravi chat", "go to chat with Ravi"
    private static final Pattern FIND_CHAT = Pattern.compile("^(?:find|search|search for|open|go to|look for|check)\\s+(?:the\\s+)?(?:name\\s+|contact\\s+|chat\\s+(?:with\\s+|of\\s+)?)?(.+?)(?:\\s+(?:chat|contact))?$");
    // "send Ravi a message saying hi", "send Ravi a message"
    private static final Pattern SEND_NAME_FIRST = Pattern.compile("^send\\s+(.+?)\\s+a\\s+(?:whatsapp\\s+)?(?:message|msg|text)(?:" + SAYING + "(.+))?$");
    // "send hi to Ravi"
    private static final Pattern SEND_WORDS = Pattern.compile("^(?:please\\s+)?send\\s+(.+?)\\s+to\\s+(.+)$");

    private static final Pattern OPEN = Pattern.compile("^(?:please\\s+)?(?:can you\\s+)?(?:open|launch|start|run|show)\\s+(?:up\\s+)?(.+?)(?:\\s+(?:app|application))?(?:\\s+please)?$");
    private static final Pattern OPEN_SUFFIX = Pattern.compile("^(.+?)\\s+(?:open|kholo|open karo|open cheyyi|open chey)$");
    /** Switches the always-on listening off completely ("turn off Jarvis", "disable wake word"). */
    private static final Pattern STOP = Pattern.compile("^(?:turn off|switch off|disable|shut down)\\s+(?:the\\s+)?(?:listening|jarvis|kalki|wake word|hey jarvis|always on listening)$");
    /**
     * Ends conversation mode; Jarvis goes back to waiting for "Hey Jarvis" ("stop jarvis", "jarvis stop",
     * "stop listening", "go to sleep", "that's all jarvis", "bye jarvis").
     */
    private static final String WAKE_NAME = "(?:jarvis|kalki)";
    private static final Pattern END_SESSION = Pattern.compile("^(?:(?:ok|okay|thanks|thank you|no|hey|alright|all right)\\s+)*(?:"
            + "(?:stop|stop listening|stop it|go to sleep|sleep|that's all|thats all|that's it|thats it|bye|bye bye|goodbye|good bye|dismiss|you can stop|you can stop listening|be quiet|shut up|enough)\\s+" + WAKE_NAME
            + "|" + WAKE_NAME + "\\s+(?:stop|stop listening|go to sleep|sleep|that's all|thats all|that's it|thats it|bye|bye bye|goodbye|good bye|dismiss|be quiet|shut up|enough)"
            + "|stop listening|go to sleep|you can stop listening|stop listening to me|nothing else|goodbye|good bye|bye bye|vinadam aapu|vinatam aapu)"
            + "(?:\\s+(?:now|please|for now|jarvis|kalki|boss))*$");

    /** "...stop jarvis" at the end of a longer stretch (Jarvis's own voice or other talk may come before it). */
    private static final Pattern ENDS_WITH_STOP = Pattern.compile("(?:^|\\s)(?:(?:stop|stop listening|go to sleep|that's all|thats all|bye|goodbye|be quiet|shut up|enough)\\s+" + WAKE_NAME
            + "|" + WAKE_NAME + "\\s+(?:stop|stop listening|go to sleep|be quiet|shut up|enough))$");

    /** "Turn off Jarvis": switch the always-on listening off completely. */
    public static boolean isTurnOff(String heard) {
        if (heard == null) return false;
        String t = heard.toLowerCase(Locale.ROOT).replaceAll("[.!?,]+", " ").replaceAll("\\s+", " ").trim().replaceFirst("^(?:hey\\s+)?(?:jarvis|kalki)\\s+", "");
        return STOP.matcher(t).matches();
    }

    /** Like {@link #isEndSession} but also true when the stop phrase only ends the sentence ("... stop jarvis"). */
    public static boolean endsWithStop(String heard) {
        if (heard == null) return false;
        String t = heard.toLowerCase(Locale.ROOT).replaceAll("[.!?,]+", " ").replaceAll("\\s+", " ").trim();
        return isEndSession(t) || ENDS_WITH_STOP.matcher(t).find();
    }

    /** "Stop Jarvis" and friends: end conversation mode (not the whole service). */
    public static boolean isEndSession(String heard) {
        if (heard == null) return false;
        String t = heard.toLowerCase(Locale.ROOT).replaceAll("[.!?,]+", " ").replaceAll("\\s+", " ").trim();
        return END_SESSION.matcher(t).matches();
    }
    private static final Pattern SCROLL = Pattern.compile("^(?:scroll|swipe|go|move)\\s*(down|up|more|further|below|above|back up)?(?:\\s+(?:more|again|a bit|a little|a little bit|little|bit|slowly|please|the page|the list))*$|^(?:(?:go to |show )?(?:the )?next page|show more|more videos|more results)$");
    private static final String ORDINAL = "(first|second|third|fourth|fifth|sixth|1st|2nd|3rd|4th|5th|6th|one|two|three|four|five|six|[1-6]|top|this|that|the)";
    private static final String REAL_ORDINAL = "(first|second|third|fourth|fifth|sixth|1st|2nd|3rd|4th|5th|6th|top)";
    private static final Pattern PLAY_ITEM = Pattern.compile("^(?:play|open|start|click|tap|watch|select)(?:\\s+on)?(?:\\s+the)?(?:\\s+" + ORDINAL + ")?\\s+(video|result|one|link)(?:\\s+(?:number\\s+)?" + ORDINAL + ")?(?:\\s+please)?$|^(?:play|open|watch|tap|select|click)\\s+(?:on\\s+)?(?:the\\s+)?" + ORDINAL + "\\s+one$"
            // "open the first chat", "tap the third product": any list, and only with a real "first/second..." (so "open settings" stays an app)
            + "|^(?:open|tap|click|select|press|choose|pick)(?:\\s+on)?\\s+(?:the\\s+)?" + REAL_ORDINAL + "\\s+(chat|message|email|mail|item|product|song|post|contact|option|setting|story|row|entry|article|news|answer|choice|suggestion|link|result|video|app|photo|picture|image|file|folder|address|place|restaurant|hotel|offer)s?(?:\\s+(?:in the list|on the screen|here|please))?$");
    private static final Pattern MEDIA = Pattern.compile("^(pause|resume|continue|play|stop|next|skip|previous|replay)(?:\\s+(?:the\\s+|some\\s+|my\\s+)?(?:video|song|songs|music|it|playing|this))?(?:\\s+(?:video|song))?(?:\\s+please)?$|^(?:play|go to)\\s+(?:the\\s+)?(next|previous)\\s+(?:video|song)$");
    private static final Pattern BACK = Pattern.compile("^(?:go\\s+)?back(?:\\s+please)?$");
    /** "thank you", "thanks jarvis", "ok that's all": ends the conversation with a polite reply. */
    private static final Pattern THANKS = Pattern.compile("^(?:ok(?:ay)?\\s+|no\\s+)?(?:thank you|thanks|thank u|thanks a lot|thank you so much|that's all|thats all|that's it|thats it|dhanyavadalu|nothing else)(?:\\s+(?:jarvis|kalki|boss|buddy|so much|very much|a lot|for now))*$");
    private static final Pattern CANCEL = Pattern.compile("^(?:cancel|nothing|never mind|nevermind|no|stop)$");

    public static VoiceCommand parse(String text) {
        // Punctuation goes, except a dot inside a number ("99.50 rupees", "6.30").
        String t = text == null ? "" : text.toLowerCase(Locale.ROOT).replaceAll("(?<!\\w)\\.|\\.(?!\\w)", " ").replaceAll("[!?,]+", " ").replaceAll("\\s+", " ").trim();
        if (isEndSession(t)) return new VoiceCommand(Type.END_SESSION, "");
        if (isTurnOff(t)) return new VoiceCommand(Type.STOP_LISTENING, "");
        t = t.replaceFirst("^(?:hey\\s+)?(?:jarvis|kalki)\\s+", "");
        // Polite starts: "can you", "please", "I want to", "boss" ...
        String before;
        do { before = t; t = t.replaceFirst("^" + POLITE + "\\s+", ""); } while (!t.equals(before));
        if (t.isEmpty()) return new VoiceCommand(Type.UNKNOWN, "");
        // "louder please", "what's the time right now", "call nanna for me": the ending adds nothing.
        String trimmed = t.replaceFirst("(?:\\s+(?:please|pls|plz|boss|jarvis|kalki|right now|now|for me|thanks|thank you))+$", "");
        if (!trimmed.isEmpty() && !trimmed.equals(t) && !THANKS.matcher(t).matches()) t = trimmed;
        // Routines are read with their commas: "lights out, turn off the torch, mute and lock the phone".
        String withCommas = text.toLowerCase(Locale.ROOT).replaceAll("[.!?]+", " ").replaceAll("\\s+", " ").trim()
                .replaceFirst("^(?:hey\\s+)?(?:jarvis|kalki)\\s*,?\\s+", "");
        do { before = withCommas; withCommas = withCommas.replaceFirst("^" + POLITE + "\\s*,?\\s+", ""); } while (!withCommas.equals(before));
        VoiceCommand routine = routineDefinition(withCommas);
        if (routine != null) return routine;
        // List items too: "add milk, eggs and bread to my shopping list" is three items.
        VoiceCommand items = list(withCommas);
        if (items != null && (items.type == Type.LIST_ADD || items.type == Type.LIST_REMOVE)) return items;
        // Automations: "every day at 10 pm, turn on do not disturb", "when I plug in the charger, …"
        String[] auto = Automations.parse(withCommas);
        if (auto != null) return new VoiceCommand(Type.AUTOMATION_SAVE, auto[0], auto[1]);
        if (Automations.isList(t)) return new VoiceCommand(Type.AUTOMATION_LIST, "");
        String autoDel = Automations.deleteTarget(t);
        if (autoDel != null) return new VoiceCommand(Type.AUTOMATION_DELETE, autoDel);
        // Telugu-English first, so the English rules can't misread it ("phone lock cheyyi" is not a call).
        if (Spoken.hasTelugu(t)) {
            String en = Spoken.telugu(t);
            if (!en.equals(t)) {
                VoiceCommand v = parseText(en);
                if (v.type == Type.UNKNOWN) v = parseText(Spoken.numbers(en));
                if (v.type != Type.UNKNOWN) return v;
            }
        }
        // Everyday wordings ("give amma a call", "take me to settings"): precise whole-sentence rules, used only when understood.
        String plain = Phrasings.rewrite(t);
        if (!plain.equals(t)) { VoiceCommand p = parseText(plain); if (p.type != Type.UNKNOWN) return p; }
        VoiceCommand v = parseText(t);
        // "open/start …" is a catch-all, so "start a timer for two minutes" still deserves the number-word try.
        if (v.type != Type.UNKNOWN && v.type != Type.OPEN_APP) return v;
        // Numbers said as words: "set a timer for five minutes", "wake me up at half past six".
        String n = Spoken.numbers(t);
        if (!n.equals(t)) {
            VoiceCommand w = parseText(n);
            if (w.type != Type.UNKNOWN && (v.type == Type.UNKNOWN || w.type != Type.OPEN_APP)) return w;
        }
        return v;
    }

    private static final Pattern STEP_SPLIT = Pattern.compile("\\s*,\\s*(?:and then\\s+|and\\s+|then\\s+)?|\\s+(?:and then|and also|and|then|after that|also|tarvata|taruvata)\\s+");
    private static final Pattern PRONOUN = Pattern.compile("^(?:him|her|them|it|that|this|there)$");

    /**
     * "turn on the torch and set a timer for 5 minutes" → two commands, run one after the other, on the phone
     * (no Gemini, works offline). Empty when the sentence is one command, or any part is unclear, so those
     * still go to the brain. At most 3 steps; parts that only say "him", "it" … are left to the brain too.
     */
    /**
     * May a lower recognizer guess stand in for the top one? Only when it is about the same words. On a moto g31,
     * "convert 10 km to miles" had a lower guess "skip", and Jarvis pressed "next track". A short top guess
     * (1 or 2 words) can be replaced freely; otherwise at least half of the other guess's words must be in it.
     */
    private static final Pattern WAKE_START = Pattern.compile("^(?:(?:hey|hi|ok|okay|a)\\s+)?(?:jarvis|kalki)\\b[\\s,.!?]*(.*)$");

    /**
     * Heard while Jarvis listened for a follow-up: "hey jarvis" (or "hey jarvis what time is it") means the user started
     * a new request. Returns what came after the wake phrase ("" for the bare phrase), or null if it didn't start with it.
     */
    static String afterWake(String heard) {
        if (heard == null) return null;
        Matcher m = WAKE_START.matcher(heard.trim().toLowerCase(Locale.ROOT));
        return m.matches() ? m.group(1).trim() : null;
    }

    static boolean closeGuess(String top, String other) {
        java.util.Set<String> a = words(top), b = words(other);
        if (b.isEmpty()) return false;
        if (a.size() <= 2) return true;
        int same = 0;
        for (String w : b) if (a.contains(w)) same++;
        return same * 2 >= b.size();
    }

    private static java.util.Set<String> words(String s) {
        java.util.Set<String> out = new java.util.HashSet<>();
        if (s != null) for (String w : s.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}']+")) if (!w.isEmpty()) out.add(w);
        return out;
    }

    public static List<VoiceCommand> steps(String text) {
        List<VoiceCommand> out = new ArrayList<>();
        for (String part : stepTexts(text)) out.add(parse(part));
        return out;
    }

    /** The words of each step (see {@link #steps}), or an empty list. */
    public static List<String> stepTexts(String text) {
        List<String> out = new ArrayList<>();
        // "go back twice", "scroll down three times", "tap next 2 times": the same step again (at most 5).
        String low = text == null ? "" : text.toLowerCase(Locale.ROOT).replaceAll("[.!?,]+", " ").replaceAll("\\s+", " ").trim();
        // "type hello and send it", "type biryani in the search bar and press enter": typing swallows the rest otherwise.
        String[] then = ScreenControl.typeThen(low);
        if (then != null) { out.add(then[0]); out.add(then[1]); return out; }
        if (ScreenControl.times(low) == 1 && Spoken.hasTelugu(low)) low = Spoken.repeatTelugu(low);
        int n = ScreenControl.times(low);
        if (n > 1 && repeatable(parse(ScreenControl.once(low)))) {
            for (int i = 0; i < n; i++) out.add(ScreenControl.once(low));
            return out;
        }
        VoiceCommand whole = parse(text);
        // "open gmail and turn on dnd" is not an app called "gmail and turn on dnd".
        boolean openCatchAll = whole.type == Type.OPEN_APP && STEP_SPLIT.matcher(" " + whole.target + " ").find()
                // "battery" anywhere in a sentence reads the battery level: "turn on battery saver and brightness 20" is two steps.
                || whole.type == Type.BATTERY && STEP_SPLIT.matcher(" " + (text == null ? "" : text.toLowerCase(Locale.ROOT)) + " ").find();
        if (whole.type != Type.UNKNOWN && !openCatchAll) return out;
        // Keep commas: "set an alarm for 6, turn off the torch and lock the phone" has three parts.
        String t = text == null ? "" : text.toLowerCase(Locale.ROOT).replaceAll("[.!?]+", " ").replaceAll("\\s+", " ").trim()
                .replaceFirst("^(?:hey\\s+)?(?:jarvis|kalki)\\s*,?\\s+", "");
        String[] parts = STEP_SPLIT.split(t);
        if (parts.length < 2 || parts.length > 3) return out;
        for (String part : parts) {
            VoiceCommand c = parse(part);
            if (!usableStep(c)) return new ArrayList<>();
            out.add(part.trim());
        }
        return out;
    }

    /** Small moves that make sense done a few times in a row. */
    static boolean repeatable(VoiceCommand c) {
        switch (c.type) {
            case BACK: case SCROLL: case TAP: case VOLUME: return true;
            case MEDIA: return c.target.matches("next|previous|forward|rewind");
            case SCREEN_CMD: return c.target.matches("scroll_left|scroll_right|zoom_in|zoom_out|enter:.*");
            case TEXT_EDIT: return c.target.equals("backspace") || c.target.equals("delete_word");
            default: return false;
        }
    }

    /** True when the sentence repeats a small move ("go back twice") or types then sends ("type hi and send it"), so it runs as several steps. */
    public static boolean runsAsSteps(String text) {
        String low = text == null ? "" : text.toLowerCase(Locale.ROOT).replaceAll("[.!?,]+", " ").replaceAll("\\s+", " ").trim();
        if (ScreenControl.times(low) == 1 && Spoken.hasTelugu(low)) low = Spoken.repeatTelugu(low);
        return (ScreenControl.times(low) > 1 || ScreenControl.typeThen(low) != null) && stepTexts(text).size() > 1;
    }

    /** Actions an automation may run with nobody there to say "yes": settings, media, information, opening apps. */
    static boolean automationSafe(Type t) {
        switch (t) {
            case DND: case RINGER: case QUIET_FOR: case VOLUME: case VOLUME_SET: case BRIGHTNESS: case ROTATE: case SCREEN_TIMEOUT: case TORCH:
            case MEDIA: case OPEN_APP: case BRIEFING: case WEATHER: case TIME: case WORLD_TIME: case NEWS: case INFO: case DATE: case BATTERY: case CALENDAR: case NEXT_ALARM:
            case READ_NOTIFICATIONS: case LIST_READ: case ALARM: case TIMER: case TOGGLE: case SEARCH: case HOME: case LOCK: case NAVIGATE:
            case STREAM_VOLUME: case NOTIF_CLEAR: case CLOSE_APP: case PHONE_ACTION:
            case EXPENSE_TOTAL: case REMINDER_LIST: case MISSED_CALLS:
                return true;
            default:
                return false;
        }
    }

    private static boolean usableStep(VoiceCommand c) {
        switch (c.type) {
            case UNKNOWN: case CANCEL: case STOP_LISTENING: case END_SESSION: case HELP: case ROUTINE_SAVE: case ROUTINE_LIST: case ROUTINE_DELETE:
            case AUTOMATION_SAVE: case AUTOMATION_LIST: case AUTOMATION_DELETE: return false;
            default: return !PRONOUN.matcher(c.target).matches();
        }
    }

    // ---------- routines: "when I say good night, turn on do not disturb and set an alarm for 6 am" ----------
    private static final Pattern ROUTINE_WHEN = Pattern.compile("^(?:when(?:ever)?|if)\\s+i\\s+say\\s+(.+)$");
    private static final Pattern ROUTINE_NEW = Pattern.compile("^(?:create|make|add|save|set up|setup|new)\\s+(?:a\\s+)?(?:new\\s+)?routine\\s+(?:called\\s+|named\\s+|for\\s+)?(.+)$");
    private static final Pattern ROUTINE_GLUE = Pattern.compile("^(?:(?:then|you should|please|do|just|that|to|which|it should|and it should|with|should|you)\\s+)+");
    private static final Pattern ROUTINE_LIST_P = Pattern.compile("^(?:what are|list|show|tell me|read)\\s+(?:all\\s+)?(?:of\\s+)?(?:my\\s+|the\\s+)?routines$|^(?:my|all) routines$|^which routines do i have$");
    private static final Pattern ROUTINE_DELETE_P = Pattern.compile("^(?:delete|remove|forget|erase|cancel)\\s+(?:the\\s+|my\\s+)?routine\\s+(?:called\\s+|named\\s+)?(.+)$|^(?:delete|remove|forget|erase|cancel)\\s+(?:the\\s+|my\\s+)?(.+?)\\s+routine$");
    static final int MAX_ROUTINE_STEPS = 5;

    // ---------- spending: "I spent 200 on lunch", "how much did I spend this week" ----------
    private static final String AMOUNT = "(?:rs\\.?\\s*|rupees\\s+|inr\\s*|₹\\s*)?(\\d{1,7}(?:\\.\\d{1,2})?)\\s*(?:rs|rupees|rupee|bucks|inr)?";
    private static final Pattern EXPENSE_ADD_P = Pattern.compile("^(?:i\\s+)?(?:just\\s+)?(?:spent|spend|paid|pay)\\s+" + AMOUNT + "\\s+(?:on|for|at|to)\\s+(.+)$"
            + "|^(?:add|log|note|record|save)\\s+(?:an?\\s+|my\\s+)?(?:expense|spending)\\s+(?:of\\s+)?" + AMOUNT + "\\s+(?:for|on)\\s+(.+)$"
            + "|^(?:i\\s+)?(?:bought|got)\\s+(.+?)\\s+for\\s+" + AMOUNT + "$");
    private static final String PERIOD = "(today|yesterday|this week|last week|this month|last month|so far|in total|till now|overall)";
    private static final Pattern EXPENSE_TOTAL_P = Pattern.compile("^how much (?:did|have) i (?:spent|spend)(?:\\s+(?:on|for)\\s+([a-z ]+?))?(?:\\s+" + PERIOD + ")?$"
            + "|^(?:what are |show |tell me |read )?(?:my\\s+)?(?:expenses?|spending|kharchu)(?:\\s+(?:for\\s+)?" + PERIOD + ")?$"
            + "|^(?:total|how much)\\s+(?:spent|spending|expenses?)(?:\\s+" + PERIOD + ")?$");
    private static final Pattern EXPENSE_UNDO_P = Pattern.compile("^(?:delete|remove|undo|cancel|erase)\\s+(?:the\\s+|my\\s+)?last\\s+(?:expense|spending|entry)$");

    // ---------- recall: "where are my keys", "what's my wife's name", "when is amma's birthday" ----------
    private static final Pattern RECALL_P = Pattern.compile("^(?:where(?:'s|s| is| are| was| were)|where did i (?:put|keep|leave|park)|where have i (?:put|kept|left|parked))\\s+(?:my|the)\\s+(.+)$"
            + "|^(?:what(?:'s|s| is| are| was)|who(?:'s|s| is| are)|which is)\\s+my\\s+(.+)$"
            + "|^when(?:'s|s| is| was)\\s+(?:my\\s+)?(.+?\\s+(?:birthday|anniversary|wedding day|exam|appointment|due date))$"
            + "|^(?:what did i tell you about|do you remember|what do you know about)\\s+(?:my\\s+|the\\s+)?(.+)$");

    // ---------- lists: "add milk and eggs to my shopping list" ----------
    private static final String LIST_NAME = "(?:my\\s+|the\\s+|our\\s+)?([a-z][a-z -]{0,24}?)\\s+list";
    private static final Pattern LIST_ADD_P = Pattern.compile("^(?:add|put|include|write|note)\\s+(.+?)\\s+(?:to|on|in|into|onto)\\s+" + LIST_NAME + "$"
            + "|^(?:add|put)\\s+(?:to|on)\\s+" + LIST_NAME + "\\s+(.+)$");
    private static final Pattern LIST_READ_P = Pattern.compile("^(?:what(?:'s|s| is)\\s+(?:on|in)|read(?: out)?|show(?: me)?|tell me|check|open)\\s+(?:me\\s+)?" + LIST_NAME + "$"
            + "|^(?:my|the)\\s+([a-z][a-z -]{0,24}?)\\s+list$|^what do i (?:need to|have to) (buy|get|do)(?: today)?$");
    private static final Pattern LIST_REMOVE_P = Pattern.compile("^(?:remove|delete|take|cross|strike|tick|check|scratch)\\s+(.+?)\\s+(?:off|from|out of)\\s+" + LIST_NAME + "$"
            + "|^(?:mark|tick|check)\\s+(.+?)\\s+(?:as\\s+)?(?:done|complete|completed|finished)$");
    private static final Pattern LIST_CLEAR_P = Pattern.compile("^(?:clear|empty|delete|erase|reset|remove)\\s+(?:everything (?:on|from)\\s+)?" + LIST_NAME + "$");
    /** Words that end in "list" but are something else. */
    private static final Pattern NOT_A_LIST = Pattern.compile("(?:play|wish|black|call|contact|reading|song|music)");

    static VoiceCommand list(String t) {
        // Removing items first: "remove milk from my shopping list" is not clearing a list called "milk from my shopping".
        Matcher m = LIST_REMOVE_P.matcher(t);
        if (m.matches()) {
            if (m.group(1) != null && !NOT_A_LIST.matcher(m.group(2).trim()).matches()) {
                if (m.group(1).trim().matches("(?:everything|all|all items|all the items|it all)")) return new VoiceCommand(Type.LIST_CLEAR, Lists.canonical(m.group(2)));
                return new VoiceCommand(Type.LIST_REMOVE, Lists.canonical(m.group(2)), String.join(" | ", Lists.items(m.group(1))));
            }
            if (m.group(3) != null) return new VoiceCommand(Type.LIST_REMOVE, "", String.join(" | ", Lists.items(m.group(3))));
        }
        m = LIST_CLEAR_P.matcher(t);
        if (m.matches() && !NOT_A_LIST.matcher(m.group(1).trim()).matches() && !m.group(1).matches(".*\\b(?:from|off|of)\\b.*"))
            return new VoiceCommand(Type.LIST_CLEAR, Lists.canonical(m.group(1)));
        m = LIST_ADD_P.matcher(t);
        if (m.matches()) {
            String items = m.group(1) != null ? m.group(1) : m.group(4), name = m.group(1) != null ? m.group(2) : m.group(3);
            if (!NOT_A_LIST.matcher(name.trim()).matches() && !Lists.items(items).isEmpty())
                return new VoiceCommand(Type.LIST_ADD, Lists.canonical(name), String.join(" | ", Lists.items(items)));
        }
        m = LIST_READ_P.matcher(t);
        if (m.matches()) {
            if (m.group(3) != null) return new VoiceCommand(Type.LIST_READ, m.group(3).equals("do") ? "to-do" : "shopping");
            String name = m.group(1) != null ? m.group(1) : m.group(2);
            if (!NOT_A_LIST.matcher(name.trim()).matches()) return new VoiceCommand(Type.LIST_READ, Lists.canonical(name));
        }
        return null;
    }

    // ---------- dates: "how many days until christmas", "what day is 26 january" ----------
    private static final Pattern DAYS_UNTIL_P = Pattern.compile("^(?:how many|how much)\\s+(?:more\\s+)?days\\s+(?:are\\s+)?(?:there\\s+)?(?:left\\s+)?(?:until|till|til|to|for|before|left for|left until)\\s+(.+)$"
            + "|^(?:days|how long)\\s+(?:left\\s+|is it\\s+)?(?:until|till|to|for)\\s+(.+)$|^when(?:'s|s| is)\\s+(.+)$");
    private static final Pattern DAY_OF_P = Pattern.compile("^what day (?:is|was|will be|falls on|is it on|of the week is)\\s+(.+?)(?:\\s+this year)?$|^(.+?)\\s+(?:is|falls) on (?:what|which) day$");

    static VoiceCommand dates(String t) {
        Matcher m = DAY_OF_P.matcher(t);
        if (m.matches()) {
            String[] d = Dates.parse(m.group(1) != null ? m.group(1) : m.group(2));
            if (d != null) return new VoiceCommand(Type.DAY_OF, d[0], d[1]);
        }
        m = DAYS_UNTIL_P.matcher(t);
        if (!m.matches()) return null;
        String what = (m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3)).trim();
        String[] d = Dates.parse(what);
        if (d != null) return new VoiceCommand(Type.DAYS_UNTIL, d[0], d[1]);
        // "my birthday", "amma's birthday": the date comes from what the owner told Jarvis to remember.
        if (m.group(3) == null && what.matches(".*\\b(?:birthday|anniversary|wedding day|exam|due date)\\b.*")) return new VoiceCommand(Type.DAYS_UNTIL, "", what.replaceFirst("^(?:the\\s+)", ""));
        return null;
    }

    /** "this week" → "week"; unknown or none → default. */
    private static String period(String p, String fallback) {
        if (p == null) return fallback;
        switch (p) {
            case "today": case "yesterday": case "last week": case "last month": return p;
            case "this week": return "week";
            case "this month": return "month";
            default: return "all";
        }
    }

    static VoiceCommand expense(String t) {
        Matcher m = EXPENSE_ADD_P.matcher(t);
        if (m.matches()) {
            String amount = m.group(1) != null ? m.group(1) : m.group(3) != null ? m.group(3) : m.group(6);
            String note = m.group(2) != null ? m.group(2) : m.group(4) != null ? m.group(4) : m.group(5);
            double v;
            try { v = Double.parseDouble(amount); } catch (Exception e) { return null; }
            if (v <= 0 || v >= Expenses.MAX_AMOUNT || note == null || note.trim().isEmpty()) return null;
            return new VoiceCommand(Type.EXPENSE_ADD, amount, note.trim().replaceFirst("^(?:the|a|an|my)\\s+", ""));
        }
        m = EXPENSE_TOTAL_P.matcher(t);
        if (m.matches()) {
            String what = m.group(1) == null ? "" : m.group(1).trim();
            String cat = what.isEmpty() ? "" : Expenses.isCategory(what) ? what : Expenses.category(what);
            if (!what.isEmpty() && cat.equals("other") && !what.equals("other")) cat = "";
            String p = m.group(2) != null ? m.group(2) : m.group(3) != null ? m.group(3) : m.group(4);
            return new VoiceCommand(Type.EXPENSE_TOTAL, period(p, "month"), cat);
        }
        if (EXPENSE_UNDO_P.matcher(t).matches()) return new VoiceCommand(Type.EXPENSE_UNDO, "");
        return null;
    }

    /**
     * A new routine, or null. Commas are gone by now, so the name is the shortest start (1 to 4 words) whose
     * remaining words are all known commands. "When I say X open Y" alone still teaches an app name (TEACH).
     */
    static VoiceCommand routineDefinition(String t) {
        Matcher m = ROUTINE_WHEN.matcher(t);
        boolean when = m.matches();
        if (!when) { m = ROUTINE_NEW.matcher(t); if (!m.matches()) return null; }
        String rest = m.group(1).trim();
        // A comma right after the name is the clearest boundary: "when I say good night, …".
        int comma = rest.indexOf(',');
        if (comma > 0) {
            VoiceCommand c = routineWith(rest.substring(0, comma), rest.substring(comma + 1), when);
            if (c != null) return c.type == Type.TEACH ? null : c; // "when I say X, open Y" teaches an app name
        }
        String[] w = rest.split(" ");
        for (int k = 1; k <= Math.min(4, w.length - 1); k++) {
            VoiceCommand c = routineWith(String.join(" ", java.util.Arrays.copyOfRange(w, 0, k)), String.join(" ", java.util.Arrays.copyOfRange(w, k, w.length)), when);
            if (c != null) return c.type == Type.TEACH ? null : c;
        }
        return null;
    }

    /** The routine for this name and these action words, null when the words aren't all known commands, TEACH for "open Y" alone. */
    private static VoiceCommand routineWith(String rawName, String rawActions, boolean when) {
        String name = rawName.replace(",", " ").replaceAll("\\s+", " ").trim();
        String actions = ROUTINE_GLUE.matcher(rawActions.replaceFirst("^[\\s,]+", "")).replaceFirst("").trim();
        if (name.isEmpty() || actions.isEmpty() || name.length() > 30 || name.split(" ").length > 4) return null;
        List<String> parts = new ArrayList<>(stepTexts(actions));
        if (parts.isEmpty()) {
            if (!usableStep(parse(actions))) return null;
            parts.add(actions.replace(",", " ").replaceAll("\\s+", " ").trim());
        }
        if (parts.size() > MAX_ROUTINE_STEPS) return null;
        if (when && parts.size() == 1 && parse(parts.get(0)).type == Type.OPEN_APP) return new VoiceCommand(Type.TEACH, name);
        return new VoiceCommand(Type.ROUTINE_SAVE, name, String.join(" | ", parts));
    }

    /** Parses an already lower-cased, cleaned sentence. */
    private static VoiceCommand parseText(String t) {
        VoiceCommand daily = dailyBriefing(t);
        if (daily != null) return daily;
        if (isEndSession(t)) return new VoiceCommand(Type.END_SESSION, "");
        if (STOP.matcher(t).matches()) return new VoiceCommand(Type.STOP_LISTENING, "");
        if (CANCEL.matcher(t).matches()) return new VoiceCommand(Type.CANCEL, "");
        if (THANKS.matcher(t).matches()) return new VoiceCommand(Type.CANCEL, "thanks");
        // Everyday jobs: storage, e-mail (before messages: "send an email to Ravi" is not a WhatsApp), places, news, calendar, cabs...
        String[] ev = Everyday.parse(t);
        if (ev != null) return new VoiceCommand(Type.valueOf(ev[0]), ev[1], ev[2]);
        Matcher s0 = SCROLL.matcher(t);
        if (s0.matches()) {
            String d = s0.group(1) == null ? "down" : s0.group(1);
            return new VoiceCommand(Type.SCROLL, d.equals("up") || d.equals("above") || d.equals("back up") ? "up" : "down");
        }
        s0 = PLAY_ITEM.matcher(t);
        if (s0.matches()) {
            String o = s0.group(1) != null ? s0.group(1) : s0.group(3) != null ? s0.group(3) : s0.group(4) != null ? s0.group(4) : s0.group(5);
            String noun = s0.group(2) != null ? s0.group(2) : s0.group(6) != null ? s0.group(6) : "one";
            return new VoiceCommand(Type.PLAY_ITEM, String.valueOf(ordinal(o)), noun);
        }
        s0 = MEDIA.matcher(t);
        if (s0.matches()) {
            String a = s0.group(1) != null ? s0.group(1) : s0.group(2);
            String key = a.equals("pause") || a.equals("stop") ? "pause" : a.equals("next") || a.equals("skip") ? "next"
                    : a.equals("previous") || a.equals("replay") ? "previous" : "play";
            return new VoiceCommand(Type.MEDIA, key);
        }
        if (BACK.matcher(t).matches()) return new VoiceCommand(Type.BACK, "");
        VoiceCommand d = device(t);
        if (d != null) return d;
        // "search ravi in WhatsApp" searches inside WhatsApp (checked before "... in WhatsApp" is cut off below).
        if (t.startsWith("search")) {
            Matcher a = SEARCH_ASK.matcher(t);
            if (a.matches()) return search(a.group(1) == null ? "" : a.group(1), "");
            a = SEARCH_IN.matcher(t);
            if (a.matches()) return search(a.group(2), a.group(1));
        }
        String w = t.replaceFirst("\\s+(?:on|in|through|via|using)\\s+(?:whatsapp|whats app)$", "");
        // "open WhatsApp (and) send message to Ravi saying hi" -> "send message to Ravi saying hi"
        Matcher m = OPEN_WHATSAPP_THEN.matcher(w);
        if (m.matches()) {
            w = m.group(1);
            Matcher f = FIND_CHAT.matcher(w);
            if (f.matches()) return send(f.group(1), "");
        }
        m = SEND_TO.matcher(w);
        if (m.matches()) return send(m.group(1), m.group(2));
        m = VERB_TO.matcher(w);
        if (m.matches()) return send(m.group(1), m.group(2));
        m = SEND_WORDS.matcher(w);
        if (m.matches()) {
            String words = m.group(1).replaceFirst("^(?:a\\s+)?(?:whatsapp\\s+|whats app\\s+)?(?:message|msg|text|massage)(?:\\s+|$)", "")
                    .replaceFirst("^(?:saying|that)\\s+", "");
            return send(m.group(2), words);
        }
        m = SEND_NAME_FIRST.matcher(w);
        if (m.matches()) return send(m.group(1), m.group(2) == null ? "" : m.group(2));
        m = SEARCH_ASK.matcher(w);
        if (m.matches()) return search(m.group(1) == null ? "" : m.group(1), "");
        m = SEARCH_IN.matcher(w);
        if (m.matches()) return search(m.group(2), m.group(1));
        m = OPEN_AND_SEARCH.matcher(w);
        if (m.matches() && m.group(1).split(" ").length <= 3) return search(m.group(1), m.group(2));
        m = SEARCH_WEB.matcher(w);
        if (m.matches()) return search("", m.group(1));
        m = BARE_IN_APP.matcher(w);
        if (m.matches() && SEARCHABLE.matcher(m.group(2)).matches()) return search(m.group(2), m.group(1));
        m = OPEN.matcher(t);
        if (m.matches()) return new VoiceCommand(Type.OPEN_APP, m.group(1).trim());
        m = OPEN_SUFFIX.matcher(t);
        if (m.matches()) return new VoiceCommand(Type.OPEN_APP, m.group(1).trim());
        return new VoiceCommand(Type.UNKNOWN, t);
    }

    private static final Pattern YES = Pattern.compile("^(?:yes|yeah|yep|yup|ya|haan|ha|han|ok|okay|sure|send|send it|yes send|yes send it|go ahead|do it|correct|right)(?:\\s+(?:please|boss|send it|send))*$");
    private static final Pattern NO = Pattern.compile("^(?:no|nope|nah|don't|do not|cancel|stop|wait|don't send|do not send|leave it|nahi)(?:\\s+.*)?$");

    /** A clear spoken yes. Anything unclear counts as no, so nothing is sent by mistake. */
    public static boolean isYes(String text) { return YES.matcher(clean(text)).matches(); }
    public static boolean isNo(String text) { return NO.matcher(clean(text)).matches(); }
    private static String clean(String text) {
        return text == null ? "" : text.toLowerCase(Locale.ROOT).replaceAll("[.!?,]+", " ").replaceAll("\\s+", " ").trim();
    }

    // ---------- phone and screen commands ----------
    private static final Pattern CALL = Pattern.compile("^(?:make\\s+a\\s+)?(?:call|phone|dial|ring)\\s+(?:to\\s+)?(.+?)(?:\\s+(?:(?:on|using)\\s+(?:the\\s+)?(?:phone|mobile|sim|speaker|speaker phone|speakerphone|loudspeaker)|now|right now|please|immediately))*$");
    private static final Pattern ANSWER = Pattern.compile("^(?:answer|pick up|pickup|accept|attend|receive|lift)(?:\\s+(?:the|this))?(?:\\s+(?:call|phone))?$");
    private static final Pattern REJECT = Pattern.compile("^(?:reject|decline|ignore)(?:\\s+(?:the|this))?(?:\\s+call)?$");
    private static final Pattern END_CALL = Pattern.compile("^(?:end|cut|disconnect|stop)(?:\\s+(?:the|this))?\\s+call$|^hang\\s*up(?:\\s+the call)?$");
    private static final Pattern TIME = Pattern.compile("^(?:what(?:'s|s| is)?\\s+(?:the\\s+)?time(?:\\s+(?:is it|now))?|time(?:\\s+now)?|tell me the time|current time|what time is it(?:\\s+now)?)$");
    private static final Pattern DATE = Pattern.compile("^(?:what(?:'s|s| is)?\\s+(?:the\\s+|today's\\s+|todays\\s+)?(?:date|day)(?:\\s+today)?|today's date|todays date|what day is (?:it|today)|date)$");
    private static final Pattern BATTERY = Pattern.compile("^(?:.*\\bbattery\\b.*|how much charge.*|charge level)$");
    private static final Pattern VOLUME = Pattern.compile("^(?:(?:turn|make)\\s+(?:the\\s+)?)?(?:volume|sound)\\s+(up|down|louder|lower|higher|max|full|maximum|mute|off|on|unmute)$|^(increase|decrease|raise|lower|reduce|mute|unmute)\\s+(?:the\\s+)?(?:volume|sound)$|^(mute|unmute|louder|quieter)$");
    private static final Pattern TORCH = Pattern.compile("^(?:turn|switch|put)\\s+(on|off)\\s+(?:the\\s+)?(?:torch|flashlight|flash light|flash|light)$|^(?:turn|switch)?\\s*(?:the\\s+)?(?:torch|flashlight|flash light|flash)\\s+(on|off)$");
    private static final Pattern ALARM = Pattern.compile("^(?:set\\s+(?:an?\\s+|the\\s+)?alarm|wake me up|alarm)\\s+(?:for\\s+|at\\s+)?(?:tomorrow\\s+)?(?:at\\s+)?(\\d{1,2})(?:[:. ](\\d{2}))?\\s*(am|pm|a m|p m|in the morning|in the evening|at night)?(?:\\s+tomorrow)?$");
    private static final Pattern TIMER = Pattern.compile("^(?:(?:set|start|put|keep)\\s+(?:an?\\s+|the\\s+)?)?timer\\s+(?:for\\s+)?(\\d+)\\s*(seconds?|secs?|minutes?|mins?|hours?|hrs?)$|^(?:(?:set|start|put|keep)\\s+(?:an?\\s+)?)?(\\d+)[\\s-]*(seconds?|secs?|minutes?|mins?|hours?|hrs?)\\s+timer$");
    private static final Pattern SETTINGS = Pattern.compile("^(?:open|show|go to)\\s+(?:the\\s+)?(wifi|wi-fi|wi fi|bluetooth|mobile data|data|hotspot|location|gps|display|brightness|sound|battery|apps|app|notification|notifications|storage|security|date and time|airplane mode|flight mode)\\s+settings?$|^(?:turn|switch)\\s+(?:on|off)\\s+(wifi|wi-fi|wi fi|bluetooth|mobile data|hotspot|location|gps|airplane mode|flight mode)$");
    private static final Pattern ASK_APP = Pattern.compile("^(?:ask|tell|message)\\s+(claude|cloud|chatgpt|chat gpt|gemini|meta ai|perplexity|copilot)\\s+(?:to\\s+|that\\s+|about\\s+)?(.+)$");
    private static final Pattern TAP = Pattern.compile("^(?:tap|click|press|touch|hit)\\s+(?:on\\s+)?(?:the\\s+)?(.+?)(?:\\s+(?:button|icon|option|tab|link))?$");
    private static final Pattern TYPE = Pattern.compile("^(?:type|enter)\\s+(.+)$");
    private static final Pattern HOME = Pattern.compile("^(?:go\\s+(?:to\\s+)?)?home(?:\\s+screen)?$|^(?:go to|show)\\s+(?:the\\s+)?home\\s+screen$|^minimi[sz]e(?:\\s+(?:this|the app|app))?$");
    private static final Pattern RECENTS = Pattern.compile("^(?:show\\s+|open\\s+)?(?:the\\s+)?recent(?:s| apps)?$");
    private static final Pattern NOTIFS = Pattern.compile("^(?:open|show|pull down)\\s+(?:my\\s+|the\\s+)?notifications?(?:\\s+panel)?$");
    private static final Pattern READ = Pattern.compile("^(?:read|read out)\\s+(?:the\\s+|this\\s+)?screen$|^what(?:'s|s| is)\\s+on\\s+(?:the\\s+|my\\s+)?screen$|^read (?:it|this)$");

    /** "any messages from ravi", "what did amma say", "did kiran message me". App names go to READ_NOTIFS instead. */
    private static final Pattern MESSAGES_FROM_P = Pattern.compile("^(?:read|check|show|any|are there any|do i have any|did i get any|tell me|read me)?\\s*(?:the\\s+|my\\s+)?(?:new\\s+|latest\\s+|recent\\s+|unread\\s+)?(?:whatsapp\\s+)?(?:messages?|texts?|msgs?|notifications?)\\s+from\\s+(.+)$"
            + "|^what did\\s+(.+?)\\s+(?:say|send|write|message|text)(?:\\s+me)?$|^did\\s+(.+?)\\s+(?:message|text|reply|write|send(?: me)? (?:anything|a message))(?:\\s+me)?$|^(?:any|anything)\\s+from\\s+(.+)$");
    private static final Pattern APP_SOURCE = Pattern.compile("(?:whatsapp|whats app|instagram|gmail|telegram|sms|youtube|facebook|email|mail)");
    private static final Pattern READ_NOTIFS = Pattern.compile("^(?:read|check|show|tell me|what are|any)\\s+(?:out\\s+)?(?:my\\s+|the\\s+)?(?:new\\s+|latest\\s+|recent\\s+|unread\\s+)?(?:(whatsapp|whats app|instagram|gmail|telegram|sms|youtube)\\s+)?(?:notifications?|messages?|alerts)(?:\\s+(?:from|on|in)\\s+(whatsapp|instagram|gmail|telegram|sms|youtube))?$|^do i have any\\s+(?:new\\s+)?(?:notifications?|messages?)$");

    private static final Pattern WA_CALL = Pattern.compile("^(?:make\\s+a\\s+)?(?:whatsapp|whats app)\\s+(video\\s+|voice\\s+|audio\\s+)?call\\s+(?:to\\s+|with\\s+)?(.+)$|^(video|voice|audio)\\s+call\\s+(?:to\\s+|with\\s+)?(.+?)(?:\\s+on\\s+(?:whatsapp|whats app))?$|^call\\s+(.+?)\\s+on\\s+(?:whatsapp|whats app)(\\s+video)?$");
    private static final String CLOCK = "(\\d{1,2})(?:[:. ](\\d{2}))?\\s*(am|pm|a m|p m|in the morning|in the evening|at night|tonight)?";
    private static final Pattern REMINDER_LIST_P = Pattern.compile("^(?:what are|list|show|read|tell me|check)\\s+(?:me\\s+)?(?:all\\s+)?(?:of\\s+)?(?:my\\s+|the\\s+)?(?:upcoming\\s+)?reminders$|^(?:do i have|any)\\s+(?:any\\s+)?reminders(?:\\s+(?:today|tomorrow|set))?$|^my reminders$");
    private static final Pattern REMINDER_DELETE_P = Pattern.compile("^(?:delete|cancel|remove|stop|turn off)\\s+(?:the\\s+|my\\s+)?reminder\\s+(?:about|to|for)\\s+(.+)$|^(?:delete|cancel|remove|stop|turn off)\\s+(?:the\\s+|my\\s+)?(.+?)\\s+reminder$");
    private static final Pattern REMIND_AT = Pattern.compile("^remind me\\s+(?:to\\s+|about\\s+)?(.+?)\\s+(?:at|by)\\s+" + CLOCK + "$");
    private static final Pattern REMIND_AT2 = Pattern.compile("^remind me\\s+(?:at|by)\\s+" + CLOCK + "\\s+(?:to\\s+|about\\s+)?(.+)$");
    private static final Pattern REMIND_IN = Pattern.compile("^remind me\\s+(?:to\\s+|about\\s+)?(.+?)\\s+in\\s+(\\d+)\\s*(minutes?|mins?|hours?|hrs?|seconds?)$|^remind me\\s+in\\s+(\\d+)\\s*(minutes?|mins?|hours?|hrs?|seconds?)\\s+(?:to\\s+|about\\s+)?(.+)$");
    private static final Pattern NOTE = Pattern.compile("^(?:take|make|add|write|save)\\s+(?:a\\s+)?note(?:\\s+that|\\s+saying|\\s*:)?\\s+(.+)$|^note\\s+(?:down\\s+|that\\s+)?(.+)$");
    /** "read my note about wifi", "do I have a note about passport", "search my notes for bank" (stays on the phone). */
    private static final Pattern NOTE_FIND_P = Pattern.compile("^(?:read|find|search|show|check|open)\\s+(?:my\\s+|the\\s+)?notes?\\s+(?:about|for|on|with|that says)\\s+(.+)$"
            + "|^do i have (?:a|any)\\s+notes?\\s+(?:about|on|for)\\s+(.+)$|^(?:search|look in|check)\\s+(?:my\\s+)?notes\\s+(?:for\\s+)?(.+)$");
    private static final Pattern READ_NOTES = Pattern.compile("^(?:read|show|tell me|what are)\\s+(?:me\\s+)?(?:my\\s+|the\\s+)?notes?$|^my notes$");
    private static final Pattern CLEAR_NOTES = Pattern.compile("^(?:delete|clear|remove|erase)\\s+(?:all\\s+)?(?:my\\s+|the\\s+)?notes?$");
    private static final Pattern NAVIGATE = Pattern.compile("^(?:navigate|navigation|directions|direction|take me|drive|route|show me the way)\\s+(?:me\\s+)?(?:to\\s+|for\\s+)?(.+)$|^how (?:do i|to|can i) (?:go|get|reach) (?:to\\s+)?(.+)$");
    private static final Pattern WEATHER = Pattern.compile("^(?:what(?:'s|s| is)?\\s+|how(?:'s|s| is)?\\s+)?(?:the\\s+|today's\\s+)?weather(?:\\s+(?:like|today|now|outside|report|forecast))*(?:\\s+(?:in|at|for)\\s+(.+?))?(?:\\s+today)?$|^(?:will it|is it going to)\\s+rain(?:\\s+today)?(?:\\s+in\\s+(.+))?$");
    private static final Pattern FEELS = Pattern.compile("^(?:is it|will it be|how)\\s+(?:very\\s+|too\\s+|really\\s+)?(?:hot|cold|warm|humid|sunny|cloudy|windy|raining|rainy)(?:\\s+is it)?(?:\\s+(?:outside|out|today|now|right now|tomorrow|there))*$|^(?:what(?:'s|s| is)\\s+)?(?:the\\s+)?(?:temperature|temp)(?:\\s+(?:outside|today|now|right now))*$");
    private static final Pattern PHOTO = Pattern.compile("^(?:take|click|capture|shoot)\\s+(?:a\\s+|my\\s+)?(photo|picture|pic|selfie|snap|snapshot)$");
    private static final Pattern REPEAT = Pattern.compile("^(?:repeat(?: that| it| again)?|say (?:that|it) again|what did you (?:just )?say|come again|pardon|sorry what)$");
    private static final Pattern SCREENSHOT = Pattern.compile("^(?:take |capture |grab )?(?:a )?screen ?shot(?: of (?:this|the screen))?$");
    private static final Pattern LOCK = Pattern.compile("^(?:lock (?:the |my )?(?:phone|screen|mobile|device)|lock it|screen lock|turn off (?:the )?screen)$");
    private static final Pattern UNLOCK = Pattern.compile("^(?:unlock(?: (?:the |my )?(?:phone|screen|mobile|device))?(?: it| me)?|open (?:the |my )(?:phone|mobile|device)|unlock please)$");
    private static final Pattern BRIEFING = Pattern.compile("^(?:good (?:morning|afternoon|evening)(?: jarvis)?|(?:give me )?(?:my |a |the )?(?:daily |morning )?briefing|brief me|what(?:'s| is) my day(?: look(?:ing)? like)?|how(?:'s| is) my day(?: today)?|plan for today|what(?:'s| is) up today)$");
    // "brief me every morning at 7", "daily briefing at 6 30 am", "stop my daily briefing": target = HH:MM or "off".
    private static final String EVERY = "(?:every\\s+(?:day|morning)|each\\s+(?:day|morning)|daily|everyday)";
    private static final String BRIEF_ME = "(?:brief me|give me (?:a |my |the )?(?:morning )?briefing)";
    private static final Pattern DAILY_BRIEFING_AT = Pattern.compile("^" + BRIEF_ME + "\\s+" + EVERY + "\\s+(?:at\\s+)?" + CLOCK + "$"
            + "|^" + BRIEF_ME + "\\s+(?:at\\s+)?" + CLOCK + "\\s+" + EVERY + "$"
            + "|^(?:(?:set|schedule|start|turn on|put)\\s+)?(?:a\\s+|my\\s+|the\\s+)?(?:daily|morning|everyday|every day)\\s+briefing\\s+(?:at|for|to)\\s+" + CLOCK + "(?:\\s+" + EVERY + ")?$");
    private static final Pattern DAILY_BRIEFING_OFF = Pattern.compile("^(?:stop|cancel|turn off|switch off|disable|remove|delete|no more)\\s+(?:the\\s+|my\\s+)?(?:daily|morning|scheduled|automatic|everyday)\\s+briefings?$");
    private static final Pattern NEXT_ALARM = Pattern.compile("^(?:(?:when|what time) is |what(?:'s| is) )?(?:my )?next alarm$|^(?:what|which) alarms?(?: do i have| are set| is set)$|^do i have (?:an |any )?alarms?(?: set)?(?: for tomorrow)?$");
    private static final Pattern CALENDAR = Pattern.compile("^(?:what(?:'s| is)(?: on)?|read|show|tell me|check|whats on)\\s+my\\s+(?:calendar|schedule|agenda|events|meetings|plans)(?:\\s+(?:for\\s+)?(today|tomorrow))?$|^(?:do i have|any)\\s+(?:any\\s+)?(?:meetings|events|plans)(?:\\s+(today|tomorrow))?$|^(?:my\\s+)?(?:calendar|schedule|agenda)(?:\\s+(?:for\\s+)?(today|tomorrow))?$");
    private static final Pattern DND = Pattern.compile("^(?:(?:turn|switch|put|keep)\\s+)?(?:(on|off|enable|disable|start|stop|activate)\\s+)?(?:the\\s+)?(?:do not disturb|don't disturb|dnd)(?:\\s+mode)?(?:\\s+(on|off))?$");
    private static final Pattern RINGER = Pattern.compile("^(?:(?:put|set|switch|make|turn|keep)\\s+)?(?:the\\s+|my\\s+)?(?:phone|ringer|mobile|sound)\\s+(?:on\\s+|to\\s+|in\\s+|into\\s+)?(silent|vibrate|vibration|normal|ring|ringing|general|loud)(?:\\s+mode)?$|^(silent|vibrate|vibration|normal|general|ring)\\s+mode(?:\\s+on)?$|^(?:put|set|switch|make|turn)\\s+(?:on\\s+)?(silent|vibrate|vibration)(?:\\s+mode)?$");
    private static final Pattern CALC = Pattern.compile("^(?:what(?:'s| is)|whats|calculate|compute|how much is|tell me|solve|find)\\s+(.+?)\\??$");
    private static final Pattern MISSED = Pattern.compile("^(?:who (?:called|rang|was calling)(?: me)?(?: today)?|(?:read |show |any |check |tell me )?(?:my |the )?missed calls?(?: today)?|did (?:anyone|anybody|someone) call(?: me)?(?: today)?|recent calls|(?:read |show )?(?:my )?call (?:log|history))$");
    private static final Pattern CALL_BACK = Pattern.compile("^(?:call (?:them|him|her|that number|that person|the last (?:number|caller|person)) back|call back|call (?:him|her|them) back|return (?:the|that|my last) call|call the last (?:number|caller|person)|redial)$");
    private static final Pattern REMEMBER = Pattern.compile("^(?:remember|keep in mind|don't forget|do not forget)\\s+that\\s+(.+)$|^remember\\s+((?:my|i|i'm|im|i am|our|we|mine)\\b.+)$");
    private static final Pattern FORGET = Pattern.compile("^forget\\s+(?:about\\s+|that\\s+|what i (?:said|told you) about\\s+)?(.+)$");
    private static final Pattern READ_MEMORY = Pattern.compile("^(?:what do you (?:know|remember) about me|what (?:all )?do you remember|what have i told you|what did i tell you to remember|tell me what you remember)$");
    // Learning: "what have you learned", "forget what you learned", "when I say cloud open Claude", "wrong app" / "I meant Claude".
    private static final String YOU_HAVE = "you(?:'ve|ve| have)?";
    private static final Pattern LEARNED = Pattern.compile("^(?:what (?:have|did) you (?:learn|learned|learnt)(?: so far| from me| today)?|what all have you (?:learned|learnt)|(?:show|tell) me what " + YOU_HAVE + " (?:learned|learnt))$");
    private static final Pattern RESET_LEARNING = Pattern.compile("^(?:forget|reset|clear|delete|erase|wipe)\\s+(?:all\\s+|everything\\s+)?(?:(?:of\\s+)?what\\s+" + YOU_HAVE + "\\s+(?:learned|learnt)|(?:your\\s+|the\\s+)?learning|(?:the\\s+)?learned (?:things|stuff|names))$");
    private static final Pattern TEACH = Pattern.compile("^(?:when(?:ever)?|if)\\s+i\\s+say\\s+(.+?)\\s+(?:you\\s+)?(?:open|launch|that means|it means|i mean|means|mean)\\s+(.+)$|^learn\\s+(?:that\\s+)?(.+?)\\s+(?:means|is)\\s+(.+)$");
    private static final Pattern CORRECT = Pattern.compile("^(?:(?:no|nope|not that|not this|wrong)\\s+)*(?:i meant|i mean|i said|i wanted)\\s+(?:to\\s+)?(?:open\\s+)?(.+)$");
    private static final Pattern WRONG = Pattern.compile("^(?:no\\s+)?(?:wrong app|wrong one|that's wrong|that is wrong|that's the wrong app|that is the wrong app|not this app|not that app|that's not it|not that one)$");
    private static final Pattern VOICE = Pattern.compile("^(?:change|switch|try)\\s+(?:your|the|jarvis|jarvis's)?\\s*voice(?:\\s+again)?$|^(?:use|try)\\s+(?:a\\s+)?(?:different|another|new|next)\\s+voice$|^next voice$|^(?:use\\s+)?(?:your\\s+)?(default|normal|old|original)\\s+voice$");
    // ---------- context: "do it again", "undo that", "turn it off" (about the last thing Jarvis did) ----------
    private static final Pattern AGAIN_P = Pattern.compile("^(?:do (?:it|that|this) again|again|one more time|once more|same again|do the same(?: again| thing)?|repeat (?:that action|the last command|what you did))$");
    private static final Pattern UNDO_P = Pattern.compile("^(?:undo(?: that| it| this| the last (?:one|command|thing))?|turn it back|change it back|put it back|switch it back|reverse (?:that|it)|cancel that action|go back to how it was)$");
    private static final Pattern IT_SWITCH_P = Pattern.compile("^(?:turn|switch|put)\\s+(?:it|that|this)\\s+(?:back\\s+)?(on|off)$|^(?:turn|switch)\\s+(on|off)\\s+(?:it|that|this)$");

    /** The opposite of a command, for "undo that"; null when there isn't one that is safe to do. */
    public static VoiceCommand inverse(VoiceCommand c) {
        if (c == null) return null;
        String t = c.target;
        switch (c.type) {
            case TORCH: case DND: case ROTATE: return t.matches("on|off") ? new VoiceCommand(c.type, t.equals("on") ? "off" : "on") : null;
            case TOGGLE: return c.message.matches("on|off") ? new VoiceCommand(c.type, t, c.message.equals("on") ? "off" : "on") : null;
            case RINGER: return t.equals("normal") ? null : new VoiceCommand(Type.RINGER, "normal");
            case QUIET_FOR: return t.equals("dnd") ? new VoiceCommand(Type.DND, "off") : new VoiceCommand(Type.RINGER, "normal");
            case VOLUME: return t.equals("up") ? new VoiceCommand(c.type, "down") : t.equals("down") ? new VoiceCommand(c.type, "up")
                    : t.equals("mute") ? new VoiceCommand(c.type, "unmute") : t.equals("unmute") ? new VoiceCommand(c.type, "mute") : null;
            case BRIGHTNESS: return t.equals("up") ? new VoiceCommand(c.type, "down") : t.equals("down") ? new VoiceCommand(c.type, "up")
                    : t.equals("auto:on") ? new VoiceCommand(c.type, "auto:off") : t.equals("auto:off") ? new VoiceCommand(c.type, "auto:on") : null;
            case MEDIA: return t.equals("play") ? new VoiceCommand(c.type, "pause") : t.equals("pause") ? new VoiceCommand(c.type, "play")
                    : t.equals("next") ? new VoiceCommand(c.type, "previous") : null;
            case LIST_ADD: return new VoiceCommand(Type.LIST_REMOVE, t, c.message);
            case EXPENSE_ADD: return new VoiceCommand(Type.EXPENSE_UNDO, "");
            default: return null;
        }
    }

    /** "turn it off" after "turn on the torch" → torch off. Null when the last command can't be switched. */
    public static VoiceCommand withState(VoiceCommand last, boolean on) {
        if (last == null) return null;
        String s = on ? "on" : "off";
        switch (last.type) {
            case TORCH: case DND: case ROTATE: return new VoiceCommand(last.type, s);
            case TOGGLE: return new VoiceCommand(last.type, last.target, s);
            case QUIET_FOR: return on ? null : inverse(last);
            case RINGER: return on ? new VoiceCommand(Type.RINGER, "normal") : null;
            case BRIGHTNESS: return last.target.startsWith("auto:") ? new VoiceCommand(last.type, "auto:" + s) : null;
            case MEDIA: return new VoiceCommand(Type.MEDIA, on ? "play" : "pause");
            default: return null;
        }
    }

    /** Commands worth repeating or undoing (not questions about the last one, not stop/cancel). */
    public static boolean remembered(Type t) {
        switch (t) {
            case AGAIN: case UNDO: case IT_SWITCH: case REPEAT: case CANCEL: case STOP_LISTENING: case END_SESSION: case HELP: case UNKNOWN: case READINESS: return false;
            default: return true;
        }
    }

    /** "what do you still need", "set up everything", "make my phone fully automatic". */
    private static final Pattern READINESS_P = Pattern.compile("^what (?:else )?do you (?:still )?need(?: from me)?$|^what(?:'s| is) (?:still )?missing$|^(?:are you|is everything|is jarvis|am i) (?:fully )?(?:set ?up|ready)(?: now)?$"
            + "|^(?:check|finish|complete|do)\\s+(?:the\\s+|my\\s+)?(?:setup|set up)$|^(?:set ?up|setup) everything$|^(?:make|set)\\s+(?:everything|it|the phone|my phone|this phone)\\s+(?:fully\\s+)?(?:automatic|automated)(?: now)?$"
            + "|^(?:fully )?automate (?:everything|my phone|the phone)(?: now)?$|^(?:is my phone|am i) fully automated(?: now)?(?: or not)?$");
    private static final Pattern HELP = Pattern.compile("^(?:what can you do|what do you do|help|help me|what are your commands|commands|what can i say)$");
    private static final Pattern SET_CITY = Pattern.compile("^(?:my city is|i live in|set (?:my )?(?:home )?city (?:to|as))\\s+(.+)$");
    private static final Pattern SET_NAME = Pattern.compile("^(?:call me|my name is)\\s+(.+)$");
    private static final Pattern SPEED = Pattern.compile("^(?:speak|talk)\\s+(faster|slower|normal|normally|fast|slow)(?:\\s+please)?$");

    /** Daily briefing on/off, or null. "every morning at 7" means 7 AM. */
    static VoiceCommand dailyBriefing(String t) {
        if (DAILY_BRIEFING_OFF.matcher(t).matches()) return new VoiceCommand(Type.DAILY_BRIEFING, "off");
        Matcher m = DAILY_BRIEFING_AT.matcher(t);
        if (!m.matches()) return null;
        for (int g = 1; g + 2 <= m.groupCount(); g += 3) {
            if (m.group(g) == null) continue;
            String ap = m.group(g + 2);
            if (ap == null && t.contains("morning")) ap = "am";
            String c = clock(m.group(g), m.group(g + 1), ap);
            return c == null ? null : new VoiceCommand(Type.DAILY_BRIEFING, c);
        }
        return null;
    }

    /** "6 30 pm" -> "18:30", or null if not a time. */
    static String clock(String h, String m, String ap) {
        int hh = Integer.parseInt(h), mm = m == null ? 0 : Integer.parseInt(m);
        ap = ap == null ? "" : ap;
        if (ap.startsWith("p") || ap.contains("evening") || ap.contains("night")) { if (hh < 12) hh += 12; }
        else if (ap.startsWith("a") || ap.contains("morning")) { if (hh == 12) hh = 0; }
        return hh > 23 || mm > 59 ? null : String.format(Locale.ROOT, "%02d:%02d", hh, mm);
    }

    private static int seconds(String n, String unit) {
        int v = Integer.parseInt(n);
        return unit.startsWith("h") ? v * 3600 : unit.startsWith("m") ? v * 60 : v;
    }

    private static VoiceCommand device(String t) {
        Matcher m;
        // "silent for 2 hours", "don't disturb me until 6 pm": before plain DND / ringer, which have no end time.
        String[] quiet = Quiet.parse(t);
        if (quiet != null) return new VoiceCommand(Type.QUIET_FOR, quiet[0], quiet[1]);
        VoiceCommand rep = reply(t);
        if (rep != null) return rep;
        // Alarms, notifications, screens, each volume, "where is my phone", text boxes.
        String[] sys = SystemControl.parse(t);
        if (sys != null) return new VoiceCommand(Type.valueOf(sys[0]), sys[1]);
        // The screen like a person: type in a named box, press enter, scroll to the top, zoom, copy what's shown, look at it.
        String[] scr = ScreenControl.parse(t);
        if (scr != null) return new VoiceCommand(Type.valueOf(scr[0]), scr[1], scr[2]);
        // Phone settings Jarvis changes itself, and switches it flips with Jarvis control.
        String[] dc = DeviceControl.parse(t);
        if (dc != null) return new VoiceCommand(Type.valueOf(dc[0]), dc[1]);
        String[] sw = Toggles.parse(t);
        if (sw != null) return new VoiceCommand(Type.TOGGLE, sw[0], sw[1]);
        String luck = Quick.chance(t);
        if (luck != null) return new VoiceCommand(Type.CHANCE, luck);
        String word = Quick.spellWord(t);
        if (word != null) return new VoiceCommand(Type.SPELL, word);
        m = NOTE_FIND_P.matcher(t);
        if (m.matches()) return new VoiceCommand(Type.NOTE_FIND, (m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3)).trim());
        // "tell me when the battery is full": before the battery-level question, which matches any "battery" sentence.
        String alert = BatteryAlert.parse(t);
        if (alert != null) return new VoiceCommand(Type.BATTERY_ALERT, alert);
        if (LEARNED.matcher(t).matches()) return new VoiceCommand(Type.LEARNED, "");
        if (RESET_LEARNING.matcher(t).matches()) return new VoiceCommand(Type.RESET_LEARNING, "");
        if (WRONG.matcher(t).matches()) return new VoiceCommand(Type.CORRECT, "");
        m = CORRECT.matcher(t);
        if (m.matches()) return new VoiceCommand(Type.CORRECT, m.group(1).trim());
        m = TEACH.matcher(t);
        if (m.matches()) {
            String said = (m.group(1) != null ? m.group(1) : m.group(3)).trim(), app = (m.group(2) != null ? m.group(2) : m.group(4)).trim();
            if (said.split(" ").length <= 4) return new VoiceCommand(Type.TEACH, said, app.replaceFirst("^(?:the\\s+)", "").replaceFirst("\\s+(?:app|application)$", ""));
        }
        if (HELP.matcher(t).matches()) return new VoiceCommand(Type.HELP, "");
        if (READINESS_P.matcher(t).matches()) return new VoiceCommand(Type.READINESS, "");
        if (AGAIN_P.matcher(t).matches()) return new VoiceCommand(Type.AGAIN, "");
        if (UNDO_P.matcher(t).matches()) return new VoiceCommand(Type.UNDO, "");
        m = IT_SWITCH_P.matcher(t);
        if (m.matches()) return new VoiceCommand(Type.IT_SWITCH, m.group(1) != null ? m.group(1) : m.group(2));
        VoiceCommand spend = expense(t);
        if (spend != null) return spend;
        VoiceCommand lst = list(t);
        if (lst != null) return lst;
        String[] conv = Convert.parse(t);
        if (conv != null) return new VoiceCommand(Type.CONVERT, String.join("|", conv));
        VoiceCommand when = dates(t);
        if (when != null) return when;
        if (ROUTINE_LIST_P.matcher(t).matches()) return new VoiceCommand(Type.ROUTINE_LIST, "");
        m = ROUTINE_DELETE_P.matcher(t);
        if (m.matches()) return new VoiceCommand(Type.ROUTINE_DELETE, (m.group(1) != null ? m.group(1) : m.group(2)).trim());
        if (REPEAT.matcher(t).matches()) return new VoiceCommand(Type.REPEAT, "");
        if (SCREENSHOT.matcher(t).matches()) return new VoiceCommand(Type.SCREENSHOT, "");
        if (LOCK.matcher(t).matches()) return new VoiceCommand(Type.LOCK, "");
        if (UNLOCK.matcher(t).matches()) return new VoiceCommand(Type.UNLOCK, "");
        m = VOICE.matcher(t);
        if (m.matches()) return new VoiceCommand(Type.CHANGE_VOICE, m.group(1) != null ? "default" : "next");
        if (BRIEFING.matcher(t).matches()) return new VoiceCommand(Type.BRIEFING, "");
        if (NEXT_ALARM.matcher(t).matches()) return new VoiceCommand(Type.NEXT_ALARM, "");
        m = CALENDAR.matcher(t);
        if (m.matches()) { String d = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3); return new VoiceCommand(Type.CALENDAR, "tomorrow".equals(d) ? "tomorrow" : "today"); }
        m = DND.matcher(t);
        if (m.matches()) { String a = m.group(2) != null ? m.group(2) : m.group(1) != null ? m.group(1) : "on"; return new VoiceCommand(Type.DND, a.matches("off|disable|stop") ? "off" : "on"); }
        m = RINGER.matcher(t);
        if (m.matches()) { String r = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3); return new VoiceCommand(Type.RINGER, r.equals("silent") ? "silent" : r.startsWith("vibrat") ? "vibrate" : "normal"); }
        if (MISSED.matcher(t).matches()) return new VoiceCommand(Type.MISSED_CALLS, "");
        if (CALL_BACK.matcher(t).matches()) return new VoiceCommand(Type.CALL_BACK, "");
        if (READ_MEMORY.matcher(t).matches()) return new VoiceCommand(Type.READ_MEMORY, "");
        m = REMEMBER.matcher(t);
        if (m.matches()) return new VoiceCommand(Type.REMEMBER, "", (m.group(1) != null ? m.group(1) : m.group(2)).trim());
        m = FORGET.matcher(t);
        if (m.matches()) { String w = m.group(1).trim(); return new VoiceCommand(Type.FORGET, w.matches("(?:everything|all|all of it|it all)") ? "everything" : w); }
        m = CALC.matcher(t);
        if (m.matches() && Calc.eval(m.group(1)) != null) return new VoiceCommand(Type.CALCULATE, "", m.group(1).trim());
        if (Calc.eval(t) != null) return new VoiceCommand(Type.CALCULATE, "", t);
        m = SET_CITY.matcher(t);
        if (m.matches()) return new VoiceCommand(Type.SET_NAME, m.group(1).trim(), "city");
        m = SET_NAME.matcher(t);
        if (m.matches()) return new VoiceCommand(Type.SET_NAME, m.group(1).trim());
        m = SPEED.matcher(t);
        if (m.matches()) return new VoiceCommand(Type.SPEECH_SPEED, m.group(1).startsWith("fast") ? "faster" : m.group(1).startsWith("slow") ? "slower" : "normal");
        m = WA_CALL.matcher(t);
        if (m.matches()) {
            if (m.group(2) != null) return new VoiceCommand(Type.WHATSAPP_CALL, m.group(2).trim(), m.group(1) != null && m.group(1).startsWith("video") ? "video" : "voice");
            if (m.group(4) != null) return new VoiceCommand(Type.WHATSAPP_CALL, m.group(4).trim(), m.group(3).equals("video") ? "video" : "voice");
            return new VoiceCommand(Type.WHATSAPP_CALL, m.group(5).trim(), m.group(6) != null ? "video" : "voice");
        }
        // Another day or on repeat ("tomorrow at 9", "every day at 8", "on Friday"): before the today-only patterns,
        // which would otherwise drop the "every day" and set a one-time alarm.
        String[] plan = Reminders.parse(t);
        if (plan != null) return new VoiceCommand(Type.REMINDER_PLAN, plan[0], plan[1]);
        if (REMINDER_LIST_P.matcher(t).matches()) return new VoiceCommand(Type.REMINDER_LIST, "");
        m = REMINDER_DELETE_P.matcher(t);
        if (m.matches()) return new VoiceCommand(Type.REMINDER_DELETE, (m.group(1) != null ? m.group(1) : m.group(2)).trim());
        m = REMIND_AT.matcher(t);
        if (m.matches()) { String c = clock(m.group(2), m.group(3), m.group(4)); if (c != null) return new VoiceCommand(Type.REMINDER, c, m.group(1).trim()); }
        m = REMIND_AT2.matcher(t);
        if (m.matches()) { String c = clock(m.group(1), m.group(2), m.group(3)); if (c != null) return new VoiceCommand(Type.REMINDER, c, m.group(4).trim()); }
        m = REMIND_IN.matcher(t);
        if (m.matches()) {
            if (m.group(1) != null) return new VoiceCommand(Type.REMINDER, "+" + seconds(m.group(2), m.group(3)), m.group(1).trim());
            return new VoiceCommand(Type.REMINDER, "+" + seconds(m.group(4), m.group(5)), m.group(6).trim());
        }
        if (READ_NOTES.matcher(t).matches()) return new VoiceCommand(Type.READ_NOTES, "");
        if (CLEAR_NOTES.matcher(t).matches()) return new VoiceCommand(Type.CLEAR_NOTES, "");
        m = NOTE.matcher(t);
        if (m.matches()) return new VoiceCommand(Type.NOTE, "", (m.group(1) != null ? m.group(1) : m.group(2)).trim());
        m = NAVIGATE.matcher(t);
        if (m.matches()) return new VoiceCommand(Type.NAVIGATE, (m.group(1) != null ? m.group(1) : m.group(2)).trim());
        m = WEATHER.matcher(t);
        if (m.matches()) { String city = m.group(1) != null ? m.group(1) : m.group(2); return new VoiceCommand(Type.WEATHER, city == null ? "" : city.trim()); }
        if (FEELS.matcher(t).matches()) return new VoiceCommand(Type.WEATHER, "");
        m = PHOTO.matcher(t);
        if (m.matches()) return new VoiceCommand(Type.PHOTO, m.group(1).equals("selfie") ? "selfie" : "photo");
        m = MESSAGES_FROM_P.matcher(t);
        if (m.matches()) {
            String who = null;
            for (int g = 1; g <= m.groupCount(); g++) if (m.group(g) != null) { who = m.group(g).trim(); break; }
            if (who != null && !APP_SOURCE.matcher(who).matches() && who.split(" ").length <= 3 && !PRONOUN.matcher(who).matches())
                return new VoiceCommand(Type.MESSAGES_FROM, who.replaceFirst("^(?:the|my)\\s+", "").replaceFirst("\\s+(?:today|now)$", ""));
        }
        m = READ_NOTIFS.matcher(t);
        if (m.matches()) return new VoiceCommand(Type.READ_NOTIFICATIONS, m.group(1) != null ? m.group(1).replace("whats app", "whatsapp") : m.group(2) != null ? m.group(2) : "");
        if (ANSWER.matcher(t).matches()) return new VoiceCommand(Type.CALL_CONTROL, "answer");
        if (REJECT.matcher(t).matches()) return new VoiceCommand(Type.CALL_CONTROL, "reject");
        if (END_CALL.matcher(t).matches()) return new VoiceCommand(Type.CALL_CONTROL, "end");
        if (TIME.matcher(t).matches()) return new VoiceCommand(Type.TIME, "");
        if (DATE.matcher(t).matches()) return new VoiceCommand(Type.DATE, "");
        m = VOLUME.matcher(t);
        if (m.matches()) {
            String v = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3);
            String a = v.matches("up|louder|higher|increase|raise|on") ? "up" : v.matches("down|lower|decrease|reduce|quieter") ? "down"
                    : v.matches("max|full|maximum") ? "max" : v.equals("unmute") ? "unmute" : "mute";
            return new VoiceCommand(Type.VOLUME, a);
        }
        m = TORCH.matcher(t);
        if (m.matches()) return new VoiceCommand(Type.TORCH, m.group(1) != null ? m.group(1) : m.group(2));
        m = ALARM.matcher(t);
        if (m.matches()) {
            int h = Integer.parseInt(m.group(1)), min = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
            String ap = m.group(3) == null ? "" : m.group(3);
            if (ap.startsWith("p") || ap.contains("evening") || ap.contains("night")) { if (h < 12) h += 12; }
            else if (ap.startsWith("a") || ap.contains("morning")) { if (h == 12) h = 0; }
            if (h > 23 || min > 59) return null;
            return new VoiceCommand(Type.ALARM, String.format(Locale.ROOT, "%02d:%02d", h, min));
        }
        m = TIMER.matcher(t);
        if (m.matches()) {
            int n = Integer.parseInt(m.group(1) != null ? m.group(1) : m.group(3));
            String u = m.group(2) != null ? m.group(2) : m.group(4);
            int secs = u.startsWith("h") ? n * 3600 : u.startsWith("m") ? n * 60 : n;
            return new VoiceCommand(Type.TIMER, String.valueOf(secs));
        }
        m = SETTINGS.matcher(t);
        if (m.matches()) return new VoiceCommand(Type.SETTINGS, (m.group(1) != null ? m.group(1) : m.group(2)).replace("wi-fi", "wifi").replace("wi fi", "wifi"));
        if (BATTERY.matcher(t).matches()) return new VoiceCommand(Type.BATTERY, "");
        m = ASK_APP.matcher(t);
        if (m.matches()) return new VoiceCommand(Type.ASK_APP, m.group(1).equals("cloud") ? "claude" : m.group(1), m.group(2).trim());
        if (HOME.matcher(t).matches()) return new VoiceCommand(Type.HOME, "");
        if (RECENTS.matcher(t).matches()) return new VoiceCommand(Type.RECENTS, "");
        if (NOTIFS.matcher(t).matches()) return new VoiceCommand(Type.NOTIFICATIONS, "");
        if (READ.matcher(t).matches()) return new VoiceCommand(Type.READ_SCREEN, "");
        m = TYPE.matcher(t);
        if (m.matches()) return new VoiceCommand(Type.TYPE, "", m.group(1).trim());
        m = TAP.matcher(t);
        if (m.matches()) return new VoiceCommand(Type.TAP, m.group(1).trim());
        m = CALL.matcher(t);
        if (m.matches() && !m.group(1).matches("(?:me|back|later)")) return new VoiceCommand(Type.CALL, m.group(1).trim());
        // Last: questions about what the owner told Jarvis (every built-in command above wins).
        m = RECALL_P.matcher(t);
        if (m.matches()) {
            for (int g = 1; g <= m.groupCount(); g++) if (m.group(g) != null) return new VoiceCommand(Type.RECALL, m.group(g).trim());
        }
        return null;
    }

    /** "second" -> 2; missing or "this/top" -> 1. */
    static int ordinal(String o) {
        if (o == null) return 1;
        switch (o) {
            case "second": case "2nd": case "two": case "2": return 2;
            case "third": case "3rd": case "three": case "3": return 3;
            case "fourth": case "4th": case "four": case "4": return 4;
            case "fifth": case "5th": case "five": case "5": return 5;
            case "sixth": case "6th": case "six": case "6": return 6;
            default: return 1;
        }
    }

    static VoiceCommand search(String app, String query) {
        return new VoiceCommand(Type.SEARCH, app.trim(), query.trim());
    }

    /** A WhatsApp message to someone (used for replies). */
    static VoiceCommand message(String who, String what) { return send(who, what); }

    // ---------- replies: "reply saying I'm coming", "tell him I'll be late" (to whoever Jarvis just read or messaged) ----------
    private static final Pattern REPLY_P = Pattern.compile("^(?:reply|respond|write back|text back|message back)(?:\\s+(?:to\\s+)?(?:him|her|them|that|it|this))?(?:\\s*(?:saying|that|with|as|:))?(?:\\s+(.+))?$"
            + "|^(?:tell|message|text|send)\\s+(?:him|her|them)\\s+(?:that\\s+|saying\\s+)?(.+)$");
    private static final Pattern REPLY_TO_P = Pattern.compile("^reply\\s+to\\s+(.+?)\\s+(?:saying|that|with|as)\\s+(.+)$");

    static VoiceCommand reply(String t) {
        Matcher m = REPLY_TO_P.matcher(t);
        if (m.matches() && !PRONOUN.matcher(m.group(1)).matches()) return send(m.group(1), m.group(2));
        m = REPLY_P.matcher(t);
        if (!m.matches()) return null;
        String text = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : "";
        return new VoiceCommand(Type.REPLY, "", text.trim());
    }

    private static VoiceCommand send(String who, String what) {
        who = who.trim().replaceFirst("\\s+(?:on|in)\\s+whatsapp$", "");
        return new VoiceCommand(Type.SEND_MESSAGE, who, what == null ? "" : what.trim());
    }

    private static final Pattern HHMM = Pattern.compile("([01]?\\d|2[0-3]):([0-5]\\d)");
    private static final Pattern SETTING_PAGES = Pattern.compile("wifi|bluetooth|mobile data|data|hotspot|location|gps|display|brightness|sound|battery|apps|storage|security|date and time|airplane mode|flight mode");

    /**
     * Turns the brain's (Gemini's) choice into a command, checking every field. Returns null for
     * an unknown action or a bad value, so the brain can only pick actions Jarvis already allows.
     * UNKNOWN from the brain is also refused (null): the caller speaks the brain's answer instead.
     */
    public static VoiceCommand fromBrain(String action, String target, String message) {
        if (action == null) return null;
        Type type;
        try { type = Type.valueOf(action.trim().toUpperCase(Locale.ROOT)); } catch (IllegalArgumentException e) { return null; }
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
                return m.isEmpty() ? null : new VoiceCommand(type, "", m);
            case SCROLL:
                return tl.equals("up") || tl.equals("down") ? new VoiceCommand(type, tl) : tl.isEmpty() ? new VoiceCommand(type, "down") : null;
            case PLAY_ITEM: {
                int n = number(tl);
                return n >= 1 && n <= 6 ? new VoiceCommand(type, String.valueOf(n), m.toLowerCase(Locale.ROOT).matches("[a-z]{2,12}") ? m.toLowerCase(Locale.ROOT) : "") : null;
            }
            case MEDIA:
                return tl.matches("play|pause|next|previous|forward|rewind") ? new VoiceCommand(type, tl) : null;
            case WORLD_TIME:
                return tl.isEmpty() || WorldClock.zone(tl) == null ? null : new VoiceCommand(type, tl);
            case INFO:
                return tl.equals("storage") ? new VoiceCommand(type, tl) : null;
            case EMAIL: case CAL_ADD: case RIDE:
                return new VoiceCommand(type, tl, m);
            case MAP_SEARCH:
                return tl.isEmpty() ? null : new VoiceCommand(type, tl);
            case NEWS:
                return new VoiceCommand(type, tl);
            case OPEN_SCREEN:
                return tl.matches("recorder|screen_record|wallpaper|sound|font|qr|gallery") ? new VoiceCommand(type, tl) : null;
            case CONNECT:
                return tl.matches("wifi|bluetooth") && !m.isEmpty() ? new VoiceCommand(type, tl, m) : null;
            case CALL_CONTROL:
                return tl.matches("answer|reject|end") ? new VoiceCommand(type, tl) : null;
            case VOLUME:
                return tl.matches("up|down|mute|unmute|max") ? new VoiceCommand(type, tl) : null;
            case TORCH:
                return tl.matches("on|off") ? new VoiceCommand(type, tl) : null;
            case SETTINGS:
                tl = tl.replace("wi-fi", "wifi").replace("wi fi", "wifi");
                return SETTING_PAGES.matcher(tl).matches() ? new VoiceCommand(type, tl) : null;
            case ALARM: {
                String c = hhmm(tl);
                return c == null ? null : new VoiceCommand(type, c);
            }
            case TIMER: {
                int s = number(tl);
                return s >= 1 && s <= 86400 ? new VoiceCommand(type, String.valueOf(s)) : null;
            }
            case REMINDER: {
                if (m.isEmpty()) return null;
                if (tl.startsWith("+")) { int s = number(tl.substring(1)); return s >= 1 && s <= 86400 ? new VoiceCommand(type, "+" + s, m) : null; }
                String c = hhmm(tl);
                return c == null ? null : new VoiceCommand(type, c, m);
            }
            case PHOTO:
                return new VoiceCommand(type, tl.equals("selfie") ? "selfie" : "photo");
            case CALENDAR:
                return new VoiceCommand(type, tl.equals("tomorrow") ? "tomorrow" : "today");
            case CHANGE_VOICE:
                return new VoiceCommand(type, tl.equals("default") ? "default" : "next");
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
                return m.isEmpty() || AgentRules.looksSecret(m) ? null : new VoiceCommand(type, tl, m);
            case SCREEN_CMD:
                return tl.matches("enter:[a-z]+|scroll_top|scroll_bottom|scroll_left|scroll_right|zoom_in|zoom_out|hide_keyboard|refresh|(?:long|double):[^:]{0,40}|(?:find|findtap|paste):[^:]{1,40}|dismiss|which_app|app_info|uninstall|wa_number|open_link|read_all|save_number(?::[^:]{1,30})?") ? new VoiceCommand(type, tl) : null;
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
                int sec = number(tl);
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
                if (tl.equals("off")) return new VoiceCommand(type, "off");
                String c = hhmm(tl);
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
            case READ_NOTIFICATIONS: case WEATHER:
                return new VoiceCommand(type, t);
            case BACK: case HOME: case RECENTS: case NOTIFICATIONS: case READ_SCREEN: case TIME: case DATE: case BATTERY:
            case READ_NOTES: case CLEAR_NOTES: case HELP: case STOP_LISTENING: case END_SESSION: case CANCEL: case REPEAT: case SCREENSHOT: case LOCK:
            case BRIEFING: case NEXT_ALARM: case MISSED_CALLS: case CALL_BACK: case READ_MEMORY:
                return new VoiceCommand(type, "");
            default:
                return null;
        }
    }

    /** Actions that read out or change private things: refused while a secure lock screen is showing. */
    public static boolean isPrivate(Type t) {
        switch (t) {
            case READ_NOTIFICATIONS: case READ_NOTES: case CLEAR_NOTES: case READ_SCREEN: case TAP: case TYPE: case SET_NAME: case SCREENSHOT:
            case BRIEFING: case CALENDAR: case MISSED_CALLS: case CALL_BACK: case REMEMBER: case FORGET: case READ_MEMORY: case SCREEN_TASK:
            case LEARNED: case RESET_LEARNING: case TEACH: case CORRECT: case ROUTINE_SAVE: case ROUTINE_LIST: case ROUTINE_DELETE:
            case AUTOMATION_SAVE: case AUTOMATION_LIST: case AUTOMATION_DELETE:
            case EXPENSE_ADD: case EXPENSE_TOTAL: case EXPENSE_UNDO: case RECALL: case LIST_READ: case LIST_REMOVE: case LIST_CLEAR: case REMINDER_LIST: case REMINDER_DELETE: case MESSAGES_FROM: case NOTE_FIND: case SCREEN_LOOK: case COPY_TEXT: case OPEN_CHAT: case SHARE_SCREEN: case OPEN_NOTIF: case EMAIL: case CAL_ADD: case CONNECT: case SHARE_LINK:
                return true;
            default:
                return false;
        }
    }

    private static int number(String s) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return -1; }
    }

    private static String hhmm(String s) {
        Matcher m = HHMM.matcher(s.trim());
        return m.matches() ? String.format(Locale.ROOT, "%02d:%02d", Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2))) : null;
    }
}
