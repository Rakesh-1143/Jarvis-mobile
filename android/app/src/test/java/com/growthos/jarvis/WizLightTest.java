package com.growthos.jarvis;

import static org.junit.Assert.*;

import java.io.IOException;
import java.net.DatagramSocket;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** WiZ against pretend devices that answer as the real ones recorded by pywizlight do. */
public class WizLightTest {
    /** One pretend device. Its answers are spelled out as a real one sends them. */
    private static final class Pretend {
        final String mac, module;
        final List<String> got = new CopyOnWriteArrayList<>();
        final JSONObject pilot;
        volatile int lose; // So many datagrams get lost on the way to it.
        volatile String setAnswer = "{\"method\":\"setPilot\",\"env\":\"pro\",\"result\":{\"success\":true}}";
        volatile String before;
        DatagramSocket s;

        Pretend(String mac, String module, String pilot) throws Exception { this.mac = mac; this.module = module; this.pilot = new JSONObject(pilot).put("mac", mac); }

        synchronized byte[][] hear(byte[] b) throws Exception {
            if (lose > 0) { lose--; return new byte[0][]; }
            String text = new String(b, StandardCharsets.UTF_8), say;
            got.add(text);
            JSONObject o = new JSONObject(text);
            switch (o.getString("method")) {
                case "registration": say = "{\"method\":\"registration\",\"env\":\"pro\",\"result\":{\"mac\":\"" + mac + "\",\"success\":true}}"; break;
                case "getSystemConfig": say = "{\"method\":\"getSystemConfig\",\"env\":\"pro\",\"result\":{\"mac\":\"" + mac + "\",\"homeId\":653906,\"moduleName\":\"" + module + "\",\"fwVersion\":\"1.25.0\",\"ping\":0}}"; break;
                case "getModelConfig": say = module.contains("FAN") ? "{\"method\":\"getModelConfig\",\"env\":\"pro\",\"result\":{\"ps\":1,\"fanSpeed\":6}}" : "{\"method\":\"getModelConfig\",\"env\":\"pro\",\"error\":{\"code\":-32601,\"message\":\"Method not found\"}}"; break;
                case "getPilot": say = "{\"method\":\"getPilot\",\"env\":\"pro\",\"result\":" + pilot + "}"; break;
                case "setPilot":
                    say = setAnswer;
                    if (say.contains("true")) for (java.util.Iterator<String> k = o.getJSONObject("params").keys(); k.hasNext(); ) { String n = k.next(); pilot.put(n, o.getJSONObject("params").get(n)); }
                    break;
                default: say = "{\"env\":\"pro\",\"error\":{\"code\":-32700,\"message\":\"Parse error\"}}";
            }
            byte[] a = say.getBytes(StandardCharsets.UTF_8);
            return before == null ? new byte[][]{a} : new byte[][]{before.getBytes(StandardCharsets.UTF_8), a};
        }
        Pretend on(String ip, int port) throws Exception { s = HomeTestLink.answer(ip, port, this::hear); return this; }
        JSONObject last() throws Exception { return new JSONObject(got.get(got.size() - 1)).getJSONObject("params"); }
    }

    private static final String LAMP = "{\"rssi\":-62,\"src\":\"udp\",\"state\":false,\"sceneId\":0,\"temp\":2700,\"dimming\":50}";
    private Pretend lamp;
    private int port;
    private WizLight wiz;
    private HomeTestLink link;
    private HomeDevice d;

    @Before public void start() throws Exception {
        lamp = new Pretend("a8bb5006033d", "ESP01_SHRGB_03", LAMP).on("127.0.0.1", 0);
        port = lamp.s.getLocalPort();
        wiz = new WizLight(port);
        link = new HomeTestLink("127.0.0.1");
        d = new HomeDevice("wiz", "a8bb5006033d", "", "", HomeDevice.Kind.LIGHT, "127.0.0.1");
    }
    @After public void stop() { lamp.s.close(); }

    private static HomeDevice as(HomeDevice.Kind k) { return new HomeDevice("wiz", "a8bb5006033d", "", "", k, "127.0.0.1"); }
    private void become(String module, String pilot) throws Exception { lamp.s.close(); lamp = new Pretend("a8bb5006033d", module, pilot).on("127.0.0.1", port); }

