package org.server.mifron;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.VillagerAcquireTradeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/**
 * 独自エンチャント — 繁栄の時代の遺物由来（閉ループ16周目）。
 *
 * <p>バニラのエンチャント登録はせず、PDC（{@code mifron:custom_enchant_<id>}）
 * ＋lore＋効果リスナーで実装する。入手はトライアルチャンバー戦利品と
 * 司書村人の取引で得るエンチャント本を金床で付与する。
 * 付与には辰砂インゴット1個を消費する（2026-12-21、Mistral判定で
 * 鉱脈の羅針盤削除後の辰砂の用途として採用）。
 * Nexus Gear はログイン時に再構築されるため、Nexus 側でこの PDC と
 * lore 行を引き継ぐ（Gear.java の preserveCustomEnchants）。
 */
public final class CustomEnchantFeature implements Listener {

    private static final double LOOT_CHANCE = 0.04;
    private static final double OMINOUS_LOOT_CHANCE = 0.08;
    private static final double LIBRARIAN_TRADE_CHANCE = 0.15;
    private static final String LORE_PREFIX = "§d";

    private final Mifron plugin;
    private final NamespacedKey gearIdKey;
    private final Random random = new Random();
    private final Map<UUID, Long> resonanceCooldown = new ConcurrentHashMap<>();

    CustomEnchantFeature(Mifron plugin) {
        this.plugin = plugin;
        this.gearIdKey = new NamespacedKey("mifron", "gear_id");
    }

    private NamespacedKey key(CustomEnchantRules.Kind kind) {
        return new NamespacedKey("mifron", "custom_enchant_" + kind.id);
    }

    // ------------------------------------------------------------------
    // 識別・付与
    // ------------------------------------------------------------------

