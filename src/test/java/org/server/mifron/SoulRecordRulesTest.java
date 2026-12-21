package org.server.mifron;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SoulRecordRulesTest {

    @Test
    void level30Is1395TotalXp() {
        assertEquals(1395, SoulRecordRules.totalXpForLevel(30));
        assertEquals(SoulRecordRules.MAX_STORED_XP, SoulRecordRules.totalXpForLevel(30));
    }

    @Test
    void totalXpRoundTripsThroughLevelAndProgress() {
        for (int total : new int[] {0, 1, 7, 100, 352, 1395, 1507, 5000, 20000}) {
            int level = SoulRecordRules.levelForTotalXp(total);
            float progress = SoulRecordRules.progressForTotalXp(total);
            int back = SoulRecordRules.totalXp(level, progress);
            assertTrue(Math.abs(back - total) <= 1,
                "total=" + total + " level=" + level + " progress=" + progress + " back=" + back);
        }
    }

    @Test
    void recordAmountCapsAtMaxAndNeverNegative() {
        assertEquals(0, SoulRecordRules.recordAmount(0));
        assertEquals(0, SoulRecordRules.recordAmount(-50));
        assertEquals(500, SoulRecordRules.recordAmount(500));
        assertEquals(1395, SoulRecordRules.recordAmount(1395));
        assertEquals(1395, SoulRecordRules.recordAmount(99999));
    }

    @Test
    void recordingAllXpLeavesZero() {
        int total = SoulRecordRules.totalXp(30, 0f);
        int remaining = total - SoulRecordRules.recordAmount(total);
        assertEquals(0, remaining);
        assertEquals(0, SoulRecordRules.levelForTotalXp(remaining));
    }
}
