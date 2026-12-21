package com.growthos.jarvis;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Using the screen like a person, said in one sentence (done on the phone, no Gemini needed):
 *   "type hello in the search bar", "search for biryani here", "press enter", "scroll to the top",
 *   "scroll right", "zoom in", "hide the keyboard", "copy the link", "copy Ravi's number",
 *   "long press the message", "double tap", "refresh", "swipe left", "next photo",
 *   "scroll down to Ravi", "find Wi-Fi on the screen and tap it", "share this", "send it", "like this post",
 * and looking at it (with Gemini): "what am I looking at", "what's in this picture", "describe my screen".
 * Parsing and picking text are plain Java (unit-tested).
 */
final class ScreenControl {
    private ScreenControl() { }

    private static final String FIELD = "(search bar|search box|search field|search|message box|message field|message|text box|text field|comment box|comment|chat box|chat|"
            + "address bar|url bar|address|name field|name|email field|email|caption|title|subject|note|reply box|reply|box|field|[a-z]+ box|[a-z]+ field|[a-z]+ bar)";
    private static final Pattern TYPE_IN = Pattern.compile("^(?:type|write|enter|put|fill in|fill)\\s+(.+?)\\s+(?:in|into|on|inside|in to)\\s+(?:the\\s+|this\\s+|that\\s+)?" + FIELD + "$");
    private static final Pattern SEARCH_HERE = Pattern.compile("^search\\s+(?:for\\s+)?(.+?)\\s+(?:here|in this app|on this page|in here)$|^(?:search|look)\\s+(?:here|in this app)\\s+for\\s+(.+)$");
    /** "press enter" presses the keyboard key; "tap search" still taps the search button (TAP). */
    private static final Pattern ENTER = Pattern.compile("^(?:press|hit)\\s+(?:the\\s+)?(enter|go|done|submit|return)(?:\\s+(?:key|button))?$|^submit(?: it)?$");
    private static final Pattern EDGE = Pattern.compile("^(?:scroll|go|jump|move|take me)\\s+(?:(?:down|up)\\s+)?(?:all the way\\s+)?(?:back\\s+)?(?:to\\s+)?(?:the\\s+)?(top|bottom|end|start|beginning)(?:\\s+of\\s+(?:the\\s+)?(?:page|list|chat|screen|feed))?$|^scroll all the way (up|down)$");
    private static final Pattern SIDE = Pattern.compile("^(?:scroll|move|slide)\\s+(?:to the\\s+)?(left|right)$");
    private static final Pattern ZOOM = Pattern.compile("^zoom\\s+(in|out)(?:\\s+(?:a bit|a little|more))?$|^make (?:it|the (?:text|page|picture|photo|map|image)) (bigger|smaller)$");
    private static final Pattern KEYBOARD = Pattern.compile("^(?:hide|close|dismiss|remove|put away)\\s+(?:the\\s+)?keyboard$");
    private static final Pattern LONG = Pattern.compile("^(?:long press|long-press|long tap|long click|press and hold|tap and hold|touch and hold)(?:\\s+(?:on\\s+)?(?:the\\s+)?(.+?))?(?:\\s+(?:button|icon|message|chat))?$");
    private static final Pattern DOUBLE = Pattern.compile("^(?:double tap|double-tap|double click|double press)(?:\\s+(?:on\\s+)?(?:the\\s+)?(.+?))?$");
    private static final Pattern REFRESH = Pattern.compile("^(?:refresh|reload|pull to refresh|pull down to refresh|swipe down to refresh)(?:\\s+(?:the|this|my))?(?:\\s+(?:page|screen|feed|app|list|it|chats?|inbox|mails?|emails?|website|site))?$");
    /** A finger swipe: "swipe left" brings the next photo/page, like a thumb does. */
    private static final Pattern SWIPE = Pattern.compile("^swipe\\s+(?:to the\\s+)?(left|right)$");
    private static final Pattern NEXT = Pattern.compile("^(?:(?:go to|show(?: me)?) (?:the )?)?(next|previous|prev)\\s+(?:photo|picture|pic|image|slide|card)$");
    /** "scroll down to Ravi", "scroll until you see Settings", "find Wi-Fi on the screen" (+ "and tap it"). */
    private static final Pattern FIND = Pattern.compile("^(?:(?:scroll|swipe)(?:\\s+(?:down|up))?|go (?:down|up)|keep scrolling)\\s+(?:to|till|until|untill)\\s+(?:you\\s+(?:see|find|reach|get to)\\s+|i\\s+see\\s+)?(?:the\\s+)?(.+?)$"
            + "|^(?:find|look for|locate)\\s+(?:the\\s+)?(.+?)\\s+on\\s+(?:the|this|my)\\s+(?:screen|page|list)$|^find and (?:tap|click|open|select)(?: on)?\\s+(?:the\\s+)?(.+)$");
    private static final Pattern AND_TAP = Pattern.compile("^(.+?)\\s+and\\s+(?:tap|click|open|select|press)(?: on)?\\s+(?:it|that|them)$");
    /** Everyday buttons said like a person: "share this", "send it", "like this post". */
    private static final Pattern BUTTON = Pattern.compile("^(share|send|like|save|download|forward|follow|subscribe|unsubscribe|delete)\\s+(?:it|this|that)(?:\\s+(?:post|photo|picture|video|reel|message|song|page|link|channel|account))?$");
    private static final String BOX = "(search bar|search box|search field|search|message box|message field|text box|text field|comment box|chat box|address bar|url bar|reply box|[a-z]+ box|[a-z]+ field|[a-z]+ bar)";
    private static final Pattern CLEAR_BOX = Pattern.compile("^(?:clear|empty|erase|delete everything in)\\s+(?:the\\s+|this\\s+)?(?:text in (?:the\\s+)?)?" + BOX + "$");
    private static final Pattern PASTE_IN = Pattern.compile("^paste\\s+(?:it\\s+|this\\s+|that\\s+|the text\\s+|the link\\s+|the number\\s+)?(?:in|into|on|inside|in to)\\s+(?:the\\s+|this\\s+)?" + BOX + "$");
    private static final Pattern BACKSPACE = Pattern.compile("^(?:delete|remove|erase)\\s+(?:the\\s+)?last\\s+(word|letter|character)$|^(backspace)$|^(?:undo|delete|remove) (?:the )?last (?:typed )?(word)$");
    private static final Pattern DISMISS = Pattern.compile("^(?:close|dismiss|remove|get rid of|cancel|skip)\\s+(?:this\\s+|that\\s+|the\\s+)?(?:popup|pop up|pop-up|ad|ads|advertisement|dialog|dialog box|banner|offer|window|prompt)$|^dismiss(?: it| this| that)?$");
    private static final Pattern EXIT_FULL = Pattern.compile("^(?:exit|close|leave|quit|come out of|get out of)\\s+(?:the\\s+)?(?:full ?screen|full-screen|full screen mode|the menu|menu)$");
    /** Buttons people say as a phrase: shopping, permission and cookie prompts, players. */
    private static final Pattern PHRASE_BUTTON = Pattern.compile("^(add (?:it |this )?to (?:the |my )?(?:cart|basket|bag))$|^(buy(?: it| this)?(?: now)?)$|^(check ?out|proceed to (?:checkout|buy|pay))$|^(go to (?:the |my )?cart|open (?:the |my )?cart)$"
            + "|^(skip (?:the )?ads?|skip this ad)$|^(allow|allow it|allow access|don't allow|do not allow|deny|not now|not|no thanks|got it|accept all|accept cookies|reject all|maybe later|remind me later)$"
            + "|^((?:go |make it |switch to )?full ?screen)$|^(open (?:the )?menu|show (?:the )?menu|more options|open more options)$|^(close (?:this |the )?tab)$|^(mute|unmute) (?:this |the )?video$");
    private static final Pattern OPEN_CHAT = Pattern.compile("^(?:open|go to|show(?: me)?|take me to|bring up)\\s+(?:my\\s+)?(?:chat|conversation|whatsapp chat|messages|chats)\\s+with\\s+(.+)$"
            + "|^(?:open|go to|show(?: me)?|take me to|bring up)\\s+(?!the |my |a |this |that )(.+?)(?:'s| s)\\s+(?:chat|conversation|whatsapp chat|whatsapp|messages)$");
    private static final Pattern SUMMARIZE = Pattern.compile("^(?:summari[sz]e|give me a summary of|sum up|tl ?dr(?: of)?)\\s+(?:this|the|my)\\s+(page|screen|article|chat|conversation|email|mail|post|thread|document|pdf|message|messages|news|video|website|site|text)$|^(?:summari[sz]e|sum up)(?: it| this)?$");
    private static final Pattern TRANSLATE = Pattern.compile("^translate\\s+(?:this|that|it|the (?:page|screen|message|text|post|article)|this (?:page|screen|message|text|post|article))(?:\\s+(?:to|into|in)\\s+([a-z]+))?$");
    private static final Pattern READ_THIS = Pattern.compile("^(?:read|read out|read aloud)\\s+(?:this|the|my|that)\\s+(?:page|chat|article|message|messages|email|mail|post|screen|text|conversation)(?:\\s+(?:aloud|out loud|to me|for me))?$"
            + "|^read (?:it|this|that) (?:to me|aloud|out loud|for me)$|^read (?:the |all the )?(?:messages|text) on (?:the |my |this )?screen$|^read (?:what's|what is) on (?:the |my |this )?screen$");
    /** "send this screen to Ravi", "share a screenshot with Amma", "take a screenshot and send it to Ravi", "share my screen". */
    private static final Pattern SHARE_SCREEN = Pattern.compile("^(?:send|share|forward)\\s+(?:this|my|the|a)\\s+(?:screen|screenshot|page|screen shot)(?:\\s+(?:to|with)\\s+(.+))?$"
            + "|^(?:send|share)\\s+(?:a\\s+)?screen ?shot\\s+(?:of (?:this|the|my) (?:screen|page)\\s+)?(?:to|with)\\s+(.+)$"
            + "|^(?:take|capture|grab)\\s+(?:a\\s+)?screen ?shot\\s+and\\s+(?:send|share)\\s+(?:it\\s+)?(?:to|with)\\s+(.+)$|^screen ?shot (?:this )?and (?:send|share) (?:it )?(?:to|with) (.+)$");
    /** "open the latest notification", "open the WhatsApp notification", "open the message from Ravi" (plain "open notifications" pulls the shade). */
    private static final Pattern OPEN_NOTIF = Pattern.compile("^open (?:the |my |that )?(?:latest |last |newest |new |recent |top |first )notification(?: from (.+))?$|^open (?:the |my )?notification from (.+)$"
            + "|^open (?:the |that |my )?(?:latest |last |newest |new )?(?!latest |last |newest |new )(.+?) notification$"
            + "|^open (?:the |that |my )?(?:latest |last |newest |new )?(?:message|text|mail|email|sms) from (.+)$|^open that notification$");
    /** System keys said as buttons: "press back", "tap the back button", "press home". ("tap home" still taps a Home tab.) */
    private static final Pattern KEY = Pattern.compile("^(?:press|hit|tap|click)\\s+(?:the\\s+)?(back|home|recents|recent apps)\\s+(?:button|key)$|^(?:press|hit)\\s+(?:the\\s+)?(back|home|recents)$");
    /** "which app is this", "open app info", "uninstall this app" (about the app on screen). */
    private static final Pattern WHICH_APP = Pattern.compile("^(?:which|what)\\s+app\\s+is\\s+(?:this|it|open|on (?:the )?screen)$|^what(?:'s|s| is)\\s+this\\s+app$|^what app am i (?:in|using|on)$");
    private static final Pattern APP_INFO = Pattern.compile("^(?:open|show)\\s+(?:the\\s+)?(?:app info|app settings|settings of this app|this app'?s settings|app details)(?:\\s+(?:of|for)\\s+this(?:\\s+app)?)?$|^(?:clear|delete)\\s+(?:the\\s+|this app'?s\\s+)?(?:cache|app data|data)(?:\\s+of this app)?$|^force stop this app$");
    private static final Pattern UNINSTALL = Pattern.compile("^(?:uninstall|delete|remove)\\s+(?:this|the current)\\s+app$");
    /** Video: "skip 10 seconds", "rewind", "turn on subtitles". */
    private static final Pattern SEEK = Pattern.compile("^(?:skip|forward|fast forward|go forward|jump)(?:\\s+(?:by\\s+)?\\d+\\s+seconds?)?$|^(rewind|go back \\d+ seconds?|back \\d+ seconds?|rewind \\d+ seconds?)$");
    private static final Pattern CAPTIONS = Pattern.compile("^(?:turn|switch)\\s+(?:on|off)\\s+(?:the\\s+)?(?:captions|subtitles|cc|closed captions)$|^(?:captions|subtitles)\\s+(?:on|off)$|^(?:show|hide)\\s+(?:the\\s+)?(?:captions|subtitles)$");
    /** WhatsApp-style chat actions on the selected chat or message. */
    private static final Pattern CHAT_ACTION = Pattern.compile("^(archive|unarchive|pin|unpin|mute|unmute|star|unstar|block|unblock|report|mark (?:it |this )?as (?:read|unread))\\s*(?:this|the|that|it)?\\s*(?:chat|conversation|message|contact|number|group)?$");
    private static final Pattern STOP_TALK = Pattern.compile("^(?:stop|stop reading|stop talking|stop speaking|be quiet|quiet|shut up|enough|that's enough|okay stop|ok stop)$");
    /** The number or link on screen: "save this number", "whatsapp this number", "open this link". ("call this number" is a CALL.) */
    private static final String SHOWN = "(?:this|that|the)\\s+(?:phone\\s+)?number(?:\\s+on\\s+(?:the\\s+)?screen)?";
    private static final Pattern SAVE_NUMBER = Pattern.compile("^(?:save|add)\\s+" + SHOWN + "(?:\\s+(?:to|in)\\s+(?:my\\s+)?contacts)?(?:\\s+as\\s+(.+))?$");
    private static final Pattern WA_NUMBER = Pattern.compile("^(?:whatsapp|message|text)\\s+" + SHOWN + "(?:\\s+on\\s+whatsapp)?$|^(?:send\\s+)?(?:a\\s+)?(?:whatsapp\\s+)?message\\s+to\\s+" + SHOWN + "$");
    private static final Pattern OPEN_LINK = Pattern.compile("^(?:open|visit|go to)\\s+(?:this|that|the)\\s+(?:link|website|url|site)(?:\\s+on\\s+(?:the\\s+)?screen)?$");

