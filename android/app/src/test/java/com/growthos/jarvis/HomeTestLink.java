package com.growthos.jarvis;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;

/** The home Wi-Fi of the brand tests: this computer. It may not broadcast, so 255.255.255.255 is an address that fails. */
final class HomeTestLink implements HomeLink {
    private final List<InetAddress> all = new ArrayList<>();
    HomeTestLink(String... everyone) throws IOException { for (String a : everyone) all.add(InetAddress.getByName(a)); }

    @Override public DatagramSocket udp() throws IOException { DatagramSocket s = new DatagramSocket(); s.setBroadcast(false); return s; }
    @Override public Socket tcp(InetSocketAddress to, int ms) throws IOException { Socket s = new Socket(); s.connect(to, ms); s.setSoTimeout(Math.min(ms, 400)); return s; }
    @Override public List<InetAddress> everyone() { return all; }
    @Override public String secret(String name) { return ""; }

    interface How { byte[][] to(byte[] asked) throws Exception; }

    /** A pretend device that answers datagrams: each one it gets goes to the function, which gives the answers to send. */
    static DatagramSocket answer(String ip, int port, How how) throws IOException {
        DatagramSocket s = null;
        for (int i = 0; s == null; i++) try { s = new DatagramSocket(port, InetAddress.getByName(ip)); } catch (java.net.BindException busy) { if (i > 40) throw busy; try { Thread.sleep(50); } catch (InterruptedException e) { throw new IOException(e); } } // another test holds it for a moment
        final DatagramSocket open = s;
        Thread t = new Thread(() -> {
            try {
                for (;;) {
                    DatagramPacket p = new DatagramPacket(new byte[2048], 2048);
                    open.receive(p);
                    for (byte[] a : how.to(java.util.Arrays.copyOf(p.getData(), p.getLength()))) open.send(new DatagramPacket(a, a.length, p.getSocketAddress()));
                }
            } catch (Exception e) { /* The test is over and closed it. */ }
        });
        t.setDaemon(true);
        t.start();
        return open;
    }
}
