/*
 * MIT License
 *
 * Copyright (c) 2026 EideeHi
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

package net.eidee.minecraft.experiencebottler.block.entity;

import javax.annotation.ParametersAreNonnullByDefault;
import net.eidee.minecraft.experiencebottler.annotation.MethodsReturnNonnullByDefault;
import net.eidee.minecraft.experiencebottler.component.DataComponentTypes;
import net.eidee.minecraft.experiencebottler.component.type.StoredExperienceComponent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** Holds the experience points stored in an Experience Barrel. */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class ExperienceBarrelBlockEntity extends BlockEntity {
  private static final String STORED_EXPERIENCE_KEY = "StoredExperience";

  private long storedExperience;

  public ExperienceBarrelBlockEntity(BlockPos pos, BlockState state) {
    super(BlockEntityTypes.EXPERIENCE_BARREL, pos, state);
  }

  /** Returns the stored experience points, from 0 to {@link Long#MAX_VALUE}. */
  public long getStoredExperience() {
    return storedExperience;
  }

  /** Returns whether the given amount fits into the barrel without exceeding its capacity. */
  public boolean canAddExperience(long amount) {
    // Compare against the remaining room so that the check itself cannot overflow.
    return amount >= 0 && amount <= Long.MAX_VALUE - storedExperience;
  }

  /**
   * Adds experience points to the barrel. Nothing changes when the amount does not fit.
   *
   * @return whether the amount was added
   */
  public boolean addExperience(long amount) {
    if (!canAddExperience(amount)) {
      return false;
    }
    if (amount > 0) {
      storedExperience += amount;
      setChanged();
    }
    return true;
  }

  /**
   * Removes experience points from the barrel. Nothing changes when the barrel holds less than the
   * amount.
   *
   * @return whether the amount was removed
   */
  public boolean removeExperience(long amount) {
    if (amount < 0 || amount > storedExperience) {
      return false;
    }
    if (amount > 0) {
      storedExperience -= amount;
      setChanged();
    }
    return true;
  }

  @Override
  protected void saveAdditional(ValueOutput output) {
    super.saveAdditional(output);
    output.putLong(STORED_EXPERIENCE_KEY, storedExperience);
  }

  @Override
  protected void loadAdditional(ValueInput input) {
    super.loadAdditional(input);
    storedExperience = input.getLongOr(STORED_EXPERIENCE_KEY, 0L);
  }

  @Override
  protected void applyImplicitComponents(DataComponentGetter components) {
    super.applyImplicitComponents(components);
    StoredExperienceComponent component = components.get(DataComponentTypes.STORED_EXPERIENCE);
    storedExperience = component != null ? component.experience() : 0L;
  }

  @Override
  protected void collectImplicitComponents(DataComponentMap.Builder components) {
    super.collectImplicitComponents(components);
    // An empty barrel carries no component, so it stacks with crafted barrels.
    if (storedExperience > 0) {
      components.set(
          DataComponentTypes.STORED_EXPERIENCE, new StoredExperienceComponent(storedExperience));
    }
  }

  @SuppressWarnings("deprecation")
  @Override
  public void removeComponentsFromTag(ValueOutput output) {
    super.removeComponentsFromTag(output);
    // The amount travels as an item component; keep it out of copied block entity data.
    output.discard(STORED_EXPERIENCE_KEY);
  }
}
