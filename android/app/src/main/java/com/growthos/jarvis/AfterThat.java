package com.growthos.jarvis;

/**
 * Short words said right after something Jarvis did, which mean nothing alone or meant the wrong thing: "band karo" or
 * "off cheyyi" after the torch or wifi, "aur badhao" after the volume, "close" after opening an app, "cancel" after a
 * timer, "stop" after a song, "adi teesey" after an alarm, "send the same to priya" and "priya ko bhi bhejo" after a
 * message, "what about london" after a time, "and tomorrow" after the weather, "times 2" after a sum, "also eggs"
 * after a shopping list, "more" and "back up" after a scroll. Everything it returns runs as if said in full, so messages and deletions still ask first.
 * Pure Java; {@link Conversation} calls it before the other follow-ups.
 */
final class AfterThat {
    private AfterThat() { }

    /** How soon after the last action these words count: 2 minutes, or 30 s in conversation mode (it may be the TV). */
    static final long SOON_MS = 2 * 60_000L, QUIET_MS = 30_000L;

    private static final String DO = "(?:karo|kar do|kardo|kar de|chey|cheyi|cheyyi|chesey|cheseyi)";
    private static final Pattern OFF = Pattern.compile("^(?:band|off|bandh)\\s+" + DO + "$|^(?:aapu|aapey|aapeyi|aapeyyi|aapesey|aapeseyi|aarpu|aarpey|aarpeyi|aarpesey|bujha do|bujhao|off)$");
    private static final Pattern ON = Pattern.compile("^(?:chalu|on)\\s+" + DO + "$|^(?:veyyi|veyi|jalao|jala do|on)$");
    private static final Pattern MORE = Pattern.compile("^(?:aur|inka|thoda aur|inka konchem)\\s+(?:badhao|badha do|penchu|pencheyi|pencheyyi|zyada karo)$");
    private static final Pattern LESS = Pattern.compile("^(?:aur|inka|thoda aur|inka konchem)\\s+(?:kam|kam karo|kam kar do|ghatao|th?ag+in?c?h?(?:u|ey|eyi))$");
    private static final Pattern CLOSE = Pattern.compile("^(?:close|close it|close that|close " + DO + "|band " + DO + ")$");
    private static final Pattern TAKE_BACK = Pattern.compile("^(?:cancel|delete|remove)\\s+(?:it|that|this|(?:that|this|the)\\s+(?:alarm|timer|reminder))$"
            + "|^(?:adi|daanni|danni|woh|wo|usko|use)\\s+(?:teesey|teeseyi|theesey|hatao|hata do|cancel " + DO + ")$");
    private static final Pattern STOP = Pattern.compile("^(?:stop|stop it|cancel|ruko|roko|rok do|aapu|aapey|band " + DO + ")$");
    private static final Pattern PLAY = Pattern.compile("^(?:play|start)(?:\\s+(?:it|that|this|the\\s+(?:song|video)))?$|^(?:play\\s+" + DO + "|chalao|chala do|lagao|laga do|pettu|pettandi)$");
    private static final Pattern SAME_TO = Pattern.compile("^(?:(?:and\\s+)?send\\s+(?:the\\s+)?same(?:\\s+(?:thing|message))?|(?:and\\s+)?also)\\s+to\\s+(.+?)(?:\\s+(?:too|also|as well))?$"
            + "|^(.+?)\\s+(?:ko\\s+bhi|ki\\s+kuda|ku\\s+kuda)\\s+(?:same\\s+)?(?:message\\s+)?(?:bhejo|bhej do|pampu|pampinchu|pettu|send " + DO + ")$");
    private static final Pattern PLACE = Pattern.compile("^(?:and\\s+|aur\\s+)?(?:what about|how about|and|aur|in)\\s+(?:in\\s+)?([a-z ]+?)(?:\\s+(?:mein|lo))?$");
    private static final Pattern NEXT_DAY = Pattern.compile("^(?:(?:and|aur|what about|how about|mari)\\s+)+(?:for\\s+)?(?:tomorrow|kal|repu)(?:\\s+ka)?$|^(?:tomorrow|repu)$");
    private static final Pattern SUM = Pattern.compile("^(?:and\\s+|then\\s+)?(?:(plus|minus|times|into|multiplied by|divided by)|(add|subtract|multiply|divide)(?:\\s+(?:it|that|this))?(?:\\s+by)?)\\s+(\\d+(?:\\.\\d+)?)$");
    private static final Pattern RESULT = Pattern.compile("(-?\\d[\\d,]*(?:\\.\\d+)?)\\.?$");
    private static final Pattern ITEM = Pattern.compile("^(?:also|aur|and|inka)\\s+([a-z]+(?:\\s[a-z]+)??)(?:\\s+(?:too|also|bhi|kuda))?$|^([a-z]+(?:\\s[a-z]+)?)\\s+(?:too|also|bhi|kuda)$");

