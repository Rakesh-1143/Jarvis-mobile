package com.growthos.jarvis;

import java.util.regex.Pattern;

/**
 * A Save button the owner didn't ask for. "Start adding a contact named Test Person" means fill it in, not keep it:
 * a careless AI that tapped Save (and called it not sensitive) stored a new contact, entry or setting without a word.
 * Save isn't in AgentRules' list (Settings and editors have Save buttons the owner often does want), so it asks only
 * when the job's own words never said save. It only ever adds a "Shall I?"; nothing that asked before stops asking.
 */
final class SaveGuard {
    private SaveGuard() { }

    /** A short button label that saves ("Save", "SAVE", "Save contact", "Save changes", "सेव करें", "సేవ్ చేయి"). */
    private static final Pattern SAVE = Pattern.compile("(?i)^\\s*save(?:\\s+\\w+){0,2}\\s*$|^(?:\\S+ ){0,2}(?:सेव(?: करें| करो)?|सहेजें|सहेजो|సేవ్(?: చేయి| చేయండి| చెయ్యి| చెయ్యండి)?|భద్రపర(?:చు|చండి))$");
    /** The owner's job asks to keep it: save, store, keep, "save karo", "sev", "सेव करो". */
    private static final Pattern ASKED = Pattern.compile("(?i)\\b(?:save|saving|saved|store|keep|sev)\\b|सेव(?![\\p{L}\\p{M}])|सहेज|సేవ్|భద్రపర");

    /** True when tapping this label would save something the owner's job didn't ask to save. */
    static boolean asks(String goal, String label) {
        if (label == null || !SAVE.matcher(RiskWords.plain(label)).matches()) return false;
        return goal == null || !ASKED.matcher(RiskWords.plain(goal)).find();
    }
}
