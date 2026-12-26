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

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.eidee.minecraft.experiencebottler.block.Blocks;
import net.eidee.minecraft.experiencebottler.block.ExperienceKegBlock;
import net.eidee.minecraft.experiencebottler.block.entity.ExperienceKegBlockEntity;
import net.eidee.minecraft.experiencebottler.component.DataComponentTypes;
import net.eidee.minecraft.experiencebottler.component.type.BottledExperienceComponent;
import net.eidee.minecraft.experiencebottler.component.type.StoredExperienceComponent;
import net.eidee.minecraft.experiencebottler.item.Items;
import net.eidee.minecraft.experiencebottler.screen.ExperienceBottlerScreenHandler;
import net.eidee.minecraft.experiencebottler.screen.ExperienceSource;
import net.eidee.minecraft.experiencebottler.util.ExperienceUtil;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.gametest.v1.CustomTestMethodInvoker;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jetbrains.annotations.Nullable;

public class ExperienceKegGameTests implements CustomTestMethodInvoker {
  private static final BlockPos KEG_POS = new BlockPos(3, 1, 3);
  private static final Direction KEG_FACING = Direction.SOUTH;

  /** Where orbs released from the keg at {@link #KEG_POS} appear. */
  private static final Vec3 RELEASE_POINT = new Vec3(3.5, 1.4, 4.3);

  private static final int BOTTLE_EXPERIENCE = 250;
  private static final int HIDDEN_SOURCE_SLOT = 2;
  private static final int INPUT_SLOT = 0;
  private static final int RESULT_SLOT = 1;
  private static final int OFFHAND_SWAP_BUTTON = 40;

  private static ExperienceKegBlockEntity placeKeg(
      GameTestHelper context, BlockPos pos, long storedExperience) {
    return placeKeg(context, pos, KEG_FACING, storedExperience);
  }

  private static ExperienceKegBlockEntity placeKeg(
      GameTestHelper context, BlockPos pos, Direction facing, long storedExperience) {
    context.setBlock(
        pos,
        Blocks.EXPERIENCE_KEG
            .defaultBlockState()
            .setValue(ExperienceKegBlock.FACING, facing));
    ExperienceKegBlockEntity keg =
        context.getBlockEntity(pos, ExperienceKegBlockEntity.class);
    context.assertTrue(
        keg.addExperience(storedExperience), "the keg should accept its initial experience");
    return keg;
  }

  private static void assertStored(
      GameTestHelper context, ExperienceKegBlockEntity keg, long expected, String message) {
    context.assertValueEqual(keg.getStoredExperience(), expected, message);
  }

  private static void assertPlayerExperience(
      GameTestHelper context, Player player, long expected, String message) {
    context.assertValueEqual(ExperienceUtil.getTotalExperience(player), expected, message);
  }

  private static Player survivalPlayer(GameTestHelper context) {
    return context.makeMockPlayer(GameType.SURVIVAL);
  }

  private static Player creativePlayer(GameTestHelper context) {
    Player player = context.makeMockPlayer(GameType.CREATIVE);
    // The plain mock player does not apply its game mode's abilities, which decide whether items
    // are consumed.
    GameType.CREATIVE.updatePlayerAbilities(player.getAbilities());
    return player;
  }

  /**
   * A server player without a connection, for the server's block use and breaking paths. Its game
   * mode and abilities follow the given game type.
   */
  private static ServerPlayer serverPlayer(GameTestHelper context, GameType gameType) {
    return (ServerPlayer) context.makeMockServerPlayer(gameType);
  }

  /** Places the stack the way a player's right-click does: from the main hand. */
  private static void placeFromHand(
      GameTestHelper context, Player player, ItemStack stack, BlockPos pos) {
    player.setItemInHand(InteractionHand.MAIN_HAND, stack);
    // The helper uses the item in the player's main hand and places on the clicked face.
    context.placeAt(player, stack, pos.below(), Direction.UP);
  }

  /**
   * A server player with a connection, so that action bar messages can be sent to it. Its game
   * mode is fixed, which does not matter for releasing.
   */
  @SuppressWarnings("removal")
  private static ServerPlayer connectedPlayer(GameTestHelper context) {
    return context.makeMockServerPlayerInLevel();
  }

  private static ServerPlayer connectedSneakingPlayer(GameTestHelper context) {
    ServerPlayer player = connectedPlayer(context);
    player.setShiftKeyDown(true);
    return player;
  }

  private static ItemStack bottle(int experience, int count) {
    ItemStack stack = new ItemStack(Items.BOTTLED_EXPERIENCE, count);
    BottledExperienceComponent.setExperienceValue(stack, experience);
    return stack;
  }

  private static ItemStack kegItem(long storedExperience) {
    ItemStack stack = new ItemStack(Blocks.EXPERIENCE_KEG);
    if (storedExperience > 0) {
      stack.set(
          DataComponentTypes.STORED_EXPERIENCE, new StoredExperienceComponent(storedExperience));
    }
    return stack;
  }

  private static long storedExperienceOf(ItemStack stack) {
    StoredExperienceComponent component = stack.get(DataComponentTypes.STORED_EXPERIENCE);
    return component != null ? component.experience() : 0L;
  }

  private static int countItem(Inventory inventory, Item item) {
    int count = 0;
    for (int i = 0; i < inventory.getContainerSize(); i++) {
      ItemStack stack = inventory.getItem(i);
      if (stack.is(item)) {
        count += stack.getCount();
      }
    }
    return count;
  }

  /** Right-clicks the keg the way the server handles a player's click, callbacks included. */
  private static InteractionResult useKegThroughServer(
      GameTestHelper context, ServerPlayer player, InteractionHand hand) {
    return useBlockThroughServer(context, player, hand, KEG_POS);
  }

  /** Right-clicks the top face of a block the way the server handles a player's click. */
  private static InteractionResult useBlockThroughServer(
      GameTestHelper context, ServerPlayer player, InteractionHand hand, BlockPos pos) {
    return player.gameMode.useItemOn(
        player, context.getLevel(), player.getItemInHand(hand), hand, topFaceHit(context, pos));
  }

  private static BlockHitResult topFaceHit(GameTestHelper context, BlockPos pos) {
    BlockPos absolutePos = context.absolutePos(pos);
    return new BlockHitResult(Vec3.atCenterOf(absolutePos), Direction.UP, absolutePos, false);
  }

  private static List<ExperienceOrb> experienceOrbs(GameTestHelper context) {
    return context
        .getLevel()
        .getEntitiesOfClass(ExperienceOrb.class, context.getBounds(), Entity::isAlive);
  }

  /** Sums the experience of every orb in the test, as value times count read from its save data. */
  private static long orbExperience(GameTestHelper context) {
    ServerLevel level = context.getLevel();
    long total = 0L;
    for (ExperienceOrb orb : experienceOrbs(context)) {
      TagValueOutput output =
          TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
      orb.saveWithoutId(output);
      CompoundTag saved = output.buildResult();
      short value = saved.getShort("Value").orElseThrow();
      int count = saved.getInt("Count").orElseThrow();
      total += (long) value * count;
    }
    return total;
  }

  private static List<ItemStack> droppedKegs(GameTestHelper context) {
    List<ItemStack> stacks = new ArrayList<>();
    for (ItemEntity entity :
        context
            .getLevel()
            .getEntitiesOfClass(ItemEntity.class, context.getBounds(), Entity::isAlive)) {
      if (entity.getItem().is(Blocks.EXPERIENCE_KEG.asItem())) {
        stacks.add(entity.getItem());
      }
    }
    return stacks;
  }

  private static ItemStack assertSingleDroppedKeg(
      GameTestHelper context, long expected, String message) {
    List<ItemStack> stacks = droppedKegs(context);
    context.assertValueEqual(stacks.size(), 1, "exactly one keg item should drop");
    ItemStack dropped = stacks.getFirst();
    context.assertValueEqual(dropped.getCount(), 1, "the dropped stack should be a single keg");
    context.assertValueEqual(storedExperienceOf(dropped), expected, message);
    return dropped;
  }

  private static ExperienceBottlerScreenHandler openBottlerMenu(
      GameTestHelper context, BlockPos bottlerPos, Player player) {
    BlockPos absolutePos = context.absolutePos(bottlerPos);
    player.setPos(Vec3.atBottomCenterOf(absolutePos.north()));
    BlockState state = context.getLevel().getBlockState(absolutePos);
    MenuProvider provider = state.getMenuProvider(context.getLevel(), absolutePos);
    context.assertTrue(provider != null, "the bottler should provide a menu");
    return (ExperienceBottlerScreenHandler) provider.createMenu(0, player.getInventory(), player);
  }

