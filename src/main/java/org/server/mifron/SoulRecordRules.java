package org.server.mifron;

/**
 * 魂の記録盤（繁栄の時代の遺物）の純粋ロジック。
 *
 * <p>経験値＝魂を構成するエネルギー、レコード＝繁栄の時代の記録媒体、
 * という世界観に基づく。盤は経験値を記録・再生する。
 *
 * <ul>
 *   <li>記録上限はレベル30相当（1395ポイント）。超えた分はプレイヤーに残る。</li>
 *   <li>記録できるのは空の盤のみ（追記禁止＝二重取り防止）。</li>
 *   <li>劣化するのは記録時のみ。再生は無料。10回記録すると、
 *       最後の再生後に盤が砕ける（砕けるのは空のときだけなので経験値は失われない）。</li>
 *   <li>スタック不可（合併による増殖防止）。</li>
 * </ul>
 */
final class SoulRecordRules {

    /** 記録上限（レベル30相当の総経験値）。 */
    static final int MAX_STORED_XP = 1395;

    /** 記録できる回数。 */
    static final int MAX_RECORDS = 10;

    private SoulRecordRules() {
    }

    /** レベル L に到達するまでの総経験値（バニラ式）。 */
    static int totalXpForLevel(int level) {
        if (level <= 0) {
            return 0;
        }
        if (level <= 16) {
            return level * level + 6 * level;
        }
        if (level <= 31) {
            return (int) (2.5 * level * level - 40.5 * level + 360);
        }
        return (int) (4.5 * level * level - 162.5 * level + 2220);
    }

    /** 次のレベルまでに必要な経験値（バニラ式）。 */
    static int xpToNextLevel(int level) {
        if (level < 0) {
            return 0;
        }
        if (level <= 15) {
            return 2 * level + 7;
        }
        if (level <= 30) {
            return 5 * level - 38;
        }
        return 9 * level - 158;
    }

    /** 現在のレベルと進捗（0.0〜1.0）から総経験値を求める。 */
    static int totalXp(int level, float progress) {
        int base = totalXpForLevel(level);
        int extra = Math.round(xpToNextLevel(level) * Math.max(0f, Math.min(1f, progress)));
        return base + extra;
    }

    /** 総経験値からレベルを求める。 */
    static int levelForTotalXp(int totalXp) {
        int level = 0;
        while (totalXpForLevel(level + 1) <= totalXp) {
            level++;
        }
        return level;
    }

    /** 総経験値から、そのレベル内での進捗（0.0〜1.0）を求める。 */
    static float progressForTotalXp(int totalXp) {
        int level = levelForTotalXp(totalXp);
        int into = totalXp - totalXpForLevel(level);
        int need = xpToNextLevel(level);
        return need <= 0 ? 0f : Math.min(1f, into / (float) need);
    }

    /** 記録する量（上限で頭打ち、負にはならない）。 */
    static int recordAmount(int playerTotalXp) {
        return Math.max(0, Math.min(MAX_STORED_XP, playerTotalXp));
    }
}
