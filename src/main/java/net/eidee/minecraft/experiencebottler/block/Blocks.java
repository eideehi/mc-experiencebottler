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

package net.eidee.minecraft.experiencebottler.block;

import net.eidee.minecraft.experiencebottler.core.constants.Identifiers;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

/** Defines the blocks of the Experience Bottler. */
public class Blocks {
  public static final Block EXPERIENCE_BOTTLER;
  public static final Block EXPERIENCE_KEG;

  static {
    EXPERIENCE_BOTTLER =
        new ExperienceBottlerBlock(
            BlockBehaviour.Properties.of()
                .mapColor(MapColor.METAL)
                .requiresCorrectToolForDrops()
                .strength(4.0F, 5.0F)
                .sound(BlockSoundSets.METAL)
                .noOcclusion()
                .setId(ResourceKey.create(Registries.BLOCK, Identifiers.EXPERIENCE_BOTTLER)));
    EXPERIENCE_KEG =
        new ExperienceKegBlock(
            BlockBehaviour.Properties.of()
                .mapColor(MapColor.METAL)
                .strength(4.0F, 5.0F)
                .sound(BlockSoundSets.METAL)
                .noOcclusion()
                .setId(ResourceKey.create(Registries.BLOCK, Identifiers.EXPERIENCE_KEG)));
  }

  private Blocks() {}
}