  private static CompoundTag syncedSourceData(ExperienceBottlerScreenHandler handler) {
    return handler
        .getSlot(HIDDEN_SOURCE_SLOT)
        .getItem()
        .getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
        .copyTag();
  }

  private static void prepareBottling(ExperienceBottlerScreenHandler handler, int experience) {
    handler
        .getSlot(INPUT_SLOT)
        .set(new ItemStack(net.minecraft.world.item.Items.GLASS_BOTTLE, 1));
    handler.setBottlingExperience(experience);
  }

  private static ItemStack bottleExperience(
      ExperienceBottlerScreenHandler handler, Player player, int experience) {
    prepareBottling(handler, experience);
    return handler.getSlot(RESULT_SLOT).safeTake(1, 1, player);
  }

  /** Picks up every orb in the test, the largest first, the way a player touching them would. */
  private static void pickUpAllOrbs(GameTestHelper context, Player player) {
    List<ExperienceOrb> orbs = new ArrayList<>(experienceOrbs(context));
    orbs.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
    for (ExperienceOrb orb : orbs) {
      for (int i = 0; i < 100 && !orb.isRemoved(); i++) {
        player.takeXpDelay = 0;
        orb.playerTouch(player);
      }
      context.assertTrue(orb.isRemoved(), "the player should pick up every orb");
    }
  }

  @GameTest
  public void kegOutlineAndCollisionFollowTheModelInEveryFacing(GameTestHelper context) {
    // Coordinates use the north-facing model's 0–16 grid. Beveled edges are stepped in the shape.
    double flatFaceTolerance = 0.01;
    double bevelTolerance = 0.55;
    List<KegRay> rays = List.of(
        new KegRay("clear corner", new Vec3(2, 17, 2), new Vec3(2, 0.125, 2), null, 0),
        new KegRay("outer body bevel", new Vec3(2.5, 8, -1), new Vec3(2.5, 8, 6),
            new Vec3(2.5, 8, 3.423728), bevelTolerance),
        new KegRay("inner body bevel", new Vec3(4.5, 8, -1), new Vec3(4.5, 8, 6),
            new Vec3(4.5, 8, 1.423728), bevelTolerance),
        new KegRay("inset foot", new Vec3(8, 1, -1), new Vec3(8, 1, 8),
            new Vec3(8, 1, 1.45), flatFaceTolerance),
        new KegRay("solid rim through its middle", new Vec3(8, 14.5, -1), new Vec3(8, 14.5, 17),
            new Vec3(8, 14.5, 1.45), flatFaceTolerance),
        new KegRay("rim above the model's handles", new Vec3(8, 15.5, -1), new Vec3(8, 15.5, 8),
            new Vec3(8, 15.5, 1.45), flatFaceTolerance),
        new KegRay("solid side rim", new Vec3(-1, 14.5, 8), new Vec3(8, 14.5, 8),
            new Vec3(1.45, 14.5, 8), flatFaceTolerance),
        new KegRay("diagonal rim", new Vec3(3.375, 14.5, -1), new Vec3(3.375, 14.5, 6),
            new Vec3(3.375, 14.5, 3.361901), bevelTolerance),
        new KegRay("solid top off the center", new Vec3(8, 17, 4), new Vec3(8, 11, 4),
            new Vec3(8, 16, 4), flatFaceTolerance),
        new KegRay("solid top at the center", new Vec3(8, 17, 8), new Vec3(8, 11, 8),
            new Vec3(8, 16, 8), flatFaceTolerance),
        new KegRay("spout tip", new Vec3(8, 6.375, -1), new Vec3(8, 6.375, 8),
            new Vec3(8, 6.375, 0.125), flatFaceTolerance),
        new KegRay("spout base", new Vec3(7, 6.375, -1), new Vec3(7, 6.375, 8),
            new Vec3(7, 6.375, 0.6875), flatFaceTolerance),
        new KegRay("rear body at spout height", new Vec3(8, 6.375, 17), new Vec3(8, 6.375, 8),
            new Vec3(8, 6.375, 15.125), flatFaceTolerance));

    for (Direction facing : Direction.Plane.HORIZONTAL) {
      placeKeg(context, KEG_POS, facing, 0L);
      context.assertFalse(
          context.getBlockState(KEG_POS).isPathfindable(PathComputationType.LAND),
          facing + " keg should block land pathfinding");
      BlockPos torchPos = context.absolutePos(KEG_POS).relative(facing);
      context.assertTrue(
          WallTorchBlock.canSurvive(context.getLevel(), torchPos, facing),
          "a wall torch should remain attached to the keg's " + facing + " face");
      for (ClipContext.Block mode : List.of(ClipContext.Block.OUTLINE, ClipContext.Block.COLLIDER)) {
        for (KegRay ray : rays) {
          assertKegRay(context, facing, mode, ray);
        }
      }
    }
    context.succeed();
  }

  @GameTest
  public void clicksAimedAtTheKegTopHitItsTopFace(GameTestHelper context) {
    // Just inside 0.25: exactly 0.25 lies on a step edge of the shape, where a ray may graze a side
    // face by rounding.
    double[] offsets = {-0.24, 0, 0.24};
    double eyeHeight = 1.62;
    for (Direction facing : Direction.Plane.HORIZONTAL) {
      placeKeg(context, KEG_POS, facing, 0L);
      BlockPos pos = context.absolutePos(KEG_POS);
      Vec3 center = Vec3.atBottomCenterOf(pos);
      // Viewpoints in front of, behind and beside the keg, in the keg's own frame.
      for (Direction side : Direction.Plane.HORIZONTAL) {
        for (double distance : new double[] {2, 3}) {
          Vec3 eye =
              new Vec3(
                  center.x + side.getStepX() * distance,
                  pos.getY() + eyeHeight,
                  center.z + side.getStepZ() * distance);
          for (double dx : offsets) {
            for (double dz : offsets) {
              Vec3 aim = new Vec3(center.x + dx, pos.getY() + 1.0, center.z + dz);
              Vec3 end = eye.add(aim.subtract(eye).normalize().scale(4.5));
              String description =
                  facing + " keg seen from the " + side + " at " + distance + " aimed at "
                      + dx + ", " + dz;
              BlockHitResult result =
                  context.getLevel().clip(new ClipContext(
                      eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE,
                      CollisionContext.empty()));
              context.assertValueEqual(
                  result.getType(), HitResult.Type.BLOCK, description + " should hit a block");
              context.assertValueEqual(
                  result.getBlockPos(), pos, description + " should hit the keg");
              context.assertValueEqual(
                  result.getDirection(), Direction.UP, description + " should hit the top face");
            }
          }
        }
      }
    }
    context.succeed();
  }

