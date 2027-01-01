package com.growthos.jarvis;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * The owner's own Home Assistant, through its REST API (developers.home-assistant.io/docs/api/rest), with the address and the
 * long-lived access token the owner saved. It knows lights, fans and switches of nearly every make. It says "done" even for a thing
 * it can't reach, so each order looks first how the thing is. Plain Java (HomeAssistantTest).
 */
final class HomeAssistant implements HomeBrand {
    /** One step brighter or dimmer, in percent. */
    private static final int STEP = 20;
    private static final Pattern ENTITY = Pattern.compile("(light|fan|switch)\\.[a-z0-9_]{1,200}");
    private static final Pattern LAMP = Pattern.compile("(?i).*(?:light|lamp|bulb)s?\\b.*"), FAN = Pattern.compile("(?i).*\\bfans?\\b.*");
    private static final Pattern TYPED = Pattern.compile("(?:(https?)://)?(\\[[0-9a-f:.]+\\]|[a-z0-9](?:[a-z0-9._-]*[a-z0-9])?)(?::(\\d{1,5}))?(?:[/?#]\\S*)?");
    private static final Pattern QUAD = Pattern.compile("(?:(?:25[0-5]|2[0-4]\\d|1?\\d?\\d)(?:\\.(?!$)|$)){4}");

    private final HomeHttp http;
    HomeAssistant() { this(new HomeHttp()); }
    HomeAssistant(HomeHttp http) { this.http = http; }

    @Override public String id() { return "ha"; }
    @Override public String label() { return "Home Assistant"; }

    /**
     * What the owner typed as a full address ("192.168.1.5" is "http://192.168.1.5:8123"), or null when it isn't one. Without "http"
     * or "https" in front, a name on the internet gets https; one in the home gets http and Home Assistant's usual port.
     */
    static String address(String typed) {
        Matcher m = TYPED.matcher(typed == null ? "" : typed.trim().toLowerCase(Locale.ROOT));
        if (!m.matches()) return null;
        String host = m.group(2);
        boolean ip = host.startsWith("[") || QUAD.matcher(host).matches();
        if (host.length() > 253 || host.contains("..") || !ip && !host.matches(".*[a-z].*")) return null;
        if (m.group(3) != null && (Integer.parseInt(m.group(3)) < 1 || Integer.parseInt(m.group(3)) > 65535)) return null;
        boolean home = ip || !host.contains(".") || host.matches(".*\\.(?:local|lan|home|internal|localdomain|home\\.arpa|fritz\\.box)");
        String how = m.group(1) != null ? m.group(1) : home ? "http" : "https";
        return how + "://" + host + (m.group(3) != null ? ":" + Integer.parseInt(m.group(3)) : how.equals("http") ? ":8123" : "");
    }

    @Override public List<HomeDevice> find(HomeLink link, int ms) throws IOException {
        List<HomeDevice> out = new ArrayList<>();
        if (!ready(link)) return out;
        JSONArray all = ask(link, "GET", "/api/states", null, ms).list();
        for (int i = 0; i < all.length() && out.size() < 500; i++) {
            JSONObject o = all.optJSONObject(i);
            Matcher m = ENTITY.matcher(o == null ? "" : o.optString("entity_id"));
            if (!m.matches()) continue;
            JSONObject a = attributes(o);
            String id = m.group(), name = HomeHttp.clean(a.optString("friendly_name"));
            if (name.isEmpty()) name = HomeHttp.clean(id.substring(id.indexOf('.') + 1).replace('_', ' '));
            out.add(new HomeDevice(id(), id, name, "", kind(m.group(1), name + " " + HomeHttp.clean(a.optString("device_class"))), ""));
        }
        return out;
    }

    private static HomeDevice.Kind kind(String domain, String words) {
        if (domain.equals("light") || domain.equals("switch") && LAMP.matcher(words).matches()) return HomeDevice.Kind.LIGHT;
        return domain.equals("fan") || FAN.matcher(words).matches() ? HomeDevice.Kind.FAN : HomeDevice.Kind.PLUG;
    }

    @Override public void set(HomeLink link, HomeDevice d, HomeOrder order) throws IOException {
        JSONObject now = now(link, d);
        String domain = d.id.substring(0, d.id.indexOf('.')), service = Boolean.FALSE.equals(order.on) ? "turn_off" : "turn_on";
        try {
            JSONObject body = new JSONObject().put("entity_id", d.id);
            if (order.on == null) {
                if (domain.equals("switch")) throw new Refused("that one can only be switched on or off");
                service = domain.equals("light") ? light(attributes(now), order, body) : fan(attributes(now), order, body);
            }
            ask(link, "POST", "/api/services/" + domain + "/" + service, body.toString(), HomeHttp.READ_MS);
        } catch (JSONException e) { throw new IOException("the order couldn't be written"); }
    }

