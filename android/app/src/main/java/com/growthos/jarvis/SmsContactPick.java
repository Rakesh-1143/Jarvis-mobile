package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.List;

/**
 * Picks the contact for "text rajesh by SMS" when the name fits several contacts about equally (Rakesh and
 * Ramesh Babu, or Ravi Kumar and Ravi Teja), the same way calls and WhatsApp ask. Pure Java, no Android.
 */
final class SmsContactPick {
    private SmsContactPick() {}

    /** The contacts to ask about, or empty when the name is exact or one contact is clearly best (send straight on). */
    static List<AppMatcher.App> choices(String who, List<AppMatcher.App> people) {
        return AppMatcher.sameNameChoices(who, people);
    }

    /** The choice named in the top heard answer ("Ramesh Babu", "the first one"), or null when none fits. */
    static AppMatcher.App picked(List<String> heard, List<AppMatcher.App> choices) {
        if (heard == null || choices == null || choices.isEmpty()) return null;
        List<String> labels = new ArrayList<>();
        for (AppMatcher.App a : choices) labels.add(a.label);
        // Only the top hearing counts, so a "no" is never overruled by a lower guess that names someone.
        String g = null;
        for (String h : heard) if (h != null) { g = h; break; }
        if (g == null) return null;
        int i = NameSuggest.pick(g, labels);
        return i >= 0 && i < choices.size() ? choices.get(i) : null;
    }
}
