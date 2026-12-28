package com.growthos.jarvis;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * School maths that isn't a sum: "is 97 a prime number", "factors of 36", "LCM of 12 and 18", "5 factorial", "50 in
 * roman numerals", "10 in binary". Worked out on the phone, so it is right, at once and with no internet. Sums are
 * {@link Calc}'s. Null when it is something else. Plain Java (NumberFactsTest).
 */
final class NumberFacts {
    private NumberFacts() { }

    private static final String ASK = "^(?:what(?:'s| is| are)|whats|find|tell me|calculate|give me|list|write|convert|how do you write)?\\s*(?:the |all )?(?:the )?", N = "(\\d{1,9})";
    private static final Pattern PRIME = Pattern.compile("^(?:is|check if|check whether) " + N + " (?:is )?(?:an? )?prime(?: number)?(?: or not| or composite)?$|^" + N + " is (?:an? )?prime(?: number)?(?: or not)?$");
    private static final Pattern NTH_PRIME = Pattern.compile(ASK + "(\\d{1,4})(?:st|nd|rd|th) prime number$");
    private static final Pattern PRIMES = Pattern.compile(ASK + "(?:(?:first )?(\\d{1,2}) prime numbers|prime numbers (?:up to|upto|below|under|less than|till|from 1 to|between 1 and) (\\d{1,3})|prime numbers)$");
    private static final Pattern FACTORS = Pattern.compile(ASK + "(prime )?(?:factors|divisors) of " + N + "$");
    private static final Pattern COMMON = Pattern.compile(ASK + "(lcm|l c m|least common multiple|lowest common multiple|hcf|h c f|gcd|g c d|gcf|highest common factor|greatest common (?:divisor|factor)) of ((?:\\d{1,7}(?:,? and |, | |$)){2,6})$");
    private static final Pattern FACTORIAL = Pattern.compile(ASK + "(?:factorial (?:of )?(\\d{1,2})|(\\d{1,2}) factorial)$");
    private static final Pattern ROMAN = Pattern.compile(ASK + "(?:roman (?:number|numeral|numerals|letter|form)s? (?:for|of) (\\d{1,4})|(\\d{1,4}) in roman(?: numbers?| numerals?| letters?)?)$");
    private static final Pattern BINARY = Pattern.compile(ASK + "(?:binary (?:number |form |code |value )?(?:for|of) " + N + "|" + N + " (?:in|to|into) binary(?: number| form)?)$");
    private static final Pattern ODD = Pattern.compile("^is " + N + " (?:an? )?(?:odd|even)(?: number)?(?: or (?:an? )?(?:odd|even)(?: number)?)?$");

    /** The answer in words, or null. */
    static String answer(String heard) {
        if (heard == null || heard.length() > 90) return null;
        String t = heard.toLowerCase(Locale.ROOT).replaceAll("(?<=\\d),(?=\\d{2,3}\\b)", "").replaceAll("[?!.]+$", "").replaceAll("\\s+", " ").trim();
        if (!t.matches(".*(?:\\d|prime).*")) return null;
        Matcher m;
        if ((m = PRIME.matcher(t)).matches()) return prime(Integer.parseInt(first(m)));
        if ((m = NTH_PRIME.matcher(t)).matches()) return nthPrime(Integer.parseInt(m.group(1)), t);
        if ((m = PRIMES.matcher(t)).matches()) return primes(m.group(1), m.group(2));
        if ((m = FACTORS.matcher(t)).matches()) return factors(Integer.parseInt(m.group(2)), m.group(1) != null);
        if ((m = COMMON.matcher(t)).matches()) return common(m.group(1).matches("l.*"), m.group(2).split("[^\\d]+"));
        if ((m = FACTORIAL.matcher(t)).matches()) return factorial(Integer.parseInt(first(m)));
        if ((m = ROMAN.matcher(t)).matches()) return roman(Integer.parseInt(first(m)));
        if ((m = BINARY.matcher(t)).matches()) return first(m) + " in binary is " + spaced(Integer.toBinaryString(Integer.parseInt(first(m)))) + ".";
        if ((m = ODD.matcher(t)).matches()) return m.group(1) + " is an " + (Integer.parseInt(m.group(1)) % 2 == 0 ? "even" : "odd") + " number.";
        return null;
    }

