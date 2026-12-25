package com.growthos.jarvis;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The rules that keep Jarvis away from money, passwords and one-time codes. */
public class SafetyRulesTest {
    private static final String[] MONEY_APPS = {
            "com.phonepe.app", "net.one97.paytm", "com.google.android.apps.nbu.paisa.user", "in.org.npci.upiapp",
            "com.sbi.lotusintouch", "com.snapwork.hdfc", "com.csam.icici.bank.imobile", "com.axis.mobile", "com.msf.kbank.mobile",
            "com.mobikwik_new", "com.freecharge.android", "com.dreamplug.androidapp", "com.zerodha.kite3", "com.nextbillion.groww",
            "com.google.android.apps.authenticator2", "com.x8bit.bitwarden",
            "com.Version1", "com.infrasoft.uboi", "com.naviapp", "money.super.payments", "com.paypal.android.p2pmobile", "com.binance.dev", "com.dashlane"};
    private static final String[] EVERYDAY_APPS = {
            "com.whatsapp", "com.google.android.youtube", "com.instagram.android", "com.android.chrome", "com.google.android.dialer",
            "com.android.settings", "com.google.android.deskclock", "com.spotify.music", "com.anthropic.claude", "com.google.android.gm"};

    @Test public void neverTouchesMoneyOrPasswordApps() {
        for (String p : MONEY_APPS) assertTrue(p, WhatsAppSender.blocked(p));
        assertTrue("unknown app must count as blocked", WhatsAppSender.blocked(null));
    }

    @Test public void stillWorksInEverydayApps() {
        for (String p : EVERYDAY_APPS) assertFalse(p, WhatsAppSender.blocked(p));
    }

    @Test public void switchesOffForPaymentApps() {
        for (String p : new String[]{"com.phonepe.app", "net.one97.paytm", "com.google.android.apps.nbu.paisa.user", "in.org.npci.upiapp",
                "com.sbi.lotusintouch", "com.sbi.SBIFreedomPlus", "com.csam.icici.bank.imobile", "com.msf.kbank.mobile", "com.dreamplug.androidapp", "com.Version1", "com.indusind.indie"})
            assertTrue(p, WhatsAppSender.payApp(p));
        for (String p : EVERYDAY_APPS) assertFalse(p, WhatsAppSender.payApp(p));
        assertFalse(WhatsAppSender.payApp(null));
        assertFalse(WhatsAppSender.payApp(""));
    }

    @Test public void neverReadsCodesOrBankMessagesAloud() {
        for (String s : new String[]{"HDFC Bank Your OTP is 482913", "123456 is your Instagram code", "Google: G-482913 is your verification code",
                "Use one-time password 9911 to log in", "Rs 500 debited from A/c XX1234", "Amazon Your login code is 448812",
                "UPI payment of Rs 200 successful", "Your card ending 4321 was used", "Your CVV must not be shared", "Txn of INR 50 done",
                "Available balance is Rs 2,000", "Your PIN was changed"})
            assertTrue(s, JarvisNotifications.secret(s));
    }

    @Test public void readsNormalMessages() {
        for (String s : new String[]{"Ravi on my way", "Amma call me when free", "Meeting moved to 5 pm", "Happy birthday!",
                "Lunch at 1?", "Sent you a photo", "Your order has shipped", "Let's spin the wheel tonight", "Cupid game invite",
                "Picnic by the riverbank", "Talk on work-life balance at 5", "Spinach is on the list"})
            assertFalse(s, JarvisNotifications.secret(s));
        assertFalse(JarvisNotifications.secret(null));
    }
}
