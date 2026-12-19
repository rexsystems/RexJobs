package me.rexsystems.rexJobs.protection;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProtectionTest {

    @Test
    void packingRoundTripsAllHeights() {
        for (int y = -64; y < 320; y += 7) {
            for (int x = -20; x < 20; x += 3) {
                int packed = BlockPositions.pack(x, y, -x);
                assertEquals(x & 15, BlockPositions.x(packed));
                assertEquals(-x & 15, BlockPositions.z(packed));
                assertEquals(y, BlockPositions.y(packed));
            }
        }
        assertTrue(BlockPositions.pack(0, 0, 0) != BlockPositions.pack(0, 1, 0));
    }

    @Test
    void sortedSetAddsRemovesAndDeduplicates() {
        SortedIntSet set = new SortedIntSet(new int[]{9, 3, 3, 7});
        assertEquals(3, set.size());
        assertTrue(set.add(5));
        assertFalse(set.add(5));
        assertTrue(set.contains(7));
        assertTrue(set.remove(7));
        assertFalse(set.remove(7));
        assertArrayEquals(new int[]{3, 5, 9}, set.toArray());
        for (int i = 100; i < 200; i++) {
            set.add(i);
        }
        assertEquals(103, set.size());
    }

    @Test
    void recentKeysExpire() {
        RecentKeys keys = new RecentKeys(100);
        keys.mark("a", 0, 1000);
        assertTrue(keys.active("a", 999));
        assertFalse(keys.active("a", 1000));
        assertFalse(keys.active("b", 0));
        keys.mark("c", 0, 0);
        assertFalse(keys.active("c", 0), "zero duration never marks");
    }
}
