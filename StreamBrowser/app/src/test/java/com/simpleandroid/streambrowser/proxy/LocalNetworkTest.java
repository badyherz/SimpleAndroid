package com.simpleandroid.streambrowser.proxy;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.net.InetAddress;
import java.net.UnknownHostException;

public class LocalNetworkTest {

    /** Literal addresses only: no name is looked up. */
    private static InetAddress address(String literal) throws UnknownHostException {
        return InetAddress.getByName(literal);
    }

    @Test
    public void privateIpv4AddressesAreLocal() throws Exception {
        assertTrue(LocalNetwork.isLocalAddress(address("10.0.0.5")));
        assertTrue(LocalNetwork.isLocalAddress(address("172.16.0.1")));
        assertTrue(LocalNetwork.isLocalAddress(address("172.31.255.254")));
        assertTrue(LocalNetwork.isLocalAddress(address("192.168.1.20")));
    }

    @Test
    public void loopbackAndLinkLocalAreLocal() throws Exception {
        assertTrue(LocalNetwork.isLocalAddress(address("127.0.0.1")));
        assertTrue(LocalNetwork.isLocalAddress(address("::1")));
        assertTrue(LocalNetwork.isLocalAddress(address("169.254.10.10")));
        assertTrue(LocalNetwork.isLocalAddress(address("fe80::1")));
    }

    @Test
    public void ipv6UniqueLocalAddressesAreLocal() throws Exception {
        assertTrue(LocalNetwork.isLocalAddress(address("fd12:3456:789a::1")));
        assertTrue(LocalNetwork.isLocalAddress(address("fc00::1")));
    }

    @Test
    public void publicAddressesAreNotLocal() throws Exception {
        assertFalse(LocalNetwork.isLocalAddress(address("8.8.8.8")));
        assertFalse(LocalNetwork.isLocalAddress(address("172.32.0.1"))); //just outside 172.16.0.0/12
        assertFalse(LocalNetwork.isLocalAddress(address("172.15.255.255")));
        assertFalse(LocalNetwork.isLocalAddress(address("192.169.1.1")));
        assertFalse(LocalNetwork.isLocalAddress(address("2001:4860:4860::8888")));
        assertFalse(LocalNetwork.isLocalAddress(address("fe00::1"))); //not fc00::/7
    }

    @Test
    public void nothingIsNotLocal() {
        assertFalse(LocalNetwork.isLocalAddress(null));
    }
}
