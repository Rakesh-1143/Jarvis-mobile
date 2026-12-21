package com.growthos.jarvis;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Everyday jobs said without an app: "book a movie ticket for tonight" goes to BookMyShow, "book a train ticket to
 * Chennai" to IRCTC, "check my PNR status" to IRCTC, "find me a cheap flight to Delhi" to MakeMyTrip, "book a bus to
 * Bangalore" to redBus, "order medicines" to PharmEasy. With agent mode ready the agent does the steps (and still stops
 * before any payment); without it, Jarvis opens that app so the job starts in the right place. Plain Java (unit-tested).
 */
final class AppJobs {
    private AppJobs() { }

    /** An app is already named: the agent's apps and the other usual booking apps ("on paytm", "via cleartrip"). */
    private static final Pattern HAS_APP = Pattern.compile("\\b(?:on|from|in|using|through|via|with)\\s+(?:the\\s+)?(?:" + AgentRules.SHOP_APPS
            + "|book my show|make my trip|big basket|pharmeasy|1mg|tata 1mg|netmeds|apollo|paytm|cleartrip|goibibo|ixigo|confirmtkt|abhibus|pvr|inox|google)\\b");
    private static final String[][] JOBS = {
            {"^(?:book|get|buy|find)\\s+(?:me\\s+)?(?:a|an|one|two|three|four|\\d)?\\s*(?:movie|film|cinema)\\s+tickets?\\b.*", "bookmyshow"},
            {"^(?:book|get|buy|find)\\s+(?:me\\s+)?(?:a|an|one|two|\\d)?\\s*(?:train|railway|rail)\\s+tickets?\\b.*|^book\\s+(?:a\\s+)?train\\s+to\\s+.+", "irctc"},
            {"^check\\s+(?:my\\s+|the\\s+)?pnr(?:\\s+status)?(?:\\s+.{1,20})?$|^(?:what(?:'s| is)\\s+)?(?:my\\s+)?pnr\\s+status$", "irctc"},
            {"^(?:book|get|buy|find)\\s+(?:me\\s+)?(?:a|an|one|two|\\d)?\\s*bus\\s+tickets?\\b.*|^book\\s+(?:a\\s+)?bus\\s+to\\s+.+", "redbus"},
            {"^(?:book|get|buy|find|search)\\s+(?:me\\s+)?(?:a|an|one|two|\\d)?\\s*(?:cheap|cheapest|direct)?\\s*flights?(?:\\s+tickets?)?\\s+(?:to|from|for)\\s+.+", "makemytrip"},
            {"^(?:order|buy|get)\\s+(?:me\\s+)?(?:my\\s+|some\\s+)?(?:medicines?|medicine|tablets|meds)\\b.*", "pharmeasy"}};
    /**
     * "book an uber to the airport", "get me an ola to office", "call a rapido to the metro station": the ride app named as
     * the ride itself. The agent books it in that app (and still asks before the tap that books or pays).
     */
    private static final Pattern RIDE_NAMED = Pattern.compile("^(?:book|get|get\\s+me|call|order|request)\\s+(?:me\\s+)?(?:an?\\s+|one\\s+)?(uber|ola|rapido)"
            + "(?:\\s+(cab|taxi|auto|ride|bike|car|go|mini|sedan|moto))?\\s+((?:to|for|till)\\s+.{2,50})$");
    private static final Pattern[] JOB = new Pattern[JOBS.length];
    static { for (int i = 0; i < JOBS.length; i++) JOB[i] = Pattern.compile(JOBS[i][0]); }

    /** The words with the usual app added ("... on irctc"), or the words as they were. */
    static String withApp(String t) {
        if (t == null || t.length() > 90) return t;
        Matcher r = RIDE_NAMED.matcher(t);
        if (r.matches()) return "book a " + (r.group(2) == null ? r.group(1).equals("rapido") ? "ride" : "cab" : r.group(2)) + " " + r.group(3) + " on " + r.group(1);
        if (HAS_APP.matcher(t).find()) return t;
        for (int i = 0; i < JOB.length; i++) if (JOB[i].matcher(t).matches()) return t + " on " + JOBS[i][1];
        return t;
    }

    private static final Pattern APP_AT_END = Pattern.compile("\\s(?:on|from|in|using|through|via|with)\\s+(?:the\\s+)?(.+?)(?:\\s+app)?$");

    /** The app a job names (or the usual app for it), for opening when the agent can't run; null when the words are no app job. */
    static String app(String heard) {
        String task = AgentRules.appTask(heard);
        if (task == null) return null;
        Matcher m = APP_AT_END.matcher(task);
        if (!m.find()) return null;
        String a = m.group(1);
        return a.equals("book my show") ? "bookmyshow" : a.equals("make my trip") ? "makemytrip" : a.equals("big basket") ? "bigbasket" : a;
    }
}