    private static String light(JSONObject a, HomeOrder order, JSONObject body) throws IOException, JSONException {
        JSONArray modes = a.optJSONArray("supported_color_modes");
        if (order.speed > 0) throw new Refused("a light has no speed");
        // It would be switched on and nothing more.
        if (modes != null && modes.length() == 1 && modes.optString(0).equals("onoff")) throw new Refused("that light can't be dimmed");
        int is = percent(a);
        if (order.level > 0) body.put("brightness_pct", order.level);
        else if (order.step < 0 && is > 0 && is <= STEP) body.put("brightness_pct", 1); // dimmer, but never dark
        else body.put("brightness_step_pct", order.step * STEP);
        return "turn_on";
    }

    private static String fan(JSONObject a, HomeOrder order, JSONObject body) throws IOException, JSONException {
        double step = step(a);
        if (order.step != 0) {
            int is = a.optInt("percentage");
            if (order.step < 0 && is > 0 && is <= step + 0.5) throw new Refused("it's already at its slowest"); // one less would be off
            if (step != a.optDouble("percentage_step", 0)) body.put("percentage_step", (int) step);
            return order.step > 0 ? "increase_speed" : "decrease_speed";
        }
        // Rounded down, as Home Assistant counts them: 17 would already be the second of six speeds.
        body.put("percentage", order.level > 0 ? order.level : (int) Math.min(100, order.speed * step + 0.001));
        return "set_percentage";
    }

    /** How much one speed of this fan is, in percent. A fan that can be set to every percent gets six speeds like the others. */
    private static double step(JSONObject a) {
        double s = a.optDouble("percentage_step", 0);
        return s >= 10 && s <= 100 ? s : 100 / 6.0;
    }

    /** A light's brightness in percent, 0 = off or it has none. */
    private static int percent(JSONObject a) {
        double b = a.optDouble("brightness", 0);
        return b > 0 ? (int) Math.max(1, Math.min(100, Math.round(b * 100 / 255))) : 0;
    }

    @Override public HomeState state(HomeLink link, HomeDevice d) throws IOException {
        JSONObject now = now(link, d), a = attributes(now);
        if (now.optString("state").equals("unknown")) throw new Refused("Home Assistant doesn't know how that one is");
        if (!now.optString("state").equals("on")) return new HomeState(false, 0, 0);
        if (!d.id.startsWith("fan.")) return new HomeState(true, percent(a), 0);
        int is = Math.max(0, Math.min(100, a.optInt("percentage")));
        return new HomeState(true, is, is == 0 ? 0 : (int) Math.max(1, Math.min(6, Math.ceil(is / step(a) - 0.05))));
    }

    /** The thing as Home Assistant has it now; throws when it is gone or can't be reached. */
    private JSONObject now(HomeLink link, HomeDevice d) throws IOException {
        if (!ready(link)) throw new Refused("Home Assistant's address or token is missing");
        if (!ENTITY.matcher(d.id).matches()) throw new Refused("Home Assistant doesn't have that one");
        JSONObject o = ask(link, "GET", "/api/states/" + d.id, null, HomeHttp.READ_MS).object();
        if (o.optString("state").equals("unavailable")) throw new Refused("Home Assistant can't reach that one now");
        return o;
    }

    private static JSONObject attributes(JSONObject o) { JSONObject a = o.optJSONObject("attributes"); return a == null ? new JSONObject() : a; }

    private static String token(HomeLink link) throws IOException { return HomeHttp.key(link.secret("ha.token"), "Home Assistant's token"); }
    private static boolean ready(HomeLink link) throws IOException { String u = link.secret("ha.url"); return u != null && !u.trim().isEmpty() && !token(link).isEmpty(); }

    private HomeHttp.Reply ask(HomeLink link, String method, String path, String body, int ms) throws IOException {
        String at = address(link.secret("ha.url"));
        if (at == null) throw new Refused("Home Assistant's address isn't right");
        HomeHttp.Reply r = http.ask(link, method, at + path, body, ms, "Authorization", "Bearer " + token(link));
        if (r.code == 200 || r.code == 201) return r;
        if (r.code == 401 || r.code == 403) throw new Refused("Home Assistant didn't accept the token");
        if (r.code == 400) throw new Refused("Home Assistant says that one can't do that");
        if (r.code == 404) throw new Refused(path.equals("/api/states") ? "that address isn't Home Assistant" : "Home Assistant doesn't have that one");
        if (r.code >= 300 && r.code < 400) throw new Refused("Home Assistant's address leads to another one, so save that one instead");
        throw new IOException("Home Assistant answered " + r.code);
    }
}