    /** True for "this number", "the number on the screen" … (what "call this number" means). */
    static boolean shownNumber(String target) { return target != null && target.trim().matches(SHOWN); }

    /** The phone number shown on screen, digits only (with +), or null. */
    static String numberOn(List<String> shown) {
        String n = pickText(shown, "number");
        if (n == null) return null;
        String d = n.replaceAll("[^0-9+]", "");
        return d.replace("+", "").length() >= 7 ? d : null;
    }

    /** The web link shown on screen, ready to open, or null. */
    static String linkOn(List<String> shown) { return linkOn(shown, 1); }

    /** The n-th web link shown on screen (1 = top), ready to open, or null. */
    static String linkOn(List<String> shown, int n) {
        int seen = 0;
        for (String line : shown) {
            Matcher m = LINK.matcher(line);
            while (m.find()) {
                if (++seen < n) continue;
                String l = m.group().replaceAll("[).,;!?]+$", "");
                return l.startsWith("http") ? l : "https://" + l;
            }
        }
        return null;
    }

    private static final Pattern NOTE_THIS = Pattern.compile("^(?:save|keep|put)\\s+(?:this|that|it)\\s+(?:as|in|into)\\s+(?:a\\s+|my\\s+)?notes?$|^(?:make|take)\\s+a\\s+note\\s+of\\s+(?:this|that|it)$|^note (?:this|that)(?: down)?$");

