package org.server.mifron;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.bukkit.ChatColor;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/**
 * 高度クラフト（特殊クラフト）のレシピを受け持つ。
 *
 * <p>定義は special-crafts.yml（YAML駆動）。通常の作業台で作れる。
 * 材料トークンはバニラ Material 名と独自素材 custom:&lt;id&gt; の両対応で、
 * 独自素材は PDC の文字列値・表示名・別名（custom-material-aliases）で
 * 照合する。MifronNexus 側の識別仕様が確定したら別名を実物に合わせる。
 */
final class SpecialCraftBenchFeature implements Listener {

    private final Mifron plugin;
    private final SpecialCraftKit kit;

    SpecialCraftBenchFeature(Mifron plugin, SpecialCraftKit kit) {
        this.plugin = plugin;
        this.kit = kit;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPrepareCraft(PrepareItemCraftEvent event) {
        CraftingInventory inventory = event.getInventory();
        if (inventory == null) {
            return;
        }
        ItemStack[] matrix = inventory.getMatrix();
        if (matrix == null || matrix.length != 9) {
            return;
        }
        List<Set<String>> grid = new ArrayList<>(9);
        boolean empty = true;
        for (int slot = 0; slot < 9; slot++) {
            ItemStack item = matrix[slot];
            if (item == null || item.getType().isAir()) {
                grid.add(null);
                continue;
            }
            grid.add(tokensOf(item));
            empty = false;
        }
        if (empty) {
            return;
        }
        String id = SpecialCraftRecipeRules.findMatch(SpecialCraftCatalog.all(), grid);
        if (id == null) {
            return;
        }
        ItemStack result = this.kit.create(id);
        if (result != null) {
            inventory.setResult(result);
        }
    }

    /** アイテムが満たせる材料トークンの集合。 */
    static Set<String> tokensOf(ItemStack item) {
        Set<String> tokens = new HashSet<>();
        if (item == null || item.getType().isAir()) {
            return tokens;
        }
        tokens.add(item.getType().name().toLowerCase(Locale.ROOT));
        if (!item.hasItemMeta()) {
            return tokens;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return tokens;
        }
        String displayName = meta.hasDisplayName()
            ? ChatColor.stripColor(meta.getDisplayName()) : "";
        PersistentDataContainer container = meta.getPersistentDataContainer();
        List<String> pdcValues = new ArrayList<>();
        for (org.bukkit.NamespacedKey key : container.getKeys()) {
            try {
                String value = container.get(key, PersistentDataType.STRING);
                if (value != null) {
                    pdcValues.add(value.toLowerCase(Locale.ROOT));
                    pdcValues.add(key.getKey().toLowerCase(Locale.ROOT));
                }
            } catch (IllegalArgumentException ignored) {
                // 文字列以外のPDCは対象外。
            }
        }
        // 定義済み custom トークンごとに、PDC値・表示名・別名で照合する。
        for (SpecialCraftCatalog.Def def : SpecialCraftCatalog.all()) {
            for (String token : recipeTokens(def.recipe())) {
                if (!token.startsWith("custom:")) {
                    continue;
                }
                String customId = token.substring("custom:".length());
                if (matchesCustom(customId, displayName, pdcValues)) {
                    tokens.add(token);
                }
            }
        }
        return tokens;
    }

    private static List<String> recipeTokens(SpecialCraftCatalog.Recipe recipe) {
        List<String> tokens = new ArrayList<>();
        if (recipe == null) {
            return tokens;
        }
        if (recipe.pattern() != null) {
            for (String token : recipe.pattern()) {
                if (token != null) {
                    tokens.add(token);
                }
            }
        }
        if (recipe.ingredients() != null) {
            for (String token : recipe.ingredients()) {
                if (token != null) {
                    tokens.add(token);
                }
            }
        }
        return tokens;
    }

    private static boolean matchesCustom(String customId, String displayName, List<String> pdcValues) {
        String id = customId.toLowerCase(Locale.ROOT);
        for (String value : pdcValues) {
            if (value.equals(id) || value.equals("custom:" + id) || value.contains(id)) {
                return true;
            }
        }
        if (displayName != null && !displayName.isBlank()) {
            String lower = displayName.toLowerCase(Locale.ROOT);
            if (lower.contains(id)) {
                return true;
            }
            for (String alias : SpecialCraftCatalog.aliasesOf(customId)) {
                if (!alias.isBlank() && displayName.contains(alias)) {
                    return true;
                }
            }
        }
        return false;
    }
}
