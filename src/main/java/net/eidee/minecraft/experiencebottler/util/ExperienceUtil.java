/*
 * MIT License
 *
 * Copyright (c) 2021-2024 EideeHi
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */

package net.eidee.minecraft.experiencebottler.util;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

/** Utility class for experience. */
public class ExperienceUtil {
  public static final int TOTAL_EXP_LV_30 = 1395;
  private static final int TOTAL_EXP_LV_15 = 315;
  private static final int MAX_EXPERIENCE = Integer.MAX_VALUE;
  private static final int MAX_SAFE_LEVEL = 21863; // Highest level whose total XP fits in int

  private ExperienceUtil() {}

  private static long totalExperienceAtLevel(long level) {
    // Closed-form totals per vanilla XP curve. Caller must ensure 0 <= level <= MAX_SAFE_LEVEL.
    // Segment 0-14:  T(L) = L(L+6)           derived from sum of (7+2i) for i=0..L-1
    // Segment 15-29: T(L) = (5L²-81L+720)/2  derived from T(15) + sum of (37+5(i-15)) for i=15..L-1
    // Segment 30+:   T(L) = (9L²-325L+4440)/2 derived from T(30) + sum of (112+9(i-30)) for
    // i=30..L-1
    return level < 15
        ? level * (level + 6)
        : level < 30
            ? (5L * level * level - 81L * level + 720L) >> 1
            : (9L * level * level - 325L * level + 4440L) >> 1;
  }

  /**
   * Calculates and returns the experience required from the specified level to the next level.
   *
   * @param level The current level of the player.
   * @return The experience required to reach the next level from the current level.
   */
  public static long getNextLevelExperience(long level) {
    // Vanilla XP cost per level. Caller should ensure level is within valid range.
    // 0-14:  7 + 2L
    // 15-29: 37 + 5(L-15) = 5L - 38
    // 30+:   112 + 9(L-30) = 9L - 158
    return level >= 30 ? 9L * level - 158L : level >= 15 ? 5L * level - 38L : 7L + (level << 1);
  }

  /**
   * Calculates and returns the level corresponding to the specified total experience.
   *
   * @param experience The total experience points.
   * @return The level corresponding to the total experience.
   */
  public static int getLevelFromTotalExperience(long experience) {
    // Clamp input to valid XP range; return max level if at int cap.
    if (experience <= 0) return 0;
    if (experience >= MAX_EXPERIENCE) return MAX_SAFE_LEVEL;

    // Analytical inversion of piecewise quadratic/linear total XP formulas.
    // Floating-point sqrt may introduce ±1 error, corrected below.
    int level;
    if (experience < TOTAL_EXP_LV_15) {
      // Invert L(L+6)=xp => L = floor(sqrt(xp+9) - 3)
      level = (int) (Math.sqrt(experience + 9.0) - 3.0);
    } else if (experience < TOTAL_EXP_LV_30) {
      // Invert (5L²-81L+720)/2=xp => L = floor((81 + sqrt(40*xp - 7839)) / 10)
      level = (int) ((81.0 + Math.sqrt(40.0 * experience - 7839.0)) * 0.1);
    } else {
      // Invert (9L²-325L+4440)/2=xp => L = floor((325 + sqrt(72*xp - 54215)) / 18)
      level = (int) ((325.0 + Math.sqrt(72.0 * experience - 54215.0)) / 18.0);
    }

    // Clamp then correct for floating-point rounding (at most ±1 adjustment).
    if (level < 0) level = 0;
    else if (level > MAX_SAFE_LEVEL) level = MAX_SAFE_LEVEL;

    long total = totalExperienceAtLevel(level);
    if (total > experience) {
      // Overshot: step back once.
      return level > 0 ? level - 1 : 0;
    }
    // Check if next level is reachable.
    if (level < MAX_SAFE_LEVEL && totalExperienceAtLevel(level + 1) <= experience) {
      return level + 1;
    }
    return level;
  }

  /**
   * Calculates and returns the experience required to reach the specified level.
   *
   * @param level Current level
   * @param progress Progress to the next level
   */
  public static long getTotalExperienceToReachLevel(long level, float progress) {
    long clampedLevel = Mth.clamp(level, 0L, MAX_SAFE_LEVEL);
    return Math.min(
        MAX_EXPERIENCE, totalExperienceAtLevel(clampedLevel) + pointsInLevel(clampedLevel, progress));
  }

