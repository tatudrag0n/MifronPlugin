package org.server.mifron;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class XpMathTest {

    @Test
    void level30Is1395TotalXp() {
        assertEquals(1395, XpMath.totalXpForLevel(30));
    }

    @Test
    void totalXpRoundTripsThroughLevelAndProgress() {
        for (int total : new int[] {0, 1, 7, 100, 352, 1395, 1507, 5000, 20000}) {
            int level = XpMath.levelForTotalXp(total);
            float progress = XpMath.progressForTotalXp(total);
            int back = XpMath.totalXp(level, progress);
            assertTrue(Math.abs(back - total) <= 1,
                "total=" + total + " level=" + level + " progress=" + progress + " back=" + back);
        }
    }


    @Test
    void recordingAllXpLeavesZero() {
        int total = XpMath.totalXp(30, 0f);
        int remaining = total - 1395;
        assertEquals(0, remaining);
        assertEquals(0, XpMath.levelForTotalXp(remaining));
    }
}
