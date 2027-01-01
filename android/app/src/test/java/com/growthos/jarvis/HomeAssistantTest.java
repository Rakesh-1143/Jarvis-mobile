package com.growthos.jarvis;

import static org.junit.Assert.*;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.TimeUnit;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** Answers shaped as in developers.home-assistant.io/docs/api/rest. */
public class HomeAssistantTest {
    private final MockWebServer server = new MockWebServer();
    private final HomeHttpTest.Link link = new HomeHttpTest.Link();
    private final HomeAssistant brand = new HomeAssistant(new HomeHttp(true));
    private final HomeDevice lamp = device("light.hall"), fan = device("fan.bedroom"), plug = device("switch.pump");

    @Before public void up() throws Exception { server.start(); link.with("ha.url", "http://127.0.0.1:" + server.getPort() + "/lovelace/0").with("ha.token", " test-token "); }
    @After public void down() throws Exception { server.shutdown(); }

    private static HomeDevice device(String id) { return new HomeDevice("ha", id, id, "", HomeDevice.Kind.OTHER, ""); }
    private void answer(String body) { server.enqueue(new MockResponse().setBody(body)); }
    private void now(String state, String attributes) { answer("{\"attributes\":{" + attributes + "},\"entity_id\":\"x.y\",\"last_changed\":\"2016-05-30T21:43:29.204838+00:00\",\"state\":\"" + state + "\"}"); }

    /** Gives the order to a thing that is like this now, and tells what was sent: "turn_on brightness_pct=40". */
    private String order(HomeDevice d, String state, String attributes, HomeOrder o) throws Exception {
        now(state, attributes);
        answer("[]");
        brand.set(link, d, o);
        RecordedRequest look = server.takeRequest(), q = server.takeRequest();
        assertEquals("GET /api/states/" + d.id + " HTTP/1.1", look.getRequestLine());
        assertEquals("Bearer test-token", q.getHeader("Authorization"));
        String start = "/api/services/" + d.id.substring(0, d.id.indexOf('.')) + "/";
        assertTrue(q.getPath(), q.getMethod().equals("POST") && q.getPath().startsWith(start));
        JSONObject body = new JSONObject(q.getBody().readUtf8());
        assertEquals(d.id, body.remove("entity_id"));
        StringBuilder s = new StringBuilder(q.getPath().substring(start.length()));
        for (java.util.Iterator<String> i = body.keys(); i.hasNext(); ) { String k = i.next(); s.append(' ').append(k).append('=').append(body.get(k)); }
        return s.toString();
    }

    @Test public void findsLightsFansAndSwitches() throws Exception {
        answer("[{\"attributes\":{},\"entity_id\":\"sun.sun\",\"state\":\"below_horizon\"},"
                + "{\"attributes\":{\"friendly_name\":\"Hall\\tlight\",\"brightness\":128},\"entity_id\":\"light.hall\",\"state\":\"on\"},"
                + "{\"attributes\":{\"friendly_name\":\"Bedroom\"},\"entity_id\":\"fan.bedroom\",\"state\":\"unavailable\"},"
                + "{\"attributes\":{\"friendly_name\":\"Night lamp\",\"device_class\":\"switch\"},\"entity_id\":\"switch.a\",\"state\":\"off\"},"
                + "{\"attributes\":{\"friendly_name\":\"Exhaust fan\"},\"entity_id\":\"switch.b\",\"state\":\"off\"},"
                + "{\"attributes\":{\"device_class\":\"outlet\"},\"entity_id\":\"switch.water_pump\",\"state\":\"off\"},"
                + "{\"entity_id\":\"input_boolean.guests\",\"state\":\"off\"}, {\"entity_id\":\"light.x/../y\"}, 5, null, {\"entity_id\":\"switch.bare\"}]");
        List<HomeDevice> all = brand.find(link, 2000);
        StringBuilder s = new StringBuilder();
        for (HomeDevice d : all) s.append(d.id).append('=').append(d.name).append('/').append(d.kind).append(' ');
        assertEquals("light.hall=Hall light/LIGHT fan.bedroom=Bedroom/FAN switch.a=Night lamp/LIGHT switch.b=Exhaust fan/FAN switch.water_pump=water pump/PLUG switch.bare=bare/PLUG ", s.toString());
        RecordedRequest q = server.takeRequest();
        assertEquals("GET /api/states HTTP/1.1", q.getRequestLine());
        assertEquals("Bearer test-token", q.getHeader("Authorization"));
    }

