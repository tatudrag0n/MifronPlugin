package org.server.mifron;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerExpChangeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/**
 * 独自エンチャントの付与と効果。
 *
 * <p>定義は custom-enchants.yml（データフォルダ優先、無ければ同梱リソース）。
 * 初期10種は仮定義で正史ではない。本の入手経路（クラフト材料・クエスト報酬）
 * は定義の obtain にメモしてあるだけで、配布の自動化は本判定後に接続する。
 * それまでは管理者コマンド {@code /mf enchant give <id> [level]} で本を出し、
 * 本をメインハンド、対象アイテムをオフハンドに持って右クリックで付与する。
 */
final class CustomEnchantFeature implements Listener {

    private final Mifron plugin;
    private final CustomEnchantCatalog catalog = new CustomEnchantCatalog();
    private final NamespacedKey enchantsKey;
    private final NamespacedKey bookKey;
    private final Random random = new Random();
    private final java.util.Set<Location> lavaWalkerBlocks = new java.util.HashSet<>();

    CustomEnchantFeature(Mifron plugin) {
        this.plugin = plugin;
        this.enchantsKey = new NamespacedKey(plugin, "custom_enchants");
        this.bookKey = new NamespacedKey(plugin, "custom_enchant_book");
    }

    void load() {
        File file = new File(this.plugin.getDataFolder(), "custom-enchants.yml");
        YamlConfiguration config;
        if (file.exists()) {
            config = YamlConfiguration.loadConfiguration(file);
        } else {
            config = new YamlConfiguration();
            try (InputStream stream = this.plugin.getResource("custom-enchants.yml")) {
                if (stream != null) {
                    config.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
                }
            } catch (Exception e) {
                this.plugin.getLogger().warning("custom-enchants.yml を読めませんでした: " + e.getMessage());
            }
        }
        this.catalog.load(config);
        this.plugin.getLogger().info("Loaded " + this.catalog.size() + " custom enchant definitions.");
    }

    CustomEnchantCatalog catalog() {
        return this.catalog;
    }

    void start() {
        // 装備・所持に依存する継続効果（効果種別ごとの処理）。
        Bukkit.getScheduler().runTaskTimer(this.plugin, this::tickPassiveEffects, 4L, 4L);
    }

    // ------------------------------------------------------------------
    // コマンド: /mf enchant list | give <id> [level] | reload
    // ------------------------------------------------------------------

