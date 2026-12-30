package com.growthos.jarvis;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Reads phone contacts (name + number) on the phone only, and builds WhatsApp chat links. */
final class Contacts {
    static final String[] WHATSAPP = {"com.whatsapp", "com.whatsapp.w4b"};
    static boolean whatsapp(String pkg) { return WHATSAPP[0].equals(pkg) || WHATSAPP[1].equals(pkg); }

    static boolean allowed(Context c) {
        return c.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED;
    }

    /** Read once and kept: one command can look up contacts several times, and reading thousands of contacts
     *  from Android each time made calls and messages slower to start. While Android tells us about contact
     *  changes the list is kept 10 minutes (a new contact clears it at once); without that, 2 minutes. */
    static final long CACHE_MS = 2 * 60 * 1000L, WATCHED_CACHE_MS = 10 * 60 * 1000L;
    private static final QuickContactsCache<AppMatcher.App> CACHE = new QuickContactsCache<>(android.os.SystemClock::elapsedRealtime);
    private static volatile boolean watching;

    /** Contacts with a phone number. The App "packageName" field holds the number (digits with country code). */
    static List<AppMatcher.App> withNumbers(Context c) {
        if (!allowed(c)) { CACHE.clear(); return new ArrayList<>(); }
        watch(c);
        AppMatcher.remembered = Memory.all(c);
        return CACHE.get(watching ? WATCHED_CACHE_MS : CACHE_MS, () -> read(c));
    }

    /** Asks Android to tell us when any contact is added, edited or removed, so the cached list is read again. */
    private static synchronized void watch(Context c) {
        if (watching) return;
        try {
            Context app = c.getApplicationContext() != null ? c.getApplicationContext() : c;
            app.getContentResolver().registerContentObserver(ContactsContract.AUTHORITY_URI, true, new android.database.ContentObserver(null) {
                @Override public void onChange(boolean selfChange) { CACHE.invalidate(); }
            });
            watching = true;
        } catch (RuntimeException ex) { ErrorLog.ignored("Contacts.watch", ex); }
    }

