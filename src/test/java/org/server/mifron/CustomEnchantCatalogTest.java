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
    void bundledDefinitionsAreTenProvisional() throws Exception {
        CustomEnchantCatalog catalog = loadBundled();
        assertEquals(10, catalog.size());
        for (CustomEnchantCatalog.Def def : catalog.all()) {
            assertTrue(def.provisional(), "初期定義は仮定義のはず: " + def.id());
            assertTrue(def.maxLevel() >= 1, "max-level が不正: " + def.id());
            assertFalse(def.targets().isEmpty(), "targets が空: " + def.id());
            assertFalse(def.effectType().isBlank(), "effect.type が空: " + def.id());
        }
    }

    @Test
    void targetsMatchItemKinds() throws Exception {
        CustomEnchantCatalog catalog = loadBundled();
        CustomEnchantCatalog.Def mining = catalog.byId("mining_boost");
        assertNotNull(mining);
        assertTrue(CustomEnchantCatalog.canApply(mining, Material.IRON_PICKAXE));
        assertFalse(CustomEnchantCatalog.canApply(mining, Material.IRON_SWORD));
        CustomEnchantCatalog.Def fall = catalog.byId("fall_cushion");
        assertTrue(CustomEnchantCatalog.canApply(fall, Material.NETHERITE_BOOTS));
        assertFalse(CustomEnchantCatalog.canApply(fall, Material.NETHERITE_HELMET));
        // axe は pickaxe を含まない
        assertFalse(CustomEnchantCatalog.matchesTarget("axe", Material.IRON_PICKAXE));
        assertTrue(CustomEnchantCatalog.matchesTarget("axe", Material.IRON_AXE));
    }

    @Test
    void encodeDecodeRoundTripsAndIgnoresBrokenEntries() {
        Map<String, Integer> levels = Map.of("mining_boost", 2, "lifesteal", 1);
        assertEquals(levels, CustomEnchantCatalog.decode(CustomEnchantCatalog.encode(levels)));
        assertEquals(Map.of("a", 1), CustomEnchantCatalog.decode("a:1,broken,c:x,d:0"));
        assertTrue(CustomEnchantCatalog.decode(null).isEmpty());
        assertTrue(CustomEnchantCatalog.decode("").isEmpty());
    }
}
