package com.growthos.jarvis;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;

/** "Lights and fans": finds the smart things in the house, tries, names and removes them, and connects Atomberg and Home Assistant. */
public final class HomeActivity extends Activity {
    private LinearLayout list;
    private SetupList rows;
    /** What is going on now, or how the last thing went ("" = nothing to say). */
    private String news = "";
    private boolean busy;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        list = Look.column(this);
        list.setPadding(dp(16), dp(4), dp(16), dp(28));
        scroll.addView(list);
        rows = new SetupList(this, scroll, list, WakeWordService.prefs(this));
        LinearLayout page = Look.page(this, "Lights and fans");
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(page);
    }

    @Override protected void onResume() { super.onResume(); render(); }

    private void render() {
        if (isFinishing() || isDestroyed()) return;
        List<HomeDevice> saved = HomeStore.load(this);
        rows.begin("Lights and fans");
        LinearLayout c = Look.card(this);
        c.setPadding(dp(18), dp(20), dp(18), dp(18));
        TextView t = Look.text(this, !news.isEmpty() ? news : saved.isEmpty() ? "Jarvis switches the smart lights, plugs and fans on your home Wi-Fi. Turn them on at the wall first, then look for them." : "Say \"turn on the " + saved.get(0).name + "\", \"lights off\" or \"which lights are on\".", 15, Look.MUTED);
        t.setGravity(Gravity.CENTER);
        t.setAccessibilityLiveRegion(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE);
        c.addView(t, Look.wide(0));
        android.widget.Button look = Look.main(Look.button(this, busy ? "One moment…" : "Find lights and fans", v -> work("Looking on your Wi-Fi…", () -> HomeControl.find(this))));
        look.setEnabled(!busy);
        c.addView(look, Look.wide(dp(16)));
        list.addView(c, Look.wide(dp(12)));
        if (!saved.isEmpty()) {
            rows.section("In your house");
            for (HomeDevice d : saved) rows.change(big(d.name), what(d), v -> device(d));
        }
        rows.section("More brands");
        boolean atomberg = has("atomberg.key"), ha = has("ha.token");
        rows.change("Atomberg fans", atomberg ? "Connected" : "Needs the key from the Atomberg Home app", v -> { if (atomberg) disconnect("Atomberg", "atomberg", "atomberg.key", "atomberg.refresh"); else atomberg(); });
        rows.change("Home Assistant", ha ? "Connected" : "Needs its address and a token", v -> { if (ha) disconnect("Home Assistant", "ha", "ha.url", "ha.token"); else homeAssistant(); });
        rows.note("Found by themselves on your Wi-Fi: Philips WiZ and TP-Link Kasa. Yeelight too, after you turn on LAN control for the lamp in the Yeelight app.");
        rows.note("Any other brand (Wipro, Syska, Tapo, Smart Life, Alexa and so on): install its app or Google Home and sign in there. Then say \"turn on the bedroom light\" and Jarvis does it in that app. This needs Jarvis control and your AI key.");
    }

    private boolean has(String secret) { return !HomeStore.secret(this, secret).isEmpty(); }

    private static String big(String s) { return s.isEmpty() ? s : s.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + s.substring(1); }

    private static String what(HomeDevice d) {
        String kind = d.kind == HomeDevice.Kind.LIGHT ? "Light" : d.kind == HomeDevice.Kind.FAN ? "Fan" : d.kind == HomeDevice.Kind.PLUG ? "Plug" : "Device";
        String brand = d.brand.equals("wiz") ? "Philips WiZ" : d.brand.equals("kasa") ? "TP-Link Kasa" : d.brand.equals("yeelight") ? "Yeelight" : d.brand.equals("atomberg") ? "Atomberg" : "Home Assistant";
        return kind + " · " + brand + (d.room.isEmpty() ? "" : " · " + d.room);
    }

    /** Runs something that waits for the network, and shows how it went. */
    private void work(String meanwhile, Supplier<String> job) {
        if (busy) return;
        busy = true;
        news = meanwhile;
        render();
        new Thread(() -> {
            String said;
            try { said = job.get(); } catch (RuntimeException e) { ErrorLog.ignored("HomeActivity.work", e); said = "That didn't work. Please try again."; }
            final String how = said;
            runOnUiThread(() -> { busy = false; news = how; render(); });
        }, "jarvis-home").start();
    }

    private void device(HomeDevice d) {
        new AlertDialog.Builder(this).setTitle(big(d.name)).setItems(new String[]{"Turn on", "Turn off", "Change its name", "Remove from Jarvis"}, (x, i) -> {
            if (i < 2) work("One moment…", () -> HomeControl.give(this, Collections.singletonList(d), i == 0 ? HomeOrder.ON : HomeOrder.OFF));
            else if (i == 2) new SetupBox(this).say("What do you call it? For example: bedroom light.").field("bedroom light", false).fill(d.name).show("Change its name", "Save", typed -> {
                String bad = HomeSay.badName(typed, d, HomeStore.saved());
                if (bad == null) { HomeStore.change(this, d.named(typed)); news = ""; render(); }
                return bad;
            });
            else { HomeStore.remove(this, d); news = ""; render(); }
        }).show();
    }

    private void disconnect(String label, String brand, String... secrets) {
        new AlertDialog.Builder(this).setTitle(label).setMessage("Disconnect " + label + "? Its key is deleted from this phone, and its devices go off the list.")
                .setPositiveButton("Disconnect", (x, i) -> { for (String s : secrets) HomeStore.secret(this, s, ""); AtombergFan.forget(); HomeStore.removeBrand(this, brand); news = ""; render(); })
                .setNegativeButton("Keep it", null).show();
    }

    private static final String NO_SAFE = "This phone couldn't encrypt it, so it wasn't saved.";

    private void atomberg() {
        new SetupBox(this).say("In the Atomberg Home app, open your profile, turn on Developer Options, and copy the API key.").note("It stays on this phone, encrypted, and goes only to Atomberg.").field("API key", true).show("Atomberg, step 1 of 2", "Next", key -> {
            if (key.length() < 8 || key.contains(" ")) return "That doesn't look like a key.";
            new SetupBox(this).say("Now copy the refresh token from the same page.").field("Refresh token", true).show("Atomberg, step 2 of 2", "Connect", token -> {
                if (token.length() < 8 || token.contains(" ")) return "That doesn't look like a token.";
                if (!HomeStore.secret(this, "atomberg.key", key) || !HomeStore.secret(this, "atomberg.refresh", token)) return NO_SAFE;
                AtombergFan.forget();
                work("Asking Atomberg…", () -> HomeControl.find(this));
                return null;
            });
            return null;
        });
    }

    private void homeAssistant() {
        new SetupBox(this).say("The address you open Home Assistant with at home.").note("The numbers, like 192.168.1.5, work best. An address without https works only on your home Wi-Fi.").field("192.168.1.5:8123", false).show("Home Assistant, step 1 of 2", "Next", typed -> {
            String url = HomeAssistant.address(typed);
            if (url == null) return "That isn't an address. It looks like 192.168.1.5:8123.";
            new SetupBox(this).say("In Home Assistant, tap your name, then Security, then create a long-lived access token and paste it here.").note("It stays on this phone, encrypted, and goes only to your Home Assistant.").field("Token", true).show("Home Assistant, step 2 of 2", "Connect", token -> {
                if (token.length() < 8 || token.contains(" ")) return "That doesn't look like a token.";
                if (!HomeStore.secret(this, "ha.url", url) || !HomeStore.secret(this, "ha.token", token)) return NO_SAFE;
                work("Asking Home Assistant…", () -> HomeControl.find(this));
                return null;
            });
            return null;
        });
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
