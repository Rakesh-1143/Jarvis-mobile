package com.growthos.jarvis;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure-Java rules of the screen agent (unit-tested): which spoken words start it, which taps need a
 * spoken "yes" first, and what is hidden before screen text leaves the phone.
 */
public final class AgentRules {
    private AgentRules() { }

    // ---------- starting the agent ----------

    /** "agent, open amazon and ...", "do this on screen: ...", "do it for me: ...". */
    private static final Pattern EXPLICIT = Pattern.compile("^(?:(?:hey\\s+)?(?:jarvis|kalki)\\s+)?(?:please\\s+)?"
            + "(?:screen agent|agent mode|agent|automate|do it for me|do this for me|do this on (?:the )?screen|on (?:the )?screen|step by step)\\s*(?:and\\s+|to\\s+)?(.+)$");
    /** Verbs of things done on a screen. Three or more in one sentence is a job for the agent. */
    private static final Pattern VERB = Pattern.compile("\\b(?:open|go to|search|find|tap|click|press|select|choose|pick|type|write|enter|scroll|swipe|play|add|like|subscribe|follow|turn on|turn off|switch on|switch off|enable|disable|book|fill|check|show|set|change|save|download)\\b");
    private static final Pattern THEN = Pattern.compile("\\b(?:then|after that|next)\\b");
    /** "search shoes on myntra and add the first one to cart": two steps that end in a cart are a job for the agent. */
    private static final Pattern CART = Pattern.compile("\\bto (?:the |my )?cart\\b");
    /** Words that only make sense on a screen (so "check weather, set alarm and turn on torch" stays a normal command). */
    private static final Pattern SCREEN_WORD = Pattern.compile("\\b(?:tap|click|press|select|choose|pick|type|scroll|swipe|fill|add to cart|add it to|to (?:the |my )?cart|like (?:the|this|it)|subscribe|follow|the (?:first|second|third|top|last|cheapest) (?:one|result|video|item|link|product|option)|the cheapest)\\b");

    /**
     * The goal to give the agent, or null when Jarvis's normal commands should handle the words.
     * "open YouTube and search songs" stays a normal command; three or more screen steps go to the agent.
     */
    private static final Pattern APP_TASK = Pattern.compile("^(?:(?:hey\\s+)?(?:jarvis|kalki)\\s+)?(?:please\\s+|can you\\s+)*"
            + "((?:order|reorder|book|buy|get me|get|add|schedule|find me|find a|find the cheapest|track|cancel|return|check) .{2,80}? (?:on|from|in|using|through|via|with) (?:the\\s+)?"
            + "(?:uber|ola|rapido|blinkit|zepto|swiggy|swiggy instamart|instamart|zomato|bigbasket|big basket|amazon|flipkart|jiomart|dmart|myntra|meesho|bookmyshow|book my show|redbus|irctc|makemytrip|make my trip|dominos|domino's|pizza hut|kfc|mcdonalds|mcdonald's|nykaa|ajio|bigbasket|pharmeasy|1mg|tata 1mg|netmeds|apollo pharmacy|apollo 247)"
            + "(?: app)?)(?:\\s+(?:please|for me|boss))*$");

    /**
     * "book a cab to the airport on Uber", "order milk and bread on Blinkit": a job inside a named app, for the agent when it
     * can run (Jarvis control on and an AI key saved); otherwise Jarvis's usual commands handle the words. Null when not one.
     */
    public static String appTask(String heard) {
        if (heard == null) return null;
        String t = heard.toLowerCase(Locale.ROOT).replaceAll("[.!?,]+", " ").replaceAll("\\s+", " ").trim();
        t = PLAIN.matcher(t).replaceFirst("").replaceFirst("^(?:a|an) (cab|taxi|auto|ride|bike) ", "get me a $1 ");
        t = t.replaceFirst("^where(?:'s| is) my ([a-z]+) (orders?|delivery)$", "track my $1 $2"); // "where is my swiggy order"
        t = APP_FIRST.matcher(t).replaceFirst("$1 my $3 on $2"); // "track my amazon order" -> "track my order on amazon"
        t = CART_OF.matcher(t).replaceFirst("add $1 to cart on $2"); // "add milk to my blinkit cart"
        t = AppJobs.withApp(t); // "book a train ticket to chennai" -> "... on irctc"
        String en = hindiTask(t);
        Matcher m = APP_TASK.matcher(en != null ? en : t);
        return m.matches() ? m.group(1) : null;
    }

