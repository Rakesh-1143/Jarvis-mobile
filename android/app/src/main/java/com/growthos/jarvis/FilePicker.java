package com.growthos.jarvis;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.webkit.MimeTypeMap;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;

/**
 * The page's file inputs ({@code <input type=file accept=".pdf,.txt,image/*" multiple capture>}). The WebView's own
 * {@code createIntent()} honours only the first accept type, so a PDF or a text file could not be picked; this builds the
 * picker with every type, allows several files when the input does, and opens the camera when the input asks for a photo.
 * The photo goes to a new Pictures entry made by the app (no permission needed on Android 10+); it is removed again if the
 * photo is cancelled. No camera app, or Android 9 and older: the picker instead. Jarvis's eyes ({@link EyesActivity}) use the
 * camera themselves, and Android opens the camera app for such an app only once the owner has allowed it the camera: so
 * that is asked here too, and the picker comes after a no.
 */
final class FilePicker {
    private final Activity activity;
    private final int requestCode;
    private ValueCallback<Uri[]> callback;
    /** The Pictures entry the camera writes to, while a photo is being taken. */
    private Uri photo;
    /** What to pick once the owner has answered whether KALKI may use the camera. */
    private Runnable afterAsking;

    FilePicker(Activity activity, int requestCode) { this.activity = activity; this.requestCode = requestCode; }

    /** Opens the camera or the picker for a file input; false when nothing could be opened (the page is told no file). */
    boolean show(ValueCallback<Uri[]> cb, WebChromeClient.FileChooserParams p) {
        cancel();
        callback = cb;
        String[] types = mimeTypes(p.getAcceptTypes(), FilePicker::byExtension);
        boolean several = p.getMode() == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE;
        if (p.isCaptureEnabled() && wantsImage(types) && Build.VERSION.SDK_INT >= 29) {
            if (activity.checkSelfPermission(Eyes.PERMISSION) != PackageManager.PERMISSION_GRANTED) {
                afterAsking = () -> { if ((activity.checkSelfPermission(Eyes.PERMISSION) != PackageManager.PERMISSION_GRANTED || !startCamera()) && !pick(types, several)) cancel(); };
                activity.requestPermissions(new String[]{Eyes.PERMISSION}, requestCode);
                return true;
            }
            if (startCamera()) return true;
        }
        if (pick(types, several)) return true;
        callback = null;
        return false;
    }

    /** The owner answered whether KALKI may use the camera. */
    void onAnswer(int code) {
        Runnable go = afterAsking;
        if (code != requestCode || go == null) return;
        afterAsking = null;
        if (callback != null) go.run();
    }

    private boolean pick(String[] types, boolean several) {
        try {
            activity.startActivityForResult(picker(types, several), requestCode);
            return true;
        } catch (RuntimeException e) {
            ErrorLog.ignored("FilePicker.show", e);
            return false;
        }
    }

    /** The result of the camera or the picker: the files to hand to the page (none on cancel). */
    void onResult(int result, Intent data) {
        ValueCallback<Uri[]> cb = callback;
        Uri shot = photo;
        callback = null;
        photo = null;
        Uri[] files = null;
        if (shot != null) {
            if (result == Activity.RESULT_OK) files = new Uri[]{shot};
            else deletePhoto(shot);
        } else if (result == Activity.RESULT_OK && data != null) {
            files = picked(data);
        }
        if (cb != null) cb.onReceiveValue(files);
    }

    /** Ends a pending pick (a new one replaced it, or the screen is closing): the page gets no file. */
    void cancel() {
        ValueCallback<Uri[]> cb = callback;
        Uri shot = photo;
        callback = null;
        photo = null;
        if (shot != null) deletePhoto(shot);
        if (cb != null) cb.onReceiveValue(null);
    }

    /** ACTION_GET_CONTENT for openable files of these types ("*\/*" with the list, so every type shows). */
    static Intent picker(String[] types, boolean multiple) {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        if (types.length > 0) i.putExtra(Intent.EXTRA_MIME_TYPES, types);
        if (multiple) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        return i;
    }

