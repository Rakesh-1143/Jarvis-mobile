package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.List;

/**
 * The health check at the top of the setup screen: the Readiness items grouped into the few things
 * a person thinks about (AI key, permissions, battery, accessibility, listening), numbered steps for
 * what is still missing, and in plain words what to tap on each Android page.
 * Plain Java (unit-tested); Readiness reads the phone.
 */
final class SetupHealth {
    private SetupHealth() { }

    static final String AI = "AI key", PERMISSIONS = "Permissions", BATTERY = "Battery", ACCESSIBILITY = "Accessibility", LISTENING = "Listening";
    /** Groups in the order they are shown. */
    static final String[] GROUPS = {AI, PERMISSIONS, BATTERY, ACCESSIBILITY, LISTENING};

    /** Which group a Readiness key belongs to. Unknown keys count as permissions, so nothing is hidden. */
    static String group(String key) {
        switch (key == null ? "" : key) {
            case "gemini": return AI;
            case "battery": case "saver": case "unused": case "data": return BATTERY;
            case "control": return ACCESSIBILITY;
            case "wake": case "assistant": return LISTENING;
            default: return PERMISSIONS;
        }
    }

    static final class Group {
        final String name;
        final List<Readiness.Item> items = new ArrayList<>();
        final List<Readiness.Item> missing = new ArrayList<>();
        Group(String name) { this.name = name; }
        boolean ready() { return missing.isEmpty(); }

        /** "Ready", "Missing: Contacts" or "2 of 7 missing: Contacts, Phone calls". */
        String line() {
            if (missing.isEmpty()) return items.size() == 1 ? "Ready" : "Ready · all " + items.size() + " allowed";
            StringBuilder b = new StringBuilder(items.size() == 1 ? "Missing: " : missing.size() + " of " + items.size() + " missing: ");
            for (int i = 0; i < missing.size(); i++) b.append(i == 0 ? "" : ", ").append(missing.get(i).label);
            return b.toString();
        }
    }

    /** The groups that have at least one item, in GROUPS order. */
    static List<Group> groups(List<Readiness.Item> items) {
        List<Group> out = new ArrayList<>();
        for (String name : GROUPS) {
            Group g = new Group(name);
            for (Readiness.Item i : items) {
                if (!group(i.key).equals(name)) continue;
                g.items.add(i);
                if (!i.ok) g.missing.add(i);
            }
            if (!g.items.isEmpty()) out.add(g);
        }
        return out;
    }

    /** Missing items in the order to fix them (the Readiness order: most important first). */
    static List<Readiness.Item> steps(List<Readiness.Item> items) {
        List<Readiness.Item> out = new ArrayList<>();
        for (Readiness.Item i : items) if (!i.ok) out.add(i);
        return out;
    }

    /** "All set", or "3 steps left" / "1 step left". */
    static String headline(List<Readiness.Item> items) {
        int left = steps(items).size();
        if (left == 0) return "All set · Jarvis can do everything by itself";
        return (left == 1 ? "1 step left" : left + " steps left") + " · " + (items.size() - left) + " of " + items.size() + " ready";
    }

    /** "Step 2 of 5: Contacts". */
    static String stepTitle(int index, int total, Readiness.Item item) {
        return "Step " + (index + 1) + " of " + total + ": " + item.label;
    }

    /** The words on the button that fixes one item. */
    static String buttonLabel(String key) {
        switch (key == null ? "" : key) {
            case "mic": return "Allow microphone";
            case "wake": return "Turn on Hey Jarvis";
            case "assistant": return "Choose KALKI as assistant";
            case "battery": return "Let KALKI run in the background";
            case "saver": return "Open Battery Saver";
            case "unused": return "Keep KALKI's permissions";
            case "data": return "Allow background data";
            case "alarms": return "Allow alarms and reminders";
            case "notifications": return "Allow notification access";
            case "control": return "Turn on Jarvis control";
            case "write": return "Allow system settings";
            case "contacts": return "Allow contacts";
            case "phone": return "Allow phone calls";
            case "post": return "Allow notifications";
            case "gemini": return "Paste AI key";
            default: return "Fix it";
        }
    }

    /** What to tap on the page Android opens, in plain words. Shown under the step and as a reminder when the page opens. */
    static String howTo(String key) {
        switch (key == null ? "" : key) {
            case "mic": return "Android asks to let KALKI record audio. Tap \"While using the app\" or \"Allow\".";
            case "wake": return "This turns on Hey Jarvis. Nothing else to tap.";
            case "assistant": return "Tap \"Digital assistant app\" (or \"Default digital assistant app\"), then pick KALKI.";
            case "battery": return "Android asks to let KALKI run in the background. Tap \"Allow\".";
            case "saver": return "Turn off \"Use Battery Saver\", then come back.";
            case "unused": return "Turn off \"Pause app activity if unused\" (some phones say \"Remove permissions if app isn't used\").";
            case "data": return "Turn on \"Unrestricted data\" (or \"Background data\") for KALKI.";
            case "alarms": return "Turn on \"Allow setting alarms and reminders\".";
            case "notifications": return "Tap KALKI, then turn on notification access and tap \"Allow\".";
            case "control": return "Tap \"Jarvis control\" (it may be under \"Installed apps\" or \"Downloaded apps\"), turn it on, then tap \"Allow\". "
                    + "If Android says \"Restricted setting\", open KALKI's App info, tap the ⋮ menu, choose \"Allow restricted settings\" and try again.";
            case "write": return "Turn on \"Allow modifying system settings\".";
            case "contacts": return "Android asks to let KALKI see your contacts. Tap \"Allow\".";
            case "phone": return "Android asks about calls, maybe twice. Tap \"Allow\" each time.";
            case "post": return "Android asks to let KALKI show notifications. Tap \"Allow\".";
            case "gemini": return "Pick your AI (Gemini is free at aistudio.google.com; ChatGPT, Claude, Grok, Groq, DeepSeek, Mistral and OpenRouter work too) and paste its key. It stays on this phone.";
            default: return "Allow it on the page that opens, then come back.";
        }
    }

    /** True for items that are an Android "Allow?" dialog (a runtime permission). */
    static boolean isDialogPermission(String key) {
        switch (key == null ? "" : key) {
            case "mic": case "contacts": case "phone": case "post": return true;
            default: return false;
        }
    }

    /**
     * After someone taps "Don't allow" twice, Android stops showing the dialog and requestPermissions does nothing.
     * Then the only way is the app's own settings page. askedBefore: KALKI showed the dialog for this item before;
     * explainFirst: Android's shouldShowRequestPermissionRationale (true after one "Don't allow").
     */
    static boolean needsAppSettings(boolean granted, boolean askedBefore, boolean explainFirst) {
        return !granted && askedBefore && !explainFirst;
    }

    /** What to do on the app settings page when the dialog no longer shows. */
    static String blockedHowTo(String key) {
        String name;
        switch (key == null ? "" : key) {
            case "mic": name = "Microphone"; break;
            case "contacts": name = "Contacts"; break;
            case "phone": name = "Phone"; break;
            case "post": name = "Notifications"; break;
            default: name = "the permission";
        }
        return "Android won't ask again. On the page that opens, tap Permissions, then " + name + ", then Allow.";
    }
}