    private static String first(Matcher m) {
        for (int i = 1; i <= m.groupCount(); i++) if (m.group(i) != null) return m.group(i);
        return "";
    }

    /** The smallest number above 1 that divides n. */
    private static int divisor(int n) {
        for (int d = 2; (long) d * d <= n; d++) if (n % d == 0) return d;
        return n;
    }

    private static boolean isPrime(int n) { return n > 1 && divisor(n) == n; }

    private static String prime(int n) {
        if (n < 2) return "No, " + n + " isn't a prime number. The smallest one is 2.";
        int d = divisor(n);
        return d == n ? "Yes, " + n + " is a prime number. Only 1 and " + n + " divide it." : "No, " + n + " isn't a prime number. It is " + d + " times " + n / d + ".";
    }

    private static String nthPrime(int nth, String asked) {
        if (nth < 1) return null;
        int n = 1;
        for (int found = 0; found < nth; ) if (isPrime(++n)) found++;
        return "The " + asked.replaceFirst(".*?(\\d+(?:st|nd|rd|th)) prime number$", "$1") + " prime number is " + n + ".";
    }

    private static String primes(String howMany, String upTo) {
        int count = howMany == null ? upTo == null ? 10 : 200 : Integer.parseInt(howMany), top = upTo == null ? Integer.MAX_VALUE : Integer.parseInt(upTo);
        if (count < 1 || top < 2 || count > 30 && upTo == null || top > 100 && upTo != null) return null; // too long to listen to
        List<String> all = new ArrayList<>();
        for (int n = 2; n <= top && all.size() < count; n++) if (isPrime(n)) all.add(String.valueOf(n));
        return (howMany == null && upTo == null ? "A prime number is divided only by 1 and itself. The first ten are " : upTo != null ? "The prime numbers up to " + top + " are " : "The first " + count + " prime numbers are ") + list(all) + ".";
    }

    private static String factors(int n, boolean prime) {
        if (n < 1) return null;
        List<String> all = new ArrayList<>();
        if (prime) for (int left = n; left > 1; left /= divisor(left)) all.add(String.valueOf(divisor(left)));
        else {
            List<String> high = new ArrayList<>();
            for (int d = 1; (long) d * d <= n; d++) if (n % d == 0) { all.add(String.valueOf(d)); if (d != n / d) high.add(0, String.valueOf(n / d)); }
            all.addAll(high);
        }
        if (all.isEmpty() || all.size() > 40) return null;
        return prime ? isPrime(n) ? n + " is a prime number itself." : n + " is " + String.join(" times ", all) + "." : all.size() == 1 ? "The only factor of 1 is 1." : "The factors of " + n + " are " + list(all) + ".";
    }

    private static String common(boolean lcm, String[] of) {
        BigInteger v = new BigInteger(of[0]);
        for (String s : of) {
            BigInteger n = new BigInteger(s);
            if (n.signum() == 0) return null;
            v = lcm ? v.divide(v.gcd(n)).multiply(n) : v.gcd(n);
        }
        return "The " + (lcm ? "LCM" : "HCF") + " of " + list(java.util.Arrays.asList(of)) + " is " + v + ".";
    }

    private static String factorial(int n) {
        if (n > 20) return null; // too long to say
        long v = 1;
        for (int i = 2; i <= n; i++) v *= i;
        return "The factorial of " + n + " is " + v + ".";
    }

    private static String roman(int n) {
        if (n < 1 || n > 3999) return null;
        int[] value = {1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1};
        String[] sign = {"M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I"};
        StringBuilder b = new StringBuilder();
        for (int i = 0, left = n; i < value.length; i++) for (; left >= value[i]; left -= value[i]) b.append(sign[i]);
        return n + " in Roman numerals is " + spaced(b.toString()) + ".";
    }

    /** Letter by letter, so that it is spelled and not read as a word or a big number. */
    private static String spaced(String s) { return s.replaceAll("(?<=.)(?=.)", " "); }

    private static String list(List<String> l) { return l.size() == 1 ? l.get(0) : String.join(", ", l.subList(0, l.size() - 1)) + " and " + l.get(l.size() - 1); }
}
