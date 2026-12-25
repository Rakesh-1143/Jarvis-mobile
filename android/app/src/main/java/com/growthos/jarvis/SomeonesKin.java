package com.growthos.jarvis;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "priya's dad", "ravi ke papa", "ravi vaalla amma": someone else's family, so neither Priya nor the owner's own dad.
 * Only a contact saved with both words ("Priya Dad", "Ravi Mother") is that person. Pure Java.
 */
final class SomeonesKin {
    private SomeonesKin() {}

    private static final String OWN = "(?!(?:my|the|our|naa|na|maa|ma|mana|mera|mere|meri|apne|apni|hamare|hamari|to|and|hey|hi|call|message|text|tell)\\b)";
    private static final String KIN = "(amma|mom|mummy|mommy|mother|mum|maa|ammi|mamma|nanna|dad|daddy|papa|father|appa|abba|wife|bharya|pellam|biwi|husband|hubby|bhartha|pati|anna|annayya|brother|bro|bhai|bhaiya"
            + "|tammudu|thammudu|akka|sister|sis|behen|didi|chelli|chellelu|son|daughter|beta|beti|koduku|kuturu|uncle|aunty|aunt|friend|grandma|grandmother|grandpa|grandfather)";
    /** With "'s", "ke" or "vaalla": any relative. */
    private static final Pattern WHOSE = Pattern.compile("^" + OWN + "([\\p{L}]+(?:\\s[\\p{L}]+)??)(?:'s|\\s+(?:ke|ka|ki|wale|wala|wali|vaa?lla|vaa?la|valla))\\s+" + KIN + "$");
    /** Without: only words nobody adds to a name out of respect ("ravi anna", "lakshmi amma" are Ravi and Lakshmi; "mummy papa" are two people). */
    private static final Pattern BARE = Pattern.compile("^" + OWN + "(?!" + KIN.replace("(", "(?:") + "\\s)([\\p{L}]+)\\s+(nanna|dad|daddy|papa|father|mom|mummy|mother|mum|wife|husband|bharya|friend)$");

    /** {whose, relation, "said" when it was "'s", "ke" or "vaalla", else null}, or null for anyone else. */
    static String[] of(String spoken) {
        String t = spoken == null ? "" : spoken.trim().toLowerCase(Locale.ROOT).replace('\u2019', '\'').replaceAll("\\s+", " ");
        Matcher m = WHOSE.matcher(t);
        if (m.matches()) return new String[]{m.group(1), m.group(2), "said"};
        return (m = BARE.matcher(t)).matches() ? new String[]{m.group(1), m.group(2), null} : null;
    }

    /** True when a one-word name would cut "priya's dad" in two. */
    static boolean cutShort(String[] words) {
        return words.length > 1 && words[0].matches(".+['\u2019]s") && of(words[0] + " " + words[1]) != null;
    }

    /** The contact saved with both the name and a word for that relation, or null. */
    static AppMatcher.App find(String[] kin, String[][] relations, List<AppMatcher.App> people) {
        for (AppMatcher.App p : people) {
            String name = " " + AppMatcher.norm(p.label) + " " + (p.latin == null ? "" : AppMatcher.norm(p.latin) + " ");
            if (!name.contains(" " + kin[0] + " ") && !name.contains(" " + kin[0] + "s ")) continue;
            if (name.contains(" " + kin[1] + " ")) return p;
            for (String[] group : relations) if (Arrays.asList(group).contains(kin[1])) for (String word : group) if (name.contains(" " + word + " ")) return p;
        }
        return null;
    }
}
