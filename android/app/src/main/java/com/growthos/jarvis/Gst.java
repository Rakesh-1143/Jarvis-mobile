package com.growthos.jarvis;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * GST sums said out loud: "what's 18% gst on 5000", "5000 pe 18 percent gst", "gst on 1200 at 5%" add the tax;
 * "5900 including 18% gst", "5900 mein 18 gst kitna hai", "remove 18% gst from 5900" take it out. Plain Java, no
 * network, answered at once.
 */
final class Gst {
    private Gst() { }

    private static final String NUM = "(\\d+(?:\\.\\d+)?)";
    private static final String PCT = "\\s*(?:%|percent|per cent|pc)?";
    private static final String RS = "(?:rs\\.?\\s*|₹\\s*|rupees\\s+)?";
    private static final String RUPEES = "(?:\\s+(?:rupees|rs|rupaye|rupay))?";
    private static final String ASK = "(?:\\s+(?:kitna|kitni|entha)(?:\\s+(?:hoga|hai|hogi|banega|banta hai|avutundi|undi))?)?";
    private static final Pattern ADD_RATE_FIRST = Pattern.compile("^(?:what(?:'s| is)\\s+|calculate\\s+|how much is\\s+|add\\s+)?(?:the\\s+)?" + NUM + PCT
            + "\\s+gst\\s+(?:on|for|of|to)\\s+" + RS + NUM + RUPEES + ASK + "$");
    private static final Pattern ADD_AMOUNT_FIRST = Pattern.compile("^(?:what(?:'s| is)\\s+|calculate\\s+|add gst to\\s+)?" + RS + NUM + RUPEES
            + "\\s+(?:pe|par|plus|with|ki|ka|ke|on|ku|ki meeda|meeda|\\+)\\s+" + NUM + PCT + "\\s+gst" + ASK + "$");
    private static final Pattern ADD_GST_ON = Pattern.compile("^(?:what(?:'s| is)\\s+)?(?:the\\s+)?gst\\s+(?:on|for)\\s+" + RS + NUM + RUPEES
            + "\\s+(?:at|@)\\s+" + NUM + PCT + "$");
    private static final Pattern TAKE_OUT = Pattern.compile("^(?:remove|take out|subtract|minus)\\s+" + NUM + PCT + "\\s+gst\\s+from\\s+" + RS + NUM + RUPEES + "$");
    private static final Pattern INCLUDED = Pattern.compile("^(?:how much gst is in\\s+|what(?:'s| is) the gst in\\s+)?" + RS + NUM + RUPEES
            + "\\s+(?:including|inclusive of|incl|with gst included at|mein|me|main|lo)\\s+" + NUM + PCT + "\\s+gst(?:\\s+included)?" + ASK + "$");

    /** {"INFO", "moto14:gst", "add|amount|rate" or "inc|amount|rate"}, or null. */
    static String[] parse(String t) {
        if (t == null || t.length() > 80 || !t.contains("gst")) return null;
        String s = t.replace(",", "").replaceAll("(\\d) (\\d{3})\\b", "$1$2").replaceAll("(\\d)\\s*%", "$1%").trim(); // "5 000": "5,000" heard
        Matcher m = ADD_RATE_FIRST.matcher(s);
        if (m.matches()) return info("add", m.group(2), m.group(1));
        m = ADD_AMOUNT_FIRST.matcher(s);
        if (m.matches()) return info("add", m.group(1), m.group(2));
        m = ADD_GST_ON.matcher(s);
        if (m.matches()) return info("add", m.group(1), m.group(2));
        m = TAKE_OUT.matcher(s);
        if (m.matches()) return info("inc", m.group(2), m.group(1));
        m = INCLUDED.matcher(s);
        if (m.matches()) return info("inc", m.group(1), m.group(2));
        return null;
    }

    private static String[] info(String how, String amount, String rate) {
        double r = Double.parseDouble(rate);
        if (r <= 0 || r > 100) return null;
        return new String[]{"INFO", "moto14:gst", how + "|" + amount + "|" + rate};
    }

    /** "Boss, 18% GST on 5000 is 900, so the total is 5900." */
    static String answer(String payload) {
        String[] p = payload == null ? new String[0] : payload.split("\\|");
        if (p.length != 3) return "Sorry Boss, I didn't get the amount.";
        double amount = Double.parseDouble(p[1]), rate = Double.parseDouble(p[2]);
        String pct = money(rate) + "%";
        if (p[0].equals("inc")) {
            double base = amount * 100 / (100 + rate);
            return "Boss, " + money(amount) + " including " + pct + " GST is " + money(base) + " plus " + money(amount - base) + " GST.";
        }
        double tax = amount * rate / 100;
        return "Boss, " + pct + " GST on " + money(amount) + " is " + money(tax) + ", so the total is " + money(amount + tax) + ".";
    }

    /** 900 → "900", 9.5 → "9.50", 166.666 → "166.67". */
    static String money(double v) {
        double r = Math.round(v * 100) / 100.0;
        if (r == Math.rint(r)) return String.valueOf((long) r);
        return String.format(Locale.ROOT, "%.2f", r);
    }
}
