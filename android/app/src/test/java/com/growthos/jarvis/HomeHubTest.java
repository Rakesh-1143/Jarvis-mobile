package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;

/** Several brands at once, a bulb that moved, names that stay, and what Jarvis says about all of it. */
public class HomeHubTest {
    /** A brand whose devices answer only at the address in there. */
    private static final class Pretend implements HomeBrand {
        final String id; final List<HomeDevice> there; final AtomicInteger searches = new AtomicInteger(); final List<String> did = Collections.synchronizedList(new ArrayList<>()); String refuse; IOException broken; int slow;
        Pretend(String id, HomeDevice... there) { this.id = id; this.there = new ArrayList<>(Arrays.asList(there)); }
        @Override public String id() { return id; }
        @Override public String label() { return id; }
        @Override public List<HomeDevice> find(HomeLink link, int ms) throws IOException { searches.incrementAndGet(); if (broken != null) throw broken; return there; }
        private void reach(HomeDevice d) throws IOException {
            if (slow > 0) try { Thread.sleep(slow); } catch (InterruptedException e) { throw new IOException(e); }
            if (refuse != null) throw new Refused(refuse);
            for (HomeDevice t : there) if (t.same(d) && t.address.equals(d.address)) return;
            throw new IOException("quiet");
        }
        @Override public void set(HomeLink link, HomeDevice d, HomeOrder o) throws IOException { reach(d); did.add(d.name + " " + o); }
        @Override public HomeState state(HomeLink link, HomeDevice d) throws IOException { reach(d); return new HomeState(d.id.equals("1"), 40, 0); }
    }

    private static HomeDevice d(String brand, String id, String name, HomeDevice.Kind k, String at) { return new HomeDevice(brand, id, name, "", k, at); }
    private static final HomeDevice BED = d("a", "1", "bedroom light", HomeDevice.Kind.LIGHT, "ip1"), HALL = d("a", "2", "hall light", HomeDevice.Kind.LIGHT, "ip2"), FAN = d("b", "3", "fan", HomeDevice.Kind.FAN, "");

    @Test public void everyOneGetsTheOrderAtTheSameTime() {
        Pretend a = new Pretend("a", BED, HALL), b = new Pretend("b", FAN);
        a.slow = b.slow = 250;
        long t = System.nanoTime();
        List<HomeHub.Result> r = new HomeHub(null, Arrays.asList(a, b)).order(Arrays.asList(BED, HALL, FAN), HomeOrder.OFF, x -> { });
        assertTrue("one after the other", (System.nanoTime() - t) / 1_000_000 < 600);
        assertEquals("Bedroom light, hall light and fan off, Boss.", HomeSay.did(HomeOrder.OFF, r));
        assertEquals(0, a.searches.get());
    }

    @Test public void aBulbThatMovedIsFoundOnceAndRemembered() {
        Pretend a = new Pretend("a", BED.at("new1"), HALL.at("new2"));
        List<HomeDevice> moved = Collections.synchronizedList(new ArrayList<>());
        List<HomeHub.Result> r = new HomeHub(null, Collections.singletonList(a)).order(Arrays.asList(BED, HALL), HomeOrder.ON, moved::add);
        assertEquals("Bedroom light and hall light on, Boss.", HomeSay.did(HomeOrder.ON, r));
        assertEquals(2, moved.size());
        assertTrue(moved.get(0).address.startsWith("new") && moved.get(0).name.endsWith("light"));
        assertEquals("one search for both", 1, a.searches.get());
    }

    @Test public void saysWhatDidNotWork() {
        Pretend a = new Pretend("a", BED), b = new Pretend("b", FAN);
        HomeHub h = new HomeHub(null, Arrays.asList(a, b));
        assertEquals("Bedroom light on, Boss, but I couldn't reach the hall light.", HomeSay.did(HomeOrder.ON, h.order(Arrays.asList(BED, HALL), HomeOrder.ON, x -> { })));
        assertEquals("Boss, I couldn't reach the hall light. Check that it has power, and that this phone is on your home Wi-Fi.", HomeSay.did(HomeOrder.ON, h.order(Collections.singletonList(HALL), HomeOrder.ON, x -> { })));
        b.refuse = "it's already at its slowest";
        assertEquals("Boss, the fan didn't do it: it's already at its slowest.", HomeSay.did(HomeOrder.DOWN, h.order(Collections.singletonList(FAN), HomeOrder.DOWN, x -> { })));
        assertEquals("a no is a no", 0, b.searches.get());
        assertEquals("Boss, I couldn't reach the old one. Check that it has power, and that this phone is on your home Wi-Fi.", HomeSay.did(HomeOrder.ON, h.order(Collections.singletonList(d("gone", "9", "old one", HomeDevice.Kind.LIGHT, "")), HomeOrder.ON, x -> { })));
    }

