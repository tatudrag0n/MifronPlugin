package org.server.mifron;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.inventory.FurnaceBurnEvent;
import org.bukkit.event.inventory.FurnaceStartSmeltEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/**
 * Survival quality-of-life crafting stations:
 * - advanced crafting table: four iron blocks in a square, made in a normal table.
 * - steel furnace: eight iron blocks around a furnace, only craftable at the
 *   advanced crafting table. Smelts twice as fast and burns fuel for twice as
 *   long.
 * - night vision scope: a night vision potion plus a spyglass, shapeless,
 *   only craftable at the advanced crafting table.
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

    ItemStack createAdvancedCraftingTable() {
        return this.withItemModel(this.createSpecialItem(Material.CRAFTING_TABLE,
            ChatColor.AQUA + "高度な作業台",
            List.of(ChatColor.GRAY + "特殊クラフト専用の作業台。",
                ChatColor.GRAY + "鋼鉄かまどなどの特殊クラフトはここで行う。"), ADVANCED_TABLE_ID),
            "special/advanced_crafting_table");
    }

    ItemStack createSteelFurnace() {
        return this.withItemModel(this.createSpecialItem(Material.FURNACE, ChatColor.GOLD + "鋼鉄かまど",
            List.of(ChatColor.GRAY + "精錬速度2倍。",
                ChatColor.GRAY + "燃料の持ち時間2倍（燃料消費1/2）。"), STEEL_FURNACE_ID),
            "special/steel_furnace");
    }

    private ItemStack withItemModel(ItemStack item, String model) {
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setItemModel(new org.bukkit.NamespacedKey(this.plugin, model));
            item.setItemMeta(meta);
        }
        return item;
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

    private String specialItemId(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(this.specialItemKey, PersistentDataType.STRING);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPrepareCraft(PrepareItemCraftEvent event) {
        CraftingInventory inventory = event.getInventory();
        ItemStack[] matrix = inventory.getMatrix();
        if (matrix == null || matrix.length != 9) return;

        // The advanced table itself is the one recipe that works anywhere.
        if (SpecialCraftingRules.isAdvancedCraftingTable(matrix)) {
            inventory.setResult(this.createAdvancedCraftingTable());
            return;
        }

        if (!this.isAtAdvancedTable(inventory)) return;
        if (SpecialCraftingRules.isSteelFurnace(matrix)) {
            inventory.setResult(this.createSteelFurnace());
            return;
        }
        // 暗視鏡: 暗視ポーション + 望遠鏡（不定形、高度な作業台のみ）。
        if (SpecialCraftingRules.matchesNightVisionScope(matrix)) {
            inventory.setResult(this.nightVisionScope());
        }
    }

    /** レシピ判定用に、各スロットの中身を種別番号へ落とす。 */
    private int[] slotKinds(ItemStack[] matrix) {
        int[] kinds = new int[matrix.length];
        for (int slot = 0; slot < matrix.length; slot++) {
            kinds[slot] = slotKind(matrix[slot]);
        }
        return kinds;
    }

    /** 未知のアイテムは -1（どのレシピにも一致しない）。 */
    private static int slotKind(ItemStack item) {
        if (item == null) return SpecialCraftFeature.SLOT_EMPTY;
        if (item.getType().isAir() || item.getAmount() <= 0) {
            return SpecialCraftFeature.SLOT_EMPTY;
        }
        if (item.getType() == Material.SPYGLASS) return SpecialCraftFeature.SLOT_SPYGLASS;
        if (isNightVisionPotion(item)) return SpecialCraftFeature.SLOT_NIGHT_VISION_POTION;
        return -1;
    }

    private static boolean isNightVisionPotion(ItemStack item) {
        Material type = item.getType();
        if (type != Material.POTION && type != Material.SPLASH_POTION
            && type != Material.LINGERING_POTION) {
            return false;
        }
        if (!(item.getItemMeta() instanceof org.bukkit.inventory.meta.PotionMeta potion)) {
            return false;
        }
        if (potion.hasCustomEffect(org.bukkit.potion.PotionEffectType.NIGHT_VISION)) {
            return true;
        }
        return potion.getBasePotionType() == org.bukkit.potion.PotionType.NIGHT_VISION;
    }

    boolean isAtAdvancedTable(CraftingInventory inventory) {
        if (inventory.getLocation() == null) return false;
        Block block = inventory.getLocation().getBlock();
        if (block.getType() != Material.CRAFTING_TABLE) return false;
        return this.advancedTables.contains(block.getLocation());
    }

    @EventHandler
    public void onPlace(BlockPlaceEvent event) {
        ItemStack item = event.getItemInHand();
        String id = this.specialItemId(item);
        if (id == null) return;
        Block block = event.getBlockPlaced();
        if (ADVANCED_TABLE_ID.equals(id) && block.getType() == Material.CRAFTING_TABLE) {
            this.advancedTables.add(block.getLocation());
            this.save();
            event.getPlayer().sendMessage(ChatColor.AQUA + "高度な作業台を設置した。");
        } else if (STEEL_FURNACE_ID.equals(id) && block.getType() == Material.FURNACE) {
            this.markBlock(block, this.steelFurnaceBlockKey);
            event.getPlayer().sendMessage(ChatColor.GOLD + "鋼鉄かまどを設置した。");
        }
    }

    private void markBlock(Block block, NamespacedKey key) {
        BlockState state = block.getState();
        if (state instanceof org.bukkit.block.TileState tile) {
            tile.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
            tile.update(true, false);
        }
    }

    @EventHandler
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (block.getType() == Material.CRAFTING_TABLE) {
            if (this.advancedTables.remove(block.getLocation())) {
                this.save();
                event.setDropItems(false);
                block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.5, 0.5), this.createAdvancedCraftingTable());
            }
        } else if (block.getType() == Material.FURNACE) {
            if (this.isSteelFurnace(block)) {
                event.setDropItems(false);
                block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.5, 0.5), this.createSteelFurnace());
            }
        }
    }

    @EventHandler
    public void onFurnaceStartSmelt(FurnaceStartSmeltEvent event) {
        if (!this.isSteelFurnace(event.getBlock())) return;
        event.setTotalCookTime(SpecialCraftingRules.steelFurnaceCookTime(event.getTotalCookTime()));
    }

    @EventHandler
    public void onFurnaceBurn(FurnaceBurnEvent event) {
        if (!this.isSteelFurnace(event.getBlock())) return;
        event.setBurnTime(SpecialCraftingRules.steelFurnaceBurnTime(event.getBurnTime()));
    }

    private boolean isSteelFurnace(Block block) {
        if (block == null || block.getType() != Material.FURNACE) return false;
        if (!(block.getState() instanceof org.bukkit.block.TileState tile)) return false;
        Byte marker = tile.getPersistentDataContainer().get(this.steelFurnaceBlockKey, PersistentDataType.BYTE);
        return marker != null && marker != 0;
    }
}
