package com.growthos.jarvis;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import java.io.IOException;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;

/** {@link HomeLink} on the phone: its sockets use the Wi-Fi even while Android sends everything else over mobile data. */
final class HomeWifi implements HomeLink {
    private final Context c;
    HomeWifi(Context c) { this.c = c.getApplicationContext(); }

    /** The Wi-Fi (or a cable, on a TV box) this phone is on, or null. */
    private Network network() {
        ConnectivityManager cm = c.getSystemService(ConnectivityManager.class);
        if (cm == null) return null;
        for (Network n : cm.getAllNetworks()) {
            NetworkCapabilities k = cm.getNetworkCapabilities(n);
            if (k != null && !k.hasTransport(NetworkCapabilities.TRANSPORT_VPN) && (k.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || k.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))) return n;
        }
        return null;
    }

    private Network need() throws IOException {
        Network n = network();
        if (n == null) throw new IOException("not on Wi-Fi");
        return n;
    }

    @Override public DatagramSocket udp() throws IOException {
        Network n = need();
        DatagramSocket s = new DatagramSocket();
        try { s.setBroadcast(true); n.bindSocket(s); } catch (IOException | RuntimeException e) { s.close(); throw e; }
        return s;
    }

    @Override public Socket tcp(InetSocketAddress to, int ms) throws IOException {
        Network n = need();
        Socket s = new Socket();
        try { n.bindSocket(s); s.connect(to, ms); s.setSoTimeout(ms); } catch (IOException | RuntimeException e) { s.close(); throw e; }
        return s;
    }

    @Override public List<InetAddress> everyone() throws IOException {
        List<InetAddress> out = new ArrayList<>();
        Network n = network();
        if (n == null) return out;
        ConnectivityManager cm = c.getSystemService(ConnectivityManager.class);
        LinkProperties p = cm == null ? null : cm.getLinkProperties(n);
        if (p != null) for (LinkAddress a : p.getLinkAddresses()) if (a.getAddress() instanceof Inet4Address) { InetAddress b = broadcast(a.getAddress().getAddress(), a.getPrefixLength()); if (b != null) out.add(b); }
        out.add(InetAddress.getByAddress(new byte[]{-1, -1, -1, -1}));
        return out;
    }

    /** 192.168.1.20/24 is 192.168.1.255. Plain Java (HomeHubTest). */
    static InetAddress broadcast(byte[] ip, int prefix) throws IOException {
        if (ip.length != 4 || prefix < 8 || prefix > 30) return null;
        byte[] b = ip.clone();
        for (int bit = prefix; bit < 32; bit++) b[bit / 8] |= (byte) (1 << (7 - bit % 8));
        return InetAddress.getByAddress(b);
    }

    @Override public String secret(String name) { return HomeStore.secret(c, name); }
}
