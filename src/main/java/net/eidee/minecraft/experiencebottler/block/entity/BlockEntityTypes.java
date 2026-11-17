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

import java.util.Set;
import net.eidee.minecraft.experiencebottler.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** Defines the block entity types of the Experience Bottler. */
public class BlockEntityTypes {
  public static final BlockEntityType<ExperienceBarrelBlockEntity> EXPERIENCE_BARREL;

  static {
    EXPERIENCE_BARREL =
        new BlockEntityType<>(ExperienceBarrelBlockEntity::new, Set.of(Blocks.EXPERIENCE_BARREL));
  }

  private BlockEntityTypes() {}
}
