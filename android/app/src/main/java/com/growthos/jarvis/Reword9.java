package com.growthos.jarvis;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ninth look at a sentence, for an ordinary day said the way the owner says it (found with {@code EverydayVoiceProbeTest}):
 * <ul>
 * <li>Calendar questions: "what's my first meeting today", "show my next meeting", "meri pehli meeting kab hai" read the
 * next event; "what meetings do i have today", "do i have a meeting at 3", "is my evening free" read the day.
 * "good morning jarvis, what's the weather and my first meeting" and "read my morning briefing" are the briefing.</li>
 * <li>Joining: "join my next meeting", "join the zoom call", "agli meeting join karo" hand the job to the screen agent,
 * whose tap on Join asks first.</li>
 * <li>Mail: "reply to the last email saying I'll call back" is a reply in Gmail done by the screen agent (Send asks
 * first), never a WhatsApp message to someone called "the last email"; "red my last email" is "read".</li>
 * <li>A message's spoken marks: "tell rahul ok thumbs up" sends "ok 👍", "are you coming question mark" sends "are you
 * coming?". Every other word stays exactly as said.</li>
 * <li>Travel: "how much time to reach home", "eta to office", "how long is the drive to mysore" read the route;
 * "get me an uber home" opens the cab app; "office ka rasta dikhao toll avoid karke" avoids tolls.</li>
 * <li>Media: "play the next episode", "agla episode chalao", "play the last song again".</li>
 * <li>Calls: "re dial", "dial the last number again", "call back rahul", "who was the last missed call".</li>
 * <li>Reminders tied to a place ("on the way home", "at the office", "ghar pahunch ke"): Jarvis says plainly that it
 * doesn't use the location and offers a time, instead of setting a wrong time.</li>
 * <li>Phone state slips: "how much storage is lift", "what's my data uses", "kitna data use hua aaj", "wether today".</li>
 * </ul>
 * Pure Java.
 */
final class Reword9 {
    private Reword9() { }

    /** Set while a reworded sentence is read, so a rewording is never reworded again. */
    private static final ThreadLocal<Boolean> BUSY = ThreadLocal.withInitial(() -> false);

    private static final Pattern TAIL = Pattern.compile("\\s+(?:please|pls|na|naa|yaar|jaldi|jarvis|boss|for me)$");

    // ---------- help with a job ----------
    private static final Pattern HELP_ME = Pattern.compile("^(?:please\\s+)?help me(?:\\s+to)?\\s+(?!with\\b|out\\b|understand\\b|decide\\b|choose\\b)(.+)$");
    private static final Pattern HELP_HI = Pattern.compile("^(?:mujhe\\s+)?(?:madad|help)\\s+(?:karo|kar do|kijiye)\\s+(.+?)\\s+(?:ko\\s+)?(call|phone|message)\\s+(?:karne|bhejne)\\s+(?:mein|me|main)$");

