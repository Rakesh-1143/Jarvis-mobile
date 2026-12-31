package com.growthos.jarvis;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Jarvis explaining itself by voice, briefly:
 * <ul>
 * <li>"what commands do you know", "kya kya kar sakte ho", "help karo": the short help (HELP), with more examples
 * by group in a notification;</li>
 * <li>"setup check", "kya sab theek hai", "why aren't you working": the setup health check, spoken
 * (READINESS, target "check"; see {@link SetupHealth#spokenCheck});</li>
 * <li>"open Jarvis setup", "open settings of Jarvis", "open Jarvis setup AI key": the setup screen, at the right
 * section (READINESS, target "open" or "open:ai").</li>
 * </ul>
 * Whole sentences only, for sentences that were not understood (or were read as opening an app called "jarvis
 * setup"). Plain Java (SpokenHelpTest, SpokenHelpProbeTest).
 */
final class SpokenHelp {
    private SpokenHelp() { }

    static final String CHECK = "check", OPEN = "open";

    private static final String NAME = "(?:jarvis|kalki)";

    private static final Pattern HELP = Pattern.compile("^(?:what|which)\\s+(?:all\\s+)?(?:commands|things)\\s+(?:do|can)\\s+you\\s+(?:know|understand|do|take)$"
            + "|^what\\s+(?:all\\s+)?(?:commands|things)\\s+can\\s+i\\s+(?:say|give|use|ask)(?:\\s+you)?$|^what\\s+are\\s+you\\s+(?:able to do|capable of|good at)$"
            + "|^(?:list|tell me|show me)\\s+(?:all\\s+)?(?:your|the)\\s+commands$|^how\\s+(?:do|can|should)\\s+i\\s+use\\s+(?:you|jarvis|this app)$|^how\\s+does\\s+(?:this|jarvis)\\s+work$"
            + "|^(?:help|madad)\\s+(?:karo|kar do|kijiye|chahiye|cheyyi|cheyandi)$|^(?:mujhe\\s+)?help\\s+chahiye$"
            + "|^(?:tum\\s+|aap\\s+|jarvis\\s+)?kya\\s+kya\\s+(?:kar sakte ho|kar sakta hai|kar sakti ho|kar sakte hain)$|^(?:tum|aap)\\s+kya\\s+kar\\s+sakte\\s+ho$");

    private static final Pattern CHECK_P = Pattern.compile("^(?:run\\s+(?:a\\s+|the\\s+)?)?(?:setup|set up)\\s+(?:check|test)$|^(?:do\\s+(?:a\\s+)?)?health\\s+check$"
            + "|^is\\s+(?:everything|all|jarvis|my setup|the setup)\\s+(?:okay|ok|fine|alright|all right|working|set|good)(?:\\s+now)?$|^are\\s+you\\s+(?:okay|ok|working)(?:\\s+properly)?$"
            + "|^why\\s+(?:aren't|arent|are not)\\s+you\\s+working(?:\\s+properly)?$|^why\\s+are\\s+you\\s+not\\s+working\\s+properly$|^why\\s+(?:isn't|isnt|is not)\\s+" + NAME + "\\s+working(?:\\s+properly)?$|^why\\s+is\\s+" + NAME + "\\s+not\\s+working\\s+properly$"
            + "|^why\\s+(?:don't|dont|do not|won't|wont)\\s+you\\s+work(?:\\s+properly)?$|^why\\s+is\\s+nothing\\s+working$|^(?:you(?:'re| are)|jarvis is)\\s+not\\s+working(?:\\s+properly)?$"
            + "|^(?:kya\\s+)?(?:sab|sabh|sab kuch)\\s+(?:theek|thik|set|sahi|ok|okay)\\s+(?:hai|he|h)(?:\\s+kya)?$|^(?:setup|jarvis)\\s+(?:theek|thik|sahi)\\s+(?:hai|he)(?:\\s+kya)?$"
            + "|^(?:tum|jarvis)\\s+kaam\\s+kyun\\s+nahi\\s+kar\\s+(?:rahe|raha)\\s+(?:ho|hai)$"
            + "|^(?:anni|antha|setup antha|setup)\\s+(?:set ayyaya|set ayyinda|okay na|ok na|baagundaa|bagunda)$");

    private static final String SECTION = "(ai(?: service)?(?: and key)?|ai key|api key|key|basics?|permissions?|hey jarvis|wake word|voice|listening|screen jobs?|always on|battery|background|memory|lessons|advanced)";
    private static final String SETUP = "(?:setup|set up|settings?|setting page|setup page|setup screen|settings page|settings screen)";

    private static final Pattern OPEN_P = Pattern.compile("^(?:open|show(?:\\s+me)?|go to|take me to|launch)\\s+(?:the\\s+)?(?:" + NAME + "(?:'s|s)?|your)\\s+" + SETUP
            + "(?:\\s+(?:for|at|to|under|in)?\\s*(?:the\\s+)?" + SECTION + "(?:\\s+(?:section|part|settings))?)?$"
            + "|^(?:open|show(?:\\s+me)?|go to|take me to)\\s+(?:the\\s+)?" + SETUP + "\\s+(?:of|for|in)\\s+" + NAME + "$"
            + "|^(?:open|show(?:\\s+me)?|go to|take me to)\\s+(?:the\\s+)?(?:" + NAME + "\\s+)?" + SECTION + "\\s+(?:setup|settings|section)(?:\\s+(?:of|for|in)\\s+" + NAME + ")?$"
            + "|^(?:" + NAME + "\\s+)?" + SETUP + "\\s+(?:kholo|khol do|open karo|open cheyyi|teruvu|open)$"
            + "|^where\\s+(?:do|can|should)\\s+i\\s+(?:put|paste|add|enter|change|save)\\s+(?:my|the|an)\\s+((?:ai|api)\\s+key)$"
            + "|^(?:open|show(?:\\s+me)?)\\s+(?:the\\s+)?(?:setup|settings)\\s+(?:of|for)$"); // "open settings of jarvis" after the name at the end was taken as a wake word

    /** {type, target} for the sentences above, or null. t is lower case, tidied. */
    static String[] parse(String t) {
        if (t == null || t.isEmpty()) return null;
        if (HELP.matcher(t).matches()) return new String[]{"HELP", ""};
        if (CHECK_P.matcher(t).matches()) return new String[]{"READINESS", CHECK};
        Matcher m = OPEN_P.matcher(t);
        if (!m.matches()) return null;
        String sec = null;
        for (int g = 1; g <= m.groupCount() && sec == null; g++) sec = m.group(g);
        String key = section(sec);
        if (sec != null && key.isEmpty()) return null; // "open jarvis key settings" with an unknown part: not ours
        // "open ai key settings" without Jarvis's name is still the AI key in Jarvis setup; but "open voice settings" or
        // "open battery settings" alone are the phone's own pages.
        if (!t.matches(".*\\b(?:" + NAME + "|your|where|of|for)\\b.*") && !SetupHealth.SEC_AI.equals(key)) return null;
        return new String[]{"READINESS", key.isEmpty() ? OPEN : OPEN + ":" + key};
    }

    /** The setup section a spoken part names ("api key" -> "ai"); "" for none or unknown. */
    static String section(String spoken) {
        if (spoken == null) return "";
        String s = spoken.toLowerCase(Locale.ROOT).trim();
        if (s.matches("ai.*|api key|key")) return SetupHealth.SEC_AI;
        if (s.matches("basics?|permissions?")) return SetupHealth.SEC_BASICS;
        if (s.matches("hey jarvis|wake word|voice|listening")) return SetupHealth.SEC_VOICE;
        if (s.matches("screen jobs?")) return SetupHealth.SEC_SCREEN;
        if (s.matches("always on|battery|background")) return SetupHealth.SEC_ALWAYS;
        if (s.matches("memory|lessons")) return SetupHealth.SEC_MEMORY;
        if (s.equals("advanced")) return SetupHealth.SEC_ADVANCED;
        return "";
    }

    /** READINESS with no target was said as "finish the setup" or "what do you still need": then the page opens too. */
    private static final Pattern FIX_WORDS = Pattern.compile("\\b(?:finish|complete|do the setup|do my setup|do setup|set ?up everything|automat\\w*|need|missing|kavali|chahiye)\\b");

    /** True when the READINESS sentence asks Jarvis to fix things (open the next page), not only to say what is wrong. */
    static boolean fixMode(String target, String heard) {
        if (target != null && !target.isEmpty()) return false;
        return heard != null && FIX_WORDS.matcher(heard.toLowerCase(Locale.ROOT)).find();
    }

    /** The short spoken help: what Jarvis does, examples that work today, and where more examples are. */
    static String spoken(boolean hasKey, boolean card) {
        return "Boss, I open apps, call and message people, set alarms and reminders, and control your phone and screen. "
                + "Try: call Amma, set an alarm for 6 AM, send a WhatsApp to Ravi saying I'm coming, or scroll down. "
                + (hasKey ? "You can also ask me anything, or give bigger jobs like open Amazon and search shoes. "
                        : "I know thousands of facts too, like the capital of Japan. Add an AI key under AI service and key in Jarvis setup, and I'll answer anything and do bigger jobs. ")
                + (card ? "I've put more examples in your notifications. Say is everything set up to check me." : "Say give me some examples for more, or is everything set up to check me.");
    }

    static final String CARD_TITLE = "Things you can say to Jarvis";

    /** The examples card, by group. Every example is a sentence Jarvis understands today (SpokenHelpTest). */
    static final String[][] CARD = {
            {"Phone", "call Amma", "set an alarm for 6 AM", "postpone my alarm by 30 minutes", "remind me at 8 PM to take medicine", "turn on Bluetooth", "brightness 50 percent", "silent for 2 hours", "where is my phone"},
            {"Your day", "what's on my calendar on Friday", "am I free tomorrow at 5", "will it rain on Sunday", "what's the time difference with London"},
            {"Songs and videos", "play Kesariya", "skip 30 seconds", "go to 5 minutes", "play at 1.5 speed", "send this link to Ravi"},
            {"Messages", "send a WhatsApp message to Ravi saying I'm coming", "any messages from Ravi", "read my notifications", "missed calls"},
            {"Screen", "scroll down", "go back", "type hello in the search bar", "read the screen", "what am I looking at"},
            {"Facts (no key or internet needed)", "what is the capital of Japan", "who won the world cup in 2011", "how to make tea", "when is the next holiday"},
            {"Live (needs a Gemini key)", "start live mode", "translate live between Telugu and Hindi", "start typing"},
            {"AI (needs an AI key)", "who won the match yesterday", "open your eyes", "summarize this page", "write a Python program for prime numbers", "open Amazon, search shoes and add the first one to cart"},
            {"Setup", "is everything set up", "open Jarvis setup", "what can you do"},
    };

    /** The card as lines: "Phone: call Amma · set an alarm for 6 AM · …". */
    static String cardText() {
        StringBuilder b = new StringBuilder();
        for (String[] g : CARD) {
            if (b.length() > 0) b.append('\n');
            b.append(g[0]).append(": ");
            for (int i = 1; i < g.length; i++) b.append(i == 1 ? "" : " · ").append(g[i]);
        }
        return b.toString();
    }

    /** "Opening Jarvis setup, Boss." plus, when something is missing, the top problem and where it is. */
    static String openWords(String section, String problemLine) {
        String name = SetupHealth.sectionName(section);
        String head = name.isEmpty() ? "Opening Jarvis setup, Boss." : "Opening " + name + " in Jarvis setup, Boss.";
        return problemLine == null || problemLine.isEmpty() ? head : head + " " + problemLine;
    }
}
