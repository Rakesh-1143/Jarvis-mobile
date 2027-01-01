package com.growthos.jarvis;

/** What a light, plug or fan should do. Exactly one of the four is set. Plain Java. */
final class HomeOrder {
    /** TRUE = on, FALSE = off, null = one of the others. */
    final Boolean on;
    /** Brightness, or a fan's strength, in percent (1 to 100); 0 = not asked. */
    final int level;
    /** A fan's speed as said, 1 to 6; 0 = not asked. */
    final int speed;
    /** +1 = one step brighter or faster, -1 = one step less; 0 = not asked. */
    final int step;

    private HomeOrder(Boolean on, int level, int speed, int step) { this.on = on; this.level = level; this.speed = speed; this.step = step; }

    static final HomeOrder ON = new HomeOrder(true, 0, 0, 0), OFF = new HomeOrder(false, 0, 0, 0), UP = new HomeOrder(null, 0, 0, 1), DOWN = new HomeOrder(null, 0, 0, -1);
    static HomeOrder level(int percent) { return new HomeOrder(null, Math.max(1, Math.min(100, percent)), 0, 0); }
    static HomeOrder speed(int n) { return new HomeOrder(null, 0, Math.max(1, Math.min(6, n)), 0); }

    /** As a command carries it: "on", "off", "up", "down", "level:40", "speed:3". */
    @Override public String toString() { return on != null ? on ? "on" : "off" : level > 0 ? "level:" + level : speed > 0 ? "speed:" + speed : step > 0 ? "up" : "down"; }

    /** The order those words carry, or null. */
    static HomeOrder of(String s) {
        if (s == null) return null;
        switch (s) { case "on": return ON; case "off": return OFF; case "up": return UP; case "down": return DOWN; default: break; }
        if (s.matches("level:\\d{1,3}")) return Integer.parseInt(s.substring(6)) == 0 ? OFF : level(Integer.parseInt(s.substring(6)));
        if (s.matches("speed:\\d")) return s.endsWith("0") ? OFF : speed(s.charAt(6) - '0');
        return null;
    }
}
