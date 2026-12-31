package com.growthos.jarvis;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Directions to MG Road by bus", "take me to the park walking", "navigate to office on bike": the place and how to go.
 * Bus, metro and train open Google Maps' public transport route; walking, cycling, two-wheeler and car start that kind
 * of navigation. Plain Java (unit-tested).
 */
final class TravelMode {
    private TravelMode() { }

    private static final Pattern MODE = Pattern.compile("^(.+?)\\s+(?:(?:by|on|via|using|in)\\s+(?:a\\s+|the\\s+)?)?(bus|metro|train|local train|mmts|transit|public transport|walk|walking|foot|on foot|bicycle|cycle|bike|scooty|scooter|two wheeler|car|auto)$");

    /** {place, mode}: mode is "transit", "w" (walk), "b" (bicycle), "l" (two-wheeler), "d" (car) or "" when none was said. */
    static String[] split(String place) {
        if (place == null) return new String[]{"", ""};
        Matcher m = MODE.matcher(place.trim().toLowerCase(java.util.Locale.ROOT));
        if (!m.matches() || m.group(1).length() < 2) return new String[]{place.trim(), ""};
        String how = m.group(2), mode;
        switch (how) {
            case "bus": case "metro": case "train": case "local train": case "mmts": case "transit": case "public transport": mode = "transit"; break;
            case "walk": case "walking": case "foot": case "on foot": mode = "w"; break;
            case "bicycle": case "cycle": mode = "b"; break;
            case "bike": case "scooty": case "scooter": case "two wheeler": mode = "l"; break;
            default: mode = "d";
        }
        // "the bus stop", "the metro": a place, not how to go
        if (m.group(1).matches("(?:the|nearest|a)") ) return new String[]{place.trim(), ""};
        return new String[]{m.group(1), mode};
    }

    /** "&travelmode=walking" for the route page of Google Maps, from {@link #split}'s mode; "" when none was said. */
    static String param(String mode) {
        switch (mode) {
            case "transit": return "&travelmode=transit";
            case "w": return "&travelmode=walking";
            case "b": return "&travelmode=bicycling";
            case "l": return "&travelmode=two-wheeler";
            case "d": return "&travelmode=driving";
            default: return "";
        }
    }

    /** "office avoiding tolls", "home without highways": what the route should keep away from. */
    // Longest first, so "toll roads" goes whole (not "toll", leaving "roads" in the place).
    private static final String KEEP_OFF = "(?:toll roads?|toll plazas?|tolls?|highways?|ferries|ferry)";
    private static final Pattern AVOID = Pattern.compile("\\s+(?:avoiding|avoid|without|no)\\s+(?:the\\s+|any\\s+)?(" + KEEP_OFF
            + "(?:\\s*(?:,|and|&|or)\\s*(?:the\\s+)?" + KEEP_OFF + ")*)\\b");

    /** {place without the avoid words, "t" (tolls), "h" (highways), "f" (ferries), any of them together ("th"), or ""}. */
    static String[] avoid(String place) {
        Matcher m = AVOID.matcher(place == null ? "" : place.trim().toLowerCase(java.util.Locale.ROOT));
        if (!m.find()) return new String[]{place == null ? "" : place.trim(), ""};
        String rest = (m.replaceFirst("")).replaceAll("\\s+", " ").trim();
        String said = m.group(1);
        return new String[]{rest, (said.contains("toll") ? "t" : "") + (said.contains("highway") ? "h" : "") + (said.contains("ferr") ? "f" : "")};
    }

    /** The address to open for the route. */
    static String uri(String place) {
        String[] a = avoid(place);
        String[] p = split(a[0]);
        String q;
        try { q = java.net.URLEncoder.encode(p[0], "UTF-8").replace("+", "%20"); } catch (java.io.UnsupportedEncodingException e) { q = p[0]; } // plain Java: same in tests and on the phone
        if ("transit".equals(p[1])) return "https://www.google.com/maps/dir/?api=1&travelmode=transit&destination=" + q;
        return "google.navigation:q=" + q + (p[1].isEmpty() ? "" : "&mode=" + p[1]) + (a[1].isEmpty() ? "" : "&avoid=" + a[1]);
    }
}