    /** "track my amazon order", "cancel my flipkart order": the app named before the thing. */
    private static final Pattern APP_FIRST = Pattern.compile("^(track|cancel|return|check|reorder) (?:my |the )?(" + "uber|ola|rapido|blinkit|zepto|swiggy|instamart|zomato|bigbasket|amazon|flipkart|jiomart|myntra|meesho|nykaa|ajio|dominos" + ") (orders?|ride|booking|delivery)$");
    private static final Pattern CART_OF = Pattern.compile("^(?:add|put) (.{2,60}?) (?:to|in|into) (?:my |the )?(" + "blinkit|zepto|swiggy|instamart|zomato|bigbasket|amazon|flipkart|jiomart|myntra|meesho|nykaa|ajio" + ") (?:cart|basket)$");

    /** Everyday ways to start the ask: "i want to order pizza on swiggy", "i need a cab to the airport on uber", "help me order food on zomato". */
    private static final Pattern PLAIN = Pattern.compile("^(?:(?:hey\\s+)?(?:jarvis|kalki)\\s+)?(?:please\\s+)?(?:i (?:want|would like|'d like|wanna|need) to|i want|i need|i'd like|help me(?: to)?|mujhe|naaku|nenu)\\s+");

    /** Shopping and ride apps the agent can work in (also used by Hindi14 for "swiggy pe pizza order karo"). */
    static final String SHOP_APPS = "uber|ola|rapido|blinkit|zepto|swiggy|instamart|zomato|bigbasket|amazon|flipkart|jiomart|dmart|myntra|meesho|bookmyshow|redbus|irctc|makemytrip|dominos|nykaa|ajio";
    private static final Pattern HINDI_TASK = Pattern.compile("^(" + SHOP_APPS + ")\\s+(?:pe|par|se|mein|me|lo|nundi|app se|app pe)\\s+(.{2,60}?)\\s+(order|book|mangwao|mangao|mangwa do|mangva do|mangwana hai|kharido|khareedo|buy)(?:\\s+(?:karo|kar do|kardo|karna hai|cheyi|chey|cheyyi|cheyandi))?$"
            + "|^(.{2,60}?)\\s+(" + SHOP_APPS + ")\\s+(?:pe|par|se|lo|nundi)\\s+(order|book|mangwao|mangao|mangwa do|kharido|buy)(?:\\s+(?:karo|kar do|kardo|cheyi|chey))?$");

    /** "swiggy pe pizza order karo", "pizza swiggy se mangwao", "zomato lo biryani order cheyi" in English: "order pizza on swiggy". */
    private static final Pattern RIDE_GO = Pattern.compile("^(uber|ola|rapido)\\s+(?:se|lo|nundi|mein|me)\\s+(.{2,40}?)\\s+(?:ko\\s+|ki\\s+|ku\\s+|tak\\s+)?(?:jana hai|jaana hai|jana|jaana|chalo|chalna hai|vellali|vellaali|vellu|velthanu|pothanu|povali)$");

    static String hindiTask(String t) {
        if (t != null) { Matcher r = RIDE_GO.matcher(t); if (r.matches()) return "book a " + (r.group(1).equals("rapido") ? "ride" : "cab") + " to " + r.group(2) + " on " + r.group(1); }
        if (t == null || t.length() > 90 || !(t.contains("order") || t.contains("book") || t.contains("mang") || t.contains("kharid") || t.contains("khareed") || t.contains("buy"))) return null;
        Matcher m = HINDI_TASK.matcher(t);
        if (!m.matches()) return null;
        String app = m.group(1) != null ? m.group(1) : m.group(5), item = m.group(1) != null ? m.group(2) : m.group(4), verb = m.group(1) != null ? m.group(3) : m.group(6);
        item = item.replaceFirst("^(.+?)\\s+(?:ke liye|tak|ki|ku|varaku)\\s+(cab|taxi|auto|ride|bike|car)$", "a $2 to $1").replaceFirst("\\s+ke liye$", "").replaceFirst("^ek\\s+", "");
        return (verb.equals("book") ? "book " : "order ") + item + " on " + app;
    }

