package org.server.mifron;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/**
 * 魂の記録盤 — 繁栄の時代の遺物（第3枠）。
 *
 * <p>分類の基準: レリック＝神話に名前が載るもの、高度なクラフト＝現代技術で
 * 再現できるもの、遺物＝繁栄の時代の文明が残した、機能を持つ記録・道具類。
 * 魂の記録盤は銅文明（トライアルチャンバー）の記録媒体で、経験値（魂の
 * エネルギー）を記録・再生する。クラフト不可、トライアルチャンバーの
 * 戦利品からのみ入手できる。
 *
 * <p>仕様（Mistral判定 2026-12-21 条件付きGO の条件を反映）:
 * スタック1、空の盤にのみ記録可能、劣化は記録時のみ（10回）、
 * 砕けるのは再生後の空の状態のみで経験値は失われない。
 */
public final class SoulRecordFeature implements Listener {

    static final String ID = "soul_record_disc";

    /** トライアルチャンバー通常戦利品への混入率。 */
    private static final double LOOT_CHANCE = 0.05;
    /** 不吉な（ominous）戦利品への混入率。 */
    private static final double OMINOUS_LOOT_CHANCE = 0.12;

    private final Mifron plugin;
    private final NamespacedKey idKey;
    private final NamespacedKey storedXpKey;
    private final NamespacedKey recordsLeftKey;
    private final Random random = new Random();

    SoulRecordFeature(Mifron plugin) {
        this.plugin = plugin;
        this.idKey = new NamespacedKey(plugin, "artifact");
        this.storedXpKey = new NamespacedKey(plugin, "soul_record_xp");
        this.recordsLeftKey = new NamespacedKey(plugin, "soul_record_left");
    }

    // ------------------------------------------------------------------
    // 生成・識別
    // ------------------------------------------------------------------

    ItemStack create() {
        return this.create(0, SoulRecordRules.MAX_RECORDS);
    }

    private ItemStack create(int storedXp, int recordsLeft) {
        ItemStack item = new ItemStack(Material.ECHO_SHARD, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§3§l魂の記録盤");
            meta.setLore(this.lore(storedXp, recordsLeft));
            meta.setMaxStackSize(1);
            meta.setItemModel(new NamespacedKey("mifron", "artifact/" + ID));
            meta.getPersistentDataContainer().set(this.idKey, PersistentDataType.STRING, ID);
            meta.getPersistentDataContainer().set(this.storedXpKey, PersistentDataType.INTEGER, storedXp);
            meta.getPersistentDataContainer().set(this.recordsLeftKey, PersistentDataType.INTEGER, recordsLeft);
            item.setItemMeta(meta);
        }
        return item;
    }

    private List<String> lore(int storedXp, int recordsLeft) {
        List<String> lore = new ArrayList<>();
        lore.add("§7繁栄の時代の銅文明が残した記録媒体。");
        lore.add("§7魂のエネルギー（経験値）を刻み、再生する。");
        if (storedXp > 0) {
            lore.add("§b記録中: " + storedXp + " XP §7（右クリックで再生）");
        } else {
            lore.add("§7右クリックで経験値を記録する（上限 "
                + SoulRecordRules.MAX_STORED_XP + " XP）。");
        }
        lore.add("§7記録できる残り回数: " + recordsLeft + " / " + SoulRecordRules.MAX_RECORDS);
        lore.add("§8繁栄の時代の遺物");
        return lore;
    }

    private boolean isSoulRecord(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        return meta != null
            && ID.equals(meta.getPersistentDataContainer().get(this.idKey, PersistentDataType.STRING));
    }

    private int storedXp(ItemStack item) {
        Integer value = item.getItemMeta().getPersistentDataContainer()
            .get(this.storedXpKey, PersistentDataType.INTEGER);
        return value == null ? 0 : Math.max(0, value);
    }

