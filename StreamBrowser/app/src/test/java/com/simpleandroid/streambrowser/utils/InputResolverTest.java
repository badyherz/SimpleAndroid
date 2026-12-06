package com.simpleandroid.streambrowser.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class InputResolverTest {

    private static final String SEARCH = "https://search.brave.com/search?q=";

    @Test
    public void addressesGetAScheme() {
        assertEquals("https://example.com", InputResolver.resolve("example.com", SEARCH));
        assertEquals("http://192.168.0.1:8080/x", InputResolver.resolve("192.168.0.1:8080/x", SEARCH));
        assertEquals("http://localhost:3000", InputResolver.resolve("localhost:3000", SEARCH));
        assertEquals("http://a.b/c d", InputResolver.resolve("http://a.b/c d", SEARCH));
    }

    @Test
    public void everythingElseIsASearch() {
        assertEquals(SEARCH + "hello+world", InputResolver.resolve("  hello world ", SEARCH));
        assertEquals(SEARCH + "cats+%26+dogs", InputResolver.resolve("cats & dogs", SEARCH));
        assertEquals(SEARCH + "3.14", InputResolver.resolve("3.14", SEARCH));
        assertEquals(SEARCH + "foo", InputResolver.resolve("foo", SEARCH));
    }

    @Test
    public void scriptAddressesAreSearchedNotOpened() {
        assertEquals(SEARCH + "javascript%3Aalert%281%29", InputResolver.resolve("javascript:alert(1)", SEARCH));
    }

    @Test
    public void emptyInput() {
        assertNull(InputResolver.resolve("   ", SEARCH));
        assertNull(InputResolver.resolve(null, SEARCH));
    }
}
