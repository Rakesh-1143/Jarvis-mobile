package com.growthos.jarvis;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Calendar;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "I drank a glass of water", "log two glasses of water", "paani pi liya", "neellu taagaanu": Jarvis counts today's
 * glasses on the phone; "how much water did I drink today" says the count. Only today's number is kept (no history,
 * nothing leaves the phone). Parsing and the words are plain Java (unit-tested).
 */
final class WaterLog {
    private WaterLog() { }

    private static final String COUNT = "(a|an|one|another|1|2|3|4|two|three|four|ek|do|teen)";
    private static final Pattern ADD = Pattern.compile("^(?:i\\s+(?:just\\s+)?(?:drank|had|finished|drunk)|log|add|track|count)\\s+(?:" + COUNT + "\\s+)?(?:(?:more\\s+)?(glass|glasses|cup|cups|bottle|bottles)\\s+(?:of\\s+)?)?water(?:\\s+(?:now|just now))?$"
            + "|^log my water$|^(?:" + COUNT + "\\s+)?(?:glass\\s+)?paani\\s+(?:pi liya|piya|pee liya)(?:\\s+hai)?$|^(?:oka\\s+)?(?:glass\\s+)?(?:neellu|neelu|water)\\s+(?:taagaanu|tagganu|thaagaanu|taaganu)$");
    private static final Pattern ASK = Pattern.compile("^how (?:much|many glasses of) water (?:did|have) i (?:drink|drank|drunk|had|have)(?: today)?$|^how many glasses (?:of water )?(?:today|did i drink today)$"
            + "|^(?:my\\s+)?water (?:count|intake)(?: today)?$|^aaj kitna paani piya$|^ee roju entha (?:neellu|neelu) taagaanu$");

    /** {"INFO", "moto14:water", "add:N" or "ask"}, or null. */
    static String[] parse(String t) {
        if (t == null || t.length() > 60 || !(t.contains("water") || t.contains("paani") || t.contains("neellu") || t.contains("neelu"))) return null;
        if (ASK.matcher(t).matches()) return new String[]{"INFO", "moto14:water", "ask"};
        Matcher m = ADD.matcher(t);
        if (!m.matches()) return null;
        String n = m.group(1) != null ? m.group(1) : m.group(3);
        String unit = m.group(2);
        int k = count(n);
        if (k == 1 && unit != null && unit.endsWith("s") && n == null) k = 2; // "i had glasses of water": at least two
        return new String[]{"INFO", "moto14:water", "add:" + k};
    }

    static int count(String n) {
        if (n == null) return 1;
        switch (n) {
            case "2": case "two": case "do": return 2;
            case "3": case "three": case "teen": return 3;
            case "4": case "four": return 4;
            default: return 1;
        }
    }

    static String words(int today, int added) {
        String glasses = today == 1 ? "1 glass" : today + " glasses";
        if (added > 0) return "Noted, Boss. That's " + glasses + " of water today.";
        return today == 0 ? "Boss, you haven't told me about any water today. Say: I drank a glass of water." : "You've had " + glasses + " of water today, Boss.";
    }

    static String day(long now) {
        Calendar c = Calendar.getInstance(); c.setTimeInMillis(now);
        return String.format(Locale.ROOT, "%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    static void run(Context s, String payload, java.util.function.Consumer<String> say) {
        SharedPreferences p = s.getSharedPreferences("jarvis_water", Context.MODE_PRIVATE);
        String today = day(System.currentTimeMillis());
        int had = today.equals(p.getString("day", "")) ? p.getInt("count", 0) : 0;
        int add = payload.startsWith("add:") ? Math.max(1, Math.min(4, Integer.parseInt(payload.substring(4)))) : 0;
        if (add > 0) p.edit().putString("day", today).putInt("count", Math.min(99, had + add)).apply();
        say.accept(words(Math.min(99, had + add), add));
    }
}
