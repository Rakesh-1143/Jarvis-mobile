package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Tea or coffee, you choose", "should I have pizza or burger", "pick a name from Ravi, Priya and Amit": Jarvis picks one
 * at random and says so. Also times tables: "7 times table", "17 ka table". Offline, plain Java (unit-tested).
 * "Should I" is only for food, films, clothes and the like: never medicine or anything risky.
 */
final class Chooser {
    private Chooser() { }

    private static final Pattern SHOULD = Pattern.compile("^should i (?:eat|have|drink|order|cook|make|watch|wear|play|read|listen to|go to|buy) (.+? or .+)$");
    private static final Pattern PICK = Pattern.compile("^(?:choose|pick|select|decide)(?=.* or .*| (?:one|any one|for me|some(?:one|body)|a name|a person|a winner|between|from|among|out of)\\b)(?! up\\b)(?: (?:one|for me|one for me|any one|someone|somebody|a name|a person|one name|one person|a winner))?(?: (?:between|from|among|out of|of))? (?!number\\b|a (?:random )?number\\b|\\d+ (?:and|to) \\d+$)(.+? (?:or|and) .+)$");
    private static final Pattern YOU = Pattern.compile("^(.+? or .+?),? (?:you (?:choose|pick|decide|select)|choose one|pick one|choose for me|decide for me|pick for me|tum batao|tum choose karo|nuvve cheppu)$");
    private static final Pattern RISKY = Pattern.compile("\\b(?:medicine|tablets?|pills?|dose|surgery|paracetamol|ibuprofen|antibiotics?|insulin|drugs?|drive|die|kill|hurt|shares?|stocks?|crypto|bitcoin|loan|bet|divorce|abortion|poison|gun|knife)\\b");
    private static final Pattern TABLE = Pattern.compile("^(?:(?:tell|say|read|give|teach|show)(?: me)? )?(?:the )?(?:(?:multiplication )?table (?:of|for) (\\d{1,3})|(\\d{1,3})(?:'s)? (?:times |multiplication |ka |va |wa )?(?:table|tables|pahada|pahaada|ekkam))(?: (?:batao|sunao|bolo|cheppu))?$");

    static String[] parse(String t) {
        if (t.contains("table") || t.contains("pahada") || t.contains("pahaada") || t.contains("ekkam")) {
            Matcher m = TABLE.matcher(t);
            if (m.matches()) return LifeLog.info("pick|table:" + (m.group(1) != null ? m.group(1) : m.group(2)));
        }
        if (!t.contains(" or ") && !t.contains(" and ")) return null;
        Matcher m = SHOULD.matcher(t);
        String from = m.matches() ? m.group(1) : (m = PICK.matcher(t)).matches() ? m.group(1) : (m = YOU.matcher(t)).matches() ? m.group(1) : null;
        if (from == null || from.matches("(?:between |from )?\\d+ and \\d+") || RISKY.matcher(from).find()) return null;
        // Speech has no commas: "from ravi priya and amit" is three names, but "ice cream and tea" is two things.
        List<String> options = options(from, t.matches("^(?:choose|pick|select|decide) (?:someone|somebody|a name|a person|one name|one person|a winner)\\b.*"));
        return options == null ? null : LifeLog.info("pick|" + String.join(";", options));
    }

    /** The choices, or null when these aren't 2 to 12 short ones. */
    static List<String> options(String from, boolean names) {
        List<String> out = new ArrayList<>();
        for (String part : from.split("\\s*,\\s*(?:or |and )?|\\s+(?:or|and)\\s+")) {
            String p = part.trim().replaceFirst("^(?:the|a|an|some|between) ", "");
            if (p.isEmpty()) continue;
            if (p.split(" ").length > (names ? 12 : 4) || p.contains(";")) return null;
            if (names) out.addAll(java.util.Arrays.asList(p.split(" "))); else out.add(p);
        }
        return out.size() < 2 || out.size() > 12 ? null : out;
    }

    static String answer(String payload, Random r) {
        if (payload.startsWith("table:")) return table(Integer.parseInt(payload.substring(6)));
        String[] o = payload.split(";");
        return "I pick " + o[r.nextInt(o.length)] + ", Boss.";
    }

    static String table(int n) {
        StringBuilder b = new StringBuilder("The ").append(n).append(" times table, Boss: ");
        for (int i = 1; i <= 10; i++) b.append(i == 1 ? "" : i == 10 ? " and " : ", ").append(n * i);
        return b.append(".").toString();
    }
}
