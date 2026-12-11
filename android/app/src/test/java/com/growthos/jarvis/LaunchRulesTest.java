package com.growthos.jarvis;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** What LaunchActivity lets Jarvis open: every voice action's screen, and nothing else. */
public class LaunchRulesTest {
    private static final String OWN = "com.growthos.jarvis";

    private static LaunchRules.Target t(String action) { return new LaunchRules.Target().action(action).own(OWN); }
    private static boolean ok(LaunchRules.Target t) { return LaunchRules.allowed(t); }

    @Test public void opensAppsSearchesAndLinksAsBefore() {
        assertTrue(ok(t(LaunchRules.MAIN).component("com.whatsapp", "com.whatsapp.Main").categories("android.intent.category.LAUNCHER")));
        assertTrue(ok(t(LaunchRules.MAIN).pkg("com.whatsapp")));
        assertTrue(ok(t(LaunchRules.WEB_SEARCH)));
        assertTrue(ok(t(LaunchRules.VIEW).data("https", "https://wa.me/919876543210")));
        assertTrue(ok(t(LaunchRules.VIEW).data("google.navigation", "google.navigation:q=home")));
        assertTrue(ok(t(LaunchRules.SEND).type("text/plain").pkg("com.anthropic.claude")));
        assertTrue(ok(t("android.intent.action.SET_ALARM")));
        assertTrue(ok(t("android.settings.WIFI_SETTINGS")));
        assertTrue(ok(t("android.settings.panel.action.WIFI")));
        assertTrue(ok(t(LaunchRules.CALL).data("tel", "tel:+919876543210")));
    }

    @Test public void opensTextAndMailForms() {
        assertTrue(ok(t(LaunchRules.SENDTO).data("mailto", "mailto:ravi@example.com")));
        assertTrue(ok(t(LaunchRules.SENDTO).data("smsto", "smsto:9876543210")));
        assertTrue(ok(t(LaunchRules.SENDTO).data("sms", "sms:9876543210")));
        assertFalse(ok(t(LaunchRules.SENDTO).data("https", "https://example.com")));
        assertFalse(ok(t(LaunchRules.SENDTO)));
    }

    @Test public void opensNewEventAndContactForms() {
        assertTrue(ok(t(LaunchRules.INSERT).data("content", "content://com.android.calendar/events")));
        assertTrue(ok(t(LaunchRules.INSERT).type("vnd.android.cursor.dir/event")));
        assertTrue(ok(t(LaunchRules.INSERT).type("vnd.android.cursor.dir/raw_contact")));
        assertFalse(ok(t(LaunchRules.INSERT).data("content", "content://sms/inbox")));
        assertFalse(ok(t(LaunchRules.INSERT).type("vnd.android.cursor.dir/calls")));
    }

    @Test public void opensCameraRecorderWallpaperAndGallery() {
        assertTrue(ok(t(LaunchRules.VIDEO_CAMERA)));
        assertTrue(ok(t(LaunchRules.STILL_CAMERA)));
        assertTrue(ok(t(LaunchRules.RECORD_SOUND)));
        LaunchRules.Target wall = t(LaunchRules.CHOOSER);
        wall.inner = t(LaunchRules.SET_WALLPAPER);
        assertTrue(ok(wall));
        LaunchRules.Target gallery = t(LaunchRules.MAIN).categories("android.intent.category.LAUNCHER");
        gallery.selector = t(LaunchRules.MAIN).categories("android.intent.category.APP_GALLERY");
        assertTrue(ok(gallery));
        assertFalse(ok(t(LaunchRules.MAIN).categories("android.intent.category.LAUNCHER"))); // no app named, no selector
    }

    @Test public void controlsTheClock() {
        assertTrue(ok(t("android.intent.action.DISMISS_ALARM")));
        assertTrue(ok(t("android.intent.action.SNOOZE_ALARM")));
        assertTrue(ok(t("android.intent.action.DISMISS_TIMER")));
        assertTrue(ok(t("android.intent.action.SHOW_ALARMS")));
    }

