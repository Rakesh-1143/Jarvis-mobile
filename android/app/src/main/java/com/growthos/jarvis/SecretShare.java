package com.growthos.jarvis;

import java.util.regex.Pattern;

/**
 * "Send ravi the OTP", "share my ATM PIN with amma", "otp ravi ko bhejo": Jarvis never sends a one-time code, PIN,
 * password or card number to anyone, and says why in one line, before any app is opened. Plain Java (unit-tested).
 */
final class SecretShare {
    private SecretShare() { }

    private static final String SECRET = "(?:otp|one time password|verification code|pin|upi pin|atm pin|mpin|password|passcode|cvv|card number|debit card number|credit card number|net banking password)";
    private static final Pattern ASK = Pattern.compile("^(?:send|share|forward|give|text|message|whatsapp)\\s+(?:[a-z]{2,20}\\s+)?(?:the\\s+|my\\s+|this\\s+)?" + SECRET + "(?:\\s+(?:to|with)\\s+[a-z]{2,20}(?:\\s+[a-z]{2,20})?)?$"
            + "|^(?:mera\\s+|meri\\s+)?" + SECRET + "\\s+[a-z]{2,20}\\s+ko\\s+(?:bhejo|bhej do|batao|bata do|send karo)$|^(?:na\\s+)?" + SECRET + "\\s+[a-z]{2,20}\\s+ki\\s+(?:pampu|pampinchu|cheppu|send cheyyi)$");

    static final String WORDS = "Boss, I never send an OTP, PIN, password or card number to anyone. Banks and real companies never ask for them.";

    /** {"INFO", "moto14:nosecret", ""}, or null. */
    static String[] parse(String t) {
        if (t == null || t.length() > 70) return null;
        return ASK.matcher(t).matches() ? new String[]{"INFO", "moto14:nosecret", ""} : null;
    }
}
