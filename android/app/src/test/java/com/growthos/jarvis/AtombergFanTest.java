package com.growthos.jarvis;

import static org.junit.Assert.*;
import java.io.IOException;
import java.util.List;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** Answers as in Atomberg's published API description (developer.atomberg-iot.com/openapi.yaml). */
public class AtombergFanTest {
    private final MockWebServer server = new MockWebServer();
    private final HomeHttpTest.Link link = new HomeHttpTest.Link().with("atomberg.key", "test-key").with("atomberg.refresh", " test-refresh\n");
    private final HomeDevice fan = new HomeDevice("atomberg", "6867258b9d78", "Aris Fan", "Living Room", HomeDevice.Kind.FAN, "");
    private AtombergFan brand;

    @Before public void up() throws Exception {
        server.start();
        brand = new AtombergFan(new HomeHttp(true), "http://127.0.0.1:" + server.getPort() + "/v2");
        AtombergFan.forget();
    }
    @After public void down() throws Exception { AtombergFan.forget(); server.shutdown(); }

    private void answer(int code, String body) { server.enqueue(new MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body)); }
    private void token(String t) { answer(200, "{\"status\":\"Success\",\"message\":{\"access_token\":\"" + t + "\"}}"); }
    private void done() { answer(200, "{\"status\":\"Success\",\"message\":\"Command sent successfully\"}"); }
    private void error(int code) { answer(code, "{\"status\":\"Error\",\"message\":\"secret detail\"}"); }

    private RecordedRequest sent(String line, String bearer) throws Exception {
        RecordedRequest q = server.takeRequest();
        assertEquals(line + " HTTP/1.1", q.getRequestLine());
        assertEquals("test-key", q.getHeader("x-api-key"));
        assertEquals("Bearer " + bearer, q.getHeader("Authorization"));
        return q;
    }

    private String order(HomeOrder o) throws Exception {
        done();
        brand.set(link, fan, o);
        JSONObject body = new JSONObject(sent("POST /v2/send_command", "test-token").getBody().readUtf8());
        assertEquals("6867258b9d78", body.getString("device_id"));
        assertEquals(2, body.length());
        JSONObject c = body.getJSONObject("command");
        return "power=" + c.opt("power") + " speed=" + c.opt("speed") + " delta=" + c.opt("speedDelta");
    }

    @Test public void findsTheFansAndNothingElse() throws Exception {
        token("test-token");
        answer(200, "{\"status\":\"Success\",\"message\":{\"devices_list\":["
                + "{\"metadata\":{\"ssid\":\"Home\"},\"device_id\":\"6867258b9d78\",\"color\":\"Marble White\",\"series\":\"I1\",\"model\":\"aris\",\"room\":\"Living Room\",\"name\":\"Aris\\n Fan\",\"device_type\":\"fan\",\"supported_commands\":[{\"command\":\"power\",\"accepts\":\"true or false\"}]},"
                + "{\"device_id\":\"a0764ee4210c\",\"series\":\"W2\",\"name\":\"Purifier\",\"device_type\":\"water_purifier\"},"
                + "{\"device_id\":\"../x\",\"name\":\"odd\",\"device_type\":\"fan\"}, 7, null, {\"device_id\":\"aa11\",\"device_type\":\"fan\"}]}}");
        List<HomeDevice> all = brand.find(link, 2000);
        assertEquals(2, all.size());
        HomeDevice d = all.get(0);
        assertEquals("atomberg 6867258b9d78 Aris Fan Living Room FAN", d.brand + " " + d.id + " " + d.name + " " + d.room + " " + d.kind);
        assertEquals("Atomberg fan", all.get(1).name);
        sent("GET /v2/get_access_token", "test-refresh");
        sent("GET /v2/get_list_of_devices", "test-token");
    }

    @Test public void eachOrderIsOneRequestAndTheTokenIsKept() throws Exception {
        token("test-token");
        done();
        brand.set(link, fan, HomeOrder.ON);
        sent("GET /v2/get_access_token", "test-refresh");
        sent("POST /v2/send_command", "test-token");
        assertEquals("power=true speed=null delta=null", order(HomeOrder.ON));
        assertEquals("power=false speed=null delta=null", order(HomeOrder.OFF));
        assertEquals("power=true speed=4 delta=null", order(HomeOrder.speed(4)));
        assertEquals("power=null speed=null delta=1", order(HomeOrder.UP));
        assertEquals("power=null speed=null delta=-1", order(HomeOrder.DOWN));
        assertEquals("power=true speed=1 delta=null", order(HomeOrder.level(1)));
        assertEquals("power=true speed=3 delta=null", order(HomeOrder.level(50)));
        assertEquals("power=true speed=6 delta=null", order(HomeOrder.level(100)));
        assertEquals(10, server.getRequestCount());
    }

    @Test public void tellsHowTheFanIs() throws Exception {
        token("test-token");
        String state = "{\"status\":\"Success\",\"message\":{\"device_state\":[{\"device_id\":\"6867258b9d78\",\"series\":\"I1\",\"power\":%s,\"last_recorded_speed\":4,\"sleep_mode\":false,\"led\":true,\"is_online\":%s,\"timer_hours\":1,\"ts_epoch_seconds\":1756200000}]}}";
        answer(200, String.format(state, "true", "true"));
        HomeState s = brand.state(link, fan);
        assertEquals("true 4 67", s.on + " " + s.speed + " " + s.level);
        sent("GET /v2/get_access_token", "test-refresh");
        sent("GET /v2/get_device_state?device_id=6867258b9d78", "test-token");
        answer(200, String.format(state, "false", "true"));
        s = brand.state(link, fan);
        assertEquals("false 0", s.on + " " + s.speed);
        answer(200, String.format(state, "true", "false"));
        assertTrue(refused(() -> brand.state(link, fan)).contains("offline"));
    }

    @Test public void withoutBothKeysNothingIsAsked() throws Exception {
        for (String name : new String[]{"atomberg.key", "atomberg.refresh"}) {
            String was = link.secrets.remove(name);
            assertTrue(brand.find(link, 500).isEmpty());
            assertEquals("Atomberg's key is missing", refused(() -> brand.set(link, fan, HomeOrder.ON)));
            assertEquals("Atomberg's key is missing", refused(() -> brand.state(link, fan)));
            link.with(name, was);
        }
        link.with("atomberg.key", "a b");
        assertFalse(refused(() -> brand.find(link, 500)).contains("a b"));
        assertEquals(0, server.getRequestCount());
    }

    @Test public void aTokenThatRanOutIsReplacedOnce() throws Exception {
        token("test-token");
        done();
        brand.set(link, fan, HomeOrder.ON);
        error(401); token("test-token-2"); done();
        brand.set(link, fan, HomeOrder.OFF);
        sent("GET /v2/get_access_token", "test-refresh");
        sent("POST /v2/send_command", "test-token");
        sent("POST /v2/send_command", "test-token");
        sent("GET /v2/get_access_token", "test-refresh");
        sent("POST /v2/send_command", "test-token-2");
        error(401); token("test-token-3"); error(401);
        assertEquals("Atomberg didn't accept the key", refused(() -> brand.set(link, fan, HomeOrder.ON)));
        assertEquals("tried again once, no more", 8, server.getRequestCount());
    }

    @Test public void aWrongKeyCostsNoExtraRequests() throws Exception {
        error(401);
        assertEquals("Atomberg didn't accept the key", refused(() -> brand.set(link, fan, HomeOrder.ON)));
        assertEquals(1, server.getRequestCount());
        token("test-token"); error(401);
        assertEquals("Atomberg didn't accept the key", refused(() -> brand.find(link, 500)));
        assertEquals(3, server.getRequestCount());
    }

    @Test public void anotherAccountGetsItsOwnToken() throws Exception {
        token("test-token"); done();
        brand.set(link, fan, HomeOrder.ON);
        link.with("atomberg.refresh", "test-refresh-2");
        token("test-token-2"); done();
        brand.set(link, fan, HomeOrder.ON);
        server.takeRequest(); server.takeRequest();
        sent("GET /v2/get_access_token", "test-refresh-2");
        sent("POST /v2/send_command", "test-token-2");
    }

    @Test public void saysWhyNot() throws Exception {
        token("test-token"); done();
        brand.set(link, fan, HomeOrder.ON);
        Object[][] all = {{400, "can't do that"}, {403, "Developer Mode"}, {404, "isn't on this"}, {429, "100 a day"}, {503, "offline"}, {200, "said no"}};
        for (Object[] a : all) {
            error((Integer) a[0]);
            String why = refused(() -> brand.set(link, fan, HomeOrder.ON));
            assertTrue(why, why.contains((String) a[1]));
            assertFalse(why, why.contains("secret detail"));
        }
        error(500);
        IOException e = assertThrows(IOException.class, () -> brand.set(link, fan, HomeOrder.ON));
        assertFalse("may be tried again", e instanceof HomeBrand.Refused);
        for (String odd : new String[]{"[]", "", "{\"status\":\"Success\",\"message\":{\"devices_list\":5}}", "{\"status\":\"Success\"}"}) {
            answer(200, odd);
            assertThrows(odd, IOException.class, () -> brand.find(link, 500));
        }
    }

    private static String refused(org.junit.function.ThrowingRunnable r) {
        String why = assertThrows(HomeBrand.Refused.class, r).getMessage();
        assertFalse(why, why.contains("test-") || why.contains("127.0.0.1"));
        return why;
    }
}