    /** "priya ko bhi call karo" after a message to Ravi: a call to Priya, never the message sent to Priya. */
    private static final Pattern CALL_TOO = Pattern.compile("^(.+?)\\s+(?:ko\\s+bhi|ki\\s+kuda|ku\\s+kuda)\\s+(?:call|phone)\\s+(?:" + DO + "|lagao|laga do)$");
    /** "what about you", "me too", "and thanks": talk, not a place or something to buy. */
    private static final Pattern TALK = Pattern.compile("(?:me|you|him|her|it|this|that|us|them|i|we|yes|no|ok|okay|thanks|thank you|please|sorry|good|fine|now|then|today|main|mujhe|tum|aap|nenu|nuvvu|what|why|how|who|stop|bye)(?:\\s.*)?");

    /**
     * The whole command these words mean after {@code last}, or null (then they are read as before).
     * heard = the sentence that did {@code last}; spoken = what Jarvis said last; now = how the words read alone.
     */
    static VoiceCommand next(VoiceCommand last, String heard, String text, VoiceCommand now, String spoken) {
        if (last == null || text == null || now == null) return null;
        String t = Pattern.replaceFirst(VoicePatterns.WAKE_START.matcher(HeardCleanup.tidy(text)).replaceFirst(""), "\\s+(?:please|jarvis|boss)$", "").trim();
        if (t.isEmpty()) return null;
        Matcher m;
        if (last.type == VoiceCommand.Type.SEND_MESSAGE && (m = SAME_TO.matcher(t)).matches()) return Refer.alsoTo("send it to " + (m.group(1) != null ? m.group(1) : m.group(2)), last);
        if ((m = CALL_TOO.matcher(t)).matches() && Refer.isPersonAction(last.type)) return new VoiceCommand(VoiceCommand.Type.CALL, m.group(1));
        boolean alone = now.type == VoiceCommand.Type.UNKNOWN || now.type == VoiceCommand.Type.CANCEL;
        switch (last.type) {
            case HOME_DEVICE: { VoiceCommand too = HomeWords.after(last, t, HomeStore.saved()); if (too != null) return too; } // "make it 3", "a bit faster", "and the hall light too"; else on and off as below
            case TORCH: case TOGGLE: case DND:
                return !alone ? null : OFF.matcher(t).matches() ? VoiceCommand.withState(last, false) : ON.matcher(t).matches() ? VoiceCommand.withState(last, true) : null;
            case VOLUME: case VOLUME_SET: case BRIGHTNESS: case SCREEN_TIMEOUT: {
                boolean more = MORE.matcher(t).matches();
                if (!alone || !more && !LESS.matcher(t).matches()) return null;
                return new VoiceCommand(last.type == VoiceCommand.Type.BRIGHTNESS || last.type == VoiceCommand.Type.SCREEN_TIMEOUT ? last.type : VoiceCommand.Type.VOLUME, more ? "up" : "down");
            }
            case SCROLL: return alone || now.type == VoiceCommand.Type.SCROLL || now.type == VoiceCommand.Type.AGAIN ? ScrollWords.after(t, last) : null;
            case OPEN_APP:
                return now.type != VoiceCommand.Type.CANCEL && CLOSE.matcher(t).matches() ? new VoiceCommand(VoiceCommand.Type.CLOSE_APP, last.target) : null;
            case ALARM:
                return last.target.matches("\\d{2}:\\d{2}") && TAKE_BACK.matcher(t).matches() ? new VoiceCommand(VoiceCommand.Type.ALARM_CONTROL, "cancel:" + last.target) : null;
            case TIMER:
                return TAKE_BACK.matcher(t).matches() || STOP.matcher(t).matches() ? new VoiceCommand(VoiceCommand.Type.ALARM_CONTROL, "timer") : null;
            case MEDIA:
                return alone && !"pause".equals(last.target) && STOP.matcher(t).matches() ? new VoiceCommand(VoiceCommand.Type.MEDIA, "pause") : null;
            case SEARCH:
                // "search believer on youtube", then "play it": the first of the results on the screen, not the song that was paused.
                if ("youtube".equals(last.target) && !VoiceCommand.wantsPlay(heard) && PLAY.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.PLAY_ITEM, "1", "video");
                return alone && VoiceCommand.wantsPlay(heard) && STOP.matcher(t).matches() ? new VoiceCommand(VoiceCommand.Type.MEDIA, "pause") : null;
            case WORLD_TIME: return alone && (m = PLACE.matcher(t)).matches() && !TALK.matcher(m.group(1)).matches() && WeatherAsk.place(m.group(1)) != null ? only(VoiceCommand.Type.WORLD_TIME, "what time is it in " + m.group(1)) : null;
            case WEATHER:
                if (!alone) return null;
                java.util.List<VoiceCommand> sky = ThenThat.sky(last, heard, t, java.time.LocalDate.now()); // keeps the day, the place and the question about rain
                if (sky != null) return sky.get(0);
                if (NEXT_DAY.matcher(t).matches()) return only(VoiceCommand.Type.WEATHER, "weather tomorrow" + (last.target.isEmpty() ? "" : " in " + last.target));
                return (m = PLACE.matcher(t)).matches() && !TALK.matcher(m.group(1)).matches() && WeatherAsk.place(m.group(1)) != null ? only(VoiceCommand.Type.WEATHER, "weather in " + m.group(1)) : null;
            case CALCULATE: return (m = SUM.matcher(t)).matches() ? sum(spoken, m) : null;
            case LIST_ADD:
                if (!alone || !(m = ITEM.matcher(t)).matches()) return null;
                String item = m.group(1) != null ? m.group(1) : m.group(2);
                // "also call ravi" is a new command, not something to buy.
                if (TALK.matcher(item).matches() || VoiceCommand.parse(item).type != VoiceCommand.Type.UNKNOWN || AskMissing.bare(item) != null) return null;
                return new VoiceCommand(VoiceCommand.Type.LIST_ADD, last.target, item);
            default: return null;
        }
    }

