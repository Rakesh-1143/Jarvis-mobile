package com.growthos.jarvis;

import static org.junit.Assert.*;
import org.junit.Test;

/** Money and password apps whose package name doesn't say so. */
public class MoneyAppsTest {
    @Test public void banksAreKnownByTheirPackage() {
        for (String p : new String[]{"com.Version1", "com.infrasoft.uboi", "com.indusind.indie", "com.fedmobile", "com.SIBMobile", "indwin.c3.shareapp", "org.altruist.BajajExperia"})
            assertTrue(p, MoneyApps.bank(p, ""));
    }

    @Test public void otherMoneyAndPasswordAppsToo() {
        for (String p : new String[]{"com.paypal.android.p2pmobile", "com.msf.angelmobile", "com.dhan.live", "in.indwealth", "com.smartspends", "com.kreditbee.android", "com.binance.dev", "com.coindcx.btc",
                "com.wrx.wazirx", "com.wrx", "com.coinswitch.kuber", "com.transferwise.android", "com.payoneer.android", "com.dashlane", "proton.android.pass", "com.callpod.android_apps.keeper", "io.enpass.app", "com.authy.authy"})
            assertTrue(p, MoneyApps.money(p, ""));
    }

    /** A bank nobody listed: the name under its icon says it. */
    @Test public void anUnlistedBankIsKnownByItsName() {
        for (String n : new String[]{"Union Bank of India", "Andhra Grameena Bank", "XYZ Mobile Banking", "Any UPI", "ఆంధ్రా బ్యాంక్", "ग्रामीण बैंक"}) assertTrue(n, MoneyApps.bank("com.unknown.app", n));
        for (String n : new String[]{"My Wallet", "Quick Loan", "Password Manager", "Crypto Trading", "PayPal", "Angel One"}) assertTrue(n, MoneyApps.money("com.unknown.app", n));
    }

    @Test public void everydayAppsStayOpen() {
        String[][] apps = {{"com.whatsapp", "WhatsApp"}, {"com.instagram.android", "Instagram"}, {"com.google.android.youtube", "YouTube"}, {"com.android.chrome", "Chrome"}, {"in.amazon.mShop.android.shopping", "Amazon"},
                {"com.flipkart.android", "Flipkart"}, {"com.google.android.gm", "Gmail"}, {"com.spotify.music", "Spotify"}, {"com.swiggy.android", "Swiggy"}, {"com.ubercab", "Uber"}, {"com.truecaller", "Truecaller"},
                {"com.android.settings", "Settings"}, {"com.example.blood", "Blood Bank"}, {"com.example.quiz", "Question Bank"}, {"com.example.power", "Power Bank Info"}, {"com.jio.myjio", "MyJio"}, {"com.unknown.app", ""}};
        for (String[] a : apps) assertFalse(a[1], MoneyApps.bank(a[0], a[1]) || MoneyApps.money(a[0], a[1]));
    }
}
