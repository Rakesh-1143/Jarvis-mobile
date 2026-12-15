package com.growthos.jarvis;

import android.content.Context;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "order groceries", "order milk", "sabzi mangao", "kirana order cheyyi": with no app named, Jarvis searches in the
 * grocery app on the phone (Blinkit, Zepto, BigBasket or JioMart). With more than one, it asks which. Ordering and
 * paying stay with the owner.
 */
final class Groceries {
    private Groceries() { }

    /** Name said to the owner, then the app's package. */
    static final String[][] APPS = {
            {"blinkit", "com.grofers.customerapp"}, {"zepto", "com.zeptoconsumerapp"},
            {"bigbasket", "com.bigbasket.mobileapp"}, {"jiomart", "com.jpl.jiomart"}};

    private static final String ITEM = "(groceries|grocery|grocery items|kirana|kirana saman|saman|samaan|milk|doodh|vegetables|veggies|sabzi|sabji|fruits?|eggs?|anda|bread|curd|dahi|atta|rice|dal|onions?|tomatoes?|potatoes?|aloo|pyaz|kuragayalu|kooragayalu|paalu|palu)";
    private static final Pattern ASK = Pattern.compile("^(?:(?:can you\\s+|please\\s+)?(?:order|order me|get me)\\s+(?:some\\s+|the\\s+|my\\s+)?" + ITEM + "(?:\\s+(?:for (?:me|home|the house)|online|delivered))?)$"
            + "|^" + ITEM + "\\s+(?:order karo|order kar do|mangao|mangwa do|mangwao|order cheyyi|order chey|order cheyandi|teppinchu)$");

    /** {"INFO", "moto14:grocery", item}, or null. Plain Java (unit-tested). */
    static String[] parse(String t) {
        if (t == null || t.length() > 50) return null;
        Matcher m = ASK.matcher(t);
        if (!m.matches()) return null;
        String item = m.group(1) != null ? m.group(1) : m.group(2);
        return new String[]{"INFO", "moto14:grocery", english(item)};
    }

    /** What to search for in the app: "groceries" stays a plain word list, Hindi and Telugu words in English. */
    static String english(String item) {
        switch (item) {
            case "grocery": case "grocery items": case "kirana": case "kirana saman": case "saman": case "samaan": return "groceries";
            case "doodh": case "paalu": case "palu": return "milk";
            case "sabzi": case "sabji": case "veggies": case "kuragayalu": case "kooragayalu": return "vegetables";
            case "anda": return "eggs";
            case "dahi": return "curd";
            case "aloo": return "potatoes";
            case "pyaz": return "onions";
            default: return item;
        }
    }

    /** What to say or do: "one:<app>", "none", or "ask:Blinkit or Zepto". Plain Java (unit-tested). */
    static String pick(List<String> installed) {
        if (installed.isEmpty()) return "none";
        if (installed.size() == 1) return "one:" + installed.get(0);
        StringBuilder b = new StringBuilder("ask:");
        for (int i = 0; i < installed.size(); i++) {
            if (i > 0) b.append(i == installed.size() - 1 ? " or " : ", ");
            b.append(title(installed.get(i)));
        }
        return b.toString();
    }

    static String title(String app) {
        return app.equals("bigbasket") ? "BigBasket" : app.equals("jiomart") ? "JioMart" : Character.toUpperCase(app.charAt(0)) + app.substring(1);
    }

    static void run(WakeWordService s, String heard, String item, Runnable done) {
        List<String> have = new ArrayList<>();
        for (String[] a : APPS) if (installed(s, a[1])) have.add(a[0]);
        String p = pick(have);
        if (p.equals("none")) {
            s.remember(heard, "groceries: no grocery app");
            s.say("Boss, I couldn't find Blinkit, Zepto, BigBasket or JioMart on this phone. Say: add " + item + " to my shopping list.", done);
            return;
        }
        if (p.startsWith("ask:")) {
            s.remember(heard, "groceries: asked which app");
            s.say("Boss, " + p.substring(4) + "? Say: order " + item + " on " + title(have.get(0)) + ".", done);
            return;
        }
        String app = p.substring(4);
        s.remember(heard, "groceries: " + app + " " + item);
        s.commands.execute(heard, new VoiceCommand(VoiceCommand.Type.SEARCH, app, item), Collections.singletonList(heard), null, true);
    }

    private static boolean installed(Context c, String pkg) {
        try { c.getPackageManager().getPackageInfo(pkg, 0); return true; } catch (Exception e) { return false; }
    }
}
