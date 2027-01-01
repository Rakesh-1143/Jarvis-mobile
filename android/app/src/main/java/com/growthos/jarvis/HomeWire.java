package com.growthos.jarvis;

import java.io.IOException;
import java.io.InputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.json.JSONObject;

/**
 * What the brands that answer on the home Wi-Fi share: asking everyone at once and hearing who answers, and reading what came
 * with care, because anything on the Wi-Fi can send anything. Plain Java (tested through each brand).
 */
final class HomeWire {
    private HomeWire() { }

    /** The longest datagram and the longest reply that are read, in bytes, and the most devices of one brand that are kept. */
    static final int DATAGRAM = 4096, REPLY = 65536, MOST = 100;

    /** Gets one answer and the address it really came from. Returns what to ask that one next, or null. */
    interface Heard { byte[] on(byte[] said, InetAddress from); }

    /** The moment that is ms from now, for the methods below. */
    static long in(int ms) { return System.nanoTime() + ms * 1_000_000L; }

    private static int left(long end) { return (int) Math.max(0, (end - System.nanoTime() + 999_999) / 1_000_000); }

    /** Asks every address, a few times because datagrams get lost, and hands over each answer until the end. */
    static void shout(HomeLink link, List<InetAddress> to, int port, byte[] ask, long end, Heard heard) throws IOException {
        if (to.isEmpty() || left(end) == 0) return;
        int again = Math.max(300, left(end) / 4);
        try (DatagramSocket s = link.udp()) {
            while (left(end) > 0) {
                IOException failed = null;
                int sent = 0;
                for (InetAddress a : to) {
                    try { s.send(new DatagramPacket(ask, ask.length, a, port)); sent++; } catch (IOException e) { failed = e; } // The other addresses may still work.
                }
                if (sent == 0) throw failed;
                long round = Math.min(end, in(again));
                for (DatagramPacket p; (p = hear(s, round)) != null; ) {
                    byte[] next = heard.on(said(p), p.getAddress());
                    if (next == null) continue;
                    try { s.send(new DatagramPacket(next, next.length, p.getAddress(), port)); } catch (IOException e) { failed = e; } // It is asked again in the next round.
                }
            }
        }
    }

    /** The next datagram, or null when none came before the end. */
    static DatagramPacket hear(DatagramSocket s, long end) throws IOException {
        int ms = left(end);
        if (ms == 0) return null;
        DatagramPacket p = new DatagramPacket(new byte[DATAGRAM], DATAGRAM);
        s.setSoTimeout(ms);
        try { s.receive(p); return p; } catch (SocketTimeoutException e) { return null; }
    }

    static byte[] said(DatagramPacket p) { return java.util.Arrays.copyOf(p.getData(), p.getLength()); }

    /** Exactly that many bytes, or an exception when they don't all come before the end. */
    static byte[] read(InputStream in, int length, long end) throws IOException {
        byte[] out = new byte[length];
        for (int n = 0, got; n < length; n += got) {
            if (left(end) == 0) throw new SocketTimeoutException("too slow");
            if ((got = in.read(out, n, length - n)) < 0) throw new IOException("it hung up");
        }
        return out;
    }

    /** The JSON object in those bytes, or null when it isn't one. */
    static JSONObject json(byte[] b) {
        try { return new JSONObject(text(b)); } catch (Exception | StackOverflowError e) { return null; } // Thousands of nested brackets overflow org.json.
    }

    static byte[] bytes(String s) { return s.getBytes(StandardCharsets.UTF_8); }
    static String text(byte[] b) { return new String(b, StandardCharsets.UTF_8); }

    /** A device's own number as it says it, or "" when it isn't a sensible one. */
    static String id(String s) {
        if (s.length() > 100) return "";
        for (int i = 0; i < s.length(); i++) if (!Character.isLetterOrDigit(s.charAt(i)) && "_-:.".indexOf(s.charAt(i)) < 0) return "";
        return s;
    }

    /** A device's own name on one line and not too long. */
    static String name(String s) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length() && out.length() < 60; i++) out.append(Character.isISOControl(s.charAt(i)) ? ' ' : s.charAt(i));
        return out.toString().trim();
    }

    /** The IP of "192.168.1.20" or "192.168.1.20:55443". Never looks a name up. */
    static InetAddress ip(String address) throws IOException {
        String ip = address.contains(":") ? address.substring(0, address.indexOf(':')) : address;
        for (int i = 0; i < ip.length(); i++) if ("0123456789.".indexOf(ip.charAt(i)) < 0) throw new IOException("not an address");
        if (ip.isEmpty()) throw new IOException("no address");
        return InetAddress.getByName(ip);
    }

    static int between(int low, int n, int high) { return Math.max(low, Math.min(high, n)); }
}