    /** "start agent mode", "agent mode on", "agent mode chalu karo": the agent asks what to do (the words alone are no job). */
    private static final Pattern START_MODE = Pattern.compile("^(?:(?:hey\\s+)?(?:jarvis|kalki)\\s+)?(?:please\\s+)?(?:"
            + "(?:start|open|turn on|switch on|use|enable|activate|go into|go to|enter|launch)\\s+(?:the\\s+)?(?:screen\\s+)?agent(?:\\s+mode)?"
            + "|(?:screen\\s+)?agent(?:\\s+mode)?(?:\\s+(?:on|start|please|chalu karo|chalu kar do|on karo|on kar do|start karo|start cheyi|on cheyi|start chey|on chey))?)$");

    /** Words that only the screen agent understands, so they need Jarvis control: "agent, ...", "start agent mode", "show numbers". */
    static boolean needsControl(String heard) { return heard != null && (showNumbers(heard) || startsMode(heard) || ScreenSteps.goal(heard) != null); }

    public static boolean startsMode(String heard) {
        return heard != null && START_MODE.matcher(heard.toLowerCase(Locale.ROOT).replaceAll("[.!?,]+", " ").replaceAll("\\s+", " ").trim()).matches();
    }

    public static String goal(String heard) {
        if (heard == null) return null;
        String t = heard.toLowerCase(Locale.ROOT).replaceAll("[.!?]+", " ").replaceAll("\\s+", " ").trim();
        Matcher m = EXPLICIT.matcher(t);
        if (m.matches()) { String g = m.group(1).replaceFirst("^[,:]\\s*", "").trim(); return g.isEmpty() ? null : g; }
        int verbs = 0;
        Matcher v = VERB.matcher(t);
        while (v.find()) verbs++;
        boolean screen = SCREEN_WORD.matcher(t).find();
        if (screen && (verbs >= 3 || (verbs >= 2 && (THEN.matcher(t).find() || CART.matcher(t).find())))) return t;
        return null;
    }

    // ---------- numbers on screen ----------

    private static final String WORDS = "one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|thirteen|fourteen|fifteen|sixteen|seventeen|eighteen|nineteen|twenty";
    private static final Pattern SHOW_NUMBERS = Pattern.compile("^(?:show|display|put|give)\\s+(?:me\\s+)?(?:the\\s+)?(?:numbers|number|labels|grid)(?:\\s+on\\s+(?:the\\s+)?screen)?$|^(?:number|label)\\s+(?:the\\s+)?(?:screen|buttons)$");
    private static final Pattern HIDE_NUMBERS = Pattern.compile("^(?:hide|remove|clear|close)\\s+(?:the\\s+)?(?:numbers|number|labels|grid)$");
    private static final Pattern TAP_NUMBER = Pattern.compile("^(?:tap|click|press|select|open|choose)?\\s*(?:on\\s+)?(?:number\\s+|no\\s+|item\\s+)?(\\d{1,2}|" + WORDS + ")$");

    public static boolean showNumbers(String t) { return SHOW_NUMBERS.matcher(clean(t)).matches(); }
    public static boolean hideNumbers(String t) { return HIDE_NUMBERS.matcher(clean(t)).matches(); }

    /** "tap 5", "number 12", "click seven", or just "5". 0 if the words are not a number tap. */
    public static int tapNumber(String t) {
        Matcher m = TAP_NUMBER.matcher(clean(t));
        if (!m.matches()) return 0;
        String n = m.group(1);
        if (Character.isDigit(n.charAt(0))) return Integer.parseInt(n);
        String[] w = WORDS.split("\\|");
        for (int i = 0; i < w.length; i++) if (w[i].equals(n)) return i + 1;
        return 0;
    }

    // ---------- gestures ----------

    private static final Pattern SWIPE = Pattern.compile("^(?:swipe|scroll|slide|move)\\s+(?:to\\s+(?:the\\s+)?)?(left|right)(?:\\s+(?:side|please))?$|^(?:next|previous)\\s+(?:photo|picture|image|page|tab|story)$");

