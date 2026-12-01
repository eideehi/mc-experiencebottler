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

import java.util.Map;
import javax.annotation.ParametersAreNonnullByDefault;
import net.eidee.minecraft.experiencebottler.annotation.MethodsReturnNonnullByDefault;
import net.eidee.minecraft.experiencebottler.block.entity.ExperienceKegBlockEntity;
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
import net.minecraft.world.level.BlockGetter;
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
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * The block that stores experience points. A right-click with an empty main hand stores the
 * player's experience, a right-click with bottled experience pours one bottle in, and a sneaking
 * right-click releases experience as orbs in front of the keg, whatever the player holds.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class ExperienceKegBlock extends BaseEntityBlock {
  public static final EnumProperty<Direction> FACING = HorizontalDirectionalBlock.FACING;

  private static final double MODEL_CENTER = 8;
  private static final Map<Direction, VoxelShape> SHAPES_BY_FACING =
      Shapes.rotateHorizontal(createNorthShape());

  /** Clears the front face by more than the orb's 0.25-block radius. */
  private static final double RELEASE_FORWARD_OFFSET = 0.8;

  /** The height above the bottom of the block at which released orbs appear, in blocks. */
  private static final double RELEASE_HEIGHT = 0.4;

  /** The largest orb vanilla makes. An orb's value is saved as a short. */
  private static final int MAX_ORB_VALUE = 2477;

  public ExperienceKegBlock(BlockBehaviour.Properties settings) {
    super(settings);
    registerDefaultState(getStateDefinition().any().setValue(FACING, Direction.NORTH));
  }

  private static VoxelShape createNorthShape() {
    // Dimensions follow models/block/experience_keg.json in model units.
    double footHeight = 2;
    double lidHeight = 12.5;
    // Approximate the bevels near each step's midpoint and reuse coordinates to keep the
    // voxel grid small when Minecraft draws the outline.
    double[] footAndRimHalfExtents = {6.55, 5.75, 4.75, 4, 3.25};
    VoxelShape foot = steppedPrism(0, footHeight, footAndRimHalfExtents);
    VoxelShape body = steppedPrism(footHeight, lidHeight, 7.125, 6.55, 5.75, 4.75, 4, 3.25);
    VoxelShape rim =
        Shapes.join(
            steppedPrism(lidHeight, 16, footAndRimHalfExtents),
            steppedPrism(lidHeight, 16, 5.3125, 4.75, 4, 3.25, 2.5),
            BooleanOp.ONLY_FIRST);
    // This cut crosses the center of the hollow rim and opens both handles.
    VoxelShape handles = Block.box(6.0625, 13.125, 0, 9.9375, 15.125, 16);
    rim = Shapes.join(rim, handles, BooleanOp.ONLY_FIRST);

    VoxelShape stopperPlate =
        steppedPrism(lidHeight, 12.9375, 1.875 * Math.sqrt(2), 1.9375, 1.1875, 0.375);
    VoxelShape stopper = Block.box(6.8125, 12.9375, 6.8125, 9.1875, 14.0625, 9.1875);
    VoxelShape spoutBase = Block.box(6.6875, 5.25, 0.6875, 9.3125, 7.5, 0.875);
    VoxelShape spoutTip = Block.box(7.1875, 5.5625, 0.125, 8.8125, 7.1875, 0.6875);
    return Shapes.or(foot, body, rim, stopperPlate, stopper, spoutBase, spoutTip);
  }

  private static VoxelShape steppedPrism(double minY, double maxY, double... halfExtents) {
    // Pair the widest-to-narrowest X extents with the same extents in reverse along Z.
    VoxelShape shape = Shapes.empty();
    for (int i = 0; i < halfExtents.length; i++) {
      double halfWidth = halfExtents[i];
      double halfDepth = halfExtents[halfExtents.length - 1 - i];
      shape =
          Shapes.or(
              shape,
              Block.box(
                  MODEL_CENTER - halfWidth,
                  minY,
                  MODEL_CENTER - halfDepth,
                  MODEL_CENTER + halfWidth,
                  maxY,
                  MODEL_CENTER + halfDepth));
    }
    return shape;
  }

  @Override
  protected VoxelShape getShape(
      BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
    return SHAPES_BY_FACING.get(state.getValue(FACING));
  }

  @Override
  protected VoxelShape getBlockSupportShape(BlockState state, BlockGetter world, BlockPos pos) {
    // Preserve support for blocks attached before the keg had a custom shape.
    return Shapes.block();
  }

  @Override
  protected boolean isPathfindable(BlockState state, PathComputationType type) {
    return false;
  }

  /**
   * Handles a sneaking right-click on a keg. It runs before vanilla's own block use, which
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
    if (!(state.getBlock() instanceof ExperienceKegBlock keg)) {
      return InteractionResult.PASS;
    }
    if (world instanceof ServerLevel serverLevel) {
      keg.releaseExperience(state, serverLevel, pos, player);
    }
    // The click is consumed even when nothing is released, so it never falls through to the held
    // item.
    return InteractionResult.SUCCESS;
  }

  private static Component formatExperience(long experience) {
    return Component.literal(String.format("%,d", experience));
  }

  private static void showMovedMessage(
      Player player, String key, long moved, ExperienceKegBlockEntity keg) {
    player.sendOverlayMessage(
        Component.translatable(
            "message.experiencebottler.experience_keg." + key,
            formatExperience(moved),
            formatExperience(keg.getStoredExperience())));
  }

  private static void showStoredMessage(
      Player player, String key, ExperienceKegBlockEntity keg) {
    player.sendOverlayMessage(
        Component.translatable(
            "message.experiencebottler.experience_keg." + key,
            formatExperience(keg.getStoredExperience())));
  }

  /**
   * Releases, as experience orbs in front of the keg, the experience the player needs to reach
   * their next level, or everything the keg holds when that is less.
   */
  public void releaseExperience(BlockState state, ServerLevel world, BlockPos pos, Player player) {
    if (!(world.getBlockEntity(pos) instanceof ExperienceKegBlockEntity keg)) {
      return;
    }
    long needed =
        ExperienceUtil.getExperienceToNextLevel(player.experienceLevel, player.experienceProgress);
    // The needed amount is at most one level's cost, so it always fits in an int.
    long amount = Math.min(keg.getStoredExperience(), needed);
    if (amount <= 0 || !keg.removeExperience(amount)) {
      showStoredMessage(player, "amount", keg);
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
    showMovedMessage(player, "released", amount, keg);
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
    return new ExperienceKegBlockEntity(pos, state);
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
    if (!(world.getBlockEntity(pos) instanceof ExperienceKegBlockEntity keg)) {
      return InteractionResult.PASS;
    }
    int experience = BottledExperienceComponent.getExperienceValue(stack);
    if (!keg.addExperience(experience)) {
      // Still consume the click, so a full keg does not make the player drink the bottle.
      showStoredMessage(player, "full", keg);
      return InteractionResult.SUCCESS;
    }
    player.setItemInHand(
        hand,
        ItemUtils.createFilledResult(
            stack, player, new ItemStack(net.minecraft.world.item.Items.GLASS_BOTTLE)));
    world.playSound(null, pos, SoundEvents.BOTTLE_EMPTY, SoundSource.BLOCKS, 1.0F, 1.0F);
    showMovedMessage(player, "poured", experience, keg);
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
    if (!(world.getBlockEntity(pos) instanceof ExperienceKegBlockEntity keg)) {
      return InteractionResult.PASS;
    }
    // At most one level's cost or the points above the level start, so it always fits in an int.
    long experience =
        ExperienceUtil.getExperienceToStore(player.experienceLevel, player.experienceProgress);
    if (experience <= 0) {
      showStoredMessage(player, "amount", keg);
      return InteractionResult.SUCCESS;
    }
    if (!keg.canAddExperience(experience)) {
      showStoredMessage(player, "full", keg);
      return InteractionResult.SUCCESS;
    }
    ExperienceUtil.addExperience(player, (int) -experience);
    keg.addExperience(experience);
    world.playSound(null, pos, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 1.0F, 1.0F);
    showMovedMessage(player, "stored", experience, keg);
    return InteractionResult.SUCCESS;
  }

  @Override
  public BlockState playerWillDestroy(Level world, BlockPos pos, BlockState state, Player player) {
    // Breaking a block in creative drops no loot, so hand out the stored experience as an item
    // here, as shulker boxes do with their contents.
    if (!world.isClientSide()
        && player.preventsBlockDrops()
        && world.getBlockEntity(pos) instanceof ExperienceKegBlockEntity keg
        && keg.getStoredExperience() > 0) {
      ItemStack stack = new ItemStack(this);
      stack.applyComponents(keg.collectComponents());
      ItemEntity entity =
          new ItemEntity(world, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack);
      entity.setDefaultPickUpDelay();
      world.addFreshEntity(entity);
    }
    return super.playerWillDestroy(world, pos, state, player);
  }
}
