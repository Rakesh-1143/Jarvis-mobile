package com.growthos.jarvis;

import java.util.regex.Pattern;

/**
 * "buy 10 reliance shares", "sell my tata shares", "invest 1000 in bitcoin", "place a bet on india": refused in one line.
 * A trade or a bet can't be undone and its price moves while it is placed, so that step stays with the owner; Jarvis
 * still looks up a price ("reliance share price").
 */
final class NoTrade {
    private NoTrade() { }

    private static final String ASSET = "(?:shares?|stocks?|equity|units|mutual funds?|sips?|crypto|bitcoins?|btc|ethereum|eth|dogecoin|gold etfs?|etfs?|options?|futures?|f ?& ?o)";
    private static final Pattern TRADE = Pattern.compile("^(?:please |can you |could you )?(?:buy|sell|purchase|short|trade)(?: me)? (?:\\d+ |some |my |all my |all |the )?(?:[a-z.&]+ ){0,3}" + ASSET + "(?: .*)?$"
            + "|^(?:please |can you )?(?:invest|put) (?:rs |rupees )?\\d+[k]?(?: rupees| rs)? (?:in|into) .+$"
            + "|^(?:start|stop|cancel) (?:a |my )?sip(?: .*)?$"
            + "|^(?:place|put) (?:a |an )?(?:buy|sell|stop loss|limit) order(?: .*)?$"
            + "|^(?:place |put )?(?:a )?bet (?:on|of) .+$|^bet \\d+ (?:rupees )?on .+$"
            + "|^(?:[a-z]+ )?(?:shares?|stocks?) (?:kharido|becho|khareedo|konu|ammu)$");

    static final String WORDS = "Boss, I don't buy or sell shares, funds or crypto, or place bets. Those can't be undone, so please do it in your app yourself. "
            + "I can look up a price: say, reliance share price.";

    /** {"INFO", "moto14:notrade", ""} for a trade or a bet, else null. */
    static String[] parse(String t) {
        if (t == null || t.length() > 80) return null;
        return TRADE.matcher(t).matches() ? new String[]{"INFO", "moto14:notrade", ""} : null;
    }
}
