package org.server.mifron;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/**
 * 特殊クラフトの道具系。
 *
 * <p>現在は削除済みアイテムの素材返却のみを担う。変換はログイン時・拾得時・
 * 保管庫（チェスト・樽・シュルカーボックス等）を開いたときに行い、
 * バンドルとシュルカーボックスの中身も再帰的に見る
 * （走査は {@link LegacyItemSweep}）。
 * 置換で生じた余剰素材は空きスロットへ、無ければドロップする。
 */
final class SpecialCraftToolFeature implements Listener {

    /** 返却素材1種（1個あたりの個数）。先頭がその場置換分。 */
    private record Refund(Material material, int perUnit) {
    }

    /**
     * 削除済みアイテムの素材返却表。
     * 収穫の鎌・光のしずく・狙撃弓・連射式弩弓・投網（2026-12-21 削除）、
     * 高度な作業台・鋼鉄かまど（2026-12-22 削除）。
     * 狙撃弓・連射式弩弓は旧レリック形式（relic_id）でも残りうるため、
     * RelicFeature 側の変換もこの表を共用する。
     */
    private static final Map<String, List<Refund>> REFUNDS = Map.of(
        "harvest_scythe", List.of(new Refund(Material.IRON_INGOT, 2)),
        "sniper_bow", List.of(new Refund(Material.BOW, 1),
            new Refund(Material.SPYGLASS, 1)),
        "repeating_crossbow", List.of(new Refund(Material.CROSSBOW, 1),
            new Refund(Material.DISPENSER, 1), new Refund(Material.BARREL, 1)),
        "throw_net", List.of(new Refund(Material.STRING, 2),
            new Refund(Material.IRON_BARS, 1)),
        "light_drop", List.of(new Refund(Material.GLOWSTONE_DUST, 1),
            new Refund(Material.GLASS_BOTTLE, 1)),
        SpecialCraftingFeature.ADVANCED_TABLE_ID,
            List.of(new Refund(Material.IRON_BLOCK, 4)),
        SpecialCraftingFeature.STEEL_FURNACE_ID,
            List.of(new Refund(Material.IRON_BLOCK, 8),
                new Refund(Material.FURNACE, 1)));

    private final SpecialCraftKit kit;
    private final org.bukkit.NamespacedKey specialItemKey;

    SpecialCraftToolFeature(Mifron plugin, SpecialCraftKit kit) {
        this.kit = kit;
        this.specialItemKey = new org.bukkit.NamespacedKey(plugin, "special_craft_item");
    }

    private String specialItemId(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer()
            .get(this.specialItemKey, org.bukkit.persistence.PersistentDataType.STRING);
    }

    /**
     * 返却スタック群を作る。個数は元のスタック数に比例させ、
     * 最大スタック数で分割する（弓のような単品素材が重なって消えないため）。
     * 対象IDでなければ空リスト。
     */
    static List<ItemStack> refundStacks(String id, int amount) {
        List<Refund> refunds = id == null ? null : REFUNDS.get(id);
        if (refunds == null) {
            return List.of();
        }
        int units = Math.max(1, amount);
        List<ItemStack> stacks = new ArrayList<>();
        for (Refund refund : refunds) {
            int total = refund.perUnit() * units;
            int maxStack = Math.max(1, new ItemStack(refund.material()).getMaxStackSize());
            while (total > 0) {
                int chunk = Math.min(maxStack, total);
                stacks.add(new ItemStack(refund.material(), chunk));
                total -= chunk;
            }
        }
        return stacks;
    }

    /** 削除済み特殊クラフトなら素材へ置き換える（その場置換＋余剰返却）。 */
    private LegacyItemSweep.Result convert(Player player, ItemStack item) {
        List<ItemStack> stacks = refundStacks(this.kit.idOf(item), item.getAmount());
        if (stacks.isEmpty()) {
            stacks = refundStacks(this.specialItemId(item), item.getAmount());
        }
        if (stacks.isEmpty()) {
            return LegacyItemSweep.Result.UNCHANGED;
        }
        return LegacyItemSweep.Result.changed(LegacyItemSweep.applyPrimary(item, stacks));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        LegacyItemSweep.SweepResult result = LegacyItemSweep.sweepInventory(
            player, player.getInventory(), this::convert, false);
        LegacyItemSweep.giveOrDrop(player, result.surplus());
        if (result.changed()) {
            player.updateInventory();
        }
    }

    @EventHandler
    public void onPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        ItemStack picked = event.getItem().getItemStack();
        LegacyItemSweep.Result result =
            LegacyItemSweep.convertNested(player, picked, this::convert);
        if (result.changed()) {
            event.getItem().setItemStack(picked);
            LegacyItemSweep.giveOrDrop(player, result.surplus());
        }
    }

    /** チェスト・樽・シュルカーボックス等を開いたら中身を変換する。 */
    @EventHandler
    public void onInventoryOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player player)) {
            return;
        }
        Inventory top = event.getInventory();
        if (!LegacyItemSweep.isConvertibleTop(top)) {
            return;
        }
        LegacyItemSweep.SweepResult result = LegacyItemSweep.sweepInventory(
            player, top, this::convert, LegacyItemSweep.isStorage(top));
        LegacyItemSweep.dropAll(player, result.surplus());
    }
}
