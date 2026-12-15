package com.growthos.jarvis;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A few everyday sentences in Hindi and Telugu that were not understood before, used by {@link Everyday#parse}:
 * <ul>
 * <li>the shopping list: "list mein anda add karo", "shopping list mein kya hai", "list se anda hatao",
 * "shopping list clear karo", "list lo em undi", "list nundi paalu teeseyi" (English "add eggs to my shopping list"
 * is {@link VoiceCommand#list}; this only gives the same LIST_ commands, kept in {@link Lists});</li>
 * <li>"light on karo" / "light jalao" / "light bujhao" / "light veyyi" = the torch (only a bare "light", never
 * "lights", "night light", "light mode" or "dark mode");</li>
 * <li>"pause the timer" / "resume the timer": the Clock app's timer can't be paused from outside, so an honest
 * answer instead of "I didn't get that";</li>
 * <li>"remind me to drink water every 2 hours": reminders repeat only daily or weekly, so an honest answer that
 * offers what works.</li>
 * </ul>
 * Whole-sentence rules only, so no sentence that already worked changes meaning. Plain Java (RoundTwelveListTest).
 */
final class HandyVoice {
    private HandyVoice() { }

    private static final String HI_DO = "(?:karo|kar do|kardo|kar|kijiye|kariye|karna|kar dena|do|dena|dijiye)";
    private static final String TE_DO = "(?:cheyyi|cheyi|chey|cheyandi|chesey|cheseyi|cheyyandi)";
    private static final String NAME = "(?:(?:meri|mera|my|naa|na|the)\\s+)?(?:(shopping|grocery|groceries|kirana|saman ki|saamaan ki|samaan ki|to ?do|kaam ki)\\s+)?list";
    private static final String IN = "(?:mein|me|main|men|par|pe)";

    // ---------- the list ----------
    private static final Pattern ADD = Pattern.compile("^" + NAME + "\\s+" + IN + "\\s+(.+?)\\s+(?:add|daal|dal|likh|jod|jodo|daalo|dalo|likho)(?:\\s+" + HI_DO + ")?$"
            + "|^" + NAME + "\\s+lo\\s+(.+?)\\s+(?:add\\s+" + TE_DO + "|raayi|rasi pettu|raasi pettu|pettu|cherchu|kalupu)$");
    private static final Pattern ADD_ITEM_FIRST = Pattern.compile("^(.+?)\\s+(?:ko\\s+|ni\\s+)?" + NAME + "\\s+(?:" + IN + "|lo)\\s+(?:add|daal|dal|likh|jod|jodo|daalo|dalo|likho|raayi|rasi pettu|pettu|cherchu)(?:\\s+(?:" + HI_DO + "|" + TE_DO + "))?$");
    private static final Pattern READ = Pattern.compile("^" + NAME + "\\s+" + IN + "\\s+(?:kya|kya kya|kia)\\s+(?:hai|he|h|hain|likha hai)$"
            + "|^" + NAME + "\\s+(?:batao|bata do|sunao|suna do|padho|padh do|padh ke sunao|dikhao|dikha do|cheppu|cheppandi|chadivi vinipinchu|chadavu|chupinchu)$"
            + "|^" + NAME + "\\s+lo\\s+(?:em|emi|emiti|enti|emunnayi)(?:\\s+(?:undi|unnayi|unnai|unnadi))?$");
    private static final Pattern REMOVE = Pattern.compile("^" + NAME + "\\s+(?:se|say|nundi|nunchi)\\s+(.+?)\\s+(?:hatao|hata do|nikalo|nikal do|kaato|kaat do|remove\\s+" + HI_DO + "|delete\\s+" + HI_DO
            + "|teeseyi|teesey|tiseyi|teeyi|remove\\s+" + TE_DO + "|delete\\s+" + TE_DO + ")$");
    private static final Pattern CLEAR = Pattern.compile("^(?:poori\\s+|puri\\s+|saari\\s+|motham\\s+)?" + NAME + "\\s+(?:ko\\s+|ni\\s+)?(?:clear|khali|khaali|saaf|delete|mita|mitao|mita do)(?:\\s+(?:" + HI_DO + "|" + TE_DO + "))?$"
            + "|^" + NAME + "\\s+(?:motham|antha|anni)\\s+(?:teeseyi|clear\\s+" + TE_DO + "|delete\\s+" + TE_DO + ")$");
    /** Things that are no shopping item: "ravi ko contact list mein add karo", "gaana play list mein daalo". */
    private static final Pattern NOT_ITEMS = Pattern.compile(".*\\b(?:contact|contacts|play|song|songs|gaana|gana|music|wish|black|call|reading|whatsapp|group)\\b.*");

    // ---------- the torch ----------
    private static final Pattern LIGHT = Pattern.compile("^(?:the\\s+|phone\\s+(?:ki|ka)\\s+|mobile\\s+(?:ki|ka)\\s+)?light\\s+(?:ko\\s+|ni\\s+)?"
            + "(on|chalu|jalao|jala do|jala|start|off|band|bandh|bujhao|bujha do|bujha)(?:\\s+(?:" + HI_DO + "|" + TE_DO + "))?$"
            + "|^(?:the\\s+)?light\\s+(?:ni\\s+)?(veyyi|veyi|vey|veyandi|teeyi|teeseyi|aapu|apu|aapandi|aarpu|arpu|aarpandi)$");

    // ---------- the timer ----------
    private static final Pattern TIMER_PAUSE = Pattern.compile("^(?:please\\s+)?(?:pause|hold|freeze)\\s+(?:the\\s+|my\\s+|this\\s+|that\\s+)?timer$"
            + "|^(?:please\\s+)?(?:resume|unpause|un-pause|continue)\\s+(?:the\\s+|my\\s+|this\\s+|that\\s+)?timer$"
            + "|^(?:the\\s+|my\\s+)?timer\\s+(?:ko\\s+|ni\\s+)?(?:pause|resume|hold|unpause|continue|phir se chalu|wapas chalu|dobara chalu)(?:\\s+(?:" + HI_DO + "|" + TE_DO + "))?$");

    // ---------- reminders every few hours ----------
    private static final String N = "(\\d{1,3}|an?|one|ek|do|teen|char|chaar|half an?|aadhe|aadha)?";
    private static final String UNIT = "(hours?|hrs?|minutes?|mins?|ghante|ghanta|ghanton|minat|gantaku|gantalaku|gantala ki|ganta ki|nimishalaku|nimishaniki|ganta|gantalu)";
    private static final Pattern EVERY = Pattern.compile("^remind me\\s+(?:to\\s+)?(.+?)\\s+every\\s+" + N + "\\s*" + UNIT + "$"
            + "|^remind me\\s+every\\s+" + N + "\\s*" + UNIT + "\\s+(?:to\\s+)?(.+)$"
            + "|^every\\s+" + N + "\\s*" + UNIT + "\\s+remind me\\s+(?:to\\s+)?(.+)$"
            + "|^(?:har|prathi|prati)\\s+" + N + "\\s*" + UNIT + "\\s+(?:mujhe\\s+|muje\\s+|naaku\\s+|naku\\s+)?(.+?)\\s+(?:(?:ki|ka|ke)\\s+)?"
            + "(?:yaad dilana|yaad dila dena|yaad dilao|yaad dila do|remind karna|remind karo|remind kar dena|gurtu cheyyi|gurthu cheyyi|gurtu chey|gurthu chey|remind cheyyi)$"
            + "|^(?:har|prathi|prati)\\s+" + N + "\\s*" + UNIT + "\\s+(?:mujhe\\s+|muje\\s+|naaku\\s+|naku\\s+)?(?:yaad dilana|yaad dila dena|yaad dilao|remind karna|remind karo|gurtu cheyyi|gurthu cheyyi)\\s+(?:ki\\s+|ke\\s+)?(.+)$");

    /** {type, target, message} for {@link Everyday#parse}, or null. */
    static String[] parse(String t) {
        if (t == null || t.isEmpty()) return null;
        Matcher m;
        if ((m = ADD.matcher(t)).matches()) {
            String name = m.group(1) != null ? m.group(1) : m.group(3), items = m.group(2) != null ? m.group(2) : m.group(4);
            return listCmd("LIST_ADD", name, items, "shopping");
        }
        if ((m = ADD_ITEM_FIRST.matcher(t)).matches()) return listCmd("LIST_ADD", m.group(2), m.group(1), "shopping");
        if ((m = READ.matcher(t)).matches()) {
            String name = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3);
            return new String[]{"LIST_READ", listName(name, "shopping"), ""};
        }
        if ((m = REMOVE.matcher(t)).matches()) return listCmd("LIST_REMOVE", m.group(1), m.group(2), "");
        if ((m = CLEAR.matcher(t)).matches()) return new String[]{"LIST_CLEAR", listName(m.group(1) != null ? m.group(1) : m.group(2), "shopping"), ""};
        if ((m = LIGHT.matcher(t)).matches()) {
            String w = m.group(1) != null ? m.group(1) : m.group(2);
            return new String[]{"TORCH", w.matches("on|chalu|jala.*|start|vey.*") ? "on" : "off", ""};
        }
        if (TIMER_PAUSE.matcher(t).matches()) return new String[]{"INFO", "handy:timer_pause", ""};
        if ((m = EVERY.matcher(t)).matches()) {
            String n = null, unit = null, task = null;
            for (int g = 1; g <= m.groupCount(); g += 3) {
                if (m.group(g + 1) == null && m.group(g) == null && m.group(g + 2) == null) continue;
                // groups come as (task, n, unit) in the first form and (n, unit, task) in the others
                if (g == 1) { task = m.group(1); n = m.group(2); unit = m.group(3); } else { n = m.group(g); unit = m.group(g + 1); task = m.group(g + 2); }
                break;
            }
            if (unit == null || task == null) return null;
            String every = every(n, unit);
            return every == null ? null : new String[]{"INFO", "handy:every:" + every, cleanTask(task)};
        }
        return null;
    }

    private static String[] listCmd(String type, String name, String items, String dflt) {
        List<String> list = Lists.items(items.replaceAll("\\s+(?:aur|or|mariyu|inka|inkaa|ani)\\s+", " and "));
        if (list.isEmpty() || NOT_ITEMS.matcher(items).matches()) return null;
        return new String[]{type, listName(name, dflt), String.join(" | ", list)};
    }

    /** "kaam ki" / "to do" → the to-do list; any other name said (or none) → the shopping list ("" for "from any list"). */
    static String listName(String name, String dflt) {
        if (name == null) return dflt;
        return name.matches("to ?do|kaam ki") ? "to-do" : "shopping";
    }

    /** "2", "hours" → "2 hours"; "", "hour" → "1 hour"; "half an", "hour" → "30 minutes". Null for 0 or a nonsense length. */
    static String every(String n, String unit) {
        String u = unit.trim();
        boolean hours = u.matches("h.*|ghant.*|gant.*");
        int k;
        String w = n == null ? "" : n.trim();
        if (w.matches("half an?|aadhe|aadha")) { if (!hours) return null; return "30 minutes"; }
        if (w.isEmpty() || w.matches("an?|one|ek")) k = 1;
        else if (w.equals("do")) k = 2;
        else if (w.equals("teen")) k = 3;
        else if (w.matches("char|chaar")) k = 4;
        else k = Integer.parseInt(w);
        if (k <= 0 || (hours && k > 23) || (!hours && k > 600)) return null;
        return k + (hours ? " hour" : " minute") + (k == 1 ? "" : "s");
    }

    /** "paani peene" stays; a leading "to" or "ki" is dropped. */
    private static String cleanTask(String task) {
        return task.trim().replaceFirst("^(?:to|ki|ke|ka|mein|me|main|lo)\\s+", "").replaceFirst("\\s+(?:ki|ka|ke|ani)$", "").trim();
    }

    /** What Jarvis says for an INFO target starting "handy:". */
    static String answer(String target, String message) {
        if (target.equals("handy:timer_pause"))
            return "I can't pause the Clock app's timer, Boss. I can cancel it, set a new one, or tell you the time left.";
        if (target.startsWith("handy:every:")) {
            String every = target.substring(12);
            String task = message == null || message.isEmpty() ? "" : " to " + message;
            String once = every.startsWith("1 ") ? "in 1 " + every.substring(2) : "in " + every;
            return "Boss, I can't repeat a reminder every " + (every.startsWith("1 ") ? every.substring(2) : every) + " yet. I can remind you once " + once
                    + ", or every day at a time you choose. Say: remind me " + once + task + ".";
        }
        return "Sorry Boss, I didn't get that.";
    }
}