    // ---------- calendar ----------
    private static final String KIND = "(meeting|appointment|event|call|class|interview)";
    private static final Pattern FIRST = Pattern.compile("^(?:what(?:'s|s| is)|when(?:'s|s| is)|what time is|show(?: me)?|open|tell me|read)\\s+(?:me\\s+)?(?:my|the)\\s+(first|next|upcoming)\\s+"
            + KIND + "(?:\\s+(?:for\\s+)?(today|tomorrow))?$");
    private static final Pattern FIRST_HI = Pattern.compile("^(?:(?:aaj|kal)\\s+)?(?:meri|mera|aaj ki|kal ki)?\\s*(?:pehli|pahli|pehla|first|agli|next)\\s+(?:meeting|appointment|call)\\s+(?:kab|kitne baje|kis time)\\s+hai$");
    private static final String WHEN = "(?:\\s+(today|tomorrow|this morning|this afternoon|this evening|tonight|after lunch|before lunch|in the (?:morning|afternoon|evening)|later(?: today)?"
            + "|at \\d{1,2}(?:[:.]\\d{2})?(?: ?[ap]m)?(?: today| tomorrow)?|tomorrow (?:morning|afternoon|evening)))?";
    private static final Pattern DAY = Pattern.compile("^(?:what|which|how many)\\s+(?:meetings|appointments|events|calls)\\s+(?:do i have|have i got|are there|i have|are on my calendar)" + WHEN + "$"
            + "|^(?:do i have|have i got|is there|are there|i have)\\s+(?:a|an|any)\\s+(?:meetings?|appointments?|events?)" + WHEN + "$"
            + "|^(?:am i (?:free|busy)|is my (?:morning|afternoon|evening|day|calendar|schedule) (?:free|busy|clear|empty|packed))" + WHEN + "$");
    private static final Pattern DAY_HI = Pattern.compile("^(aaj|kal)\\s+(?:meri\\s+)?(?:kitni|kaun si|konsi|kya)\\s+(?:meetings?|appointments?)\\s+(?:hain|hai)$|^(aaj|kal)\\s+ki\\s+meetings?\\s+(?:batao|bata do|sunao)$");
    private static final Pattern BRIEF = Pattern.compile("^(?:read|play|start|give|tell)(?: me| out)?\\s+(?:my|the|today's|todays)\\s+(?:morning\\s+|daily\\s+)?(?:briefing|brief|summary)$");
    private static final Pattern MORNING = Pattern.compile("^good morning\\b(?!.*\\b(?:message|tell|send|wish|text|whatsapp|to)\\b).*\\b(?:weather|meeting|meetings|calendar|schedule|first meeting|my day)\\b.*$");

    // ---------- joining a meeting ----------
    private static final String MEET_APP = "(zoom|google meet|meet|teams|microsoft teams|webex)";
    private static final Pattern JOIN = Pattern.compile("^(?:join|start|connect to|attend|get me into|take me to)\\s+(?:my|the|our)\\s+(?:(?:next|upcoming|current|ongoing|first)\\s+)?(?:" + MEET_APP + "\\s+)?"
            + "(?:meeting|call|class|standup|stand up|session)$|^(?:join|open)\\s+(?:the|my)\\s+" + MEET_APP + "$");
    private static final Pattern JOIN_HI = Pattern.compile("^(?:(?:meri|agli|next|abhi wali|wali)\\s+)*(?:" + MEET_APP + "\\s+)?(?:meeting|call)\\s+(?:join|start)\\s+(?:karo|kar do|kardo|karwa do)$");

    // ---------- mail ----------
    private static final Pattern MAIL_REPLY = Pattern.compile("^reply\\s+(?:to\\s+)?(?:the|this|that|my)\\s+(?:(?:last|latest|newest|recent|new)\\s+)?(?:e-?mail|mail)(?:\\s+from\\s+(.+?))?"
            + "\\s+(?:saying|and say|and tell (?:him|her|them)|that|with)\\s+(.+)$");
    private static final Pattern READ_REPLY = Pattern.compile("^(?:read|open)\\s+(?:me\\s+)?(?:my|the)\\s+(?:last|latest|newest|new)\\s+(?:e-?mail|mail)\\s+and\\s+(?:then\\s+)?reply(?:\\s+to it)?\\s+(?:saying|with|that)\\s+(.+)$");
    private static final Pattern RED = Pattern.compile("^(?:red|reed|rid|raid|reid)\\s+((?:me\\s+)?(?:my|the)\\s+.*\\b(?:e-?mails?|mails?|messages?|notifications?))$");
    private static final Pattern MAIL_HI = Pattern.compile("^(?:last|latest|aakhri|akhri|naya|nayi|new)\\s+(?:e-?mail|mail)\\s+(?:padh ke sunao|padhke sunao|padho|padh do|sunao|read karo|padh kar sunao)$");

