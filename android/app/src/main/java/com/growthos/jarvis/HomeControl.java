package com.growthos.jarvis;

import android.content.Context;
import android.content.Intent;
import java.util.ArrayList;
import java.util.List;

/**
 * "Turn on the bedroom light", "fan speed 3", "find my smart lights" for {@link CommandRunner}: asks which one when it isn't clear,
 * gives the order off the main thread and says what really happened, never "on" before the light said so.
 */
final class HomeControl {
    private HomeControl() { }

    private static final long LIMIT_MS = HomeHub.LIMIT_MS + 2000;

    static HomeLink link(Context c) { HomeLink pretend = TestHooks.homeLink; return pretend != null ? pretend : new HomeWifi(c); }

    private static void answer(WakeWordService s, java.util.function.Supplier<String> work) {
        NetAnswer.ask(s, "jarvis-home", LIMIT_MS, work, w -> s.say(w == null ? "Boss, your smart devices are not answering. Is this phone on your home Wi-Fi?" : w, s::endInteraction));
    }

    static void run(WakeWordService s, String heard, VoiceCommand c) {
        final List<HomeDevice> saved = HomeStore.load(s);
        s.remember(heard, "smart home: " + c.target + (c.message.isEmpty() ? "" : " " + c.message));
        switch (c.target) {
            case "find": s.updateNotification("Looking for your lights and fans…", false); answer(s, () -> find(s)); return;
            case "list": if (heard.matches("(?i).*\\b(?:show|open)\\b.*") && !s.phoneLocked() && !s.quietRun) open(s);
                s.say(HomeSay.known(saved), s::endInteraction);
                return;
            case "rename": rename(s, c.message, saved); return;
            default: break;
        }
        HomePick p = HomePick.pick(c.message, saved);
        if (p.devices.isEmpty()) { s.say("Boss, I don't know a smart device called " + c.message + ".", s::endInteraction); return; }
        if (p.ask == null) { act(s, c, p.devices); return; }
        if (s.quietRun) { s.remember(heard, "smart home: not clear which one"); s.endInteraction(); return; }
        s.say(p.ask, () -> s.listen(r -> {
            List<HomeDevice> which = chosen(r, p.devices);
            if (which.isEmpty()) { s.say("Okay Boss, I left them as they are.", s::endInteraction); return; }
            if (s.lastAction == c) s.lastAction = new VoiceCommand(c.type, c.target, HomePick.names(which)); // "turn it off" is about this one
            act(s, c, which);
        }));
    }

    /** The one (or all) the owner named from a few. Plain Java (HomeSayTest). */
    static List<HomeDevice> chosen(List<String> guesses, List<HomeDevice> from) {
        for (String g : guesses) {
            if (g == null) continue;
            String t = g.toLowerCase(java.util.Locale.ROOT).replaceAll("[^\\p{L}\\p{M}\\p{N} ]", " ").trim();
            if (VoiceCommand.isNo(t) || VoiceCommand.parse(t).type == VoiceCommand.Type.CANCEL) return new ArrayList<>();
            if (t.matches("(?:all|both)(?: of (?:them|these))?|all (?:the )?(?:lights|fans)|everything|sab|dono|sabhi|anni|rendu")) return from;
            java.util.regex.Matcher nth = java.util.regex.Pattern.compile("(?:the )?(first|second|third|fourth|last)(?: one)?|(?:number |no )(\\d)").matcher(t);
            if (nth.matches()) {
                int n = nth.group(2) != null ? nth.group(2).charAt(0) - '1' : nth.group(1).equals("last") ? from.size() - 1 : java.util.Arrays.asList("first", "second", "third", "fourth").indexOf(nth.group(1));
                if (n >= 0 && n < from.size()) return java.util.Collections.singletonList(from.get(n));
            }
            HomePick p = HomePick.pick(t, from);
            if (!p.devices.isEmpty() && p.ask == null) return p.devices;
            VoiceCommand again = HomeWords.command(t, from); // "turn on the hall light"
            if (again != null && !(p = HomePick.pick(again.message, from)).devices.isEmpty() && p.ask == null) return p.devices;
        }
        return new ArrayList<>();
    }

    private static void act(WakeWordService s, VoiceCommand c, List<HomeDevice> devices) {
        if (c.target.equals("forget")) {
            String names = HomePick.names(devices);
            for (HomeDevice d : devices) HomeStore.remove(s, d);
            s.say("Okay Boss, I forgot the " + names + ". Say find my smart lights to get it back.", s::endInteraction);
            return;
        }
        if (c.target.equals("status")) {
            final boolean onlyOn = devices.size() > 1;
            answer(s, () -> HomeSay.how(new HomeHub(link(s)).states(devices, d -> HomeStore.change(s, d)), onlyOn));
            return;
        }
        final HomeOrder o = HomeOrder.of(c.target);
        if (o == null) { s.endInteraction(); return; }
        answer(s, () -> give(s, devices, o));
    }

    /** Waits for the devices. */
    static String give(Context c, List<HomeDevice> devices, HomeOrder o) { return HomeSay.did(o, new HomeHub(link(c)).order(devices, o, d -> HomeStore.change(c, d))); }

    static String find(Context c) {
        HomeLink l = link(c);
        boolean wifi;
        try { wifi = !l.everyone().isEmpty(); } catch (java.io.IOException e) { wifi = false; }
        HomeHub.Found f = new HomeHub(l).find(HomeStore.load(c));
        HomeStore.save(c, f.all);
        return HomeSay.found(f, wifi);
    }

    private static void rename(WakeWordService s, String words, List<HomeDevice> saved) {
        String[] two = words.split(" > ", 2);
        HomePick p = HomePick.pick(two[0], saved);
        if (two.length < 2 || p.devices.size() != 1) { s.say("Boss, I don't know which one you mean. Say: what smart devices do I have.", s::endInteraction); return; }
        String bad = HomeSay.badName(two[1], p.devices.get(0), saved);
        if (bad == null) HomeStore.change(s, p.devices.get(0).named(two[1]));
        s.say(bad != null ? bad : "Okay Boss, it's the " + two[1] + " now.", s::endInteraction);
    }

    static void open(Context c) { AppOpener.open(c, new Intent(c, HomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)); }

    /** Typed in the app's chat: the order goes out while the page carries on; only trouble is shown, as a short notice. Null = not clear, so the chat answers. */
    static String typed(Context c, VoiceCommand v) {
        HomeOrder o = HomeOrder.of(v.target);
        HomePick p = o == null ? null : HomePick.pick(v.message, HomeStore.load(c));
        if (p == null || p.devices.isEmpty()) return null;
        if (p.ask != null) return p.ask + " Type it with the name.";
        new Thread(() -> {
            String said = give(c, p.devices, o);
            if (said.contains("couldn't") || said.contains("didn't")) new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> android.widget.Toast.makeText(c, said, android.widget.Toast.LENGTH_LONG).show());
        }, "jarvis-home").start();
        return "Okay Boss, " + PlanCheck.describe(v) + ".";
    }
}
