package com.growthos.jarvis;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.json.JSONObject;

/**
 * Reads the first file shared to KALKI (an image, a PDF or a text file) so the chat page can send it to the AI.
 * Only content:// streams that came with the share intent are read (never file:// paths, never KALKI's own files),
 * with a size cap. The page still shows a preview and the user still presses Send.
 */
final class ShareContent {
    static final int MAX_BINARY_BYTES = 4 * 1024 * 1024;
    static final int MAX_TEXT_BYTES = 200 * 1024;
    static final String IMAGE = "image", PDF = "pdf", TEXT = "text";

    private ShareContent() { }

    /** "image", "pdf", "text", or null when the AI can't take this type. mime must already be lower case, no parameters. */
    static String kindOf(String mime) {
        if (mime == null) return null;
        switch (mime) {
            case "image/jpeg": case "image/png": case "image/webp": case "image/gif": case "image/heic": case "image/heif": return IMAGE;
            case "application/pdf": return PDF;
            default: return mime.startsWith("text/") ? TEXT : null;
        }
    }

    /** Most bytes read for this kind. Text over the cap is cut; an image or PDF over the cap is skipped. */
    static int limitFor(String kind) { return TEXT.equals(kind) ? MAX_TEXT_BYTES : MAX_BINARY_BYTES; }

    /** True when a file of this kind and size (-1 = unknown) is skipped as too big before reading. */
    static boolean tooBig(String kind, long size) { return !TEXT.equals(kind) && size > limitFor(kind); }

    /**
     * The file's real type: the content provider's answer first (the share's own type may be a wildcard such as "image/ any"),
     * then the share's type, then the file name's extension. Lower case, without parameters such as "; charset=".
     */
    static String resolveMime(String providerType, String shareType, String name) {
        for (String t : new String[]{providerType, shareType}) {
            String m = clean(t);
            if (m != null && !m.contains("*") && !"application/octet-stream".equals(m)) return m;
        }
        String n = name == null ? "" : name.toLowerCase(Locale.ROOT);
        if (n.endsWith(".pdf")) return "application/pdf";
        if (n.endsWith(".txt") || n.endsWith(".md") || n.endsWith(".csv") || n.endsWith(".log")) return "text/plain";
        if (n.endsWith(".jpg") || n.endsWith(".jpeg")) return "image/jpeg";
        if (n.endsWith(".png")) return "image/png";
        if (n.endsWith(".webp")) return "image/webp";
        if (n.endsWith(".heic")) return "image/heic";
        return null;
    }

    private static String clean(String type) {
        if (type == null) return null;
        int semi = type.indexOf(';');
        String m = (semi >= 0 ? type.substring(0, semi) : type).trim().toLowerCase(Locale.ROOT);
        return m.isEmpty() ? null : m;
    }

    /**
     * Providers KALKI could read with its own permissions (contacts, call log, calendar, SMS): another app sharing one of
     * these uris must not get KALKI to read data that app can't read itself.
     */
    private static final java.util.Set<String> PRIVATE_AUTHORITIES = new java.util.HashSet<>(java.util.Arrays.asList(
            "com.android.contacts", "contacts", "icc", "call_log", "call_log_shadow", "com.android.calendar", "calendar",
            "sms", "mms", "mms-sms", "telephony", "com.android.voicemail", "com.android.blockednumber", "user_dictionary"));

    /** Only streams handed over by another app: content://, not a provider of KALKI itself, not contacts/calendar/SMS. */
    static boolean readable(String scheme, String authority, String ownPackage) {
        if (!"content".equalsIgnoreCase(scheme) || authority == null || authority.isEmpty()) return false;
        // "10@com.android.contacts" is the same provider for another user or the work profile.
        String a = authority.substring(authority.indexOf('@') + 1).toLowerCase(Locale.ROOT);
        if (a.isEmpty() || PRIVATE_AUTHORITIES.contains(a)) return false;
        String own = ownPackage == null ? null : ownPackage.toLowerCase(Locale.ROOT);
        return own == null || !(a.equals(own) || a.startsWith(own + "."));
    }

