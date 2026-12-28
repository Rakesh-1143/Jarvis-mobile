package com.growthos.jarvis;

import android.content.Context;
import java.util.Collections;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "order food", "order biryani", "i'm hungry, order something", "khana order karo": with no app named, Jarvis uses the
 * food app on the phone (Swiggy or Zomato). With both, it asks which. It only searches in the app; ordering and paying
 * stay with the owner.
 */
final class FoodOrder {
    private FoodOrder() { }

    static final String SWIGGY = "in.swiggy.android", ZOMATO = "com.application.zomato";
    private static final String DISH = "([a-z][a-z ]{1,28}?)";
    private static final Pattern ASK = Pattern.compile("^(?:(?:i(?:'m| am)\\s+(?:hungry|starving)\\s*(?:so\\s+|please\\s+|,\\s*)?)?(?:can you\\s+|please\\s+)?(?:order|order me)\\s+(?:some\\s+|a\\s+|an\\s+)?" + DISH + "(?:\\s+for (?:me|dinner|lunch|breakfast))?(?:\\s+online)?)$"
            + "|^" + DISH + "\\s+(?:order karo|order kar do|mangao|mangwa do|order cheyyi|order chey)$");
    private static final Pattern NOT_FOOD = Pattern.compile(".*\\b(?:status|details|total|number|id|list|summary|value|amount|form|history|track|tracking|cab|taxi|uber|ola|rapido|auto|ride|ticket|tickets|on|from|in|at|via|it|this|that|the same|my order|medicine|medicines|groceries|grocery|milk|vegetables|veggies)\\b.*");

    /** {"INFO", "moto14:food", dish}, or null. Plain Java (unit-tested). */
    static String[] parse(String t) {
        if (t == null || t.length() > 60) return null;
        Matcher m = ASK.matcher(t);
        if (!m.matches()) return null;
        String dish = m.group(1) != null ? m.group(1) : m.group(2);
        if (dish == null) dish = "food";
        dish = dish.trim().replaceFirst("^(?:khana|khaana|bhojanam|annam|something to eat|something|anything|something good)$", "food");
        if (dish.startsWith("of ") || NOT_FOOD.matcher(" " + dish + " ").matches()) return null; // "order of planets"
        return new String[]{"INFO", "moto14:food", dish};
    }

    /** Which app to use: "swiggy", "zomato", "both" or "none". Plain Java (unit-tested). */
    static String pick(boolean swiggy, boolean zomato) {
        return swiggy && zomato ? "both" : swiggy ? "swiggy" : zomato ? "zomato" : "none";
    }

    static void run(WakeWordService s, String heard, String dish, Runnable done) {
        String app = pick(installed(s, SWIGGY), installed(s, ZOMATO));
        if (app.equals("both")) {
            s.remember(heard, "food: asked which app");
            s.say("Boss, Swiggy or Zomato? Say: order " + dish + " on Swiggy, or on Zomato.", done);
            return;
        }
        if (app.equals("none")) {
            s.remember(heard, "food: no food app");
            s.say("Boss, I couldn't find Swiggy or Zomato on this phone. Say: search for " + dish + " near me.", done);
            return;
        }
        s.remember(heard, "food: " + app + " " + dish);
        s.commands.execute(heard, new VoiceCommand(VoiceCommand.Type.SEARCH, app, dish), Collections.singletonList(heard), null, true);
    }

    private static boolean installed(Context c, String pkg) {
        try { c.getPackageManager().getPackageInfo(pkg, 0); return true; } catch (Exception e) { return false; }
    }
}