    // ---------- "this" = what's on screen: "remind me about this", "note this down", "add this to my list" ----------

    /** True when the words point at the screen rather than say something ("this", "reply to this", "this down"). */
    static boolean meansScreen(String m, boolean note) {
        String t = m == null ? "" : m.trim().toLowerCase(Locale.ROOT);
        return t.matches("this|that|it|this one|that one") || t.split(" ").length <= 5 && t.matches(".*\\b(?:this|that)$")
                || note && t.matches("(?:this|that|it) down|of (?:this|that|it)|(?:this|that) (?:page|screen|chat|message|post|article)");
    }

    private static final Pattern NOT_GIST = Pattern.compile("(?i)\\d{1,2}[:.]\\d{2}(?:\\s*[ap]\\.?m\\.?)?|\\d+%?|search.*|back|navigate up|more options|menu|home|share|like|reply|send|"
            + "type a message|message|camera|attach|emoji|voice message|today|yesterday|online|typing…|typing\\.\\.\\.|chats|calls|updates|status|communities|\\W+");

    /** The main words on screen: the first heading (short) or the first texts joined (long), skipping clocks and buttons. */
    static String gist(List<String> shown, int max) {
        StringBuilder b = new StringBuilder();
        for (String s : shown) {
            String t = s == null ? "" : s.trim().replaceAll("\\s+", " ");
            if (t.length() < 3 || NOT_GIST.matcher(t).matches()) continue;
            if (max <= 80) return t.length() > max ? t.substring(0, max).trim() : t;
            if (b.length() > 0) b.append(". ");
            b.append(t);
            if (b.length() >= max) break;
        }
        return b.length() > max ? b.substring(0, max).trim() + "…" : b.toString();
    }

