package com.simpleandroid.streambrowser.blocklist;

import java.util.Arrays;
import java.util.Collection;

/**
 * A compact set of host names for block lists with hundreds of thousands of entries.
 * <p>
 * It does not keep the names. It keeps a 64-bit hash of each name in one sorted array (8 bytes per name instead of
 * about 80 for a String) and looks names up with a binary search. Two different names with the same hash would
 * need about 4 billion names in the set before a wrong match becomes likely, so for block lists it is exact.
 * <p>
 * The set never changes after it was built, so it can be read from any thread. Plain Java (no Android classes)
 * so it can be unit tested on the JVM.
 */
public final class DomainSet {

    public static final DomainSet EMPTY = new DomainSet(new long[0]);

    /** Sorted, without duplicates. */
    private final long[] hashes;

    private DomainSet(long[] hashes) {
        this.hashes = hashes;
    }

    public int size() {
        return hashes.length;
    }

    public boolean isEmpty() {
        return hashes.length == 0;
    }

    /** @param domain a host name in lower case, as it was added */
    public boolean contains(String domain) {
        if (hashes.length == 0 || domain == null) return false;
        return Arrays.binarySearch(hashes, hash(domain)) >= 0;
    }

    /** 64-bit FNV-1a with a final mixing step (so similar names do not get similar hashes). */
    public static long hash(String text) {
        long h = 0xcbf29ce484222325L;
        for (int i = 0; i < text.length(); i++) {
            h ^= text.charAt(i);
            h *= 0x100000001b3L;
        }
        h ^= h >>> 33;
        h *= 0xff51afd7ed558ccdL;
        h ^= h >>> 33;
        h *= 0xc4ceb9fe1a85ec53L;
        h ^= h >>> 33;
        return h;
    }

    /** A set with the names of all given sets. */
    public static DomainSet merge(Collection<DomainSet> sets) {
        int total = 0;
        for (DomainSet set : sets) total += set.hashes.length;
        long[] all = new long[total];
        int position = 0;
        for (DomainSet set : sets) {
            System.arraycopy(set.hashes, 0, all, position, set.hashes.length);
            position += set.hashes.length;
        }
        return fromUnsorted(all, total);
    }

    private static DomainSet fromUnsorted(long[] values, int length) {
        if (length == 0) return EMPTY;
        Arrays.sort(values, 0, length);
        int unique = 0;
        for (int i = 0; i < length; i++) {
            if (unique == 0 || values[i] != values[unique - 1]) {
                values[unique++] = values[i];
            }
        }
        return new DomainSet(Arrays.copyOf(values, unique));
    }

    /** Collects names, then builds the set. */
    public static final class Builder {

        private long[] buffer = new long[1024];

        private int size = 0;

        public void add(String domain) {
            if (size == buffer.length) buffer = Arrays.copyOf(buffer, buffer.length * 2);
            buffer[size++] = hash(domain);
        }

        public DomainSet build() {
            return fromUnsorted(buffer, size);
        }
    }

}
