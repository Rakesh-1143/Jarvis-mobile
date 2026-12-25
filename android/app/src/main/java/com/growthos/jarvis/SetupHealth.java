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
            case "gemini": return "Pick your AI (Gemini is free at aistudio.google.com, OpenRouter has free models at openrouter.ai; ChatGPT, Claude, Grok, Groq, DeepSeek and Mistral work too) and paste its key. It stays on this phone.";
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

    // ---------- Spoken: "is everything set up", and failures that name the fix ----------

    /** Section keys and headings of the setup screen (AssistantSetupActivity.group). */
    static final String SEC_AI = "ai", SEC_BASICS = "basics", SEC_VOICE = "voice", SEC_SCREEN = "screen", SEC_ALWAYS = "always", SEC_MEMORY = "memory", SEC_ADVANCED = "advanced";

    /** The heading a section key shows on the setup screen ("basics" -> "Basics to get started"); "" for an unknown key. */
    static String sectionName(String section) {
        switch (section == null ? "" : section) {
            case SEC_AI: return "AI service and key";
            case SEC_BASICS: return "Basics to get started";
            case SEC_VOICE: return "Hey Jarvis and your voice";
            case SEC_SCREEN: return "Screen jobs";
            case SEC_ALWAYS: return "Always on";
            case SEC_MEMORY: return "Memory and lessons";
            case SEC_ADVANCED: return "Advanced";
            default: return "";
        }
    }

    /** Which setup section fixes a Readiness item; "" when it is only in "What to do next" at the top. */
    static String section(String key) {
        switch (key == null ? "" : key) {
            case "gemini": return SEC_AI;
            case "mic": case "contacts": case "control": case "assistant": case "phone": case "notifications": case "write": return SEC_BASICS;
            case "wake": return SEC_VOICE;
            case "battery": case "saver": case "unused": case "data": case "alarms": return SEC_ALWAYS;
            default: return "";
        }
    }

    /** Spoken order: what stops the most things first (no microphone, no AI, no control), small things last. */
    private static final String[] SPOKEN_ORDER = {"mic", "gemini", "control", "wake", "contacts", "battery", "assistant", "saver", "data", "phone", "notifications", "unused", "alarms", "write", "post"};

    /** {what is wrong, what to do} for one item, short enough to say. */
    private static String[] problem(String key) {
        switch (key == null ? "" : key) {
            case "mic": return new String[]{"I don't have the microphone permission.", "allow it"};
            case "gemini": return new String[]{"There's no AI key yet, so I can't answer questions or do bigger jobs.", "paste one"};
            case "control": return new String[]{"Jarvis control is off, so I can't tap, type or scroll in apps.", "turn it on"};
            case "wake": return new String[]{"Hey Jarvis is off.", "turn it on"};
            case "contacts": return new String[]{"Contacts aren't allowed, so I can't find people by name.", "allow them"};
            case "battery": return new String[]{"Android is limiting my battery, so it can stop me in the background.", "set the battery to Unrestricted"};
            case "assistant": return new String[]{"KALKI isn't your default assistant, so I can't restart by myself.", "choose KALKI as assistant"};
            case "saver": return new String[]{"Battery Saver is on, so Hey Jarvis may stop.", "turn Battery Saver off"};
            case "data": return new String[]{"Data Saver blocks me in the background.", "allow background data"};
            case "phone": return new String[]{"Phone calls aren't allowed, so I can only open the dialer.", "allow phone calls"};
            case "notifications": return new String[]{"Notification reading is off, so I can't read messages or switch Do Not Disturb.", "turn it on"};
            case "unused": return new String[]{"Android may take my permissions away if I look unused.", "turn on Keep permissions"};
            case "alarms": return new String[]{"Alarms and reminders aren't allowed, so reminders may be late.", "allow them"};
            case "write": return new String[]{"I can't change brightness or rotation yet.", "allow system settings"};
            case "post": return new String[]{"I can't show notifications.", "allow them"};
            default: return new String[]{"Something in setup is missing.", "fix it"};
        }
    }

    /** "under Basics to get started", or "under What to do next" for an item with no section of its own. */
    private static String where(String key) {
        String name = sectionName(section(key));
        return "under " + (name.isEmpty() ? "What to do next" : name);
    }

    /** A failure caused by setup, with the fix and where it is: "Boss, Jarvis control is off, so … Say open Jarvis setup and turn it on under Basics to get started." */
    static String fixLine(String key) {
        String[] p = problem(key);
        String first = p[0].matches("(?:There's|Contacts|Phone|Notification|Alarms|Something)\\b.*") ? Character.toLowerCase(p[0].charAt(0)) + p[0].substring(1) : p[0];
        return "Boss, " + first + " Say open Jarvis setup and " + p[1] + " " + where(key) + ".";
    }

    /** "Jarvis control is off, so … Turn it on under Basics to get started." (said once the setup screen is named). */
    static String shortFix(String key) {
        String[] p = problem(key);
        return p[0] + " " + Character.toUpperCase(p[1].charAt(0)) + p[1].substring(1) + " " + where(key) + ".";
    }

    /** Missing items in the order to say them. */
    static List<Readiness.Item> spokenOrder(List<Readiness.Item> items) {
        List<Readiness.Item> out = new ArrayList<>();
        for (String k : SPOKEN_ORDER) for (Readiness.Item i : items) if (!i.ok && k.equals(i.key)) out.add(i);
        for (Readiness.Item i : items) if (!i.ok && !out.contains(i)) out.add(i);
        return out;
    }

    /**
     * The answer to "is everything set up": "Everything is set up, Boss.", or the top one or two problems with what to do
     * and where, and how many more are listed on the setup screen.
     */
    static String spokenCheck(List<Readiness.Item> items) {
        List<Readiness.Item> todo = spokenOrder(items);
        if (todo.isEmpty()) return "Everything is set up, Boss.";
        String k1 = todo.get(0).key;
        String[] p1 = problem(k1);
        if (todo.size() == 1) return "Boss, one thing needs you. " + p1[0] + " Say open Jarvis setup and " + p1[1] + " " + where(k1) + ".";
        String k2 = todo.get(1).key;
        int more = todo.size() - 2;
        return "Boss, " + todo.size() + " things need you. First: " + p1[0] + " Say open Jarvis setup and " + p1[1] + " " + where(k1) + ". "
                + "Next: " + shortFix(k2)
                + (more == 0 ? "" : more == 1 ? " One more is listed at the top of Jarvis setup." : " " + more + " more are listed at the top of Jarvis setup.");
    }

    /** Fix mode ("finish the setup"): the top problem, then the page opens. */
    static String spokenNext(List<Readiness.Item> items) {
        List<Readiness.Item> todo = spokenOrder(items);
        if (todo.isEmpty()) return "Everything is set up, Boss.";
        return "Boss, " + (todo.size() == 1 ? "one thing left. " : todo.size() + " things left. Next: ") + problem(todo.get(0).key)[0];
    }

    /** The section to open with "open Jarvis setup": where the top problem is fixed, or "" when all is set. */
    static String sectionToOpen(List<Readiness.Item> items) {
        List<Readiness.Item> todo = spokenOrder(items);
        return todo.isEmpty() ? "" : section(todo.get(0).key);
    }
}