    private static List<AppMatcher.App> read(Context c) {
        List<AppMatcher.App> out = new ArrayList<>();
        Map<String, Integer> seen = new HashMap<>();
        String[] cols = {ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.TYPE, ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY,
                ContactsContract.CommonDataKinds.Phone.IS_PRIMARY};
        Map<String, String> latin = new HashMap<>();
        try (Cursor cur = c.getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, cols, null, null, null)) {
            while (cur != null && cur.moveToNext()) {
                String name = cur.getString(0), num = normalizePhone(cur.getString(1));
                if (name == null || num == null || name.trim().isEmpty()) continue;
                String label = name.trim();
                boolean primary = cur.getInt(3) != 0 || cur.getInt(4) != 0;
                if (!latin.containsKey(label)) latin.put(label, latinKey(label));
                AppMatcher.App a = new AppMatcher.App(label, num, kind(cur.isNull(2) ? -1 : cur.getInt(2)), primary, latin.get(label));
                String key = label.toLowerCase(Locale.ROOT) + "|" + num;
                Integer at = seen.get(key);
                // The same number saved twice: keep one, the default one if either is.
                if (at == null) { seen.put(key, out.size()); out.add(a); } else if (primary && !out.get(at).primary) out.set(at, a);
            }
        } catch (Exception ex) { ErrorLog.ignored("Contacts.read", ex); }
        // Each person's default number first, then mobile numbers, so a plain "call amma" rings the right one.
        out.sort((x, y) -> Integer.compare(order(x), order(y)));
        return out;
    }

    private static int order(AppMatcher.App a) { return a.primary ? 0 : "mobile".equals(a.kind) ? 1 : a.kind.contains("mobile") ? 2 : 3; }

    /** Android's phone-number type as a word Jarvis matches ("call amma mobile", "ravi office number"). */
    static String kind(int type) {
        switch (type) {
            case ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE: return "mobile";
            case ContactsContract.CommonDataKinds.Phone.TYPE_WORK_MOBILE: return "work mobile";
            case ContactsContract.CommonDataKinds.Phone.TYPE_WORK: case ContactsContract.CommonDataKinds.Phone.TYPE_COMPANY_MAIN:
            case ContactsContract.CommonDataKinds.Phone.TYPE_FAX_WORK: case ContactsContract.CommonDataKinds.Phone.TYPE_WORK_PAGER: return "work";
            case ContactsContract.CommonDataKinds.Phone.TYPE_HOME: case ContactsContract.CommonDataKinds.Phone.TYPE_FAX_HOME: return "home";
            case ContactsContract.CommonDataKinds.Phone.TYPE_MAIN: return "main";
            case -1: return "";
            default: return "other";
        }
    }

    private static Object latinizer;
    private static boolean latinizerFailed;

    /**
     * The name in plain Latin letters when it is saved in another script, so the English speech recognizer can reach it:
     * "अम्मा" → "amma", "నాన్న" → "nanna". Null for a name already in Latin letters, or when the phone can't transliterate.
     */
    static synchronized String latinKey(String name) {
        if (name == null || !hasOtherScript(name) || latinizerFailed) return null;
        try {
            if (latinizer == null) latinizer = android.icu.text.Transliterator.getInstance("Any-Latin; Latin-ASCII");
            String key = AppMatcher.norm(((android.icu.text.Transliterator) latinizer).transliterate(name));
            return key.isEmpty() ? null : key;
        } catch (RuntimeException | LinkageError ex) {
            // No ICU here (an old test runtime): names in other scripts simply match by their own letters.
            latinizerFailed = true;
            ErrorLog.ignored("Contacts.latinKey", ex);
            return null;
        }
    }

    /** True when the name has letters outside Latin (Devanagari, Telugu, ...); emoji and digits don't count. */
    static boolean hasOtherScript(String name) {
        for (int i = 0; i < name.length(); ) {
            int cp = name.codePointAt(i);
            if (Character.isLetter(cp) && Character.UnicodeScript.of(cp) != Character.UnicodeScript.LATIN) return true;
            i += Character.charCount(cp);
        }
        return false;
    }

    /** Contacts with an e-mail address. The App "packageName" field holds the address. Read on demand (rarely used). */
    static List<AppMatcher.App> withEmails(Context c) {
        List<AppMatcher.App> out = new ArrayList<>();
        if (!allowed(c)) return out;
        Set<String> seen = new HashSet<>();
        String[] cols = {ContactsContract.CommonDataKinds.Email.DISPLAY_NAME, ContactsContract.CommonDataKinds.Email.ADDRESS};
        try (Cursor cur = c.getContentResolver().query(ContactsContract.CommonDataKinds.Email.CONTENT_URI, cols, null, null, null)) {
            while (cur != null && cur.moveToNext()) {
                String name = cur.getString(0), mail = cur.getString(1);
                if (name == null || mail == null || !mail.contains("@") || !seen.add(name.trim().toLowerCase() + "|" + mail)) continue;
                out.add(new AppMatcher.App(name.trim(), mail.trim()));
            }
        } catch (Exception ex) { ErrorLog.ignored("Contacts.withEmails", ex); }
        return out;
    }

    /** Digits with country code; 10-digit numbers are treated as Indian (+91). */
    static String normalizePhone(String raw) {
        if (raw == null) return null;
        String d = raw.replaceAll("[^0-9]", "");
        if (raw.trim().startsWith("+")) return d.length() >= 8 ? d : null;
        if (d.startsWith("00")) d = d.substring(2);
        else if (d.length() == 11 && d.startsWith("0")) d = "91" + d.substring(1);
        else if (d.length() == 10) d = "91" + d;
        return d.length() >= 8 ? d : null;
    }

    /** Installed WhatsApp package, or null. */
    static String whatsappPackage(Context c) {
        for (String p : WHATSAPP) {
            try { c.getPackageManager().getPackageInfo(p, 0); return p; } catch (Exception ex) { ErrorLog.ignored("Contacts.whatsappPackage", ex); }
        }
        return null;
    }

    /** Opens the chat with the text typed in. The user still taps Send. */
    static Intent whatsappChat(String pkg, String number, String text) {
        Uri uri = Uri.parse("https://wa.me/" + number + (text == null || text.isEmpty() ? "" : "?text=" + Uri.encode(text)));
        return new Intent(Intent.ACTION_VIEW, uri).setPackage(pkg);
    }
}
