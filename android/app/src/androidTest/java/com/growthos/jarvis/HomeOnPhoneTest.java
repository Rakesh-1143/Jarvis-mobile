package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.json.JSONObject;
import org.junit.AfterClass;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.FixMethodOrder;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.MethodSorters;

/**
 * Smart lights by voice, end to end inside the real Jarvis service on the (virtual) phone: a pretend WiZ bulb answers on this
 * phone's own network, is found, named, switched, dimmed and asked; unplugged, Jarvis says so. Nobody has a real bulb in here.
 */
@RunWith(AndroidJUnit4.class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
public class HomeOnPhoneTest {
    private static final Instrumentation in = InstrumentationRegistry.getInstrumentation();
    private static final Context ctx = in.getTargetContext();
    private static final List<String> spoken = Collections.synchronizedList(new ArrayList<>());
    private static DatagramSocket bulb;
    private static volatile boolean lit;
    private static volatile int bright = 100;

    private static void report(String line) {
        android.util.Log.i("jarvis-e2e", line);
        Bundle b = new Bundle();
        b.putString("jarvis-e2e", line);
        in.sendStatus(0, b);
    }

    private static void plugIn() throws IOException {
        final DatagramSocket s = bulb = new DatagramSocket(38899, InetAddress.getByName("127.0.0.1"));
        new Thread(() -> {
            try {
                for (;;) {
                    DatagramPacket p = new DatagramPacket(new byte[2048], 2048);
                    s.receive(p);
                    JSONObject ask = new JSONObject(new String(p.getData(), 0, p.getLength(), StandardCharsets.UTF_8)), result = new JSONObject().put("mac", "a8bb50000001");
                    String method = ask.getString("method");
                    if (method.equals("setPilot")) {
                        JSONObject o = ask.getJSONObject("params");
                        if (o.has("state")) lit = o.getBoolean("state");
                        if (o.has("dimming")) { bright = o.getInt("dimming"); lit = o.optBoolean("state", true); }
                        result = new JSONObject().put("success", true);
                    } else if (method.equals("getSystemConfig")) result.put("moduleName", "ESP01_SHRGB1C_31");
                    else result.put("state", lit).put("dimming", bright);
                    byte[] a = new JSONObject().put("method", method).put("env", "pro").put("result", result).toString().getBytes(StandardCharsets.UTF_8);
                    s.send(new DatagramPacket(a, a.length, p.getSocketAddress()));
                }
            } catch (Exception e) { android.util.Log.i("jarvis-e2e", "the pretend bulb is unplugged"); }
        }, "pretend-bulb").start();
    }

    @BeforeClass public static void startJarvis() throws Exception {
        HomeStore.save(ctx, Collections.emptyList());
        TestHooks.homeLink = new HomeLink() {
            @Override public DatagramSocket udp() throws IOException { return new DatagramSocket(); }
            @Override public Socket tcp(InetSocketAddress to, int ms) throws IOException { Socket s = new Socket(); s.connect(to, ms); s.setSoTimeout(ms); return s; }
            @Override public List<InetAddress> everyone() throws IOException { return Collections.singletonList(InetAddress.getByName("127.0.0.1")); }
            @Override public String secret(String name) { return ""; }
        };
        plugIn();
        WakeWordService.prefs(ctx).edit().putBoolean(WakeWordService.KEY_ENABLED, true).putLong(WakeWordService.KEY_PAUSED_UNTIL, System.currentTimeMillis() + 3600_000L).commit();
        WakeWordService.start(ctx, null);
        long end = SystemClock.elapsedRealtime() + 15000;
        while ((WakeWordService.running() == null || !WakeWordService.running) && SystemClock.elapsedRealtime() < end) SystemClock.sleep(250);
        TestHooks.said = spoken::add;
        TestHooks.answer = () -> Collections.singletonList("the bedroom light");
    }

    @AfterClass public static void stopJarvis() {
        TestHooks.said = null;
        TestHooks.answer = null;
        TestHooks.homeLink = null;
        if (bulb != null) bulb.close();
        HomeStore.save(ctx, Collections.emptyList());
        WakeWordService.setEnabled(ctx, false);
    }

    /** Says it the way the microphone hands it over, and gives what Jarvis said back. */
    private static String say(String sentence) {
        WakeWordService s = WakeWordService.running();
        Assume.assumeTrue("the Jarvis service didn't start on this phone", s != null && WakeWordService.running);
        spoken.clear();
        long t = SystemClock.elapsedRealtime();
        s.main.post(() -> {
            s.mode = WakeWordService.Mode.RESPONDING;
            s.sessionListen = false; s.softWake = false;
            s.pending.clear();
            s.turn++;
            s.main.removeCallbacks(s.watchdog);
            s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS);
            s.talk.handleCommand(Collections.singletonList(sentence));
        });
        SystemClock.sleep(300);
        while (s.mode == WakeWordService.Mode.RESPONDING && SystemClock.elapsedRealtime() - t < 40_000) SystemClock.sleep(100);
        String said = String.join(" | ", spoken);
        report("NOTE \"" + sentence + "\" -> \"" + said + "\", light " + (lit ? "on " + bright : "off") + " (" + (SystemClock.elapsedRealtime() - t) + " ms)");
        return said;
    }

    private static void check(String what, boolean ok) { report((ok ? "PASS " : "FAIL ") + what); assertTrue(what, ok); }

    @Test public void a_foundNamedAndSwitched() {
        String found = say("find my smart lights");
        check("the bulb is found: " + found, found.contains("I found light 1"));
        check("and gets its name", say("rename light 1 to bedroom light").contains("it's the bedroom light now"));
        assertEquals("bedroom light", HomeStore.saved().get(0).name);
        String on = say("turn on the bedroom light");
        check("on, and said only then: " + on, lit && on.contains("Bedroom light on, Boss."));
        check("40 percent", say("set the bedroom light to 40 percent").contains("40 percent") && bright == 40);
        check("asked how it is", say("is the bedroom light on").contains("is on at 40 percent"));
        check("off in Hindi", say("bedroom ka light band karo").contains("off") && !lit);
        check("on in Telugu", say("బెడ్రూమ్ లైట్ ఆన్ చెయ్యి").contains("on") && lit);
        check("turn it off", say("turn it off").contains("off") && !lit);
    }

    @Test public void b_severalInOneSentenceAndWhichOne() {
        List<HomeDevice> two = new ArrayList<>(HomeStore.saved());
        two.add(new HomeDevice("kasa", "nobody", "hall light", "", HomeDevice.Kind.LIGHT, "127.0.0.1:1"));
        HomeStore.save(ctx, two);
        check("which one is asked, and only that one is switched", say("turn on the light").contains("Which light") && lit);
        say("turn off the bedroom light and what time is it");
        check("the light and the time", !lit && String.join(" ", spoken).contains("Bedroom light off"));
        HomeStore.save(ctx, two.subList(0, 1));
    }

    @Test public void c_unpluggedIsSaid() throws Exception {
        bulb.close();
        String said = say("turn on the bedroom light");
        check("no answer is no \"on\": " + said, said.contains("I couldn't reach the bedroom light"));
        plugIn();
        check("and back again", say("turn on the bedroom light").contains("Bedroom light on") && lit);
    }

    @Test public void d_theRealWifiAndTheKeys() throws Exception {
        long t = SystemClock.elapsedRealtime();
        HomeWifi wifi = new HomeWifi(ctx);
        report("NOTE addresses for everyone on this phone's network: " + wifi.everyone().size());
        List<HomeDevice> none = new HomeHub(wifi).find(Collections.emptyList()).all;
        check("a search on the real network ends by itself", none.isEmpty() && SystemClock.elapsedRealtime() - t < 12_000);
        assertTrue(HomeStore.secret(ctx, "ha.token", "test-token"));
        assertEquals("test-token", HomeStore.secret(ctx, "ha.token"));
        assertTrue("written down encrypted", !String.valueOf(ctx.getSharedPreferences("jarvis_smart_home", Context.MODE_PRIVATE).getAll()).contains("test-token"));
        HomeStore.secret(ctx, "ha.token", "");
        assertEquals("", HomeStore.secret(ctx, "ha.token"));
    }

    @Test public void e_theScreenOpens() {
        Activity a = in.startActivitySync(new Intent(ctx, HomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        SystemClock.sleep(1500);
        check("lights and fans screen", a instanceof HomeActivity && !a.isFinishing());
        in.runOnMainSync(a::finish);
    }
}
