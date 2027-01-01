package com.growthos.jarvis;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Toast;

/**
 * Android's own questions for reminders at a place, one after the other: the exact location first, then "Allow all the time" (Android
 * 11 and newer show that one as a settings page). Nothing of its own on the screen; ends by itself.
 */
public final class PlaceAccessActivity extends Activity {
    private static final int EXACT = 1, ALWAYS = 2;
    private static final String ASKED = "asked_place";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (b == null) next(); // after a turn of the phone the question is still there
    }

    private void next() {
        if (!PlaceWatch.precise(this)) {
            boolean blocked = SetupHealth.needsAppSettings(false, WakeWordService.prefs(this).getBoolean(ASKED, false), shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION));
            if (blocked) { byHand(); return; }
            WakeWordService.prefs(this).edit().putBoolean(ASKED, true).apply();
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, EXACT);
        } else if (!PlaceWatch.allowed(this)) {
            Toast.makeText(this, "Choose \"Allow all the time\", so Jarvis can remind you with the screen off.", Toast.LENGTH_LONG).show();
            requestPermissions(new String[]{Manifest.permission.ACCESS_BACKGROUND_LOCATION}, ALWAYS);
        } else { PlaceWatch.start(getApplicationContext()); finish(); }
    }

    /** Android shows its question only twice; after that the app's own settings page is the way. */
    private void byHand() {
        Toast.makeText(this, "Tap Permissions, then Location, then \"Allow all the time\", and keep \"Use precise location\" on.", Toast.LENGTH_LONG).show();
        try { startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))); } catch (RuntimeException e) { ErrorLog.ignored("PlaceAccessActivity.byHand", e); }
        finish();
    }

    @Override public void onRequestPermissionsResult(int code, String[] asked, int[] answers) {
        super.onRequestPermissionsResult(code, asked, answers);
        if (code == EXACT && PlaceWatch.precise(this) && Build.VERSION.SDK_INT >= 29) { next(); return; }
        if (PlaceWatch.allowed(this)) { PlaceWatch.start(getApplicationContext()); Toast.makeText(this, "Done. Jarvis can remind you at places now.", Toast.LENGTH_LONG).show(); }
        else Toast.makeText(this, "Reminders at places wait until location is allowed all the time (Jarvis setup).", Toast.LENGTH_LONG).show();
        finish();
    }
}
