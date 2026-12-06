package com.simpleandroid.streambrowser.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class UrlUtilsTest {

    @Test
    public void domainIgnoresSubdomainsPortAndUserInfo() {
        assertEquals("example.com", UrlUtils.getDomainNameFromURL("https://a.b.example.com:8443/x?y"));
        assertEquals("example.com", UrlUtils.getDomainNameFromURL("https://user:pw@my_host.example.com/x"));
    }

    @Test
    public void domainKeepsTwoPartCountrySuffix() {
        assertEquals("example.co.uk", UrlUtils.getDomainNameFromURL("https://video.example.co.uk/x"));
    }

    @Test
    public void domainOfIpAddressAndNonWebAddress() {
        assertEquals("192.168.1.5", UrlUtils.getDomainNameFromURL("https://192.168.1.5/x"));
        assertEquals("", UrlUtils.getDomainNameFromURL("about:blank"));
        assertEquals("", UrlUtils.getDomainNameFromURL(null));
    }

    @Test
    public void fileName() {
        assertEquals("y z.m3u8", UrlUtils.getFileNameFromUrl("https://a.com/x/y%20z.m3u8?t=1#f"));
        assertEquals("", UrlUtils.getFileNameFromUrl("https://a.com"));
        assertEquals("x", UrlUtils.getFileNameFromUrl("https://a.com/x/"));
    }

    @Test
    public void addressWithoutFileName() {
        assertEquals("https://a.com/x/", UrlUtils.getAddressWithoutFileName("https://a.com/x/y.m3u8?z=/q"));
        assertEquals("https://a.com/", UrlUtils.getAddressWithoutFileName("https://a.com"));
        assertEquals("https://a.com/", UrlUtils.getAddressWithoutFileName("https://a.com/index.m3u8"));
    }

    @Test
    public void resolvesPlaylistReferences() {
        String base = "https://a.com/x/master.m3u8";
        assertEquals("https://a.com/x/720/index.m3u8", UrlUtils.resolve(base, "720/index.m3u8"));
        assertEquals("https://a.com/v.m3u8", UrlUtils.resolve(base, "../v.m3u8"));
        assertEquals("https://a.com/v/a.m3u8", UrlUtils.resolve(base, "/v/a.m3u8"));
        assertEquals("https://cdn.b.com/a.m3u8", UrlUtils.resolve(base, "//cdn.b.com/a.m3u8"));
        assertEquals("https://c.com/a.m3u8?x=1", UrlUtils.resolve(base, "https://c.com/a.m3u8?x=1"));
    }

    @Test
    public void webUrls() {
        assertTrue(UrlUtils.isWebUrl("HTTPS://a.com"));
        assertFalse(UrlUtils.isWebUrl("intent://scan/#Intent;end"));
        assertFalse(UrlUtils.isWebUrl("javascript:alert(1)"));
    }

    @Test
    public void stripQuery() {
        assertEquals("https://a.com/x.mp4", UrlUtils.stripQuery("https://a.com/x.mp4?t=1#f"));
    }
}
