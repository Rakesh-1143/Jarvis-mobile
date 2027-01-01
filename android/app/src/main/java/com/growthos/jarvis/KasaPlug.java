package com.growthos.jarvis;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * TP-Link Kasa plugs, power strips, bulbs, light strips and dimmer switches, straight over the home Wi-Fi: lightly scrambled JSON on
 * port 9999, no account. Each socket of a power strip is a device of its own, "strip's id/socket's id". Newer Kasa and Tapo
 * devices want a login and don't answer here, so they are not found. Plain Java (KasaPlugTest).
 */
final class KasaPlug implements HomeBrand {
    private static final String INFO = "{\"system\":{\"get_sysinfo\":{}}}";
    private static final int WAIT = 3000;

    private final int port;
    KasaPlug() { this(9999); }
    KasaPlug(int port) { this.port = port; }

    @Override public String id() { return "kasa"; }
    @Override public String label() { return "TP-Link Kasa"; }

    @Override public List<HomeDevice> find(HomeLink link, int ms) throws IOException {
        long end = HomeWire.in(ms);
        Map<String, HomeDevice> found = new LinkedHashMap<>();
        HomeWire.shout(link, link.everyone(), port, scramble(HomeWire.bytes(INFO)), end, (said, from) -> {
            JSONObject info = info(HomeWire.json(unscramble(said)));
            String id = info == null ? "" : id(info), ip = from.getHostAddress();
            if (id.isEmpty() || found.size() >= HomeWire.MOST) return null;
            JSONArray sockets = info.optJSONArray("children");
            if (sockets == null || sockets.length() == 0) found.put(id, device(id, info.optString("alias"), lit(info), ip));
            else for (int i = 0; i < sockets.length() && i < 20; i++) {
                JSONObject c = sockets.optJSONObject(i);
                String child = c == null ? "" : HomeWire.id(c.optString("id"));
                if (!child.isEmpty()) found.put(id + "/" + child, device(id + "/" + child, c.optString("alias"), false, ip));
            }
            return null;
        });
        return new ArrayList<>(found.values());
    }

    /** A plug is a fan or a light when the owner called it that ("fan light" is a light). */
    private HomeDevice device(String id, String alias, boolean light, String ip) {
        String name = alias.startsWith("TP-LINK_") ? "" : HomeWire.name(alias), low = name.toLowerCase(Locale.ROOT); // TP-LINK_… is the name from the factory.
        boolean fan = false;
        for (String w : low.split("[^a-z]+")) fan |= w.equals("fan") || w.equals("fans");
        HomeDevice.Kind kind = low.contains("light") || low.contains("lamp") || low.contains("bulb") ? HomeDevice.Kind.LIGHT : fan ? HomeDevice.Kind.FAN : light ? HomeDevice.Kind.LIGHT : HomeDevice.Kind.PLUG;
        return new HomeDevice(id(), id, name, "", kind, ip);
    }

    @Override public void set(HomeLink link, HomeDevice d, HomeOrder order) throws IOException {
        try (Socket s = open(link, d)) {
            JSONObject info = here(s, d);
            boolean bulb = bulb(info);
            if (order.on != null) { turn(s, d, info, order.on); return; }
            if (!lit(info) || bulb && info.optInt("is_dimmable", 1) == 0) throw new Refused("that one only switches on and off");
            if (order.speed > 0) throw new Refused("that one has no speeds");
            int n = HomeWire.between(1, order.level > 0 ? order.level : level(info) + 20 * order.step, 100);
            if (bulb) { light(s, info, "{\"on_off\":1,\"brightness\":" + n + ",\"ignore_default\":1}"); return; }
            tell(s, "", "smartlife.iot.dimmer", "set_brightness", "{\"brightness\":" + n + "}");
            turn(s, d, info, true); // A dimmer that is off stays off when only its brightness is set.
        }
    }

    @Override public HomeState state(HomeLink link, HomeDevice d) throws IOException {
        try (Socket s = open(link, d)) {
            JSONObject info = here(s, d);
            if (!child(d).isEmpty()) return new HomeState(socket(info, d).optInt("state") == 1, 0, 0);
            boolean on = bulb(info) ? info.optJSONObject("light_state").optInt("on_off") == 1 : info.optInt("relay_state") == 1;
            return new HomeState(on, lit(info) ? level(info) : 0, 0);
        }
    }