  private static long pointsInLevel(long level, float progress) {
    return Math.round(getNextLevelExperience(level) * Mth.clamp(progress, 0f, 1f));
  }

  /** Whether a debit can use the player's int total without first discarding experience. */
  public static boolean canDebitPlayerExperience(long level, float progress) {
    return level < MAX_SAFE_LEVEL
        || (level == MAX_SAFE_LEVEL
            && totalExperienceAtLevel(level) + pointsInLevel(level, progress) <= MAX_EXPERIENCE);
  }

  /**
   * Calculates the experience that one store at an experience keg takes from a player: the
   * points above the start of the current level, or the whole previous level when the player is
   * exactly at the start of a level above 0.
   *
   * @param level Current level
   * @param progress Progress to the next level
   * @return The experience to store, or 0 for an empty or unrepresentable balance.
   */
  public static long getExperienceToStore(long level, float progress) {
    if (!canDebitPlayerExperience(level, progress)) {
      return 0;
    }
    long clampedLevel = Math.max(level, 0L);
    long aboveLevelStart = pointsInLevel(clampedLevel, progress);
    if (aboveLevelStart > 0) {
      return aboveLevelStart;
    }
    return clampedLevel > 0 ? getNextLevelExperience(clampedLevel - 1) : 0L;
  }

  /**
   * Calculates the experience a player needs for vanilla to show the next level when it is added in
   * one step. That is the difference in total experience, except when the player's float progress
   * lags behind it: then it is up to one more point, and at least 1 for a full bar that did not
   * level up.
   *
   * @param level Current level
   * @param progress Progress to the next level
   * @return The experience needed, or 0 when no higher level can be represented.
   */
  public static long getExperienceToNextLevel(long level, float progress) {
    if (level >= MAX_SAFE_LEVEL) {
      return 0L;
    }
    long amount =
        Math.max(
            1L,
            getTotalExperienceToReachLevel(level + 1, 0f)
                - getTotalExperienceToReachLevel(level, progress));
    long levelCost = getNextLevelExperience(level);
    // Player.giveExperiencePoints adds amount / levelCost to the float progress and raises the
    // level only once it reaches 1.0F, which the rounded total can miss by one point.
    while (amount < levelCost && progress + (float) amount / (float) levelCost < 1.0F) {
      amount++;
    }
    return amount;
  }

  /** Return the current total experience of the player. */
  public static long getTotalExperience(Player player) {
    return getTotalExperienceToReachLevel(player.experienceLevel, player.experienceProgress);
  }

  /** Gives the player experience. A negative integer removes experience from the player. */
  public static void addExperience(Player player, int experience) {
    if (experience == 0) {
      return;
    }

    final int prevTotalExperience = player.totalExperience;
    final long currentExperience = getTotalExperience(player);
    final long newExperience = currentExperience + experience;

    player.experienceLevel = 0;
    player.experienceProgress = 0;
    player.totalExperience = 0;

    long total = currentExperience;
    long limit = Math.abs((long) Integer.MIN_VALUE - player.getScore());
    int score;
    do {
      score = (int) Math.min(Math.min(total, Integer.MAX_VALUE), limit);
      player.increaseScore(-score);
      limit -= score;
      total -= score;
    } while (total > 0 && limit > 0);

    total = newExperience;
    limit = (long) Integer.MAX_VALUE - player.getScore();
    do {
      score = (int) Math.min(Math.min(total, limit), Integer.MAX_VALUE);
      player.increaseScore(score);
      limit -= score;
      total -= score;
    } while (total > 0 && limit > 0);

    int level = getLevelFromTotalExperience(newExperience);
    if (experience > 0 && level > 5) {
      player.giveExperienceLevels(5);
      level -= 5;
    }

    player.experienceLevel += level;
    player.experienceProgress =
        (newExperience - getTotalExperienceToReachLevel(player.experienceLevel, 0))
            / (float) getNextLevelExperience(player.experienceLevel);
    if (player.experienceProgress == 1.0) {
      ++player.experienceLevel;
      player.experienceProgress = 0;
    }

    player.totalExperience = (int) Mth.clamp(newExperience, 0L, Integer.MAX_VALUE);
    if (player.totalExperience == prevTotalExperience) {
      // If totalExperience is not changed, synchronization packets will not be sent to the client,
      // so change it here.
      player.totalExperience--;
    }
  }
}
