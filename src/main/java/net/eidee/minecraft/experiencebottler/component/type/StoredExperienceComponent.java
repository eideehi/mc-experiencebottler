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

package net.eidee.minecraft.experiencebottler.component.type;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import java.util.function.Consumer;
import javax.annotation.ParametersAreNonnullByDefault;
import net.eidee.minecraft.experiencebottler.annotation.MethodsReturnNonnullByDefault;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipProvider;

/** The experience points stored in an Experience Barrel item. */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public record StoredExperienceComponent(long experience) implements TooltipProvider {
  public static final Codec<StoredExperienceComponent> CODEC =
      ExtraCodecs.NON_NEGATIVE_LONG.xmap(
          StoredExperienceComponent::new, StoredExperienceComponent::experience);
  public static final StreamCodec<ByteBuf, StoredExperienceComponent> STREAM_CODEC =
      ByteBufCodecs.VAR_LONG.map(
          StoredExperienceComponent::new, StoredExperienceComponent::experience);

  @Override
  public void addToTooltip(
      Item.TooltipContext context,
      Consumer<Component> textConsumer,
      TooltipFlag type,
      DataComponentGetter components) {
    Component arg = Component.literal(String.format("%,d", experience));
    textConsumer.accept(
        Component.translatable("item.experiencebottler.experience_barrel.tooltip", arg));
  }
}
