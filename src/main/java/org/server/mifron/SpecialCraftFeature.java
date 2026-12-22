package org.server.mifron;

/**
 * 特殊クラフトの補助判定。
 *
 * <p>狙撃弓・連射式弩弓は2026-12-21に削除した（定義・レシピ・効果・テクスチャ）。
 * 既存所持品はログイン時に素材へ返却する（SpecialCraftToolFeature）。
 * 現在は暗視鏡レシピの判定のみを担う。
 */
public final class SpecialCraftFeature {

    /** Slot kind codes used by the night vision scope recipe. */
    public static final int SLOT_EMPTY = 0;
    public static final int SLOT_SPYGLASS = 1;
    public static final int SLOT_NIGHT_VISION_POTION = 2;

    /** Shapeless recipe matcher: exactly one spyglass + one night-vision potion. */
    public static boolean matchesNightVisionScope(int[] matrix) {
        if (matrix == null || matrix.length != 9) return false;
        int spyglass = 0, potion = 0, empty = 0, unknown = 0;
        for (int v : matrix) {
            if (v == SLOT_EMPTY) empty++;
            else if (v == SLOT_SPYGLASS) spyglass++;
            else if (v == SLOT_NIGHT_VISION_POTION) potion++;
            else unknown++;
        }
        return spyglass == 1 && potion == 1 && unknown == 0 && empty == 7;
    }
}
