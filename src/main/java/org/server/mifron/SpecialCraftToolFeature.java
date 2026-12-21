package org.server.mifron;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.EquipmentSlot;

/**
 * 特殊クラフトの道具系（高度な作業台専用）。
 *
 * <ul>
 *   <li>光のしずく — 一時的な光源を置く（35秒で消える）。</li>
 * </ul>
 */
final class SpecialCraftToolFeature implements Listener {

    private static final String LIGHT_DROP = "light_drop";

    private static final int LIGHT_COOLDOWN_SECONDS = 8;
    private static final int LIGHT_TICKS = 35 * 20;

    private final Mifron plugin;
    private final SpecialCraftKit kit;

    SpecialCraftToolFeature(Mifron plugin, SpecialCraftKit kit) {
        this.plugin = plugin;
        this.kit = kit;
    }

    /** 削除済み「収穫の鎌」は素材へ返却する（2026-12-21 削除）。 */
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        org.bukkit.inventory.Inventory inv = event.getPlayer().getInventory();
        for (int slot = 0; slot < inv.getSize(); slot++) {
            ItemStack item = inv.getItem(slot);
            if (item != null && "harvest_scythe".equals(this.kit.idOf(item))) {
                inv.setItem(slot, new ItemStack(Material.IRON_INGOT, 2));
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Player player = event.getPlayer();
        String id = this.kit.heldId(player);
        if (id == null) {
            return;
        }
        // チェスト・ドアなどは通常操作を優先する（道具は発動させない）。
        if (SpecialCraftKit.opensOwnUi(event)) {
            return;
        }
        if (LIGHT_DROP.equals(id)) {
            this.lightDrop(event, player);
        }
    }

    /** 光のしずく: クリックした面に光ブロックを置き、35秒後に消す。 */
    private void lightDrop(PlayerInteractEvent event, Player player) {
        Block clicked = event.getAction() == Action.RIGHT_CLICK_BLOCK ? event.getClickedBlock() : null;
        Block target = clicked == null
            ? player.getLocation().getBlock()
            : clicked.getRelative(event.getBlockFace());
        if (target.getType() != Material.AIR) {
            this.kit.actionBar(player, "§7そこには灯せない");
            return;
        }
        if (!this.kit.tryUse(player, LIGHT_DROP, LIGHT_COOLDOWN_SECONDS)) {
            return;
        }
        event.setCancelled(true);
        target.setType(Material.LIGHT, false);
        Bukkit.getScheduler().runTaskLater(this.plugin, () -> {
            if (target.getType() == Material.LIGHT) {
                target.setType(Material.AIR, false);
            }
        }, LIGHT_TICKS);
        this.kit.actionBar(player, "§e光を灯した §7(35秒)");
    }
}
