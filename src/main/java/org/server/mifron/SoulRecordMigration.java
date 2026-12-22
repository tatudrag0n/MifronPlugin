package org.server.mifron;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Merchant;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/**
 * 削除済み機能の移行処理のみを担う（2026-12-22 削除）。
 *
 * <p>対象は「魂の記録盤」と独自エンチャント4種
 * （魂喰い・銘記・銅の共鳴・人造の災い特効）。
 * アイテム定義・効果・戦利品・司書取引の生成・金床付与・コマンドは
 * 削除済みで、ここに残るのは既存所持品の後始末だけである。
 *
 * <p>記録盤はログイン時（インベントリ＋エンダーチェスト）と拾得時に
 * 除去し、記録済み経験値を所有者へ返してから消す（記録EXPを失わせない）。
 * 独自エンチャントは付与済みアイテムの PDC（{@code mifron:custom_enchant_<id>}）
 * と lore 行を除去し、エンチャント本は通常の本へ戻す
 * （バニラの保存エンチャントが付いている本はそれを残して PDC/lore のみ除去）。
 * 既存の司書取引に残った本のレシピは取引画面を開いたときに取り除く。
 */
final class SoulRecordMigration implements Listener {

    /** 削除済み独自エンチャントの PDC キー接尾辞（旧 CustomEnchantRules.Kind の id）。 */
    static final List<String> LEGACY_ENCHANT_IDS =
        List.of("soul_eater", "inscription", "copper_resonance", "artifice_bane");

    /** 削除済み独自エンチャントの表示名（lore 行は「§d<表示名> <ローマ数字>」）。 */
    static final List<String> LEGACY_ENCHANT_NAMES =
        List.of("魂喰い", "銘記", "銅の共鳴", "人造の災い特効");

    private static final String LORE_PREFIX = "§d";

    private final NamespacedKey idKey;
    private final NamespacedKey storedXpKey;
    private final List<NamespacedKey> legacyEnchantKeys;

    SoulRecordMigration(Mifron plugin) {
        this.idKey = new NamespacedKey(plugin, "artifact");
        this.storedXpKey = new NamespacedKey(plugin, "soul_record_xp");
        // 旧実装はプラグイン名前空間ではなく "mifron" 固定でキーを作っていた。
        this.legacyEnchantKeys = LEGACY_ENCHANT_IDS.stream()
            .map(id -> new NamespacedKey("mifron", "custom_enchant_" + id))
            .toList();
    }

    // ------------------------------------------------------------------
    // 魂の記録盤
    // ------------------------------------------------------------------

    private boolean isSoulRecord(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        return meta != null
            && "soul_record_disc".equals(
                meta.getPersistentDataContainer().get(this.idKey, PersistentDataType.STRING));
    }

    private int storedXp(ItemStack item) {
        Integer value = item.getItemMeta().getPersistentDataContainer()
            .get(this.storedXpKey, PersistentDataType.INTEGER);
        return value == null ? 0 : Math.max(0, value);
    }

    // ------------------------------------------------------------------
    // 独自エンチャント
    // ------------------------------------------------------------------