    /** The words to save instead of "this": for a reminder "WhatsApp: Ravi Kumar", a note "From Chrome: …", a list item the title. Null when nothing fits. */
    static String aboutThis(String type, String message, String app, List<String> shown) {
        String m = message.trim();
        boolean bare = m.toLowerCase(Locale.ROOT).matches("this|that|it|this one|that one");
        switch (type) {
            case "NOTE": {
                String body = gist(shown, 300);
                return body.isEmpty() ? null : "From " + app + ": " + body;
            }
            case "LIST_ADD": {
                if (!bare) return null;
                String title = gist(shown, 60);
                return title.isEmpty() ? null : title;
            }
            default: { // reminders
                String title = gist(shown, 60);
                String ctx = app + (title.isEmpty() ? "" : ": " + title);
                return bare ? ctx : m + " (" + ctx + ")";
            }
        }
    }

    /** "read the whole page", "keep reading", "read this article": read, scroll, read on until the end. */
    private static final Pattern READ_ALL = Pattern.compile("^(?:read|read out|read aloud)\\s+(?:the\\s+|this\\s+)?(?:whole|full|entire|complete)\\s+(?:page|article|chat|screen|thing|story|post|email|mail|conversation)(?:\\s+(?:aloud|out loud|to me))?$"
            + "|^(?:keep|continue|go on|carry on)\\s+reading$|^read (?:this|the) (?:article|story|blog|post)(?: (?:aloud|out loud|to me))?$|^read (?:everything|all of it|it all)(?: to me)?$");
    private static final Pattern COPY = Pattern.compile("^copy\\s+(?:the\\s+|this\\s+|that\\s+)?(.+)$");
    private static final Pattern NOT_COPY = Pattern.compile("(?:that|this|it|text|the text|all|everything|all the text)");
    private static final Pattern LOOK = Pattern.compile("^(?:what am i looking at|what(?:'s|s| is) (?:this|that)(?: on (?:my|the) screen)?|describe (?:my|the|this) screen|explain (?:this|the|my) (?:screen|page|picture|photo|image|chart|graph|error|message)"
            + "|what(?:'s|s| is) in (?:this|the) (?:picture|photo|image|pic|screenshot|video)|what does (?:this|it|the screen) say|read (?:this|the) (?:image|picture|photo)"
            + "|what do you see(?: on (?:my|the) screen)?|can you see (?:my|the) screen|look at (?:my|the|this) screen)$|^look at (?:my|the|this) screen and (.+)$|^(?:on|from) (?:my|the|this) screen,? (.+)$");

