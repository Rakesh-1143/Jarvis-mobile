package com.growthos.jarvis;

import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import java.io.OutputStream;

/**
 * "Send this screen to Ravi": the screenshot is saved in Pictures/KALKI (Android 11+, no storage permission needed)
 * and shared straight into that person's WhatsApp chat, or to an app you pick.
 */
final class ScreenShare {
    private ScreenShare() { }

    /** When Jarvis last took a photo (time since the phone started), 0 for never. */
    static volatile long photoAt;
    private static final long JUST_NOW = 3 * 60_000L;

    /**
     * "Take a photo and send it to Ravi": the photo is meant, not a picture of the camera on the screen. Android gives
     * Jarvis no way to a photo another app took, so the chat is opened and the owner picks it.
     */
    static boolean photoMeant(String heard, long now) {
        return photoAt > 0 && now - photoAt < JUST_NOW && heard != null && !heard.toLowerCase(java.util.Locale.ROOT).matches(".*\\bscreen ?(?:shot)?\\b.*");
    }

    /** The photo was asked for in this very sentence ("take a selfie and send it to Priya"). */
    static boolean takenNow(String heard) { return heard.toLowerCase(java.util.Locale.ROOT).matches(".*\\b(?:photo|picture|pic|selfie|snap|snapshot)\\b.*"); }

    /** Saves the picture and returns its address, or null. */
    static Uri save(Context c, byte[] jpeg) {
        if (jpeg == null || Build.VERSION.SDK_INT < 29) return null;
        try {
            ContentValues v = new ContentValues();
            v.put(MediaStore.Images.Media.DISPLAY_NAME, "KALKI_screen_" + System.currentTimeMillis() + ".jpg");
            v.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
            v.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/KALKI");
            v.put(MediaStore.Images.Media.IS_PENDING, 1);
            Uri uri = c.getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
            if (uri == null) return null;
            try (OutputStream out = c.getContentResolver().openOutputStream(uri)) {
                if (out == null) return null;
                out.write(jpeg);
            }
            ContentValues done = new ContentValues();
            done.put(MediaStore.Images.Media.IS_PENDING, 0);
            c.getContentResolver().update(uri, done, null, null);
            return uri;
        } catch (Exception e) {
            return null;
        }
    }

    /** Opens that person's WhatsApp chat with the picture ready to send. */
    static Intent toWhatsApp(String pkg, String number, Uri image) {
        return new Intent(Intent.ACTION_SEND).setType("image/jpeg").setPackage(pkg)
                .putExtra(Intent.EXTRA_STREAM, image)
                .putExtra("jid", number + "@s.whatsapp.net")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    /** The share sheet, to pick any app or person. */
    static Intent chooser(Uri image) {
        Intent send = new Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, image).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        return Intent.createChooser(send, "Send this screen").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
    }
}
