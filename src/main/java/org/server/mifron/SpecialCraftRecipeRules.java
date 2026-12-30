package org.server.mifron;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 高度クラフトのレシピ照合ロジック（純粋関数のみ）。
 *
 * <p>材料はトークン文字列で表す。バニラ素材は Material 名小文字
 * （例: iron_ingot）、独自素材は custom:&lt;id&gt;（例: custom:tin_ingot）。
 * グリッドの各マスは、そのアイテムが満たせるトークンの集合を持つ
 * （独自素材アイテムはバニラ素材トークンと custom トークンの両方を
 * 満たし得るため）。Bukkit のイベントに依存しないので単体テストできる。
 */
final class SpecialCraftRecipeRules {

    private SpecialCraftRecipeRules() {
    }

    /** 3x3 グリッドを、空の行・列を削った最小の形に正規化したもの。 */
    record Shape(int rows, int cols, List<Set<String>> cells) {
        boolean isEmpty() {
            return this.rows == 0 || this.cols == 0;
        }
    }

    static Shape shape(List<Set<String>> grid) {
        if (grid == null || grid.size() != 9) {
            return new Shape(0, 0, List.of());
        }
        int minRow = 3;
        int maxRow = -1;
        int minCol = 3;
        int maxCol = -1;
        for (int i = 0; i < 9; i++) {
            if (grid.get(i) == null || grid.get(i).isEmpty()) {
                continue;
            }
            int row = i / 3;
            int col = i % 3;
            minRow = Math.min(minRow, row);
            maxRow = Math.max(maxRow, row);
            minCol = Math.min(minCol, col);
            maxCol = Math.max(maxCol, col);
        }
        if (maxRow < 0) {
            return new Shape(0, 0, List.of());
        }
        int rows = maxRow - minRow + 1;
        int cols = maxCol - minCol + 1;
        List<Set<String>> cells = new ArrayList<>();
        for (int i = 0; i < rows * cols; i++) {
            cells.add(null);
        }
        for (int i = 0; i < 9; i++) {
            Set<String> cell = grid.get(i);
            if (cell == null || cell.isEmpty()) {
                continue;
            }
            int row = i / 3;
            int col = i % 3;
            cells.set((row - minRow) * cols + (col - minCol), cell);
        }
        return new Shape(rows, cols, cells);
    }

    /** レシピ側パターン（トークン配列）を最小の形へ正規化する。 */
    static Shape patternShape(String[] pattern) {
        if (pattern == null || pattern.length != 9) {
            return new Shape(0, 0, List.of());
        }
        List<Set<String>> grid = new ArrayList<>(9);
        for (String token : pattern) {
            grid.add(token == null ? null : Set.of(token));
        }
        return shape(grid);
    }

    static boolean matchesShaped(Shape pattern, Shape grid) {
        if (pattern == null || grid == null) {
            return false;
        }
        if (pattern.rows() != grid.rows() || pattern.cols() != grid.cols()) {
            return false;
        }
        for (int i = 0; i < pattern.cells().size(); i++) {
            Set<String> want = pattern.cells().get(i);
            Set<String> have = grid.cells().get(i);
            if (want == null) {
                if (have != null) {
                    return false;
                }
            } else if (have == null || !have.containsAll(want)) {
                return false;
            }
        }
        return true;
    }

    /** 不定形: 材料トークンとグリッドのマスを1対1で割り当てられるか。 */
    static boolean matchesShapeless(String[] ingredients, List<Set<String>> grid) {
        if (ingredients == null || grid == null || grid.size() != 9) {
            return false;
        }
        List<Set<String>> cells = new ArrayList<>();
        for (Set<String> cell : grid) {
            if (cell != null && !cell.isEmpty()) {
                cells.add(cell);
            }
        }
        if (cells.size() != ingredients.length) {
            return false;
        }
        return assign(ingredients, 0, cells, new boolean[cells.size()]);
    }

    private static boolean assign(String[] ingredients, int index,
        List<Set<String>> cells, boolean[] used) {
        if (index >= ingredients.length) {
            return true;
        }
        for (int i = 0; i < cells.size(); i++) {
            if (!used[i] && cells.get(i).contains(ingredients[index])) {
                used[i] = true;
                if (assign(ingredients, index + 1, cells, used)) {
                    return true;
                }
                used[i] = false;
            }
        }
        return false;
    }

    static boolean matches(SpecialCraftCatalog.Recipe recipe, List<Set<String>> grid) {
        if (recipe == null) {
            return false;
        }
        if (recipe.shapeless()) {
            return matchesShapeless(recipe.ingredients(), grid);
        }
        return matchesShaped(patternShape(recipe.pattern()), shape(grid));
    }

    static String findMatch(List<SpecialCraftCatalog.Def> defs, List<Set<String>> grid) {
        if (defs == null || grid == null) {
            return null;
        }
        for (SpecialCraftCatalog.Def def : defs) {
            if (matches(def.recipe(), grid)) {
                return def.id();
            }
        }
        return null;
    }
}
