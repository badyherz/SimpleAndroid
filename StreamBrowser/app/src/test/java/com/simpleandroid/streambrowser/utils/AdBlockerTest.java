package com.simpleandroid.streambrowser.utils;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Test;

import com.simpleandroid.streambrowser.blocklist.DomainSet;

public class AdBlockerTest {

    @After
    public void removeCustomDomains() {
        AdBlocker.setCustomDomains(null); //the list is static: other tests must not see it
    }

    private static void useCustomDomains(String... domains) {
        DomainSet.Builder builder = new DomainSet.Builder();
        for (String domain : domains) builder.add(domain);
        AdBlocker.setCustomDomains(builder.build());
    }

    @Test
    public void blocksListedHostAndItsSubdomains() {
        assertTrue(AdBlocker.isBlockedHost("doubleclick.net"));
        assertTrue(AdBlocker.isBlockedHost("ad.doubleclick.net"));
        assertTrue(AdBlocker.isBlockedHost("a.b.c.doubleclick.net"));
        assertTrue(AdBlocker.isBlockedHost("AD.DoubleClick.NET"));
        assertTrue(AdBlocker.isBlockedHost("doubleclick.net."));
    }

    @Test
    public void blocksEntriesThatAreOneSpecificHost() {
        assertTrue(AdBlocker.isBlockedHost("adservice.google.com"));
        assertFalse(AdBlocker.isBlockedHost("www.google.com"));
        assertFalse(AdBlocker.isBlockedHost("google.com"));
    }

    @Test
    public void doesNotBlockSimilarLookingHosts() {
        assertFalse(AdBlocker.isBlockedHost("notdoubleclick.net"));
        assertFalse(AdBlocker.isBlockedHost("doubleclick.net.example.com"));
        assertFalse(AdBlocker.isBlockedHost("doubleclick.com"));
        assertFalse(AdBlocker.isBlockedHost("example.com"));
        assertFalse(AdBlocker.isBlockedHost("net"));
    }

    @Test
    public void emptyInputIsNeverBlocked() {
        assertFalse(AdBlocker.isBlockedHost(null));
        assertFalse(AdBlocker.isBlockedHost(""));
        assertFalse(AdBlocker.isBlockedUrl(null));
        assertFalse(AdBlocker.isBlockedUrl(""));
    }

    @Test
    public void checksTheHostOfAnAddress() {
        assertTrue(AdBlocker.isBlockedUrl("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js"));
        assertTrue(AdBlocker.isBlockedUrl("http://ads.exoclick.com:8080/x.mp4?y=1"));
        assertTrue(AdBlocker.isBlockedUrl("https://user:pw@cdn.taboola.com/a#b"));
        assertFalse(AdBlocker.isBlockedUrl("https://example.com/redirect?to=doubleclick.net"));
        assertFalse(AdBlocker.isBlockedUrl("https://example.com/doubleclick.net/x.mp4"));
    }

    @Test
    public void nonWebAddressesAreNeverBlocked() {
        assertFalse(AdBlocker.isBlockedUrl("data:text/html,doubleclick.net"));
        assertFalse(AdBlocker.isBlockedUrl("blob:https://doubleclick.net/1234"));
        assertFalse(AdBlocker.isBlockedUrl("intent://doubleclick.net/#Intent;end"));
    }

    @Test
    public void ipAddressesAreNeverBlocked() {
        assertFalse(AdBlocker.isBlockedHost("192.168.1.5"));
        assertFalse(AdBlocker.isBlockedHost("[::1]"));
    }

    @Test
    public void listsOfTheUserBlockTheirHostsAndSubdomains() {
        assertFalse(AdBlocker.isBlockedHost("ads.example-custom.org"));

        useCustomDomains("example-custom.org", "one.example.net");
        assertTrue(AdBlocker.isBlockedHost("example-custom.org"));
        assertTrue(AdBlocker.isBlockedHost("ads.example-custom.org"));
        assertTrue(AdBlocker.isBlockedUrl("https://cdn.example-custom.org/a.js"));
        assertTrue(AdBlocker.isBlockedHost("one.example.net"));
        assertFalse(AdBlocker.isBlockedHost("two.example.net"));
        assertFalse(AdBlocker.isBlockedHost("notexample-custom.org"));
        assertTrue(AdBlocker.isBlockedHost("ad.doubleclick.net")); //the built-in list still works
    }

    @Test
    public void builtInChecksIgnoreTheListsOfTheUser() {
        useCustomDomains("example-custom.org");
        assertFalse(AdBlocker.isBuiltInBlockedHost("ads.example-custom.org"));
        assertFalse(AdBlocker.isBuiltInBlockedUrl("https://ads.example-custom.org/x"));
        assertTrue(AdBlocker.isBuiltInBlockedHost("ad.doubleclick.net"));
        assertTrue(AdBlocker.isBuiltInBlockedUrl("https://ad.doubleclick.net/x"));
    }

    @Test
    public void removingTheListsOfTheUserUnblocksTheirHosts() {
        useCustomDomains("example-custom.org");
        assertTrue(AdBlocker.isBlockedHost("example-custom.org"));
        AdBlocker.setCustomDomains(DomainSet.EMPTY);
        assertFalse(AdBlocker.isBlockedHost("example-custom.org"));
    }
}
