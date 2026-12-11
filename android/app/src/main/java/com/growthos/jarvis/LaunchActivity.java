package com.growthos.jarvis;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.widget.Toast;

/**
 * Invisible step between Jarvis and the app it opens. If the phone is locked it asks Android
 * to show the unlock screen first; Jarvis never bypasses the lock. Only opens the allowed kinds of
 * screens listed in {@link LaunchRules}.
 */
public final class LaunchActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Intent target = getIntent().getParcelableExtra(AppOpener.EXTRA_TARGET);
        if (!isAppLaunch(target)) { finish(); return; }
        KeyguardManager km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        if (Build.VERSION.SDK_INT >= 27 && km != null && km.isKeyguardLocked()) {
            setShowWhenLocked(true);
            km.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
                @Override public void onDismissSucceeded() { go(target); }
                @Override public void onDismissCancelled() { finish(); }
                @Override public void onDismissError() { finish(); }
            });
        } else go(target);
    }

    /** Only the kinds of screens in {@link LaunchRules}: an app, a search, a page inside an app, a form the user finishes. */
    boolean isAppLaunch(Intent i) { return LaunchRules.allowed(target(i, getPackageName(), true)); }

    /** The plain facts about an Intent that LaunchRules checks; looks one level inside a share sheet. */
    static LaunchRules.Target target(Intent i, String ownPkg, boolean unwrap) {
        if (i == null) return null;
        LaunchRules.Target t = new LaunchRules.Target().action(i.getAction()).type(i.getType()).pkg(i.getPackage()).own(ownPkg);
        Uri d = i.getData();
        if (d != null) t.data(d.getScheme(), d.toString());
        if (i.getComponent() != null) t.component(i.getComponent().getPackageName(), i.getComponent().getClassName());
        if (i.getCategories() != null) t.categories = new java.util.HashSet<>(i.getCategories());
        if (i.hasExtra(Intent.EXTRA_STREAM)) {
            Object s = i.getExtras() == null ? null : i.getExtras().get(Intent.EXTRA_STREAM);
            Uri u = s instanceof Uri ? (Uri) s : null;
            t.stream(u == null ? null : u.getScheme(), u == null ? null : u.getAuthority());
        }
        t.extraIntents = i.hasExtra(Intent.EXTRA_INITIAL_INTENTS) || i.hasExtra(Intent.EXTRA_ALTERNATE_INTENTS) || i.hasExtra(Intent.EXTRA_CHOOSER_TARGETS);
        if (i.getSelector() != null) t.selector = target(i.getSelector(), ownPkg, false);
        if (unwrap && Intent.ACTION_CHOOSER.equals(i.getAction())) {
            Object in = i.getExtras() == null ? null : i.getExtras().get(Intent.EXTRA_INTENT);
            if (in instanceof Intent) t.inner = target((Intent) in, ownPkg, false);
        }
        return t;
    }

    private void go(Intent target) {
        try { startActivity(target); }
        catch (Exception e) { Toast.makeText(this, "Could not open the app", Toast.LENGTH_SHORT).show(); }
        finish();
    }

    @Override protected void onDestroy() { JarvisSessionService.hideCurrent(); super.onDestroy(); }
}
