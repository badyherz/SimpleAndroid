package com.simpleandroid.streambrowser.screens.settings;

import com.simpleandroid.streambrowser.utils.UrlUtils;

/**
 * Search engines for the address bar and the home button. Plain Java (no Android classes).
 */
public enum SearchEngine {

    BRAVE("brave", "Brave Search", "https://search.brave.com/", "https://search.brave.com/search?q=", "search.brave.com"),
    DUCKDUCKGO("duckduckgo", "DuckDuckGo", "https://duckduckgo.com/", "https://duckduckgo.com/?q=", "duckduckgo.com"),
    GOOGLE("google", "Google", "https://www.google.com/", "https://www.google.com/search?q=", "www.google.com");

    public static final SearchEngine DEFAULT = BRAVE;

    private final String id;
    private final String title;
    private final String homeUrl;
    private final String searchPrefix;
    private final String host;

    SearchEngine(String id, String title, String homeUrl, String searchPrefix, String host) {
        this.id = id;
        this.title = title;
        this.homeUrl = homeUrl;
        this.searchPrefix = searchPrefix;
        this.host = host;
    }

    public String getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getHomeUrl() {
        return homeUrl;
    }

    /** The search URL up to the query; the encoded query is appended. */
    public String getSearchPrefix() {
        return searchPrefix;
    }

    public static SearchEngine fromId(String id) {
        for (SearchEngine engine : values()) {
            if (engine.id.equals(id)) return engine;
        }
        return DEFAULT;
    }

    /** True if the page belongs to one of the search engines (links on such pages may leave the site). */
    public static boolean isSearchPage(String url) {
        String pageHost = UrlUtils.getHostFromURL(url);
        if (pageHost.isEmpty()) return false;
        for (SearchEngine engine : values()) {
            if (pageHost.equals(engine.host) || pageHost.endsWith("." + engine.host)) return true;
        }
        return false;
    }

}