    // ---------- travel ----------
    private static final String NOT_PLACE = "(?!(?:finish|complete|charge|download|boil|cook|learn|make|do|get|be|become|recover|heal|install|update|digest|lose|build|fix|bake|grow|dry|load)\\b)";
    private static final Pattern ETA = Pattern.compile("^(?:how much time|how long|how many minutes)\\s+(?:(?:will|does|would) it take(?: me)?\\s+|it will take(?: me)?\\s+|it takes(?: me)?\\s+)?(?:to reach|to get to|to go to|to drive to|to travel to)\\s+(?:the\\s+)?(.+?)(?:\\s+from here)?$"
            + "|^(?:how much time|how long|how many minutes)\\s+(?:(?:will|does|would) it take(?: me)?|is the (?:drive|ride|journey|trip))\\s+(?:to|till)\\s+" + NOT_PLACE + "(?:the\\s+)?(.+?)(?:\\s+from here)?$"
            + "|^(?:what(?:'s|s| is)\\s+(?:the|my)\\s+)?eta\\s+(?:to|for|till)\\s+(?:the\\s+)?(.+)$");
    private static final Pattern CAB = Pattern.compile("^(?:get|call|book)\\s+(?:me\\s+)?(?:an?\\s+)?(uber|ola|rapido)\\s+(home|office|work|back home)$");
    private static final Pattern ROUTE_HI = Pattern.compile("^(.+?)\\s+(?:ka|ke|ki)\\s+(?:rasta|raasta|route|directions?)\\s+(?:dikhao|batao|dikha do|chalu karo)\\s+(?:toll|tolls)\\s+(?:avoid|chhod|chhodke|chod)\\s*(?:karke|kar ke|ke)?$");

    // ---------- media ----------
    private static final Pattern EPISODE = Pattern.compile("^(?:play\\s+|go to\\s+|skip to\\s+|start\\s+)?(?:the\\s+)?(next|previous|prev|last)\\s+(?:episode|ep|chapter|part)$"
            + "|^(agla|agli|next|pichla|pichhla|pichli|previous)\\s+(?:episode|part)\\s+(?:chalao|lagao|play karo|chala do|laga do)$|^play\\s+the\\s+(?:last|previous)\\s+(?:song|track)\\s+again$");

    // ---------- calls ----------
    private static final Pattern REDIAL = Pattern.compile("^re[- ]dial(?:\\s+(?:the\\s+)?(?:last|previous)\\s+(?:number|call|caller))?(?:\\s+again)?$"
            + "|^(?:last|pichli|pichhli)\\s+missed call\\s+(?:pe|par|ko)\\s+(?:call|phone)\\s+(?:karo|kar do|lagao|milao)$");
    private static final Pattern LAST_NUMBER = Pattern.compile("(?:the\\s+)?(?:last number|number that just called|person who just called|last caller|number who just called)(?:\\s+again)?");
    private static final Pattern WHO_LAST = Pattern.compile("^who\\s+(?:was|is)\\s+(?:the|my)\\s+last\\s+(?:missed\\s+)?call(?:er)?$");

    // ---------- reminders tied to a place ----------
    private static final String SPOT = "(?:the\\s+|my\\s+)?(office|home|station|gym|market|shop|airport|school|college|hospital|mall)";
    private static final Pattern PLACE = Pattern.compile("^remind me\\s+(?:to\\s+)?(.+?)\\s+(?:on the way|on my way)\\s+(?:home|back home|back|to (?:the\\s+)?(?:office|work))$"
            + "|^remind me\\s+(?:at|in)\\s+" + SPOT + "\\s+to\\s+(.+)$"
            + "|^remind me\\s+(?:to\\s+)?(.+?)\\s+(?:after|when i leave|once i leave|as soon as i leave)\\s+(?:the\\s+)?(?:office|work)$");
    private static final Pattern PLACE_HI = Pattern.compile("^(?:ghar|office|dukaan|station)\\s+(?:pahunch ke|pahuch ke|pahunchke|pahuchke|pahunchte hi|pahunch|jaake|ja ke)\\s+(.+?)\\s+(?:ki\\s+|ka\\s+)?yaad\\s+(?:dilana|dila dena|dilaana|dila do)$");

