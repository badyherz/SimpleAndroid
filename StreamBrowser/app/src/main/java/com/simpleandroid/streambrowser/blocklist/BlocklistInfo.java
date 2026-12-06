package com.simpleandroid.streambrowser.blocklist;

/** One block list the user added: where it comes from and what was imported from it. */
public final class BlocklistInfo {

    private final String id;

    private final String url;

    private final String name;

    private final int domainCount;

    private final long updated;

    public BlocklistInfo(String id, String url, String name, int domainCount, long updated) {
        this.id = id;
        this.url = url;
        this.name = name;
        this.domainCount = domainCount;
        this.updated = updated;
    }

    /** Names the file of the list; the same address always gives the same id. */
    public String getId() {
        return id;
    }

    public String getUrl() {
        return url;
    }

    public String getName() {
        return name;
    }

    /** Number of different host names of the list. */
    public int getDomainCount() {
        return domainCount;
    }

    /** When the list was downloaded (System.currentTimeMillis). */
    public long getUpdated() {
        return updated;
    }

    public BlocklistInfo withDomainCount(int count) {
        return new BlocklistInfo(id, url, name, count, updated);
    }
}
