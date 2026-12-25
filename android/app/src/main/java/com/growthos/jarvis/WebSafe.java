package com.growthos.jarvis;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Money and password WEBSITES, the web twin of WhatsAppSender.blocked() for apps. A bank, UPI, wallet, payment, card,
 * brokerage, crypto exchange or password manager site open in a browser is off-limits like the app would be: no agent
 * taps, no screenshot, no screen reading. So is a page that shows a card, OTP or payment-password form. Look-alike
 * hosts that carry a bank's name or a banking word ("hdfcbank.com.evil.io", "secure-netbanking.xyz") are treated the
 * same: refusing a phishing page is the safe side. Pure: WebGuard reads the address bar and the form fields.
 */
final class WebSafe {
    private WebSafe() { }

    /** Browsers whose address bar WebGuard reads (prefix match, so beta/dev/canary builds count too). */
    private static final String[] BROWSERS = {
        "com.android.chrome", "com.chrome.", "com.google.android.apps.chrome", "com.sec.android.app.sbrowser",
        "org.mozilla.", "com.microsoft.emmx", "com.brave.browser", "com.opera.", "com.vivaldi.browser",
        "com.kiwibrowser.browser", "com.duckduckgo.mobile.android", "com.mi.globalbrowser", "com.android.browser",
        "com.uc.browser", "com.UCMobile", "com.yandex.browser", "org.chromium.", "com.ecosia.android",
        "com.cloudmosa.puffin", "mark.via", "com.heytap.browser", "com.coloros.browser", "com.vivo.browser",
        "com.oppo.browser", "com.huawei.browser", "com.jio.web",
    };

    /** True for a web browser's package. */
    static boolean browser(CharSequence pkg) {
        if (pkg == null) return false;
        String p = pkg.toString();
        for (String b : BROWSERS) if (b.endsWith(".") ? p.startsWith(b) : p.equals(b) || p.startsWith(b + ".")) return true;
        return false;
    }

    /** Address-bar view ids, without the package part ("url_bar" becomes "com.android.chrome:id/url_bar"). */
    static final String[] URL_BAR_IDS = {
        "url_bar", "location_bar_edit_text", "url_bar_text", "sbrowser_url_bar", "mozac_browser_toolbar_url_view",
        "url_field", "omnibarTextInput", "url", "search_box_text", "address_bar_edit_text", "display_url",
    };

    /** A view id that looks like an address bar, for browsers WebGuard has no exact id for. */
    static boolean urlBarId(String viewId) {
        if (viewId == null) return false;
        String id = viewId.substring(viewId.indexOf('/') + 1).toLowerCase(Locale.ROOT);
        return id.contains("url") || id.contains("omnibar") || id.contains("address_bar") || id.contains("addressbar")
                || id.contains("location_bar");
    }

