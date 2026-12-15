package com.growthos.jarvis;

import android.content.Context;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Facts the user asks Jarvis to remember ("remember that my wife's name is Priya"). Stored in the
 * app's private files on the phone. They are added to what the brain reads so answers are personal.
 * Passwords, PINs, OTPs, card and bank details are refused and never stored.
 */
final class Memory {
    private Memory() { }

    static final int MAX = 50;
    private static final Pattern SECRET = Pattern.compile("(?is).*(\\botp\\b|one[- ]time|password|passcode|pass code|\\bpin\\b|\\bcvv\\b|\\bupi\\b|"
            + "card number|account number|a/c|ifsc|net ?banking|login|secret code|security code|\\b\\d{12,19}\\b).*");

    /** True for things Jarvis must never store. Pure Java, unit-tested. */
    static boolean secret(String fact) { return fact == null || SECRET.matcher(fact).matches(); }

    /** "my wife's name is priya" -> "Boss's wife's name is priya" style is left to the brain; we only tidy. */
    static String tidy(String fact) {
        String f = fact.trim().replaceAll("\\s+", " ");
        if (f.length() > 200) f = f.substring(0, 200);
        return f.isEmpty() ? f : Character.toUpperCase(f.charAt(0)) + f.substring(1);
    }

    private static File file(Context c) { return new File(c.getFilesDir(), "memory.txt"); }

    static synchronized List<String> all(Context c) {
        List<String> out = new ArrayList<>();
        try {
            File f = file(c);
            if (f.exists()) for (String l : Files.readAllLines(f.toPath(), StandardCharsets.UTF_8)) if (!l.trim().isEmpty()) out.add(l.trim());
        } catch (Exception ex) { ErrorLog.ignored("Memory.all", ex); }
        return out;
    }

    private static void write(Context c, List<String> facts) throws Exception {
        Files.write(file(c).toPath(), String.join("\n", facts).getBytes(StandardCharsets.UTF_8));
    }

    /** Returns false if the fact looks like a secret (not stored). */
    static synchronized boolean add(Context c, String fact) throws Exception {
        if (secret(fact)) return false;
        String f = tidy(fact);
        if (f.isEmpty()) return false;
        List<String> facts = all(c);
        facts.removeIf(x -> x.equalsIgnoreCase(f));
        facts.add(f);
        while (facts.size() > MAX) facts.remove(0);
        write(c, facts);
        return true;
    }