    /** "swipe left" -> "left", "next photo" -> "left", "previous photo" -> "right". Null otherwise. */
    public static String swipe(String t) {
        String c = clean(t);
        Matcher m = SWIPE.matcher(c);
        if (!m.matches()) return null;
        if (m.group(1) != null) return m.group(1);
        return c.startsWith("next") ? "left" : "right";
    }

    private static final Pattern LONG_PRESS = Pattern.compile("^(?:long press|long tap|press and hold|hold)\\s+(?:on\\s+)?(?:the\\s+)?(.+)$");

    /** "long press Ravi" -> "ravi". Null otherwise. */
    public static String longPress(String t) {
        Matcher m = LONG_PRESS.matcher(clean(t));
        return m.matches() ? m.group(1).trim() : null;
    }

    // ---------- safety ----------

    /** Buttons whose tap sends, pays, buys, deletes, calls or can't be undone. Jarvis asks "Shall I?" first. */
    private static final Pattern SENSITIVE = Pattern.compile("(?i).*\\b(?:send|sent|post|publish|share|tweet|reply|submit|pay|payment|buy|purchase|order|place order|checkout|check out|proceed|book now|book|booking|request|reserve|"
            + "subscribe|donate|transfer|cancel|cancel order|return|refund|replace|delete|remove|erase|clear all|clear data|uninstall|install|reset|format|factory|block|report|unfriend|unfollow|leave group|exit group|"
            + "call|video call|join|join now|confirm|accept|agree|allow|grant|sign out|log out|logout|sign in|log in|login|password|forward|archive|discard|deactivate)\\b.*");

    public static boolean sensitive(String label) { return label != null && (SENSITIVE.matcher(label).matches() || RiskWords.in(label)); }

    /** Codes Jarvis never types for the agent: OTPs, PINs, card or account numbers (4+ digits on their own). */
    private static final Pattern SECRET = Pattern.compile("^[\\d\\s-]{4,}$");

    public static boolean looksSecret(String text) { return text != null && SECRET.matcher(text.trim()).matches(); }

    /** "my password is hunter2", "the otp is 4567", "pin: 1234": a secret said in words, never typed or kept. */
    private static final Pattern SECRET_PHRASE = Pattern.compile("(?i)\\b(?:password|passcode|passwd|pin|mpin|upi pin|atm pin|otp|cvv)\\s*(?:is|=|:|hai|ga)\\s*\\S+");

    public static boolean saysSecret(String text) { return text != null && (looksSecret(text) || SECRET_PHRASE.matcher(text).find()); }

    private static final Pattern LONG_DIGITS = Pattern.compile("\\d[\\d\\s-]{2,}\\d");
    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+\\.[\\w.]+");

    /**
     * Hides what Gemini doesn't need before screen text leaves the phone: numbers with 4 or more
     * digits (OTPs, phone, card and account numbers) and e-mail addresses.
     */
    public static String redact(String s) {
        if (s == null) return "";
        String r = EMAIL.matcher(s).replaceAll("[email]");
        Matcher m = LONG_DIGITS.matcher(r);
        StringBuffer b = new StringBuffer();
        while (m.find()) {
            int digits = m.group().replaceAll("\\D", "").length();
            m.appendReplacement(b, digits >= 4 ? "[number]" : Matcher.quoteReplacement(m.group()));
        }
        m.appendTail(b);
        return b.toString();
    }

    /** "stop", "cancel", "enough": ends the agent's job. */
    public static boolean isStop(String t) {
        return clean(t).matches("(?:stop|cancel|enough|leave it|stop it|abort|quit|no stop|halt)(?: it| now| jarvis| boss| please)*");
    }

    static String clean(String t) {
        String s = t == null ? "" : t.toLowerCase(Locale.ROOT).replaceAll("[.!?,]+", " ").replaceAll("\\s+", " ").trim();
        return s.replaceFirst("^(?:hey\\s+)?(?:jarvis|kalki)\\s+", "").replaceFirst("^(?:please|can you|ok|okay)\\s+", "");
    }

