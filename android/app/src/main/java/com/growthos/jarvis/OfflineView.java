package com.growthos.jarvis;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The native screen shown when KALKI's page can't load (no internet, server down). It is plain Android views, not a web
 * page, so it can't reach the page bridges. Voice commands still work offline from Talk to KALKI.
 */
final class OfflineView {
    private OfflineView() {}

    static View build(Context c, Runnable retry, Runnable talk) {
        LinearLayout box = Look.column(c);
        box.setGravity(Gravity.CENTER);
        int pad = Look.dp(c, 24);
        box.setPadding(pad, pad, pad, pad);
        box.setBackgroundColor(android.graphics.Color.BLACK);
        android.widget.ImageView logo = new android.widget.ImageView(c);
        logo.setImageResource(R.drawable.kalki);
        box.addView(logo, new LinearLayout.LayoutParams(Look.dp(c, 92), Look.dp(c, 72)));
        TextView title = Look.heading(c, "KALKI can't reach the internet", 24);
        title.setGravity(Gravity.CENTER);
        title.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_BALANCED);
        box.addView(title, Look.wide(Look.dp(c, 28)));
        TextView body = Look.text(c, message(), 15, Look.MUTED);
        body.setGravity(Gravity.CENTER);
        body.setPadding(0, pad / 2, 0, pad);
        box.addView(body);
        box.addView(Look.main(Look.button(c, "Retry", v -> retry.run())), Look.wide(0));
        box.addView(Look.button(c, "Talk to KALKI", v -> talk.run()), Look.wide(0));
        return box;
    }

    /** While the page is on its way: the K where Android's own opening picture had it, as large. */
    static View opening(Context c) {
        android.widget.FrameLayout f = new android.widget.FrameLayout(c);
        f.setBackgroundColor(android.graphics.Color.BLACK);
        android.widget.ImageView logo = new android.widget.ImageView(c);
        logo.setImageResource(R.drawable.kalki);
        f.addView(logo, new android.widget.FrameLayout.LayoutParams(Look.dp(c, 139), Look.dp(c, 109), Gravity.CENTER));
        return f;
    }

    /** What the screen says; kept apart so it can be tested without views. */
    static String message() {
        return "The full app needs a connection. Voice commands like calls, alarms, reminders and the torch still work: tap Talk to KALKI.";
    }

    /**
     * How the WebView loads pages: the normal web rules when online; offline, the copy saved by the last visit (so KALKI
     * still opens), going to the network only for what was never saved.
     */
    static int cacheMode(boolean online) {
        return online ? android.webkit.WebSettings.LOAD_DEFAULT : android.webkit.WebSettings.LOAD_CACHE_ELSE_NETWORK;
    }

    /**
     * Online only when the network has internet and Android checked that it really reaches it (validated): a Wi-Fi with
     * a sign-in page or no backhaul says "internet" but loads nothing. Plain Java (unit-tested).
     */
    static boolean online(boolean internet, boolean validated) { return internet && validated; }

    /** True when Android reports a working (validated) internet connection now. */
    static boolean online(Context c) {
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return true;
            NetworkCapabilities nc = cm.getNetworkCapabilities(cm.getActiveNetwork());
            return nc != null && online(nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET), nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED));
        } catch (Exception ex) {
            ErrorLog.ignored("OfflineView.online", ex);
            return true;
        }
    }
}