    // Registered domains (and everything under them) that are money or password sites.
    private static final String[] SITES = {
        // Indian banks (".bank.in" is RBI's bank-only domain)
        "bank.in", "fin.in", "sbi.co.in", "onlinesbi.sbi", "sbi.bank.in", "sbicard.com", "yonosbi.com", "hdfcbank.com",
        "hdfc.com", "icicibank.com", "icicidirect.com", "axisbank.com", "axis.bank.in", "kotak.com", "kotaksecurities.com",
        "yesbank.in", "indusind.com", "idfcfirstbank.com", "pnbindia.in", "netpnb.com", "bankofbaroda.in", "bobibanking.com",
        "unionbankofindia.co.in", "canarabank.com", "canarabank.in", "iob.in", "ucobank.com", "centralbankofindia.co.in",
        "bankofindia.co.in", "indianbank.in", "federalbank.co.in", "rblbank.com", "aubank.in", "bandhanbank.com",
        "idbibank.in", "southindianbank.com", "karurvysyabank.co.in", "kvb.co.in", "dcbbank.com", "equitasbank.com",
        "ujjivansfb.in", "csb.co.in", "jkbank.com", "tmb.in", "dbs.com", "citi.com", "citibank.com", "hsbc.co.in",
        "hsbc.com", "sc.com", "americanexpress.com", "aexp.com", "onecard.app", "getonecard.app",
        // UPI, wallets, payment gateways
        "npci.org.in", "bhimupi.org.in", "paytm.com", "paytm.in", "paytmbank.com", "phonepe.com", "pay.google.com",
        "payments.google.com", "wallet.google.com", "mobikwik.com", "freecharge.in", "cred.club",
        "amazonpay.in", "pay.amazon.com", "pay.amazon.in", "airtel.in/bank", "airtelbank.com", "jiopay.com", "jio.finance",
        "paypal.com", "paypal.me", "razorpay.com", "rzp.io", "cashfree.com", "payu.in", "payu.com", "ccavenue.com",
        "billdesk.com", "instamojo.com", "juspay.in", "stripe.com", "checkout.stripe.com", "link.com", "wise.com",
        "revolut.com", "venmo.com", "cash.app", "squareup.com", "skrill.com", "payoneer.com", "westernunion.com",
        "remitly.com", "chase.com", "bankofamerica.com", "wellsfargo.com", "capitalone.com", "barclays.co.uk",
        "hsbc.co.uk", "lloydsbank.com", "natwest.com", "monzo.com", "visa.com", "mastercard.com", "shop.app",
        // brokerages and crypto
        "zerodha.com", "kite.zerodha.com", "groww.in", "upstox.com", "angelone.in", "5paisa.com", "dhan.co",
        "paytmmoney.com", "smallcase.com", "coin.zerodha.com", "camsonline.com", "kfintech.com", "mfcentral.com",
        "robinhood.com", "etrade.com", "fidelity.com", "schwab.com", "vanguard.com",
        "coinbase.com", "binance.com", "wazirx.com", "coindcx.com", "coinswitch.co", "zebpay.com", "kraken.com",
        "crypto.com", "bybit.com", "okx.com", "kucoin.com", "metamask.io", "polymarket.com", "kalshi.com",
        // password managers
        "1password.com", "1password.eu", "1password.ca", "bitwarden.com", "bitwarden.eu", "lastpass.com", "dashlane.com",
        "keepersecurity.com", "nordpass.com", "proton.me/pass", "roboform.com", "passwords.google.com",
        "passwords.google", "enpass.io", "keepass.info",
    };

    // A bank's or wallet's name anywhere in the host ("hdfcbank-login.xyz", "paytm.secure-kyc.top"). Short or common
    // names ("sbi", "axis", "pay") are left out: they appear in ordinary hosts.
    private static final Pattern BRAND = Pattern.compile("(?:onlinesbi|sbicard|yonosbi|hdfcbank|icicibank|icicidirect|axisbank"
            + "|kotakbank|kotak811|indusind|idfcfirst|bankofbaroda|netpnb|canarabank|federalbank|bandhanbank|paytm|phonepe"
            + "|bhimupi|mobikwik|freecharge|amazonpay|razorpay|cashfree|ccavenue|billdesk|paypal|zerodha|groww|upstox"
            + "|angelone|coinbase|binance|wazirx|coindcx|metamask|1password|bitwarden|lastpass|dashlane|nordpass"
            + "|keepersecurity|americanexpress)");

    /** True when a package or app name carries one of these brands. */
    static boolean brand(String text) { return BRAND.matcher(text.toLowerCase(Locale.ROOT).replace(" ", "")).find(); }

    // Banking and payment words in a host ("bank" also covers "netbanking", "ebanking", ".bank").
    private static final Pattern WORD = Pattern.compile("(?:bank|wallet|(?:^|[.-])upi(?:$|[.-])|3dsecure|secure3d|securecode"
            + "|passwordmanager|password-manager)");

