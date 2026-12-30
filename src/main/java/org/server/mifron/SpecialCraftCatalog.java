package org.server.mifron;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * 高度クラフト（特殊クラフト）のカタログ（YAML駆動）。
 *
 * <p>定義は special-crafts.yml に追記するだけで増やせる。既存4件
 * （フックショット・ジェットパック・スケートブーツ・火炎放射器）は
 * 現行品を設定駆動へ移行したもので、新規6件は2026-12-30時点の仮定義
 * （provisional: true、正史ではない）。用途なし鉱石4種（錫・亜鉛・鉛・
 * 白金）を材料トークン custom:<id> として接続する。
 */
final class SpecialCraftCatalog {

    /** 1レシピ。材料はトークン文字列（バニラはMaterial名小文字、独自素材はcustom:<id>）。 */
    record Recipe(boolean shapeless, String[] pattern, String[] ingredients) {
    }

    /** 1つの特殊クラフト定義。 */
    record Def(String id, Material material, int amount, String displayName, List<String> lore,
        Recipe recipe, String itemModel, boolean provisional) {
    }

    private static List<Def> all = List.of();
    private static Map<String, List<String>> customAliases = Map.of();

    private SpecialCraftCatalog() {
    }

    static List<Def> all() {
        return all;
    }

    static Def byId(String id) {
        if (id == null) {
            return null;
        }
        for (Def def : all) {
            if (def.id().equals(id)) {
                return def;
            }
        }
        return null;
    }

    /** custom:<id> トークンの別名（表示名照合用）。 */
    static List<String> aliasesOf(String customId) {
        return customAliases.getOrDefault(customId, List.of());
    }

    static String itemModel(String id) {
        Def def = byId(id);
        return def == null ? null : def.itemModel();
    }

    /** データフォルダの special-crafts.yml を優先し、無ければ同梱リソースを読む。 */
    static void load(JavaPlugin plugin) {
        File file = new File(plugin.getDataFolder(), "special-crafts.yml");
        YamlConfiguration config;
        if (file.exists()) {
            config = YamlConfiguration.loadConfiguration(file);
        } else {
            config = new YamlConfiguration();
            try (InputStream stream = plugin.getResource("special-crafts.yml")) {
                if (stream != null) {
                    config.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
                }
            } catch (Exception e) {
                plugin.getLogger().warning("special-crafts.yml を読めませんでした: " + e.getMessage());
            }
        }
        loadFrom(config);
        plugin.getLogger().info("Loaded " + all.size() + " special craft definitions.");
    }

    static void loadFrom(YamlConfiguration config) {
        List<Def> loaded = new ArrayList<>();
        Map<String, List<String>> aliases = new LinkedHashMap<>();
        if (config != null) {
            ConfigurationSection aliasSection = config.getConfigurationSection("custom-material-aliases");
            if (aliasSection != null) {
                for (String id : aliasSection.getKeys(false)) {
                    aliases.put(id, aliasSection.getStringList(id));
                }
            }
            ConfigurationSection section = config.getConfigurationSection("crafts");
            if (section != null) {
                for (String id : section.getKeys(false)) {
                    ConfigurationSection entry = section.getConfigurationSection(id);
                    if (entry == null) {
                        continue;
                    }
                    Material material = Material.matchMaterial(entry.getString("material", ""));
                    if (material == null) {
                        continue;
                    }
                    Recipe recipe = parseRecipe(entry.getConfigurationSection("recipe"));
                    if (recipe == null) {
                        continue;
                    }
                    loaded.add(new Def(
                        id,
                        material,
                        Math.max(1, entry.getInt("amount", 1)),
                        entry.getString("name", id),
                        entry.getStringList("lore"),
                        recipe,
                        entry.getString("item-model", null),
                        entry.getBoolean("provisional", false)));
                }
            }
        }
        all = List.copyOf(loaded);
        customAliases = Map.copyOf(aliases);
    }

    private static Recipe parseRecipe(ConfigurationSection recipe) {
        if (recipe == null) {
            return null;
        }
        if (recipe.getBoolean("shapeless", false)) {
            List<String> ingredients = recipe.getStringList("ingredients");
            if (ingredients.isEmpty()) {
                return null;
            }
            return new Recipe(true, null,
                ingredients.stream().map(SpecialCraftCatalog::normalizeToken).toArray(String[]::new));
        }
        List<String> shape = recipe.getStringList("shape");
        ConfigurationSection keys = recipe.getConfigurationSection("keys");
        if (shape.isEmpty() || keys == null) {
            return null;
        }
        String[] cells = new String[9];
        for (int row = 0; row < shape.size() && row < 3; row++) {
            String line = shape.get(row);
            for (int col = 0; col < line.length() && col < 3; col++) {
                char symbol = line.charAt(col);
                if (symbol == ' ') {
                    continue;
                }
                String token = keys.getString(String.valueOf(symbol));
                if (token != null) {
                    cells[row * 3 + col] = normalizeToken(token);
                }
            }
        }
        return new Recipe(false, cells, null);
    }

    static String normalizeToken(String token) {
        return token == null ? null : token.trim().toLowerCase(Locale.ROOT);
    }
}
