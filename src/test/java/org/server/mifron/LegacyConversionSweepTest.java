package org.server.mifron;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Barrel;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.block.Container;
import org.bukkit.entity.Item;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.BundleMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

/**
 * 削除済みレリック／特殊クラフトの変換が保管庫を開いたとき・拾得時にも
 * 走ることと、余剰素材を含めてアイテムが増殖・消失しないこと。
 */
class LegacyConversionSweepTest {

    private ServerMock server;
    private Mifron plugin;
    private PlayerMock player;
    private World world;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        plugin = MockBukkit.load(Mifron.class);
        world = server.addSimpleWorld("world");
        player = server.addPlayer("SweepBot");
        player.teleport(new Location(world, 0.5, 64, 0.5));
        player.getInventory().clear();
        player.getEnderChest().clear();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    // ------------------------------------------------------------------
    // 部品
    // ------------------------------------------------------------------

    private ItemStack tagged(Material material, String key, String id) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer()
            .set(new NamespacedKey(plugin, key), PersistentDataType.STRING, id);
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack legacyRelic(Material material, String id) {
        return tagged(material, "relic_id", id);
    }

    private ItemStack legacySpecial(Material material, String id) {
        return tagged(material, "special_craft", id);
    }

    private String tagOf(ItemStack item, String key) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer()
            .get(new NamespacedKey(plugin, key), PersistentDataType.STRING);
    }

    private Inventory chestInventory() {
        Block block = world.getBlockAt(1, 64, 0);
        block.setType(Material.CHEST);
        return ((Chest) block.getState()).getInventory();
    }

    private Inventory barrelInventory() {
        Block block = world.getBlockAt(1, 64, 0);
        block.setType(Material.BARREL);
        return ((Barrel) block.getState()).getInventory();
    }

    /** 開く操作＋両ハンドラを明示実行（自動発火していても二重変換にならない）。 */
    private void openTop(Inventory top) {
        InventoryView view = player.openInventory(top);
        assertNotNull(view);
        InventoryOpenEvent event = new InventoryOpenEvent(view);
        plugin.relicFeature.onInventoryOpen(event);
        plugin.specialCraftToolFeature.onInventoryOpen(event);
    }

    private void pickup(ItemStack stack) {
        Item entity = world.dropItem(player.getLocation(), stack);
        EntityPickupItemEvent event = new EntityPickupItemEvent(player, entity, 0);
        plugin.relicFeature.onPickup(event);
        plugin.specialCraftToolFeature.onPickup(event);
        // 拾得が成立したものとして、変換後のスタックを手元へ移す。
        player.getInventory().addItem(entity.getItemStack());
        entity.remove();
    }

    /** インベントリ＋バンドル／シュルカー中身まで含めた素材総数。 */
    private int countAll(Inventory inventory, Material material) {
        int total = 0;
        for (ItemStack item : inventory.getContents()) {
            total += countAll(item, material);
        }
        return total;
    }

    private int countAll(ItemStack item, Material material) {
        if (item == null || item.getType().isAir()) return 0;
        int total = item.getType() == material ? item.getAmount() : 0;
        if (item.hasItemMeta() && item.getItemMeta() instanceof BundleMeta) {
            BundleMeta bundle = (BundleMeta) item.getItemMeta();
            for (ItemStack child : bundle.getItems()) {
                total += countAll(child, material);
            }
        }
        if (item.hasItemMeta() && item.getItemMeta() instanceof BlockStateMeta) {
            BlockStateMeta meta = (BlockStateMeta) item.getItemMeta();
            if (meta.hasBlockState() && meta.getBlockState() instanceof Container) {
                Container container = (Container) meta.getBlockState();
                total += countAll(container.getInventory(), material);
            }
        }
        return total;
    }

    private int countDropped(Material material) {
        int total = 0;
        for (Item entity : world.getEntitiesByClass(Item.class)) {
            if (entity.getItemStack().getType() == material) {
                total += entity.getItemStack().getAmount();
            }
        }
        return total;
    }

    private int countEverywhere(Inventory top, Material material) {
        return countAll(top, material)
            + countAll(player.getInventory(), material)
            + countDropped(material);
    }

    // ------------------------------------------------------------------
    // 保管庫を開いたとき
    // ------------------------------------------------------------------

    @Test
    void openingChestConvertsLegacyItemsAndPlacesSurplusInEmptySlots() {
        Inventory chest = chestInventory();
        chest.setItem(0, legacyRelic(Material.ECHO_SHARD, "resonance"));
        chest.setItem(1, legacySpecial(Material.BOW, "sniper_bow"));
        chest.setItem(2, legacySpecial(Material.CROSSBOW, "repeating_crossbow"));
        chest.setItem(3, legacyRelic(Material.MACE, "thunder_hammer"));
        chest.setItem(4, new ItemStack(Material.DIAMOND, 5));

        openTop(chest);

        assertEquals(Material.ECHO_SHARD, chest.getItem(0).getType());
        assertEquals(null, tagOf(chest.getItem(0), "relic_id"));
        assertEquals(Material.BOW, chest.getItem(1).getType());
        assertEquals(null, tagOf(chest.getItem(1), "special_craft"));
        assertEquals(Material.CROSSBOW, chest.getItem(2).getType());
        assertEquals(null, tagOf(chest.getItem(2), "special_craft"));
        // 現行レリックと通常アイテムはそのまま。
        assertEquals("thunder_hammer", tagOf(chest.getItem(3), "relic_id"));
        assertEquals(5, chest.getItem(4).getAmount());
        // 余剰素材はチェストの空きスロットへ。総数は増えも減りもしない。
        assertEquals(1, countEverywhere(chest, Material.SPYGLASS));
        assertEquals(1, countEverywhere(chest, Material.DISPENSER));
        assertEquals(1, countEverywhere(chest, Material.BARREL));
        assertEquals(1, countAll(chest, Material.SPYGLASS));
        assertEquals(0, countDropped(Material.SPYGLASS));
        assertEquals(5, countEverywhere(chest, Material.DIAMOND));
    }

    @Test
    void openingFullBarrelDropsSurplusInsteadOfLosingIt() {
        Inventory barrel = barrelInventory();
        barrel.setItem(0, legacySpecial(Material.BOW, "sniper_bow"));
        for (int slot = 1; slot < barrel.getSize(); slot++) {
            barrel.setItem(slot, new ItemStack(Material.COBBLESTONE, 64));
        }

        openTop(barrel);

        assertEquals(Material.BOW, barrel.getItem(0).getType());
        assertEquals(null, tagOf(barrel.getItem(0), "special_craft"));
        // 空きスロットが無いので望遠鏡はドロップ。消えていない。
        assertEquals(1, countDropped(Material.SPYGLASS));
        assertEquals(1, countEverywhere(barrel, Material.SPYGLASS));
        assertEquals(26 * 64, countEverywhere(barrel, Material.COBBLESTONE));
    }

    @Test
    void customGuiInventoryIsNotConverted() {
        Inventory gui = server.createInventory(null, 27);
        gui.setItem(0, legacySpecial(Material.BOW, "sniper_bow"));

        openTop(gui);

        assertEquals("sniper_bow", tagOf(gui.getItem(0), "special_craft"));
        assertEquals(0, countEverywhere(gui, Material.SPYGLASS));
    }

    @Test
    @SuppressWarnings("unchecked")
    void infiniteBundleContentsReturnConvertedToOpener() throws Exception {
        UUID bundleId = UUID.randomUUID();
        ItemStack bundle = legacyRelic(Material.BUNDLE, "infinite_bundle");
        ItemMeta meta = bundle.getItemMeta();
        meta.getPersistentDataContainer().set(
            new NamespacedKey(plugin, "bundle_id"), PersistentDataType.STRING,
            bundleId.toString());
        bundle.setItemMeta(meta);

        Field field = RelicFeature.class.getDeclaredField("bundleContents");
        field.setAccessible(true);
        Map<UUID, List<ItemStack>> contents =
            (Map<UUID, List<ItemStack>>) field.get(plugin.relicFeature);
        contents.put(bundleId, new ArrayList<>(List.of(
            new ItemStack(Material.DIAMOND, 7),
            legacySpecial(Material.BOW, "sniper_bow"))));

        Inventory chest = chestInventory();
        chest.setItem(0, bundle);
        openTop(chest);

        // バンドル自体は通常バンドルへ、中身は開いたプレイヤーへ変換済みで返る。
        assertEquals(Material.BUNDLE, chest.getItem(0).getType());
        assertEquals(null, tagOf(chest.getItem(0), "relic_id"));
        assertEquals(7, countAll(player.getInventory(), Material.DIAMOND));
        assertEquals(1, countAll(player.getInventory(), Material.BOW));
        assertEquals(1, countAll(player.getInventory(), Material.SPYGLASS));
        for (ItemStack item : player.getInventory().getContents()) {
            assertFalse("sniper_bow".equals(tagOf(item, "special_craft")));
        }
        assertFalse(contents.containsKey(bundleId));
    }

    // ------------------------------------------------------------------
    // 入れ子（バンドル／シュルカーボックス）
    // ------------------------------------------------------------------

    @Test
    void bundleContentsAreConvertedRecursively() {
        ItemStack bundle = new ItemStack(Material.BUNDLE);
        BundleMeta meta = (BundleMeta) bundle.getItemMeta();
        meta.setItems(List.of(
            legacySpecial(Material.BOW, "sniper_bow"),
            legacyRelic(Material.ECHO_SHARD, "resonance"),
            new ItemStack(Material.STRING, 10)));
        bundle.setItemMeta(meta);

        Inventory chest = chestInventory();
        chest.setItem(0, bundle);
        openTop(chest);

        ItemStack after = chest.getItem(0);
        BundleMeta afterMeta = (BundleMeta) after.getItemMeta();
        // 弓は変換されてバンドル内へ。望遠鏡は余剰として外へ。
        // 弓だけで容量いっぱいのため、残響の欠片と糸は容量超過分として
        // チェストの空きスロットへ出る（消えない）。
        assertEquals(1, countAll(after, Material.BOW));
        assertEquals(1, countEverywhere(chest, Material.ECHO_SHARD));
        for (ItemStack child : afterMeta.getItems()) {
            assertEquals(null, tagOf(child, "special_craft"));
            assertEquals(null, tagOf(child, "relic_id"));
        }
        // 容量超過分（糸）も含めて総数は保存される。
        assertEquals(1, countEverywhere(chest, Material.SPYGLASS));
        assertEquals(10, countEverywhere(chest, Material.STRING));
        assertTrue(LegacyItemSweep.bundleWeight(afterMeta.getItems(), 0) <= 64.0);
    }

    @Test
    void shulkerBoxContentsAreConvertedRecursively() {
        ItemStack shulker = new ItemStack(Material.SHULKER_BOX);
        BlockStateMeta meta = (BlockStateMeta) shulker.getItemMeta();
        Container container = (Container) meta.getBlockState();
        container.getInventory().setItem(0,
            legacySpecial(Material.CROSSBOW, "repeating_crossbow"));
        container.getInventory().setItem(1, legacyRelic(Material.BOW, "artemis"));
        container.getInventory().setItem(2, new ItemStack(Material.DIAMOND, 3));
        meta.setBlockState(container);
        shulker.setItemMeta(meta);

        Inventory chest = chestInventory();
        chest.setItem(0, shulker);
        openTop(chest);

        ItemStack after = chest.getItem(0);
        // 余剰（発射装置・樽）はシュルカー内の空きスロットへ。
        assertEquals(1, countAll(after, Material.CROSSBOW));
        assertEquals(1, countAll(after, Material.BOW));
        assertEquals(1, countAll(after, Material.DISPENSER));
        assertEquals(1, countAll(after, Material.BARREL));
        assertEquals(3, countAll(after, Material.DIAMOND));
        BlockStateMeta afterMeta = (BlockStateMeta) after.getItemMeta();
        Container afterContainer = (Container) afterMeta.getBlockState();
        for (ItemStack child : afterContainer.getInventory().getContents()) {
            assertEquals(null, tagOf(child, "special_craft"));
            assertEquals(null, tagOf(child, "relic_id"));
        }
        assertEquals(0, countDropped(Material.DISPENSER));
    }

    // ------------------------------------------------------------------
    // 拾得時・ログイン時
    // ------------------------------------------------------------------

    @Test
    void pickupConvertsLegacySpecialCraft() {
        pickup(legacySpecial(Material.BOW, "sniper_bow"));

        assertEquals(1, countAll(player.getInventory(), Material.BOW));
        assertEquals(1, countAll(player.getInventory(), Material.SPYGLASS));
        for (ItemStack item : player.getInventory().getContents()) {
            assertFalse("sniper_bow".equals(tagOf(item, "special_craft")));
        }
    }

    @Test
    void pickupConvertsLegacyRelicFormSniperBowWithRefund() {
        // 旧レリック形式の狙撃弓は効果ハンドラだけ生きていた経路。
        pickup(legacyRelic(Material.BOW, "sniper_bow"));

        assertEquals(1, countAll(player.getInventory(), Material.BOW));
        assertEquals(1, countAll(player.getInventory(), Material.SPYGLASS));
        for (ItemStack item : player.getInventory().getContents()) {
            assertFalse("sniper_bow".equals(tagOf(item, "relic_id")));
        }
    }

    @Test
    void joinConversionDropsSurplusWhenInventoryFull() {
        player.getInventory().setItem(0, legacySpecial(Material.BOW, "sniper_bow"));
        for (int slot = 1; slot < player.getInventory().getSize(); slot++) {
            player.getInventory().setItem(slot, new ItemStack(Material.COBBLESTONE, 64));
        }

        PlayerJoinEvent event = new PlayerJoinEvent(player, net.kyori.adventure.text.Component.text("join"));
        plugin.relicFeature.onJoin(event);
        plugin.specialCraftToolFeature.onJoin(event);

        assertEquals(Material.BOW, player.getInventory().getItem(0).getType());
        assertEquals(null, tagOf(player.getInventory().getItem(0), "special_craft"));
        // 満杯でも望遠鏡はドロップで残る（従来は addItem の余りが消えていた）。
        assertEquals(1, countAll(player.getInventory(), Material.SPYGLASS)
            + countDropped(Material.SPYGLASS));
    }

    // ------------------------------------------------------------------
    // 返却表の個数計算
    // ------------------------------------------------------------------

    @Test
    void refundStacksScaleWithAmountAndChunkByMaxStack() {
        List<ItemStack> steel = SpecialCraftToolFeature.refundStacks("steel_furnace", 20);
        int ironBlocks = 0;
        int furnaces = 0;
        for (ItemStack stack : steel) {
            if (stack.getType() == Material.IRON_BLOCK) ironBlocks += stack.getAmount();
            if (stack.getType() == Material.FURNACE) furnaces += stack.getAmount();
        }
        assertEquals(160, ironBlocks);
        assertEquals(20, furnaces);
        for (ItemStack stack : steel) {
            assertTrue(stack.getAmount() <= stack.getMaxStackSize());
        }

        List<ItemStack> sniper = SpecialCraftToolFeature.refundStacks("sniper_bow", 3);
        int bows = 0;
        int bowStacks = 0;
        int spyglasses = 0;
        for (ItemStack stack : sniper) {
            if (stack.getType() == Material.BOW) {
                bows += stack.getAmount();
                bowStacks++;
            }
            if (stack.getType() == Material.SPYGLASS) spyglasses += stack.getAmount();
        }
        assertEquals(3, bows);
        assertEquals(3, spyglasses);
        // 弓は単品スタックなので3スタックに分かれる（重なって消えない）。
        assertEquals(3, bowStacks);

        assertTrue(SpecialCraftToolFeature.refundStacks("hookshot", 1).isEmpty());
        assertTrue(SpecialCraftToolFeature.refundStacks("unknown_id", 1).isEmpty());
        assertTrue(SpecialCraftToolFeature.refundStacks(null, 1).isEmpty());
    }
}