    @Test public void switchesThingsOnAndOff() throws Exception {
        for (HomeDevice d : new HomeDevice[]{lamp, fan, plug}) {
            assertEquals("turn_on", order(d, "off", "", HomeOrder.ON));
            assertEquals("turn_off", order(d, "on", "", HomeOrder.OFF));
        }
    }

    @Test public void dimsLights() throws Exception {
        String can = "\"supported_color_modes\":[\"color_temp\"],\"brightness\":128";
        assertEquals("turn_on brightness_pct=40", order(lamp, "on", can, HomeOrder.level(40)));
        assertEquals("turn_on brightness_step_pct=20", order(lamp, "on", can, HomeOrder.UP));
        assertEquals("turn_on brightness_step_pct=-20", order(lamp, "on", can, HomeOrder.DOWN));
        assertEquals("dimmer never means dark", "turn_on brightness_pct=1", order(lamp, "on", "\"brightness\":40", HomeOrder.DOWN));
        now("on", "\"supported_color_modes\":[\"onoff\"]");
        assertEquals("that light can't be dimmed", refused(() -> brand.set(link, lamp, HomeOrder.level(40))));
        now("on", "");
        refused(() -> brand.set(link, lamp, HomeOrder.speed(3)));
        now("on", "");
        refused(() -> brand.set(link, plug, HomeOrder.UP));
    }

    @Test public void setsFanSpeeds() throws Exception {
        String six = "\"percentage\":50,\"percentage_step\":16.666666666666668", three = "\"percentage\":33,\"percentage_step\":33.333333333333336", any = "\"percentage\":50,\"percentage_step\":1.0";
        assertEquals("set_percentage percentage=40", order(fan, "on", six, HomeOrder.level(40)));
        int[] percent = {16, 33, 50, 66, 83, 100};
        for (int n = 1; n <= 6; n++) assertEquals("set_percentage percentage=" + percent[n - 1], order(fan, "on", six, HomeOrder.speed(n)));
        assertEquals("set_percentage percentage=66", order(fan, "on", three, HomeOrder.speed(2)));
        assertEquals("set_percentage percentage=100", order(fan, "on", three, HomeOrder.speed(5)));
        assertEquals("set_percentage percentage=50", order(fan, "on", any, HomeOrder.speed(3)));
        assertEquals("set_percentage percentage=50", order(fan, "off", "\"percentage\":null", HomeOrder.speed(3)));
        assertEquals("increase_speed", order(fan, "on", six, HomeOrder.UP));
        assertEquals("decrease_speed", order(fan, "on", six, HomeOrder.DOWN));
        assertEquals("increase_speed percentage_step=16", order(fan, "on", any, HomeOrder.UP));
        now("on", three);
        assertEquals("it's already at its slowest", refused(() -> brand.set(link, fan, HomeOrder.DOWN)));
    }

    private String state(HomeDevice d, String state, String attributes) throws Exception {
        now(state, attributes);
        HomeState s = brand.state(link, d);
        return s.on + " " + s.level + " " + s.speed;
    }

    @Test public void tellsHowThingsAre() throws Exception {
        assertEquals("true 50 0", state(lamp, "on", "\"brightness\":128"));
        assertEquals("true 1 0", state(lamp, "on", "\"brightness\":1"));
        assertEquals("true 0 0", state(lamp, "on", "\"brightness\":\"odd\""));
        assertEquals("false 0 0", state(lamp, "off", "\"brightness\":null"));
        assertEquals("true 0 0", state(plug, "on", ""));
        int[] percent = {16, 33, 50, 66, 83, 100};
        for (int n = 1; n <= 6; n++) assertEquals("true " + percent[n - 1] + " " + n, state(fan, "on", "\"percentage\":" + percent[n - 1] + ",\"percentage_step\":16.666666666666668"));
        assertEquals("true 66 2", state(fan, "on", "\"percentage\":66,\"percentage_step\":33.333333333333336"));
        assertEquals("false 0 0", state(fan, "off", "\"percentage\":0"));
        now("unavailable", "");
        assertEquals("Home Assistant can't reach that one now", refused(() -> brand.state(link, fan)));
        now("unavailable", "");
        refused(() -> brand.set(link, fan, HomeOrder.ON)); // it would answer "done" all the same
        assertEquals(15, server.getRequestCount());
    }

