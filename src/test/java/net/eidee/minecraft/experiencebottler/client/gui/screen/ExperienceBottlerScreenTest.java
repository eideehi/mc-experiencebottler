package net.eidee.minecraft.experiencebottler.client.gui.screen;

import static net.eidee.minecraft.experiencebottler.client.gui.screen.ExperienceBottlerScreen.toBottlingAmount;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ExperienceBottlerScreenTest {
  @Test
  void largeKegDifferenceMustFitInOneBottle() {
    assertEquals(100_000_000, toBottlingAmount(5_000_000_000L - 4_900_000_000L));
    assertEquals(0, toBottlingAmount(5_000_000_000L));
  }

  @Test
  void bottlingAmountAcceptsOnlyPositiveIntValues() {
    assertEquals(0, toBottlingAmount(-1L));
    assertEquals(0, toBottlingAmount(0L));
    assertEquals(1, toBottlingAmount(1L));
    assertEquals(2_147_483_647, toBottlingAmount(2_147_483_647L));
    assertEquals(0, toBottlingAmount(2_147_483_648L));
    assertEquals(0, toBottlingAmount(Long.MAX_VALUE));
  }
}
