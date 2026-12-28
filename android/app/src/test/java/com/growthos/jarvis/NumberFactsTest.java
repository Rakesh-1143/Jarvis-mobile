package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** School maths that is worked out on the phone. */
public class NumberFactsTest {
    private static void is(String words, String heard) { assertEquals(heard, words, NumberFacts.answer(heard)); }

    @Test public void primeNumbers() {
        is("Yes, 97 is a prime number. Only 1 and 97 divide it.", "is 97 a prime number");
        is("No, 91 isn't a prime number. It is 7 times 13.", "Is 91 prime?");
        is("No, 1 isn't a prime number. The smallest one is 2.", "is 1 a prime number or not");
        is("Yes, 999999937 is a prime number. Only 1 and 999999937 divide it.", "is 999999937 a prime number");
        is("The 10th prime number is 29.", "what is the 10th prime number");
        is("The 1st prime number is 2.", "1st prime number");
        is("The prime numbers up to 20 are 2, 3, 5, 7, 11, 13, 17 and 19.", "prime numbers up to 20");
        is("The first 5 prime numbers are 2, 3, 5, 7 and 11.", "what are the first 5 prime numbers");
        is("A prime number is divided only by 1 and itself. The first ten are 2, 3, 5, 7, 11, 13, 17, 19, 23 and 29.", "what are prime numbers");
        assertNull("too long to listen to", NumberFacts.answer("prime numbers up to 900"));
    }

    @Test public void factorsAndMultiples() {
        is("The factors of 36 are 1, 2, 3, 4, 6, 9, 12, 18 and 36.", "factors of 36");
        is("60 is 2 times 2 times 3 times 5.", "what are the prime factors of 60");
        is("13 is a prime number itself.", "prime factors of 13");
        is("The LCM of 12 and 18 is 36.", "what is the lcm of 12 and 18");
        is("The HCF of 12, 18 and 30 is 6.", "hcf of 12, 18 and 30");
        is("The HCF of 48 and 36 is 12.", "find the greatest common divisor of 48 and 36");
        assertNull(NumberFacts.answer("lcm of 0 and 5"));
    }

    @Test public void otherNumbers() {
        is("The factorial of 5 is 120.", "what is 5 factorial");
        is("The factorial of 20 is 2432902008176640000.", "factorial of 20");
        assertNull(NumberFacts.answer("factorial of 50"));
        is("50 in Roman numerals is L.", "what is the roman number for 50");
        is("1994 in Roman numerals is M C M X C I V.", "1994 in roman numerals");
        assertNull(NumberFacts.answer("5000 in roman numerals"));
        is("10 in binary is 1 0 1 0.", "convert 10 to binary");
        is("7 is an odd number.", "is 7 odd or even");
        is("12 is an even number.", "is 12 an odd number");
    }

    @Test public void everythingElseIsLeftAlone() {
        for (String t : new String[]{"what is 5 plus 5", "call 100", "set an alarm for 7", "who is the prime minister of india", "prime video", "is 5 pm ok", "play 2 states", "what is the factor of safety", "alarm at 6 30", "", "7"}) assertNull(t, NumberFacts.answer(t));
        assertNull(NumberFacts.answer(null));
    }
}
