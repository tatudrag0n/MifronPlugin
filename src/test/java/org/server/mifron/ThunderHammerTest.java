package org.server.mifron;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** 雷霆の槌: 着弾落雷の減衰と乱用防止の数値。 */
class ThunderHammerTest {
   @Test
   void damageFallsOffFromImpactToRim() {
      assertEquals(RelicFeature.THUNDER_HAMMER_DAMAGE,
         RelicFeature.thunderHammerDamage(0.0), 1.0e-9);
      assertEquals(RelicFeature.THUNDER_HAMMER_DAMAGE * 0.5,
         RelicFeature.thunderHammerDamage(RelicFeature.THUNDER_HAMMER_RADIUS), 1.0e-9);
      assertTrue(RelicFeature.thunderHammerDamage(1.0)
         > RelicFeature.thunderHammerDamage(2.0));
      // Beyond the rim the falloff clamps instead of going negative.
      assertEquals(RelicFeature.THUNDER_HAMMER_DAMAGE * 0.5,
         RelicFeature.thunderHammerDamage(100.0), 1.0e-9);
   }

   @Test
   void holySwordOutranksThunderHammer() {
      assertTrue(RelicFeature.HOLY_SWORD_ATTACK_DAMAGE
         > RelicFeature.THUNDER_HAMMER_DAMAGE);
      assertTrue(RelicFeature.HOLY_SWORD_SLASH_DAMAGE
         > RelicFeature.THUNDER_HAMMER_DAMAGE);
   }

   @Test
   void cooldownAndRangeStayBounded() {
      assertTrue(RelicFeature.THUNDER_HAMMER_COOLDOWN_MILLIS >= 5000L);
      assertTrue(RelicFeature.THUNDER_HAMMER_RANGE <= 32.0);
      assertTrue(RelicFeature.THUNDER_HAMMER_RADIUS <= 4.0);
   }
}
