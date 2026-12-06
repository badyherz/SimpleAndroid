package com.simpleandroid.streambrowser.screens.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SearchEngineTest {

    @Test
    public void braveIsTheDefault() {
        assertEquals(SearchEngine.BRAVE, SearchEngine.DEFAULT);
        assertEquals(SearchEngine.BRAVE, SearchEngine.fromId("unknown"));
        assertEquals("https://search.brave.com/", SearchEngine.BRAVE.getHomeUrl());
    }

    @Test
    public void recognizesSearchPages() {
        assertTrue(SearchEngine.isSearchPage("https://search.brave.com/search?q=x"));
        assertTrue(SearchEngine.isSearchPage("https://duckduckgo.com/?q=x"));
        assertFalse(SearchEngine.isSearchPage("https://example.com/"));
        assertFalse(SearchEngine.isSearchPage(null));
    }
}