    @Test public void findsEachKindOnceThoughOneAddressFailsAndDatagramsGetLost() throws Exception {
        Pretend plug = new Pretend("A8BB50DF7693", "ESP10_SOCKET_06", "{\"state\":true}").on("127.0.0.2", port), fan = new Pretend("d8a0119906b7", "ESP03_FANDIMS_31", LAMP).on("127.0.0.3", port);
        lamp.lose = 1;
        plug.before = "{\"method\":\"getModelConfig\",\"env\":\"pro\",\"error\":{\"code\":-32601,\"message\":\"Method not found\"}}"; // A late answer to somebody else.
        long t = System.nanoTime();
        List<HomeDevice> all = wiz.find(new HomeTestLink("255.255.255.255", "127.0.0.1", "127.0.0.2", "127.0.0.3"), 650);
        long ms = (System.nanoTime() - t) / 1_000_000;
        plug.s.close(); fan.s.close();
        assertTrue("took " + ms, ms < 800);
        assertEquals(3, all.size());
        for (HomeDevice x : all) {
            assertEquals("", x.name); assertEquals("", x.room); assertEquals("wiz", x.brand);
            if (x.id.equals("a8bb5006033d")) { assertEquals(HomeDevice.Kind.LIGHT, x.kind); assertEquals("127.0.0.1", x.address); }
            else if (x.id.equals("a8bb50df7693")) { assertEquals(HomeDevice.Kind.PLUG, x.kind); assertEquals("127.0.0.2", x.address); }
            else { assertEquals("d8a0119906b7", x.id); assertEquals(HomeDevice.Kind.FAN, x.kind); }
        }
    }

    @Test public void findsNothingWithoutWifiOrAmongRubbish() throws Exception {
        assertTrue(wiz.find(new HomeTestLink(), 200).isEmpty());
        lamp.s.close();
        byte[] big = new byte[9000], deep = new byte[4000];
        Arrays.fill(big, (byte) ' '); Arrays.fill(deep, (byte) '[');
        byte[] config = "{\"method\":\"getSystemConfig\",\"result\":{\"mac\":\"a b\"}}".getBytes(StandardCharsets.UTF_8);
        int[] asked = {0};
        lamp.s = HomeTestLink.answer("127.0.0.1", port, b -> { asked[0]++; return new byte[][]{"garbage".getBytes(StandardCharsets.UTF_8), big, deep, config, {}, "{\"result\":5}".getBytes(StandardCharsets.UTF_8)}; });
        assertTrue(wiz.find(link, 250).isEmpty());
        assertTrue("asked " + asked[0], asked[0] < 5);
    }

    @Test public void oneThatNeverSaysWhatItIsIsALightAndIsNotAskedWithoutEnd() throws Exception {
        become("", LAMP);
        List<HomeDevice> all = wiz.find(link, 350);
        assertEquals(HomeDevice.Kind.LIGHT, all.get(0).kind);
        assertTrue("asked " + lamp.got.size(), lamp.got.size() < 8);
    }

    @Test public void switchesAndDims() throws Exception {
        wiz.set(link, d, HomeOrder.ON);
        assertEquals("{\"method\":\"setPilot\",\"params\":{\"state\":true}}", lamp.got.get(lamp.got.size() - 1));
        assertTrue(wiz.state(link, d).on);
        assertEquals(50, wiz.state(link, d).level);
        wiz.set(link, d, HomeOrder.OFF);
        assertFalse(wiz.state(link, d).on);
        wiz.set(link, d, HomeOrder.UP);
        assertTrue(lamp.last().getBoolean("state")); assertEquals(70, lamp.last().getInt("dimming"));
        wiz.set(link, d, HomeOrder.DOWN);
        assertEquals(50, lamp.last().getInt("dimming"));
        wiz.set(link, d, HomeOrder.level(3));
        assertEquals("the least it can", 10, lamp.last().getInt("dimming"));
        wiz.set(link, d, HomeOrder.DOWN);
        assertEquals(10, lamp.last().getInt("dimming"));
        wiz.set(link, d, HomeOrder.level(95)); wiz.set(link, d, HomeOrder.UP);
        assertEquals(100, lamp.last().getInt("dimming"));
    }

