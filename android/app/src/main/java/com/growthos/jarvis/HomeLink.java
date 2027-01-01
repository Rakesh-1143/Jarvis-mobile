package com.growthos.jarvis;

import java.io.IOException;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.List;

/** The way to the devices: sockets on the home Wi-Fi (also while mobile data is the phone's main internet) and the owner's saved keys. */
interface HomeLink {
    /** A new UDP socket on the home Wi-Fi, allowed to broadcast. The caller closes it. */
    DatagramSocket udp() throws IOException;

    /** A new connected TCP socket on the home Wi-Fi with that time limit for connecting and for each read. The caller closes it. */
    Socket tcp(InetSocketAddress to, int ms) throws IOException;

    /** The addresses that reach every device on the home Wi-Fi at once. Empty when the phone is not on Wi-Fi. */
    List<InetAddress> everyone() throws IOException;

    /** A saved key or address, "" when there is none: "atomberg.key", "atomberg.refresh", "ha.url", "ha.token". */
    String secret(String name);
}
