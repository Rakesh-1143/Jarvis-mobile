package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** What Jarvis says about the lights, plugs and fans in the house. Plain Java (HomeSayTest). */
final class HomeSay {
    private HomeSay() { }

    static final String BRANDS = "Philips WiZ, Kasa, Yeelight, Atomberg and Home Assistant";

    private static String big(String s) { return s.isEmpty() ? s : s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1); }
    private static String these(List<HomeDevice> d) { return d.size() > 4 ? "all " + d.size() : HomePick.names(d); }

    /** "Bedroom light on, Boss." after an order, and what didn't work. */
    static String did(HomeOrder o, List<HomeHub.Result> results) {
        List<HomeDevice> done = new ArrayList<>(), quiet = new ArrayList<>();
        StringBuilder no = new StringBuilder();
        for (HomeHub.Result r : results) {
            if (r.done) done.add(r.device);
            else if (r.why.isEmpty()) quiet.add(r.device);
            else if (no.length() == 0) no.append("the ").append(r.device.name).append(" didn't do it: ").append(r.why);
        }
        boolean fans = !done.isEmpty() && done.stream().allMatch(d -> d.kind == HomeDevice.Kind.FAN);
        String how = o.on != null ? o.on ? " on" : " off" : o.level > 0 ? " at " + o.level + " percent" : o.speed > 0 ? " at speed " + o.speed : o.step > 0 ? fans ? " faster" : " brighter" : fans ? " slower" : " dimmer";
        String reach = quiet.isEmpty() ? "" : "I couldn't reach " + (quiet.size() > 4 ? quiet.size() + " of them" : "the " + HomePick.names(quiet));
        String bad = reach.isEmpty() ? no.toString() : no.length() == 0 ? reach : reach + ", and " + no;
        if (bad.isEmpty()) return big(these(done)) + how + ", Boss.";
        if (!done.isEmpty()) return big(these(done)) + how + ", Boss, but " + bad + ".";
        return "Boss, " + bad + "." + (quiet.isEmpty() ? "" : " Check that it has power, and that this phone is on your home Wi-Fi.");
    }

    /** "The bedroom light is on at 40 percent, and the hall light is off." onlyOn = "which lights are on". */
    static String how(List<HomeHub.Result> results, boolean onlyOn) {
        List<String> parts = new ArrayList<>();
        int quiet = 0, on = 0;
        for (HomeHub.Result r : results) {
            if (!r.done || r.state == null) { quiet++; if (!onlyOn) parts.add("I couldn't reach the " + r.device.name); continue; }
            if (r.state.on) on++; else if (onlyOn) continue;
            String more = !r.state.on ? "" : r.state.speed > 0 ? " at speed " + r.state.speed : r.state.level > 0 && r.state.level < 100 ? " at " + r.state.level + " percent" : "";
            parts.add("the " + r.device.name + " is " + (r.state.on ? "on" : "off") + more);
        }
        if (onlyOn && on == 0) return quiet == 0 ? "They're all off, Boss." : "Boss, none of those I could reach is on. " + quiet + " didn't answer.";
        if (onlyOn && quiet > 0) parts.add(quiet + " didn't answer");
        return "Boss, " + list(parts) + ".";
    }

    private static String list(List<String> parts) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) b.append(i == 0 ? "" : i == parts.size() - 1 ? " and " : ", ").append(parts.get(i));
        return b.toString();
    }

    /** "turn off the bedroom light", for what Jarvis is about to do. */
    static String plan(String order, String which) {
        HomeOrder o = HomeOrder.of(order);
        String the = which.startsWith("everything") || which.startsWith("all ") ? which : "the " + which;
        if (o == null) return order.equals("find") ? "look for your smart lights" : order.equals("status") ? "check " + the : "look at your smart devices";
        return o.on != null ? "turn " + (o.on ? "on " : "off ") + the : o.level > 0 ? "set " + the + " to " + o.level + " percent" : o.speed > 0 ? "set " + the + " to speed " + o.speed : "turn " + (o.step > 0 ? "up " : "down ") + the;
    }

    /** After "find my smart lights". */
    static String found(HomeHub.Found f, boolean wifi) {
        String trouble = f.problems.isEmpty() ? "" : " " + big(String.join(". ", f.problems)) + ".";
        if (f.added.isEmpty() && !f.all.isEmpty()) return "Boss, I found nothing new. I know " + (f.all.size() > 6 ? f.all.size() + " devices" : HomePick.names(f.all)) + "." + trouble;
        if (f.added.isEmpty()) return (wifi ? "Boss, I didn't find any smart lights or fans on this Wi-Fi. I can talk to " + BRANDS + ". For another brand, put its app or Google Home on this phone, and I'll use that."
                : "Boss, connect this phone to your home Wi-Fi first, then say it again.") + trouble;
        HomeDevice nameless = null;
        for (HomeDevice d : f.added) if (d.name.matches("(?:light|fan|plug|device) \\d+")) { nameless = d; break; }
        return "I found " + (f.added.size() > 6 ? f.added.size() + " devices" : HomePick.names(f.added)) + ", Boss. " + (nameless != null ? "To name one, say: rename " + nameless.name + " to bedroom " + (nameless.kind == HomeDevice.Kind.FAN ? "fan" : "light") + "."
                : "Say: turn on the " + f.added.get(0).name + ".") + trouble;
    }

    static String known(List<HomeDevice> saved) {
        if (saved.isEmpty()) return "Boss, I don't know any smart lights or fans yet. Say: find my smart lights.";
        return "You have " + (saved.size() > 10 ? saved.size() + " devices: " + HomePick.names(saved.subList(0, 10)) + ", and " + (saved.size() - 10) + " more" : HomePick.names(saved)) + ", Boss.";
    }

    /** Why a new name can't be used, or null. */
    static String badName(String name, HomeDevice d, List<HomeDevice> saved) {
        if (name.isEmpty() || name.length() > 40) return "Boss, give it a short name, like bedroom light.";
        for (HomeDevice x : saved) if (!x.same(d) && x.name.equalsIgnoreCase(name)) return "Boss, there is already one called " + name + ".";
        List<HomeDevice> alone = new ArrayList<>();
        alone.add(d.named(name));
        return HomePick.pick(name, alone).devices.isEmpty() || HomeWords.command("turn on the " + name, alone) == null ? "Boss, I can't use that name, because it means something else to me. Try one like bedroom light." : null;
    }
}
