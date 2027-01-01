package com.growthos.jarvis;

import static org.junit.Assert.*;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Test;

/** Kasa against pretend devices that answer as the real ones recorded by python-kasa do. */
public class KasaPlugTest {
    private static final String ID = "8006AB0000000000000000000000000000000001";
    private static final String PLUG = "{\"alias\":\"Kettle\",\"dev_name\":\"Wi-Fi Smart Plug\",\"deviceId\":\"" + ID + "\",\"err_code\":0,\"model\":\"HS100(UK)\",\"relay_state\":0,\"type\":\"IOT.SMARTPLUGSWITCH\"}";
    private static final String DIMMER = "{\"alias\":\"Hall\",\"brightness\":25,\"dev_name\":\"Smart Wi-Fi Dimmer\",\"deviceId\":\"" + ID + "\",\"err_code\":0,\"mic_type\":\"IOT.SMARTPLUGSWITCH\",\"model\":\"HS220(US)\",\"relay_state\":0}";
    private static final String BULB = "{\"alias\":\"Desk\",\"deviceId\":\"" + ID + "\",\"err_code\":0,\"is_dimmable\":1,\"light_state\":{\"dft_on_state\":{\"brightness\":95,\"color_temp\":2700,\"mode\":\"normal\"},\"on_off\":0},\"mic_type\":\"IOT.SMARTBULB\",\"model\":\"KL110(US)\"}";
    private static final String STRIP = "{\"alias\":\"TP-LINK_Power Strip_CF69\",\"child_num\":3,\"children\":[{\"alias\":\"Table fan\",\"id\":\"" + ID + "00\",\"state\":0},{\"alias\":\"Night lamp\",\"id\":\"" + ID + "01\",\"state\":1},{\"alias\":\"Stefan's TV\",\"id\":\"02\",\"state\":0}],\"deviceId\":\"" + ID + "\",\"err_code\":0,\"mic_type\":\"IOT.SMARTPLUGSWITCH\",\"model\":\"HS300(US)\"}";

    // The pretend side, written after softScheck's tplink_smartplug.py and not with the app's own code.
    private static String plain(byte[] b) {
        StringBuilder out = new StringBuilder();
        int key = 171;
        for (byte x : b) { out.append((char) (key ^ (x & 255))); key = x & 255; }
        return out.toString();
    }
    private static byte[] secret(String s) {
        byte[] out = new byte[s.length()];
        int key = 171;
        for (int i = 0; i < out.length; i++) { key = key ^ s.charAt(i); out[i] = (byte) key; }
        return out;
    }

    private JSONObject info;
    private final List<String> got = new CopyOnWriteArrayList<>();
    private volatile int lose;
    private volatile String fixed;
    private volatile byte[] raw;
    private ServerSocket tcp;
    private DatagramSocket udp;
    private KasaPlug kasa;

    private String answer(String ask) throws Exception {
        got.add(ask);
        JSONObject o = new JSONObject(ask);
        if (fixed != null && !ask.contains("get_sysinfo")) return fixed;
        if (o.has("smartlife.iot.smartbulb.lightingservice")) {
            JSONObject to = o.getJSONObject("smartlife.iot.smartbulb.lightingservice").getJSONObject("transition_light_state"), light = info.getJSONObject("light_state");
            light.put("on_off", to.getInt("on_off"));
            if (to.has("brightness")) light.put("brightness", to.getInt("brightness"));
            return "{\"smartlife.iot.smartbulb.lightingservice\":{\"transition_light_state\":{\"on_off\":" + to.getInt("on_off") + ",\"err_code\":0}}}";
        }
        if (o.has("smartlife.iot.dimmer")) {
            info.put("brightness", o.getJSONObject("smartlife.iot.dimmer").getJSONObject("set_brightness").getInt("brightness"));
            return "{\"smartlife.iot.dimmer\":{\"set_brightness\":{\"err_code\":0}}}";
        }
        JSONObject system = o.getJSONObject("system");
        if (system.has("get_sysinfo")) return "{\"system\":{\"get_sysinfo\":" + info + "}}";
        int to = system.getJSONObject("set_relay_state").getInt("state");
        if (!o.has("context")) info.put("relay_state", to);
        else {
            String child = o.getJSONObject("context").getJSONArray("child_ids").getString(0);
            JSONArray all = info.getJSONArray("children");
            assertEquals(ID.length() + 2, child.length());
            for (int i = 0; i < all.length(); i++) if (child.endsWith(all.getJSONObject(i).getString("id"))) all.getJSONObject(i).put("state", to);
        }
        return "{\"system\":{\"set_relay_state\":{\"err_code\":0}}}";
    }