    // ---------- phone state ----------
    private static final Pattern LIFT = Pattern.compile("^(.*\\b(?:storage|space|memory|data|battery|balance))\\s+(?:is\\s+)?(?:lift|loft|lefts|laughed)$");
    private static final Pattern DATA_USES = Pattern.compile("^(?:what(?:'s|s| is)\\s+)?(?:my\\s+)?(?:mobile\\s+)?data\\s+(?:uses|use|used|usages)(?:\\s+(today|this month))?$");
    private static final Pattern DATA_HI = Pattern.compile("^(?:aaj\\s+)?kitna\\s+(?:mobile\\s+|internet\\s+)?data\\s+(?:use|kharch|khatam)\\s+(?:hua|ho gaya|hua hai)(?:\\s+(aaj|is mahine|iss mahine|this month))?$");
    private static final Pattern WETHER = Pattern.compile("^(?:wether|wheather|weathar|wedder|whether)(\\s+(?:today|tomorrow|now|forecast|report|update|in\\s+[a-z]+(?:\\s+[a-z]+)?)(?:\\s+(?:today|tomorrow|in\\s+[a-z]+))?)$");
    private static final Pattern REMINDERS = Pattern.compile("^(?:what are|show|read|list|tell me)\\s+(?:all\\s+)?my\\s+reminders\\s+(?:for\\s+)?(?:today|tomorrow|this week)$");

    // ---------- a message's spoken marks ----------
    private static final Pattern MARK_END = Pattern.compile("^(.*\\S)\\s+(question mark|exclamation mark|exclamation point|full stop)$");
    /** "a full stop", "the question mark": the words of the message, not a mark to write. */
    private static final Pattern NOT_A_MARK = Pattern.compile("\\b(?:a|the|big|no|any|this|that)$");
    private static final Pattern EMOJI_END = Pattern.compile("^(.*?)\\s+(emoji|emojis|sign)$");
    /** "a heart sign", "the ok sign" is a hand sign the message talks about; "it's a cool sign" is no emoji at all. */
    private static final Pattern SIGN_NAME = Pattern.compile("heart|ok|okay|ok hand|thumbs up|namaste|folded hands");
    private static final Pattern ARTICLE_END = Pattern.compile("(?:^|\\s)(?:a|an|the|this|that|any|no|big)$");
    /** "call smiley", "i'm meeting smiley": Smiley is a person there, not 😊. */
    private static final Pattern NAME_BEFORE = Pattern.compile("(?:^|\\s)(?:to|with|and|for|from|call|meet|meeting|met|ask|tell|invite|text|message|is|was|at|by|of|see|saw|bring|pick up|dear)$");
    private static final Pattern WITH_A = Pattern.compile("\\s*\\b(?:with\\s+)?(?:a|an)$");
    private static final Pattern PLAIN_END = Pattern.compile("^(.*?)\\s*\\b(thumbs up|smiley face|smiley|party popper)$");
    private static final Pattern WITH_EMOJI = Pattern.compile("\\swith\\s+(?:a|an|the)\\s+((?:[a-z]+\\s+)?[a-z]+)\\s+emojis?$");
    private static final Pattern HONORIFIC = Pattern.compile("(?:bhai|bhaiya|ji|didi|sir|madam|aunty|uncle|di|da)");

    /** What {@link VoiceCommand#parse} made of {@code text} ({@code c}), made better when a wording above was read wrongly. */
    static VoiceCommand fix(String text, VoiceCommand c) {
        if (c == null || text == null || BUSY.get()) return c;
        String t = VoicePatterns.stripRepeated(VoicePatterns.WAKE_START.matcher(HeardCleanup.tidy(text)).replaceFirst(""), VoiceCommand.POLITE_START);
        // A mail reply types the owner's words as said: "saying yes please" keeps its "please" (only Jarvis's name goes).
        String words = t.replaceFirst("\\s+(?:jarvis|kalki)$", "").trim();
        t = TAIL.matcher(t).replaceFirst("").trim();
        if (t.isEmpty()) return c;
        BUSY.set(true);
        try {
            VoiceCommand v = better(t, words, c);
            return v == null ? c : v;
        } finally {
            BUSY.set(false);
        }
    }

