package com.growthos.jarvis;

import java.io.IOException;
import java.util.List;

/**
 * One brand (or service) of smart lights, plugs and fans. Everything here may wait for the network, so nothing is called on the
 * main thread; {@link HomeHub} runs several at once, so an object keeps no state between calls. Plain Java, tested against
 * pretend devices.
 */
interface HomeBrand {
    /** The short name kept with each device: "wiz". */
    String id();

    /** As said and shown: "Philips WiZ". */
    String label();

    /** Every device of this brand that answers within ms. Empty when there is none, or when this brand needs a key and has none. */
    List<HomeDevice> find(HomeLink link, int ms) throws IOException;

    /** Does it, and returns only when the device (or the service) said yes. Throws when it can't be reached or says no. */
    void set(HomeLink link, HomeDevice d, HomeOrder order) throws IOException;

    /** How it is now. Throws when it can't be reached. */
    HomeState state(HomeLink link, HomeDevice d) throws IOException;

    /** The device or service answered, but said no; the message is a short reason in plain English for the owner. Not tried again. */
    final class Refused extends IOException { Refused(String why) { super(why); } }
}
