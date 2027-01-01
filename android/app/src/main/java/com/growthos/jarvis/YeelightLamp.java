package com.growthos.jarvis;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Xiaomi Yeelight lamps, straight over the home Wi-Fi: a search that every lamp hears, then lines of JSON to the port it names, no
 * account. Only lamps with "LAN Control" switched on in the Yeelight app answer. Plain Java (YeelightLampTest).
 */
final class YeelightLamp implements HomeBrand {
    private static final int WAIT = 3000, USUAL_PORT = 55443;

    private final String group;
    private final int port;
    YeelightLamp() { this("239.255.255.250", 1982); }
    YeelightLamp(String group, int port) { this.group = group; this.port = port; }

    @Override public String id() { return "yeelight"; }
    @Override public String label() { return "Xiaomi Yeelight"; }

    @Override public List<HomeDevice> find(HomeLink link, int ms) throws IOException {
        long end = HomeWire.in(ms);
        Map<String, HomeDevice> found = new LinkedHashMap<>();
        if (link.everyone().isEmpty()) return new ArrayList<>(); // Not on Wi-Fi.
        byte[] search = HomeWire.bytes("M-SEARCH * HTTP/1.1\r\nHOST: " + group + ":" + port + "\r\nMAN: \"ssdp:discover\"\r\nST: wifi_bulb\r\n\r\n");
        HomeWire.shout(link, Collections.singletonList(InetAddress.getByName(group)), port, search, end, (said, from) -> {
            HomeDevice d = device(HomeWire.text(said), from.getHostAddress());
            if (d != null && found.size() < HomeWire.MOST) found.put(d.id, d);
            return null;
        });
        return new ArrayList<>(found.values());
    }

    /** From its answer: lines like "Location: yeelight://192.168.1.5:55443". Only the port is taken from there, the address is the sender's. */
    private HomeDevice device(String said, String ip) {
        String id = "", name = "";
        int at = 0;
        if (!said.startsWith("HTTP/1.1 200")) return null;
        for (String line : said.split("\r?\n")) {
            int colon = line.indexOf(':');
            if (colon < 0) continue;
            String value = line.substring(colon + 1).trim();
            switch (line.substring(0, colon).trim().toLowerCase(Locale.ROOT)) {
                case "id": id = HomeWire.id(value); break;
                case "name": name = HomeWire.name(plain(value)); break;
                case "location": if (value.startsWith("yeelight://")) at = port(value.substring(value.lastIndexOf(':') + 1)); break;
                default: break;
            }
        }
        return id.isEmpty() || at == 0 ? null : new HomeDevice(id(), id, name, "", HomeDevice.Kind.LIGHT, ip + ":" + at);
    }

    private static int port(String s) {
        try { int n = Integer.parseInt(s); return n > 0 && n < 65536 ? n : USUAL_PORT; } catch (NumberFormatException e) { return USUAL_PORT; }
    }

    /** The name as the owner wrote it: some models send it as base64, and a name in plain letters hardly ever makes sense as that. */
    static String plain(String s) {
        if (s.length() % 4 != 0 || s.length() < 8 && !s.endsWith("=")) return s;
        String t;
        try { t = HomeWire.text(Base64.getDecoder().decode(s)); } catch (IllegalArgumentException e) { return s; }
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c == '\uFFFD' || c < 0x300 && !Character.isLetterOrDigit(c) && " -_'.()&".indexOf(c) < 0) return s;
        }
        return t;
    }

    @Override public void set(HomeLink link, HomeDevice d, HomeOrder order) throws IOException {
        if (order.speed > 0) throw new Refused("that one has no speeds");
        try (Socket s = open(link, d)) {
            InputStream in = new BufferedInputStream(s.getInputStream());
            int n = order.level;
            if (order.step != 0) n = HomeWire.between(1, now(s, in).level, 100) + 20 * order.step;
            ask(s, in, 2, "set_power", "\"" + (Boolean.FALSE.equals(order.on) ? "off" : "on") + "\",\"smooth\",300");
            if (order.on == null) ask(s, in, 3, "set_bright", HomeWire.between(1, n, 100) + ",\"smooth\",300"); // Only a lamp that is on takes this.
        }
    }

    @Override public HomeState state(HomeLink link, HomeDevice d) throws IOException {
        try (Socket s = open(link, d)) { return now(s, new BufferedInputStream(s.getInputStream())); }
    }

    private static HomeState now(Socket s, InputStream in) throws IOException {
        JSONArray r = ask(s, in, 1, "get_prop", "\"power\",\"bright\"");
        String power = r.optString(0);
        if (!power.equals("on") && !power.equals("off")) throw new IOException("the answer made no sense");
        return new HomeState(power.equals("on"), HomeWire.between(0, r.optInt(1), 100), 0);
    }

    private static Socket open(HomeLink link, HomeDevice d) throws IOException {
        int at = d.address.contains(":") ? port(d.address.substring(d.address.indexOf(':') + 1)) : USUAL_PORT;
        return link.tcp(new InetSocketAddress(HomeWire.ip(d.address), at), WAIT);
    }

    /** The "result" of the answer to that question. In between, a lamp also tells its news ("props"); those lines have no id and are skipped. */
    private static JSONArray ask(Socket s, InputStream in, int id, String method, String with) throws IOException {
        s.getOutputStream().write(HomeWire.bytes("{\"id\":" + id + ",\"method\":\"" + method + "\",\"params\":[" + with + "]}\r\n"));
        s.getOutputStream().flush();
        long end = HomeWire.in(WAIT);
        ByteArrayOutputStream line = new ByteArrayOutputStream();
        for (int n = 0; n < HomeWire.REPLY; n++) {
            byte[] b = HomeWire.read(in, 1, end);
            if (b[0] != '\n') { line.write(b[0]); continue; }
            JSONObject o = HomeWire.json(line.toByteArray());
            line.reset();
            if (o == null || o.optInt("id", -1) != id) continue;
            if (o.has("error")) throw new Refused(String.valueOf(o.opt("error")).contains("quota") ? "it got too many orders, so give it a minute" : "it said no");
            if (o.optJSONArray("result") != null) return o.optJSONArray("result");
            throw new IOException("the answer made no sense");
        }
        throw new IOException("the answer was too long");
    }
}