    /**
     * Whether a blind screen tap (the fallback when a node can't be clicked) is safe: something Jarvis may control is
     * on screen (controlRoot()), and neither the node's app nor the app in front is a money or password app
     * (WhatsAppSender.blocked(), the same check). Pure.
     */
    static boolean tapSafe(boolean nodeOffLimits, boolean frontOffLimits, boolean controllable) {
        return controllable && !nodeOffLimits && !frontOffLimits;
    }

    // ---------- what the Stop button shows while a job runs ----------

    /**
     * The short line on the Stop button while the agent works, so the owner can watch each step: "Step 3: tapping Search".
     * Typed words are shown only as "typing", because they may be private. Never more than about 40 characters.
     */
    public static String caption(int step, String action, String label, String direction) {
        String a = action == null ? "" : action.trim().toLowerCase(Locale.ROOT);
        String l = label == null ? "" : redact(label.replaceAll("\\s+", " ").trim());
        if (l.length() > 22) l = l.substring(0, 21).trim() + "…";
        String what;
        switch (a) {
            case "tap": what = l.isEmpty() ? "tapping" : "tapping " + l; break;
            case "long_press": what = l.isEmpty() ? "pressing and holding" : "holding " + l; break;
            case "type": what = "typing"; break;
            case "scroll": what = "scrolling " + (direction != null && direction.matches("down|up|left|right") ? direction : "down"); break;
            case "back": what = "going back"; break;
            case "home": what = "going home"; break;
            case "open_app": what = l.isEmpty() ? "opening an app" : "opening " + l; break;
            case "wait": what = "waiting for the screen"; break;
            case "ask": what = "asking you"; break;
            case "done": what = "done"; break;
            default: what = "looking at the screen";
        }
        return step <= 0 ? what.substring(0, 1).toUpperCase(Locale.ROOT) + what.substring(1) : "Step " + step + ": " + what;
    }

    // ---------- changing direction mid-job, and pointing at a button ----------

    private static final Pattern GO_ON = Pattern.compile("^(?:carry on|continue|go on|keep going|resume|go ahead|you can continue|chalo|chalo aage|aage badho|continue karo|jari rakho|kanisagu|cheyyi)(?: please| boss| jarvis)*$");
    private static final Pattern NEW_WAY = Pattern.compile("^(?:actually|instead|no|nahi|nahin|wait|also|and also|make it|change it to|change that to|not that|use|choose|pick|select|try|rather|but)\\b[ ,]*(.{2,120})$");

    /**
     * What the owner said after interrupting a running job with "Hey Jarvis": "" to carry on as before, the new direction
     * ("actually search for red shoes") to carry on that way, or null when the words are a new command, not about the job.
     */
    public static String redirect(String heard) {
        String t = clean(heard);
        if (t.isEmpty() || isStop(t)) return null;
        if (GO_ON.matcher(t).matches()) return "";
        return NEW_WAY.matcher(t).matches() ? t : null;
    }

    private static final Pattern POINT = Pattern.compile("^(?:where(?:'s| is)|show me|point (?:to|at)|highlight|circle)\\s+(?:the\\s+)?(.{2,40}?)\\s+(?:button|icon|option|tab|link|box|switch|toggle)(?:\\s+on (?:the |this )?screen)?$"
            + "|^(?:where(?:'s| is)|show me|point (?:to|at)|highlight|circle)\\s+(?:the\\s+)?(.{2,40}?)\\s+on (?:the |this )?screen$"
            + "|^(.{2,40}?)\\s+(?:button|icon|option)\\s+(?:kahan|kaha|kidhar|ekkada)\\s*(?:hai|he|undi)?$");

    /** "where is the search button", "show me the settings icon", "share button kahan hai": the label to circle, or null. */
    public static String pointAt(String heard) {
        Matcher m = POINT.matcher(clean(heard));
        if (!m.matches()) return null;
        for (int g = 1; g <= 3; g++) if (m.group(g) != null) return m.group(g).trim();
        return null;
    }

    /** A job typed on Jarvis's page ("agent: order milk on blinkit"): the goal, or null. Pure words only; the caller checks the phone. */
    public static String typedGoal(String typed) {
        String g = goal(typed);
        return g != null ? g : appTask(typed);
    }
}
