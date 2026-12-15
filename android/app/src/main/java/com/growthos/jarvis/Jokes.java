package com.growthos.jarvis;

import java.util.regex.Pattern;

/**
 * "tell me a joke", "ek joke sunao", "oka joke cheppu": a short clean joke from a small built-in list, at once and with
 * no internet. They come in turn, so the same one does not come back until the list has gone round.
 */
final class Jokes {
    private Jokes() { }

    private static final Pattern ASK = Pattern.compile("^(?:(?:can you |could you |please )?(?:tell|say)(?: me| us)? (?:a |another |one more |one )?(?:joke|funny joke)s?"
            + "|(?:another|one more|a) joke(?: please)?|make me laugh|joke time)$");

    private static final String[] JOKES = {
            "Why did the phone wear glasses? Because it lost its contacts.",
            "I told my phone a joke about Wi-Fi. It didn't get the connection.",
            "Why was the computer cold? It left its Windows open.",
            "Teacher: why are you late? Student: the sign said school ahead, go slow.",
            "Why don't eggs tell jokes? They'd crack each other up.",
            "My battery and I have one thing in common. We both need a charge after lunch.",
            "Why did the math book look sad? It had too many problems.",
            "What do you call a fake noodle? An impasta.",
            "Why did the scarecrow win an award? He was outstanding in his field.",
            "Doctor: you need to stay away from screens. Patient: so no more video calls with you, doctor?",
            "Why did the cricket ball go to school? To get a little more spin.",
            "I asked the auto driver for a ride to the moon. He said, meter se chalega, Boss.",
            "Why can't a bicycle stand on its own? It's two tired.",
            "What did the ocean say to the beach? Nothing, it just waved.",
            "Why did the chai go to therapy? It was feeling a little steeped.",
    };
    private static int next = (int) (System.currentTimeMillis() / 1000 % JOKES.length);

    /** {"INFO", "moto14:joke", ""} for an ask for a joke, else null. */
    static String[] parse(String t) {
        return t != null && (t.contains("joke") || t.contains("laugh")) && ASK.matcher(t).matches() ? new String[]{"INFO", "moto14:joke", ""} : null;
    }

    /** The next joke in turn. */
    static synchronized String next() {
        String j = JOKES[next];
        next = (next + 1) % JOKES.length;
        return j;
    }

    static int count() { return JOKES.length; }
}
