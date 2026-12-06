package com.simpleandroid.streambrowser.blocklist;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;

public class DomainSetTest {

    private static DomainSet setOf(String... domains) {
        DomainSet.Builder builder = new DomainSet.Builder();
        for (String domain : domains) builder.add(domain);
        return builder.build();
    }

    @Test
    public void findsWhatWasAdded() {
        DomainSet set = setOf("ads.example.com", "tracker.example.net");
        assertTrue(set.contains("ads.example.com"));
        assertTrue(set.contains("tracker.example.net"));
        assertFalse(set.contains("example.com"));
        assertFalse(set.contains("ads.example.com.evil.org"));
        assertFalse(set.contains(null));
    }

    @Test
    public void duplicatesCountOnce() {
        DomainSet set = setOf("a.example.com", "b.example.com", "a.example.com", "a.example.com");
        assertEquals(2, set.size());
    }

    @Test
    public void emptySetFindsNothing() {
        assertTrue(DomainSet.EMPTY.isEmpty());
        assertFalse(DomainSet.EMPTY.contains("a.example.com"));
        assertTrue(setOf().isEmpty());
    }

    @Test
    public void mergeJoinsSetsWithoutDuplicates() {
        DomainSet merged = DomainSet.merge(Arrays.asList(
                setOf("a.example.com", "b.example.com"),
                setOf("b.example.com", "c.example.com"),
                DomainSet.EMPTY));
        assertEquals(3, merged.size());
        assertTrue(merged.contains("a.example.com"));
        assertTrue(merged.contains("c.example.com"));
        assertTrue(DomainSet.merge(Arrays.<DomainSet>asList()).isEmpty());
    }

    @Test
    public void growsPastTheStartSize() {
        DomainSet.Builder builder = new DomainSet.Builder();
        for (int i = 0; i < 50_000; i++) builder.add("host" + i + ".example.com");
        DomainSet set = builder.build();
        assertEquals(50_000, set.size());
        assertTrue(set.contains("host0.example.com"));
        assertTrue(set.contains("host49999.example.com"));
        assertFalse(set.contains("host50000.example.com"));
    }
}
