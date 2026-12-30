package org.server.mifron;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

/** 独自エンチャント定義（YAML駆動）の純粋ルールテスト。 */
class CustomEnchantCatalogTest {

    private CustomEnchantCatalog loadBundled() throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        try (InputStream stream = getClass().getResourceAsStream("/custom-enchants.yml")) {
            assertNotNull(stream, "custom-enchants.yml が同梱されていない");
            config.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
        }
        CustomEnchantCatalog catalog = new CustomEnchantCatalog();
        catalog.load(config);
        return catalog;
    }

    @Test
    void bundledDefinitionsAreOnlyOwnerApprovedFive() throws Exception {
        CustomEnchantCatalog catalog = loadBundled();
        assertEquals(5, catalog.size());
        for (CustomEnchantCatalog.Def def : catalog.all()) {
            assertTrue(def.provisional(), "provisional 維持のはず: " + def.id());
            assertTrue(def.maxLevel() >= 1, "max-level が不正: " + def.id());
            assertFalse(def.targets().isEmpty(), "targets が空: " + def.id());
            assertFalse(def.effectType().isBlank(), "effect.type が空: " + def.id());
        }
    }

    @Test
    void targetsMatchItemKinds() throws Exception {
        CustomEnchantCatalog catalog = loadBundled();
        CustomEnchantCatalog.Def lifesteal = catalog.byId("lifesteal");
        assertNotNull(lifesteal);
        assertEquals("吸血", lifesteal.name());
        assertTrue(CustomEnchantCatalog.canApply(lifesteal, Material.IRON_SWORD));
        assertTrue(CustomEnchantCatalog.canApply(lifesteal, Material.IRON_AXE));
        assertFalse(CustomEnchantCatalog.canApply(lifesteal, Material.IRON_PICKAXE));
        // axe は pickaxe を含まない
        assertFalse(CustomEnchantCatalog.matchesTarget("axe", Material.IRON_PICKAXE));
        assertTrue(CustomEnchantCatalog.matchesTarget("axe", Material.IRON_AXE));
        // 削除済み仮定義は残っていない
        for (String removed : new String[] {"mining_boost", "ore_sense", "smelt_efficiency",
                "durability_reinforce", "lightweight", "shockwave", "deep_breath",
                "fall_cushion", "xp_amplify"}) {
            assertTrue(catalog.byId(removed) == null, "仮定義が残っている: " + removed);
        }
    }

    @Test
    void immortalIsOwnerDefinedAndAppliesToAll() throws Exception {
        CustomEnchantCatalog catalog = loadBundled();
        CustomEnchantCatalog.Def immortal = catalog.byId("immortal");
        assertNotNull(immortal);
        assertEquals("不滅", immortal.name());
        assertEquals("immortal_material", immortal.effectType());
        assertEquals(1, immortal.maxLevel());
        assertTrue(CustomEnchantCatalog.canApply(immortal, Material.IRON_INGOT));
        assertTrue(CustomEnchantCatalog.canApply(immortal, Material.DIAMOND_PICKAXE));
        assertTrue(catalog.hasEffectType(Map.of("immortal", 1), "immortal_material"));
        assertFalse(catalog.hasEffectType(Map.of("lifesteal", 1), "immortal_material"));
        assertFalse(catalog.hasEffectType(Map.of(), "immortal_material"));
        assertFalse(catalog.hasEffectType(null, "immortal_material"));
    }

    @Test
    void smeltingIsOwnerDefinedAndConvertsRawOres() throws Exception {
        CustomEnchantCatalog catalog = loadBundled();
        CustomEnchantCatalog.Def smelting = catalog.byId("smelting");
        assertNotNull(smelting);
        assertEquals("精錬", smelting.name());
        assertEquals("smelt_drops", smelting.effectType());
        assertEquals(1, smelting.maxLevel());
        assertTrue(CustomEnchantCatalog.canApply(smelting, Material.IRON_PICKAXE));
        assertFalse(CustomEnchantCatalog.canApply(smelting, Material.IRON_SWORD));
        assertEquals(Material.IRON_INGOT, CustomEnchantFeature.smeltedForm(Material.RAW_IRON));
        assertEquals(Material.GOLD_INGOT, CustomEnchantFeature.smeltedForm(Material.RAW_GOLD));
        assertEquals(Material.COPPER_INGOT, CustomEnchantFeature.smeltedForm(Material.RAW_COPPER));
        assertTrue(CustomEnchantFeature.smeltedForm(Material.DIAMOND) == null);
        assertTrue(CustomEnchantFeature.smeltedForm(Material.IRON_ORE) == null);
    }

    @Test
    void lavaWalkerAndLeapingAreOwnerDefinedBoots() throws Exception {
        CustomEnchantCatalog catalog = loadBundled();
        CustomEnchantCatalog.Def lava = catalog.byId("lava_walker");
        assertNotNull(lava);
        assertEquals("溶岩渡り", lava.name());
        assertEquals("lava_walker", lava.effectType());
        assertTrue(CustomEnchantCatalog.canApply(lava, Material.NETHERITE_BOOTS));
        assertFalse(CustomEnchantCatalog.canApply(lava, Material.NETHERITE_HELMET));
        CustomEnchantCatalog.Def leaping = catalog.byId("leaping");
        assertNotNull(leaping);
        assertEquals("跳躍", leaping.name());
        assertEquals("jump_boost", leaping.effectType());
        assertEquals(3, leaping.maxLevel());
        assertTrue(CustomEnchantCatalog.canApply(leaping, Material.IRON_BOOTS));
        assertFalse(CustomEnchantCatalog.canApply(leaping, Material.IRON_SWORD));
    }

    @Test
    void encodeDecodeRoundTripsAndIgnoresBrokenEntries() {
        Map<String, Integer> levels = Map.of("immortal", 1, "lifesteal", 2);
        assertEquals(levels, CustomEnchantCatalog.decode(CustomEnchantCatalog.encode(levels)));
        assertEquals(Map.of("a", 1), CustomEnchantCatalog.decode("a:1,broken,c:x,d:0"));
        assertTrue(CustomEnchantCatalog.decode(null).isEmpty());
        assertTrue(CustomEnchantCatalog.decode("").isEmpty());
    }
}
