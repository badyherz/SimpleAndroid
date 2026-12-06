package com.simpleandroid.streambrowser.proxy;

import java.net.InetAddress;

/**
 * Tells if an address belongs to the local network. The proxy server only answers devices of the local network
 * (the Chromecast, the phone itself): a connection from a public address, for example through a router that
 * forwards the port, is closed without an answer.
 * <p>
 * Plain Java (no Android classes) so it can be unit tested on the JVM.
 */
public final class LocalNetwork {

    private LocalNetwork() {
    }

    /**
     * True for the phone itself (127.x, ::1), private IPv4 addresses (10.x, 172.16-31.x, 192.168.x), link-local
     * addresses (169.254.x, fe80::) and IPv6 unique local addresses (fc00::/7).
     */
    public static boolean isLocalAddress(InetAddress address) {
        if (address == null) return false;
        if (address.isLoopbackAddress() || address.isLinkLocalAddress() || address.isSiteLocalAddress()) return true;

        byte[] bytes = address.getAddress();
        return bytes.length == 16 && (bytes[0] & 0xFE) == 0xFC; //fc00::/7
    }
}