    /** True when the input takes photos: an image type, or any type at all. */
    static boolean wantsImage(String[] types) {
        if (types.length == 0) return true;
        for (String t : types) if (t.startsWith("image/")) return true;
        return false;
    }

    /** A new Pictures entry, then the camera app to fill it; false (and no entry left) when there is no camera app. */
    @android.annotation.TargetApi(29)
    private boolean startCamera() {
        Uri out;
        try {
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, "KALKI_" + System.currentTimeMillis() + ".jpg");
            v.put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg");
            v.put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/KALKI");
            out = activity.getContentResolver().insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), v);
        } catch (RuntimeException e) {
            ErrorLog.ignored("FilePicker.startCamera", e);
            return false;
        }
        if (out == null) return false;
        Intent cam = new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, out)
                .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        cam.setClipData(ClipData.newRawUri("", out));
        try {
            // Tried rather than looked up first: without a <queries> entry Android 11+ hides camera apps from the lookup.
            activity.startActivityForResult(cam, requestCode);
            photo = out;
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            ErrorLog.ignored("FilePicker.startCamera", e);
            deletePhoto(out);
            return false;
        }
    }

    private void deletePhoto(Uri u) {
        try { activity.getContentResolver().delete(u, null, null); }
        catch (RuntimeException e) { ErrorLog.ignored("FilePicker.deletePhoto", e); }
    }

    /** Every file picked: several (clip data) or one (data). */
    private static Uri[] picked(Intent data) {
        List<Uri> out = new ArrayList<>();
        ClipData clip = data.getClipData();
        if (clip != null) for (int n = 0; n < clip.getItemCount(); n++) if (clip.getItemAt(n).getUri() != null) out.add(clip.getItemAt(n).getUri());
        if (out.isEmpty() && data.getData() != null) out.add(data.getData());
        return out.isEmpty() ? null : out.toArray(new Uri[0]);
    }

    private static String byExtension(String ext) {
        try { return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext); }
        catch (RuntimeException e) { ErrorLog.ignored("FilePicker.byExtension", e); return null; }
    }

    /**
     * The input's accept list as MIME types: ".pdf" → application/pdf, ".txt" → text/plain, "image/*" kept, other
     * extensions through {@code lookup} (Android's MimeTypeMap) or left out when unknown. Empty means any file ("*\/*",
     * or nothing usable given). Plain Java (unit-tested).
     */
    static String[] mimeTypes(String[] accept, Function<String, String> lookup) {
        Set<String> out = new LinkedHashSet<>();
        if (accept == null) return new String[0];
        for (String entry : accept) {
            if (entry == null) continue;
            for (String raw : entry.split(",")) {
                String a = raw.trim().toLowerCase(Locale.ROOT);
                if (a.isEmpty()) continue;
                if (a.equals("*/*") || a.equals("*")) return new String[0];
                String type = a.startsWith(".") ? known(a.substring(1), lookup) : a;
                if (type != null && type.matches("[a-z0-9][a-z0-9.+-]*/(?:\\*|[a-z0-9][a-z0-9.+-]*)")) out.add(type);
            }
        }
        return out.toArray(new String[0]);
    }

    private static String known(String ext, Function<String, String> lookup) {
        switch (ext) {
            case "pdf": return "application/pdf";
            case "txt": case "text": return "text/plain";
            case "csv": return "text/csv";
            case "md": case "markdown": return "text/markdown";
            case "json": return "application/json";
            case "jpg": case "jpeg": return "image/jpeg";
            case "png": return "image/png";
            case "webp": return "image/webp";
            case "gif": return "image/gif";
            case "doc": return "application/msword";
            case "docx": return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
            default:
                if (lookup == null || !ext.matches("[a-z0-9]+")) return null;
                String t = lookup.apply(ext);
                return t == null ? null : t.toLowerCase(Locale.ROOT);
        }
    }
}
