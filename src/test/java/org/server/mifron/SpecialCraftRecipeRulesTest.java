package org.server.mifron;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 高度クラフト（YAMLカタログとレシピ照合）の純粋ルールテスト。 */
class SpecialCraftRecipeRulesTest {

    @BeforeAll
    static void loadCatalog() throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        try (InputStream stream = SpecialCraftRecipeRulesTest.class
            .getResourceAsStream("/special-crafts.yml")) {
            assertNotNull(stream, "special-crafts.yml が同梱されていない");
            config.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
        }
        SpecialCraftCatalog.loadFrom(config);
    }

    private static List<Set<String>> grid(String... cells) {
        List<Set<String>> grid = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            grid.add(i < cells.length && cells[i] != null ? Set.of(cells[i]) : null);
        }
        return grid;
    }

    @Test
    void catalogHasExistingFourPlusSixProvisional() {
        assertEquals(10, SpecialCraftCatalog.all().size());
        for (String moved : new String[] {"hookshot", "jetpack", "skates", "flamethrower"}) {
            assertNotNull(SpecialCraftCatalog.byId(moved), "移行ツールが無い: " + moved);
            assertFalse(SpecialCraftCatalog.byId(moved).provisional(),
                "既存品が仮定義扱いになっている: " + moved);
        }
        long provisional = SpecialCraftCatalog.all().stream()
            .filter(SpecialCraftCatalog.Def::provisional).count();
        assertEquals(6, provisional, "新規仮定義は6件のはず");
        assertTrue(SpecialCraftCatalog.byId("flamethrower").displayName().contains("火炎放射器"));
        Set<String> ids = new HashSet<>();
        for (SpecialCraftCatalog.Def def : SpecialCraftCatalog.all()) {
            assertNotNull(def.id(), "id は必須");
            assertTrue(ids.add(def.id()), "id が重複している: " + def.id());
            assertNotNull(def.material(), "完成品の素材が無い: " + def.id());
            assertFalse(def.lore().isEmpty(), "説明文が無い: " + def.id());
            assertNotNull(def.recipe(), "レシピが無い: " + def.id());
        }
        for (String removed : new String[] {"sniper_bow", "repeating_crossbow", "throw_net"}) {
            assertNull(SpecialCraftCatalog.byId(removed), "削除したはずのIDが残っている: " + removed);
        }
    }

    @Test
    void unusedOresAreConnectedAsIngredients() {
        Set<String> tokens = new HashSet<>();
        for (SpecialCraftCatalog.Def def : SpecialCraftCatalog.all()) {
            if (def.recipe().pattern() != null) {
                for (String token : def.recipe().pattern()) {
                    if (token != null) tokens.add(token);
                }
            }
            if (def.recipe().ingredients() != null) {
                tokens.addAll(List.of(def.recipe().ingredients()));
            }
        }
        for (String ore : new String[] {"custom:tin_ingot", "custom:zinc_ingot",
            "custom:lead_ingot", "custom:platinum_ingot"}) {
            assertTrue(tokens.contains(ore), "用途なし鉱石が材料に接続されていない: " + ore);
        }
    }

    @Test
    void shapedRecipeMatchesAnywhereInTheTable() {
        SpecialCraftCatalog.Recipe hook = SpecialCraftCatalog.byId("hookshot").recipe();
        assertTrue(SpecialCraftRecipeRules.matches(hook,
            grid("iron_ingot", "iron_ingot", null,
                "iron_ingot", "fishing_rod", null)));
        assertTrue(SpecialCraftRecipeRules.matches(hook,
            grid(null, "iron_ingot", "iron_ingot",
                null, "iron_ingot", "fishing_rod")));
        assertFalse(SpecialCraftRecipeRules.matches(hook,
            grid("iron_ingot", "dirt", null,
                "iron_ingot", "fishing_rod", null)));
        assertFalse(SpecialCraftRecipeRules.matches(hook,
            grid("iron_ingot", "iron_ingot", null,
                "iron_ingot", null, null)));
    }

    @Test
    void shapelessRecipeIgnoresOrderAndCountsDuplicates() {
        SpecialCraftCatalog.Recipe bronze = SpecialCraftCatalog.byId("bronze_ingot").recipe();
        assertTrue(SpecialCraftRecipeRules.matches(bronze,
            grid("custom:tin_ingot", "copper_ingot", "copper_ingot")));
        assertTrue(SpecialCraftRecipeRules.matches(bronze,
            grid(null, "copper_ingot", "custom:tin_ingot",
                null, "copper_ingot", null)));
        assertFalse(SpecialCraftRecipeRules.matches(bronze,
            grid("custom:tin_ingot", "copper_ingot")));
        assertFalse(SpecialCraftRecipeRules.matches(bronze,
            grid("custom:tin_ingot", "copper_ingot", "copper_ingot", "stick")));
    }

    @Test
    void everyRecipeMatchesItsOwnIngredients() {
        for (SpecialCraftCatalog.Def def : SpecialCraftCatalog.all()) {
            List<Set<String>> grid = new ArrayList<>();
            for (int i = 0; i < 9; i++) {
                grid.add(null);
            }
            if (def.recipe().shapeless()) {
                int slot = 0;
                for (String token : def.recipe().ingredients()) {
                    grid.set(slot++, Set.of(token));
                }
            } else {
                for (int i = 0; i < 9; i++) {
                    String token = def.recipe().pattern()[i];
                    grid.set(i, token == null ? null : Set.of(token));
                }
            }
            assertEquals(def.id(), SpecialCraftRecipeRules.findMatch(SpecialCraftCatalog.all(), grid),
                "自分のレシピで一致しない（または別レシピと衝突）: " + def.id());
        }
    }

    @Test
    void emptyTableMatchesNothing() {
        assertNull(SpecialCraftRecipeRules.findMatch(SpecialCraftCatalog.all(), grid()));
        assertNull(SpecialCraftRecipeRules.findMatch(SpecialCraftCatalog.all(), grid("dirt")));
    }

    @Test
    void unknownIdReturnsNull() {
        assertNull(SpecialCraftCatalog.byId("does_not_exist"));
        assertNull(SpecialCraftCatalog.byId(null));
    }
}