    /** {type, target, message} or null. Types: TYPE_IN (field, text; field ending "!" = press enter), SCREEN_CMD (op), COPY_TEXT (what), SCREEN_LOOK (question). */
    static String[] parse(String t) {
        Matcher m;
        if ((m = SEARCH_HERE.matcher(t)).matches()) return new String[]{"TYPE_IN", "search!", m.group(1) != null ? m.group(1) : m.group(2)};
        if ((m = TYPE_IN.matcher(t)).matches()) {
            String field = m.group(2);
            return new String[]{"TYPE_IN", field.equals("box") || field.equals("field") ? "" : field.replaceFirst("\\s+(?:box|field|bar)$", ""), m.group(1)};
        }
        if ((m = ENTER.matcher(t)).matches()) return new String[]{"SCREEN_CMD", "enter:" + (m.group(1) == null ? "enter" : m.group(1)), ""};
        if ((m = KEY.matcher(t)).matches()) {
            String k = m.group(1) != null ? m.group(1) : m.group(2);
            return new String[]{k.equals("back") ? "BACK" : k.equals("home") ? "HOME" : "RECENTS", "", ""};
        }
        if (WHICH_APP.matcher(t).matches()) return new String[]{"SCREEN_CMD", "which_app", ""};
        if (APP_INFO.matcher(t).matches()) return new String[]{"SCREEN_CMD", "app_info", ""};
        if (UNINSTALL.matcher(t).matches()) return new String[]{"SCREEN_CMD", "uninstall", ""};
        if ((m = SEEK.matcher(t)).matches()) return new String[]{"MEDIA", m.group(1) != null ? "rewind" : "forward", ""};
        if (CAPTIONS.matcher(t).matches()) return new String[]{"TAP", "subtitles", ""};
        if ((m = CHAT_ACTION.matcher(t)).matches() && !t.matches("(?:mute|unmute)(?: (?:this|the|that|it))?")) {
            String a = m.group(1).replaceAll("\\s+(?:it|this)\\s+", " ");
            return new String[]{"TAP", a, ""};
        }
        if (STOP_TALK.matcher(t).matches() && !t.equals("stop")) return new String[]{"CANCEL", "", ""};
        String city = WorldClock.place(t);
        if (city != null) return new String[]{"WORLD_TIME", city, ""};
        if (NOTE_THIS.matcher(t).matches()) return new String[]{"NOTE", "", "this"};
        if ((m = SAVE_NUMBER.matcher(t)).matches()) return new String[]{"SCREEN_CMD", "save_number" + (m.group(1) == null ? "" : ":" + m.group(1).trim()), ""};
        if (WA_NUMBER.matcher(t).matches()) return new String[]{"SCREEN_CMD", "wa_number", ""};
        if (OPEN_LINK.matcher(t).matches()) return new String[]{"SCREEN_CMD", "open_link", ""};
        if ((m = OPEN_NOTIF.matcher(t)).matches()) {
            String who = null;
            for (int g = 1; g <= m.groupCount() && who == null; g++) who = m.group(g);
            who = who == null ? "" : who.replaceFirst("'s$", "").trim();
            if (who.matches("that|this|it|the|a")) who = "";
            if (who.split(" ").length <= 4) return new String[]{"OPEN_NOTIF", who, ""};
        }
        if ((m = SHARE_SCREEN.matcher(t)).matches()) {
            String who = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3) != null ? m.group(3) : m.group(4);
            who = who == null ? "" : who.replaceFirst("\\s+on whatsapp$", "").trim();
            if (who.split(" ").length <= 4) return new String[]{"SHARE_SCREEN", who, ""};
        }
        if ((m = BUTTON.matcher(t)).matches()) return new String[]{"TAP", m.group(1), ""};
        if ((m = PHRASE_BUTTON.matcher(t)).matches()) {
            for (int g = 1; g <= m.groupCount(); g++) if (m.group(g) != null) return new String[]{"TAP", button(g, m.group(g)), ""};
        }
        if ((m = CLEAR_BOX.matcher(t)).matches()) return new String[]{"TYPE_IN", m.group(1).replaceFirst("\\s+(?:box|field|bar)$", ""), ""};
        if ((m = PASTE_IN.matcher(t)).matches()) return new String[]{"SCREEN_CMD", "paste:" + m.group(1).replaceFirst("\\s+(?:box|field|bar)$", ""), ""};
        if ((m = BACKSPACE.matcher(t)).matches()) return new String[]{"TEXT_EDIT", "backspace".equals(m.group(2)) || "letter".equals(m.group(1)) || "character".equals(m.group(1)) ? "backspace" : "delete_word", ""};
        if (DISMISS.matcher(t).matches()) return new String[]{"SCREEN_CMD", "dismiss", ""};
        if (EXIT_FULL.matcher(t).matches()) return new String[]{"BACK", "", ""};
        if ((m = OPEN_CHAT.matcher(t)).matches()) {
            String who = (m.group(1) != null ? m.group(1) : m.group(2)).replaceFirst("\\s+on whatsapp$", "").trim();
            if (!who.isEmpty() && who.split(" ").length <= 4) return new String[]{"OPEN_CHAT", who, ""};
        }
        if ((m = SUMMARIZE.matcher(t)).matches()) return new String[]{"SCREEN_LOOK", "Summarize the " + (m.group(1) == null ? "page" : m.group(1)) + " on this screen in 3 short spoken sentences.", ""};
        if ((m = TRANSLATE.matcher(t)).matches()) return new String[]{"SCREEN_LOOK", "Translate the main text on this screen into " + (m.group(1) == null ? "English" : cap(m.group(1))) + ". Say only the translation.", ""};
        if (READ_ALL.matcher(t).matches()) return new String[]{"SCREEN_CMD", "read_all", ""};
        if (READ_THIS.matcher(t).matches()) return new String[]{"READ_SCREEN", "", ""};
        if ((m = EDGE.matcher(t)).matches()) {
            String w = m.group(1) != null ? m.group(1) : m.group(2);
            return new String[]{"SCREEN_CMD", w.matches("top|start|beginning|up") ? "scroll_top" : "scroll_bottom", ""};
        }
        String find = find(t);
        if (find != null) return new String[]{"SCREEN_CMD", find, ""};
        if ((m = SIDE.matcher(t)).matches()) return new String[]{"SCREEN_CMD", "scroll_" + m.group(1), ""};
        if ((m = ZOOM.matcher(t)).matches()) {
            String w = m.group(1) != null ? m.group(1) : m.group(2);
            return new String[]{"SCREEN_CMD", w.equals("in") || w.equals("bigger") ? "zoom_in" : "zoom_out", ""};
        }
        if (KEYBOARD.matcher(t).matches()) return new String[]{"SCREEN_CMD", "hide_keyboard", ""};
        if ((m = LONG.matcher(t)).matches()) return new String[]{"SCREEN_CMD", "long:" + (m.group(1) == null || m.group(1).matches("it|this|that|here") ? "" : m.group(1)), ""};
        if ((m = DOUBLE.matcher(t)).matches()) return new String[]{"SCREEN_CMD", "double:" + (m.group(1) == null || m.group(1).matches("it|this|that|here|the screen|screen") ? "" : m.group(1)), ""};
        if (REFRESH.matcher(t).matches()) return new String[]{"SCREEN_CMD", "refresh", ""};
        if ((m = SWIPE.matcher(t)).matches()) return new String[]{"SCREEN_CMD", m.group(1).equals("left") ? "scroll_right" : "scroll_left", ""};
        if ((m = NEXT.matcher(t)).matches()) return new String[]{"SCREEN_CMD", m.group(1).equals("next") ? "scroll_right" : "scroll_left", ""};
        if ((m = LOOK.matcher(t)).matches()) {
            String q = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : "";
            return new String[]{"SCREEN_LOOK", q, ""};
        }
        if ((m = COPY.matcher(t)).matches() && !NOT_COPY.matcher(m.group(1)).matches() && m.group(1).split(" ").length <= 5)
            return new String[]{"COPY_TEXT", m.group(1).replaceFirst("\\s+(?:on|from) (?:the |my |this )?screen$", ""), ""};
        return null;
    }

    /** The words of the button to tap for a phrase like "add to cart" or "skip the ad". */
    private static String button(int group, String said) {
        switch (group) {
            case 1: return "add to cart";
            case 2: return "buy now";
            case 3: return "checkout";
            case 4: return "cart";
            case 5: return "skip";
            case 6: return said.matches("allow it|allow access") ? "allow" : said.equals("do not allow") ? "don't allow" : said.equals("accept cookies") ? "accept" : said.equals("not") ? "not now" : said;
            case 7: return "full screen";
            case 8: return "more options";
            case 9: return "close tab";
            default: return said; // mute / unmute
        }
    }

    private static String cap(String w) { return w.isEmpty() ? w : Character.toUpperCase(w.charAt(0)) + w.substring(1); }

    /** The text after "backspace" (one letter, emoji-safe) or "delete the last word". */
    static String trimLast(String text, boolean word) {
        if (text == null || text.isEmpty()) return "";
        if (word) return text.replaceFirst("\\s*\\S+\\s*$", "");
        return text.substring(0, text.offsetByCodePoints(text.length(), -1));
    }

    /** The lines not read yet, joined for speaking (at most ~600 characters, whole lines). Marks them as read. */
    static String unread(List<String> shown, java.util.Set<String> done) {
        StringBuilder b = new StringBuilder();
        for (String s : shown) {
            String t = s == null ? "" : s.trim().replaceAll("\\s+", " ");
            if (t.length() < 3 || NOT_GIST.matcher(t).matches() || done.contains(t)) continue;
            if (b.length() > 0 && b.length() + t.length() > 600) break;
            done.add(t);
            if (b.length() > 0) b.append(t.matches(".*[.!?:]$") ? " " : ". ");
            b.append(t);
        }
        return b.toString();
    }

    /**
     * How well a thing on screen matches the spoken words (0 = not at all). Exact 100, starts with 80, whole word 60,
     * near spelling 50; long text blocks rank lower, things you can tap a little higher, a view id (no label) lowest.
     */
    static int labelScore(String label, String q, boolean clickable, boolean fromId) {
        if (label == null || label.isEmpty() || q == null || q.isEmpty()) return 0;
        int sc = label.equals(q) ? 100 : label.startsWith(q + " ") || label.startsWith(q) && q.length() >= 4 ? 80
                : (" " + label + " ").contains(" " + q + " ") ? 60 : AppMatcher.similarity(label.replace(" ", ""), q.replace(" ", "")) >= 0.8 ? 50 : 0;
        if (sc == 0) return 0;
        if (label.length() > 120) sc -= 20; // a paragraph that happens to contain the word
        if (fromId) sc = Math.min(sc, 45) - 5;
        if (clickable) sc += 5;
        return Math.max(sc, 1);
    }

    // ---------- "tap the two lines at the top", "click on Projects at the bottom" ----------
    private static final Pattern PLACE = Pattern.compile("^(.*?)\\s*\\b(?:at|in|on|from|near)?\\s*(?:the\\s+)?(?:very\\s+)?"
            + "(top|bottom|upper|lower|left|right)(?:\\s*(?:-|side|and)?\\s*(left|right|top|bottom))?(?:\\s+(?:side|corner|of the screen|of screen|bar))*$");

    /**
     * {words, place} for a tap target: "two lines at top" → {"two lines", "top"}, "code at the bottom" → {"code", "bottom"},
     * "menu on the top left corner" → {"menu", "top-left"}. Place is "" when none is said.
     */
    static String[] place(String q) {
        String t = AppMatcher.norm(q);
        Matcher m = PLACE.matcher(t);
        if (!m.matches()) return new String[]{t, ""};
        String a = m.group(2).replace("upper", "top").replace("lower", "bottom"), b = m.group(3) == null ? "" : m.group(3);
        String words = m.group(1).replaceFirst("\\s+(?:at|in|on|from|near)(?:\\s+the)?$", "").replaceFirst("^the\\s+", "").trim();
        if (words.isEmpty() && b.isEmpty() && (a.equals("top") || a.equals("bottom"))) return new String[]{t, ""}; // "tap top" is a label
        String v = a.matches("top|bottom") ? a : b.matches("top|bottom") ? b : "";
        String h = a.matches("left|right") ? a : b.matches("left|right") ? b : "";
        return new String[]{words, v.isEmpty() ? h : h.isEmpty() ? v : v + "-" + h};
    }

    private static final Pattern MENU = Pattern.compile("(?:the\\s+)?(?:(?:two|three|2|3)\\s+(?:lines?|line icon|bars?|stripes?)|hamburger(?: menu)?|(?:side\\s*|main\\s+|navigation\\s+|nav\\s+)?menu(?: button| icon)?|side\\s*bar|drawer|navigation)");
    private static final Pattern MORE = Pattern.compile("(?:the\\s+)?(?:(?:three|3)\\s+dots?|dots|more|more options|options|kebab(?: menu)?|overflow(?: menu)?)");
    private static final Pattern BACK_ICON = Pattern.compile("(?:the\\s+)?(?:back|back arrow|back button|arrow|left arrow|go back arrow)");

    /**
     * Icons with no words on them, said the way people see them: {labels apps give them..., corner}.
     * "two lines"/"menu" → menu labels, top-left; "three dots" → more options, top-right; "back arrow" → navigate up, top-left. Null otherwise.
     */
    static String[] icon(String words) {
        String w = AppMatcher.norm(words);
        if (MENU.matcher(w).matches()) return new String[]{"menu", "open menu", "main menu", "navigation menu", "open navigation drawer", "open drawer", "drawer", "navigation drawer",
                "open sidebar", "sidebar", "side menu", "toggle sidebar", "show sidebar", "hamburger", "top-left"};
        if (MORE.matcher(w).matches()) return new String[]{"more options", "more", "options", "menu", "more actions", "overflow", "top-right"};
        if (BACK_ICON.matcher(w).matches()) return new String[]{"navigate up", "back", "go back", "up", "close", "top-left"};
        return null;
    }

    private static final Pattern TEXT_BOX = Pattern.compile("(?:the\\s+)?(?:(?:text|typing|type|message|chat|input|comment|reply|writing)\\s*(?:box|area|field|bar|space)|input|textbox|text)");

    /** "the text box", "text area", "message field": the box to type in, whatever its hint says (it often has no words). */
    static boolean textBox(String words) { return TEXT_BOX.matcher(AppMatcher.norm(words)).matches(); }

    /** True when a point (x, y) on a w×h screen is in the place: "top" = top fifth, "bottom" = bottom fifth, "left"/"right" = outer third. */
    static boolean inPlace(String place, float x, float y, float w, float h) {
        if (place == null || place.isEmpty() || w <= 0 || h <= 0) return true;
        for (String p : place.split("-")) {
            if (p.equals("top") && y > h * 0.2f) return false;
            if (p.equals("bottom") && y < h * 0.8f) return false;
            if (p.equals("left") && x > w / 3f) return false;
            if (p.equals("right") && x < w * 2f / 3f) return false;
        }
        return true;
    }

    /** Words that are a close/skip button on a popup, ad or dialog (exact, so "Close friends" is not one). */
    static boolean closeLabel(String label) {
        return label != null && label.trim().toLowerCase(Locale.ROOT).matches("(?:close|close ad|close dialog|close window|dismiss|not now|no thanks|no, thanks|skip|skip ad|skip ads|maybe later|later|cancel|x|×|✕|got it|no|close button|navigate up)"); // never "OK": it can confirm a delete
    }

    private static final Pattern TYPE_THEN = Pattern.compile("^((?:type|write)\\s+.+?)\\s+and\\s+(?:then\\s+)?(send it|send|send the message|press enter|hit enter|press search|search|submit|press send|hit send|tap send)$");

    /** {typing, then} for "type hello and send it" → {"type hello", "send it"}, or null. */
    static String[] typeThen(String t) {
        Matcher m = TYPE_THEN.matcher(t == null ? "" : t);
        if (!m.matches()) return null;
        String a = m.group(2);
        String next = a.matches("send it|send|send the message|press send|hit send|tap send") ? "send it" : a.matches("press search|search") ? "press enter" : a.equals("submit") ? "submit" : "press enter";
        return new String[]{m.group(1), next};
    }

    // ---------- "go back twice", "scroll down three times" ----------
    private static final Pattern REPEAT = Pattern.compile("^(.+?)\\s+(twice|thrice|two times|three times|four times|five times|[2-5] times|2x|3x)$");

    /** How many times to do it ("twice" = 2), or 1 when the sentence has no repeat. */
    static int times(String t) {
        Matcher m = REPEAT.matcher(t);
        if (!m.matches()) return 1;
        String w = m.group(2);
        return w.startsWith("twice") || w.startsWith("two") || w.startsWith("2") ? 2 : w.startsWith("thrice") || w.startsWith("three") || w.startsWith("3") ? 3 : w.startsWith("four") || w.startsWith("4") ? 4 : 5;
    }

    private static final String HI_N = "(do|teen|tin|char|chaar|paanch|panch|[2-5])";
    private static final Pattern SKIP_N = Pattern.compile("^(?:skip|next|play the next)\\s+([2-5]|two|three|four|five)\\s+(?:songs|videos|tracks|reels|shorts)$");
    private static final Pattern HI_BEFORE = Pattern.compile("^" + HI_N + "\\s+(?:baar|bar|dafa|dafaa)\\s+(.+)$");
    private static final Pattern HI_AFTER = Pattern.compile("^(.+?)\\s+" + HI_N + "\\s+(?:baar|bar|dafa|dafaa)(?:\\s+(?:karo|kar do|kardo))?$");

    /** "skip 3 songs" = "next song 3 times"; Hindi "do baar peeche jao" / "volume up teen baar" = "… 2/3 times"; else unchanged. */
    static String repeatSaidOtherwise(String t) {
        if (t == null || !(t.contains("baar") || t.contains("bar") || t.contains("dafa") || t.startsWith("skip") || t.startsWith("next") || t.startsWith("play the next"))) return t;
        Matcher m;
        if ((m = SKIP_N.matcher(t)).matches()) return "next song " + digit(m.group(1)) + " times";
        if ((m = HI_BEFORE.matcher(t)).matches()) return m.group(2) + " " + digit(m.group(1)) + " times";
        if ((m = HI_AFTER.matcher(t)).matches()) return m.group(1) + " " + digit(m.group(2)) + " times";
        return t;
    }

    private static String digit(String n) {
        switch (n) {
            case "two": case "do": return "2";
            case "three": case "teen": case "tin": return "3";
            case "four": case "char": case "chaar": return "4";
            case "five": case "paanch": case "panch": return "5";
            default: return n;
        }
    }

    /** The sentence without its "twice"/"N times" (or itself). */
    static String once(String t) {
        Matcher m = REPEAT.matcher(t);
        return m.matches() ? m.group(1) : t;
    }

    /** "find:<words>" or "findtap:<words>" for scroll-until-seen, or null. */
    private static String find(String t) {
        Matcher m = AND_TAP.matcher(t);
        boolean tap = m.matches();
        String inner = tap ? m.group(1) : t;
        if ((m = FIND.matcher(inner)).matches()) {
            String what = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3);
            if (m.group(3) != null) tap = true;
            what = what.replaceFirst("\\s+(?:on|in)\\s+(?:the|this|my)\\s+(?:screen|page|list)$", "").replaceFirst("\\s+(?:button|option|setting|chat)$", "").trim();
            if (what.isEmpty() || what.matches("(?:top|bottom|end|start|beginning|it|this|that)(?: of .*)?")) return null;
            return (tap ? "findtap:" : "find:") + what;
        }
        return null;
    }

    /** Numbers with 4+ digits and e-mail addresses never go to Gemini. */
    static String maskForAi(String s) {
        return s == null ? "" : s.replaceAll("\\d[\\d\\s-]{2,}\\d", "[number]").replaceAll("[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)+", "[email]");
    }

    private static final Pattern LINK = Pattern.compile("(?:https?://|www\\.)\\S+");
    private static final Pattern PHONE = Pattern.compile("\\+?\\d[\\d\\s-]{6,}\\d");
    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)+");
    private static final Pattern CODE = Pattern.compile("\\b\\d{4,8}\\b");

    /** The text to copy for "link", "number", "email", "code", or the shown text that holds all the words. */
    static String pickText(List<String> shown, String what) {
        String w = what.toLowerCase(Locale.ROOT).replaceAll("'s\\b", "").trim();
        Pattern kind = w.matches(".*\\b(?:link|url|website|web address)\\b.*") ? LINK
                : w.matches(".*\\b(?:email|e-mail|mail id|email address)\\b.*") ? EMAIL
                : w.matches(".*\\b(?:number|phone|mobile|contact)\\b.*") ? PHONE
                : w.matches(".*\\b(?:code|otp|pin)\\b.*") ? CODE : null;
        String who = w.replaceAll("\\b(?:web address|email address|e-mail address|mail id|phone number|mobile number|contact number|link|url|website|email|e-mail|number|phone|mobile|contact|address|id|code|otp|pin|the|my|this|that)\\b", " ").replaceAll("\\s+", " ").trim();
        if (kind == CODE) {
            // "Your OTP is 482913" beats the digits inside a phone number.
            String loose = null;
            for (String line : shown) {
                Matcher k = CODE.matcher(line);
                if (!k.find() || PHONE.matcher(line).find()) continue;
                if (line.toLowerCase(Locale.ROOT).matches(".*\\b(?:code|otp|pin|verification|one time password|password)\\b.*")) return k.group();
                if (loose == null) loose = k.group();
            }
            return loose;
        }
        if (kind != null) {
            // With a name ("Ravi's number"): the value next to that name first.
            for (int i = 0; i < shown.size(); i++) {
                Matcher k = kind.matcher(shown.get(i));
                if (!k.find()) continue;
                boolean named = who.isEmpty() || shown.get(i).toLowerCase(Locale.ROOT).contains(who) || (i > 0 && shown.get(i - 1).toLowerCase(Locale.ROOT).contains(who));
                if (named) return k.group().trim();
            }
            return null;
        }
        String best = null;
        for (String s : shown) {
            String l = s.toLowerCase(Locale.ROOT);
            boolean all = true;
            for (String part : w.split(" ")) if (part.length() > 1 && !l.contains(part)) { all = false; break; }
            if (all && (best == null || s.length() < best.length())) best = s;
        }
        return best;
    }
}
