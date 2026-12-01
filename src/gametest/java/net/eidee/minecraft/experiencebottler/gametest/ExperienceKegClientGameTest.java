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

package net.eidee.minecraft.experiencebottler.gametest;

import net.eidee.minecraft.experiencebottler.block.Blocks;
import net.eidee.minecraft.experiencebottler.block.entity.ExperienceKegBlockEntity;
import net.eidee.minecraft.experiencebottler.component.type.BottledExperienceComponent;
import net.eidee.minecraft.experiencebottler.util.ExperienceUtil;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState.SelectedGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

public class ExperienceKegClientGameTest implements FabricClientGameTest {
  private static final int INITIAL_PICKAXE_DAMAGE = 100;
  private static final int REPAIRED_PICKAXE_DAMAGE = 86;

  @Override
  public void runTest(ClientGameTestContext context) {
    TestInput input = context.getInput();
    try (TestSingleplayerContext world =
        context.worldBuilder()
            .adjustSettings(ui -> ui.setGameMode(SelectedGameMode.SURVIVAL))
            .create()) {
      TestServerConnection connection = world.getConnection();
      TestServerContext server = world.getServer();
      context.waitFor(client -> client.player != null && client.player.onGround());
      BlockPos kegPos =
          server.computeOnServer(
              ignored -> {
                ServerPlayer player = connection.getServerPlayer();
                // The keg faces north, leaving its release point near the player.
                BlockPos pos = player.blockPosition().south(3);
                player.level().setBlockAndUpdate(pos, Blocks.EXPERIENCE_KEG.defaultBlockState());
                player.giveExperiencePoints(5);
                return pos;
              });

      context.waitFor(
          client ->
              client.player != null
                  && client.player.getMainHandItem().isEmpty()
                  && ExperienceUtil.getTotalExperience(client.player) == 5);
      aimAtKeg(context, kegPos);
      input.pressKey(options -> options.keyUse);
      connection.waitForServerboundPackets();
      server.runOnServer(
          ignored -> {
            ServerPlayer player = connection.getServerPlayer();
            assertAmount(
                "Empty-hand deposit in the keg", 5, storedExperience(player.level(), kegPos));
            assertAmount("Player XP after deposit", 0, ExperienceUtil.getTotalExperience(player));
            ItemStack bottle =
                new ItemStack(net.eidee.minecraft.experiencebottler.item.Items.BOTTLED_EXPERIENCE);
            BottledExperienceComponent.setExperienceValue(bottle, 24);
            player.setItemInHand(InteractionHand.MAIN_HAND, bottle);
          });

      context.waitFor(
          client ->
              client.player != null
                  && BottledExperienceComponent.getExperienceValue(client.player.getMainHandItem())
                      == 24);
      input.pressKey(options -> options.keyUse);
      connection.waitForServerboundPackets();
      server.runOnServer(
          ignored -> {
            ServerPlayer player = connection.getServerPlayer();
            assertAmount(
                "Bottled XP added to the keg", 29, storedExperience(player.level(), kegPos));
            ItemStack returned = player.getMainHandItem();
            if (!returned.is(Items.GLASS_BOTTLE) || returned.getCount() != 1) {
              throw new AssertionError("Pouring should return one glass bottle, got " + returned);
            }
            ItemStack pickaxe = new ItemStack(Items.DIAMOND_PICKAXE);
            pickaxe.setDamageValue(INITIAL_PICKAXE_DAMAGE);
            pickaxe.enchant(
                player.level().registryAccess()
                    .lookupOrThrow(Registries.ENCHANTMENT)
                    .getOrThrow(Enchantments.MENDING),
                1);
            player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe);
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
          });

      input.holdKey(options -> options.keyShift);
      try {
        context.waitFor(
            client ->
                client.player != null
                    && client.player.getMainHandItem().is(Items.DIAMOND_PICKAXE)
                    && client.player.getMainHandItem().getDamageValue() == INITIAL_PICKAXE_DAMAGE
                    && client.player.getOffhandItem().is(Items.SHIELD)
                    && client.player.isSecondaryUseActive());
        server.waitFor(ignored -> connection.getServerPlayer().isSecondaryUseActive());
        aimAtKeg(context, kegPos);
        input.pressKey(options -> options.keyUse);
        connection.waitForServerboundPackets();
        server.runOnServer(
            ignored -> {
              ServerLevel level = connection.getServerLevel();
              // At level zero, one release costs seven XP; the keg can fund multiple releases.
              assertAmount("Keg XP after one sneaking click", 22, storedExperience(level, kegPos));
              if (connection.getServerPlayer().isUsingItem()) {
                throw new AssertionError("Releasing XP should not raise the offhand shield");
              }
            });
      } finally {
        input.releaseKey(options -> options.keyShift);
      }

      AABB nearby = new AABB(kegPos).inflate(8);
      server.waitFor(
          ignored -> {
            ServerPlayer player = connection.getServerPlayer();
            return player.getMainHandItem().getDamageValue() < INITIAL_PICKAXE_DAMAGE
                && player.level().getEntitiesOfClass(ExperienceOrb.class, nearby).isEmpty();
          });
      server.runOnServer(
          ignored -> {
            ServerPlayer player = connection.getServerPlayer();
            ItemStack repaired = player.getMainHandItem();
            if (!repaired.is(Items.DIAMOND_PICKAXE)) {
              throw new AssertionError("The pickaxe should remain in the main hand");
            }
            // Mending repairs two durability per XP, so seven XP should repair fourteen.
            assertAmount(
                "Mending pickaxe damage", REPAIRED_PICKAXE_DAMAGE, repaired.getDamageValue());
            assertAmount("Player XP after Mending", 0, ExperienceUtil.getTotalExperience(player));
          });
      context.waitFor(
          client ->
              client.player != null
                  && client.player.getMainHandItem().is(Items.DIAMOND_PICKAXE)
                  && client.player.getMainHandItem().getDamageValue() == REPAIRED_PICKAXE_DAMAGE);
    }
  }

  private static void aimAtKeg(ClientGameTestContext context, BlockPos pos) {
    context.getInput().lookAt(pos);
    context.waitFor(
        client ->
            client.hitResult instanceof BlockHitResult hit
                && hit.getType() == HitResult.Type.BLOCK
                && hit.getBlockPos().equals(pos));
  }

  private static long storedExperience(ServerLevel level, BlockPos pos) {
    if (!(level.getBlockEntity(pos) instanceof ExperienceKegBlockEntity keg)) {
      throw new AssertionError("No experience keg at " + pos);
    }
    return keg.getStoredExperience();
  }

  private static void assertAmount(String label, long expected, long actual) {
    if (actual != expected) {
      throw new AssertionError(label + " should be " + expected + ", got " + actual);
    }
  }
}
