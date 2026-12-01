package com.int16stone;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ConnectorIndexTest {
    private final ConnectorIndex<String> index = new ConnectorIndex<>();
    private final UUID id = UUID.randomUUID();

    @Test
    void secondEntryNeverReplacesFirst() {
        index.add(id, "a");
        index.add(id, "b");
        assertEquals("a", index.find(id, t -> true));
    }

    @Test
    void removingFirstPromotesSecond() {
        index.add(id, "a");
        index.add(id, "b");
        assertTrue(index.remove(id, "a"));
        assertEquals("b", index.find(id, t -> true));
    }

    @Test
    void removingSecondLeavesFirst() {
        index.add(id, "a");
        index.add(id, "b");
        index.remove(id, "b");
        assertEquals("a", index.find(id, t -> true));
        assertFalse(index.remove(id, "b"));
    }

    @Test
    void findSkipsDead() {
        index.add(id, "a");
        index.add(id, "b");
        assertEquals("b", index.find(id, t -> !t.equals("a")));
        assertNull(index.find(UUID.randomUUID(), t -> true));
    }

    @Test
    void shadowsListOnlyLaterAliveEntries() {
        index.add(id, "a");
        index.add(id, "b");
        index.add(id, "c");
        index.add(UUID.randomUUID(), "x");
        assertEquals(List.of("b", "c"), index.shadows(t -> true));
        assertEquals(List.of("c"), index.shadows(t -> !t.equals("a")));
        assertEquals(4, index.all().size());
    }
}
