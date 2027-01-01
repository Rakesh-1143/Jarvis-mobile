package com.growthos.jarvis;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * After a restart or an app update: sets KALKI reminders again (Android forgets alarms) and brings listening back if the
 * user had it on. After a time zone change: moves repeating WhatsApp messages to their clock time in the new zone.
 * After "Alarms and reminders" is allowed: sets every alarm again, now on time ({@link ExactAlarms}).
 */
public final class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        String a = i == null ? null : i.getAction();
        // Travel to another time zone: "every day at 9" messages go at 9 where the phone is now.
        // "Alarms and reminders" allowed: alarms set before were inexact and may come late, so set them all again.
        if (ExactAlarms.isPermissionChange(a)) {
            try { ExactAlarms.allowed(c); } catch (Exception ex) { ErrorLog.ignored("BootReceiver.exactAlarms", ex); }
            return;
        }
        if (Intent.ACTION_TIMEZONE_CHANGED.equals(a)) {
            try { AutomationStore.retimeRepeats(c); } catch (Exception ex) { ErrorLog.ignored("BootReceiver.timeZone", ex); }
            return;
        }
        if (!Intent.ACTION_BOOT_COMPLETED.equals(a) && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) return;
        try { AutomationStore.rescheduleAll(c); } catch (Exception ex) { ErrorLog.ignored("BootReceiver.onReceive", ex); }
        try { PlaceWatch.start(c); } catch (Exception ex) { ErrorLog.ignored("BootReceiver.places", ex); } // "when I reach home"
        ExactAlarms.remember(c); // set again just now: the setup screen needn't do it again
        // A scheduled WhatsApp message that was being sent when the phone restarted or the app updated.
        try { ScheduledSender.resume(c); } catch (Exception ex) { ErrorLog.ignored("BootReceiver.resume", ex); }
        // Words for the Google Sheet that were kept without internet.
        try { SheetOutbox.later(c); } catch (Exception ex) { ErrorLog.ignored("BootReceiver.sheet", ex); }
        // Android 14+ never lets the boot message itself switch the microphone on, so the watchdog checks a
        // moment later: it restarts listening when Android allows it, or shows a one-tap "turn on" notification.
        if (WakeWordService.isEnabled(c) && !WakeWordService.running)
            KeepAlive.schedule(c, 15_000L, Intent.ACTION_BOOT_COMPLETED.equals(a) ? "Phone restarted" : "App was updated");
    }
}