    private static VoiceCommand better(String t, String words, VoiceCommand c) {
        VoiceCommand.Type type = c.type;
        // "help me search shoes on amazon" was a search in an app called "help me"; "help me find a cafe" looked for
        // "help me find a cafe" on the map: the words "help me" ended up in the command. Do the job, or leave it to the AI.
        if (type != VoiceCommand.Type.HELP && type != VoiceCommand.Type.UNKNOWN && HELP_ME.matcher(t).matches()
                && ((c.target + " " + c.message).toLowerCase(java.util.Locale.ROOT).matches("(?:.*\\s)?help me\\b.*"))) {
            VoiceCommand job = helpWith(t);
            return job != null ? job : new VoiceCommand(VoiceCommand.Type.UNKNOWN, t);
        }
        if (type == VoiceCommand.Type.SEND_MESSAGE || type == VoiceCommand.Type.SMS || type == VoiceCommand.Type.REPLY || type == VoiceCommand.Type.SEND_LATER) {
            VoiceCommand mail = mailReply(words);
            if (mail != null) return mail;
            return marks(t, c);
        }
        if (type == VoiceCommand.Type.CALL) {
            String who = c.target.trim();
            if (LAST_NUMBER.matcher(who).matches()) return new VoiceCommand(VoiceCommand.Type.CALL_BACK, "");
            if (who.startsWith("back ") && who.length() > 6 && !who.startsWith("back the ")) return new VoiceCommand(VoiceCommand.Type.CALL, who.substring(5).trim());
            return null;
        }
        if (type == VoiceCommand.Type.SCREEN_TASK) { // read again with the ending kept: "reply saying yes please" types "yes please"
            Matcher r = READ_REPLY.matcher(words);
            return r.matches() ? readReply(r.group(1)) : null;
        }
        switch (type) {
            case UNKNOWN: case RECALL: case OPEN_APP: case SEARCH:
                break;
            default:
                return null;
        }
        Matcher m;
        if ((m = FIRST.matcher(t)).matches()) {
            if ("first".equals(m.group(1)) && "tomorrow".equals(m.group(3))) return new VoiceCommand(VoiceCommand.Type.CALENDAR, "tomorrow");
            return as("when is my next " + m.group(2), VoiceCommand.Type.CALENDAR);
        }
        if (FIRST_HI.matcher(t).matches()) return as("when is my next meeting", VoiceCommand.Type.CALENDAR);
        if ((m = DAY.matcher(t)).matches() || (m = DAY_HI.matcher(t)).matches()) return new VoiceCommand(VoiceCommand.Type.CALENDAR, t.contains("tomorrow") || t.startsWith("kal ") ? "tomorrow" : "today");
        if ((m = JOIN.matcher(t)).matches() || (m = JOIN_HI.matcher(t)).matches()) return join(m.group(1) != null ? m.group(1) : m.groupCount() > 1 ? m.group(2) : null);
        if ((m = READ_REPLY.matcher(words)).matches()) return readReply(m.group(1)); // a reply right after reading a mail is a mail reply, not a WhatsApp message
        if ((m = MAIL_HI.matcher(t)).matches()) return as("read my latest email", VoiceCommand.Type.MAIL);
        if ((m = RED.matcher(t)).matches()) return as("read " + m.group(1), null);
        if ((m = ETA.matcher(t)).matches()) {
            String place = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3);
            if (place.matches("(?:it|there|that|this|here|me)")) return null;
            return new VoiceCommand(VoiceCommand.Type.MAP_SEARCH, "dir:" + place.trim());
        }
        if ((m = CAB.matcher(t)).matches()) return as("book an " + m.group(1) + " to " + m.group(2).replaceFirst("^back ", ""), VoiceCommand.Type.RIDE);
        if ((m = ROUTE_HI.matcher(t)).matches()) return as("navigate to " + m.group(1) + " avoiding tolls", VoiceCommand.Type.NAVIGATE);
        if (c.type == VoiceCommand.Type.UNKNOWN) {
            VoiceCommand job = helpWith(t);
            if (job != null) return job;
        }
        if (c.type == VoiceCommand.Type.UNKNOWN || c.type == VoiceCommand.Type.OPEN_APP) {
            if (BRIEF.matcher(t).matches() || MORNING.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.BRIEFING, "");
            if ((m = EPISODE.matcher(t)).matches()) {
                String w = m.group(1) != null ? m.group(1) : m.group(2);
                boolean next = w != null && w.matches("next|agla|agli");
                return new VoiceCommand(VoiceCommand.Type.MEDIA, next ? "next" : "previous");
            }
            if (REDIAL.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.CALL_BACK, "");
            if (WHO_LAST.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.MISSED_CALLS, "");
            if ((m = PLACE.matcher(t)).matches()) {
                String task = m.group(1) != null ? m.group(1) : m.group(3) != null ? m.group(3) : m.group(4);
                return new VoiceCommand(VoiceCommand.Type.INFO, "moto14:place", task.trim());
            }
            if ((m = PLACE_HI.matcher(t)).matches()) return new VoiceCommand(VoiceCommand.Type.INFO, "moto14:place", m.group(1).trim());
            if ((m = LIFT.matcher(t)).matches()) return as(m.group(1) + " left", null);
            if ((m = DATA_HI.matcher(t)).matches()) return as("how much data have i used " + (m.group(1) != null && m.group(1).contains("mahine") || "this month".equals(m.group(1)) ? "this month" : "today"), VoiceCommand.Type.INFO);
            if ((m = WETHER.matcher(t)).matches()) return as("weather" + m.group(1), VoiceCommand.Type.WEATHER);
        }
        if ((m = DATA_USES.matcher(t)).matches()) return as("what's my data usage" + (m.group(1) == null ? "" : " " + m.group(1)), VoiceCommand.Type.INFO);
        if (REMINDERS.matcher(t).matches()) return as("what are my reminders", VoiceCommand.Type.REMINDER_LIST);
        return null;
    }

    /**
     * "help me call mom", "help me write a message to rahul", "madad karo mummy ko call karne mein": the job itself (which
     * still asks first where it always does), never the short help or a sentence nobody understood.
     */
    static VoiceCommand helpWith(String t) {
        Matcher m = HELP_HI.matcher(t);
        if (m.matches()) return as(m.group(1).trim() + " ko " + m.group(2) + (m.group(2).equals("message") ? " bhejo" : " karo"), null);
        if (!(m = HELP_ME.matcher(t)).matches()) return null;
        String job = m.group(1).trim();
        VoiceCommand v = as(job, null);
        if (v == null) return null;
        switch (v.type) {
            case HELP: case RECALL: return null;
            case SEARCH: return job.matches("search\\b.*") && !(v.target + " " + v.message).contains("help me") ? v : null; // "help me search shoes on amazon"
            case OPEN_APP: return job.matches("(?:open|launch|start)\\b.*") ? v : null; // "help me out" is not an app called "out"
            default: return v;
        }
    }

    /** "join my next meeting", "join the zoom call": the screen agent opens the meeting; its tap on Join asks first. */
    private static VoiceCommand join(String app) {
        String goal = app == null || app.isEmpty()
                ? "open my next meeting in the calendar app and tap its join link to join the meeting"
                : "open " + (app.equals("meet") ? "google meet" : app) + " and join my next meeting";
        return new VoiceCommand(VoiceCommand.Type.SCREEN_TASK, "", goal);
    }

    /** "read my last email and reply saying ok": read it out, then a Gmail reply by the screen agent (its tap on Send asks first). */
    private static VoiceCommand readReply(String said) {
        return new VoiceCommand(VoiceCommand.Type.SCREEN_TASK, "", "open gmail, open the latest email and read it to me, then tap reply, type \"" + said.trim() + "\" and send it");
    }

    /** "reply to the last email saying I'll call back": a Gmail reply by the screen agent (its tap on Send asks first). */
    private static VoiceCommand mailReply(String t) {
        Matcher m = MAIL_REPLY.matcher(t);
        if (!m.matches() || m.group(2).trim().isEmpty()) return null;
        String from = m.group(1) == null ? "" : " from " + m.group(1).trim();
        return new VoiceCommand(VoiceCommand.Type.SCREEN_TASK, "",
                "open gmail, open the latest email" + from + ", tap reply, type \"" + m.group(2).trim() + "\" and send it");
    }

    /**
     * A message whose last words name a mark or an emoji: "ok thumbs up" is "ok 👍", "are you coming question mark" is
     * "are you coming?", "happy birthday with a cake emoji" is "happy birthday 🎂". Every other word stays as said.
     */
    static VoiceCommand marks(String t, VoiceCommand c) {
        String said = c.message == null ? "" : c.message.trim(), target = c.target;
        if (said.isEmpty()) return null;
        // "tell didi happy birthday with a cake emoji" was read as a person "didi happy birthday".
        Matcher w = WITH_EMOJI.matcher(t);
        if (w.find() && EmojiSend.emoji(w.group(1)) != null && c.type == VoiceCommand.Type.SEND_MESSAGE && said.equals(EmojiSend.emoji(w.group(1)))) {
            String[] words = target.trim().split("\\s+");
            int name = words.length > 1 && HONORIFIC.matcher(words[1]).matches() ? 2 : 1;
            if (words.length <= name) return null;
            StringBuilder who = new StringBuilder(), rest = new StringBuilder();
            for (int i = 0; i < words.length; i++) (i < name ? who : rest).append(i == 0 || i == name ? "" : " ").append(words[i]);
            return VoiceCommand.message(who.toString(), rest + " " + EmojiSend.emoji(w.group(1)));
        }
        String out = spoken(said);
        if (out.equals(said)) return null;
        return VoiceCommand.withMessage(c, out);
    }

    /** A message's last words that name a mark or an emoji, written as the mark ("are you coming question mark" is "are you coming?"). */
    static String spoken(String said) {
        if (said == null || said.isEmpty()) return said;
        String out = said;
        for (int i = 0; i < 3; i++) {
            String before = out;
            Matcher m = MARK_END.matcher(out);
            if (m.matches() && !NOT_A_MARK.matcher(m.group(1)).find()) { out = m.group(1) + (m.group(2).startsWith("question") ? "?" : m.group(2).startsWith("exclamation") ? "!" : "."); continue; }
            m = EMOJI_END.matcher(out);
            String named = m.matches() ? lastEmoji(m.group(1), m.group(2).equals("sign")) : null;
            if (named != null) { out = named; continue; }
            m = PLAIN_END.matcher(out);
            // "i saw a big smiley", "give me a thumbs up": the message talks about one, in words; "good night with a smiley" is 😊.
            boolean talkedAbout = m.matches() && ARTICLE_END.matcher(m.group(1)).find() && !m.group(1).matches("(?:.*\\s)?with\\s+(?:a|an)");
            if (m.matches() && !talkedAbout && !(m.group(2).equals("smiley") && NAME_BEFORE.matcher(m.group(1)).find())) {
                String rest = WITH_A.matcher(m.group(1)).replaceFirst("").trim();
                out = (rest.isEmpty() ? "" : rest + " ") + EmojiSend.emoji(m.group(2).replace(" face", ""));
                continue;
            }
            if (out.equals(before)) break;
        }
        if (out.matches("heart|dil")) out = "❤️";
        return out;
    }

    /** "ok thumbs up" gives "ok 👍" (the last one or two words name the emoji), or null. */
    private static String lastEmoji(String words, boolean sign) {
        String[] w = words.trim().split("\\s+");
        for (int n = Math.min(2, w.length); n >= 1; n--) {
            StringBuilder name = new StringBuilder(), rest = new StringBuilder();
            for (int i = 0; i < w.length; i++) (i < w.length - n ? rest : name).append(' ').append(w[i]);
            String e = EmojiSend.emoji(name.toString().trim().replaceFirst("\\s+face$", ""));
            if (e == null) continue;
            if (sign && (!SIGN_NAME.matcher(name.toString().trim()).matches()
                    || ARTICLE_END.matcher(rest.toString().trim()).find() && !rest.toString().trim().matches("(?:.*\\s)?with\\s+(?:a|an)"))) return null;
            String before = WITH_A.matcher(rest.toString().trim()).replaceFirst("").trim();
            return before.isEmpty() ? e : before + " " + e;
        }
        return null;
    }

    private static VoiceCommand as(String said, VoiceCommand.Type want) {
        VoiceCommand v = VoiceCommand.parse(said);
        if (v.type == VoiceCommand.Type.UNKNOWN || want != null && v.type != want) return null;
        return v;
    }
}
