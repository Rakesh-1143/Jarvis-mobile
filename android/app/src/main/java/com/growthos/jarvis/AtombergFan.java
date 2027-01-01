package com.growthos.jarvis;

import java.io.IOException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Atomberg's smart fans (India), through Atomberg's own "Home Public API" on the internet (developer.atomberg-iot.com, version 2).
 * The owner switches on Developer Mode in the Atomberg Home app, which gives a key and a refresh token; the refresh token buys a
 * day's access token. That one is kept in memory only. Atomberg allows 100 requests a day and 5 a second, and failed ones count
 * too, so an order is one request and nothing is asked again except after an access token that ran out. "Yes" from Atomberg means
 * it sent the order to the fan. Plain Java (AtombergFanTest).
 */
final class AtombergFan implements HomeBrand {
    /** Atomberg's tokens last 24 hours. */
    private static final long GOOD_FOR_MS = 23 * 3600_000L;

    private static final class Access {
        final String refresh, token; final long until;
        Access(String refresh, String token, long until) { this.refresh = refresh; this.token = token; this.until = until; }
    }
    private static volatile Access access;

    private final HomeHttp http;
    private final String base;
    AtombergFan() { this(new HomeHttp(), "https://api.developer.atomberg-iot.com/v2"); }
    AtombergFan(HomeHttp http, String base) { this.http = http; this.base = base; }

    /** The next order gets a new access token. */
    static void forget() { access = null; }

    @Override public String id() { return "atomberg"; }
    @Override public String label() { return "Atomberg"; }

    @Override public List<HomeDevice> find(HomeLink link, int ms) throws IOException {
        List<HomeDevice> out = new ArrayList<>();
        if (!ready(link)) return out;
        JSONArray all = list(ask(link, "GET", "/get_list_of_devices", null, ms), "devices_list");
        for (int i = 0; i < all.length() && out.size() < 200; i++) {
            JSONObject d = all.optJSONObject(i);
            // The same list holds Atomberg's water purifiers and door locks.
            if (d == null || !d.optString("device_type", "fan").equals("fan") || !d.optString("device_id").matches("[\\w:-]{1,64}")) continue;
            String name = HomeHttp.clean(d.optString("name"));
            out.add(new HomeDevice(id(), d.optString("device_id"), name.isEmpty() ? "Atomberg fan" : name, HomeHttp.clean(d.optString("room")), HomeDevice.Kind.FAN, ""));
        }
        return out;
    }

    @Override public void set(HomeLink link, HomeDevice d, HomeOrder order) throws IOException {
        need(link);
        try {
            JSONObject what = new JSONObject();
            if (order.on != null) what.put("power", order.on.booleanValue());
            else if (order.step != 0) what.put("speedDelta", order.step);
            // With "power", so it also works on a fan that is off: Atomberg doesn't say what a speed alone does then.
            else what.put("power", true).put("speed", order.speed > 0 ? order.speed : Math.max(1, Math.round(order.level * 6 / 100f)));
            ask(link, "POST", "/send_command", new JSONObject().put("device_id", d.id).put("command", what).toString(), HomeHttp.READ_MS);
        } catch (JSONException e) { throw new IOException("the order couldn't be written"); }
    }

    @Override public HomeState state(HomeLink link, HomeDevice d) throws IOException {
        need(link);
        JSONArray all = list(ask(link, "GET", "/get_device_state?device_id=" + URLEncoder.encode(d.id, "UTF-8"), null, HomeHttp.READ_MS), "device_state");
        for (int i = 0; i < all.length(); i++) {
            JSONObject s = all.optJSONObject(i);
            if (s == null || !s.optString("device_id").equalsIgnoreCase(d.id)) continue;
            if (!s.optBoolean("is_online", true)) throw new Refused("that fan is offline, so check its wall switch and the Wi-Fi");
            if (!s.optBoolean("power")) return new HomeState(false, 0, 0);
            int speed = Math.max(0, Math.min(6, s.optInt("last_recorded_speed")));
            return new HomeState(true, Math.round(speed * 100 / 6f), speed);
        }
        throw new Refused("Atomberg doesn't know how that fan is");
    }

    private static boolean ready(HomeLink link) throws IOException { return !key(link).isEmpty() && !refresh(link).isEmpty(); }
    private static void need(HomeLink link) throws IOException { if (!ready(link)) throw new Refused("Atomberg's key is missing"); }
    private static String key(HomeLink link) throws IOException { return HomeHttp.key(link.secret("atomberg.key"), "Atomberg's key"); }
    private static String refresh(HomeLink link) throws IOException { return HomeHttp.key(link.secret("atomberg.refresh"), "Atomberg's refresh token"); }

    /** One request, and once more with a new access token when Atomberg no longer takes the one we had. Gives the answer's "message". */
    private JSONObject ask(HomeLink link, String method, String path, String body, int ms) throws IOException {
        Access had = access;
        String token = token(link, null, ms);
        HomeHttp.Reply r = send(link, method, path, body, token, ms);
        // Only for one from before: when Atomberg refuses a token it just gave, the key is wrong, and another try only costs requests.
        if (r.code == 401 && had != null && had.token.equals(token)) r = send(link, method, path, body, token(link, token, ms), ms);
        if (r.code == 401) forget();
        return message(r);
    }

    private HomeHttp.Reply send(HomeLink link, String method, String path, String body, String bearer, int ms) throws IOException {
        return http.ask(link, method, base + path, body, ms, "x-api-key", key(link), "Authorization", "Bearer " + bearer);
    }

    /** The day's access token. bad = one that was just refused. One at a time, so two orders together don't both buy one. */
    private String token(HomeLink link, String bad, int ms) throws IOException {
        String refresh = refresh(link);
        synchronized (AtombergFan.class) {
            Access a = access;
            if (a != null && a.refresh.equals(refresh) && !a.token.equals(bad) && System.currentTimeMillis() < a.until) return a.token;
            access = null;
            String token = message(send(link, "GET", "/get_access_token", null, refresh, ms)).optString("access_token");
            if (!token.matches("[\\x21-\\x7e]{1,8192}")) throw new IOException("Atomberg's answer made no sense");
            access = new Access(refresh, token, System.currentTimeMillis() + GOOD_FOR_MS);
            return token;
        }
    }

    /** What the answer holds, or why there is none. Atomberg's own words are never passed on. */
    private static JSONObject message(HomeHttp.Reply r) throws IOException {
        switch (r.code) {
            case 200: break;
            case 400: case 501: throw new Refused("that fan can't do that");
            case 401: throw new Refused("Atomberg didn't accept the key");
            case 403: throw new Refused("Atomberg says Developer Mode is off in its app");
            case 404: throw new Refused("that fan isn't on this Atomberg account");
            case 429: throw new Refused("Atomberg takes no more requests now, it allows 100 a day");
            case 503: throw new Refused("that fan is offline, so check its wall switch and the Wi-Fi");
            default: throw new IOException("Atomberg answered " + r.code);
        }
        JSONObject o = r.object();
        if (!o.optString("status").equalsIgnoreCase("Success")) throw new Refused("Atomberg said no");
        JSONObject m = o.optJSONObject("message"); // plain words after an order
        return m == null ? new JSONObject() : m;
    }

    private static JSONArray list(JSONObject message, String name) throws IOException {
        JSONArray a = message.optJSONArray(name);
        if (a == null) throw new IOException("Atomberg's answer made no sense");
        return a;
    }
}