    @Test public void saysHowTheyAre() {
        HomeHub h = new HomeHub(null, Collections.singletonList(new Pretend("a", BED, HALL)));
        List<HomeHub.Result> r = h.states(Arrays.asList(BED, HALL), x -> { });
        assertEquals("Boss, the bedroom light is on at 40 percent and the hall light is off.", HomeSay.how(r, false));
        assertEquals("Boss, the bedroom light is on at 40 percent.", HomeSay.how(r, true));
        assertEquals("They're all off, Boss.", HomeSay.how(r.subList(1, 2), true));
    }

    @Test public void aNewSearchKeepsNamesAndGivesNewOnes() {
        HomeDevice named = BED.named("night lamp");
        Pretend a = new Pretend("a", d("a", "1", "WiZ", HomeDevice.Kind.LIGHT, "ip9"), d("a", "5", "", HomeDevice.Kind.LIGHT, "ip5"), d("a", "6", "", HomeDevice.Kind.LIGHT, "ip6")), b = new Pretend("b", d("b", "7", "Night Lamp", HomeDevice.Kind.PLUG, "")), c = new Pretend("c");
        c.broken = new HomeBrand.Refused("the key is wrong");
        HomeHub.Found f = new HomeHub(null, Arrays.asList(a, b, c)).find(Collections.singletonList(named));
        assertEquals("[night lamp (a LIGHT), light 1 (a LIGHT), light 2 (a LIGHT), Night Lamp 2 (b PLUG)]", f.all.toString());
        assertEquals("ip9", f.all.get(0).address);
        assertEquals(3, f.added.size());
        assertEquals("I found light 1, light 2 and Night Lamp 2, Boss. To name one, say: rename light 1 to bedroom light. The key is wrong.", HomeSay.found(f, true));
        assertTrue(HomeSay.found(new HomeHub.Found(Collections.emptyList(), Collections.emptyList(), Collections.emptyList()), false).contains("home Wi-Fi first"));
        assertTrue(HomeSay.found(new HomeHub.Found(f.all, Collections.emptyList(), Collections.emptyList()), true).startsWith("Boss, I found nothing new. I know night lamp"));
    }

    @Test public void namesThatWork() {
        List<HomeDevice> all = Arrays.asList(BED, HALL);
        assertEquals(null, HomeSay.badName("study lamp", BED, all));
        assertEquals(null, HomeSay.badName("bedroom light", BED, all));
        for (String bad : new String[]{"", "hall light", "Hall Light", "wifi", "torch", "a name that is far too long for anybody to say aloud"}) assertTrue(bad, HomeSay.badName(bad, BED, all) != null);
    }

    @Test public void keptAndReadBack() throws Exception {
        HomeDevice back = HomeDevice.from(new org.json.JSONObject(new HomeDevice("kasa", "x/1", "desk lamp", "study", HomeDevice.Kind.PLUG, "192.168.1.9").json().toString()));
        assertTrue(back.same(new HomeDevice("kasa", "X/1", "", "", HomeDevice.Kind.PLUG, "")));
        assertEquals("desk lamp study PLUG 192.168.1.9", back.name + " " + back.room + " " + back.kind + " " + back.address);
        assertFalse(back.same(BED));
    }

    @Test public void theWholeWifiInOneAddress() throws Exception {
        assertEquals(InetAddress.getByName("192.168.1.255"), HomeWifi.broadcast(new byte[]{(byte) 192, (byte) 168, 1, 20}, 24));
        assertEquals(InetAddress.getByName("10.0.3.255"), HomeWifi.broadcast(new byte[]{10, 0, 2, 20}, 23));
        assertEquals(null, HomeWifi.broadcast(new byte[]{10, 0, 2, 20}, 32));
    }

    @Test public void ordersAreReadBack() {
        for (String s : new String[]{"on", "off", "up", "down", "level:40", "speed:3"}) assertEquals(s, HomeOrder.of(s).toString());
        assertEquals("off", HomeOrder.of("level:0").toString());
        for (String s : new String[]{"find", "", "level:", "speed:12", "status"}) assertEquals(null, HomeOrder.of(s));
    }
}
