package com.growthos.jarvis;

import java.util.regex.Pattern;

/**
 * "tell me a fun fact", "give me a motivational quote", "ek quote sunao": a short line from a small built-in list, at once
 * and with no internet. Like the jokes, they come in turn, so the same one does not come back until the list has gone round.
 */
final class FactsAndQuotes {
    private FactsAndQuotes() { }

    private static final Pattern FACT = Pattern.compile("^(?:(?:can you |could you |please )?(?:tell|give|say)(?: me| us)? (?:a |another |one more |one |an )?"
            + "(?:fun |random |interesting |cool )?fact|(?:another|one more|a) (?:fun |random )?fact(?: please)?|fun fact|did you know"
            + "|(?:ek |koi )?(?:fun |interesting )?fact (?:sunao|batao)|oka fact cheppu"
            + "|(?:tell|teach|surprise)(?: me)?(?: with)? something (?:new|interesting|cool|fun|amazing|i don't know)(?: today)?|(?:kuch|koi) (?:naya|interesting|mazedar) (?:batao|sunao|baat batao))$");
    private static final Pattern QUOTE = Pattern.compile("^(?:(?:can you |could you |please )?(?:tell|give|say|read)(?: me| us)? (?:a |another |one more |one |the )?"
            + "(?:motivational |inspiring |inspirational |good )?(?:quote|thought)(?: of the day| for today)?|(?:another|one more|a) (?:motivational )?quote(?: please)?"
            + "|(?:quote|thought) (?:of the day|for today)|motivate me|(?:ek |koi )?(?:motivational )?(?:quote|thought) (?:sunao|batao)|oka quote cheppu)$");

    private static final String[] FACTS = {
            "Honey never spoils. Pots of it found in old Egyptian tombs were still fine to eat.",
            "An octopus has three hearts and blue blood.",
            "Bananas are berries, but strawberries are not.",
            "A day on Venus is longer than its year.",
            "The Eiffel Tower grows about 15 centimetres taller in summer, because the iron expands in the heat.",
            "India's national calendar usually starts its year on the 22nd of March.",
            "Sharks were around before trees were.",
            "Your brain uses about a fifth of your body's energy, though it's only about 2 percent of your weight.",
            "There are more possible chess games than atoms in the known universe.",
            "A group of flamingos is called a flamboyance.",
            "Hot water can freeze faster than cold water in some conditions. It's called the Mpemba effect.",
            "Chess was born in India, as a game called chaturanga.",
    };
    private static final String[] QUOTES = {
            "Arise, awake, and stop not till the goal is reached. Swami Vivekananda.",
            "You have to dream before your dreams can come true. A. P. J. Abdul Kalam.",
            "Be the change you wish to see in the world. Mahatma Gandhi.",
            "It always seems impossible until it's done. Nelson Mandela.",
            "The secret of getting ahead is getting started. Mark Twain.",
            "Well done is better than well said. Benjamin Franklin.",
            "Do what you can, with what you have, where you are. Theodore Roosevelt.",
            "Small steps every day add up to big results.",
            "Don't watch the clock; do what it does. Keep going. Sam Levenson.",
            "Fall seven times, stand up eight. A Japanese proverb.",
    };
    private static int nextFact = (int) (System.currentTimeMillis() / 1000 % FACTS.length);
    private static int nextQuote = (int) (System.currentTimeMillis() / 1000 % QUOTES.length);

    /** {"INFO", "moto14:fact" or "moto14:quote", ""} for such an ask, else null. */
    static String[] parse(String t) {
        if (t == null || t.length() > 60) return null;
        if ((t.contains("fact") || t.contains("did you know") || t.contains("something") || t.contains("kuch ") || t.contains("koi ")) && FACT.matcher(t).matches()) return new String[]{"INFO", "moto14:fact", ""};
        if ((t.contains("quote") || t.contains("thought") || t.contains("motivate")) && QUOTE.matcher(t).matches()) return new String[]{"INFO", "moto14:quote", ""};
        return null;
    }

    /** The next fun fact in turn. */
    static synchronized String fact() {
        String f = FACTS[nextFact];
        nextFact = (nextFact + 1) % FACTS.length;
        return f;
    }

    /** The next quote in turn. */
    static synchronized String quote() {
        String q = QUOTES[nextQuote];
        nextQuote = (nextQuote + 1) % QUOTES.length;
        return q;
    }

    static int facts() { return FACTS.length; }

    static int quotes() { return QUOTES.length; }
}
