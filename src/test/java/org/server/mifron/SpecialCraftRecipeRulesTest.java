package org.server.mifron;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

/** 高度な作業台の特殊クラフト（カタログとレシピ照合）の純粋ルールテスト。 */
class SpecialCraftRecipeRulesTest {

    private static Material[] grid(Material... cells) {
        Material[] grid = new Material[9];
        for (int i = 0; i < cells.length && i < 9; i++) {
            grid[i] = cells[i];
        }
        return grid;
    }

    @Test
    void catalogKeepsOnlyTheFiveChosenCrafts() {
        // 移行した現代技術ツール4種のみ（狙撃弓・連射式弩弓・投網は2026-12-21削除）。
        assertEquals(4, SpecialCraftCatalog.all().size());
        for (String moved : new String[] {"hookshot", "jetpack", "skates", "flamethrower"}) {
            assertNotNull(SpecialCraftCatalog.byId(moved), "移行ツールが無い: " + moved);
        }
        assertTrue(SpecialCraftCatalog.byId("flamethrower").displayName().contains("火炎放射器"));
        Set<String> ids = new HashSet<>();
        for (SpecialCraftCatalog.Def def : SpecialCraftCatalog.all()) {
            assertNotNull(def.id(), "id は必須");
            assertTrue(ids.add(def.id()), "id が重複している: " + def.id());
            assertNotNull(def.material(), "完成品の素材が無い: " + def.id());
            assertFalse(def.lore().isEmpty(), "説明文が無い: " + def.id());
            assertNotNull(def.recipe(), "レシピが無い: " + def.id());
        }
        // バニラやレリックで代替できるものは残さない。
        for (String removed : new String[] {"fireproof_cloak", "safety_harness", "artisan_apron",
            "deep_diver_helm", "wind_feather", "portable_crafting_table", "portable_ender_chest",
            "campfire_kit", "folding_boat", "scaffold_pack", "field_bandage", "antidote_honey",
            "sniper_bow", "repeating_crossbow", "throw_net",
            "repair_hammer", "harvest_scythe", "blow_dart", "smoke_bomb", "spider_lens", "frost_vial"}) {
            assertNull(SpecialCraftCatalog.byId(removed), "削除したはずのIDが残っている: " + removed);
        }
    }

    @Test
    void shapedRecipeMatchesAnywhereInTheTable() {
        SpecialCraftCatalog.Recipe hook = SpecialCraftCatalog.byId("hookshot").recipe();
        // 左上に置いた場合（鉄 鉄 / 鉄 釣竿）
        assertTrue(SpecialCraftRecipeRules.matches(hook,
            grid(Material.IRON_INGOT, Material.IRON_INGOT, null,
                Material.IRON_INGOT, Material.FISHING_ROD, null,
                null, null, null)));
        // 右下にずらした場合
        assertTrue(SpecialCraftRecipeRules.matches(hook,
            grid(null, Material.IRON_INGOT, Material.IRON_INGOT,
                null, Material.IRON_INGOT, Material.FISHING_ROD,
                null, null, null)));
        // 別物を混ぜると成立しない
        assertFalse(SpecialCraftRecipeRules.matches(hook,
            grid(Material.IRON_INGOT, Material.DIRT, null,
                Material.IRON_INGOT, Material.FISHING_ROD, null,
                null, null, null)));
        // 素材が足りない
        assertFalse(SpecialCraftRecipeRules.matches(hook,
            grid(Material.IRON_INGOT, Material.IRON_INGOT, null,
                Material.IRON_INGOT, null, null)));
    }

    @Test
    void shapelessRecipeIgnoresOrder() {
        SpecialCraftCatalog.Recipe net = new SpecialCraftCatalog.Recipe(true, null,
            new Material[] {Material.STRING, Material.STRING, Material.IRON_BARS});
        assertTrue(SpecialCraftRecipeRules.matches(net,
            grid(Material.STRING, Material.STRING, Material.IRON_BARS)));
        assertTrue(SpecialCraftRecipeRules.matches(net,
            grid(null, Material.IRON_BARS, null,
                Material.STRING, null, Material.STRING)));
        // 余分な材料があると成立しない
        assertFalse(SpecialCraftRecipeRules.matches(net,
            grid(Material.STRING, Material.STRING, Material.IRON_BARS, Material.STICK)));
        // 足りない
        assertFalse(SpecialCraftRecipeRules.matches(net, grid(Material.STRING)));
    }

    @Test
    void duplicateIngredientsNeedTheSameCount() {
        SpecialCraftCatalog.Recipe net = new SpecialCraftCatalog.Recipe(true, null,
            new Material[] {Material.STRING, Material.STRING, Material.IRON_BARS});
        assertTrue(SpecialCraftRecipeRules.matches(net,
            grid(Material.STRING, Material.STRING, Material.IRON_BARS)));
        assertFalse(SpecialCraftRecipeRules.matches(net,
            grid(Material.STRING, Material.IRON_BARS, Material.IRON_BARS)));
    }

    @Test
    void everyRecipeMatchesItsOwnIngredients() {
        for (SpecialCraftCatalog.Def def : SpecialCraftCatalog.all()) {
            Material[] grid;
            if (def.recipe().shapeless()) {
                grid = new Material[9];
                int slot = 0;
                for (Material material : def.recipe().ingredients()) {
                    if (material != null) {
                        grid[slot] = material;
                        slot++;
                    }
                }
            } else {
                grid = def.recipe().pattern().clone();
            }
            assertEquals(def.id(), SpecialCraftRecipeRules.findMatch(SpecialCraftCatalog.all(), grid),
                "自分のレシピで一致しない（または別レシピと衝突）: " + def.id());
        }
    }

    @Test
    void emptyTableMatchesNothing() {
        assertNull(SpecialCraftRecipeRules.findMatch(SpecialCraftCatalog.all(), new Material[9]));
        assertNull(SpecialCraftRecipeRules.findMatch(SpecialCraftCatalog.all(),
            grid(Material.DIRT)));
    }

    @Test
    void unknownIdReturnsNull() {
        assertNull(SpecialCraftCatalog.byId("does_not_exist"));
        assertNull(SpecialCraftCatalog.byId(null));
    }

    @Test
    void shapeNormalizationTrimsEmptyRowsAndColumns() {
        SpecialCraftRecipeRules.Shape shape = SpecialCraftRecipeRules.shape(
            grid(null, null, null,
                null, Material.STICK, null));
        assertEquals(1, shape.rows());
        assertEquals(1, shape.cols());
        assertEquals(Material.STICK, shape.cells()[0]);

        SpecialCraftRecipeRules.Shape empty = SpecialCraftRecipeRules.shape(new Material[9]);
        assertTrue(empty.isEmpty());
    }
}
