package org.server.mifron;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * 独自エンチャントの定義カタログ（YAML駆動）。
 *
 * <p>定義は custom-enchants.yml に追記するだけで増やせる。初期10種は
 * 2026-12-30時点の仮定義であり、正史ではない（provisional: true）。
 * 本人の判定で名前・効果・入手経路を差し替える前提で、コード側は
 * 効果種別（effect.type）の実装だけを持つ。
 */
final class CustomEnchantCatalog {

    /** 1つの独自エンチャント定義。 */
    record Def(String id, String name, String description, int maxLevel,
        List<String> targets, String effectType, double perLevel,
        String obtain, boolean provisional) {
    }

    private final Map<String, Def> defs = new LinkedHashMap<>();

    void load(YamlConfiguration config) {
        this.defs.clear();
        if (config == null) {
            return;
        }
        ConfigurationSection section = config.getConfigurationSection("enchants");
        if (section == null) {
            return;
        }
        for (String id : section.getKeys(false)) {
            ConfigurationSection entry = section.getConfigurationSection(id);
            if (entry == null) {
                continue;
            }
            String effectType = entry.getString("effect.type", "");
            if (effectType == null || effectType.isBlank()) {
                continue;
            }
            this.defs.put(id, new Def(
                id,
                entry.getString("name", id),
                entry.getString("description", ""),
                Math.max(1, entry.getInt("max-level", 1)),
                entry.getStringList("targets"),
                effectType.toLowerCase(Locale.ROOT),
                entry.getDouble("effect.per-level", 1.0),
                entry.getString("obtain", ""),
                entry.getBoolean("provisional", false)));
        }
    }

    List<Def> all() {
        return new ArrayList<>(this.defs.values());
    }

    Def byId(String id) {
        return id == null ? null : this.defs.get(id);
    }

    int size() {
        return this.defs.size();
    }

    /** 付与済みレベル群に指定効果種別が含まれるか。 */
    boolean hasEffectType(Map<String, Integer> levels, String effectType) {
        if (levels == null || effectType == null) {
            return false;
        }
        for (String id : levels.keySet()) {
            Def def = this.defs.get(id);
            if (def != null && effectType.equals(def.effectType())) {
                return true;
            }
        }
        return false;
    }

    /** 対象アイテムに付けられるか。targets は種別名か Material 名。 */
    static boolean canApply(Def def, Material material) {
        if (def == null || material == null || material.isAir()) {
            return false;
        }
        for (String target : def.targets()) {
            if (matchesTarget(target, material)) {
                return true;
            }
        }
        return false;
    }

    static boolean matchesTarget(String target, Material material) {
        if (target == null || material == null) {
            return false;
        }
        String name = material.name();
        return switch (target.toLowerCase(Locale.ROOT)) {
            case "all" -> true;
            case "pickaxe" -> name.endsWith("_PICKAXE");
            case "axe" -> name.endsWith("_AXE") && !name.endsWith("_PICKAXE");
            case "sword" -> name.endsWith("_SWORD");
            case "mace" -> name.equals("MACE");
            case "helmet" -> name.endsWith("_HELMET");
            case "boots" -> name.endsWith("_BOOTS");
            case "armor" -> name.endsWith("_HELMET") || name.endsWith("_CHESTPLATE")
                || name.endsWith("_LEGGINGS") || name.endsWith("_BOOTS");
            case "tool" -> name.endsWith("_PICKAXE") || name.endsWith("_AXE")
                || name.endsWith("_SHOVEL") || name.endsWith("_HOE");
            case "weapon" -> name.endsWith("_SWORD") || name.endsWith("_AXE")
                || name.equals("MACE") || name.equals("BOW") || name.equals("CROSSBOW")
                || name.equals("TRIDENT");
            default -> name.equalsIgnoreCase(target);
        };
    }

    // ------------------------------------------------------------------
    // アイテムへの保存形式: "id:level,id:level"（PDC文字列）
    // ------------------------------------------------------------------

    static Map<String, Integer> decode(String raw) {
        Map<String, Integer> result = new LinkedHashMap<>();
        if (raw == null || raw.isBlank()) {
            return result;
        }
        for (String part : raw.split(",")) {
            String[] pair = part.trim().split(":", 2);
            if (pair.length != 2 || pair[0].isBlank()) {
                continue;
            }
            try {
                int level = Integer.parseInt(pair[1].trim());
                if (level > 0) {
                    result.put(pair[0].trim(), level);
                }
            } catch (NumberFormatException ignored) {
                // 壊れたエントリは無視する（旧アイテムを壊さない）。
            }
        }
        return result;
    }

    static String encode(Map<String, Integer> levels) {
        List<String> parts = new ArrayList<>();
        if (levels != null) {
            for (Map.Entry<String, Integer> entry : levels.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null && entry.getValue() > 0) {
                    parts.add(entry.getKey() + ":" + entry.getValue());
                }
            }
        }
        return String.join(",", parts);
    }
}