    /** Removes facts containing all the given words. Returns how many were removed. */
    static synchronized int forget(Context c, String about) throws Exception {
        List<String> facts = all(c);
        int before = facts.size();
        String[] words = about.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9\\s]", " ").trim().split("\\s+");
        facts.removeIf(x -> {
            String l = x.toLowerCase(Locale.ROOT);
            for (String w : words) if (w.length() > 1 && !l.contains(w)) return false;
            return true;
        });
        write(c, facts);
        return before - facts.size();
    }

    static synchronized void clear(Context c) { file(c).delete(); }

    static String speak(Context c) {
        List<String> f = all(c);
        if (f.isEmpty()) return "Boss, you haven't asked me to remember anything yet. Say: remember that, and the fact.";
        StringBuilder b = new StringBuilder("Boss, I remember ").append(f.size()).append(f.size() == 1 ? " thing. " : " things. ");
        for (int i = Math.max(0, f.size() - 8); i < f.size(); i++) b.append(f.get(i)).append(". ");
        return b.toString().trim();
    }

    private static final java.util.Set<String> STOP = new java.util.HashSet<>(java.util.Arrays.asList(
            "my", "the", "a", "an", "is", "are", "was", "were", "what", "whats", "where", "wheres", "when", "whens", "who", "whos", "which",
            "did", "do", "does", "i", "you", "me", "put", "keep", "kept", "left", "leave", "park", "parked", "tell", "told", "about", "of",
            "in", "on", "at", "to", "for", "know", "remember", "your", "it", "that", "this", "please", "boss", "jarvis", "have", "has"));

    /** Lowercase words without "'s" and plural "s", so "keys" finds "key" and "wife's" finds "wife". */
    private static List<String> words(String text) {
        List<String> out = new ArrayList<>();
        for (String w : text.toLowerCase(Locale.ROOT).replaceAll("'s\\b", "").replaceAll("[^a-z0-9\\s]", " ").trim().split("\\s+")) {
            if (w.isEmpty()) continue;
            if (w.length() > 3 && w.endsWith("s") && !w.endsWith("ss")) w = w.substring(0, w.length() - 1);
            out.add(w);
        }
        return out;
    }

    /**
     * The saved fact that answers a question ("where are my keys" → "My keys are in the top drawer"), or null.
     * Every content word of the question must be in the fact (two out of three for longer questions); the newest
     * fact wins a tie. Pure Java, unit-tested.
     */
    static String recall(List<String> facts, String question) {
        List<String> want = new ArrayList<>();
        for (String w : words(question)) if (!STOP.contains(w) && !want.contains(w)) want.add(w);
        if (want.isEmpty()) return parked(facts, question);
        int need = want.size() <= 2 ? want.size() : (int) Math.ceil(want.size() * 2 / 3.0);
        String best = null; int bestScore = 0;
        for (String f : facts) {
            List<String> have = words(f);
            int score = 0;
            for (String w : want) if (have.contains(w)) score++;
            if (score >= need && score >= bestScore) { best = f; bestScore = score; }
        }
        // "where is my car" with only "I parked at level 2" saved: the parking fact answers it.
        if (best == null && VEHICLES.containsAll(want)) return parked(facts, "parked");
        return best;
    }

    private static final java.util.Set<String> VEHICLES = new java.util.HashSet<>(java.util.Arrays.asList("car", "bike", "scooty", "scooter", "vehicle", "gaadi", "gadi"));

    private static final Pattern PARK = Pattern.compile("(?i).*\\bpark(?:ed|ing)?\\b.*");

    /** "where did I park" has only park words left: the newest fact about parking, or null. */
    private static String parked(List<String> facts, String question) {
        if (question == null || !PARK.matcher(question).matches()) return null;
        for (int i = facts.size() - 1; i >= 0; i--) if (PARK.matcher(facts.get(i)).matches()) return facts.get(i);
        return null;
    }

    /** Details people type into forms. Only these, so "type my name is Ravi" is still typed word for word. */
    private static final Pattern MY_THING = Pattern.compile("^(?:my|our)\\s+(email|e-mail|email address|email id|mail id|phone number|phone|mobile number|mobile|number|contact number|whatsapp number|"
            + "address|home address|office address|work address|name|full name|first name|last name|surname|website|company|company name|office|city|zip code|postal code|"
            + "date of birth|birthday|username|user name|linkedin|github|gst number|vehicle number|car number)$");

    /** True for "my email", "my address" …: words Jarvis replaces with what you told it. */
    static boolean isDetail(String words) { return words != null && MY_THING.matcher(words.trim().toLowerCase(Locale.ROOT)).matches(); }
    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)+");
    private static final Pattern PHONE = Pattern.compile("\\+?\\d[\\d\\s-]{6,}\\d");

    /**
     * "type my email" → the e-mail you told Jarvis to remember ("my email is ravi@x.com" → "ravi@x.com").
     * Null when the words are not "my …", or nothing was remembered about it. Secrets are never remembered, so never typed.
     */
    static String valueOf(List<String> facts, String what) {
        Matcher m = MY_THING.matcher(what == null ? "" : what.trim().toLowerCase(Locale.ROOT));
        if (!m.matches()) return null;
        String thing = m.group(1);
        boolean email = thing.matches(".*\\b(?:email|e-mail|mail)\\b.*"), phone = !email && thing.matches(".*\\b(?:phone|mobile|number|contact)\\b.*") && !thing.matches("(?:gst|vehicle|car) number");
        if (email || phone) { // the fact that holds an e-mail / a phone number and names it
            for (String f : facts) {
                String l = f.toLowerCase(Locale.ROOT);
                Matcher v = (email ? EMAIL : PHONE).matcher(f);
                if (v.find() && (email ? l.matches(".*\\b(?:email|e-mail|mail)\\b.*") : l.matches(".*\\b(?:phone|mobile|number|contact|whatsapp)\\b.*"))) return v.group().trim();
            }
            return null;
        }
        String fact = recall(facts, thing);
        if (fact == null) return null;
        // "my address is 12 MG Road, Hyderabad" → after " is "; "My office is in Hitec City" → after " is in "
        Matcher v = Pattern.compile("(?i)\\b(?:is|are|=|:)\\s+(?:in\\s+|at\\s+)?(.+)$").matcher(fact);
        return v.find() ? v.group(1).replaceAll("[.\\s]+$", "").trim() : null;
    }

    /** A fact said back to its owner: "My keys are in the drawer" → "your keys are in the drawer". */
    static String toYou(String fact) {
        String[] w = fact.split(" ");
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < w.length; i++) {
            String x = w[i], l = x.toLowerCase(Locale.ROOT), y;
            switch (l) {
                case "my": y = "your"; break;
                case "mine": y = "yours"; break;
                case "i": y = "you"; break;
                case "i'm": case "im": y = "you're"; break;
                case "me": y = "you"; break;
                case "am": y = i > 0 && w[i - 1].equalsIgnoreCase("i") ? "are" : x; break;
                case "myself": y = "yourself"; break;
                default: y = x;
            }
            b.append(i > 0 ? " " : "").append(y);
        }
        return b.toString();
    }

    /** For the brain prompt. */
    static String forPrompt(Context c) {
        List<String> f = all(c);
        if (f.isEmpty()) return "";
        StringBuilder b = new StringBuilder();
        for (String x : f) b.append("- ").append(x).append('\n');
        return b.toString();
    }
}
