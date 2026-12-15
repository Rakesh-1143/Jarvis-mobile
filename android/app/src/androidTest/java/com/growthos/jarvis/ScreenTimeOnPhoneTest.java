package com.growthos.jarvis;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.util.Log;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import java.io.FileInputStream;
import java.util.Map;

import org.junit.Test;
import org.junit.runner.RunWith;

/** "How long have I used Settings today": with usage access on, Jarvis reads today's app use from the phone, fast. */
@RunWith(AndroidJUnit4.class)
public class ScreenTimeOnPhoneTest {
    private final Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();

    private static void shell(String cmd) throws Exception {
        ParcelFileDescriptor pfd = InstrumentationRegistry.getInstrumentation().getUiAutomation().executeShellCommand(cmd);
        try (FileInputStream in = new FileInputStream(pfd.getFileDescriptor())) { while (in.read() != -1) { } }
        pfd.close();
    }

    @Test public void countsTodaysUseOfAnApp() throws Exception {
        shell("appops set " + ctx.getPackageName() + " GET_USAGE_STATS allow");
        long end = SystemClock.elapsedRealtime() + 5000;
        while (!AppUsage.allowed(ctx) && SystemClock.elapsedRealtime() < end) SystemClock.sleep(200);
        assertTrue("usage access is still off after allowing it", AppUsage.allowed(ctx));

        ctx.startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        SystemClock.sleep(4000);
        shell("input keyevent KEYCODE_HOME");
        SystemClock.sleep(1500);

        long t0 = SystemClock.elapsedRealtime();
        Map<String, Long> used = AppUsage.today(ctx);
        long took = SystemClock.elapsedRealtime() - t0;
        assertNotNull(used);
        Long settings = used.get("com.android.settings");
        Log.i("JarvisPhoneTest", "screen_time_apps=" + used.size() + " settings_ms=" + settings + " took_ms=" + took);
        android.os.Bundle b = new android.os.Bundle();
        b.putString("jarvis-perf", "screen_time_ms=" + took);
        InstrumentationRegistry.getInstrumentation().sendStatus(0, b);
        assertTrue("reading today's app use took " + took + " ms", took < 2000);
        assertTrue("Settings was open for about 4 seconds but counted " + settings + " ms", settings != null && settings >= 1000);
    }

    /** "Call an ambulance" and "check for updates": the pages Jarvis opens exist on a real phone and are understood there. */
    @Test public void emergencyDialerAndUpdatePageOpen() throws Exception {
        assertTrue(java.util.Arrays.toString(Moto14.parse("call an ambulance")), "108".equals(Moto14.parse("call an ambulance")[2]));
        assertTrue("moto14:update".equals(Moto14.parse("check for updates")[1]));
        Intent dial = new Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:108"));
        assertNotNull("no dialer for 108", dial.resolveActivity(ctx.getPackageManager()));
        boolean update = new Intent(SystemUpdate.PAGE).resolveActivity(ctx.getPackageManager()) != null;
        boolean about = new Intent(android.provider.Settings.ACTION_DEVICE_INFO_SETTINGS).resolveActivity(ctx.getPackageManager()) != null;
        Log.i("JarvisPhoneTest", "system_update_page=" + update + " about_phone=" + about);
        assertTrue("neither System update nor About phone opens", update || about);
        ctx.startActivity(dial.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); // only the dialer with the number; nothing is called
        SystemClock.sleep(1500);
        shell("input keyevent KEYCODE_HOME");
    }

    @Test public void settingsPagesForPhoneFeaturesOpen() throws Exception {
        assertTrue("moto14:page".equals(Moto14.parse("is my phone secure")[1]));
        String[] actions = {android.provider.Settings.ACTION_DISPLAY_SETTINGS, android.provider.Settings.ACTION_CAPTIONING_SETTINGS,
                Intent.ACTION_POWER_USAGE_SUMMARY, android.provider.Settings.ACTION_SETTINGS, android.provider.Settings.ACTION_SOUND_SETTINGS,
                android.provider.Settings.ACTION_NETWORK_OPERATOR_SETTINGS, android.provider.Settings.ACTION_SECURITY_SETTINGS,
                android.provider.Settings.ACTION_WIFI_SETTINGS, android.provider.Settings.ACTION_BLUETOOTH_SETTINGS,
                android.provider.Settings.ACTION_DATA_ROAMING_SETTINGS, android.provider.Settings.ACTION_WIRELESS_SETTINGS,
                android.provider.Settings.ACTION_CAST_SETTINGS, android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS};
        for (String a : actions) Log.i("JarvisPhoneTest", a + " opens=" + (new Intent(a).resolveActivity(ctx.getPackageManager()) != null));
        assertNotNull("Settings doesn't open", new Intent(android.provider.Settings.ACTION_SETTINGS).resolveActivity(ctx.getPackageManager()));
        String words = PhonePages.secureWords(true, android.os.Build.VERSION.SECURITY_PATCH, android.os.Build.VERSION.RELEASE);
        Log.i("JarvisPhoneTest", "security: " + words);
        assertTrue(words, words.startsWith("Boss, your screen lock is on"));
        assertTrue("moto14:fix".equals(Moto14.parse("wifi is not working")[1]));
        Log.i("JarvisPhoneTest", "fix: " + FixIt.words("internet", "wifi"));
        Intent captions = new Intent(android.provider.Settings.ACTION_CAPTIONING_SETTINGS);
        if (captions.resolveActivity(ctx.getPackageManager()) == null) captions = new Intent(android.provider.Settings.ACTION_SETTINGS);
        ctx.startActivity(captions.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        SystemClock.sleep(1500);
        shell("input keyevent KEYCODE_HOME");
    }
}