    private boolean hasLegacyEnchant(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return false;
        }
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        for (NamespacedKey key : this.legacyEnchantKeys) {
            if (pdc.has(key, PersistentDataType.INTEGER)) {
                return true;
            }
        }
        return false;
    }

    /** lore から削除済みエンチャントの行だけを取り除く（純粋関数、テスト用）。 */
    static List<String> stripLegacyEnchantLore(List<String> lore) {
        List<String> kept = new ArrayList<>();
        if (lore == null) {
            return kept;
        }
        for (String line : lore) {
            boolean legacy = false;
            if (line != null) {
                for (String name : LEGACY_ENCHANT_NAMES) {
                    if (line.startsWith(LORE_PREFIX + name + " ")
                        || line.equals(LORE_PREFIX + name)) {
                        legacy = true;
                        break;
                    }
                }
            }
            if (!legacy) {
                kept.add(line);
            }
        }
        return kept;
    }

    /**
     * アイテムから削除済みエンチャントを取り除く。
     *
     * @return 置き換え先（通常の本）がある場合はそのスタック、
     *         その場で除去した場合は {@code null}
     */
    private ItemStack stripLegacyEnchant(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return null;
        }
        boolean isBook = item.getType() == Material.ENCHANTED_BOOK;
        boolean hasVanillaStored = meta instanceof EnchantmentStorageMeta stored
            && !stored.getStoredEnchants().isEmpty();
        if (isBook && !hasVanillaStored) {
            return new ItemStack(Material.BOOK, Math.max(1, item.getAmount()));
        }
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        for (NamespacedKey key : this.legacyEnchantKeys) {
            pdc.remove(key);
        }
        if (meta.hasLore()) {
            List<String> kept = stripLegacyEnchantLore(meta.getLore());
            meta.setLore(kept.isEmpty() ? null : kept);
        }
        if (isBook && meta.hasDisplayName()) {
            // 旧エンチャント本の表示名（§d<表示名> <ローマ数字>）を消す。
            String displayName = meta.getDisplayName();
            for (String name : LEGACY_ENCHANT_NAMES) {
                if (displayName.startsWith(LORE_PREFIX + name)) {
                    meta.setDisplayName(null);
                    break;
                }
            }
        }
        item.setItemMeta(meta);
        return null;
    }

    // ------------------------------------------------------------------
    // 走査
    // ------------------------------------------------------------------

    private record SweepResult(int returnedXp, int strippedEnchants) {
    }

    private SweepResult sweep(Inventory inventory) {
        int returned = 0;
        int stripped = 0;
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack item = inventory.getItem(slot);
            if (this.isSoulRecord(item)) {
                returned += this.storedXp(item) * Math.max(1, item.getAmount());
                inventory.setItem(slot, null);
            } else if (this.hasLegacyEnchant(item)) {
                ItemStack replacement = this.stripLegacyEnchant(item);
                if (replacement != null) {
                    inventory.setItem(slot, replacement);
                }
                stripped++;
            }
        }
        return new SweepResult(returned, stripped);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        SweepResult main = this.sweep(player.getInventory());
        SweepResult ender = this.sweep(player.getEnderChest());
        int returned = main.returnedXp() + ender.returnedXp();
        if (returned > 0) {
            player.giveExp(returned);
            player.sendMessage("§b魂の記録盤は削除されました。記録されていた "
                + returned + " XP を返却しました。");
        }
        if (main.strippedEnchants() + ender.strippedEnchants() > 0) {
            player.sendMessage("§b独自エンチャントは削除されました。"
                + "付与されていた分は除去し、エンチャント本は通常の本に戻しました。");
        }
    }

    @EventHandler
    public void onPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        ItemStack item = event.getItem().getItemStack();
        if (this.isSoulRecord(item)) {
            event.setCancelled(true);
            event.getItem().remove();
            int returned = this.storedXp(item) * Math.max(1, item.getAmount());
            if (returned > 0) {
                player.giveExp(returned);
                player.sendMessage("§b魂の記録盤は削除されました。記録されていた "
                    + returned + " XP を返却しました。");
            }
            return;
        }
        if (this.hasLegacyEnchant(item)) {
            ItemStack replacement = this.stripLegacyEnchant(item);
            if (replacement != null) {
                event.setCancelled(true);
                event.getItem().remove();
                player.getInventory().addItem(replacement).values()
                    .forEach(leftover -> player.getWorld()
                        .dropItemNaturally(player.getLocation(), leftover));
            } else {
                event.getItem().setItemStack(item);
            }
        }
    }

    /** 既存の司書取引に残った削除済みエンチャント本のレシピを取り除く。 */
    @EventHandler
    public void onMerchantOpen(InventoryOpenEvent event) {
        if (!(event.getInventory().getHolder() instanceof Merchant merchant)) {
            return;
        }
        List<MerchantRecipe> recipes = merchant.getRecipes();
        List<MerchantRecipe> kept = recipes.stream()
            .filter(recipe -> !this.hasLegacyEnchant(recipe.getResult()))
            .toList();
        if (kept.size() != recipes.size()) {
            merchant.setRecipes(kept);
        }
    }
}
