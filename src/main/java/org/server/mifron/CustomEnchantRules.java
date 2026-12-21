package org.server.mifron;

import java.util.Locale;
import java.util.Set;

/**
 * 独自エンチャント（繁栄の時代の遺物由来）の純粋ルール。
 *
 * <p>Mistral判定 2026-12-21（CONDITIONAL）の条件を反映:
 * 銘記は発動率10/20/30%・経験値消費固定・経験値0では不発、
 * 銅の共鳴は小ダメージ・確率10-20%・クールダウン・範囲制限、
 * 人造の災い特効は対象を明文化し+15%/レベル。
 */
final class CustomEnchantRules {

    enum Kind {
        SOUL_EATER("soul_eater", "魂喰い", 3, true, false,
            "倒した敵の魂を喰らい、追加の経験値を得る。"),
        INSCRIPTION("inscription", "銘記", 3, true, true,
            "記録が摩耗を肩代わりする。耐久消費を確率で無効化し、経験値を1消費する。"),
        COPPER_RESONANCE("copper_resonance", "銅の共鳴", 2, false, true,
            "被弾時に確率で周囲の敵へ小さな電撃を放つ。"),
        ARTIFICE_BANE("artifice_bane", "人造の災い特効", 5, true, false,
            "繁栄の時代が作った人工モブに追加ダメージを与える。");

        final String id;
        final String displayName;
        final int maxLevel;
        final boolean weapon;
        final boolean armor;
        final String description;

        Kind(String id, String displayName, int maxLevel, boolean weapon, boolean armor,
             String description) {
            this.id = id;
            this.displayName = displayName;
            this.maxLevel = maxLevel;
            this.weapon = weapon;
            this.armor = armor;
            this.description = description;
        }

        static Kind byId(String id) {
            if (id == null) {
                return null;
            }
            for (Kind kind : values()) {
                if (kind.id.equals(id.toLowerCase(Locale.ROOT))) {
                    return kind;
                }
            }
            return null;
        }
    }

    /** 人造の災い特効の対象（世界観で人工モブとされるもの）。 */
    static final Set<String> ARTIFICE_TYPES = Set.of(
        "GUARDIAN", "ELDER_GUARDIAN", "CREEPER", "WARDEN", "RAVAGER",
        "SHULKER", "WITHER", "ENDER_DRAGON", "IRON_GOLEM", "SNOW_GOLEM",
        "COPPER_GOLEM", "VEX", "ALLAY");

    private CustomEnchantRules() {
    }

    static int clampLevel(Kind kind, int level) {
        return Math.max(1, Math.min(kind.maxLevel, level));
    }

    /** 金床で同レベル同士を合わせた結果レベル（バニラ方式）。 */
    static int mergedLevel(Kind kind, int current, int book) {
        if (current <= 0) {
            return clampLevel(kind, book);
        }
        if (book > current) {
            return clampLevel(kind, book);
        }
        if (book == current && current < kind.maxLevel) {
            return current + 1;
        }
        return current;
    }

    /** 魂喰い: 追加経験値。 */
    static int soulEaterBonusXp(int level) {
        return clampLevel(Kind.SOUL_EATER, level);
    }

    /** 銘記: 発動率。 */
    static double inscriptionChance(int level) {
        return 0.10 * clampLevel(Kind.INSCRIPTION, level);
    }

    /** 銘記: 1回あたりの経験値消費（修繕の耐久1回復分相当に固定）。 */
    static final int INSCRIPTION_XP_COST = 1;

    /** 銅の共鳴: 発動率。 */
    static double resonanceChance(int level) {
        return level >= 2 ? 0.20 : 0.10;
    }

    /** 銅の共鳴: 電撃ダメージ（1〜1.5ハート）。 */
    static double resonanceDamage(int level) {
        return level >= 2 ? 3.0 : 2.0;
    }

    static final double RESONANCE_RADIUS = 4.0;
    static final int RESONANCE_MAX_TARGETS = 5;
    static final long RESONANCE_COOLDOWN_MS = 3000L;

    /** 人造の災い特効: ダメージ倍率。 */
    static double artificeMultiplier(int level) {
        return 1.0 + 0.15 * clampLevel(Kind.ARTIFICE_BANE, level);
    }

    static boolean isArtifice(String entityTypeName) {
        return entityTypeName != null && ARTIFICE_TYPES.contains(entityTypeName);
    }

    /** 金床コスト（レベル）。 */
    static int anvilCost(int level) {
        return 3 + 2 * level;
    }

    static String roman(int level) {
        return switch (level) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            default -> Integer.toString(level);
        };
    }

    /** Nexus Gear（gear_id）から武器/防具を判定する。 */
    static boolean gearIsWeapon(String gearId) {
        if (gearId == null) {
            return false;
        }
        String id = gearId.toLowerCase(Locale.ROOT);
        return id.endsWith("_dagger") || id.endsWith("_greatsword") || id.endsWith("_dual")
            || id.endsWith("_rapier") || id.endsWith("_katana") || id.endsWith("_scythe");
    }

    static boolean gearIsArmor(String gearId) {
        if (gearId == null) {
            return false;
        }
        String id = gearId.toLowerCase(Locale.ROOT);
        return id.endsWith("_helmet") || id.endsWith("_chest")
            || id.endsWith("_legs") || id.endsWith("_boots");
    }
}
