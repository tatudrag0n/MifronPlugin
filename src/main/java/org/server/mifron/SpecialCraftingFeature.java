package org.server.mifron;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/**
 * 特殊クラフトのうち、暗視鏡のレシピを受け持つ。
 *
 * <p>高度な作業台と鋼鉄かまどは2026-12-22に削除した。特殊クラフトは
 * 通常の作業台で作れる。既存所持品はログイン時に素材返却
 * （SpecialCraftToolFeature）、設置済みブロックは壊したときに素材返却する。
 * 設置済みの鋼鉄かまどは通常のかまどとして動作する（速度・燃料の特典なし）。
 */
final class SpecialCraftingFeature implements Listener {
    static final String ADVANCED_TABLE_ID = "advanced_crafting_table";
    static final String STEEL_FURNACE_ID = "steel_furnace";

    private final Mifron plugin;
    private final NamespacedKey specialItemKey;
    private final NamespacedKey steelFurnaceBlockKey;
    private final java.util.Set<org.bukkit.Location> advancedTables = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final java.io.File tableFile;

    SpecialCraftingFeature(Mifron plugin) {
        this.plugin = plugin;
        this.specialItemKey = new NamespacedKey(plugin, "special_craft_item");
        this.steelFurnaceBlockKey = new NamespacedKey(plugin, "steel_furnace_block");
        this.tableFile = new java.io.File(plugin.getDataFolder(), "advanced-tables.yml");
    }

    /** 設置済み高度な作業台の位置一覧（壊したときの素材返却用に読み込む）。 */
    void load() {
        this.advancedTables.clear();
        if (!this.tableFile.exists()) return;
        org.bukkit.configuration.file.YamlConfiguration config = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(this.tableFile);
        for (String key : config.getKeys(false)) {
            String[] parts = key.split(";");
            if (parts.length != 4) continue;
            try {
                org.bukkit.World world = Bukkit.getWorld(parts[0]);
                if (world == null) continue;
                int x = Integer.parseInt(parts[1]);
                int y = Integer.parseInt(parts[2]);
                int z = Integer.parseInt(parts[3]);
                this.advancedTables.add(new org.bukkit.Location(world, x, y, z));
            } catch (NumberFormatException ignored) {
                // Ignore malformed entries instead of disabling the feature.
            }
        }
    }

    private void save() {
        org.bukkit.configuration.file.YamlConfiguration config = new org.bukkit.configuration.file.YamlConfiguration();
        for (org.bukkit.Location location : this.advancedTables) {
            if (location.getWorld() == null) continue;
            String key = location.getWorld().getName() + ";" + location.getBlockX() + ";"
                + location.getBlockY() + ";" + location.getBlockZ();
            config.set(key, true);
        }
        try {
            config.save(this.tableFile);
        } catch (java.io.IOException exception) {
            this.plugin.getLogger().warning("Could not save advanced crafting tables: " + exception.getMessage());
        }
    }

    ItemStack nightVisionScope() {
        ItemStack item = this.createSpecialItem(Material.SPYGLASS, ChatColor.DARK_GREEN + "暗視鏡",
            List.of("§7覗いている間だけ暗視を得る。", "§8特殊クラフト"), "night_vision_scope");
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setItemModel(new org.bukkit.NamespacedKey(this.plugin, "special/night_vision_scope"));
            item.setItemMeta(meta);
        }
        return item;
    }

    private ItemStack createSpecialItem(Material material, String name, List<String> lore, String id) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(name);
            meta.setLore(new ArrayList<>(lore));
            meta.getPersistentDataContainer().set(this.specialItemKey, PersistentDataType.STRING, id);
            item.setItemMeta(meta);
        }
        return item;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPrepareCraft(PrepareItemCraftEvent event) {
        CraftingInventory inventory = event.getInventory();
        ItemStack[] matrix = inventory.getMatrix();
        if (matrix == null || matrix.length != 9) return;

        // 暗視鏡: 暗視ポーション + 望遠鏡（不定形、通常の作業台で作成可）。
        if (SpecialCraftingRules.matchesNightVisionScope(matrix)) {
            inventory.setResult(this.nightVisionScope());
        }
    }

    /**
     * 設置済みの高度な作業台／鋼鉄かまどを壊したら、アイテムではなく
     * 素材（鉄ブロック4個／鉄ブロック8個＋かまど）を返却する。
     */
    @EventHandler
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (block.getType() == Material.CRAFTING_TABLE) {
            if (this.advancedTables.remove(block.getLocation())) {
                this.save();
                event.setDropItems(false);
                block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.5, 0.5),
                    new ItemStack(Material.IRON_BLOCK, 4));
            }
        } else if (block.getType() == Material.FURNACE) {
            if (this.isSteelFurnace(block)) {
                event.setDropItems(false);
                block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.5, 0.5),
                    new ItemStack(Material.IRON_BLOCK, 8));
                block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.5, 0.5),
                    new ItemStack(Material.FURNACE, 1));
            }
        }
    }

    private boolean isSteelFurnace(Block block) {
        if (block == null || block.getType() != Material.FURNACE) return false;
        if (!(block.getState() instanceof org.bukkit.block.TileState tile)) return false;
        Byte marker = tile.getPersistentDataContainer().get(this.steelFurnaceBlockKey, PersistentDataType.BYTE);
        return marker != null && marker != 0;
    }
}