    @Test public void opensPerAppSettingsAndUninstallConfirm() {
        assertTrue(ok(t(LaunchRules.APP_DETAILS).data("package", "package:com.instagram.android")));
        assertTrue(ok(t("android.settings.action.MANAGE_WRITE_SETTINGS").data("package", "package:" + OWN)));
        assertTrue(ok(t("android.settings.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS").data("package", "package:" + OWN)));
        assertTrue(ok(t(LaunchRules.AUTO_REVOKE).data("package", "package:" + OWN)));
        assertTrue(ok(t(LaunchRules.DELETE).data("package", "package:com.instagram.android")));
        // Another app's battery or write-settings page is not something Jarvis asks for.
        assertFalse(ok(t("android.settings.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS").data("package", "package:com.evil.app")));
        assertFalse(ok(t(LaunchRules.APP_DETAILS).data("https", "https://example.com")));
        assertFalse(ok(t(LaunchRules.DELETE).data("content", "content://media/external/images/1")));
        assertFalse(ok(t(LaunchRules.DELETE).data("package", "package:../../x")));
    }

    @Test public void sharesSavedPicturesButNoPlainFiles() {
        assertTrue(ok(t(LaunchRules.SEND).type("image/jpeg").pkg("com.whatsapp").stream("content", "media")));
        LaunchRules.Target sheet = t(LaunchRules.CHOOSER);
        sheet.inner = t(LaunchRules.SEND).type("image/jpeg").stream("content", "media");
        assertTrue(ok(sheet));
        assertTrue(ok(t(LaunchRules.SEND).type("image/png").pkg("com.whatsapp").stream("content", OWN + ".fileprovider")));
        assertFalse(ok(t(LaunchRules.SEND).type("image/jpeg").pkg("com.whatsapp").stream("file", null)));
        assertFalse(ok(t(LaunchRules.SEND).type("image/jpeg").pkg("com.whatsapp").stream("content", "com.other.provider")));
        assertFalse(ok(t(LaunchRules.SEND).type("application/pdf").pkg("com.whatsapp").stream("content", "media")));
        assertFalse(ok(t(LaunchRules.SEND).type("text/plain").pkg("com.whatsapp").stream("content", "media")));
        assertFalse(ok(t(LaunchRules.SEND).type("image/jpeg").stream("content", "media"))); // no app and no share sheet
        LaunchRules.Target fileSheet = t(LaunchRules.CHOOSER);
        fileSheet.inner = t(LaunchRules.SEND).type("image/jpeg").stream("file", null);
        assertFalse(ok(fileSheet));
        LaunchRules.Target extra = t(LaunchRules.CHOOSER);
        extra.inner = t(LaunchRules.SEND).type("image/jpeg").stream("content", "media");
        extra.extraIntents = true;
        assertFalse(ok(extra));
        LaunchRules.Target nested = t(LaunchRules.CHOOSER);
        nested.inner = sheet;
        assertFalse(ok(nested));
        LaunchRules.Target empty = t(LaunchRules.CHOOSER);
        assertFalse(ok(empty));
    }

    @Test public void goesHomeAndOpensItsOwnScreens() {
        assertTrue(ok(t(LaunchRules.MAIN).categories(LaunchRules.CATEGORY_HOME)));
        assertTrue(ok(new LaunchRules.Target().own(OWN).component(OWN, OWN + ".AssistantSetupActivity")));
        assertFalse(ok(new LaunchRules.Target().own(OWN).component(OWN, OWN + ".LaunchActivity")));
        assertFalse(ok(t(LaunchRules.VIEW).component("com.android.settings", "com.android.settings.HiddenActivity").data("https", "https://x.com")));
        assertFalse(ok(new LaunchRules.Target().own(OWN).component("com.bank.app", "com.bank.app.Pay")));
    }

    @Test public void refusesEverythingElse() {
        assertFalse(ok(null));
        assertFalse(ok(t(null)));
        assertFalse(ok(t(LaunchRules.VIEW).data("http", "http://example.com")));
        assertFalse(ok(t(LaunchRules.VIEW).data("upi", "upi://pay?pa=x@y")));
        assertFalse(ok(t(LaunchRules.VIEW).data("file", "file:///sdcard/a.apk")));
        assertFalse(ok(t(LaunchRules.VIEW).data("intent", "intent://x#Intent;end")));
        assertFalse(ok(t(LaunchRules.CALL).data("https", "https://x")));
        assertFalse(ok(t("android.intent.action.INSTALL_PACKAGE").data("content", "content://x/a.apk")));
        assertFalse(ok(t("android.intent.action.FACTORY_TEST")));
        assertFalse(ok(t(LaunchRules.MAIN).pkg("com.whatsapp").data("https", "https://x")));
        assertFalse(ok(t("android.intent.action.SET_ALARM").data("https", "https://x")));
        assertFalse(ok(t(LaunchRules.SEND).type("text/plain")));
        assertFalse(ok(t(LaunchRules.SET_WALLPAPER).data("content", "content://media/1")));
    }
}
