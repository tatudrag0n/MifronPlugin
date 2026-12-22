package org.server.mifron;

/** 経験値の総量・レベル・進捗の換算（バニラ式）。 */
final class XpMath {


    private XpMath() {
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

}
