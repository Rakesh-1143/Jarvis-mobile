package com.growthos.jarvis;

/** How a light, plug or fan is now. Plain Java. */
final class HomeState {
    final boolean on;
    /** Brightness, or a fan's strength, in percent (1 to 100); 0 = this device has none or doesn't say. */
    final int level;
    /** A fan's speed, 1 to 6; 0 = not a fan or not known. */
    final int speed;

    HomeState(boolean on, int level, int speed) { this.on = on; this.level = level; this.speed = speed; }
}
