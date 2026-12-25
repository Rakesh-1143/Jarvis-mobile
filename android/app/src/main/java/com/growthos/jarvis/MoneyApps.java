package com.growthos.jarvis;

import android.content.Context;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Money and password apps whose package name says nothing about money: PNB ONE is "com.Version1", Union Bank is
 * "com.infrasoft.uboi". WhatsAppSender's word lists missed them, so Jarvis could tap and read there. The known ones are
 * listed; any other bank is told by the name it shows under its icon. The two checks with a name are pure.
 */
final class MoneyApps {
    private MoneyApps() { }

    /** Banks and UPI apps. They refuse to work while a screen helper is on, so Jarvis control also switches itself off. */
    private static final Pattern BANKS = Pattern.compile("(?i)com\\.version1|com\\.infrasoft\\..*|com\\.indusind\\..*|com\\.fedmobile.*|com\\.sibmobile.*|indwin\\.c3\\..*|org\\.altruist\\.bajajexperia");
    private static final Pattern BANK_NAME = Pattern.compile("(?i)\\b(?:bank|banking|netbanking|upi|bhim|yono)\\b|बैंक|బ్యాంక్|బ్యాంకు");
    private static final Pattern NOT_A_BANK = Pattern.compile("(?i)\\b(?:blood|question|power|food|piggy|eye|milk|word) ?bank\\b");

    /** Trading, crypto, loans, money transfer, password managers and login codes. */
    private static final Pattern MONEY = Pattern.compile("(?i)com\\.msf\\.angelmobile|com\\.dhan\\..*|in\\.indwealth.*|com\\.smartspends.*|com\\.kreditbee\\..*|com\\.wrx(?:\\..*)?|com\\.coinswitch\\..*"
            + "|com\\.transferwise\\..*|com\\.payoneer\\..*|proton\\.android\\.pass.*|com\\.callpod\\..*|io\\.enpass\\..*|com\\.authy\\..*");
    private static final Pattern MONEY_NAME = Pattern.compile("(?i)\\b(?:wallet|loans?|demat|mutual funds?|trading|crypto|bitcoin|passwords?|authenticator)\\b");

    /** A bank or UPI app, by its package or the name it shows. */
    static boolean bank(String pkg, String name) { return BANKS.matcher(pkg).matches() || BANK_NAME.matcher(name).find() && !NOT_A_BANK.matcher(name).find(); }

    /** Any other money or password app. The brands are the ones WebSafe refuses as websites. */
    static boolean money(String pkg, String name) { return MONEY.matcher(pkg).matches() || WebSafe.brand(pkg) || WebSafe.brand(name) || MONEY_NAME.matcher(name).find(); }

    private static final Map<String, String> NAMES = new ConcurrentHashMap<>();

    /** The name an app shows under its icon, or "" when Jarvis can't tell. Kept, because every new window asks. */
    static String nameOf(String pkg) {
        String known = NAMES.get(pkg);
        if (known != null) return known;
        String name = LauncherApps.known(pkg);
        Context c = WhatsAppSender.service();
        if (name == null && c == null) return "";
        if (name == null) {
            try { name = c.getPackageManager().getApplicationLabel(c.getPackageManager().getApplicationInfo(pkg, 0)).toString(); }
            catch (Exception e) { name = ""; } // a part of Android, or an app Jarvis isn't allowed to see
        }
        NAMES.put(pkg, name);
        return name;
    }
}
