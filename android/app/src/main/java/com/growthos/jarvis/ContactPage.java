package com.growthos.jarvis;

import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** "Open ravi's contact", "edit ravi's contact", "delete the contact ravi", "ravi contact chupinchu": opens that person's own page. Changing or deleting it is the owner's tap. */
final class ContactPage {
    private ContactPage() { }

    static final String JOB = "moto14:card";
    private static final String CARD = "contact(?:\\s+(?:card|page|details|info))?", WHO = "((?!(?:my|the|a|an|all|new|any|emergency|sim|phone|this|that|his|her|their|your|naa?|mera|mere|unknown|duplicate|email|instagram|whatsapp|telegram)\\b)[a-z][a-z.' ]{1,40}?)", DO = "(?:karo|kar do|kardo|kar dena|chey|cheyi|cheyyi|cheyandi)";
    private static final Pattern ASK = Pattern.compile("^(open|show|see|view|edit|change|update|delete|remove)\\s+(?:me\\s+)?(?:(?:the\\s+)?contact\\s+(?:(?:card|page|details|info)\\s+(?=of\\s|for\\s))?(?:of\\s+|for\\s+|named\\s+|called\\s+)?" + WHO + "|" + WHO + "(?:'s|s)?\\s+" + CARD + ")$"
            + "|^" + WHO + "\\s+(?:ka\\s+|ki\\s+|di\\s+)?" + CARD + "\\s+(?:ni\\s+|ko\\s+)?(open|show|chupinchu|choopinchu|dikhao|dikha do|kholo|teruvu|edit|marchu|delete|remove|teesey|teeseyi|hatao|hata do)(?:\\s+" + DO + ")?$");

    /** {@link #JOB} with "open|ravi", "edit|ravi" or "delete|ravi", or null. */
    static VoiceCommand parse(String t) {
        if (t.length() > 80 || !t.contains("contact")) return null;
        Matcher m = ASK.matcher(t);
        if (!m.matches()) return null;
        String verb = m.group(1) != null ? m.group(1) : m.group(5), who = m.group(2) != null ? m.group(2) : m.group(3) != null ? m.group(3) : m.group(4);
        if (who.matches("(?:list|s|book|numbers?|app|us|details|groups?)\\b.*|.*\\b(?:from|to|and|number)\\b.*")) return null;
        String what = verb.matches("edit|change|update|marchu") ? "edit" : verb.matches("delete|remove|tee.*|hata.*") ? "delete" : "open";
        return new VoiceCommand(VoiceCommand.Type.INFO, JOB, what + "|" + who.replaceFirst("'s?$", "").trim());
    }

    static void run(WakeWordService s, String heard, String payload, Runnable done) {
        String what = payload.substring(0, payload.indexOf('|')), name = payload.substring(payload.indexOf('|') + 1);
        s.remember(heard, "contact page " + payload);
        if (!Contacts.allowed(s)) { s.say("Boss, please allow contacts under Basics to get started in Jarvis setup first.", done); return; }
        AppMatcher.App p = AppMatcher.matchName(name, Contacts.withNumbers(s));
        Uri card = p == null ? null : card(s, p.packageName);
        if (card == null) { s.say("Boss, I couldn't find " + name + " in your contacts.", done); return; }
        String who = p.label == null || p.label.trim().isEmpty() ? name : p.label.trim();
        s.notePerson(who);
        Intent page = what.equals("edit") ? new Intent(Intent.ACTION_EDIT).setDataAndType(card, ContactsContract.Contacts.CONTENT_ITEM_TYPE).putExtra("finishActivityOnSaveCompleted", true) : new Intent(Intent.ACTION_VIEW, card);
        String words = what.equals("edit") ? "Here's " + who + "'s contact to change, Boss. Tap save when it's right." : what.equals("delete") ? "Here's " + who + "'s contact, Boss. Tap the three dots, then delete. That last tap stays yours." : "Here's " + who + ", Boss.";
        s.say(words, () -> { AppOpener.open(s, page.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); done.run(); });
    }

    /** The page of whoever has this number. */
    private static Uri card(Context c, String number) {
        try (Cursor q = c.getContentResolver().query(Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)), new String[]{ContactsContract.PhoneLookup._ID, ContactsContract.PhoneLookup.LOOKUP_KEY}, null, null, null)) {
            return q == null || !q.moveToFirst() ? null : ContactsContract.Contacts.getLookupUri(q.getLong(0), q.getString(1));
        } catch (RuntimeException e) { ErrorLog.ignored("ContactPage.card", e); return null; }
    }
}