    private HomeTestLink start(String sysinfo) throws Exception {
        info = new JSONObject(sysinfo);
        tcp = new ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"));
        ServerSocket server = tcp;
        Thread t = new Thread(() -> {
            while (!server.isClosed()) try (Socket s = server.accept()) {
                DataInputStream in = new DataInputStream(s.getInputStream());
                DataOutputStream out = new DataOutputStream(s.getOutputStream());
                for (;;) {
                    byte[] b = new byte[in.readInt()];
                    in.readFully(b);
                    if (raw != null) { out.write(raw); out.flush(); continue; }
                    byte[] a = secret(answer(plain(b)));
                    out.writeInt(a.length); out.write(a, 0, 5); out.flush(); out.write(a, 5, a.length - 5); // In two pieces, as TCP may.
                }
            } catch (Exception e) { /* The app hung up, or the test is over. */ }
        });
        t.setDaemon(true);
        t.start();
        udp = HomeTestLink.answer("127.0.0.1", tcp.getLocalPort(), b -> lose-- > 0 ? new byte[0][] : raw != null ? new byte[][]{raw} : new byte[][]{"garbage".getBytes(StandardCharsets.UTF_8), secret(answer(plain(b)))});
        kasa = new KasaPlug(tcp.getLocalPort());
        return new HomeTestLink("255.255.255.255", "127.0.0.1");
    }
    @After public void stop() throws Exception { if (tcp != null) { tcp.close(); udp.close(); } }

    private static HomeDevice dev(String id, HomeDevice.Kind k) { return new HomeDevice("kasa", id, "", "", k, "127.0.0.1"); }
    private final HomeDevice d = dev(ID, HomeDevice.Kind.PLUG);

    @Test public void scramblesLikeThePublishedExamples() {
        // From ggeorgovassilis' hs100.sh: the four bytes of the length, then the order.
        String[][] known = {{"AAAAKtDygfiL/5r31e+UtsWg1Iv5nPCR6LfEsNGlwOLYo4HyhueT9tTu36Lfog==", "{\"system\":{\"set_relay_state\":{\"state\":1}}}"}, {"AAAAKtDygfiL/5r31e+UtsWg1Iv5nPCR6LfEsNGlwOLYo4HyhueT9tTu3qPeow==", "{\"system\":{\"set_relay_state\":{\"state\":0}}}"}};
        for (String[] k : known) {
            byte[] b = Base64.getDecoder().decode(k[0]), body = Arrays.copyOfRange(b, 4, b.length);
            assertEquals(k[1].length(), b[3]);
            assertArrayEquals(body, KasaPlug.scramble(k[1].getBytes(StandardCharsets.UTF_8)));
            assertEquals(k[1], new String(KasaPlug.unscramble(body), StandardCharsets.UTF_8));
        }
    }

    @Test public void findsAPlugThoughTheFirstIsLostAndOneAddressFails() throws Exception {
        HomeTestLink link = start(PLUG);
        lose = 1;
        long t = System.nanoTime();
        List<HomeDevice> all = kasa.find(link, 700);
        assertTrue((System.nanoTime() - t) / 1_000_000 < 850);
        assertEquals(1, all.size());
        HomeDevice x = all.get(0);
        assertEquals("Kettle", x.name); assertEquals(ID, x.id); assertEquals("127.0.0.1", x.address); assertEquals(HomeDevice.Kind.PLUG, x.kind);
        assertEquals("{\"system\":{\"get_sysinfo\":{}}}", got.get(0));
    }

    @Test public void knowsLightsAndFans() throws Exception {
        assertEquals(HomeDevice.Kind.LIGHT, kind(DIMMER)); assertEquals(HomeDevice.Kind.LIGHT, kind(BULB));
        assertEquals(HomeDevice.Kind.FAN, kind(PLUG.replace("Kettle", "Bedroom Fan"))); assertEquals(HomeDevice.Kind.LIGHT, kind(PLUG.replace("Kettle", "Fan light")));
    }
    private HomeDevice.Kind kind(String sysinfo) throws Exception { stop(); return kasa(start(sysinfo)).kind; }
    private HomeDevice kasa(HomeTestLink link) throws Exception { return kasa.find(link, 100).get(0); }

    @Test public void plugSwitches() throws Exception {
        HomeTestLink link = start(PLUG);
        kasa.set(link, d, HomeOrder.ON);
        assertEquals("{\"system\":{\"set_relay_state\":{\"state\":1}}}", got.get(got.size() - 1));
        assertTrue(kasa.state(link, d).on); assertEquals(0, kasa.state(link, d).level);
        kasa.set(link, d, HomeOrder.OFF);
        assertFalse(kasa.state(link, d).on);
        refused(link, d, HomeOrder.level(40), "that one only switches on and off");
        refused(link, d, HomeOrder.UP, "that one only switches on and off");
    }

