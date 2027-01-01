package com.growthos.jarvis;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Every brand in one place: looks for devices, and gives orders to several at once. A bulb that moved to another address on the
 * home Wi-Fi is looked for once and tried again. Waits for the network: never on the main thread. Plain Java (HomeHubTest).
 */
final class HomeHub {
    static final int FIND_MS = 5000, AGAIN_MS = 2500, LIMIT_MS = 16_000;

    private final List<HomeBrand> brands;
    private final HomeLink link;

    HomeHub(HomeLink link) { this(link, Arrays.asList(new WizLight(), new KasaPlug(), new YeelightLamp(), new AtombergFan(), new HomeAssistant())); }
    HomeHub(HomeLink link, List<HomeBrand> brands) { this.link = link; this.brands = brands; }

    private HomeBrand brand(String id) { for (HomeBrand b : brands) if (b.id().equals(id)) return b; return null; }

    /** What a device did: done, how it is (only when asked), or why not ("" = it didn't answer). */
    static final class Result {
        final HomeDevice device; final boolean done; final HomeState state; final String why;
        Result(HomeDevice device, boolean done, HomeState state, String why) { this.device = device; this.done = done; this.state = state; this.why = why; }
    }

    private interface Job { HomeState run(HomeBrand b, HomeDevice d) throws IOException; }

    List<Result> order(List<HomeDevice> devices, HomeOrder order, Consumer<HomeDevice> moved) { return each(devices, moved, (b, d) -> { b.set(link, d, order); return null; }); }
    List<Result> states(List<HomeDevice> devices, Consumer<HomeDevice> moved) { return each(devices, moved, (b, d) -> b.state(link, d)); }

    private List<Result> each(List<HomeDevice> devices, Consumer<HomeDevice> moved, Job job) {
        Map<String, List<HomeDevice>> looked = new ConcurrentHashMap<>(); // one search for each brand, however many bulbs are quiet
        List<Future<Result>> all = new ArrayList<>();
        ExecutorService pool = Executors.newFixedThreadPool(Math.max(1, Math.min(8, devices.size())));
        for (HomeDevice d : devices) all.add(pool.submit(() -> one(d, looked, moved, job)));
        pool.shutdown();
        long end = System.nanoTime() + LIMIT_MS * 1_000_000L;
        List<Result> out = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            Result r;
            try { r = all.get(i).get(Math.max(1, end - System.nanoTime()), TimeUnit.NANOSECONDS); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); r = new Result(devices.get(i), false, null, ""); }
            catch (Exception e) { r = new Result(devices.get(i), false, null, ""); ErrorLog.ignored("HomeHub.each", e); }
            out.add(r);
        }
        pool.shutdownNow();
        return out;
    }

    private Result one(HomeDevice d, Map<String, List<HomeDevice>> looked, Consumer<HomeDevice> moved, Job job) {
        HomeBrand b = brand(d.brand);
        if (b == null) return new Result(d, false, null, "");
        try { return new Result(d, true, job.run(b, d), ""); }
        catch (HomeBrand.Refused no) { return new Result(d, false, null, no.getMessage()); }
        catch (IOException | RuntimeException quiet) {
            if (d.address.isEmpty()) return new Result(d, false, null, ""); // a service on the internet: nothing to look for
        }
        List<HomeDevice> now = looked.computeIfAbsent(d.brand, k -> { try { return b.find(link, AGAIN_MS); } catch (IOException | RuntimeException e) { return Collections.emptyList(); } });
        for (HomeDevice f : now) if (f.same(d)) {
            HomeDevice there = d.at(f.address);
            try {
                HomeState st = job.run(b, there);
                if (!there.address.equals(d.address)) moved.accept(there);
                return new Result(there, true, st, "");
            } catch (HomeBrand.Refused no) { return new Result(d, false, null, no.getMessage()); }
            catch (IOException | RuntimeException e) { return new Result(d, false, null, ""); }
        }
        return new Result(d, false, null, "");
    }

    /** What a search gave: the whole new list, the devices that are new in it, and what went wrong with a service. */
    static final class Found {
        final List<HomeDevice> all, added; final List<String> problems;
        Found(List<HomeDevice> all, List<HomeDevice> added, List<String> problems) { this.all = all; this.added = added; this.problems = problems; }
    }

    /** Asks every brand at the same time. */
    Found find(List<HomeDevice> saved) {
        Map<HomeBrand, Future<List<HomeDevice>>> asked = new LinkedHashMap<>();
        ExecutorService pool = Executors.newFixedThreadPool(Math.max(1, brands.size()));
        for (HomeBrand b : brands) asked.put(b, pool.submit(() -> b.find(link, FIND_MS)));
        pool.shutdown();
        long end = System.nanoTime() + LIMIT_MS * 1_000_000L;
        List<HomeDevice> found = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        for (Map.Entry<HomeBrand, Future<List<HomeDevice>>> e : asked.entrySet()) {
            try { found.addAll(e.getValue().get(Math.max(1, end - System.nanoTime()), TimeUnit.NANOSECONDS)); }
            catch (InterruptedException x) { Thread.currentThread().interrupt(); }
            catch (Exception x) {
                Throwable why = x.getCause();
                if (why instanceof HomeBrand.Refused) problems.add(why.getMessage());
                else if (e.getKey() instanceof HomeAssistant || e.getKey() instanceof AtombergFan) problems.add(e.getKey().label() + " didn't answer"); // set up by the owner, so it should
            }
        }
        pool.shutdownNow();
        List<HomeDevice> added = new ArrayList<>();
        return new Found(merge(saved, found, added), added, problems);
    }

    /** The saved devices with their new addresses, then the new ones. Names stay as the owner gave them, and each name is there once. */
    static List<HomeDevice> merge(List<HomeDevice> saved, List<HomeDevice> found, List<HomeDevice> added) {
        List<HomeDevice> out = new ArrayList<>(saved);
        for (HomeDevice f : found) {
            int at = -1;
            for (int i = 0; i < out.size(); i++) if (out.get(i).same(f)) { at = i; break; }
            if (at >= 0) { out.set(at, out.get(at).at(f.address)); continue; }
            HomeDevice d = f.named(free(f, out));
            out.add(d);
            added.add(d);
        }
        return out;
    }

    private static String free(HomeDevice d, List<HomeDevice> taken) {
        String kind = d.kind == HomeDevice.Kind.OTHER ? "device" : d.kind.name().toLowerCase(Locale.ROOT);
        if (!d.name.isEmpty() && !taken(d.name, taken)) return d.name;
        String base = d.name.isEmpty() ? kind : d.name;
        for (int n = d.name.isEmpty() ? 1 : 2; ; n++) if (!taken(base + " " + n, taken)) return base + " " + n;
    }

    static boolean taken(String name, List<HomeDevice> by) { for (HomeDevice x : by) if (x.name.equalsIgnoreCase(name.trim())) return true; return false; }
}
