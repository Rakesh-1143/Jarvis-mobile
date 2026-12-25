package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Which is cheaper, 500 grams for 60 or 1 kg for 110", "500 gram 60 rupaye ya 1 kilo 110, kaun sa sasta hai", "6 eggs for
 * 45 or 10 for 70, edi cheap": the price for the same amount of each, up to four of them. Offline, answered at once.
 * Plain Java (unit-tested).
 */
final class BetterBuy {
    private BetterBuy() { }

    private static final String ASK_EN = "(?:which(?: one)?|what)(?:'s| is|s)? (?:the )?(?:cheaper|cheapest|better value|best value|(?:a )?better deal|(?:the )?best deal|better to buy|better buy|best buy)";
    private static final String ASK_HI_TE = "(?:(?:in(?:mein| mein) )?(?:se )?(?:kaun ?sa|konsa|kaunsi|konsi|kya|edi|yedi|edhi) (?:zyada |jyada |ekkuva )?(?:sasta|sasti|cheap|cheaper|takkuva|chavaka|chowka)(?: padega| hai| hoga| avutundi)?)";
    private static final Pattern FIRST = Pattern.compile("^" + ASK_EN + ",? (?:to buy )?(.+)$");
    private static final Pattern LAST = Pattern.compile("^(.+?),? (?:" + ASK_EN + "|" + ASK_HI_TE + ")$");
    private static final String PRICE = "(?:rs\\.? ?|₹ ?|rupees )?(\\d+(?:\\.\\d+)?)(?: ?(?:rupees|rupee|rs|rupaye|rupye|rupayalu|rupay|rupaiye|rupayalu|₹))?(?: (?:ka|ki|ke|mein|me|ku|each pack))?";
    private static final String AMOUNT = "(\\d+(?:\\.\\d+)?|half|a|an|one) ?((?:kgs?|kilos?|kilograms?|kilogrammes?|gms?|grams?|gramulu|g|litres?|liters?|ltrs?|l|ml|millilitres?|milliliters?|metres?|meters?|m)\\b)?";
    private static final Pattern AMOUNT_FIRST = Pattern.compile("^(?:a |the )?" + AMOUNT + "(?: (?:of )?[a-z ]{2,25}?)?(?: (?:for|at|is|costs?|ka|ki|ke|=))* " + PRICE + "$");
    private static final Pattern PRICE_FIRST = Pattern.compile("^" + PRICE + " for " + AMOUNT + "(?: (?:of )?[a-z ]{2,25})?$");

    /** One offer: how much of what kind ("g", "ml", "cm", "" for pieces) for how many rupees. */
    static final class Offer {
        final String said, kind;
        final double amount, price;
        Offer(String said, String kind, double amount, double price) { this.said = said; this.kind = kind; this.amount = amount; this.price = price; }
    }

    /** {"INFO", "moto14:cheaper", the offers}, or null when it isn't two to four offers of the same kind. */
    static String[] parse(String t) {
        if (t == null || t.length() > 160 || !t.matches(".*\\d.*") || !t.matches(".*(?:cheap|best|better|sast|takkuva|chavaka|chowka).*")) return null;
        String s = t.replaceAll("(\\d),(\\d{3})\\b", "$1$2").replaceAll("\\s+", " ").replaceAll("( (?:for|at) \\d+(?:\\.\\d+)?(?: rupees| rs)?) (?=\\d)", "$1, ").trim(); // a comma may not be heard
        Matcher m = FIRST.matcher(s);
        if (!m.matches() && !(m = LAST.matcher(s)).matches()) return null;
        return offers(m.group(1)) == null ? null : new String[]{"INFO", "moto14:cheaper", m.group(1)};
    }

    static List<Offer> offers(String said) {
        List<Offer> out = new ArrayList<>();
        for (String one : said.split(",? (?:or|ya|leda|leka|versus|vs|and) |, ")) {
            Offer o = offer(one.trim());
            if (o == null || !out.isEmpty() && !out.get(0).kind.equals(o.kind)) return null;
            out.add(o);
        }
        return out.size() < 2 || out.size() > 4 ? null : out;
    }

    private static Offer offer(String s) {
        Matcher m = PRICE_FIRST.matcher(s);
        boolean priceFirst = m.matches() && m.group(3) != null; // "2 for 90" is two of them, not 2 rupees
        if (!priceFirst && !(m = AMOUNT_FIRST.matcher(s)).matches()) return null;
        String n = m.group(priceFirst ? 2 : 1), unit = m.group(priceFirst ? 3 : 2);
        double amount = n.equals("half") ? 0.5 : n.matches("a|an|one") ? 1 : Double.parseDouble(n), price = Double.parseDouble(m.group(priceFirst ? 1 : 3));
        if (amount <= 0 || price <= 0) return null;
        String kind = unit == null ? "" : unit.matches("kg.*|kilo.*|g.*") ? "g" : unit.matches("m|met.*") ? "cm" : "ml";
        double each = unit == null || unit.matches("g.*|ml|milli.*") ? 1 : kind.equals("cm") ? 100 : 1000;
        String name = (n.matches("a|an|one") ? "1" : n) + (unit == null ? "" : unit.matches("kg.*|kilo.*") ? " kg" : unit.matches("g.*") ? " grams" : unit.matches("ml|milli.*") ? " ml" : kind.equals("cm") ? " metre" : " litre") + (unit != null && amount > 1 && unit.matches("l.*|m|met.*") ? "s" : "");
        return new Offer(name + " for " + Gst.money(price), kind, amount * each, price);
    }

    /** "Boss, 1 kg for 110 is cheaper: 11 rupees for 100 grams. 500 grams for 60 comes to 12." */
    static String answer(String said) {
        List<Offer> all = offers(said);
        if (all == null) return "Sorry Boss, I didn't get the amounts and prices.";
        Offer best = all.get(0);
        for (Offer o : all) if (o.price / o.amount < best.price / best.amount - 1e-9) best = o;
        double per = best.kind.isEmpty() ? 1 : 100;
        boolean same = true;
        StringBuilder others = new StringBuilder();
        for (Offer o : all) {
            if (o == best) continue;
            same &= Math.abs(o.price / o.amount - best.price / best.amount) < 1e-9;
            others.append(others.length() == 0 ? " " : ", and ").append(o.said).append(" comes to ").append(Gst.money(o.price / o.amount * per));
        }
        String unit = best.kind.equals("g") ? "for 100 grams" : best.kind.equals("ml") ? "for 100 ml" : best.kind.equals("cm") ? "a metre" : "each", at = Gst.money(best.price / best.amount * per) + " rupees " + unit;
        if (same) return "Boss, they cost the same: " + at + ".";
        return "Boss, " + best.said + " is " + (all.size() == 2 ? "cheaper" : "the cheapest") + ": " + at + "." + others + ".";
    }
}
