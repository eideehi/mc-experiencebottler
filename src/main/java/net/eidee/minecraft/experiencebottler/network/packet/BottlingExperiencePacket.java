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

package net.eidee.minecraft.experiencebottler.network.packet;

import io.netty.buffer.ByteBuf;
import net.eidee.minecraft.experiencebottler.ExperienceBottlerMod;
import net.eidee.minecraft.experiencebottler.screen.ExperienceBottlerScreenHandler;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** A fixed bottle amount, optionally tied to the balance the player wants to leave behind. */
public record BottlingExperiencePacket(int experience, long remaining)
    implements CustomPacketPayload {
  // Keep the original single-amount channel for fixed-size batches and older peers.
  public static final Type<BottlingExperiencePacket> ID =
      new Type<>(ExperienceBottlerMod.identifier("bottling_experience"));
  public static final StreamCodec<ByteBuf, BottlingExperiencePacket> CODEC =
      ByteBufCodecs.VAR_INT.map(BottlingExperiencePacket::new, BottlingExperiencePacket::experience);

  public static final Type<BottlingExperiencePacket> WITH_REMAINDER =
      new Type<>(ExperienceBottlerMod.identifier("bottling_with_remainder"));
  public static final StreamCodec<ByteBuf, BottlingExperiencePacket> REMAINDER_CODEC =
      StreamCodec.composite(
          ByteBufCodecs.VAR_INT, BottlingExperiencePacket::experience,
          ByteBufCodecs.VAR_LONG, BottlingExperiencePacket::remaining,
          BottlingExperiencePacket::new);

  public BottlingExperiencePacket(int experience) {
    this(experience, -1L);
  }

  public static void receive(
      BottlingExperiencePacket payload, ServerPlayNetworking.Context context) {
    if (context.player().containerMenu
        instanceof ExperienceBottlerScreenHandler screenHandler) {
      screenHandler.setBottlingExperience(payload.experience(), payload.remaining());
    }
  }

  @Override
  public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
    return remaining < 0 ? ID : WITH_REMAINDER;
  }
}