    @Test public void withoutAddressOrTokenNothingIsAsked() throws Exception {
        for (String name : new String[]{"ha.url", "ha.token"}) {
            String was = link.secrets.remove(name);
            assertTrue(brand.find(link, 500).isEmpty());
            assertEquals("Home Assistant's address or token is missing", refused(() -> brand.set(link, lamp, HomeOrder.ON)));
            link.with(name, was);
        }
        refused(() -> brand.set(link, device("light.x/../../config"), HomeOrder.ON));
        refused(() -> brand.set(link, device("lock.door"), HomeOrder.ON));
        link.with("ha.token", "test\r\ntoken");
        refused(() -> brand.find(link, 500));
        assertEquals(0, server.getRequestCount());
    }

    @Test public void saysWhyNot() throws Exception {
        for (int code : new int[]{401, 403}) {
            server.enqueue(new MockResponse().setResponseCode(code).setBody(code + ": Unauthorized"));
            assertEquals("Home Assistant didn't accept the token", refused(() -> brand.find(link, 2000)));
        }
        server.enqueue(new MockResponse().setResponseCode(404).setBody("{\"message\":\"Entity not found.\"}"));
        assertEquals("Home Assistant doesn't have that one", refused(() -> brand.state(link, lamp)));
        now("on", "");
        server.enqueue(new MockResponse().setResponseCode(400));
        assertEquals("Home Assistant says that one can't do that", refused(() -> brand.set(link, fan, HomeOrder.UP)));
        server.enqueue(new MockResponse().setResponseCode(301).setHeader("Location", "https://example.com/"));
        assertTrue(refused(() -> brand.find(link, 2000)).contains("leads to another one"));
        server.enqueue(new MockResponse().setResponseCode(500));
        assertFalse(assertThrows(IOException.class, () -> brand.find(link, 2000)) instanceof HomeBrand.Refused);
        answer("<html>");
        assertThrows(IOException.class, () -> brand.find(link, 2000));
        server.enqueue(new MockResponse().setBody("[]").setHeadersDelay(1, TimeUnit.SECONDS));
        IOException slow = assertThrows(IOException.class, () -> brand.find(link, 200));
        assertEquals("no answer (SocketTimeoutException)", slow.getMessage());
    }

    @Test public void theTokenNeverLeavesTheHomeInTheClear() {
        link.with("ha.url", "http://8.8.8.8:8123");
        assertEquals("that address needs https", refused(() -> brand.find(link, 500)));
        assertTrue(link.asked.isEmpty());
    }

    @Test public void tidiesTheTypedAddress() {
        String[][] good = {{"192.168.1.5", "http://192.168.1.5:8123"}, {" homeassistant.local:8123 ", "http://homeassistant.local:8123"}, {"HomeAssistant.local", "http://homeassistant.local:8123"},
                {"http://192.168.1.5:8123/", "http://192.168.1.5:8123"}, {"http://homeassistant.local:8123/lovelace/0", "http://homeassistant.local:8123"}, {"http://ha.lan:80/?a=b#c", "http://ha.lan:80"},
                {"homeassistant", "http://homeassistant:8123"}, {"https://abc.ui.nabu.casa/", "https://abc.ui.nabu.casa"}, {"abc.ui.nabu.casa", "https://abc.ui.nabu.casa"}, {"my.duckdns.org:8123", "https://my.duckdns.org:8123"},
                {"https://192.168.1.5:8123", "https://192.168.1.5:8123"}, {"[fd00::5]", "http://[fd00::5]:8123"}};
        for (String[] g : good) { assertEquals(g[1], HomeAssistant.address(g[0])); assertEquals("stays the same", g[1], HomeAssistant.address(g[1])); }
        for (String bad : new String[]{null, "", "  ", "my home assistant", "192.168.1", "192.168.1.300", "12345", "http://", "ftp://192.168.1.5", "192.168.1.5:0", "192.168.1.5:99999", "me:pw@192.168.1.5", "192.168.1.5\r\nX: y", "a..b", "http://a/b c", "ఇల్లు"}) assertNull(bad, HomeAssistant.address(bad));
    }

    private static String refused(org.junit.function.ThrowingRunnable r) {
        String why = assertThrows(HomeBrand.Refused.class, r).getMessage();
        assertFalse(why, why.contains("test") || why.contains("127.0.0.1") || why.contains("8.8.8.8"));
        return why;
    }
}
