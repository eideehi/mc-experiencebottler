package net.eidee.minecraft.experiencebottler.client.gui.widget;

import static net.eidee.minecraft.experiencebottler.client.gui.widget.ExperienceInput.appendDigit;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ExperienceInputTest {
  @Test
  void remainingPointsAcceptAmountsAboveTheBottleLimit() {
    long value = 0;
    for (char digit : "4900000000".toCharArray()) {
      value = appendDigit(value, digit - '0', Long.MAX_VALUE);
    }
    assertEquals(4_900_000_000L, value);
  }

  @Test
  void remainingPointsSaturateAtLongMaxWithoutWrapping() {
    long prefix = 922_337_203_685_477_580L;
    assertEquals(9_223_372_036_854_775_806L, appendDigit(prefix, 6, Long.MAX_VALUE));
    assertEquals(9_223_372_036_854_775_807L, appendDigit(prefix, 7, Long.MAX_VALUE));
    assertEquals(9_223_372_036_854_775_807L, appendDigit(prefix, 8, Long.MAX_VALUE));
    assertEquals(9_223_372_036_854_775_807L, appendDigit(Long.MAX_VALUE, 9, Long.MAX_VALUE));
  }

  @Test
  void directBottlePointsAndLevelEntriesRetainTheirLimits() {
    assertEquals(2_147_483_646L, appendDigit(214_748_364L, 6, Integer.MAX_VALUE));
    assertEquals(2_147_483_647L, appendDigit(214_748_364L, 8, Integer.MAX_VALUE));
    assertEquals(21_862L, appendDigit(2186L, 2, 21_863L));
    assertEquals(21_863L, appendDigit(2186L, 4, 21_863L));
  }
}
