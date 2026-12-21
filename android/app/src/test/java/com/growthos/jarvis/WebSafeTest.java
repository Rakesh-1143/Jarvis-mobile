package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class WebSafeTest {

    @Test public void browsers() {
        assertTrue(WebSafe.browser("com.android.chrome"));
        assertTrue(WebSafe.browser("com.chrome.beta"));
        assertTrue(WebSafe.browser("com.sec.android.app.sbrowser"));
        assertTrue(WebSafe.browser("com.sec.android.app.sbrowser.beta"));
        assertTrue(WebSafe.browser("org.mozilla.firefox"));
        assertTrue(WebSafe.browser("com.microsoft.emmx"));
        assertTrue(WebSafe.browser("com.brave.browser"));
        assertFalse(WebSafe.browser("com.android.chromecast"));
        assertFalse(WebSafe.browser("com.whatsapp"));
        assertFalse(WebSafe.browser(null));
    }

    @Test public void urlBarIds() {
        assertTrue(WebSafe.urlBarId("com.android.chrome:id/url_bar"));
        assertTrue(WebSafe.urlBarId("com.sec.android.app.sbrowser:id/location_bar_edit_text"));
        assertTrue(WebSafe.urlBarId("org.mozilla.firefox:id/mozac_browser_toolbar_url_view"));
        assertTrue(WebSafe.urlBarId("com.duckduckgo.mobile.android:id/omnibarTextInput"));
        assertFalse(WebSafe.urlBarId("com.android.chrome:id/menu_button"));
        assertFalse(WebSafe.urlBarId(null));
    }

    @Test public void hostFromBar() {
        assertEquals("hdfcbank.com", WebSafe.host("hdfcbank.com"));
        assertEquals("netbanking.hdfcbank.com", WebSafe.host("https://netbanking.hdfcbank.com/netbanking/"));
        assertEquals("sbi.co.in", WebSafe.host("https://www.sbi.co.in:443/web/personal-banking"));
        assertEquals("evil.io", WebSafe.host("http://hdfcbank.com@evil.io/login"));
        assertEquals("example.com", WebSafe.host("EXAMPLE.COM."));
        assertNull(WebSafe.host("hdfc bank login")); // a search being typed
        assertNull(WebSafe.host("chrome://settings"));
        assertNull(WebSafe.host("about:blank"));
        assertNull(WebSafe.host("Search or type web address"));
        assertNull(WebSafe.host(""));
        assertNull(WebSafe.host(null));
    }

    @Test public void realMoneySitesAreOffLimits() {
        String[] off = {"sbi.co.in", "retail.onlinesbi.sbi", "https://www.onlinesbi.sbi/", "hdfcbank.com", "netbanking.hdfcbank.com",
            "https://infinity.icicibank.com/corp/Login", "omni.axisbank.co.in", "axisbank.com", "kotak.com", "netbanking.kotak.com",
            "paytm.com", "phonepe.com", "pay.google.com", "www.paypal.com/signin", "razorpay.com", "api.razorpay.com",
            "kite.zerodha.com", "groww.in", "1password.com", "my.1password.com", "vault.bitwarden.com", "lastpass.com",
            "coinbase.com", "www.binance.com", "wazirx.com", "sbi.bank.in", "www.hdfc.bank.in", "americanexpress.com",
            "checkout.stripe.com", "airtel.in/bank/home", "passwords.google.com", "mobikwik.com", "cred.club"};
        for (String bar : off) assertTrue(bar, WebSafe.offLimitsAddress(bar));
    }

    @Test public void lookAlikesWithABankNameOrWordAreOffLimits() {
        String[] off = {"hdfcbank.com.evil.io", "https://hdfcbank-login.xyz/", "icicibank.secure-update.top", "paytm-kyc.in",
            "secure-netbanking.example", "mybank.example.com", "phonepe.refund-claim.co", "upi.example.in", "pay-upi.example",
            "http://onlinesbi.com@evil.io/", "metamask-wallet.app", "zerodha.support-desk.info", "3dsecure.example.com"};
        for (String bar : off) assertTrue(bar, WebSafe.offLimitsAddress(bar));
    }

    @Test public void ordinarySitesAreNot() {
        String[] ok = {"google.com", "https://www.google.com/search?q=hdfc+bank+ifsc", "youtube.com", "en.wikipedia.org/wiki/Bank",
            "amazon.in", "flipkart.com", "swiggy.com", "news.ycombinator.com", "stupid.example.com", "groupie.com",
            "mail.google.com", "maps.google.com", "sbitech.example.org", "axisfit.com", "payscale.com",
            "chrome://newtab", "linkedin.com", "notion.so", "stripe.dev"};
        for (String bar : ok) assertFalse(bar, WebSafe.offLimitsAddress(bar));
    }

    @Test public void siteMatchIsByWholeLabels() {
        assertFalse(WebSafe.offLimitsAddress("myhdfc.com")); // ends with "hdfc.com" but is not under it
        assertFalse(WebSafe.offLimitsAddress("kotakmahindra-cars.example"));
        assertTrue(WebSafe.offLimitsAddress("kotak.com.example")); // a real bank's domain with more after it: a look-alike
        assertTrue(WebSafe.offLimitsAddress("login.paypal.com.secure.io"));
        assertTrue(WebSafe.offLimitsAddress("notpaytm.example")); // carries a wallet's name
    }

    @Test public void titleBar() {
        assertTrue(WebSafe.offLimitsBar("State Bank of India - Personal Net Banking"));
        assertTrue(WebSafe.offLimitsBar("HDFC Bank NetBanking"));
        assertFalse(WebSafe.offLimitsBar("Bank holidays 2026 - Google Search"));
        assertFalse(WebSafe.offLimitsBar("YouTube"));
        assertTrue(WebSafe.offLimitsBar("hdfcbank.com"));
        assertFalse(WebSafe.offLimitsBar(null));
    }

    @Test public void cardAndOtpFields() {
        assertTrue(WebSafe.cardOrOtpField("Card Number"));
        assertTrue(WebSafe.cardOrOtpField(" cc-number "));
        assertTrue(WebSafe.cardOrOtpField("CVV"));
        assertTrue(WebSafe.cardOrOtpField("Expiry (MM/YY)"));
        assertTrue(WebSafe.cardOrOtpField("Enter OTP"));
        assertTrue(WebSafe.cardOrOtpField("One-time password"));
        assertTrue(WebSafe.cardOrOtpField("UPI PIN"));
        assertTrue(WebSafe.cardOrOtpField("com.x:id/mpin"));
        assertTrue(WebSafe.cardOrOtpField("Transaction password"));
        assertFalse(WebSafe.cardOrOtpField("Search"));
        assertFalse(WebSafe.cardOrOtpField("Email or phone"));
        assertFalse(WebSafe.cardOrOtpField("Hotpot recipes")); // "otp" inside a word
        assertFalse(WebSafe.cardOrOtpField(null));
    }

    @Test public void paymentPasswordNeedsAPaymentPage() {
        assertTrue(WebSafe.paymentPassword(true, "Login to NetBanking\nCustomer ID\nPassword"));
        assertTrue(WebSafe.paymentPassword(true, "Secure checkout\nPassword"));
        assertFalse(WebSafe.paymentPassword(true, "Sign in to your account\nEmail\nPassword\nForgot password?"));
        assertFalse(WebSafe.paymentPassword(false, "Make payment"));
    }

    @Test public void formPages() {
        assertTrue(WebSafe.formPage(true, "Pay with card\nCard number\nExpiry\nCVV\nPay ₹499"));
        assertTrue(WebSafe.formPage(true, "Verify\nAn OTP has been sent to ******1234\nResend OTP"));
        assertTrue(WebSafe.formPage(true, "Please enter the OTP sent to your phone"));
        assertFalse(WebSafe.formPage(false, "Card number\nCVV"));
        assertFalse(WebSafe.formPage(true, "How OTP fraud works: never share your OTP with anyone"));
        assertFalse(WebSafe.formPage(true, "Credit card offers this week"));
    }
}
