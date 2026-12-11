package com.growthos.jarvis;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The native screen shown when KALKI's page can't load (no internet, server down). It is plain Android views, not a web
 * page, so it can't reach the page bridges. Voice commands still work offline from Talk to KALKI.
 */
final class OfflineView {
    private OfflineView() {}

    static View build(Context c, Runnable retry, Runnable talk) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        int pad = (int) (24 * c.getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad, pad, pad);
        box.setBackgroundColor(0xFF0B1020);
        TextView title = new TextView(c);
        title.setText("KALKI can't reach the internet");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(20);
        title.setGravity(Gravity.CENTER);
        TextView body = new TextView(c);
        body.setText(message());
        body.setTextColor(0xFFB8C0D8);
        body.setTextSize(15);
        body.setGravity(Gravity.CENTER);
        body.setPadding(0, pad / 2, 0, pad);
        Button again = new Button(c);
        again.setText("Retry");
        again.setOnClickListener(v -> retry.run());
        Button speak = new Button(c);
        speak.setText("Talk to KALKI");
        speak.setOnClickListener(v -> talk.run());
        box.addView(title);
        box.addView(body);
        box.addView(again);
        box.addView(speak);
        return box;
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
