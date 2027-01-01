package com.growthos.jarvis;

import static org.junit.Assert.*;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** Yeelight against a pretend lamp that talks as the published protocol says. */
public class YeelightLampTest {
    private final List<String> got = new CopyOnWriteArrayList<>();
    private volatile String power = "off", bright = "50", fixed, search, name = "";
    private volatile int lose;
    private ServerSocket tcp;
    private DatagramSocket udp;
    private YeelightLamp yee;
    private HomeTestLink link;
    private HomeDevice d;

    @Before public void start() throws Exception {
        tcp = new ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"));
        Thread t = new Thread(() -> {
            while (!tcp.isClosed()) try (Socket s = tcp.accept()) {
                BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                for (String line; (line = in.readLine()) != null; ) { s.getOutputStream().write(answer(line).getBytes(StandardCharsets.UTF_8)); s.getOutputStream().flush(); }
            } catch (Exception e) { /* The app hung up, or the test is over. */ }
        });
        t.setDaemon(true);
        t.start();
        udp = HomeTestLink.answer("127.0.0.1", 0, b -> {
            search = new String(b, StandardCharsets.UTF_8);
            if (lose-- > 0) return new byte[0][];
            String say = "HTTP/1.1 200 OK\r\nCache-Control: max-age=3600\r\nDate: \r\nExt: \r\nLocation: yeelight://10.9.8.7:" + tcp.getLocalPort() + "\r\nServer: POSIX UPnP/1.0 YGLC/1\r\nid: 0x000000000015243f\r\nmodel: color\r\nfw_ver: 18\r\nsupport: get_prop set_default set_power toggle set_bright\r\npower: on\r\nbright: 100\r\ncolor_mode: 2\r\nname: " + name + "\r\n\r\n";
            return new byte[][]{"garbage".getBytes(StandardCharsets.UTF_8), "HTTP/1.1 200 OK\r\nLocation: http://127.0.0.1:80/tv.xml\r\nid: 7\r\n\r\n".getBytes(StandardCharsets.UTF_8), new byte[9000], say.getBytes(StandardCharsets.UTF_8)};
        });
        yee = new YeelightLamp("127.0.0.1", udp.getLocalPort());
        link = new HomeTestLink("127.0.0.1");
        d = new HomeDevice("yeelight", "0x000000000015243f", "", "", HomeDevice.Kind.LIGHT, "127.0.0.1:" + tcp.getLocalPort());
    }
    @After public void stop() throws Exception { tcp.close(); udp.close(); }

    private String answer(String line) throws Exception {
        got.add(line);
        if (fixed != null) return fixed;
        JSONObject o = new JSONObject(line);
        int id = o.getInt("id");
        JSONArray p = o.getJSONArray("params");
        switch (o.getString("method")) {
            case "get_prop": return "{\"id\":" + id + ",\"result\":[\"" + power + "\",\"" + bright + "\"]}\r\n";
            case "set_power": power = p.getString(0); break;
            case "set_bright":
                if (power.equals("off")) return "{\"id\":" + id + ",\"error\":{\"code\":-5000,\"message\":\"general error\"}}\r\n";
                bright = "" + p.getInt(0); break;
            default: return "{\"id\":" + id + ",\"error\":{\"code\":-1,\"message\":\"unsupported method\"}}\r\n";
        }
        // The news may come before the answer.
        return "{\"method\":\"props\",\"params\":{\"power\":\"" + power + "\"}}\r\nrubbish\r\n{\"id\":" + id + ",\"result\":[\"ok\"]}\r\n";
    }

    @Test public void findsALampThoughTheFirstIsLost() throws Exception {
        lose = 1;
        long t = System.nanoTime();
        List<HomeDevice> all = yee.find(link, 700);
        assertTrue((System.nanoTime() - t) / 1_000_000 < 850);
        assertEquals(1, all.size());
        HomeDevice x = all.get(0);
        assertEquals("0x000000000015243f", x.id); assertEquals("", x.name); assertEquals(HomeDevice.Kind.LIGHT, x.kind);
        assertEquals("the sender's address, not the one it claims", "127.0.0.1:" + tcp.getLocalPort(), x.address);
        assertEquals("M-SEARCH * HTTP/1.1\r\nHOST: 127.0.0.1:" + udp.getLocalPort() + "\r\nMAN: \"ssdp:discover\"\r\nST: wifi_bulb\r\n\r\n", search);
        assertTrue(yee.find(new HomeTestLink(), 200).isEmpty());
    }

    @Test public void readsItsName() throws Exception {
        name = "QmVkIGxhbXA="; // "Bed lamp"
        assertEquals("Bed lamp", yee.find(link, 100).get(0).name);
        for (String s : new String[]{"", "Hall", "Kitchen1", "bedroom1", "Study lamp", "lamp==="}) assertEquals(s, YeelightLamp.plain(s));
        assertEquals("\u0c32\u0c48\u0c1f\u0c41", YeelightLamp.plain("4LCy4LGI4LCf4LGB"));
    }

    @Test public void switchesAndDims() throws Exception {
        yee.set(link, d, HomeOrder.ON);
        JSONObject o = new JSONObject(got.get(0));
        assertEquals("set_power", o.getString("method")); assertEquals("[\"on\",\"smooth\",300]", o.getJSONArray("params").toString());
        assertTrue(yee.state(link, d).on); assertEquals(50, yee.state(link, d).level);
        yee.set(link, d, HomeOrder.OFF); assertFalse(yee.state(link, d).on);
        yee.set(link, d, HomeOrder.level(40)); // Comes on first: it takes no brightness while it is off.
        assertEquals("on", power); assertEquals("40", bright);
        yee.set(link, d, HomeOrder.UP); assertEquals("60", bright);
        yee.set(link, d, HomeOrder.DOWN); yee.set(link, d, HomeOrder.DOWN); assertEquals("20", bright);
        yee.set(link, d, HomeOrder.DOWN); assertEquals("1", bright);
        yee.set(link, d, HomeOrder.level(90)); yee.set(link, d, HomeOrder.UP); assertEquals("100", bright);
    }

    @Test public void saysNo() throws Exception {
        refused("it said no", HomeOrder.OFF, "{\"id\":2,\"error\":{\"code\":-1,\"message\":\"unsupported method\"}}\r\n");
        refused("it got too many orders, so give it a minute", HomeOrder.ON, "{\"id\":2,\"error\":{\"code\":-1,\"message\":\"client quota exceeded\"}}\r\n");
        refused("that one has no speeds", HomeOrder.speed(2), null);
    }
    private void refused(String why, HomeOrder o, String answer) throws Exception {
        fixed = answer;
        try { yee.set(link, d, o); fail(); } catch (HomeBrand.Refused e) { assertEquals(why, e.getMessage()); }
    }

    @Test public void rubbishIsNoAnswer() throws Exception {
        char[] big = new char[70000];
        Arrays.fill(big, '[');
        for (String s : new String[]{"rubbish\r\n", "{\"id\":2}\r\n", "{\"id\":9,\"result\":[\"ok\"]}\r\n", "{\"id\":2,\"result\":", new String(big), new String(big, 0, 60000) + "\r\n"}) { fixed = s; unreachable(HomeOrder.ON); }
        fixed = "{\"id\":1,\"result\":[\"\",\"\"]}\r\n";
        unreachable(HomeOrder.UP);
        tcp.close();
        unreachable(HomeOrder.ON);
    }
    private void unreachable(HomeOrder o) {
        try { yee.set(link, d, o); fail(); } catch (IOException e) { assertFalse(e.toString(), e instanceof HomeBrand.Refused); }
    }
}