    @Test public void eachSocketOfAStripIsItsOwn() throws Exception {
        HomeTestLink link = start(STRIP);
        List<HomeDevice> all = kasa.find(link, 150);
        assertEquals(3, all.size());
        assertEquals(ID + "/" + ID + "00", all.get(0).id); assertEquals("Table fan", all.get(0).name);
        assertEquals(HomeDevice.Kind.FAN, all.get(0).kind); assertEquals(HomeDevice.Kind.LIGHT, all.get(1).kind); assertEquals("Stefan is no fan", HomeDevice.Kind.PLUG, all.get(2).kind);
        assertFalse(kasa.state(link, all.get(0)).on); assertTrue(kasa.state(link, all.get(1)).on);
        kasa.set(link, all.get(0), HomeOrder.ON);
        assertEquals("{\"context\":{\"child_ids\":[\"" + ID + "00\"]},\"system\":{\"set_relay_state\":{\"state\":1}}}", got.get(got.size() - 1));
        kasa.set(link, all.get(1), HomeOrder.OFF);
        kasa.set(link, all.get(2), HomeOrder.ON); // It calls itself "02" only.
        assertTrue(kasa.state(link, all.get(0)).on); assertFalse(kasa.state(link, all.get(1)).on); assertTrue(kasa.state(link, all.get(2)).on);
        refused(link, all.get(1), HomeOrder.level(40), "that one only switches on and off");
        unreachable(link, dev(ID + "/gone", HomeDevice.Kind.PLUG));
    }

    @Test public void bulbDims() throws Exception {
        HomeTestLink link = start(BULB);
        assertFalse(kasa.state(link, d).on); assertEquals(95, kasa.state(link, d).level);
        kasa.set(link, d, HomeOrder.ON);
        assertEquals("{\"smartlife.iot.smartbulb.lightingservice\":{\"transition_light_state\":{\"on_off\":1,\"ignore_default\":0}}}", got.get(got.size() - 1));
        kasa.set(link, d, HomeOrder.level(40));
        assertEquals("{\"smartlife.iot.smartbulb.lightingservice\":{\"transition_light_state\":{\"on_off\":1,\"brightness\":40,\"ignore_default\":1}}}", got.get(got.size() - 1));
        kasa.set(link, d, HomeOrder.UP); assertEquals(60, kasa.state(link, d).level);
        kasa.set(link, d, HomeOrder.DOWN); assertEquals(40, kasa.state(link, d).level);
        kasa.set(link, d, HomeOrder.OFF); assertFalse(kasa.state(link, d).on);
        refused(link, d, HomeOrder.speed(2), "that one has no speeds");
    }

    @Test public void dimmerSwitchDimsAndComesOn() throws Exception {
        HomeTestLink link = start(DIMMER);
        assertEquals(25, kasa.state(link, d).level);
        kasa.set(link, d, HomeOrder.UP);
        assertEquals(45, kasa.state(link, d).level); assertTrue(kasa.state(link, d).on);
        kasa.set(link, d, HomeOrder.level(10)); kasa.set(link, d, HomeOrder.DOWN);
        assertEquals(1, kasa.state(link, d).level);
    }

    @Test public void saysNo() throws Exception {
        HomeTestLink link = start(PLUG);
        fixed = "{\"system\":{\"set_relay_state\":{\"err_code\":-3,\"err_msg\":\"invalid argument\"}}}";
        refused(link, d, HomeOrder.ON, "it said no");
        fixed = "{\"system\":{\"err_code\":-1,\"err_msg\":\"module not support\"}}";
        refused(link, d, HomeOrder.ON, "it said no");
        fixed = "{\"system\":{}}";
        unreachable(link, d);
    }

    @Test public void neverSwitchesAnotherOneThatGotItsAddress() throws Exception {
        unreachable(start(PLUG), dev("8006FF", HomeDevice.Kind.PLUG));
        assertEquals(0, info.getInt("relay_state"));
    }

    @Test public void rubbishIsNoAnswer() throws Exception {
        HomeTestLink link = start(PLUG);
        byte[] deep = new byte[9000];
        Arrays.fill(deep, (byte) 0);
        deep[0] = (byte) (171 ^ '[');
        for (byte[] r : new byte[][]{{0, 0, 0, 3, 1, 2, 3}, {0x7f, 0, 0, 0, 1}, {-1, -1, -1, -1}, {0, 0, 0, 0}, {0, 0}, deep}) { raw = r; unreachable(link, d); }
        assertTrue(kasa.find(link, 150).isEmpty());
        tcp.close();
        unreachable(link, d);
    }

    private void refused(HomeTestLink link, HomeDevice x, HomeOrder o, String why) throws Exception {
        try { kasa.set(link, x, o); fail(); } catch (HomeBrand.Refused e) { assertEquals(why, e.getMessage()); }
    }
    private void unreachable(HomeTestLink link, HomeDevice x) {
        try { kasa.set(link, x, HomeOrder.ON); fail(); } catch (IOException e) { assertFalse(e.toString(), e instanceof HomeBrand.Refused); }
    }
}
