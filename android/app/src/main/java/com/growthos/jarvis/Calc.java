package com.growthos.jarvis;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Offline calculator for spoken maths: "25 times 4", "15 percent of 2000", "square root of 144",
 * "100 divided by 7", "5 squared", "the cube root of 27", "average of 10, 20 and 30", "(2 + 3) x 4". Pure Java, unit-tested. Returns null if the words
 * are not plain maths, so normal commands and questions are never taken as sums.
 */
final class Calc {
    private Calc() { }

    /** The spoken result, e.g. "25 times 4 is 100", or null if this isn't maths. */
    static String answer(String spoken) {
        Double v = eval(spoken);
        if (v == null) return null;
        return "Boss, that's " + format(v) + ".";
    }

    static Double eval(String spoken) {
        String e = toExpression(spoken);
        if (e == null) return null;
        try {
            Parser p = new Parser(e);
            double v = p.expr();
            p.skip();
            if (p.i != e.length() || Double.isNaN(v) || Double.isInfinite(v)) return null;
            return v;
        } catch (RuntimeException ex) { return null; }
    }

    /** Spoken words to symbols. Returns null when anything other than numbers and maths words is left. */
    static String toExpression(String spoken) {
        if (spoken == null) return null;
        String t = " " + spoken.toLowerCase(Locale.ROOT).replace(",", "").replace("×", "*").replace("÷", "/").replace("−", "-") + " ";
        t = SPACES.matcher(t).replaceAll(" ");
        if (!HAS_DIGIT.matcher(t).matches()) return null;
        for (int i = 0; i < SAID.length; i++) t = SAID[i].matcher(t).replaceAll(IN_WORDS[i][1]);
        t = total(t);
        String[][] words = {
                {" square root of ", " r "}, {" root of ", " r "}, {" squared ", " ^2 "}, {" cubed ", " ^3 "},
                {" to the power of ", " ^ "}, {" to the power ", " ^ "}, {" power ", " ^ "},
                {" percent of ", " %of "}, {" % of ", " %of "}, {"% of ", " %of "},
                {" multiplied by ", " * "}, {" times ", " * "}, {" into ", " * "}, {" x ", " * "},
                {" divided by ", " / "}, {" by ", " / "}, {" over ", " / "},
                {" plus ", " + "}, {" add ", " + "}, {" and ", " + "}, {" minus ", " - "}, {" less ", " - "},
                {" point ", " . "}, {" open bracket ", " ( "}, {" close bracket ", " ) "}};
        for (String[] w : words) t = t.replace(w[0], w[1]);
        t = SPACED_POINT.matcher(t).replaceAll("$1.$2").trim();
        if (!ONLY_MATHS.matcher(t).matches()) return null;
        // Must contain an operator: a lone number is not a sum.
        if (!HAS_OPERATOR.matcher(t).matches()) return null;
        return SPACES.matcher(t).replaceAll("");
    }

    private static final String N = "(\\d+(?:\\.\\d+)?)";
    /** "The square root of 144", "the cube of 5", "half of 350", "25 square", "50 is what percent of 200". */
    private static final String[][] IN_WORDS = {
            {"^ (?:the )?(?:(?:value|answer|result) of )?", " "}, {" cube root of " + N + " ", " $1 ^ (1 / 3) "}, {" square of " + N + " ", " $1 ^2 "}, {" cube of " + N + " ", " $1 ^3 "},
            {" " + N + " (?:ka )?square $", " $1 ^2 "}, {" " + N + " (?:ka )?cube $", " $1 ^3 "}, {" half of ", " 1 / 2 * "}, {" (?:a |one )?(?:quarter|fourth) of ", " 1 / 4 * "}, {" (?:a |one )?third of ", " 1 / 3 * "},
            {" (?:double|twice)(?: of)? " + N + " ", " 2 * $1 "}, {" difference (?:between|of) " + N + " and " + N + " ", " $1 - $2 "}, {" product of " + N + " and " + N + " ", " $1 * $2 "},
            {" what percent(?:age)? of " + N + " is " + N + " ", " $2 / $1 * 100 "}, {" " + N + " is what percent(?:age)? of " + N + " ", " $1 / $2 * 100 "}};
    private static final Pattern[] SAID = new Pattern[IN_WORDS.length];
    static { for (int i = 0; i < SAID.length; i++) SAID[i] = Pattern.compile(IN_WORDS[i][0]); }
    private static final Pattern TOTAL = Pattern.compile(" (sum|total|average|mean|addition) of ((?:" + N + " (?:and )?){2,20})$");

    /** "The sum of 45 and 55", "average of 10, 20 and 30". */
    private static String total(String t) {
        java.util.regex.Matcher m = TOTAL.matcher(t);
        if (!m.find()) return t;
        String[] n = m.group(2).replace("and ", "").trim().split(" ");
        return t.substring(0, m.start()) + " (" + String.join(" + ", n) + ")" + (m.group(1).matches("average|mean") ? " / " + n.length : "") + " ";
    }

    // All compiled once: toExpression() runs for every utterance that might be a sum.
    private static final Pattern SPACES = Pattern.compile("\\s+");
    private static final Pattern SPACED_POINT = Pattern.compile("(\\d) \\. (\\d)");
    private static final Pattern ONLY_MATHS = Pattern.compile("[0-9.+\\-*/^()r% of\\s]+");
    private static final Pattern HAS_DIGIT = Pattern.compile(".*\\d.*");
    private static final Pattern HAS_OPERATOR = Pattern.compile(".*(?:[+*/^r]|%of|\\d\\s*-|\\)\\s*-).*");

    static String format(double v) {
        if (Math.abs(v - Math.rint(v)) < 1e-9 && Math.abs(v) < 1e15) return String.valueOf((long) Math.rint(v));
        return new BigDecimal(v).setScale(4, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    /** Small recursive-descent parser: + - * / ^, brackets, r (square root), a %of b. */
    private static final class Parser {
        final String s; int i;
        Parser(String s) { this.s = s; }
        void skip() { while (i < s.length() && s.charAt(i) == ' ') i++; }
        boolean eat(String tok) { skip(); if (s.startsWith(tok, i)) { i += tok.length(); return true; } return false; }

        double expr() {
            double v = term();
            while (true) {
                if (eat("+")) v += term();
                else if (eat("-")) v -= term();
                else return v;
            }
        }

        double term() {
            double v = factor();
            while (true) {
                if (eat("*")) v *= factor();
                else if (eat("/")) { double d = factor(); if (d == 0) throw new ArithmeticException(); v /= d; }
                else if (eat("%of")) v = v / 100.0 * factor();
                else return v;
            }
        }

        double factor() {
            double b = unary();
            if (eat("^")) return Math.pow(b, factor());
            return b;
        }

        double unary() {
            if (eat("-")) return -unary();
            if (eat("+")) return unary();
            if (eat("r")) { double v = unary(); if (v < 0) throw new ArithmeticException(); return Math.sqrt(v); }
            if (eat("(")) { double v = expr(); if (!eat(")")) throw new IllegalArgumentException(); return v; }
            skip();
            int st = i;
            while (i < s.length() && (Character.isDigit(s.charAt(i)) || s.charAt(i) == '.')) i++;
            if (st == i) throw new IllegalArgumentException();
            return Double.parseDouble(s.substring(st, i));
        }
    }
}
