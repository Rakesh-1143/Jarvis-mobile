package com.growthos.jarvis;

import android.Manifest;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/**
 * The "KALKI" Quick Settings tile: one tap and Jarvis says "Yes Boss?" and takes commands until a minute has passed without one, like the "Talk to KALKI"
 * launcher shortcut, even when "Hey Jarvis" is off. The tile is lit while "Hey Jarvis" is running.
 *
 * A tap opens {@link TalkActivity} (invisible; it starts {@link WakeWordService} with ACTION_LISTEN_NOW and closes)
 * rather than starting the service from here: the service records from the microphone, and Android 14+ only lets a
 * microphone foreground service start while the app is in the foreground. A tile service is merely bound by the system,
 * so starting it from onClick() can be refused or get no microphone; an activity on screen is always allowed. Android
 * 14+ requires the PendingIntent form of startActivityAndCollapse (the Intent form throws there).
 */
public final class JarvisTile extends TileService {
    @Override public void onTileAdded() { refresh(); }

    @Override public void onStartListening() { refresh(); }

    @Override public void onClick() {
        boolean mic = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        Class<?> screen = QuickTile.target(mic) == QuickTile.Target.TALK ? TalkActivity.class : AssistantSetupActivity.class;
        Runnable go = () -> open(screen);
        if (QuickTile.unlockFirst(isLocked())) unlockAndRun(go); else go.run();
    }

    @SuppressWarnings("deprecation")
    private void open(Class<?> screen) {
        Intent i = new Intent(this, screen).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startActivityAndCollapse(PendingIntent.getActivity(this, screen.getName().hashCode(), i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
            } else {
                startActivityAndCollapse(i);
            }
        } catch (Exception ex) {
            ErrorLog.ignored("JarvisTile.open", ex);
            try { startActivity(i); } catch (Exception again) { ErrorLog.ignored("JarvisTile.open", again); }
        }
    }

    private void refresh() {
        Tile t = getQsTile();
        if (t == null) return;
        boolean on = QuickTile.active(WakeWordService.running, WakeWordService.isEnabled(this));
        t.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.setLabel(QuickTile.LABEL);
        t.setIcon(Icon.createWithResource(this, android.R.drawable.ic_btn_speak_now));
        if (Build.VERSION.SDK_INT >= 29) t.setSubtitle(QuickTile.SUBTITLE);
        if (Build.VERSION.SDK_INT >= 30) t.setStateDescription(QuickTile.state(on));
        t.setContentDescription(QuickTile.LABEL + ", " + QuickTile.SUBTITLE);
        t.updateTile();
    }
}