    int levelOf(ItemStack item, CustomEnchantRules.Kind kind) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return 0;
        }
        Integer value = item.getItemMeta().getPersistentDataContainer()
            .get(this.key(kind), PersistentDataType.INTEGER);
        return value == null ? 0 : Math.max(0, Math.min(kind.maxLevel, value));
    }

    ItemStack createBook(CustomEnchantRules.Kind kind, int level) {
        int lv = CustomEnchantRules.clampLevel(kind, level);
        ItemStack book = new ItemStack(Material.ENCHANTED_BOOK, 1);
        ItemMeta meta = book.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(LORE_PREFIX + kind.displayName + " " + CustomEnchantRules.roman(lv));
            List<String> lore = new ArrayList<>();
            lore.add("§7" + kind.description);
            lore.add("§7金床で" + (kind.weapon && kind.armor ? "武器・防具"
                : kind.weapon ? "武器" : "防具") + "に付与できる。");
            lore.add("§8繁栄の時代の遺物");
            meta.setLore(lore);
            meta.setEnchantmentGlintOverride(true);
            meta.getPersistentDataContainer().set(this.key(kind), PersistentDataType.INTEGER, lv);
            book.setItemMeta(meta);
        }
        return book;
    }

    private CustomEnchantRules.Kind bookKind(ItemStack item) {
        if (item == null || item.getType() != Material.ENCHANTED_BOOK || !item.hasItemMeta()) {
            return null;
        }
        for (CustomEnchantRules.Kind kind : CustomEnchantRules.Kind.values()) {
            if (this.levelOf(item, kind) > 0) {
                return kind;
            }
        }
        return null;
    }

    private boolean isWeapon(ItemStack item) {
        String name = item.getType().name();
        if (name.endsWith("_SWORD") || name.endsWith("_AXE") || name.equals("TRIDENT")
            || name.equals("MACE") || name.equals("BOW") || name.equals("CROSSBOW")) {
            return true;
        }
        return CustomEnchantRules.gearIsWeapon(this.gearId(item));
    }

    private boolean isArmor(ItemStack item) {
        String name = item.getType().name();
        if (name.endsWith("_HELMET") || name.endsWith("_CHESTPLATE")
            || name.endsWith("_LEGGINGS") || name.endsWith("_BOOTS")) {
            return true;
        }
        return CustomEnchantRules.gearIsArmor(this.gearId(item));
    }

    private String gearId(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return null;
        }
        return item.getItemMeta().getPersistentDataContainer()
            .get(this.gearIdKey, PersistentDataType.STRING);
    }

    private boolean conflicts(ItemStack target, CustomEnchantRules.Kind kind) {
        ItemMeta meta = target.getItemMeta();
        if (meta == null) {
            return true;
        }
        return switch (kind) {
            case INSCRIPTION -> meta.hasEnchant(Enchantment.UNBREAKING);
            case COPPER_RESONANCE -> meta.hasEnchant(Enchantment.THORNS);
            case ARTIFICE_BANE -> meta.hasEnchant(Enchantment.SHARPNESS)
                || meta.hasEnchant(Enchantment.SMITE)
                || meta.hasEnchant(Enchantment.BANE_OF_ARTHROPODS);
            case SOUL_EATER -> false;
        };
    }

    private void applyTo(ItemStack item, CustomEnchantRules.Kind kind, int level) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return;
        }
        meta.getPersistentDataContainer().set(this.key(kind), PersistentDataType.INTEGER, level);
        List<String> lore = meta.hasLore() && meta.getLore() != null
            ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
        String line = LORE_PREFIX + kind.displayName + " " + CustomEnchantRules.roman(level);
        lore.removeIf(existing -> existing != null
            && existing.startsWith(LORE_PREFIX + kind.displayName + " "));
        lore.add(0, line);
        meta.setLore(lore);
        meta.setEnchantmentGlintOverride(true);
        item.setItemMeta(meta);
    }

    // ------------------------------------------------------------------
    // 金床で付与
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGH)
    public void onPrepareAnvil(PrepareAnvilEvent event) {
        ItemStack left = event.getInventory().getItem(0);
        ItemStack right = event.getInventory().getItem(1);
        CustomEnchantRules.Kind kind = this.bookKind(right);
        if (kind == null || left == null || left.getType().isAir()) {
            return;
        }
        boolean targetOk = (kind.weapon && this.isWeapon(left))
            || (kind.armor && this.isArmor(left));
        if (!targetOk || this.conflicts(left, kind)) {
            event.setResult(null);
            return;
        }
        int current = this.levelOf(left, kind);
        int merged = CustomEnchantRules.mergedLevel(kind, current, this.levelOf(right, kind));
        if (merged == current) {
            event.setResult(null);
            return;
        }
        ItemStack result = left.clone();
        result.setAmount(1);
        this.applyTo(result, kind, merged);
        event.getView().setRepairCost(CustomEnchantRules.anvilCost(merged));
        event.setResult(result);
    }

    /** 付与の確定時に辰砂インゴット1個を消費する。無ければ取り出しを止める。 */
    @EventHandler(priority = EventPriority.HIGH)
    public void onAnvilTake(InventoryClickEvent event) {
        if (!(event.getInventory() instanceof org.bukkit.inventory.AnvilInventory anvil)
            || event.getSlot() != 2
            || !(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        ItemStack right = anvil.getItem(1);
        if (this.bookKind(right) == null || anvil.getItem(2) == null) {
            return;
        }
        NamespacedKey forgeKey = new NamespacedKey("mifron", "forge_item");
        for (ItemStack stack : player.getInventory().getContents()) {
            if (stack != null && stack.hasItemMeta()
                && "cinnabar_ingot".equals(stack.getItemMeta()
                    .getPersistentDataContainer().get(forgeKey, PersistentDataType.STRING))) {
                stack.setAmount(stack.getAmount() - 1);
                return;
            }
        }
        event.setCancelled(true);
        player.sendMessage("§c独自エンチャントの付与には辰砂インゴットが1個必要です。");
    }

    // ------------------------------------------------------------------
    // 効果
    // ------------------------------------------------------------------

    /** 魂喰い: 倒した敵から追加経験値。経験値を落とす敵のみ。 */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onKill(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (killer == null || event.getDroppedExp() <= 0) {
            return;
        }
        int level = this.levelOf(killer.getInventory().getItemInMainHand(),
            CustomEnchantRules.Kind.SOUL_EATER);
        if (level > 0) {
            killer.giveExp(CustomEnchantRules.soulEaterBonusXp(level));
        }
    }

    /** 人造の災い特効＋銅の共鳴（被弾側）。 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player attacker
            && (CustomEnchantRules.isArtifice(event.getEntity().getType().name())
                || event.getEntity().getPersistentDataContainer().has(
                    new NamespacedKey("mifron", "artificial"), PersistentDataType.BYTE))) {
            int level = this.levelOf(attacker.getInventory().getItemInMainHand(),
                CustomEnchantRules.Kind.ARTIFICE_BANE);
            if (level > 0) {
                event.setDamage(event.getDamage()
                    * CustomEnchantRules.artificeMultiplier(level));
            }
        }
        if (event.getEntity() instanceof Player victim
            && event.getDamager() instanceof LivingEntity) {
            this.tryResonance(victim);
        }
    }

    private void tryResonance(Player victim) {
        int level = 0;
        for (ItemStack armor : victim.getInventory().getArmorContents()) {
            level = Math.max(level, this.levelOf(armor,
                CustomEnchantRules.Kind.COPPER_RESONANCE));
        }
        if (level <= 0) {
            return;
        }
        long now = System.currentTimeMillis();
        Long last = this.resonanceCooldown.get(victim.getUniqueId());
        if (last != null && now - last < CustomEnchantRules.RESONANCE_COOLDOWN_MS) {
            return;
        }
        if (this.random.nextDouble() >= CustomEnchantRules.resonanceChance(level)) {
            return;
        }
        this.resonanceCooldown.put(victim.getUniqueId(), now);
        int targets = 0;
        for (Entity nearby : victim.getNearbyEntities(
                CustomEnchantRules.RESONANCE_RADIUS,
                CustomEnchantRules.RESONANCE_RADIUS,
                CustomEnchantRules.RESONANCE_RADIUS)) {
            if (targets >= CustomEnchantRules.RESONANCE_MAX_TARGETS) {
                break;
            }
            if (nearby instanceof Monster monster) {
                monster.damage(CustomEnchantRules.resonanceDamage(level), victim);
                targets++;
            }
        }
        if (targets > 0) {
            victim.getWorld().spawnParticle(Particle.ELECTRIC_SPARK,
                victim.getLocation().add(0, 1, 0), 24, 1.2, 0.8, 1.2, 0.05);
            victim.getWorld().playSound(victim.getLocation(),
                Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.35f, 1.6f);
        }
    }

    /** 銘記: 耐久消費を確率で無効化し、経験値を1消費する。経験値0では不発。 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onItemDamage(PlayerItemDamageEvent event) {
        int level = this.levelOf(event.getItem(), CustomEnchantRules.Kind.INSCRIPTION);
        if (level <= 0) {
            return;
        }
        Player player = event.getPlayer();
        int totalXp = SoulRecordRules.totalXp(player.getLevel(), player.getExp());
        if (totalXp < CustomEnchantRules.INSCRIPTION_XP_COST) {
            return;
        }
        if (this.random.nextDouble() >= CustomEnchantRules.inscriptionChance(level)) {
            return;
        }
        event.setCancelled(true);
        int remaining = totalXp - CustomEnchantRules.INSCRIPTION_XP_COST;
        player.setLevel(SoulRecordRules.levelForTotalXp(remaining));
        player.setExp(SoulRecordRules.progressForTotalXp(remaining));
        player.setTotalExperience(remaining);
    }

    // ------------------------------------------------------------------
    // 入手: トライアルチャンバー戦利品＋司書取引
    // ------------------------------------------------------------------

    private ItemStack randomBook() {
        CustomEnchantRules.Kind[] kinds = CustomEnchantRules.Kind.values();
        CustomEnchantRules.Kind kind = kinds[this.random.nextInt(kinds.length)];
        int level = 1 + this.random.nextInt(kind.maxLevel);
        return this.createBook(kind, level);
    }

    @EventHandler
    public void onLootGenerate(LootGenerateEvent event) {
        String key = event.getLootTable().getKey().getKey();
        if (!key.contains("trial_chambers")) {
            return;
        }
        double chance = key.contains("ominous") ? OMINOUS_LOOT_CHANCE : LOOT_CHANCE;
        if (this.random.nextDouble() < chance) {
            event.getLoot().add(this.randomBook());
        }
    }

    @EventHandler
    public void onVillagerTrade(VillagerAcquireTradeEvent event) {
        if (!(event.getEntity() instanceof Villager villager)
            || villager.getProfession() != Villager.Profession.LIBRARIAN) {
            return;
        }
        if (this.random.nextDouble() >= LIBRARIAN_TRADE_CHANCE) {
            return;
        }
        ItemStack book = this.randomBook();
        CustomEnchantRules.Kind kind = this.bookKind(book);
        int level = kind == null ? 1 : this.levelOf(book, kind);
        int price = Math.min(40, 24 + 6 * level);
        MerchantRecipe recipe = new MerchantRecipe(book, 0, 3, true, 12, 0.2f);
        recipe.addIngredient(new ItemStack(Material.EMERALD, price));
        recipe.addIngredient(new ItemStack(Material.BOOK, 1));
        event.setRecipe(recipe);
    }

    // ------------------------------------------------------------------
    // 管理コマンド /mf enchantbook <id> <level> [player]
    // ------------------------------------------------------------------

    void handleCommand(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage("§e/mf enchantbook <soul_eater|inscription|copper_resonance|artifice_bane> <level> [player]");
            return;
        }
        CustomEnchantRules.Kind kind = CustomEnchantRules.Kind.byId(args[1]);
        if (kind == null) {
            sender.sendMessage("§c不明なエンチャント: " + args[1]);
            return;
        }
        int level;
        try {
            level = Integer.parseInt(args[2]);
        } catch (NumberFormatException e) {
            sender.sendMessage("§cレベルは数値で指定してください");
            return;
        }
        Player target = null;
        if (args.length >= 4) {
            target = this.plugin.getServer().getPlayerExact(args[3]);
            if (target == null) {
                sender.sendMessage("§cプレイヤーが見つかりません: " + args[3]);
                return;
            }
        } else if (sender instanceof Player player) {
            target = player;
        }
        if (target == null) {
            sender.sendMessage("§e/mf enchantbook <id> <level> [player]");
            return;
        }
        Player recipient = target;
        recipient.getInventory().addItem(this.createBook(kind, level)).values()
            .forEach(item -> recipient.getWorld().dropItemNaturally(recipient.getLocation(), item));
        sender.sendMessage("§a" + kind.displayName + " "
            + CustomEnchantRules.roman(CustomEnchantRules.clampLevel(kind, level))
            + " の本を " + target.getName() + " に渡しました");
    }
}
