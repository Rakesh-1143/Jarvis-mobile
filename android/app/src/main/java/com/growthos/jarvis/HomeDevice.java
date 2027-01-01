package com.growthos.jarvis;

import java.util.Locale;
import org.json.JSONException;
import org.json.JSONObject;

/** One smart light, plug or fan in the house, as Jarvis keeps it. Never changed: a new name gives a new copy. Plain Java. */
final class HomeDevice {
    enum Kind { LIGHT, FAN, PLUG, OTHER }

    /** The {@link HomeBrand#id} that switches it, and that brand's own number for it (a Wi-Fi address, a device id). */
    final String brand, id;
    /** What the owner calls it ("bedroom light") and its room ("" = not known). */
    final String name, room;
    final Kind kind;
    /** Where it answered last on the home Wi-Fi ("192.168.1.20" or "192.168.1.20:55443"), "" for a service on the internet. */
    final String address;

    HomeDevice(String brand, String id, String name, String room, Kind kind, String address) {
        this.brand = brand; this.id = id; this.name = name == null ? "" : name.trim(); this.room = room == null ? "" : room.trim();
        this.kind = kind == null ? Kind.OTHER : kind; this.address = address == null ? "" : address;
    }

    HomeDevice named(String newName) { return new HomeDevice(brand, id, newName, room, kind, address); }
    HomeDevice at(String newAddress) { return new HomeDevice(brand, id, name, room, kind, newAddress); }
    /** The same thing in the house, wherever it answers now and whatever it is called. */
    boolean same(HomeDevice o) { return o != null && brand.equals(o.brand) && id.equalsIgnoreCase(o.id); }

    JSONObject json() throws JSONException {
        return new JSONObject().put("brand", brand).put("id", id).put("name", name).put("room", room).put("kind", kind.name()).put("address", address);
    }

    static HomeDevice from(JSONObject o) {
        Kind k = Kind.OTHER;
        for (Kind x : Kind.values()) if (x.name().equals(o.optString("kind").toUpperCase(Locale.ROOT))) k = x;
        return new HomeDevice(o.optString("brand"), o.optString("id"), o.optString("name"), o.optString("room"), k, o.optString("address"));
    }

    @Override public String toString() { return name + " (" + brand + " " + kind + ")"; }
}