    boolean handleCommand(CommandSender sender, String[] args) {
        String sub = args.length >= 2 ? args[1].toLowerCase(java.util.Locale.ROOT) : "list";
        switch (sub) {
            case "list" -> {
                sender.sendMessage(ChatColor.GOLD + "独自エンチャント一覧（仮定義含む）:");
                for (CustomEnchantCatalog.Def def : this.catalog.all()) {
                    sender.sendMessage(ChatColor.YELLOW + def.id() + ChatColor.GRAY + " - " + def.name()
                        + " Lv" + def.maxLevel() + " / " + def.description()
                        + (def.provisional() ? "（仮）" : ""));
                }
                return true;
            }
            case "reload" -> {
                if (!sender.hasPermission("mifron.admin") && !sender.isOp()) {
                    sender.sendMessage(ChatColor.RED + "権限がありません。");
                    return true;
                }
                this.load();
                sender.sendMessage(ChatColor.GREEN + "独自エンチャント定義を再読み込みしました: " + this.catalog.size() + "種");
                return true;
            }
            case "give" -> {
                if (!sender.hasPermission("mifron.admin") && !sender.isOp()) {
                    sender.sendMessage(ChatColor.RED + "権限がありません。");
                    return true;
                }
                if (!(sender instanceof Player player)) {
                    sender.sendMessage("Player only.");
                    return true;
                }
                if (args.length < 3) {
                    sender.sendMessage(ChatColor.YELLOW + "/mf enchant give <id> [level]");
                    return true;
                }
                CustomEnchantCatalog.Def def = this.catalog.byId(args[2]);
                if (def == null) {
                    sender.sendMessage(ChatColor.RED + "未知のエンチャントID: " + args[2]);
                    return true;
                }
                int level = 1;
                if (args.length >= 4) {
                    try {
                        level = Integer.parseInt(args[3]);
                    } catch (NumberFormatException ignored) {
                        sender.sendMessage(ChatColor.RED + "level は数字で指定してください。");
                        return true;
                    }
                }
                ItemStack book = this.createBook(def, level);
                player.getInventory().addItem(book).values()
                    .forEach(left -> player.getWorld().dropItemNaturally(player.getLocation(), left));
                sender.sendMessage(ChatColor.GREEN + "エンチャント本を渡しました: " + def.name());
                return true;
            }
            case "propose" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage("Player only.");
                    return true;
                }
                if (args.length < 7) {
                    sender.sendMessage(ChatColor.YELLOW
                        + "/mf enchant propose <名前> <効果種別> <対象> <最大Lv> <説明>");
                    sender.sendMessage(ChatColor.GRAY
                        + "効果種別: mining_speed/ore_highlight/smelt_drops/durability_save/"
                        + "move_speed/lifesteal/shockwave/water_breathing/fall_reduce/xp_boost/immortal_material/lava_walker/jump_boost");
                    sender.sendMessage(ChatColor.GRAY
                        + "対象: pickaxe/sword/axe/mace/helmet/boots/armor/tool/weapon/all");
                    return true;
                }
                int maxLevel;
                try {
                    maxLevel = Integer.parseInt(args[5]);
                } catch (NumberFormatException ignored) {
                    sender.sendMessage(ChatColor.RED + "最大Lvは数字で指定してください。");
                    return true;
                }
                String description = String.join(" ",
                    java.util.Arrays.copyOfRange(args, 6, args.length));
                String id = this.plugin.proposalManager.submitEnchant(
                    player, args[2], description, args[4], args[3], maxLevel);
                sender.sendMessage(ChatColor.GREEN + "エンチャント提案を送りました: " + id);
                sender.sendMessage(ChatColor.GRAY + "/mf vote で投票が集まると採用審査に入ります。");
                return true;
            }
            default -> {
                sender.sendMessage(ChatColor.YELLOW + "/mf enchant list|propose|give <id> [level]|reload");
                return true;
            }
        }
    }

    ItemStack createBook(CustomEnchantCatalog.Def def, int level) {
        int clamped = Math.max(1, Math.min(def.maxLevel(), level));
        ItemStack book = new ItemStack(Material.ENCHANTED_BOOK);
        ItemMeta meta = book.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ChatColor.LIGHT_PURPLE + def.name() + " " + clamped);
            List<String> lore = new ArrayList<>();
            lore.add(ChatColor.GRAY + def.description());
            lore.add(ChatColor.DARK_GRAY + "対象をオフハンドに持って右クリックで付与");
            if (def.provisional()) {
                lore.add(ChatColor.DARK_GRAY + "仮定義（本判定待ち）");
            }
            meta.setLore(lore);
            meta.getPersistentDataContainer().set(this.bookKey, PersistentDataType.STRING,
                def.id() + ":" + clamped);
            book.setItemMeta(meta);
        }
        return book;
    }

    // ------------------------------------------------------------------
    // 付与
    // ------------------------------------------------------------------

    @EventHandler
    public void onUseBook(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Player player = event.getPlayer();
        ItemStack book = player.getInventory().getItemInMainHand();
        Map<String, Integer> bookEnchant = this.bookEnchant(book);
        if (bookEnchant.isEmpty()) {
            return;
        }
        ItemStack target = player.getInventory().getItemInOffHand();
        if (target == null || target.getType().isAir()) {
            player.sendMessage(ChatColor.YELLOW + "付けたいアイテムをオフハンドに持ってください。");
            return;
        }
        Map.Entry<String, Integer> entry = bookEnchant.entrySet().iterator().next();
        CustomEnchantCatalog.Def def = this.catalog.byId(entry.getKey());
        if (def == null) {
            player.sendMessage(ChatColor.RED + "この本のエンチャント定義が見つかりません。");
            return;
        }
        if (!CustomEnchantCatalog.canApply(def, target.getType())) {
            player.sendMessage(ChatColor.RED + def.name() + " はこのアイテムには付けられません。");
            return;
        }
        if ("immortal_material".equals(def.effectType()) && target.getAmount() > 1) {
            // 不滅はスタック不可（最大1）。スタック状態では付与せず、
            // 1個に分けてから付けてもらう（残りを消さないための安全側）。
            player.sendMessage(ChatColor.YELLOW
                + def.name() + " はスタックできないため、1個に分けてから付与してください。");
            return;
        }
        Map<String, Integer> current = this.enchantsOf(target);
        int existing = current.getOrDefault(def.id(), 0);
        int next = Math.min(def.maxLevel(), Math.max(existing, entry.getValue()));
        if (next <= existing) {
            player.sendMessage(ChatColor.YELLOW + "すでに同じか高いレベルが付いています。");
            return;
        }
        current.put(def.id(), next);
        this.writeEnchants(target, current);
        player.getInventory().setItemInOffHand(target);
        if (book.getAmount() <= 1) {
            player.getInventory().setItemInMainHand(null);
        } else {
            book.setAmount(book.getAmount() - 1);
        }
        event.setCancelled(true);
        player.sendMessage(ChatColor.GREEN + def.name() + " " + next + " を付与しました。");
    }

    private Map<String, Integer> bookEnchant(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return Map.of();
        }
        String raw = item.getItemMeta().getPersistentDataContainer()
            .get(this.bookKey, PersistentDataType.STRING);
        return CustomEnchantCatalog.decode(raw);
    }

    Map<String, Integer> enchantsOf(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return new java.util.LinkedHashMap<>();
        }
        String raw = item.getItemMeta().getPersistentDataContainer()
            .get(this.enchantsKey, PersistentDataType.STRING);
        return CustomEnchantCatalog.decode(raw);
    }

    private void writeEnchants(ItemStack item, Map<String, Integer> levels) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return;
        }
        meta.getPersistentDataContainer().set(this.enchantsKey, PersistentDataType.STRING,
            CustomEnchantCatalog.encode(levels));
        List<String> lore = new ArrayList<>();
        if (meta.hasLore() && meta.getLore() != null) {
            for (String line : meta.getLore()) {
                if (!line.startsWith(ChatColor.LIGHT_PURPLE + "✦")) {
                    lore.add(line);
                }
            }
        }
        for (Map.Entry<String, Integer> entry : levels.entrySet()) {
            CustomEnchantCatalog.Def def = this.catalog.byId(entry.getKey());
            String label = def == null ? entry.getKey() : def.name();
            lore.add(ChatColor.LIGHT_PURPLE + "✦" + label + " " + entry.getValue());
        }
        meta.setLore(lore);
        if (this.catalog.hasEffectType(levels, "immortal_material")) {
            // 不滅の代償: スタックできない（最大スタック数1）。
            meta.setMaxStackSize(1);
        }
        item.setItemMeta(meta);
    }

    /** アイテム群から指定効果種別の合計レベル×効果量を返す。 */
    private double effectPower(ItemStack item, String effectType) {
        double total = 0;
        for (Map.Entry<String, Integer> entry : this.enchantsOf(item).entrySet()) {
            CustomEnchantCatalog.Def def = this.catalog.byId(entry.getKey());
            if (def != null && effectType.equals(def.effectType())) {
                total += def.perLevel() * entry.getValue();
            }
        }
        return total;
    }

    private double wornEffectPower(Player player, String effectType) {
        double total = 0;
        for (ItemStack armor : player.getInventory().getArmorContents()) {
            total += this.effectPower(armor, effectType);
        }
        return total;
    }

    // ------------------------------------------------------------------
    // 効果
    // ------------------------------------------------------------------

    private void tickPassiveEffects() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            ItemStack held = player.getInventory().getItemInMainHand();
            double mining = this.effectPower(held, "mining_speed");
            if (mining > 0) {
                int amplifier = Math.max(0, (int) Math.round(mining) - 1);
                player.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 40, amplifier, true, false));
            }
            double move = this.wornEffectPower(player, "move_speed");
            if (move > 0) {
                int amplifier = Math.max(0, (int) Math.round(move) - 1);
                player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 40, amplifier, true, false));
            }
            ItemStack helmet = player.getInventory().getHelmet();
            double breath = this.effectPower(helmet, "water_breathing");
            if (breath > 0 && player.isInWater()) {
                player.addPotionEffect(new PotionEffect(PotionEffectType.WATER_BREATHING, 40, 0, true, false));
            }
            double sense = this.effectPower(held, "ore_highlight");
            if (sense > 0) {
                this.highlightNearestOre(player, (int) Math.round(sense));
            }
            ItemStack boots = player.getInventory().getBoots();
            double jump = this.effectPower(boots, "jump_boost");
            if (jump > 0) {
                int amplifier = Math.max(0, (int) Math.round(jump) - 1);
                player.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, 40, amplifier, true, false));
            }
            double lava = this.effectPower(boots, "lava_walker");
            if (lava > 0) {
                this.walkOnLava(player, Math.max(1, (int) Math.round(lava)));
            }
        }
    }

    /**
     * 溶岩渡り: 足元とその1つ下の溶岩を一時的に黒曜石へ変えて歩けるようにする。
     * 変えたブロックは約5秒後に溶岩へ戻す（その間に壊された・置き換わった場合は戻さない）。
     * 溶岩に触れて燃えた分は消火する。落下で溶岩へ突っ込んだ場合は変換が間に合わず
     * ダメージを受けることがある。
     */
    private void walkOnLava(Player player, int radius) {
        if (player.getFireTicks() > 0) {
            player.setFireTicks(0);
        }
        Location feet = player.getLocation();
        for (int dy = 0; dy >= -1; dy--) {
            for (int x = -radius; x <= radius; x++) {
                for (int z = -radius; z <= radius; z++) {
                    Block block = feet.clone().add(x, dy, z).getBlock();
                    if (block.getType() != Material.LAVA) {
                        continue;
                    }
                    Location location = block.getLocation();
                    if (!this.lavaWalkerBlocks.add(location)) {
                        continue;
                    }
                    block.setType(Material.OBSIDIAN, false);
                    Bukkit.getScheduler().runTaskLater(this.plugin, () -> {
                        this.lavaWalkerBlocks.remove(location);
                        Block current = location.getBlock();
                        if (current.getType() == Material.OBSIDIAN) {
                            current.setType(Material.LAVA, false);
                        }
                    }, 100L);
                }
            }
        }
    }

    private void highlightNearestOre(Player player, int radius) {
        Location origin = player.getLocation();
        Block nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        int clamped = Math.max(2, Math.min(16, radius));
        for (int x = -clamped; x <= clamped; x++) {
            for (int y = -clamped; y <= clamped; y++) {
                for (int z = -clamped; z <= clamped; z++) {
                    Block block = origin.clone().add(x, y, z).getBlock();
                    if (!block.getType().name().endsWith("_ORE")) {
                        continue;
                    }
                    double distance = block.getLocation().distanceSquared(origin);
                    if (distance < nearestDistance) {
                        nearestDistance = distance;
                        nearest = block;
                    }
                }
            }
        }
        if (nearest != null) {
            player.spawnParticle(Particle.END_ROD,
                nearest.getLocation().add(0.5, 0.5, 0.5), 4, 0.3, 0.3, 0.3, 0.0);
        }
    }

    /**
     * 不滅（immortal_material）付き材料はクラフトで消費されない。
     * 特殊クラフトも通常の作業台経由（PrepareItemCraftEvent で結果差し替え）
     * のため、この CraftItemEvent 1か所で通常クラフトと特殊クラフトの
     * 両方をカバーする。消費そのものはバニラが行うので、成立した
     * クラフトの直後に不滅材料を1個ずつ返却する。不滅は最大スタック数1
     * なので、シフトクリックでも1回分しか作れず返却は1個で釣り合う。
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCraft(CraftItemEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        List<ItemStack> returns = new ArrayList<>();
        for (ItemStack ingredient : event.getInventory().getMatrix()) {
            if (ingredient == null || ingredient.getType().isAir()) {
                continue;
            }
            if (this.catalog.hasEffectType(this.enchantsOf(ingredient), "immortal_material")) {
                ItemStack back = ingredient.clone();
                back.setAmount(1);
                returns.add(back);
            }
        }
        if (returns.isEmpty()) {
            return;
        }
        Bukkit.getScheduler().runTask(this.plugin, () -> {
            for (ItemStack back : returns) {
                player.getInventory().addItem(back).values()
                    .forEach(left -> player.getWorld()
                        .dropItemNaturally(player.getLocation(), left));
            }
        });
    }

    @EventHandler
    public void onItemDamage(PlayerItemDamageEvent event) {
        double save = this.effectPower(event.getItem(), "durability_save");
        if (save > 0 && this.random.nextDouble() < Math.min(0.9, save)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onFall(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL) {
            return;
        }
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        double reduce = this.effectPower(player.getInventory().getBoots(), "fall_reduce");
        if (reduce > 0) {
            event.setDamage(event.getDamage() * Math.max(0.0, 1.0 - Math.min(0.9, reduce)));
        }
    }

    @EventHandler
    public void onHit(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player)) {
            return;
        }
        ItemStack held = player.getInventory().getItemInMainHand();
        double lifesteal = this.effectPower(held, "lifesteal");
        if (lifesteal > 0) {
            double heal = event.getFinalDamage() * Math.min(0.5, lifesteal);
            player.setHealth(Math.min(player.getMaxHealth(), player.getHealth() + heal));
        }
        double shock = this.effectPower(held, "shockwave");
        if (shock > 0 && event.getEntity() instanceof LivingEntity target) {
            Vector push = target.getLocation().toVector()
                .subtract(player.getLocation().toVector()).normalize().multiply(shock);
            push.setY(0.35);
            target.setVelocity(target.getVelocity().add(push));
        }
    }

    @EventHandler
    public void onExp(PlayerExpChangeEvent event) {
        Player player = event.getPlayer();
        double boost = this.effectPower(player.getInventory().getItemInMainHand(), "xp_boost")
            + this.wornEffectPower(player, "xp_boost");
        if (boost > 0 && event.getAmount() > 0) {
            event.setAmount((int) Math.round(event.getAmount() * (1.0 + boost)));
        }
    }

    /** 精錬で変換されるドロップの対応（純粋関数、テスト用）。対象外は null。 */
    static Material smeltedForm(Material drop) {
        return switch (drop) {
            case RAW_IRON -> Material.IRON_INGOT;
            case RAW_GOLD -> Material.GOLD_INGOT;
            case RAW_COPPER -> Material.COPPER_INGOT;
            default -> null;
        };
    }

    @EventHandler
    public void onMine(org.bukkit.event.block.BlockDropItemEvent event) {
        Player player = event.getPlayer();
        double power = this.effectPower(player.getInventory().getItemInMainHand(), "smelt_drops");
        if (power <= 0) {
            return;
        }
        for (org.bukkit.entity.Item item : event.getItems()) {
            ItemStack stack = item.getItemStack();
            Material smelted = smeltedForm(stack.getType());
            if (smelted != null) {
                stack.setType(smelted);
                item.setItemStack(stack);
            }
        }
    }
}