    @Test public void fanGoesBySpeed() throws Exception {
        become("ESP03_FANDIMS_31", "{\"state\":true,\"dimming\":40,\"fanState\":0,\"fanMode\":1,\"fanSpeed\":3}");
        HomeDevice fan = as(HomeDevice.Kind.FAN);
        assertFalse(wiz.state(link, fan).on);
        wiz.set(link, fan, HomeOrder.ON);
        assertEquals("{\"method\":\"setPilot\",\"params\":{\"fanState\":1}}", lamp.got.get(lamp.got.size() - 1));
        assertEquals(3, wiz.state(link, fan).speed);
        wiz.set(link, fan, HomeOrder.UP); assertEquals(4, lamp.last().getInt("fanSpeed"));
        wiz.set(link, fan, HomeOrder.speed(1)); wiz.set(link, fan, HomeOrder.DOWN); assertEquals(1, lamp.last().getInt("fanSpeed"));
        wiz.set(link, fan, HomeOrder.level(50)); assertEquals(3, lamp.last().getInt("fanSpeed"));
        wiz.set(link, fan, HomeOrder.level(100)); assertEquals(6, lamp.last().getInt("fanSpeed"));
        wiz.set(link, fan, HomeOrder.OFF); assertEquals(0, lamp.last().getInt("fanState"));
        assertTrue("its light stays as it was", lamp.pilot.getBoolean("state"));
    }

    @Test public void asksAgainWhenTheFirstIsLostAndSkipsRubbishBeforeTheAnswer() throws Exception {
        lamp.lose = 1;
        lamp.before = "garbage";
        wiz.set(link, d, HomeOrder.ON);
        assertTrue(lamp.pilot.getBoolean("state"));
    }

    @Test public void saysNo() throws Exception {
        refused("it said no", HomeOrder.ON, d, "{\"method\":\"setPilot\",\"env\":\"pro\",\"result\":{\"success\":false}}");
        refused("it said no", HomeOrder.ON, d, "{\"method\":\"setPilot\",\"env\":\"pro\",\"error\":{\"code\":-32600,\"message\":\"Invalid Request\"}}");
        refused("it said no", HomeOrder.ON, d, "{\"env\":\"pro\",\"error\":{\"code\":-32700,\"message\":\"Parse error\"}}");
        refused("that one only switches on and off", HomeOrder.level(40), as(HomeDevice.Kind.PLUG), "");
        refused("that one only switches on and off", HomeOrder.UP, as(HomeDevice.Kind.PLUG), "");
        refused("that one has no speeds", HomeOrder.speed(2), d, "");
    }
    private void refused(String why, HomeOrder o, HomeDevice to, String answer) throws Exception {
        lamp.setAnswer = answer;
        try { wiz.set(link, to, o); fail(); } catch (HomeBrand.Refused e) { assertEquals(why, e.getMessage()); }
    }

    @Test public void neverSwitchesAnotherLightThatGotItsAddress() throws Exception {
        HomeDevice other = new HomeDevice("wiz", "ffffffffffff", "", "", HomeDevice.Kind.LIGHT, "127.0.0.1");
        try { wiz.set(link, other, HomeOrder.ON); fail(); } catch (HomeBrand.Refused e) { throw e; } catch (IOException e) { assertEquals("another device answers there now", e.getMessage()); }
        assertFalse(lamp.pilot.getBoolean("state"));
    }

    @Test public void givesUpWhenNobodyAnswers() {
        lamp.lose = 99;
        long t = System.nanoTime();
        try { wiz.set(link, d, HomeOrder.ON); fail(); } catch (IOException e) { assertFalse(e instanceof HomeBrand.Refused); }
        assertEquals("three tries", 96, lamp.lose);
        assertTrue((System.nanoTime() - t) / 1_000_000 < 3200);
        for (String bad : new String[]{"", "example.com"}) try { wiz.state(link, d.at(bad)); fail(); } catch (IOException e) { assertTrue(e.getMessage().contains("address")); }
    }

    @Test public void knowsTheModules() {
        assertEquals(HomeDevice.Kind.FAN, WizLight.kind("ESP03_FANDIMS_31"));
        assertEquals(HomeDevice.Kind.PLUG, WizLight.kind("ESP25_SOCKET_01"));
        assertEquals(HomeDevice.Kind.LIGHT, WizLight.kind("ESP06_SHDW9_01"));
    }
}