    /** The host of an address-bar text, or null when the text is not a web address (a search being typed, a title). */
    static String host(String bar) {
        String a = authority(bar);
        if (a == null) return null;
        String h = a.substring(a.lastIndexOf('@') + 1);
        int colon = h.indexOf(':');
        if (colon >= 0) h = h.substring(0, colon);
        while (h.endsWith(".")) h = h.substring(0, h.length() - 1);
        if (h.startsWith("www.")) h = h.substring(4);
        return h.isEmpty() || h.indexOf('.') < 0 && !h.equals("localhost") ? null : h;
    }

    /** "user@host:port" part of an address, lower case; null when the text is not an address. */
    private static String authority(String bar) {
        if (bar == null) return null;
        String t = bar.trim().toLowerCase(Locale.ROOT);
        if (t.isEmpty() || t.matches(".*\\s.*")) return null; // words with spaces: a search or a page title
        int scheme = t.indexOf("://");
        if (scheme > 0) {
            if (!t.substring(0, scheme).matches("https?")) return null; // chrome://, file://, about:
            t = t.substring(scheme + 3);
        } else if (t.startsWith("about:") || t.startsWith("chrome:") || t.startsWith("data:") || t.startsWith("javascript:")) return null;
        int end = t.length();
        for (char c : new char[] {'/', '?', '#'}) { int i = t.indexOf(c); if (i >= 0 && i < end) end = i; }
        t = t.substring(0, end);
        return t.isEmpty() ? null : t;
    }

    /** The path after the host ("/bank" in "airtel.in/bank"), lower case, or "". */
    private static String path(String bar) {
        String t = bar.trim().toLowerCase(Locale.ROOT);
        int scheme = t.indexOf("://");
        if (scheme > 0) t = t.substring(scheme + 3);
        int slash = t.indexOf('/');
        return slash < 0 ? "" : t.substring(slash);
    }

    /** True when the address in the bar is a money or password site, or looks like one (look-alike or banking word). */
    static boolean offLimitsAddress(String bar) {
        String a = authority(bar), h = host(bar);
        if (a == null || h == null) return false;
        String p = path(bar);
        for (String s : SITES) {
            int slash = s.indexOf('/');
            String site = slash < 0 ? s : s.substring(0, slash);
            if ((h.equals(site) || h.endsWith("." + site)) && (slash < 0 || p.startsWith(s.substring(slash)))) return true;
            if (slash < 0 && (h.startsWith(site + ".") || h.contains("." + site + "."))) return true; // "paypal.com.evil.io"
        }
        if (h.endsWith(".sbi")) return true; // ".sbi" is State Bank of India's own top-level domain ("yonobusiness.sbi")
        // The name before an "@" is shown first and fools people ("hdfcbank.com@evil.io"): it counts too.
        return BRAND.matcher(a).find() || WORD.matcher(a).find();
    }

    private static final Pattern TITLE = Pattern.compile("(?i)\\b(?:net\\s?banking|internet banking|online banking|mobile banking"
            + "|retail banking|corporate banking|upi pin|password manager)\\b");

    /** For a bar that shows the page title instead of the address (a Samsung Internet option): strong banking words. */
    static boolean offLimitsTitle(String title) { return title != null && TITLE.matcher(title).find(); }

    /** The address bar's text, whichever it shows: an address, or a page title. */
    static boolean offLimitsBar(String bar) { return host(bar) != null ? offLimitsAddress(bar) : offLimitsTitle(bar); }

    // A text box for a card, an OTP or a bank PIN/password, by its hint, label or view id.
    private static final Pattern CARD_OR_OTP = Pattern.compile("(?i)(?:card\\s*(?:number|no\\b)|cardnumber|card_number|card-number"
            + "|cc-?num|ccnumber|credit\\s*card|debit\\s*card|\\bcvv|\\bcvc|\\bcsc\\b|security\\s*code|card\\s*verification"
            + "|expiry|expiration|exp\\.?\\s*date|valid\\s*thru|mm\\s*/\\s*yy|\\botp\\b|one[\\s-]*time\\s*(?:password|pass|code|pin)"
            + "|verification\\s*code|upi\\s*pin|\\bm-?pin\\b|\\bipin\\b|atm\\s*pin|transaction\\s*password|profile\\s*password"
            + "|net\\s*banking\\s*password|account\\s*number|ifsc)");

