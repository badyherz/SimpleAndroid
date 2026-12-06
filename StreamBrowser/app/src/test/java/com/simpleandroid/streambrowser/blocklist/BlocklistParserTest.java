package com.simpleandroid.streambrowser.blocklist;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class BlocklistParserTest {

    private static List<String> domainsOf(String text) throws IOException {
        List<String> found = new ArrayList<>();
        BlocklistParser.parse(new StringReader(text), found::add);
        return found;
    }

    @Test
    public void readsHostsFiles() throws IOException {
        String text = "# Title: Example hosts\n"
                + "127.0.0.1 localhost\n"
                + "127.0.0.1 localhost.localdomain\n"
                + "::1 ip6-localhost\n"
                + "0.0.0.0 0.0.0.0\n"
                + "\n"
                + "0.0.0.0 ads.example.com\n"
                + "127.0.0.1\ttracker.example.net # a comment\n"
                + "0.0.0.0 one.example.org two.example.org\n"
                + "192.168.1.5 router.example.lan\n";
        assertEquals(Arrays.asList("ads.example.com", "tracker.example.net", "one.example.org", "two.example.org"), domainsOf(text));
    }

    @Test
    public void readsAdblockRulesThatBlockAWholeDomain() throws IOException {
        String text = "[Adblock Plus 2.0]\n"
                + "! Title: Example list\n"
                + "||ads.example.com^\n"
                + "||tracker.example.net^$third-party\n"
                + "||both.example.org^$important,third-party\n"
                + "||all.example.org^$all\n";
        assertEquals(Arrays.asList("ads.example.com", "tracker.example.net", "both.example.org", "all.example.org"), domainsOf(text));
    }

    @Test
    public void skipsRulesThatAreNotAWholeDomain() throws IOException {
        String text = "||example.com/ads/banner.js\n"      //a path
                + "||example.com\n"                         //no separator: also matches longer names
                + "||example.com^$script\n"                 //only one kind of request
                + "||example.com^$domain=other.org\n"       //only on certain pages
                + "||example.com^$~third-party\n"           //only first party
                + "||*.example.com^\n"                      //wildcard
                + "@@||allowed.example.com^\n"              //exception
                + "example.com##.banner\n"                  //hides part of a page
                + "##.ad-box\n"
                + "/banner[0-9]+/\n"
                + "|https://example.com/x\n";
        assertEquals(Arrays.<String>asList(), domainsOf(text));
    }

    @Test
    public void readsPlainDomainLists() throws IOException {
        String text = "# a plain list\r\n"
                + "ads.example.com\r\n"
                + "  Tracker.Example.NET  \r\n"
                + "example.org. # with a trailing dot\r\n"
                + "not a host name\r\n"
                + "justonelabel\r\n"
                + "192.168.1.1\r\n";
        assertEquals(Arrays.asList("ads.example.com", "tracker.example.net", "example.org"), domainsOf(text));
    }

    @Test
    public void ignoresAByteOrderMark() throws IOException {
        assertEquals(Arrays.asList("ads.example.com"), domainsOf("\uFEFFads.example.com\n"));
    }

    @Test
    public void readsTheTitle() throws IOException {
        assertEquals("StevenBlack/hosts", parse("# Title: StevenBlack/hosts\n0.0.0.0 a.example.com\n").title);
        assertEquals("HaGeZi's Pro DNS Blocklist", parse("! Title: HaGeZi's Pro DNS Blocklist\n||a.example.com^\n").title);
        assertNull(parse("a.example.com\n").title);
        assertEquals(60, parse("# Title: " + "x".repeat(100) + "\n").title.length());
    }

    @Test
    public void recognizesAWebPage() throws IOException {
        assertTrue(parse("<!DOCTYPE html>\n<html>\n<body>ads.example.com</body>\n").looksLikeHtml);
        assertTrue(parse("\n  <html lang=\"en\">\n").looksLikeHtml);
        assertFalse(parse("ads.example.com\n").looksLikeHtml);
    }

    @Test
    public void skipsVeryLongLines() throws IOException {
        String text = "a".repeat(5000) + ".example.com\nads.example.com\n";
        assertEquals(Arrays.asList("ads.example.com"), domainsOf(text));
    }

    @Test
    public void normalizesHostNames() {
        assertEquals("ads.example.com", BlocklistParser.normalizeHost(" ADS.Example.com "));
        assertEquals("a_b.example.com", BlocklistParser.normalizeHost("a_b.example.com"));
        assertEquals("xn--80ak6aa92e.com", BlocklistParser.normalizeHost("xn--80ak6aa92e.com"));
        assertNull(BlocklistParser.normalizeHost(null));
        assertNull(BlocklistParser.normalizeHost(""));
        assertNull(BlocklistParser.normalizeHost("com"));
        assertNull(BlocklistParser.normalizeHost("a..example.com"));
        assertNull(BlocklistParser.normalizeHost(".example.com"));
        assertNull(BlocklistParser.normalizeHost("-a.example.com"));
        assertNull(BlocklistParser.normalizeHost("a-.example.com"));
        assertNull(BlocklistParser.normalizeHost("example.com:8080"));
        assertNull(BlocklistParser.normalizeHost("example.com/path"));
        assertNull(BlocklistParser.normalizeHost("*.example.com"));
        assertNull(BlocklistParser.normalizeHost("1.2.3.4"));
        assertNull(BlocklistParser.normalizeHost("localhost.localdomain"));
        assertNull(BlocklistParser.normalizeHost("co.uk"));
        assertNull(BlocklistParser.normalizeHost("com.au"));
        assertEquals("example.co.uk", BlocklistParser.normalizeHost("example.co.uk"));
        assertNull(BlocklistParser.normalizeHost("a".repeat(64) + ".com"));
    }

    @Test
    public void normalizesAddresses() {
        assertEquals("https://example.com/list.txt", BlocklistParser.normalizeAddress("  https://example.com/list.txt \n"));
        assertEquals("http://example.com/hosts", BlocklistParser.normalizeAddress("http://example.com/hosts"));
        assertEquals("https://raw.githubusercontent.com/user/repo/master/hosts",
                BlocklistParser.normalizeAddress("https://github.com/user/repo/blob/master/hosts"));
        assertNull(BlocklistParser.normalizeAddress(null));
        assertNull(BlocklistParser.normalizeAddress(""));
        assertNull(BlocklistParser.normalizeAddress("example.com/list.txt"));
        assertNull(BlocklistParser.normalizeAddress("ftp://example.com/list.txt"));
        assertNull(BlocklistParser.normalizeAddress("https://"));
        assertNull(BlocklistParser.normalizeAddress("https://example.com/a list.txt"));
        assertNull(BlocklistParser.normalizeAddress("file:///sdcard/list.txt"));
    }

    private static BlocklistParser.Result parse(String text) throws IOException {
        return BlocklistParser.parse(new StringReader(text), domain -> {
        });
    }
}
