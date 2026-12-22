package org.server.mifron;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import org.bukkit.entity.EntityType;
import org.junit.jupiter.api.Test;

/**
 * エリート改修と特殊クラフトの仕様を固定するテスト。
 *
 * <p>仕様（依頼）:
 * <ul>
 *   <li>狙撃弓・連射式弩弓・投網は削除済み</li>
 *   <li>第二形態は エルダーガーディアン / ピグリンブルート / ウィザー / エンダードラゴン / ウォーデン のみ</li>
 *   <li>腐死王系（ゾンビ・ハスク・ドラウンド）だけが Smite なしで復活する</li>
 *   <li>削除済みIDはレリックにも無い</li>
 * </ul>
 */
class EliteAndCraftRulesTest {

   // ------------------------------------------------------------------
   // 第二形態の制限
   // ------------------------------------------------------------------

   @Test
   void phase2IsLimitedToTheFiveHeadlineBosses() {
      for (EntityType type : new EntityType[] {
         EntityType.ELDER_GUARDIAN, EntityType.PIGLIN_BRUTE, EntityType.WITHER,
         EntityType.ENDER_DRAGON, EntityType.WARDEN
      }) {
         assertTrue(EliteMobFeature.supportsPhase2(type), type + " は第二形態を持つ");
      }
   }

   @Test
   void phase2IsRemovedFromEverythingElse() {
      for (EntityType type : new EntityType[] {
         EntityType.ZOMBIE, EntityType.HUSK, EntityType.DROWNED, EntityType.SKELETON,
         EntityType.CREEPER, EntityType.ENDERMAN, EntityType.BLAZE, EntityType.SPIDER,
         EntityType.GHAST, EntityType.RAVAGER, EntityType.WITCH, EntityType.PILLAGER,
         EntityType.GUARDIAN, EntityType.SHULKER, EntityType.PHANTOM
      }) {
         assertFalse(EliteMobFeature.supportsPhase2(type), type + " は第二形態を持たない");
      }
      assertFalse(EliteMobFeature.supportsPhase2(null));
   }

   // ------------------------------------------------------------------
   // 腐死王系の復活条件
   // ------------------------------------------------------------------

   @Test
   void undeadKingsAreTheThreeZombieVariants() {
      assertTrue(EliteMobFeature.isUndeadKing(EntityType.ZOMBIE));
      assertTrue(EliteMobFeature.isUndeadKing(EntityType.HUSK));
      assertTrue(EliteMobFeature.isUndeadKing(EntityType.DROWNED));
      assertEquals(3, countUndeadKings());
   }

   @Test
   void otherUndeadDoNotRevive() {
      assertFalse(EliteMobFeature.isUndeadKing(EntityType.SKELETON));
      assertFalse(EliteMobFeature.isUndeadKing(EntityType.WITHER_SKELETON));
      assertFalse(EliteMobFeature.isUndeadKing(EntityType.ZOMBIE_VILLAGER));
      assertFalse(EliteMobFeature.isUndeadKing(EntityType.PHANTOM));
      assertFalse(EliteMobFeature.isUndeadKing(null));
   }

   private static int countUndeadKings() {
      return (int) Arrays.stream(EntityType.values())
         .filter(EliteMobFeature::isUndeadKing)
         .count();
   }

   // ------------------------------------------------------------------
   // レリックと特殊クラフトの住み分け
   // ------------------------------------------------------------------

   @Test
   void sniperBowAndRepeatingCrossbowAreNotRelics() {
      assertFalse(hasRelic("sniper_bow"), "狙撃弓は削除済み");
      assertFalse(hasRelic("repeating_crossbow"), "連射式弩弓は削除済み");
   }

   @Test
   void mythRelicsAreRemoved() {
      assertFalse(hasRelic("artemis"));
      assertFalse(hasRelic("decayed_sword"));
      assertFalse(hasRelic("gaybolg"));
      assertFalse(hasRelic("noahs_ark"));
   }

   private static boolean hasRelic(String id) {
      return Arrays.stream(RelicFeature.RelicType.values())
         .anyMatch(type -> type.id.equals(id));
   }
}
