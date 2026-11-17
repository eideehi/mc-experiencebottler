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

package net.eidee.minecraft.experiencebottler.block;

import javax.annotation.ParametersAreNonnullByDefault;
import net.eidee.minecraft.experiencebottler.annotation.MethodsReturnNonnullByDefault;
import net.eidee.minecraft.experiencebottler.block.entity.ExperienceBarrelBlockEntity;
import net.eidee.minecraft.experiencebottler.component.type.BottledExperienceComponent;
import net.eidee.minecraft.experiencebottler.item.Items;
import net.eidee.minecraft.experiencebottler.util.ExperienceUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The block that stores experience points. A right-click with an empty main hand stores the
 * player's experience, a right-click with bottled experience pours one bottle in, and a sneaking
 * right-click releases experience as orbs in front of the barrel, whatever the player holds.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class ExperienceBarrelBlock extends BaseEntityBlock {
  public static final EnumProperty<Direction> FACING = HorizontalDirectionalBlock.FACING;

  /** How far in front of the block centre released orbs appear, in blocks. */
  private static final double RELEASE_FORWARD_OFFSET = 0.7;

  /** The height above the bottom of the block at which released orbs appear, in blocks. */
  private static final double RELEASE_HEIGHT = 0.4;

  /** The largest orb vanilla makes. An orb's value is saved as a short. */
  private static final int MAX_ORB_VALUE = 2477;

  public ExperienceBarrelBlock(BlockBehaviour.Properties settings) {
    super(settings);
    registerDefaultState(getStateDefinition().any().setValue(FACING, Direction.NORTH));
  }

  /**
   * Handles a sneaking right-click on a barrel. It runs before vanilla's own block use, which
   * skips the block while a sneaking player holds anything, so the release works with items in
   * either hand.
   */
  public static InteractionResult onUseBlock(
      Player player, Level world, InteractionHand hand, BlockHitResult hitResult) {
    if (hand != InteractionHand.MAIN_HAND
        || player.isSpectator()
        || !player.isSecondaryUseActive()) {
      return InteractionResult.PASS;
    }
    BlockPos pos = hitResult.getBlockPos();
    BlockState state = world.getBlockState(pos);
    if (!(state.getBlock() instanceof ExperienceBarrelBlock barrel)) {
      return InteractionResult.PASS;
    }
    if (world instanceof ServerLevel serverLevel) {
      barrel.releaseExperience(state, serverLevel, pos, player);
    }
    // The click is consumed even when nothing is released, so it never falls through to the held
    // item.
    return InteractionResult.SUCCESS;
  }

  private static Component formatExperience(long experience) {
    return Component.literal(String.format("%,d", experience));
  }

  private static void showMovedMessage(
      Player player, String key, long moved, ExperienceBarrelBlockEntity barrel) {
    player.sendOverlayMessage(
        Component.translatable(
            "message.experiencebottler.experience_barrel." + key,
            formatExperience(moved),
            formatExperience(barrel.getStoredExperience())));
  }

  private static void showStoredMessage(
      Player player, String key, ExperienceBarrelBlockEntity barrel) {
    player.sendOverlayMessage(
        Component.translatable(
            "message.experiencebottler.experience_barrel." + key,
            formatExperience(barrel.getStoredExperience())));
  }

  /**
   * Releases, as experience orbs in front of the barrel, the experience the player needs to reach
   * their next level, or everything the barrel holds when that is less.
   */
  public void releaseExperience(BlockState state, ServerLevel world, BlockPos pos, Player player) {
    if (!(world.getBlockEntity(pos) instanceof ExperienceBarrelBlockEntity barrel)) {
      return;
    }
    long needed =
        ExperienceUtil.getExperienceToNextLevel(player.experienceLevel, player.experienceProgress);
    // The needed amount is at most one level's cost, so it always fits in an int.
    long amount = Math.min(barrel.getStoredExperience(), needed);
    if (amount <= 0 || !barrel.removeExperience(amount)) {
      showStoredMessage(player, "amount", barrel);
      return;
    }
    Direction facing = state.getValue(FACING);
    Vec3 spawnPoint =
        new Vec3(
            pos.getX() + 0.5 + facing.getStepX() * RELEASE_FORWARD_OFFSET,
            pos.getY() + RELEASE_HEIGHT,
            pos.getZ() + 0.5 + facing.getStepZ() * RELEASE_FORWARD_OFFSET);
    // One orb adds the whole amount in one step, because several orbs summing to the level's cost
    // can leave vanilla's float progress just below 1.0F.
    long remaining = amount;
    while (remaining > 0) {
      int value = (int) Math.min(remaining, MAX_ORB_VALUE);
      world.addFreshEntity(
          new ExperienceOrb(world, spawnPoint.x(), spawnPoint.y(), spawnPoint.z(), value));
      remaining -= value;
    }
    showMovedMessage(player, "released", amount, barrel);
  }

  @Override
  protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
    builder.add(FACING);
  }

  @Nullable
  @Override
  public BlockState getStateForPlacement(BlockPlaceContext ctx) {
    return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
  }

  @Override
  protected BlockState rotate(BlockState state, Rotation rotation) {
    return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
  }

  @Override
  protected BlockState mirror(BlockState state, Mirror mirror) {
    return state.rotate(mirror.getRotation(state.getValue(FACING)));
  }

  @Override
  public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
    return new ExperienceBarrelBlockEntity(pos, state);
  }

  @Override
  protected InteractionResult useItemOn(
      ItemStack stack,
      BlockState state,
      Level world,
      BlockPos pos,
      Player player,
      InteractionHand hand,
      BlockHitResult hit) {
    if (hand != InteractionHand.MAIN_HAND || player.isSecondaryUseActive()) {
      return InteractionResult.PASS;
    }
    if (stack.isEmpty()) {
      return InteractionResult.TRY_WITH_EMPTY_HAND;
    }
    if (!stack.is(Items.BOTTLED_EXPERIENCE)) {
      // Leave every other item to its own use, such as placing a bottler on top.
      return InteractionResult.PASS;
    }
    if (world.isClientSide()) {
      return InteractionResult.SUCCESS;
    }
    if (!(world.getBlockEntity(pos) instanceof ExperienceBarrelBlockEntity barrel)) {
      return InteractionResult.PASS;
    }
    int experience = BottledExperienceComponent.getExperienceValue(stack);
    if (!barrel.addExperience(experience)) {
      // Still consume the click, so a full barrel does not make the player drink the bottle.
      showStoredMessage(player, "full", barrel);
      return InteractionResult.SUCCESS;
    }
    player.setItemInHand(
        hand,
        ItemUtils.createFilledResult(
            stack, player, new ItemStack(net.minecraft.world.item.Items.GLASS_BOTTLE)));
    world.playSound(null, pos, SoundEvents.BOTTLE_EMPTY, SoundSource.BLOCKS, 1.0F, 1.0F);
    showMovedMessage(player, "poured", experience, barrel);
    return InteractionResult.SUCCESS;
  }

  @Override
  protected InteractionResult useWithoutItem(
      BlockState state, Level world, BlockPos pos, Player player, BlockHitResult hit) {
    if (player.isSecondaryUseActive()) {
      return InteractionResult.PASS;
    }
    if (world.isClientSide()) {
      return InteractionResult.SUCCESS;
    }
    if (!(world.getBlockEntity(pos) instanceof ExperienceBarrelBlockEntity barrel)) {
      return InteractionResult.PASS;
    }
    // At most one level's cost or the points above the level start, so it always fits in an int.
    long experience =
        ExperienceUtil.getExperienceToStore(player.experienceLevel, player.experienceProgress);
    if (experience <= 0) {
      showStoredMessage(player, "amount", barrel);
      return InteractionResult.SUCCESS;
    }
    if (!barrel.canAddExperience(experience)) {
      showStoredMessage(player, "full", barrel);
      return InteractionResult.SUCCESS;
    }
    ExperienceUtil.addExperience(player, (int) -experience);
    barrel.addExperience(experience);
    world.playSound(null, pos, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 1.0F, 1.0F);
    showMovedMessage(player, "stored", experience, barrel);
    return InteractionResult.SUCCESS;
  }

  @Override
  public BlockState playerWillDestroy(Level world, BlockPos pos, BlockState state, Player player) {
    // Breaking a block in creative drops no loot, so hand out the stored experience as an item
    // here, as shulker boxes do with their contents.
    if (!world.isClientSide()
        && player.preventsBlockDrops()
        && world.getBlockEntity(pos) instanceof ExperienceBarrelBlockEntity barrel
        && barrel.getStoredExperience() > 0) {
      ItemStack stack = new ItemStack(this);
      stack.applyComponents(barrel.collectComponents());
      ItemEntity entity =
          new ItemEntity(world, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack);
      entity.setDefaultPickUpDelay();
      world.addFreshEntity(entity);
    }
    return super.playerWillDestroy(world, pos, state, player);
  }
}