    private int recordsLeft(ItemStack item) {
        Integer value = item.getItemMeta().getPersistentDataContainer()
            .get(this.recordsLeftKey, PersistentDataType.INTEGER);
        return value == null ? SoulRecordRules.MAX_RECORDS : Math.max(0, value);
    }

    // ------------------------------------------------------------------
    // 記録・再生
    // ------------------------------------------------------------------

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_AIR
            && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        if (event.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) {
            return;
        }
        Player player = event.getPlayer();
        ItemStack held = player.getInventory().getItemInMainHand();
        if (!this.isSoulRecord(held)) {
            return;
        }
        if (SpecialCraftKit.opensOwnUi(event)) {
            return;
        }
        event.setCancelled(true);
        int stored = this.storedXp(held);
        int left = this.recordsLeft(held);
        if (stored > 0) {
            this.playback(player, stored, left);
        } else {
            this.record(player, left);
        }
    }

    private void record(Player player, int recordsLeft) {
        if (recordsLeft <= 0) {
            player.sendActionBar("§cこの盤はもう記録できない");
            return;
        }
        int total = SoulRecordRules.totalXp(player.getLevel(), player.getExp());
        int amount = SoulRecordRules.recordAmount(total);
        if (amount <= 0) {
            player.sendActionBar("§7記録できる経験値がない");
            return;
        }
        int remaining = total - amount;
        player.setLevel(SoulRecordRules.levelForTotalXp(remaining));
        player.setExp(SoulRecordRules.progressForTotalXp(remaining));
        player.setTotalExperience(remaining);
        player.getInventory().setItemInMainHand(this.create(amount, recordsLeft - 1));
        player.playSound(player.getLocation(), Sound.BLOCK_SCULK_SENSOR_CLICKING, 0.8f, 0.7f);
        player.sendActionBar("§b魂を記録した §7" + amount + " XP");
    }

    private void playback(Player player, int storedXp, int recordsLeft) {
        player.giveExp(storedXp);
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 0.9f);
        if (recordsLeft <= 0) {
            // 砕けるのは空になった後だけ。経験値は失われない。
            player.getInventory().setItemInMainHand(new ItemStack(Material.AIR));
            player.playSound(player.getLocation(), Sound.BLOCK_COPPER_BREAK, 0.8f, 0.8f);
            player.sendActionBar("§b魂を再生した §7" + storedXp + " XP §8（盤は砕けた）");
        } else {
            player.getInventory().setItemInMainHand(this.create(0, recordsLeft));
            player.sendActionBar("§b魂を再生した §7" + storedXp + " XP");
        }
    }

    // ------------------------------------------------------------------
    // 入手: トライアルチャンバーの戦利品のみ
    // ------------------------------------------------------------------

    @EventHandler
    public void onLootGenerate(LootGenerateEvent event) {
        String key = event.getLootTable().getKey().getKey();
        if (!key.contains("trial_chambers")) {
            return;
        }
        double chance = key.contains("ominous") ? OMINOUS_LOOT_CHANCE : LOOT_CHANCE;
        if (this.random.nextDouble() < chance) {
            event.getLoot().add(this.create());
        }
    }

    // ------------------------------------------------------------------
    // 管理コマンド /mf soulrecord [player]
    // ------------------------------------------------------------------

    void handleCommand(CommandSender sender, String[] args) {
        Player target = null;
        if (args.length >= 2) {
            target = this.plugin.getServer().getPlayerExact(args[1]);
            if (target == null) {
                sender.sendMessage("§cプレイヤーが見つかりません: " + args[1]);
                return;
            }
        } else if (sender instanceof Player player) {
            target = player;
        }
        if (target == null) {
            sender.sendMessage("§e/mf soulrecord [player]");
            return;
        }
        Player recipient = target;
        recipient.getInventory().addItem(this.create()).values()
            .forEach(item -> recipient.getWorld().dropItemNaturally(recipient.getLocation(), item));
        sender.sendMessage("§a魂の記録盤を " + target.getName() + " に渡しました");
    }
}
