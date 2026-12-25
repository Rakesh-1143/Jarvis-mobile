package com.growthos.jarvis;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Unit conversions on the phone, no internet: "convert 10 km to miles", "5 feet in cm", "how many grams in
 * 2 pounds", "100 fahrenheit in celsius", "60 kmph in mph", "2 gb in mb". Plain Java, unit-tested.
 */
final class Convert {
    private Convert() { }

    /** Unit key → {kind, factor to the base unit, spoken singular, spoken plural}. Temperatures are special-cased. */
    private static final Map<String, Object[]> UNITS = new LinkedHashMap<>();
    private static final Map<String, String> ALIASES = new LinkedHashMap<>();
    private static void unit(String key, String kind, double factor, String one, String many, String... aliases) {
        UNITS.put(key, new Object[]{kind, factor, one, many});
        ALIASES.put(key, key);
        for (String a : aliases) ALIASES.put(a, key);
    }
    static {
        unit("mm", "length", 0.001, "millimetre", "millimetres", "millimeter", "millimeters", "millimetre", "millimetres");
        unit("cm", "length", 0.01, "centimetre", "centimetres", "centimeter", "centimeters", "centimetre", "centimetres");
        unit("m", "length", 1, "metre", "metres", "meter", "meters", "metre", "metres", "mtr", "mtrs");
        unit("km", "length", 1000, "kilometre", "kilometres", "kms", "kilometer", "kilometers", "kilometre", "kilometres");
        unit("inch", "length", 0.0254, "inch", "inches", "inches");
        unit("ft", "length", 0.3048, "foot", "feet", "foot", "feet");
        unit("yard", "length", 0.9144, "yard", "yards", "yards", "yd");
        unit("mile", "length", 1609.344, "mile", "miles", "miles");
        unit("g", "weight", 0.001, "gram", "grams", "gram", "grams", "gm", "gms");
        unit("kg", "weight", 1, "kilogram", "kilograms", "kgs", "kilo", "kilos", "kilogram", "kilograms");
        unit("lb", "weight", 0.45359237, "pound", "pounds", "lbs", "pound", "pounds");
        unit("oz", "weight", 0.028349523125, "ounce", "ounces", "ounce", "ounces");
        unit("tonne", "weight", 1000, "tonne", "tonnes", "tonnes", "ton", "tons");
        unit("tola", "weight", 0.0116638038, "tola", "tolas", "tolas", "tula", "tulam", "tulalu", "thulam");
        unit("paav", "weight", 0.25, "paav", "paav", "pav", "pao", "pavu");
        unit("quintal", "weight", 100, "quintal", "quintals", "quintals", "kwintal");
        unit("ml", "volume", 0.001, "millilitre", "millilitres", "millilitre", "millilitres", "milliliter", "milliliters");
        unit("l", "volume", 1, "litre", "litres", "litre", "litres", "liter", "liters", "ltr", "ltrs");
        unit("gallon", "volume", 3.785411784, "gallon", "gallons", "gallons");
        unit("cup", "volume", 0.2365882365, "cup", "cups", "cups");
        unit("tsp", "volume", 0.005, "teaspoon", "teaspoons", "teaspoon", "teaspoons", "tea spoon", "tea spoons");
        unit("tbsp", "volume", 0.015, "tablespoon", "tablespoons", "tablespoon", "tablespoons", "table spoon", "table spoons");
        // Land, as plots are measured in India. Bigha is left out: its size changes from state to state.
        unit("sqft", "area", 0.09290304, "square foot", "square feet", "sq ft", "sq feet", "square foot", "square feet", "square ft");
        unit("sqm", "area", 1, "square metre", "square metres", "sq m", "sq metres", "sq meters", "square metre", "square metres", "square meter", "square meters");
        unit("gajam", "area", 0.83612736, "square yard", "square yards", "gaj", "gajalu", "gajam", "gajams", "sq yard", "sq yards", "sq yd", "square yard", "square yards");
        unit("cent", "area", 40.468564224, "cent", "cents", "cents", "sentu", "sentlu");
        unit("gunta", "area", 101.17141056, "gunta", "guntas", "guntas", "guntha", "gunthas", "guntalu");
        unit("acre", "area", 4046.8564224, "acre", "acres", "acres", "ekaram", "ekaralu", "ekar");
        unit("hectare", "area", 10000, "hectare", "hectares", "hectares");
        unit("kmph", "speed", 1 / 3.6, "kilometre per hour", "kilometres per hour", "kph", "km per hour", "kilometres per hour", "kilometers per hour", "km/h");
        unit("mph", "speed", 0.44704, "mile per hour", "miles per hour", "miles per hour");
        unit("kb", "data", 1e3, "kilobyte", "kilobytes", "kilobyte", "kilobytes");
        unit("mb", "data", 1e6, "megabyte", "megabytes", "megabyte", "megabytes");
        unit("gb", "data", 1e9, "gigabyte", "gigabytes", "gigabyte", "gigabytes");
        unit("tb", "data", 1e12, "terabyte", "terabytes", "terabyte", "terabytes");
        unit("c", "temp", 0, "degree Celsius", "degrees Celsius", "celsius", "centigrade", "degrees celsius", "degree celsius");
        unit("f", "temp", 0, "degree Fahrenheit", "degrees Fahrenheit", "fahrenheit", "degrees fahrenheit", "degree fahrenheit");
        unit("k", "temp", 0, "kelvin", "kelvin", "kelvin");
    }

