package net.eidee.minecraft.experiencebottler.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ExperienceUtilTest {
  private static long totalExperienceAtLevel(int level) {
    return level < 15
        ? (long) level * (level + 6)
        : level < 30
            ? (5L * level * level - 81L * level + 720L) >> 1
            : (9L * level * level - 325L * level + 4440L) >> 1;
  }

  @Test
  void getNextLevelExperienceMatchesVanillaBoundaries() {
    assertEquals(7L, ExperienceUtil.getNextLevelExperience(0));
    assertEquals(9L, ExperienceUtil.getNextLevelExperience(1));
    assertEquals(35L, ExperienceUtil.getNextLevelExperience(14));
    assertEquals(37L, ExperienceUtil.getNextLevelExperience(15));
    assertEquals(107L, ExperienceUtil.getNextLevelExperience(29));
    assertEquals(112L, ExperienceUtil.getNextLevelExperience(30));
  }

  @Test
  void getLevelFromTotalExperienceMatchesBoundaryValues() {
    assertEquals(0, ExperienceUtil.getLevelFromTotalExperience(-1));
    assertEquals(0, ExperienceUtil.getLevelFromTotalExperience(0));
    assertEquals(14, ExperienceUtil.getLevelFromTotalExperience(314));
    assertEquals(15, ExperienceUtil.getLevelFromTotalExperience(315));
    assertEquals(29, ExperienceUtil.getLevelFromTotalExperience(1394));
    assertEquals(30, ExperienceUtil.getLevelFromTotalExperience(1395));
    assertEquals(21863, ExperienceUtil.getLevelFromTotalExperience(Integer.MAX_VALUE));
  }

  @Test
  void getLevelFromTotalExperienceIsMonotonic() {
    int lastLevel = 0;
    for (int experience = 0; experience <= 10_000; ++experience) {
      int level = ExperienceUtil.getLevelFromTotalExperience(experience);
      assertTrue(level >= lastLevel, "level decreased at total XP " + experience);
      lastLevel = level;
    }
  }

  @Test
  void experienceToStoreTakesPointsAboveLevelStartOrOneWholeLevel() {
    // No experience at all.
    assertEquals(0L, ExperienceUtil.getExperienceToStore(0, 0f));
    // Mid-level: only the points above the start of the current level.
    assertEquals(4L, ExperienceUtil.getExperienceToStore(0, 4f / 7f));
    assertEquals(5L, ExperienceUtil.getExperienceToStore(5, 5f / 17f));
    assertEquals(50L, ExperienceUtil.getExperienceToStore(30, 50f / 112f));
    // Exactly at the start of a level above 0: the whole previous level.
    assertEquals(7L, ExperienceUtil.getExperienceToStore(1, 0f));
    assertEquals(35L, ExperienceUtil.getExperienceToStore(15, 0f));
    assertEquals(107L, ExperienceUtil.getExperienceToStore(30, 0f));
    assertEquals(
        totalExperienceAtLevel(21863) - totalExperienceAtLevel(21862),
        ExperienceUtil.getExperienceToStore(21863, 0f));
  }

  @Test
  void experienceToStoreAcceptsTheLastRepresentablePoint() {
    // At level 21863 the first 75704 points of the bar still fit in a signed int.
    assertEquals(75_704L, ExperienceUtil.getExperienceToStore(21_863, 75_704f / 196_609f));
    assertEquals(0L, ExperienceUtil.getExperienceToStore(21_863, 75_705f / 196_609f));
  }

  @Test
  void experienceToNextLevelIsTheRemainderOfTheCurrentLevel() {
    assertEquals(7L, ExperienceUtil.getExperienceToNextLevel(0, 0f));
    assertEquals(3L, ExperienceUtil.getExperienceToNextLevel(0, 4f / 7f));
    assertEquals(12L, ExperienceUtil.getExperienceToNextLevel(5, 5f / 17f));
    assertEquals(37L, ExperienceUtil.getExperienceToNextLevel(15, 0f));
    assertEquals(62L, ExperienceUtil.getExperienceToNextLevel(30, 50f / 112f));
    assertEquals(
        totalExperienceAtLevel(21863) - totalExperienceAtLevel(21862),
        ExperienceUtil.getExperienceToNextLevel(21862, 0f));
    // No level above the highest representable one, so nothing is needed.
    assertEquals(0L, ExperienceUtil.getExperienceToNextLevel(21863, 0f));
    assertEquals(0L, ExperienceUtil.getExperienceToNextLevel(21863, 0.5f));
  }

  @Test
  void experienceToNextLevelCoversProgressThatLagsBehindTheTotal() {
    // A full bar that did not level up: vanilla needs one more point.
    assertEquals(1L, ExperienceUtil.getExperienceToNextLevel(6, Float.intBitsToFloat(0x3f7fffff)));
    // Progress built by vanilla pickups: 6 points would stop at 0.99999994F, 7 level up.
    assertEquals(7L, ExperienceUtil.getExperienceToNextLevel(6, Float.intBitsToFloat(0x3f2f286b)));
  }

  @Test
  void getLevelFromTotalExperienceMatchesExactLevelTotals() {
    for (int level = 0; level <= 250; ++level) {
      long totalExperience = totalExperienceAtLevel(level);
      assertEquals(
          level,
          ExperienceUtil.getLevelFromTotalExperience(totalExperience),
          "exact total XP should resolve to the same level");

      if (level > 0) {
        assertEquals(
            level - 1,
            ExperienceUtil.getLevelFromTotalExperience(totalExperience - 1),
            "one XP before a level threshold should still be the previous level");
      }
    }
  }
}
