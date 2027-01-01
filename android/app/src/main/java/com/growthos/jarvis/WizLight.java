package com.growthos.jarvis;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.json.JSONObject;

/**
 * Philips WiZ lights, plugs and ceiling fans, straight over the home Wi-Fi: short JSON datagrams to port 38899, no account. Before
 * an order it asks who is there, because the router may have given the address to another WiZ light since. Of a fan with a light
 * in it, only the fan is switched. Plain Java (WizLightTest).
 */
final class WizLight implements HomeBrand {
    /** "register":false = send us no news later; the phone's address in it is then not used, so a made-up one goes out. */
    private static final byte[] WHO = HomeWire.bytes("{\"method\":\"registration\",\"params\":{\"phoneMac\":\"AAAAAAAAAAAA\",\"register\":false,\"phoneIp\":\"1.2.3.4\",\"id\":\"1\"}}");
    private static final byte[] WHAT = HomeWire.bytes("{\"method\":\"getSystemConfig\",\"params\":{}}");
    /** How long each try waits for the answer, in milliseconds. */
    private static final int[] WAITS = {400, 1000, 1500};
    private static final int SPEEDS = 6;

    private final int port;
    WizLight() { this(38899); }
    WizLight(int port) { this.port = port; }

    @Override public String id() { return "wiz"; }
    @Override public String label() { return "Philips WiZ"; }

    @Override public List<HomeDevice> find(HomeLink link, int ms) throws IOException {
        long end = HomeWire.in(ms);
        Map<String, HomeDevice> found = new LinkedHashMap<>();
        HomeWire.shout(link, link.everyone(), port, WHO, end, (said, from) -> {
            JSONObject o = HomeWire.json(said), r = o == null ? null : o.optJSONObject("result");
            String mac = r == null ? "" : HomeWire.id(r.optString("mac")).toLowerCase(Locale.ROOT);
            if (mac.isEmpty() || found.size() >= HomeWire.MOST && !found.containsKey(mac)) return null;
            boolean config = "getSystemConfig".equals(o.optString("method"));
            HomeDevice before = found.get(mac);
            if (config || before == null) found.put(mac, new HomeDevice(id(), mac, "", "", config ? kind(r.optString("moduleName")) : HomeDevice.Kind.OTHER, from.getHostAddress()));
            return !config && (before == null || before.kind == HomeDevice.Kind.OTHER) ? WHAT : null;
        });
        List<HomeDevice> out = new ArrayList<>();
        // One that never said what it is, is most likely a light.
        for (HomeDevice d : found.values()) out.add(d.kind != HomeDevice.Kind.OTHER ? d : new HomeDevice(d.brand, d.id, "", "", HomeDevice.Kind.LIGHT, d.address));
        return out;
    }

    /** From "ESP01_SHRGB_03", "ESP10_SOCKET_06", "ESP03_FANDIMS_31"; DDTW is a fan with a white light. */
    static HomeDevice.Kind kind(String module) {
        String m = module.toUpperCase(Locale.ROOT);
        return m.contains("FAN") || m.contains("DDTW") ? HomeDevice.Kind.FAN : m.contains("SOCKET") ? HomeDevice.Kind.PLUG : HomeDevice.Kind.LIGHT;
    }

    @Override public void set(HomeLink link, HomeDevice d, HomeOrder order) throws IOException {
        boolean fan = d.kind == HomeDevice.Kind.FAN;
        if (order.on == null && d.kind == HomeDevice.Kind.PLUG) throw new Refused("that one only switches on and off");
        if (order.speed > 0 && !fan) throw new Refused("that one has no speeds");
        JSONObject now = now(link, d);
        String to;
        if (order.on != null) to = fan ? "\"fanState\":" + (order.on ? 1 : 0) : "\"state\":" + order.on;
        else if (fan) {
            int most = speeds(link, d), n = order.speed > 0 ? order.speed : order.level > 0 ? (order.level * most + 99) / 100 : HomeWire.between(1, now.optInt("fanSpeed", 1), most) + order.step;
            to = "\"fanState\":1,\"fanSpeed\":" + HomeWire.between(1, n, most);
        } else {
            int n = order.level > 0 ? order.level : HomeWire.between(10, now.optInt("dimming", 100), 100) + 20 * order.step;
            to = "\"state\":true,\"dimming\":" + HomeWire.between(10, n, 100); // It can't be dimmer than 10.
        }
        if (!ask(link, d, "setPilot", to).optBoolean("success", true)) throw new Refused("it said no");
    }

    @Override public HomeState state(HomeLink link, HomeDevice d) throws IOException {
        JSONObject now = now(link, d);
        if (d.kind == HomeDevice.Kind.FAN) return new HomeState(now.optInt("fanState") == 1, 0, HomeWire.between(0, now.optInt("fanSpeed"), SPEEDS));
        return new HomeState(now.optBoolean("state"), d.kind == HomeDevice.Kind.PLUG ? 0 : HomeWire.between(0, now.optInt("dimming"), 100), 0);
    }

    /** How it is now, once it is sure that the same device still answers there. */
    private JSONObject now(HomeLink link, HomeDevice d) throws IOException {
        JSONObject r = ask(link, d, "getPilot", "");
        if (!r.optString("mac", d.id).equalsIgnoreCase(d.id)) throw new IOException("another device answers there now");
        if (!r.has(d.kind == HomeDevice.Kind.FAN ? "fanState" : "state")) throw new IOException("the answer made no sense");
        return r;
    }

    /** How many speeds this fan has. Older ones don't know the question. */
    private int speeds(HomeLink link, HomeDevice d) throws IOException {
        try {
            int n = ask(link, d, "getModelConfig", "").optInt("fanSpeed");
            return n > 0 && n < 100 ? n : SPEEDS;
        } catch (Refused e) { return SPEEDS; }
    }

    /** The "result" of its answer. Asks again when none comes. */
    private JSONObject ask(HomeLink link, HomeDevice d, String method, String params) throws IOException {
        InetAddress to = HomeWire.ip(d.address);
        byte[] out = HomeWire.bytes("{\"method\":\"" + method + "\",\"params\":{" + params + "}}");
        try (DatagramSocket s = link.udp()) {
            for (int wait : WAITS) {
                s.send(new DatagramPacket(out, out.length, to, port));
                long end = HomeWire.in(wait);
                for (DatagramPacket p; (p = HomeWire.hear(s, end)) != null; ) {
                    JSONObject o = to.equals(p.getAddress()) ? HomeWire.json(HomeWire.said(p)) : null;
                    if (o == null || !method.equals(o.optString("method", o.has("error") ? method : ""))) continue;
                    if (o.has("error")) throw new Refused("it said no");
                    if (o.optJSONObject("result") != null) return o.optJSONObject("result");
                }
            }
        }
        throw new IOException("no answer");
    }
}
