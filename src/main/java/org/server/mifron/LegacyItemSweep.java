package org.server.mifron;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.block.BlockState;
import org.bukkit.block.Container;
import org.bukkit.block.DoubleChest;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Merchant;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.BundleMeta;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * 削除済みアイテム変換の走査部（2026-12-25）。
 *
 * <p>変換そのもの（何に置き換えるか）は呼び出し側の {@link Converter} が決め、
 * ここは「どこを見るか」だけを担う。チェスト・樽・シュルカーボックス等の
 * 開いた側インベントリ全スロット、バンドルとシュルカーボックス
 * （BlockStateMeta を持つコンテナアイテム）の中身を再帰的に走査する。
 *
 * <p>置換で生じた余剰（狙撃弓の望遠鏡など）は呼び出し側へ返し、
 * 保管系インベントリでは空きスロットへ、入らなければドロップする。
 * アイテムを増やしたり消したりしないことがこのクラスの責務である。
 */
final class LegacyItemSweep {

    /** 入れ子の上限。細工された深い入れ子で無限再帰しないための歯止め。 */
    static final int MAX_DEPTH = 8;

    /** バンドルの容量（バニラの重み単位）。 */
    private static final double BUNDLE_CAPACITY = 64.0;

    private LegacyItemSweep() {
    }

    /** 1スタックの変換結果。changed のとき surplus が余剰スタック。 */
    record Result(boolean changed, List<ItemStack> surplus) {
        static final Result UNCHANGED = new Result(false, List.of());

        static Result changed(List<ItemStack> surplus) {
            return new Result(true, surplus == null ? List.of() : surplus);
        }
    }

    /** インベントリ走査の結果。surplus は置き場がなく残った余剰。 */
    record SweepResult(boolean changed, List<ItemStack> surplus) {
    }

    /**
     * 1スタックをその場で変換する。変換したら {@link Result#changed}、
     * 対象でなければ {@link Result#UNCHANGED}。コンテナの中身は見ない
     * （再帰はこのクラスが行う）。
     */
    interface Converter {
        Result convert(Player player, ItemStack item);
    }

    // ------------------------------------------------------------------
    // 走査
    // ------------------------------------------------------------------

    /**
     * インベントリ全スロットを変換する。余剰はまず同じインベントリの
     * 空きスロットへ置き（{@code placeSurplus} のとき）、
     * 置ききれなかった分を結果の surplus で返す。
     */
    static SweepResult sweepInventory(Player player, Inventory inventory,
            Converter converter, boolean placeSurplus) {
        return sweepInventory(player, inventory, converter, placeSurplus, 0);
    }