    /**
     * The share without its file content, as if the file had been over the cap: sent instead when the share with the
     * content is too big for memory (a copy that shares p's values; p is not changed).
     */
    static JSONObject withoutContent(JSONObject p, String name, String mimeType) {
        JSONObject out = new JSONObject();
        try {
            for (java.util.Iterator<String> k = p.keys(); k.hasNext(); ) {
                String key = k.next();
                if (!key.equals("content") && !key.equals("contentSkipped")) out.put(key, p.get(key));
            }
            out.put("contentSkipped", new JSONObject().put("name", name == null ? "Shared file" : name).put("mimeType", mimeType == null ? "" : mimeType)
                    .put("skipped", "too_big").put("limitBytes", MAX_BINARY_BYTES));
        } catch (org.json.JSONException ex) { ErrorLog.ignored("ShareContent.withoutContent", ex); }
        return out;
    }

    /** UTF-8 text from the bytes read; a character cut in half at the cap is dropped. */
    static String decodeText(byte[] bytes, boolean cut) {
        CharsetDecoder d = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPLACE).onUnmappableCharacter(CodingErrorAction.REPLACE);
        String s;
        try { s = d.decode(ByteBuffer.wrap(bytes)).toString(); } catch (java.nio.charset.CharacterCodingException e) { s = new String(bytes, StandardCharsets.UTF_8); }
        if (cut) while (s.endsWith("�")) s = s.substring(0, s.length() - 1);
        return s;
    }

    /**
     * Reads one shared stream. Returns {uri, name, mimeType, kind, base64} for an image or PDF, {name, mimeType:"text/plain",
     * kind, text, truncated} for text, {name, mimeType, skipped:"too_big", limitBytes} when it's over the cap, or null when
     * the type isn't one the AI reads or the stream can't be read. Call it off the main thread.
     */
    static JSONObject read(ContentResolver resolver, Uri uri, String shareType, String ownPackage) {
        if (resolver == null || uri == null || !readable(uri.getScheme(), uri.getAuthority(), ownPackage)) return null;
        try {
            String name = null; long size = -1;
            try (Cursor c = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE}, null, null, null)) {
                if (c != null && c.moveToFirst()) {
                    int ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME), si = c.getColumnIndex(OpenableColumns.SIZE);
                    if (ni >= 0 && !c.isNull(ni)) name = c.getString(ni);
                    if (si >= 0 && !c.isNull(si)) size = c.getLong(si);
                }
            } catch (Exception ex) { ErrorLog.ignored("ShareContent.read", ex); }
            if (name == null || name.trim().isEmpty()) name = uri.getLastPathSegment() == null ? "Shared file" : uri.getLastPathSegment();
            name = name.trim();
            String mime = resolveMime(resolver.getType(uri), shareType, name), kind = kindOf(mime);
            if (kind == null) return null;
            JSONObject out = new JSONObject().put("uri", uri.toString()).put("name", name).put("mimeType", TEXT.equals(kind) ? "text/plain" : mime).put("kind", kind);
            int limit = limitFor(kind);
            if (tooBig(kind, size)) return out.put("skipped", "too_big").put("limitBytes", limit);
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            boolean over = false;
            try (InputStream in = resolver.openInputStream(uri)) {
                if (in == null) return null;
                byte[] chunk = new byte[16384];
                for (int n; (n = in.read(chunk)) > 0; ) {
                    int room = limit - buf.size();
                    if (n > room) { buf.write(chunk, 0, Math.max(room, 0)); over = true; break; }
                    buf.write(chunk, 0, n);
                }
            }
            if (over && !TEXT.equals(kind)) return out.put("skipped", "too_big").put("limitBytes", limit);
            byte[] bytes = buf.toByteArray();
            if (TEXT.equals(kind)) return out.put("text", decodeText(bytes, over)).put("truncated", over);
            return out.put("base64", android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP));
        } catch (Exception | OutOfMemoryError ex) {
            ErrorLog.ignored("ShareContent.read", ex);
            return null;
        }
    }
}
