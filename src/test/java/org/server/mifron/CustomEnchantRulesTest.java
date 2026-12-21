package org.server.mifron;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.server.mifron.CustomEnchantRules.Kind;

class CustomEnchantRulesTest {

    @Test
    void levelsClampToMax() {
        assertEquals(3, CustomEnchantRules.clampLevel(Kind.SOUL_EATER, 99));
        assertEquals(2, CustomEnchantRules.clampLevel(Kind.COPPER_RESONANCE, 5));
        assertEquals(5, CustomEnchantRules.clampLevel(Kind.ARTIFICE_BANE, 5));
        assertEquals(1, CustomEnchantRules.clampLevel(Kind.INSCRIPTION, 0));
    }

    @Test
    void mergedLevelFollowsVanillaAnvilRules() {
        assertEquals(2, CustomEnchantRules.mergedLevel(Kind.SOUL_EATER, 0, 2));
        assertEquals(3, CustomEnchantRules.mergedLevel(Kind.SOUL_EATER, 2, 2));
        assertEquals(3, CustomEnchantRules.mergedLevel(Kind.SOUL_EATER, 3, 3));
        assertEquals(3, CustomEnchantRules.mergedLevel(Kind.SOUL_EATER, 1, 3));
        assertEquals(2, CustomEnchantRules.mergedLevel(Kind.SOUL_EATER, 2, 1));
    }

    @Test
    void inscriptionChanceIsTenPercentPerLevel() {
        assertEquals(0.10, CustomEnchantRules.inscriptionChance(1), 1e-9);
        assertEquals(0.30, CustomEnchantRules.inscriptionChance(3), 1e-9);
        assertEquals(1, CustomEnchantRules.INSCRIPTION_XP_COST);
    }

    @Test
    void resonanceStaysSmallWithCooldown() {
        assertEquals(0.10, CustomEnchantRules.resonanceChance(1), 1e-9);
        assertEquals(0.20, CustomEnchantRules.resonanceChance(2), 1e-9);
        assertTrue(CustomEnchantRules.resonanceDamage(2) <= 4.0);
        assertTrue(CustomEnchantRules.RESONANCE_COOLDOWN_MS >= 2000L);
        assertTrue(CustomEnchantRules.RESONANCE_RADIUS <= 4.0);
    }

    @Test
    void artificeMultiplierIsFifteenPercentPerLevel() {
        assertEquals(1.15, CustomEnchantRules.artificeMultiplier(1), 1e-9);
        assertEquals(1.75, CustomEnchantRules.artificeMultiplier(5), 1e-9);
        assertTrue(CustomEnchantRules.isArtifice("WARDEN"));
        assertTrue(CustomEnchantRules.isArtifice("CREEPER"));
        assertFalse(CustomEnchantRules.isArtifice("ZOMBIE"));
        assertFalse(CustomEnchantRules.isArtifice(null));
    }

    @Test
    void gearKindDetection() {
        assertTrue(CustomEnchantRules.gearIsWeapon("iron_katana"));
        assertTrue(CustomEnchantRules.gearIsWeapon("mithril_dagger"));
        assertTrue(CustomEnchantRules.gearIsArmor("titanium_chest"));
        assertFalse(CustomEnchantRules.gearIsWeapon("iron_ingot"));
        assertFalse(CustomEnchantRules.gearIsArmor(null));
    }
}