    private static SweepResult sweepInventory(Player player, Inventory inventory,
            Converter converter, boolean placeSurplus, int depth) {
        boolean changed = false;
        List<ItemStack> surplus = new ArrayList<>();
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack item = inventory.getItem(slot);
            if (item == null || item.getType().isAir()) {
                continue;
            }
            Result result = convertNested(player, item, converter, depth);
            if (result.changed()) {
                inventory.setItem(slot, item);
                changed = true;
            }
            surplus.addAll(result.surplus());
        }
        if (placeSurplus && !surplus.isEmpty()) {
            List<ItemStack> remaining = placeInEmptySlots(inventory, surplus);
            if (remaining.size() != surplus.size()) {
                changed = true;
            }
            surplus = remaining;
        }
        return new SweepResult(changed, surplus);
    }

    /**
     * 1スタックを変換し、対象でなければバンドル／コンテナアイテムの
     * 中身を再帰的に変換する。余剰は外側へ返す（中身の容量を超えた分も含む）。
     */
    static Result convertNested(Player player, ItemStack item, Converter converter) {
        return convertNested(player, item, converter, 0);
    }

    private static Result convertNested(Player player, ItemStack item,
            Converter converter, int depth) {
        if (item == null || item.getType().isAir() || depth > MAX_DEPTH) {
            return Result.UNCHANGED;
        }
        Result direct = converter.convert(player, item);
        if (direct.changed()) {
            return direct;
        }
        if (!item.hasItemMeta()) {
            return Result.UNCHANGED;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta instanceof BundleMeta bundle) {
            return convertBundleContents(player, item, bundle, converter, depth);
        }
        if (meta instanceof BlockStateMeta blockStateMeta && blockStateMeta.hasBlockState()
                && blockStateMeta.getBlockState() instanceof Container container) {
            SweepResult inner = sweepInventory(player, container.getInventory(),
                converter, true, depth + 1);
            if (!inner.changed()) {
                return Result.UNCHANGED;
            }
            blockStateMeta.setBlockState(container);
            item.setItemMeta(blockStateMeta);
            return Result.changed(inner.surplus());
        }
        return Result.UNCHANGED;
    }

    private static Result convertBundleContents(Player player, ItemStack item,
            BundleMeta bundle, Converter converter, int depth) {
        List<ItemStack> contents = new ArrayList<>(bundle.getItems());
        List<ItemStack> surplus = new ArrayList<>();
        boolean changed = false;
        for (int i = 0; i < contents.size(); i++) {
            ItemStack child = contents.get(i);
            if (child == null || child.getType().isAir()) {
                continue;
            }
            Result result = convertNested(player, child, converter, depth + 1);
            if (result.changed()) {
                contents.set(i, child);
                changed = true;
            }
            // 余剰はバンドルへ戻さない。容量を圧迫して壊れたスタックに
            // なるより、外側（空きスロット／プレイヤー／ドロップ）へ出す。
            surplus.addAll(result.surplus());
        }
        // 置換で重くなって容量を超えたら、末尾から外へ出して容量内に収める。
        // 消さずに surplus へ移すので総数は変わらない。
        // 変換が起きていないバンドルは触らない。
        while (changed && !contents.isEmpty()
                && bundleWeight(contents, 0) > BUNDLE_CAPACITY) {
            surplus.add(contents.remove(contents.size() - 1));
            changed = true;
        }
        if (!changed) {
            return Result.UNCHANGED;
        }
        bundle.setItems(contents);
        item.setItemMeta(bundle);
        return Result.changed(surplus);
    }

    /** バニラのバンドル重み（64 ÷ 最大スタック数 × 個数、バンドル自体は 4＋中身）。 */
    static double bundleWeight(List<ItemStack> contents, int depth) {
        double weight = 0.0;
        for (ItemStack item : contents) {
            if (item == null || item.getType().isAir()) {
                continue;
            }
            if (depth < MAX_DEPTH && item.hasItemMeta()
                    && item.getItemMeta() instanceof BundleMeta nested) {
                weight += (4.0 + bundleWeight(nested.getItems(), depth + 1))
                    * Math.max(1, item.getAmount());
            } else {
                int maxStack = Math.max(1, item.getMaxStackSize());
                weight += (BUNDLE_CAPACITY / maxStack) * Math.max(1, item.getAmount());
            }
        }
        return weight;
    }

    // ------------------------------------------------------------------
    // 余剰の置き場
    // ------------------------------------------------------------------

    /** 空きスロットへ順に置き、置ききれなかった分を返す。 */
    static List<ItemStack> placeInEmptySlots(Inventory inventory, List<ItemStack> stacks) {
        List<ItemStack> remaining = new ArrayList<>(stacks);
        for (int slot = 0; slot < inventory.getSize() && !remaining.isEmpty(); slot++) {
            ItemStack current = inventory.getItem(slot);
            if (current == null || current.getType().isAir()) {
                inventory.setItem(slot, remaining.remove(0));
            }
        }
        return remaining;
    }

    /** プレイヤーのインベントリへ入れ、入らなければ足元へ落とす。 */
    static void giveOrDrop(Player player, List<ItemStack> stacks) {
        if (player == null) {
            return;
        }
        for (ItemStack stack : stacks) {
            if (stack == null || stack.getType().isAir() || stack.getAmount() <= 0) {
                continue;
            }
            for (ItemStack leftover : player.getInventory().addItem(stack.clone()).values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), leftover);
            }
        }
    }

    /** そのまま足元へ落とす（開いた保管庫に入りきらなかった余剰用）。 */
    static void dropAll(Player player, List<ItemStack> stacks) {
        if (player == null) {
            return;
        }
        for (ItemStack stack : stacks) {
            if (stack == null || stack.getType().isAir() || stack.getAmount() <= 0) {
                continue;
            }
            player.getWorld().dropItemNaturally(player.getLocation(), stack.clone());
        }
    }

    /**
     * 置換先スタック群の先頭をその場へ置き、残りを余剰として返す。
     * 先頭は必ず1スタック分に収まっている前提（呼び出し側で分割済み）。
     */
    static List<ItemStack> applyPrimary(ItemStack item, List<ItemStack> replacements) {
        ItemStack primary = replacements.get(0);
        item.setType(primary.getType());
        item.setAmount(primary.getAmount());
        item.setItemMeta(primary.getItemMeta());
        return new ArrayList<>(replacements.subList(1, replacements.size()));
    }

    // ------------------------------------------------------------------
    // 開いたインベントリの判定
    // ------------------------------------------------------------------

    /**
     * 開いた側インベントリを変換してよいか。
     * 物理コンテナ（チェスト・樽・シュルカー・かまど等）、ラージチェスト、
     * エンダーチェスト、チェスト付きトロッコ等のエンティティ保管庫だけを対象にし、
     * 村人取引とプラグインのカスタムGUI（表示アイテムを壊さないため）は除く。
     */
    static boolean isConvertibleTop(Inventory inventory) {
        if (inventory == null) {
            return false;
        }
        Object holder = inventory.getHolder();
        if (holder instanceof Merchant) {
            return false;
        }
        if (inventory.getType() == InventoryType.ENDER_CHEST) {
            return true;
        }
        return holder instanceof BlockState
            || holder instanceof DoubleChest
            || holder instanceof Entity;
    }

    /** 余剰を空きスロットへ置いてよい保管系インベントリか。 */
    static boolean isStorage(Inventory inventory) {
        if (inventory == null) {
            return false;
        }
        return switch (inventory.getType()) {
            case CHEST, BARREL, SHULKER_BOX, ENDER_CHEST,
                 DISPENSER, DROPPER, HOPPER, PLAYER -> true;
            default -> false;
        };
    }
}
