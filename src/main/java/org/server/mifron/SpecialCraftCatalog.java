package org.server.mifron;

import java.util.List;
import java.util.Map;
import org.bukkit.Material;

/**
 * 特殊クラフトのカタログ。
 *
 * <p>2026-12-20のレリック再編で移行した現代技術ツール4種を定義する。
 * 狙撃弓・連射式弩弓・投網は2026-12-21に、高度な作業台と鋼鉄かまどは
 * 2026-12-22に削除した。どれも通常の作業台で作れる。
 */
final class SpecialCraftCatalog {

    /** 1レシピ。shapeless のときは ingredients の多重集合だけを見る。 */
    record Recipe(boolean shapeless, Material[] pattern, Material[] ingredients) {
    }

    /** 1つの特殊クラフト定義。 */
    record Def(String id, Material material, int amount, String displayName, List<String> lore,
        Recipe recipe) {
    }

    private static final List<Def> ALL = build();

    private SpecialCraftCatalog() {
    }

    static List<Def> all() {
        return ALL;
    }

    static Def byId(String id) {
        if (id == null) {
            return null;
        }
        for (Def def : ALL) {
            if (def.id().equals(id)) {
                return def;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------
    // レシピ定義ヘルパ
    // ------------------------------------------------------------------

    private static Recipe shaped(String[] rows, Map<Character, Material> keys) {
        Material[] cells = new Material[9];
        for (int row = 0; row < rows.length && row < 3; row++) {
            String line = rows[row];
            for (int col = 0; col < line.length() && col < 3; col++) {
                char symbol = line.charAt(col);
                if (symbol == ' ') {
                    continue;
                }
                cells[row * 3 + col] = keys.get(symbol);
            }
        }
        return new Recipe(false, cells, null);
    }

    private static Recipe shapeless(Material... ingredients) {
        return new Recipe(true, null, ingredients);
    }

    /** 現代技術ツール4種。 */
    private static List<Def> build() {
        return List.of(
            // 2026-12-20 レリック再編で移行した現代技術ツール4種。
            // 効果は RelicFeature の既存ハンドラを special_craft PDC で再利用する。
            new Def("hookshot", Material.FISHING_ROD, 1, "§6§lフックショット",
                List.of("§7鉄の爪とワイヤーを仕込んだ釣竿。",
                    "§7ウキを引っ掛けた所へ急接近する。"),
                shaped(new String[] {"II", "IF"},
                    Map.of('I', Material.IRON_INGOT, 'F', Material.FISHING_ROD))),
            new Def("jetpack", Material.CHAINMAIL_CHESTPLATE, 1, "§3§lジェットパック",
                List.of("§7ブレイズパウダーを燃料に飛ぶ背負い式噴射器。",
                    "§7スペース長押しで上昇＆前進。燃料消費1/0.8秒。",
                    "§7後退(S)キーでふわっと着地。"),
                shaped(new String[] {"BCB", "B B"},
                    Map.of('B', Material.BLAZE_POWDER, 'C', Material.CHAINMAIL_CHESTPLATE))),
            new Def("skates", Material.IRON_BOOTS, 1, "§7§lスケートブーツ",
                List.of("§7青氷の刃を付けた鉄ブーツ。",
                    "§7足元が青氷のように滑る。スニークでブレーキ。"),
                shaped(new String[] {"I I", "B B"},
                    Map.of('I', Material.IRON_INGOT, 'B', Material.BLUE_ICE))),
            new Def("flamethrower", Material.FIRE_CHARGE, 1, "§4§l火炎放射器",
                List.of("§7発射装置とブレイズパウダーで作った放射器。",
                    "§7火の玉を撃ち出す。(クールダウン3秒)"),
                shaped(new String[] {"DBD", " B "},
                    Map.of('D', Material.DISPENSER, 'B', Material.BLAZE_POWDER)))
        );
    }

    /**
     * リソースパックのアイテムモデルキー（無ければ null）。
     * 全種が専用テクスチャを持つ（2026-12-21 閉ループ2周目で未整備分を追加）。
     */
    static String itemModel(String id) {
        // 移行ツールは旧レリックのアイコンをそのまま使う。
        if ("hookshot".equals(id) || "jetpack".equals(id) || "skates".equals(id)) {
            return "relic/" + id;
        }
        if ("flamethrower".equals(id)) {
            return "relic/fireball";
        }
        return null;
    }
}
