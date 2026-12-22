package org.server.mifron;

import org.bukkit.Material;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;

/**
 * 特殊クラフトの道具系。
 *
 * <p>現在は削除済みアイテムの素材返却のみを担う。
 */
final class SpecialCraftToolFeature implements Listener {

    private final Mifron plugin;
    private final SpecialCraftKit kit;
    private final org.bukkit.NamespacedKey specialItemKey;

    SpecialCraftToolFeature(Mifron plugin, SpecialCraftKit kit) {
        this.plugin = plugin;
        this.kit = kit;
        this.specialItemKey = new org.bukkit.NamespacedKey(plugin, "special_craft_item");
    }

    private String specialItemId(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer()
            .get(this.specialItemKey, org.bukkit.persistence.PersistentDataType.STRING);
    }

    /**
     * 削除済みアイテムは素材へ返却する。
     * 収穫の鎌・光のしずく・狙撃弓・連射式弩弓・投網（2026-12-21 削除）、
     * 高度な作業台・鋼鉄かまど（2026-12-22 削除）。
     */
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        org.bukkit.inventory.Inventory inv = event.getPlayer().getInventory();
        for (int slot = 0; slot < inv.getSize(); slot++) {
            ItemStack item = inv.getItem(slot);
            if (item != null && "harvest_scythe".equals(this.kit.idOf(item))) {
                inv.setItem(slot, new ItemStack(Material.IRON_INGOT, 2));
            }
            if (item != null && "sniper_bow".equals(this.kit.idOf(item))) {
                inv.setItem(slot, new ItemStack(Material.BOW, 1));
                inv.addItem(new ItemStack(Material.SPYGLASS, 1));
            }
            if (item != null && "repeating_crossbow".equals(this.kit.idOf(item))) {
                inv.setItem(slot, new ItemStack(Material.CROSSBOW, 1));
                inv.addItem(new ItemStack(Material.DISPENSER, 1),
                    new ItemStack(Material.BARREL, 1));
            }
            if (item != null && "throw_net".equals(this.kit.idOf(item))) {
                inv.setItem(slot, new ItemStack(Material.STRING, 2));
                inv.addItem(new ItemStack(Material.IRON_BARS, 1));
            }
            if (item != null && "light_drop".equals(this.kit.idOf(item))) {
                inv.setItem(slot, new ItemStack(Material.GLOWSTONE_DUST, 1));
                inv.addItem(new ItemStack(Material.GLASS_BOTTLE, 1));
            }
            if (item != null && SpecialCraftingFeature.ADVANCED_TABLE_ID.equals(this.specialItemId(item))) {
                inv.setItem(slot, new ItemStack(Material.IRON_BLOCK, 4 * item.getAmount()));
            }
            if (item != null && SpecialCraftingFeature.STEEL_FURNACE_ID.equals(this.specialItemId(item))) {
                inv.setItem(slot, new ItemStack(Material.IRON_BLOCK, 8 * item.getAmount()));
                inv.addItem(new ItemStack(Material.FURNACE, item.getAmount()));
            }
        }
    }
}