    /** True for a text box that takes a card number, CVV, expiry, OTP, UPI PIN or a banking password. */
    static boolean cardOrOtpField(String fieldWords) { return fieldWords != null && CARD_OR_OTP.matcher(fieldWords).find(); }

    private static final Pattern CHECKOUT = Pattern.compile("(?i)(?:checkout|check out|pay now|make payment|complete payment"
            + "|confirm payment|proceed to pay|payment|net\\s?banking|internet banking|card number|\\bcvv\\b|\\bupi\\b)");

    /** A password box on a page about paying (a checkout, a bank login). A plain sign-in page's password box is not. */
    static boolean paymentPassword(boolean passwordBox, String pageWords) {
        return passwordBox && pageWords != null && CHECKOUT.matcher(pageWords).find();
    }

    private static final Pattern CARD_PAGE = Pattern.compile("(?is)\\b(?:card\\s*(?:number|no\\b)|credit\\s*card|debit\\s*card)");
    private static final Pattern CARD_PAGE_TOO = Pattern.compile("(?is)(?:\\bcvv|\\bcvc|expiry|expiration|valid\\s*thru|mm\\s*/\\s*yy)");
    private static final Pattern OTP_PAGE = Pattern.compile("(?is)(?:enter\\s+(?:the\\s+|your\\s+)?(?:otp|one[\\s-]*time\\s*(?:password|code)"
            + "|upi\\s*pin|m-?pin|ipin|atm\\s*pin)|otp\\s+(?:has\\s+been\\s+)?sent|resend\\s+otp)");

    /**
     * A web page with a text box whose words ask for a card (card number with CVV or expiry) or an OTP / bank PIN, even
     * when the box's own label is a separate text the box doesn't name. box: the page has a text box.
     */
    static boolean formPage(boolean box, String pageWords) {
        if (!box || pageWords == null) return false;
        return CARD_PAGE.matcher(pageWords).find() && CARD_PAGE_TOO.matcher(pageWords).find() || OTP_PAGE.matcher(pageWords).find();
    }

    /**
     * The whole decision for one browser window. barNow: the address bar's text read just now (null when hidden or not
     * found); remembered: the last bar text this browser showed in the past two minutes (null if none); the rest come
     * from the page's text boxes and words. A remembered bank address still blocks (the bar hides while a bank page
     * scrolls), but a remembered ordinary address proves nothing about the page now on screen, so whenever no address
     * can be read right now the page's own words are checked for strong banking words too. An ordinary page with no
     * such words and no card/OTP/payment form stays usable even when its address can't be read.
     */
    static boolean offLimitsPage(String barNow, String remembered, boolean cardOrOtpBox, boolean passwordBox, boolean box, String pageWords) {
        String bar = barNow != null ? barNow : remembered;
        if (bar != null && offLimitsBar(bar)) return true;
        if (cardOrOtpBox || paymentPassword(passwordBox, pageWords) || formPage(box, pageWords)) return true;
        boolean addressNow = barNow != null && host(barNow) != null;
        return !addressNow && offLimitsTitle(pageWords);
    }

    /**
     * When reading the window failed: off-limits only if this browser was just showing a money or password site. Every
     * ordinary page must not be blocked because one accessibility read threw.
     */
    static boolean offLimitsUnread(String remembered) { return remembered != null && offLimitsBar(remembered); }

    /** What Jarvis says when it stops on such a page. */
    static final String STOP = "Boss, this is a bank, payment or password website, so I stopped. Please do that part yourself.";
}