    private static VoiceCommand only(VoiceCommand.Type type, String said) {
        VoiceCommand v = VoiceCommand.parse(said);
        return v.type == type ? v : null;
    }

    /** "Boss, that's 50." then "times 2": 50 times 2. Null when the last answer ends in no number. */
    private static VoiceCommand sum(String spoken, Matcher m) {
        Matcher r = RESULT.matcher(spoken == null ? "" : spoken.trim());
        if (!r.find()) return null;
        String verb = m.group(1) != null ? m.group(1) : m.group(2);
        String op = verb.equals("add") ? "plus" : verb.equals("subtract") ? "minus" : verb.equals("multiply") ? "times" : verb.equals("divide") ? "divided by" : verb;
        return only(VoiceCommand.Type.CALCULATE, "what is " + r.group(1).replace(",", "") + " " + op + " " + m.group(3));
    }

    /** "No, call Rahul" answered to "Call Ravi, Boss?": the call asked for instead (Jarvis asks again before it), or null. */
    static VoiceCommand otherCall(java.util.List<String> answers, String label) {
        String a = answers == null || answers.isEmpty() || answers.get(0) == null ? "" : HeardCleanup.tidy(answers.get(0));
        String rest = a.replaceFirst("^(?:(?:no|nahi|nahin|nope|vaddu|kaadu|sorry|wait|not him|not her)\\s+)+", "");
        VoiceCommand v = rest.isEmpty() ? null : VoiceCommand.parse(rest);
        if (v == null || v.type != VoiceCommand.Type.CALL || v.target.trim().isEmpty() || v.target.equalsIgnoreCase(label)) return null;
        return v.target.matches("(?i)(?:him|her|them|it|someone|now|not|mat|don't)(?:\\s.*)?") ? null : v;
    }
}