    private static final String UNIT;
    static {
        StringBuilder b = new StringBuilder();
        ALIASES.keySet().stream().sorted((a, c) -> c.length() - a.length()).forEach(a -> b.append(b.length() > 0 ? "|" : "").append(Pattern.quote(a)));
        UNIT = "(" + b + ")";
    }
    private static final String NUM = "(-?\\d+(?:\\.\\d+)?)";
    private static final Pattern P1 = Pattern.compile("^(?:convert\\s+|what(?:'s|s| is)\\s+|how much is\\s+|how many\\s+\\S+\\s+is\\s+)?" + NUM + "\\s*" + UNIT + "\\s+(?:to|into|in|as|is how many|2|too)\\s+(?:the\\s+)?" + UNIT + "$"); // the recognizer often writes "to" as "2"
    private static final Pattern P2 = Pattern.compile("^how many\\s+" + UNIT + "\\s+(?:are\\s+|is\\s+)?(?:there\\s+)?(?:in|make|makes|equal|equals|is)\\s+(?:a\\s+|an\\s+)?" + NUM + "?\\s*" + UNIT + "$");

    /** "ek paav kitna gram hota hai", "2 tola mein kitne gram", "oka acre ki enni cents", "1 acre how many cents". */
    private static final Pattern P3 = Pattern.compile("^(?:(\\d+(?:\\.\\d+)?|ek|oka|one|an|a)\\s+)?" + UNIT + "\\s+(?:(?:mein|me|main|ka|ki|ku|lo|ante|is|means)\\s+)?(?:kitna|kitne|kitni|enni|entha|how many)\\s+" + UNIT + "(?:\\s+(?:hota hai|hote hain|hote hai|hoti hai|hai|hain|untayi|avuthundi|avtundi|avuthayi))?$");

    /** {value, from, to} or null. Both units must measure the same thing. */
    static String[] parse(String t) {
        if (t == null) return null;
        String s = t.toLowerCase(Locale.ROOT).replace("°", " degrees ").replaceAll("\\s+", " ").trim();
        Matcher m = P1.matcher(s);
        String v, from, to;
        if (m.matches()) { v = m.group(1); from = m.group(2); to = m.group(3); }
        else if ((m = P2.matcher(s)).matches()) { v = m.group(2) == null ? "1" : m.group(2); from = m.group(3); to = m.group(1); }
        else if ((m = P3.matcher(s)).matches()) { v = m.group(1) == null || !m.group(1).matches("[\\d.]+") ? "1" : m.group(1); from = m.group(2); to = m.group(3); }
        else return null;
        from = ALIASES.get(from); to = ALIASES.get(to);
        if (from == null || to == null || from.equals(to)) return null;
        if (!UNITS.get(from)[0].equals(UNITS.get(to)[0])) return null;
        return new String[]{v, from, to};
    }

    static double convert(double v, String from, String to) {
        String kind = (String) UNITS.get(from)[0];
        if (kind.equals("temp")) {
            double c = from.equals("c") ? v : from.equals("f") ? (v - 32) * 5 / 9 : v - 273.15;
            return to.equals("c") ? c : to.equals("f") ? c * 9 / 5 + 32 : c + 273.15;
        }
        return v * (double) UNITS.get(from)[1] / (double) UNITS.get(to)[1];
    }

    /** 6.21, 1,000, 0.0394 — short and readable for speaking. */
    static String number(double v) {
        double a = Math.abs(v);
        String s;
        if (a != 0 && a < 0.01) s = String.format(Locale.ROOT, "%.4f", v);
        else if (a < 100) s = String.format(Locale.ROOT, "%.2f", v);
        else s = String.format(Locale.ROOT, "%.1f", v);
        s = s.contains(".") ? s.replaceAll("0+$", "").replaceAll("\\.$", "") : s;
        if (a >= 1000) {
            String[] p = s.split("\\.");
            s = String.format(Locale.ROOT, "%,d", Long.parseLong(p[0])) + (p.length > 1 ? "." + p[1] : "");
        }
        return s.equals("-0") ? "0" : s;
    }

    private static String name(String unit, double v) {
        Object[] u = UNITS.get(unit);
        return Math.abs(v) == 1 ? (String) u[2] : (String) u[3];
    }

    /** "10 kilometres is 6.21 miles." */
    static String answer(String[] p) {
        double v = Double.parseDouble(p[0]), r = convert(v, p[1], p[2]);
        return number(v) + " " + name(p[1], v) + " is " + number(r) + " " + name(p[2], r) + ".";
    }
}
