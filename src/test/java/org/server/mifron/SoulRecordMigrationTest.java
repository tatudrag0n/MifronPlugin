package org.server.mifron;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class SoulRecordMigrationTest {

    @Test
    void stripsOnlyLegacyEnchantLoreLines() {
        List<String> lore = new java.util.ArrayList<>();
        lore.add("§7説明行");
        for (String name : SoulRecordMigration.LEGACY_ENCHANT_NAMES) {
            lore.add("§d" + name + " III");
        }
        lore.add("§d別の表示名 I");
        lore.add("§8繁栄の時代の遺物");

        List<String> kept = SoulRecordMigration.stripLegacyEnchantLore(lore);

        assertEquals(List.of("§7説明行", "§d別の表示名 I", "§8繁栄の時代の遺物"), kept);
    }

    @Test
    void nullAndEmptyLoreStayEmpty() {
        assertTrue(SoulRecordMigration.stripLegacyEnchantLore(null).isEmpty());
        assertTrue(SoulRecordMigration.stripLegacyEnchantLore(List.of()).isEmpty());
    }

    @Test
    void legacyIdsAndNamesArePaired() {
        assertEquals(SoulRecordMigration.LEGACY_ENCHANT_IDS.size(),
            SoulRecordMigration.LEGACY_ENCHANT_NAMES.size());
        assertEquals(4, SoulRecordMigration.LEGACY_ENCHANT_IDS.size());
    }
}