  @GameTest
  public void bottlerPlacedOnTopOfAKegByARealClickBottlesTheKegsExperience(
      GameTestHelper context) {
    ExperienceKegBlockEntity keg = placeKeg(context, KEG_POS, 500L);
    ServerPlayer player = serverPlayer(context, GameType.SURVIVAL);
    BlockPos pos = context.absolutePos(KEG_POS);
    Vec3 kegTop = Vec3.atBottomCenterOf(pos).add(0, 1.0, 0);
    // Stand about 2.5 blocks in front of the keg, which faces south.
    player.setPos(Vec3.atBottomCenterOf(pos).add(0, 0, 2.5));
    player.setShiftKeyDown(false);
    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Blocks.EXPERIENCE_BOTTLER));

    Vec3 eye = player.getEyePosition();
    Vec3 end = eye.add(kegTop.subtract(eye).normalize().scale(4.5));
    BlockHitResult hit =
        context.getLevel().clip(new ClipContext(
            eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
    context.assertValueEqual(hit.getBlockPos(), pos, "the click should hit the keg");
    InteractionResult result =
        player.gameMode.useItemOn(
            player, context.getLevel(), player.getItemInHand(InteractionHand.MAIN_HAND),
            InteractionHand.MAIN_HAND, hit);

    context.assertTrue(result.consumesAction(), "the click should place the bottler");
    context.assertBlockPresent(Blocks.EXPERIENCE_BOTTLER, KEG_POS.above());
    assertStored(context, keg, 500L, "placing the bottler should not change the keg");

    ExperienceBottlerScreenHandler handler = openBottlerMenu(context, KEG_POS.above(), player);
    bottleExperience(handler, player, 120);
    assertStored(context, keg, 380L, "bottling should take exactly the bottled experience");
    assertPlayerExperience(context, player, 0L, "the player should keep no experience");
    context.succeed();
  }

  @GameTest
  public void enderDragonCannotDestroyAKeg(GameTestHelper context) {
    context.assertTrue(
        Blocks.EXPERIENCE_KEG.defaultBlockState().is(BlockTags.DRAGON_IMMUNE),
        "the keg should be immune to the ender dragon");
    context.succeed();
  }

  private record KegRay(String part, Vec3 from, Vec3 to, @Nullable Vec3 hit, double tolerance) {}

  private static void assertKegRay(
      GameTestHelper context, Direction facing, ClipContext.Block mode, KegRay ray) {
    BlockPos pos = context.absolutePos(KEG_POS);
    String description = facing + " " + mode + " " + ray.part();
    BlockHitResult result = context.getLevel().clip(new ClipContext(
        kegModelPoint(pos, facing, ray.from()),
        kegModelPoint(pos, facing, ray.to()),
        mode, ClipContext.Fluid.NONE, CollisionContext.empty()));
    Vec3 hit = ray.hit();
    if (hit == null) {
      context.assertValueEqual(result.getType(), HitResult.Type.MISS, description);
      return;
    }

    context.assertValueEqual(result.getType(), HitResult.Type.BLOCK, description);
    context.assertValueEqual(result.getBlockPos(), pos, description);
    Vec3 expected = kegModelPoint(pos, facing, hit);
    context.assertTrue(result.getLocation().distanceTo(expected) <= ray.tolerance() / 16.0,
        description + " should hit near " + expected + ", hit " + result.getLocation());
  }

  private static Vec3 kegModelPoint(BlockPos pos, Direction facing, Vec3 point) {
    Vec3 rotated = switch (facing) {
      case NORTH -> point;
      case EAST -> new Vec3(16 - point.z, point.y, point.x);
      case SOUTH -> new Vec3(16 - point.x, point.y, 16 - point.z);
      case WEST -> new Vec3(point.z, point.y, 16 - point.x);
      default -> throw new IllegalArgumentException("Expected a horizontal facing");
    };
    return Vec3.atLowerCornerOf(pos).add(rotated.scale(1.0 / 16.0));
  }

  @GameTest
  public void emptyHandStoresExperienceAboveLevelStart(GameTestHelper context) {
    ExperienceKegBlockEntity keg = placeKeg(context, KEG_POS, 100L);
    Player player = survivalPlayer(context);
    // 60 points: level 5 (55 points) plus 5 points of progress.
    ExperienceUtil.addExperience(player, 60);

    context.useBlock(KEG_POS, player);

    assertStored(context, keg, 105L, "the keg should gain the points above the level start");
    assertPlayerExperience(context, player, 55L, "the player should keep the level start total");
    context.assertValueEqual(player.experienceLevel, 5, "the player should stay at level 5");
    context.assertValueEqual(
        player.experienceProgress, 0.0F, "the player's level progress should be emptied");
    context.succeed();
  }

  @GameTest
  public void emptyHandAtLevelStartStoresTheWholePreviousLevel(GameTestHelper context) {
    ExperienceKegBlockEntity keg = placeKeg(context, KEG_POS, 100L);
    Player player = survivalPlayer(context);
    // Exactly level 5; level 4 costs 15 points.
    ExperienceUtil.addExperience(player, 55);

    context.useBlock(KEG_POS, player);

    assertStored(context, keg, 115L, "the keg should gain the cost of the previous level");
    assertPlayerExperience(context, player, 40L, "the player should drop to the level 4 total");
    context.assertValueEqual(player.experienceLevel, 4, "the player should end at level 4");
    context.assertValueEqual(
        player.experienceProgress, 0.0F, "the player should be at the start of level 4");
    context.succeed();
  }

  @GameTest
  public void emptyHandWithoutExperienceStoresNothing(GameTestHelper context) {
    ExperienceKegBlockEntity keg = placeKeg(context, KEG_POS, 100L);
    Player player = survivalPlayer(context);

    context.useBlock(KEG_POS, player);

    assertStored(context, keg, 100L, "a player without experience should store nothing");
    assertPlayerExperience(context, player, 0L, "the player should still have no experience");
    context.succeed();
  }

  @GameTest
  public void storingIsRefusedWhenTheKegCannotHoldIt(GameTestHelper context) {
    // Room for 4 more points, but the player would store 5.
    ExperienceKegBlockEntity keg = placeKeg(context, KEG_POS, Long.MAX_VALUE - 4L);
    Player player = survivalPlayer(context);
    ExperienceUtil.addExperience(player, 60);

    context.useBlock(KEG_POS, player);

    assertStored(
        context, keg, Long.MAX_VALUE - 4L, "a full keg should not take any experience");
    assertPlayerExperience(context, player, 60L, "the player should keep all their experience");
    context.succeed();
  }

  @GameTest
  public void emptyHandStorePreservesExperienceAtLevel30000(GameTestHelper context) {
    assertHighLevelStorePreservesExperience(context, 30_000, 0.0F);
  }

  @GameTest
  public void emptyHandStorePreservesProgressAboveTheExperienceCap(GameTestHelper context) {
    // At level 21863, this bar contains 147457 points and only 75704 fit below the cap.
    assertHighLevelStorePreservesExperience(context, 21_863, 0.75F);
  }

  private static void assertHighLevelStorePreservesExperience(
      GameTestHelper context, int level, float progress) {
    long stored = 100L;
    ExperienceKegBlockEntity keg = placeKeg(context, KEG_POS, stored);
    Player player = survivalPlayer(context);
    player.experienceLevel = level;
    player.experienceProgress = progress;
    player.totalExperience = Integer.MAX_VALUE;
    long levelStart = (level * (9L * level - 325L) + 4_440L) / 2L;
    context.assertTrue(
        levelStart + Math.round(player.getXpNeededForNextLevel() * progress) > Integer.MAX_VALUE,
        "the initial level and bar should exceed the experience cap");

    context.useBlock(KEG_POS, player);

    assertStored(context, keg, stored, "refusal should preserve the keg balance");
    context.assertValueEqual(player.experienceLevel, level, "refusal should preserve the level");
    context.assertValueEqual(player.experienceProgress, progress, "refusal should preserve the bar");
    context.assertValueEqual(
        player.totalExperience, Integer.MAX_VALUE, "refusal should preserve tracked experience");
    context.succeed();
  }

  @GameTest
  public void pouringOneBottleInSurvivalReturnsAGlassBottle(GameTestHelper context) {
    ExperienceKegBlockEntity keg = placeKeg(context, KEG_POS, 100L);
    Player player = survivalPlayer(context);
    player.setItemInHand(InteractionHand.MAIN_HAND, bottle(BOTTLE_EXPERIENCE, 2));

    context.useBlock(KEG_POS, player);

    assertStored(
        context, keg, 100L + BOTTLE_EXPERIENCE, "the keg should gain the bottle's value");
    ItemStack held = player.getItemInHand(InteractionHand.MAIN_HAND);
    context.assertTrue(held.is(Items.BOTTLED_EXPERIENCE), "the rest of the stack should stay");
    context.assertValueEqual(held.getCount(), 1, "exactly one bottle should be poured");
    context.assertValueEqual(
        countItem(player.getInventory(), net.minecraft.world.item.Items.GLASS_BOTTLE),
        1,
        "the poured bottle should come back as one glass bottle");
    assertPlayerExperience(context, player, 0L, "pouring should not give the player experience");
    context.succeed();
  }

  @GameTest
  public void pouringInCreativeKeepsTheBottle(GameTestHelper context) {
    ExperienceKegBlockEntity keg = placeKeg(context, KEG_POS, 100L);
    Player player = creativePlayer(context);
    player.setItemInHand(InteractionHand.MAIN_HAND, bottle(BOTTLE_EXPERIENCE, 1));

    context.useBlock(KEG_POS, player);

    assertStored(
        context, keg, 100L + BOTTLE_EXPERIENCE, "the keg should gain the bottle's value");
    ItemStack held = player.getItemInHand(InteractionHand.MAIN_HAND);
    context.assertTrue(held.is(Items.BOTTLED_EXPERIENCE), "a creative player keeps the bottle");
    context.assertValueEqual(held.getCount(), 1, "the bottle stack should be unchanged");
    context.assertValueEqual(
        BottledExperienceComponent.getExperienceValue(held),
        BOTTLE_EXPERIENCE,
        "the kept bottle should still hold its experience");
    context.succeed();
  }

  @GameTest
  public void pouringIsRefusedWhenTheKegCannotHoldTheBottle(GameTestHelper context) {
    long stored = Long.MAX_VALUE - (BOTTLE_EXPERIENCE - 1);
    ExperienceKegBlockEntity keg = placeKeg(context, KEG_POS, stored);
    Player player = survivalPlayer(context);
    player.setItemInHand(InteractionHand.MAIN_HAND, bottle(BOTTLE_EXPERIENCE, 2));

    context.useBlock(KEG_POS, player);

    assertStored(context, keg, stored, "a full keg should not take the bottle");
    ItemStack held = player.getItemInHand(InteractionHand.MAIN_HAND);
    context.assertValueEqual(held.getCount(), 2, "no bottle should be consumed");
    context.assertValueEqual(
        countItem(player.getInventory(), net.minecraft.world.item.Items.GLASS_BOTTLE),
        0,
        "no glass bottle should be given");
    assertPlayerExperience(context, player, 0L, "the bottle should not be drunk");
    context.succeed();
  }

  @GameTest
  public void plainRightClickWithABottlerPlacesItAndLeavesTheKegAlone(GameTestHelper context) {
    ExperienceKegBlockEntity keg = placeKeg(context, KEG_POS, 100L);
    Player player = survivalPlayer(context);
    ExperienceUtil.addExperience(player, 60);
    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Blocks.EXPERIENCE_BOTTLER));

    // The helper clicks the north face of the keg.
    context.useBlock(KEG_POS, player);

    context.assertBlockPresent(Blocks.EXPERIENCE_BOTTLER, KEG_POS.north());
    assertStored(context, keg, 100L, "placing a block should not change the keg");
    assertPlayerExperience(context, player, 60L, "placing a block should not store experience");
    context.succeed();
  }

  @GameTest
  public void sneakingClickReleasesExperienceNeededForNextLevelInFrontOfKeg(
      GameTestHelper context) {
    ExperienceKegBlockEntity keg = placeKeg(context, KEG_POS, 1000L);
    ServerPlayer player = connectedSneakingPlayer(context);
    // 60 points: level 5 plus 5 of 17 points, so 12 points are needed for level 6.
    ExperienceUtil.addExperience(player, 60);
    long before = orbExperience(context);

    InteractionResult result = useKegThroughServer(context, player, InteractionHand.MAIN_HAND);

    context.assertTrue(result.consumesAction(), "the sneaking click should be consumed");
    context.assertValueEqual(
        orbExperience(context) - before, 12L, "the orbs should carry exactly the needed amount");
    assertStored(context, keg, 988L, "the keg should lose exactly the released amount");
    assertPlayerExperience(context, player, 60L, "releasing should not change the player");
    List<ExperienceOrb> orbs = experienceOrbs(context);
    context.assertFalse(orbs.isEmpty(), "the release should create orbs");
    Vec3 releasePoint = context.absoluteVec(RELEASE_POINT);
    for (ExperienceOrb orb : orbs) {
      context.assertTrue(
          orb.position().distanceToSqr(releasePoint) < 1.0e-10,
          "an unobstructed orb should spawn in front of the keg without being pushed out");
    }
    context.succeed();
  }

  @GameTest
  public void sneakingClickWithItemsInBothHandsReleasesOnce(GameTestHelper context) {
    ExperienceKegBlockEntity keg = placeKeg(context, KEG_POS, 1000L);
    ServerPlayer player = connectedSneakingPlayer(context);
    ExperienceUtil.addExperience(player, 60);
    ItemStack pickaxe = new ItemStack(net.minecraft.world.item.Items.DIAMOND_PICKAXE);
    pickaxe.setDamageValue(100);
    player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe);
    player.setItemInHand(
        InteractionHand.OFF_HAND, new ItemStack(net.minecraft.world.item.Items.SHIELD));
    long before = orbExperience(context);

    InteractionResult result = useKegThroughServer(context, player, InteractionHand.MAIN_HAND);
    // The off hand never releases, even if its interaction were also handled.
    useKegThroughServer(context, player, InteractionHand.OFF_HAND);

    context.assertTrue(result.consumesAction(), "the sneaking click should be consumed");
    context.assertValueEqual(
        orbExperience(context) - before, 12L, "exactly one release should happen");
    assertStored(context, keg, 988L, "the keg should lose exactly one release");
    context.assertValueEqual(
        player.getItemInHand(InteractionHand.MAIN_HAND).getDamageValue(),
        100,
        "the held item should stay in the main hand untouched");
    context.succeed();
  }

  @GameTest
  public void sneakingClickEmptiesKegHoldingLessThanNeeded(GameTestHelper context) {
    ExperienceKegBlockEntity keg = placeKeg(context, KEG_POS, 5L);
    ServerPlayer player = connectedSneakingPlayer(context);
    // A player without experience needs 7 points for level 1.
    long before = orbExperience(context);

    useKegThroughServer(context, player, InteractionHand.MAIN_HAND);

    context.assertValueEqual(
        orbExperience(context) - before, 5L, "the orbs should carry everything the keg held");
    assertStored(context, keg, 0L, "the keg should be empty");
    context.succeed();
  }

  @GameTest
  public void releasedOrbsRaiseThePlayerToTheNextLevel(GameTestHelper context) {
    ExperienceKegBlockEntity keg = placeKeg(context, KEG_POS, 1000L);
    ServerPlayer player = connectedSneakingPlayer(context);
    // Level 6 with no progress, so 19 points are needed for level 7.
    ExperienceUtil.addExperience(player, 72);

    useKegThroughServer(context, player, InteractionHand.MAIN_HAND);
    pickUpAllOrbs(context, player);

    context.assertValueEqual(player.experienceLevel, 7, "the released orbs should reach level 7");
    assertPlayerExperience(context, player, 91L, "the player should hold the level 7 total");
    assertStored(context, keg, 981L, "the keg should lose exactly the released amount");
    context.succeed();
  }

  @GameTest
  public void releaseFromAFullBarThatDidNotLevelUpReleasesOnePoint(GameTestHelper context) {
    ExperienceKegBlockEntity keg = placeKeg(context, KEG_POS, 1000L);
    ServerPlayer player = connectedSneakingPlayer(context);
    player.experienceLevel = 6;
    player.experienceProgress = Float.intBitsToFloat(0x3f7fffff);
    long before = orbExperience(context);

    useKegThroughServer(context, player, InteractionHand.MAIN_HAND);

    context.assertValueEqual(
        orbExperience(context) - before, 1L, "a full bar that did not level up needs one point");
    assertStored(context, keg, 999L, "the keg should lose exactly one point");
    pickUpAllOrbs(context, player);
    context.assertValueEqual(player.experienceLevel, 7, "the released point should level up");
    context.succeed();
  }

  @GameTest
  public void releaseFromVanillaAccumulatedProgressStillLevelsUp(GameTestHelper context) {
    ExperienceKegBlockEntity keg = placeKeg(context, KEG_POS, 1000L);
    ServerPlayer player = connectedSneakingPlayer(context);
    ExperienceUtil.addExperience(player, 72);
    for (int i = 0; i < 13; i++) {
      player.giveExperiencePoints(1);
    }
    context.assertValueEqual(player.experienceLevel, 6, "the player should still be at level 6");
    context.assertValueEqual(
        Float.floatToIntBits(player.experienceProgress),
        0x3f2f286b,
        "vanilla pickups should have built this progress");
    long before = orbExperience(context);

    useKegThroughServer(context, player, InteractionHand.MAIN_HAND);

    context.assertValueEqual(
        orbExperience(context) - before, 7L, "the orbs should carry what vanilla needs");
    assertStored(context, keg, 993L, "the keg should lose exactly the released amount");
    pickUpAllOrbs(context, player);
    context.assertValueEqual(player.experienceLevel, 7, "the released orbs should level up");
    context.succeed();
  }

  @GameTest
  public void releaseCreatesOneOrbCarryingTheWholeAmount(GameTestHelper context) {
    ExperienceKegBlockEntity keg = placeKeg(context, KEG_POS, 1000L);
    ServerPlayer player = connectedSneakingPlayer(context);
    // Level 30 with no progress, so 112 points are needed for level 31.
    ExperienceUtil.addExperience(player, ExperienceUtil.TOTAL_EXP_LV_30);
    int orbCountBefore = experienceOrbs(context).size();
    long before = orbExperience(context);

    useKegThroughServer(context, player, InteractionHand.MAIN_HAND);

    List<ExperienceOrb> orbs = experienceOrbs(context);
    context.assertValueEqual(orbs.size() - orbCountBefore, 1, "exactly one orb should be created");
    context.assertValueEqual(orbs.getFirst().getValue(), 112, "the orb should carry the amount");
    context.assertValueEqual(
        orbExperience(context) - before, 112L, "the orb should carry exactly the needed amount");
    assertStored(context, keg, 888L, "the keg should lose exactly the released amount");
    context.succeed();
  }

  @GameTest
  public void releaseAboveTheLargestOrbValueSplitsIntoExactOrbs(GameTestHelper context) {
    ExperienceKegBlockEntity keg = placeKeg(context, KEG_POS, 10_000L);
    ServerPlayer player = connectedSneakingPlayer(context);
    // Level 600 costs 9 * 600 - 158 = 5242 points, more than two of the largest orbs carry.
    player.experienceLevel = 600;
    player.experienceProgress = 0.0F;
    long before = orbExperience(context);

    useKegThroughServer(context, player, InteractionHand.MAIN_HAND);

    List<Integer> values = new ArrayList<>();
    for (ExperienceOrb orb : experienceOrbs(context)) {
      values.add(orb.getValue());
    }
    values.sort(Integer::compareTo);
    context.assertValueEqual(
        values, List.of(288, 2477, 2477), "the amount should split into the largest orbs");
    context.assertValueEqual(
        orbExperience(context) - before, 5242L, "the orbs should carry the whole cost");
    assertStored(context, keg, 4758L, "the keg should lose exactly the released amount");
    context.succeed();
  }

  @GameTest
  public void sneakingClickAtTheHighestLevelReleasesNothing(GameTestHelper context) {
    ExperienceKegBlockEntity keg = placeKeg(context, KEG_POS, 100L);
    ServerPlayer player = connectedSneakingPlayer(context);
    player.experienceLevel = 21863;
    player.experienceProgress = 0.0F;
    long before = orbExperience(context);

    InteractionResult result = useKegThroughServer(context, player, InteractionHand.MAIN_HAND);

    context.assertTrue(result.consumesAction(), "the sneaking click should still be consumed");
    context.assertValueEqual(orbExperience(context) - before, 0L, "no orbs should be released");
    assertStored(context, keg, 100L, "the keg should keep everything");
    context.succeed();
  }

  @GameTest
  public void spectatorSneakingClickReleasesNothing(GameTestHelper context) {
    ExperienceKegBlockEntity keg = placeKeg(context, KEG_POS, 100L);
    ServerPlayer player = serverPlayer(context, GameType.SPECTATOR);
    player.setShiftKeyDown(true);
    long before = orbExperience(context);

    useKegThroughServer(context, player, InteractionHand.MAIN_HAND);

    context.assertValueEqual(orbExperience(context) - before, 0L, "no orbs should be released");
    assertStored(context, keg, 100L, "a spectator should not take experience from a keg");
    context.succeed();
  }

  @GameTest
  public void bottlerOnTopOfKegBottlesTheKegsExperience(GameTestHelper context) {
    ExperienceKegBlockEntity keg = placeKeg(context, KEG_POS, 500L);
    context.setBlock(KEG_POS.above(), Blocks.EXPERIENCE_BOTTLER);
    Player player = survivalPlayer(context);
    ExperienceUtil.addExperience(player, 250);

    ExperienceBottlerScreenHandler handler =
        openBottlerMenu(context, KEG_POS.above(), player);

    CompoundTag synced = syncedSourceData(handler);
    ExperienceSource clientSource = ExperienceSource.forClient();
    clientSource.setItem(0, handler.getSlot(HIDDEN_SOURCE_SLOT).getItem().copy());
    context.assertValueEqual(
        clientSource.getSourceName(),
        Blocks.EXPERIENCE_KEG.getName(),
        "the source name should remain translatable on the client");
    context.assertValueEqual(
        synced.getStringOr("SourceName", ""),
        Blocks.EXPERIENCE_KEG.getName().getString(),
        "the menu should name the keg as its source");
    context.assertValueEqual(
        synced.getLongOr("TotalExperience", -1L),
        500L,
        "the menu should show the keg's experience");
    ItemStack taken = bottleExperience(handler, player, 100);
    context.assertValueEqual(
        BottledExperienceComponent.getExperienceValue(taken),
        100,
        "the bottle should hold the requested experience");
    assertStored(context, keg, 400L, "bottling should take the experience from the keg");
    assertPlayerExperience(context, player, 250L, "bottling should leave the player unchanged");
    context.succeed();
  }

  @GameTest
  public void bottlerWithoutKegBelowBottlesThePlayersExperience(GameTestHelper context) {
    // Another block entity below must not count as a keg.
    context.setBlock(KEG_POS, net.minecraft.world.level.block.Blocks.BARREL);
    context.setBlock(KEG_POS.above(), Blocks.EXPERIENCE_BOTTLER);
    Player player = survivalPlayer(context);
    ExperienceUtil.addExperience(player, 250);

    ExperienceBottlerScreenHandler handler =
        openBottlerMenu(context, KEG_POS.above(), player);

    context.assertValueEqual(
        syncedSourceData(handler).getStringOr("SourceName", ""),
        Component.translatable("gui.experiencebottler.label.experience_source.player").getString(),
        "the menu should name the player as its source");
    bottleExperience(handler, player, 100);
    assertPlayerExperience(context, player, 150L, "bottling should take the player's experience");
    context.succeed();
  }

  @GameTest
  public void resultSwapsToHotbarAndOffhandFromKeg(GameTestHelper context) {
    assertResultSwaps(context, true);
  }

  @GameTest
  public void resultSwapsToHotbarAndOffhandFromPlayer(GameTestHelper context) {
    assertResultSwaps(context, false);
  }

  @GameTest
  public void bottlerRefusesToDebitAnUnrepresentablePlayerBalance(GameTestHelper context) {
    context.setBlock(KEG_POS, Blocks.EXPERIENCE_BOTTLER);
    Player player = survivalPlayer(context);
    ExperienceUtil.addExperience(player, 250);
    ExperienceBottlerScreenHandler menu = openBottlerMenu(context, KEG_POS, player);
    prepareBottling(menu, 100);
    context.assertTrue(menu.getSlot(RESULT_SLOT).hasItem(), "a supported balance should offer a bottle");

    player.experienceLevel = 30_000;
    player.experienceProgress = 0.5F;
    menu.clicked(RESULT_SLOT, 0, ContainerInput.SWAP, player);
    menu.broadcastChanges();

    context.assertTrue(player.getInventory().getItem(0).isEmpty(), "the swap should return nothing");
    context.assertFalse(menu.getSlot(RESULT_SLOT).hasItem(), "the unavailable result should clear");
    context.assertValueEqual(menu.getSlot(INPUT_SLOT).getItem().getCount(), 1, "keep the glass");
    context.assertValueEqual(player.experienceLevel, 30_000, "keep the player's level");
    context.assertValueEqual(player.experienceProgress, 0.5F, "keep the player's progress");
    context.succeed();
  }

  private static void assertResultSwaps(GameTestHelper context, boolean fromKeg) {
    BlockPos kegPos = fromKeg ? KEG_POS : KEG_POS.east(2);
    ExperienceKegBlockEntity keg = placeKeg(context, kegPos, 500L);
    context.setBlock(KEG_POS.above(), Blocks.EXPERIENCE_BOTTLER);
    Player player = survivalPlayer(context);
    ExperienceUtil.addExperience(player, 250);
    ExperienceBottlerScreenHandler handler = openBottlerMenu(context, KEG_POS.above(), player);
    handler.getSlot(INPUT_SLOT).set(new ItemStack(net.minecraft.world.item.Items.GLASS_BOTTLE, 2));
    int request = 100;
    handler.setBottlingExperience(request);

    Inventory inventory = player.getInventory();
    inventory.setItem(0, new ItemStack(net.minecraft.world.item.Items.STONE));
    handler.clicked(RESULT_SLOT, 0, ContainerInput.SWAP, player);

    context.assertTrue(
        inventory.getItem(0).is(net.minecraft.world.item.Items.STONE), "stone should stay put");
    assertStored(context, keg, 500L, "a blocked swap should leave the keg unchanged");
    assertPlayerExperience(
        context, player, 250L, "a blocked swap should leave experience unchanged");
    context.assertValueEqual(
        handler.getSlot(INPUT_SLOT).getItem().getCount(),
        2,
        "a blocked swap should keep both bottles");
    inventory.setItem(0, ItemStack.EMPTY);

    int swaps = 0;
    for (int destination : new int[] {0, OFFHAND_SWAP_BUTTON}) {
      handler.clicked(RESULT_SLOT, destination, ContainerInput.SWAP, player);
      swaps++;

      ItemStack taken = inventory.getItem(destination);
      context.assertTrue(taken.is(Items.BOTTLED_EXPERIENCE), "the swap should deliver a bottle");
      context.assertValueEqual(taken.getCount(), 1, "the swap should deliver exactly one bottle");
      context.assertValueEqual(
          BottledExperienceComponent.getExperienceValue(taken),
          request,
          "the bottle should hold the requested experience");
      context.assertValueEqual(
          handler.getSlot(INPUT_SLOT).getItem().getCount(),
          2 - swaps,
          "each swap should consume exactly one glass bottle");
      long cost = (long) request * swaps;
      assertStored(context, keg, 500L - (fromKeg ? cost : 0L), "the keg balance should be exact");
      assertPlayerExperience(
          context, player, 250L - (fromKeg ? 0L : cost), "the player balance should be exact");
    }
    context.succeed();
  }

  @GameTest
  public void openBottlerMenusRefreshAfterExternalKegChanges(GameTestHelper context) {
    ExperienceKegBlockEntity keg = placeKeg(context, KEG_POS, 50L);
    BlockPos bottlerPos = KEG_POS.above();
    context.setBlock(bottlerPos, Blocks.EXPERIENCE_BOTTLER);
    ExperienceBottlerScreenHandler survival =
        openBottlerMenu(context, bottlerPos, survivalPlayer(context));
    ExperienceBottlerScreenHandler creative =
        openBottlerMenu(context, bottlerPos, creativePlayer(context));
    List<ExperienceBottlerScreenHandler> menus = List.of(survival, creative);
    int request = 100;
    for (ExperienceBottlerScreenHandler menu : menus) {
      prepareBottling(menu, request);
      context.assertTrue(menu.getSlot(RESULT_SLOT).getItem().isEmpty(), "the keg starts below cost");
    }

    context.assertTrue(keg.addExperience(50L), "the keg should accept an external deposit");
    for (ExperienceBottlerScreenHandler menu : menus) {
      menu.broadcastChanges();
      ItemStack result = menu.getSlot(RESULT_SLOT).getItem();
      context.assertTrue(result.is(Items.BOTTLED_EXPERIENCE), "the deposit should fill the preview");
      context.assertValueEqual(
          BottledExperienceComponent.getExperienceValue(result),
          request,
          "the request should stay selected");
    }

    Player otherPlayer = survivalPlayer(context);
    ExperienceBottlerScreenHandler otherMenu = openBottlerMenu(context, bottlerPos, otherPlayer);
    ItemStack taken = bottleExperience(otherMenu, otherPlayer, request);
    context.assertTrue(taken.is(Items.BOTTLED_EXPERIENCE), "another menu should take the bottle");
    assertStored(context, keg, 0L, "the other menu should empty the keg");
    for (ExperienceBottlerScreenHandler menu : menus) {
      menu.broadcastChanges();
      context.assertTrue(menu.getSlot(RESULT_SLOT).getItem().isEmpty(), "the preview should clear");
      context.assertValueEqual(
          menu.getSlot(INPUT_SLOT).getItem().getCount(),
          1,
          "the menus should keep their glass bottles");
    }
    context.succeed();
  }

  @GameTest
  public void removingTheKegClosesTheBottlerMenuOnTop(GameTestHelper context) {
    placeKeg(context, KEG_POS, 500L);
    context.setBlock(KEG_POS.above(), Blocks.EXPERIENCE_BOTTLER);
    Player player = survivalPlayer(context);

    ExperienceBottlerScreenHandler handler =
        openBottlerMenu(context, KEG_POS.above(), player);
    context.assertTrue(handler.stillValid(player), "the menu should be valid with the keg");

    context.destroyBlock(KEG_POS);

    context.assertFalse(
        handler.stillValid(player), "the menu should close once the keg is removed");
    context.succeed();
  }

  @GameTest
  public void bottlerUnderKegBottlesTheKegsExperience(GameTestHelper context) {
    BlockPos bottlerPos = KEG_POS;
    ExperienceKegBlockEntity keg = placeKeg(context, bottlerPos.above(), 500L);
    context.setBlock(bottlerPos, Blocks.EXPERIENCE_BOTTLER);
    Player player = survivalPlayer(context);
    ExperienceUtil.addExperience(player, 250);

    ExperienceBottlerScreenHandler handler = openBottlerMenu(context, bottlerPos, player);

    CompoundTag synced = syncedSourceData(handler);
    context.assertValueEqual(
        synced.getStringOr("SourceName", ""),
        Blocks.EXPERIENCE_KEG.getName().getString(),
        "the menu should name the keg above as its source");
    context.assertValueEqual(
        synced.getLongOr("TotalExperience", -1L),
        500L,
        "the menu should show the keg's experience");
    ItemStack taken = bottleExperience(handler, player, 100);
    context.assertValueEqual(
        BottledExperienceComponent.getExperienceValue(taken),
        100,
        "the bottle should hold the requested experience");
    assertStored(context, keg, 400L, "bottling should take the experience from the keg above");
    assertPlayerExperience(context, player, 250L, "bottling should leave the player unchanged");
    context.succeed();
  }

  @GameTest
  public void bottlerBetweenTwoKegsBottlesOnlyTheKegBelow(GameTestHelper context) {
    ExperienceKegBlockEntity lower = placeKeg(context, KEG_POS, 500L);
    context.setBlock(KEG_POS.above(), Blocks.EXPERIENCE_BOTTLER);
    ExperienceKegBlockEntity upper = placeKeg(context, KEG_POS.above(2), 700L);
    Player player = survivalPlayer(context);
    ExperienceUtil.addExperience(player, 250);

    ExperienceBottlerScreenHandler handler =
        openBottlerMenu(context, KEG_POS.above(), player);

    context.assertValueEqual(
        syncedSourceData(handler).getLongOr("TotalExperience", -1L),
        500L,
        "the menu should show the keg below, not the keg above");
    bottleExperience(handler, player, 100);
    assertStored(context, lower, 400L, "bottling should take the experience from the keg below");
    assertStored(context, upper, 700L, "the keg above should stay untouched");
    assertPlayerExperience(context, player, 250L, "bottling should leave the player unchanged");
    context.succeed();
  }

  @GameTest
  public void removingTheKegAboveClosesTheBottlerMenuUnderIt(GameTestHelper context) {
    placeKeg(context, KEG_POS.above(), 500L);
    context.setBlock(KEG_POS, Blocks.EXPERIENCE_BOTTLER);
    Player player = survivalPlayer(context);

    ExperienceBottlerScreenHandler handler = openBottlerMenu(context, KEG_POS, player);
    context.assertTrue(handler.stillValid(player), "the menu should be valid with the keg");

    context.destroyBlock(KEG_POS.above());

    context.assertFalse(
        handler.stillValid(player), "the menu should close once the keg is removed");
    context.succeed();
  }

  @GameTest
  public void emptyHandClickThroughServerStoresExperience(GameTestHelper context) {
    ExperienceKegBlockEntity keg = placeKeg(context, KEG_POS, 100L);
    ServerPlayer player = connectedPlayer(context);
    ExperienceUtil.addExperience(player, 60);

    InteractionResult result = useKegThroughServer(context, player, InteractionHand.MAIN_HAND);

    context.assertTrue(result.consumesAction(), "storing should consume the click");
    assertStored(context, keg, 105L, "the keg should gain the points above the level start");
    assertPlayerExperience(context, player, 55L, "the player should keep the level start total");
    context.assertValueEqual(player.experienceLevel, 5, "the player should stay at level 5");
    context.succeed();
  }

  @GameTest
  public void clickThroughServerWithABottlerPlacesItOnTopOfTheKeg(GameTestHelper context) {
    ExperienceKegBlockEntity keg = placeKeg(context, KEG_POS, 100L);
    ServerPlayer player = connectedPlayer(context);
    ExperienceUtil.addExperience(player, 60);
    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Blocks.EXPERIENCE_BOTTLER));

    useKegThroughServer(context, player, InteractionHand.MAIN_HAND);

    context.assertBlockPresent(Blocks.EXPERIENCE_BOTTLER, KEG_POS.above());
    assertStored(context, keg, 100L, "placing a block should not change the keg");
    assertPlayerExperience(context, player, 60L, "placing a block should not store experience");
    ExperienceBottlerScreenHandler handler =
        openBottlerMenu(context, KEG_POS.above(), survivalPlayer(context));
    context.assertValueEqual(
        syncedSourceData(handler).getStringOr("SourceName", ""),
        Blocks.EXPERIENCE_KEG.getName().getString(),
        "the placed bottler should use the keg below as its source");
    context.succeed();
  }

  @GameTest
  public void sneakingClickOnOtherBlocksIsLeftToVanilla(GameTestHelper context) {
    BlockPos stonePos = new BlockPos(1, 1, 1);
    BlockPos vanillaBarrelPos = new BlockPos(5, 1, 1);
    context.setBlock(stonePos, net.minecraft.world.level.block.Blocks.STONE);
    context.setBlock(vanillaBarrelPos, net.minecraft.world.level.block.Blocks.BARREL);
    ServerPlayer player = connectedSneakingPlayer(context);

    for (BlockPos pos : List.of(stonePos, vanillaBarrelPos)) {
      InteractionResult result =
          UseBlockCallback.EVENT
              .invoker()
              .interact(
                  player, context.getLevel(), InteractionHand.MAIN_HAND, topFaceHit(context, pos));
      context.assertValueEqual(
          result,
          InteractionResult.PASS,
          "a sneaking click on a block other than the experience keg should pass");
    }
    context.succeed();
  }

  @GameTest
  public void twoBottlerMenusCannotTakeMoreThanTheKegHolds(GameTestHelper context) {
    ExperienceKegBlockEntity keg = placeKeg(context, KEG_POS, 100L);
    context.setBlock(KEG_POS.above(), Blocks.EXPERIENCE_BOTTLER);
    Player first = survivalPlayer(context);
    Player second = survivalPlayer(context);
    ExperienceUtil.addExperience(second, 250);
    ExperienceBottlerScreenHandler firstHandler =
        openBottlerMenu(context, KEG_POS.above(), first);
    ExperienceBottlerScreenHandler secondHandler =
        openBottlerMenu(context, KEG_POS.above(), second);
    prepareBottling(firstHandler, 100);
    prepareBottling(secondHandler, 100);

    ItemStack firstTaken = firstHandler.getSlot(RESULT_SLOT).safeTake(1, 1, first);

    context.assertValueEqual(
        BottledExperienceComponent.getExperienceValue(firstTaken),
        100,
        "the first player should get the keg's experience");
    assertStored(context, keg, 0L, "the keg should be empty after the first bottle");
    context.assertFalse(
        secondHandler.getSlot(RESULT_SLOT).mayPickup(second),
        "the second player should not be able to take a bottle the keg cannot fill");
    ItemStack secondTaken = secondHandler.getSlot(RESULT_SLOT).safeTake(1, 1, second);
    context.assertTrue(secondTaken.isEmpty(), "the second player should get nothing");
    assertStored(context, keg, 0L, "the keg should stay empty");
    assertPlayerExperience(context, second, 250L, "the second player's experience should stay");
    context.succeed();
  }

  @GameTest
  public void remainingBalanceRejectsStaleKegPreview(GameTestHelper context) {
    var keg = placeKeg(context, KEG_POS, 500L);
    context.setBlock(KEG_POS.above(), Blocks.EXPERIENCE_BOTTLER);
    Player player = survivalPlayer(context);
    var menu = openBottlerMenu(context, KEG_POS.above(), player);
    prepareBottling(menu, 100);
    menu.setBottlingExperience(100, 400L);

    // The old bottle still fits, but taking it would now leave only 350 XP.
    keg.removeExperience(50);
    var result = menu.getSlot(RESULT_SLOT);
    context.assertTrue(result.safeTake(1, 1, player).isEmpty(), "stale result should be refused");
    assertStored(context, keg, 450L, "stale result should not charge the keg");
    menu.setBottlingExperience(50, 400L);
    context.assertValueEqual(
        BottledExperienceComponent.getExperienceValue(result.safeTake(1, 1, player)),
        50,
        "updated result should use the new surplus");
    assertStored(context, keg, 400L, "the requested balance should remain");
    context.succeed();
  }

  @GameTest
  public void creativeBottlingFromAKegDoesNotDeduct(GameTestHelper context) {
    ExperienceKegBlockEntity keg = placeKeg(context, KEG_POS, 500L);
    context.setBlock(KEG_POS.above(), Blocks.EXPERIENCE_BOTTLER);
    Player player = creativePlayer(context);

    ExperienceBottlerScreenHandler handler =
        openBottlerMenu(context, KEG_POS.above(), player);
    ItemStack taken = bottleExperience(handler, player, 100);

    context.assertValueEqual(
        BottledExperienceComponent.getExperienceValue(taken),
        100,
        "a creative player should still get the bottle");
    context.assertTrue(
        handler.getSlot(RESULT_SLOT).getItem().isEmpty(),
        "a creative take should leave the preview empty until the next broadcast");

    handler.broadcastChanges();

    ItemStack preview = handler.getSlot(RESULT_SLOT).getItem();
    context.assertTrue(preview.is(Items.BOTTLED_EXPERIENCE), "the broadcast should refill the preview");
    context.assertValueEqual(
        BottledExperienceComponent.getExperienceValue(preview),
        100,
        "the refilled preview should keep the selected request");
    context.assertValueEqual(
        handler.getSlot(INPUT_SLOT).getItem().getCount(), 1, "creative bottling should keep the glass");
    assertStored(context, keg, 500L, "creative bottling should not take from the keg");
    assertPlayerExperience(context, player, 0L, "creative bottling should leave the player unchanged");
    context.succeed();
  }

  @GameTest
  public void amountsBeyondIntRangeSurviveBreakingAndPlacing(GameTestHelper context) {
    long stored = 4_294_967_297L;
    placeKeg(context, KEG_POS, stored);
    ServerPlayer breaker = serverPlayer(context, GameType.SURVIVAL);

    breaker.gameMode.destroyBlock(context.absolutePos(KEG_POS));
    ItemStack dropped =
        assertSingleDroppedKeg(context, stored, "the dropped keg should keep every point");
    placeFromHand(context, survivalPlayer(context), dropped.copy(), KEG_POS);

    assertStored(
        context,
        context.getBlockEntity(KEG_POS, ExperienceKegBlockEntity.class),
        stored,
        "placing the keg should restore every point");
    context.succeed();
  }

  @GameTest
  public void bottlerBottlesFromAKegBeyondIntRange(GameTestHelper context) {
    ExperienceKegBlockEntity keg = placeKeg(context, KEG_POS, 4_294_967_297L);
    context.setBlock(KEG_POS.above(), Blocks.EXPERIENCE_BOTTLER);
    Player player = survivalPlayer(context);

    ExperienceBottlerScreenHandler handler =
        openBottlerMenu(context, KEG_POS.above(), player);
    context.assertValueEqual(
        syncedSourceData(handler).getLongOr("TotalExperience", -1L),
        4_294_967_297L,
        "the menu should show the keg's full amount");
    bottleExperience(handler, player, 100);

    assertStored(context, keg, 4_294_967_197L, "bottling should take exactly 100 points");
    context.succeed();
  }

  @GameTest
  public void pickaxeBreakDropsKegKeepingItsExperience(GameTestHelper context) {
    placeKeg(context, KEG_POS, 6_789L);
    ServerPlayer player = serverPlayer(context, GameType.SURVIVAL);
    player.setItemInHand(
        InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE));

    context.assertTrue(
        player.gameMode.destroyBlock(context.absolutePos(KEG_POS)),
        "the keg should break with a pickaxe");

    assertSingleDroppedKeg(context, 6_789L, "the dropped keg should keep its experience");
    context.succeed();
  }

  @GameTest
  public void kegFacingEastReleasesOrbsOnItsEastSide(GameTestHelper context) {
    placeKeg(context, KEG_POS, Direction.EAST, 1000L);
    ServerPlayer player = connectedSneakingPlayer(context);

    useKegThroughServer(context, player, InteractionHand.MAIN_HAND);

    List<ExperienceOrb> orbs = experienceOrbs(context);
    context.assertFalse(orbs.isEmpty(), "the release should create orbs");
    Vec3 centre = context.absoluteVec(Vec3.atCenterOf(KEG_POS));
    for (ExperienceOrb orb : orbs) {
      Vec3 offset = orb.position().subtract(centre);
      context.assertTrue(
          offset.x() > 0.4 && Math.abs(offset.z()) < 0.3,
          "the orbs should appear in front of the east-facing front face");
    }
    context.succeed();
  }

  @GameTest
  public void survivalBreakKeepsTheKegsCustomName(GameTestHelper context) {
    Component name = Component.literal("Named Keg");
    ItemStack named = kegItem(321L);
    named.set(DataComponents.CUSTOM_NAME, name);
    placeFromHand(context, survivalPlayer(context), named, KEG_POS);
    ServerPlayer breaker = serverPlayer(context, GameType.SURVIVAL);

    breaker.gameMode.destroyBlock(context.absolutePos(KEG_POS));

    ItemStack dropped =
        assertSingleDroppedKeg(context, 321L, "the dropped keg should keep its experience");
    context.assertTrue(
        name.equals(dropped.getCustomName()), "the dropped keg should keep its custom name");
    context.succeed();
  }

  @GameTest
  public void survivalBareHandBreakDropsKegKeepingItsExperience(GameTestHelper context) {
    BlockPos emptyPos = KEG_POS.east(2);
    placeKeg(context, KEG_POS, 12_345L);
    ServerPlayer player = serverPlayer(context, GameType.SURVIVAL);

    context.assertTrue(
        player.gameMode.destroyBlock(context.absolutePos(KEG_POS)),
        "the keg should break by hand");

    assertSingleDroppedKeg(context, 12_345L, "the dropped keg should keep its experience");
    context.killAllEntities();

    placeKeg(context, emptyPos, 0L);
    player.gameMode.destroyBlock(context.absolutePos(emptyPos));
    ItemStack empty = assertSingleDroppedKeg(context, 0L, "an empty keg should drop empty");
    context.assertTrue(
        ItemStack.isSameItemSameComponents(empty, new ItemStack(Blocks.EXPERIENCE_KEG)),
        "an empty dropped keg should stack with a crafted one");
    context.succeed();
  }

  @GameTest
  public void explosionDropsKegKeepingItsExperience(GameTestHelper context) {
    // Raised and small, so the blast stays inside the test area.
    BlockPos pos = new BlockPos(3, 4, 3);
    placeKeg(context, pos, 777L);
    Vec3 centre = context.absoluteVec(Vec3.atCenterOf(pos));

    context
        .getLevel()
        .explode(null, centre.x(), centre.y(), centre.z(), 2.0F, Level.ExplosionInteraction.TNT);

    context.assertBlockNotPresent(Blocks.EXPERIENCE_KEG, pos);
    assertSingleDroppedKeg(context, 777L, "the exploded keg should keep its experience");
    context.succeed();
  }

  @GameTest
  public void creativeBreakDropsFilledKegAndNothingForEmptyOne(GameTestHelper context) {
    BlockPos emptyPos = KEG_POS.east(2);
    placeKeg(context, KEG_POS, 4_242L);
    placeKeg(context, emptyPos, 0L);
    ServerPlayer player = serverPlayer(context, GameType.CREATIVE);

    player.gameMode.destroyBlock(context.absolutePos(KEG_POS));
    player.gameMode.destroyBlock(context.absolutePos(emptyPos));

    context.assertBlockNotPresent(Blocks.EXPERIENCE_KEG, KEG_POS);
    context.assertBlockNotPresent(Blocks.EXPERIENCE_KEG, emptyPos);
    assertSingleDroppedKeg(
        context, 4_242L, "only the filled keg should drop, keeping its experience");
    context.succeed();
  }

  @GameTest
  public void placingAKegItemRestoresItsExperience(GameTestHelper context) {
    BlockPos filledPos = new BlockPos(2, 1, 2);
    BlockPos emptyPos = new BlockPos(5, 1, 2);
    Player player = survivalPlayer(context);

    placeFromHand(context, player, kegItem(999L), filledPos);
    placeFromHand(context, player, kegItem(0L), emptyPos);

    ExperienceKegBlockEntity filled =
        context.getBlockEntity(filledPos, ExperienceKegBlockEntity.class);
    assertStored(context, filled, 999L, "a placed filled keg should hold the item's amount");
    ExperienceKegBlockEntity empty =
        context.getBlockEntity(emptyPos, ExperienceKegBlockEntity.class);
    assertStored(context, empty, 0L, "a placed empty keg should hold nothing");
    context.assertFalse(
        empty.collectComponents().has(DataComponentTypes.STORED_EXPERIENCE),
        "an empty keg should not carry the stored experience component");
    context.succeed();
  }

  @GameTest
  public void kegSaveRoundTripKeepsItsExperienceWithoutDuplicateComponent(
      GameTestHelper context) {
    long stored = 123_456_789_012L;
    Player player = survivalPlayer(context);
    placeFromHand(context, player, kegItem(stored), KEG_POS);
    ExperienceKegBlockEntity keg =
        context.getBlockEntity(KEG_POS, ExperienceKegBlockEntity.class);
    ServerLevel level = context.getLevel();

    CompoundTag saved = keg.saveWithoutMetadata(level.registryAccess());

    context.assertValueEqual(
        saved.getLongOr("StoredExperience", -1L), stored, "the saved data should keep the amount");
    context.assertFalse(
        saved.getCompoundOrEmpty("components").contains("experiencebottler:stored_experience"),
        "the amount should not be saved a second time as a component");
    ExperienceKegBlockEntity loaded =
        new ExperienceKegBlockEntity(keg.getBlockPos(), keg.getBlockState());
    loaded.loadWithComponents(
        TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved));
    assertStored(context, loaded, stored, "loading should restore the amount");

    TagValueOutput copied =
        TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
    keg.saveCustomOnly(copied);
    keg.removeComponentsFromTag(copied);
    context.assertFalse(
        copied.buildResult().contains("StoredExperience"),
        "copied block data should leave the amount to the item component");
    context.succeed();
  }

  @GameTest
  public void barrelAndEightIronIngotsCraftOneKeg(GameTestHelper context) {
    MinecraftServer server = context.getLevel().getServer();
    ItemStack iron = new ItemStack(net.minecraft.world.item.Items.IRON_INGOT);
    ItemStack barrel = new ItemStack(net.minecraft.world.item.Items.BARREL);
    CraftingInput input =
        CraftingInput.of(3, 3, List.of(iron, iron, iron, iron, barrel, iron, iron, iron, iron));

    Optional<RecipeHolder<CraftingRecipe>> recipe =
        server.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, context.getLevel());

    context.assertTrue(recipe.isPresent(), "a barrel and eight iron ingots should match a recipe");
    context.assertValueEqual(
        recipe.orElseThrow().id().identifier(),
        Identifier.fromNamespaceAndPath("experiencebottler", "experience_keg"),
        "the matching recipe should be the experience keg recipe");
    ItemStack result = recipe.orElseThrow().value().assemble(input);
    context.assertTrue(
        result.is(Blocks.EXPERIENCE_KEG.asItem()),
        "crafting should produce an experience keg");
    context.assertValueEqual(result.getCount(), 1, "crafting should produce a single keg");
    context.assertValueEqual(
        storedExperienceOf(result), 0L, "a crafted keg should hold no experience");
    context.assertTrue(
        server
                .getAdvancements()
                .get(
                    Identifier.fromNamespaceAndPath(
                        "experiencebottler", "recipes/misc/experience_keg"))
            != null,
        "the advancement that unlocks the recipe should be loaded");
    context.succeed();
  }

  @GameTest
  public void filledKegTooltipShowsStoredExperience(GameTestHelper context) {
    long stored = 1_234_567L;
    Item.TooltipContext tooltipContext = Item.TooltipContext.of(context.getLevel());
    String expected = String.format("%,d", stored);

    List<Component> filledLines =
        kegItem(stored).getTooltipLines(tooltipContext, null, TooltipFlag.NORMAL);
    List<Component> emptyLines =
        kegItem(0L).getTooltipLines(tooltipContext, null, TooltipFlag.NORMAL);

    context.assertTrue(
        filledLines.stream().anyMatch(line -> isStoredExperienceLine(line, expected)),
        "the tooltip should list the stored amount in the bottle tooltip's number format");
    context.assertFalse(
        emptyLines.stream().anyMatch(line -> isStoredExperienceLine(line, null)),
        "an empty keg's tooltip should not list an amount");
    context.succeed();
  }

  private static boolean isStoredExperienceLine(Component line, String expectedAmount) {
    if (!(line.getContents() instanceof TranslatableContents contents)
        || !contents.getKey().equals("item.experiencebottler.experience_keg.tooltip")) {
      return false;
    }
    if (expectedAmount == null) {
      return true;
    }
    Object[] args = contents.getArgs();
    return args.length == 1
        && args[0] instanceof Component amount
        && amount.getString().equals(expectedAmount);
  }

  @GameTest
  public void debitingAfterALevelChangeKeepsTheExactTotal(GameTestHelper context) {
    Player player = serverPlayer(context, GameType.SURVIVAL);
    // Vanilla level changes do not update totalExperience.
    player.giveExperienceLevels(1);
    ExperienceUtil.addExperience(player, -7);
    context.assertValueEqual(player.totalExperience, 0, "empty XP total after a level debit");
    context.assertValueEqual(player.experienceLevel, 0, "level after a level debit");
    context.succeed();
  }

  @Override
  public void invokeTestMethod(GameTestHelper context, Method method)
      throws ReflectiveOperationException {
    context.killAllEntities();
    method.invoke(this, context);
  }
}