    private static void turn(Socket s, HomeDevice d, JSONObject info, boolean on) throws IOException {
        if (bulb(info)) { light(s, info, "{\"on_off\":" + (on ? 1 : 0) + ",\"ignore_default\":" + (on ? 0 : 1) + "}"); return; }
        String child = child(d);
        if (!child.isEmpty()) socket(info, d);
        // Some strips say "00" and want the strip's id before it.
        if (child.length() == 1 || child.length() == 2) child = id(info) + (child.length() == 1 ? "0" : "") + child;
        tell(s, child.isEmpty() ? "" : "\"context\":{\"child_ids\":[" + JSONObject.quote(child) + "]},", "system", "set_relay_state", "{\"state\":" + (on ? 1 : 0) + "}");
    }

    /** ignore_default 0 = come on as it was last, 1 = as it says here. */
    private static void light(Socket s, JSONObject info, String to) throws IOException {
        boolean strip = info.has("length");
        tell(s, "", strip ? "smartlife.iot.lightStrip" : "smartlife.iot.smartbulb.lightingservice", strip ? "set_light_state" : "transition_light_state", to);
    }

    private static boolean bulb(JSONObject info) { return info.optJSONObject("light_state") != null; }
    /** A bulb, or a wall switch that dims. */
    private static boolean lit(JSONObject info) { return bulb(info) || info.has("relay_state") && info.has("brightness"); }

    /** Its brightness, also the one it will have when it comes on. */
    private static int level(JSONObject info) {
        JSONObject l = info.optJSONObject("light_state"), later = l == null ? null : l.optJSONObject("dft_on_state");
        return HomeWire.between(1, l == null ? info.optInt("brightness") : l.optInt("brightness", later == null ? 100 : later.optInt("brightness", 100)), 100);
    }

    private static String id(JSONObject info) { return HomeWire.id(info.optString("deviceId", info.optString("mac", info.optString("mic_mac")))); }
    private static String child(HomeDevice d) { return d.id.contains("/") ? d.id.substring(d.id.indexOf('/') + 1) : ""; }

    private static JSONObject socket(JSONObject info, HomeDevice d) throws IOException {
        JSONArray all = info.optJSONArray("children");
        for (int i = 0; all != null && i < all.length(); i++) if (all.optJSONObject(i) != null && child(d).equalsIgnoreCase(all.optJSONObject(i).optString("id"))) return all.optJSONObject(i);
        throw new IOException("that socket is not there");
    }

    private static JSONObject info(JSONObject o) {
        JSONObject system = o == null ? null : o.optJSONObject("system");
        return system == null ? null : system.optJSONObject("get_sysinfo");
    }

    private Socket open(HomeLink link, HomeDevice d) throws IOException { return link.tcp(new InetSocketAddress(HomeWire.ip(d.address), port), WAIT); }

    /** What is there, once it is sure that it is still the same device: the router may have given its address to another one. */
    private static JSONObject here(Socket s, HomeDevice d) throws IOException {
        JSONObject info = info(talk(s, INFO));
        if (info == null) throw new IOException("the answer made no sense");
        if (!id(info).equalsIgnoreCase(d.id.contains("/") ? d.id.substring(0, d.id.indexOf('/')) : d.id)) throw new IOException("another device answers there now");
        return info;
    }

    private static void tell(Socket s, String context, String module, String order, String with) throws IOException {
        JSONObject o = talk(s, "{" + context + "\"" + module + "\":{\"" + order + "\":" + with + "}}"), m = o.optJSONObject(module), r = m == null ? null : m.optJSONObject(order);
        if ((r != null ? r : m != null ? m : o).optInt("err_code") != 0) throw new Refused("it said no");
        if (r == null) throw new IOException("the answer made no sense");
    }

    /** One question and its answer: four bytes with the length, then the scrambled text. */
    private static JSONObject talk(Socket s, String ask) throws IOException {
        byte[] out = scramble(HomeWire.bytes(ask));
        s.getOutputStream().write(ByteBuffer.allocate(4 + out.length).putInt(out.length).put(out).array());
        s.getOutputStream().flush();
        long end = HomeWire.in(WAIT);
        int length = ByteBuffer.wrap(HomeWire.read(s.getInputStream(), 4, end)).getInt();
        if (length < 2 || length > HomeWire.REPLY) throw new IOException("the answer made no sense");
        JSONObject o = HomeWire.json(unscramble(HomeWire.read(s.getInputStream(), length, end)));
        if (o == null) throw new IOException("the answer made no sense");
        return o;
    }

    /** Each byte is mixed with the scrambled one before it; the first with 171. */
    static byte[] scramble(byte[] b) {
        byte[] out = new byte[b.length];
        for (int i = 0, key = 171; i < b.length; i++) out[i] = (byte) (key ^= b[i]);
        return out;
    }

    static byte[] unscramble(byte[] b) {
        byte[] out = new byte[b.length];
        for (int i = 0, key = 171; i < b.length; key = b[i++]) out[i] = (byte) (key ^ b[i]);
        return out;
    }
}
