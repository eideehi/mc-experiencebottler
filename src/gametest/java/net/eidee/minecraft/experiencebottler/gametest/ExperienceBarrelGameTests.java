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
import net.eidee.minecraft.experiencebottler.block.ExperienceBarrelBlock;
import net.eidee.minecraft.experiencebottler.block.entity.ExperienceBarrelBlockEntity;
import net.eidee.minecraft.experiencebottler.component.DataComponentTypes;
import net.eidee.minecraft.experiencebottler.component.type.BottledExperienceComponent;
import net.eidee.minecraft.experiencebottler.component.type.StoredExperienceComponent;
import net.eidee.minecraft.experiencebottler.item.Items;
import net.eidee.minecraft.experiencebottler.screen.ExperienceBottlerScreenHandler;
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
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public class ExperienceBarrelGameTests implements CustomTestMethodInvoker {
  private static final BlockPos BARREL_POS = new BlockPos(3, 1, 3);
  private static final Direction BARREL_FACING = Direction.SOUTH;

  /** Where orbs released from the barrel at {@link #BARREL_POS} appear. */
  private static final Vec3 RELEASE_POINT = new Vec3(3.5, 1.4, 4.2);

  private static final int BOTTLE_EXPERIENCE = 250;
  private static final int HIDDEN_SOURCE_SLOT = 2;
  private static final int INPUT_SLOT = 0;
  private static final int RESULT_SLOT = 1;

  private static ExperienceBarrelBlockEntity placeBarrel(
      GameTestHelper context, BlockPos pos, long storedExperience) {
    return placeBarrel(context, pos, BARREL_FACING, storedExperience);
  }

  private static ExperienceBarrelBlockEntity placeBarrel(
      GameTestHelper context, BlockPos pos, Direction facing, long storedExperience) {
    context.setBlock(
        pos,
        Blocks.EXPERIENCE_BARREL
            .defaultBlockState()
            .setValue(ExperienceBarrelBlock.FACING, facing));
    ExperienceBarrelBlockEntity barrel =
        context.getBlockEntity(pos, ExperienceBarrelBlockEntity.class);
    context.assertTrue(
        barrel.addExperience(storedExperience), "the barrel should accept its initial experience");
    return barrel;
  }

  private static void assertStored(
      GameTestHelper context, ExperienceBarrelBlockEntity barrel, long expected, String message) {
    context.assertValueEqual(barrel.getStoredExperience(), expected, message);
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

  private static ItemStack barrelItem(long storedExperience) {
    ItemStack stack = new ItemStack(Blocks.EXPERIENCE_BARREL);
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

  /** Right-clicks the barrel the way the server handles a player's click, callbacks included. */
  private static InteractionResult useBarrelThroughServer(
      GameTestHelper context, ServerPlayer player, InteractionHand hand) {
    return useBlockThroughServer(context, player, hand, BARREL_POS);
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

  private static List<ItemStack> droppedBarrels(GameTestHelper context) {
    List<ItemStack> stacks = new ArrayList<>();
    for (ItemEntity entity :
        context
            .getLevel()
            .getEntitiesOfClass(ItemEntity.class, context.getBounds(), Entity::isAlive)) {
      if (entity.getItem().is(Blocks.EXPERIENCE_BARREL.asItem())) {
        stacks.add(entity.getItem());
      }
    }
    return stacks;
  }

  private static ItemStack assertSingleDroppedBarrel(
      GameTestHelper context, long expected, String message) {
    List<ItemStack> stacks = droppedBarrels(context);
    context.assertValueEqual(stacks.size(), 1, "exactly one barrel item should drop");
    ItemStack dropped = stacks.getFirst();
    context.assertValueEqual(dropped.getCount(), 1, "the dropped stack should be a single barrel");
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
  public void emptyHandStoresExperienceAboveLevelStart(GameTestHelper context) {
    ExperienceBarrelBlockEntity barrel = placeBarrel(context, BARREL_POS, 100L);
    Player player = survivalPlayer(context);
    // 60 points: level 5 (55 points) plus 5 points of progress.
    ExperienceUtil.addExperience(player, 60);

    context.useBlock(BARREL_POS, player);

    assertStored(context, barrel, 105L, "the barrel should gain the points above the level start");
    assertPlayerExperience(context, player, 55L, "the player should keep the level start total");
    context.assertValueEqual(player.experienceLevel, 5, "the player should stay at level 5");
    context.assertValueEqual(
        player.experienceProgress, 0.0F, "the player's level progress should be emptied");
    context.succeed();
  }

  @GameTest
  public void emptyHandAtLevelStartStoresTheWholePreviousLevel(GameTestHelper context) {
    ExperienceBarrelBlockEntity barrel = placeBarrel(context, BARREL_POS, 100L);
    Player player = survivalPlayer(context);
    // Exactly level 5; level 4 costs 15 points.
    ExperienceUtil.addExperience(player, 55);

    context.useBlock(BARREL_POS, player);

    assertStored(context, barrel, 115L, "the barrel should gain the cost of the previous level");
    assertPlayerExperience(context, player, 40L, "the player should drop to the level 4 total");
    context.assertValueEqual(player.experienceLevel, 4, "the player should end at level 4");
    context.assertValueEqual(
        player.experienceProgress, 0.0F, "the player should be at the start of level 4");
    context.succeed();
  }

  @GameTest
  public void emptyHandWithoutExperienceStoresNothing(GameTestHelper context) {
    ExperienceBarrelBlockEntity barrel = placeBarrel(context, BARREL_POS, 100L);
    Player player = survivalPlayer(context);

    context.useBlock(BARREL_POS, player);

    assertStored(context, barrel, 100L, "a player without experience should store nothing");
    assertPlayerExperience(context, player, 0L, "the player should still have no experience");
    context.succeed();
  }

  @GameTest
  public void storingIsRefusedWhenTheBarrelCannotHoldIt(GameTestHelper context) {
    // Room for 4 more points, but the player would store 5.
    ExperienceBarrelBlockEntity barrel = placeBarrel(context, BARREL_POS, Long.MAX_VALUE - 4L);
    Player player = survivalPlayer(context);
    ExperienceUtil.addExperience(player, 60);

    context.useBlock(BARREL_POS, player);

    assertStored(
        context, barrel, Long.MAX_VALUE - 4L, "a full barrel should not take any experience");
    assertPlayerExperience(context, player, 60L, "the player should keep all their experience");
    context.succeed();
  }

  @GameTest
  public void pouringOneBottleInSurvivalReturnsAGlassBottle(GameTestHelper context) {
    ExperienceBarrelBlockEntity barrel = placeBarrel(context, BARREL_POS, 100L);
    Player player = survivalPlayer(context);
    player.setItemInHand(InteractionHand.MAIN_HAND, bottle(BOTTLE_EXPERIENCE, 2));

    context.useBlock(BARREL_POS, player);

    assertStored(
        context, barrel, 100L + BOTTLE_EXPERIENCE, "the barrel should gain the bottle's value");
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
    ExperienceBarrelBlockEntity barrel = placeBarrel(context, BARREL_POS, 100L);
    Player player = creativePlayer(context);
    player.setItemInHand(InteractionHand.MAIN_HAND, bottle(BOTTLE_EXPERIENCE, 1));

    context.useBlock(BARREL_POS, player);

    assertStored(
        context, barrel, 100L + BOTTLE_EXPERIENCE, "the barrel should gain the bottle's value");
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
  public void pouringIsRefusedWhenTheBarrelCannotHoldTheBottle(GameTestHelper context) {
    long stored = Long.MAX_VALUE - (BOTTLE_EXPERIENCE - 1);
    ExperienceBarrelBlockEntity barrel = placeBarrel(context, BARREL_POS, stored);
    Player player = survivalPlayer(context);
    player.setItemInHand(InteractionHand.MAIN_HAND, bottle(BOTTLE_EXPERIENCE, 2));

    context.useBlock(BARREL_POS, player);

    assertStored(context, barrel, stored, "a full barrel should not take the bottle");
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
  public void plainRightClickWithABottlerPlacesItAndLeavesTheBarrelAlone(GameTestHelper context) {
    ExperienceBarrelBlockEntity barrel = placeBarrel(context, BARREL_POS, 100L);
    Player player = survivalPlayer(context);
    ExperienceUtil.addExperience(player, 60);
    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Blocks.EXPERIENCE_BOTTLER));

    // The helper clicks the north face of the barrel.
    context.useBlock(BARREL_POS, player);

    context.assertBlockPresent(Blocks.EXPERIENCE_BOTTLER, BARREL_POS.north());
    assertStored(context, barrel, 100L, "placing a block should not change the barrel");
    assertPlayerExperience(context, player, 60L, "placing a block should not store experience");
    context.succeed();
  }

  @GameTest
  public void sneakingClickReleasesExperienceNeededForNextLevelInFrontOfBarrel(
      GameTestHelper context) {
    ExperienceBarrelBlockEntity barrel = placeBarrel(context, BARREL_POS, 1000L);
    ServerPlayer player = connectedSneakingPlayer(context);
    // 60 points: level 5 plus 5 of 17 points, so 12 points are needed for level 6.
    ExperienceUtil.addExperience(player, 60);
    long before = orbExperience(context);

    InteractionResult result = useBarrelThroughServer(context, player, InteractionHand.MAIN_HAND);

    context.assertTrue(result.consumesAction(), "the sneaking click should be consumed");
    context.assertValueEqual(
        orbExperience(context) - before, 12L, "the orbs should carry exactly the needed amount");
    assertStored(context, barrel, 988L, "the barrel should lose exactly the released amount");
    assertPlayerExperience(context, player, 60L, "releasing should not change the player");
    List<ExperienceOrb> orbs = experienceOrbs(context);
    context.assertFalse(orbs.isEmpty(), "the release should create orbs");
    Vec3 releasePoint = context.absoluteVec(RELEASE_POINT);
    for (ExperienceOrb orb : orbs) {
      context.assertTrue(
          orb.position().distanceTo(releasePoint) < 0.3,
          "the orbs should appear in front of the barrel's front face");
    }
    context.succeed();
  }

  @GameTest
  public void sneakingClickWithItemsInBothHandsReleasesOnce(GameTestHelper context) {
    ExperienceBarrelBlockEntity barrel = placeBarrel(context, BARREL_POS, 1000L);
    ServerPlayer player = connectedSneakingPlayer(context);
    ExperienceUtil.addExperience(player, 60);
    ItemStack pickaxe = new ItemStack(net.minecraft.world.item.Items.DIAMOND_PICKAXE);
    pickaxe.setDamageValue(100);
    player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe);
    player.setItemInHand(
        InteractionHand.OFF_HAND, new ItemStack(net.minecraft.world.item.Items.SHIELD));
    long before = orbExperience(context);

    InteractionResult result = useBarrelThroughServer(context, player, InteractionHand.MAIN_HAND);
    // The off hand never releases, even if its interaction were also handled.
    useBarrelThroughServer(context, player, InteractionHand.OFF_HAND);

    context.assertTrue(result.consumesAction(), "the sneaking click should be consumed");
    context.assertValueEqual(
        orbExperience(context) - before, 12L, "exactly one release should happen");
    assertStored(context, barrel, 988L, "the barrel should lose exactly one release");
    context.assertValueEqual(
        player.getItemInHand(InteractionHand.MAIN_HAND).getDamageValue(),
        100,
        "the held item should stay in the main hand untouched");
    context.succeed();
  }

  @GameTest
  public void sneakingClickEmptiesBarrelHoldingLessThanNeeded(GameTestHelper context) {
    ExperienceBarrelBlockEntity barrel = placeBarrel(context, BARREL_POS, 5L);
    ServerPlayer player = connectedSneakingPlayer(context);
    // A player without experience needs 7 points for level 1.
    long before = orbExperience(context);

    useBarrelThroughServer(context, player, InteractionHand.MAIN_HAND);

    context.assertValueEqual(
        orbExperience(context) - before, 5L, "the orbs should carry everything the barrel held");
    assertStored(context, barrel, 0L, "the barrel should be empty");
    context.succeed();
  }

  @GameTest
  public void releasedOrbsRaiseThePlayerToTheNextLevel(GameTestHelper context) {
    ExperienceBarrelBlockEntity barrel = placeBarrel(context, BARREL_POS, 1000L);
    ServerPlayer player = connectedSneakingPlayer(context);
    // Level 6 with no progress, so 19 points are needed for level 7.
    ExperienceUtil.addExperience(player, 72);

    useBarrelThroughServer(context, player, InteractionHand.MAIN_HAND);
    pickUpAllOrbs(context, player);

    context.assertValueEqual(player.experienceLevel, 7, "the released orbs should reach level 7");
    assertPlayerExperience(context, player, 91L, "the player should hold the level 7 total");
    assertStored(context, barrel, 981L, "the barrel should lose exactly the released amount");
    context.succeed();
  }

  @GameTest
  public void releaseFromAFullBarThatDidNotLevelUpReleasesOnePoint(GameTestHelper context) {
    ExperienceBarrelBlockEntity barrel = placeBarrel(context, BARREL_POS, 1000L);
    ServerPlayer player = connectedSneakingPlayer(context);
    player.experienceLevel = 6;
    player.experienceProgress = Float.intBitsToFloat(0x3f7fffff);
    long before = orbExperience(context);

    useBarrelThroughServer(context, player, InteractionHand.MAIN_HAND);

    context.assertValueEqual(
        orbExperience(context) - before, 1L, "a full bar that did not level up needs one point");
    assertStored(context, barrel, 999L, "the barrel should lose exactly one point");
    pickUpAllOrbs(context, player);
    context.assertValueEqual(player.experienceLevel, 7, "the released point should level up");
    context.succeed();
  }

  @GameTest
  public void releaseFromVanillaAccumulatedProgressStillLevelsUp(GameTestHelper context) {
    ExperienceBarrelBlockEntity barrel = placeBarrel(context, BARREL_POS, 1000L);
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

    useBarrelThroughServer(context, player, InteractionHand.MAIN_HAND);

    context.assertValueEqual(
        orbExperience(context) - before, 7L, "the orbs should carry what vanilla needs");
    assertStored(context, barrel, 993L, "the barrel should lose exactly the released amount");
    pickUpAllOrbs(context, player);
    context.assertValueEqual(player.experienceLevel, 7, "the released orbs should level up");
    context.succeed();
  }

  @GameTest
  public void releaseCreatesOneOrbCarryingTheWholeAmount(GameTestHelper context) {
    ExperienceBarrelBlockEntity barrel = placeBarrel(context, BARREL_POS, 1000L);
    ServerPlayer player = connectedSneakingPlayer(context);
    // Level 30 with no progress, so 112 points are needed for level 31.
    ExperienceUtil.addExperience(player, ExperienceUtil.TOTAL_EXP_LV_30);
    int orbCountBefore = experienceOrbs(context).size();
    long before = orbExperience(context);

    useBarrelThroughServer(context, player, InteractionHand.MAIN_HAND);

    List<ExperienceOrb> orbs = experienceOrbs(context);
    context.assertValueEqual(orbs.size() - orbCountBefore, 1, "exactly one orb should be created");
    context.assertValueEqual(orbs.getFirst().getValue(), 112, "the orb should carry the amount");
    context.assertValueEqual(
        orbExperience(context) - before, 112L, "the orb should carry exactly the needed amount");
    assertStored(context, barrel, 888L, "the barrel should lose exactly the released amount");
    context.succeed();
  }

  @GameTest
  public void releaseAboveTheLargestOrbValueSplitsIntoExactOrbs(GameTestHelper context) {
    ExperienceBarrelBlockEntity barrel = placeBarrel(context, BARREL_POS, 10_000L);
    ServerPlayer player = connectedSneakingPlayer(context);
    // Level 600 costs 9 * 600 - 158 = 5242 points, more than two of the largest orbs carry.
    player.experienceLevel = 600;
    player.experienceProgress = 0.0F;
    long before = orbExperience(context);

    useBarrelThroughServer(context, player, InteractionHand.MAIN_HAND);

    List<Integer> values = new ArrayList<>();
    for (ExperienceOrb orb : experienceOrbs(context)) {
      values.add(orb.getValue());
    }
    values.sort(Integer::compareTo);
    context.assertValueEqual(
        values, List.of(288, 2477, 2477), "the amount should split into the largest orbs");
    context.assertValueEqual(
        orbExperience(context) - before, 5242L, "the orbs should carry the whole cost");
    assertStored(context, barrel, 4758L, "the barrel should lose exactly the released amount");
    context.succeed();
  }

  @GameTest
  public void sneakingClickAtTheHighestLevelReleasesNothing(GameTestHelper context) {
    ExperienceBarrelBlockEntity barrel = placeBarrel(context, BARREL_POS, 100L);
    ServerPlayer player = connectedSneakingPlayer(context);
    player.experienceLevel = 21863;
    player.experienceProgress = 0.0F;
    long before = orbExperience(context);

    InteractionResult result = useBarrelThroughServer(context, player, InteractionHand.MAIN_HAND);

    context.assertTrue(result.consumesAction(), "the sneaking click should still be consumed");
    context.assertValueEqual(orbExperience(context) - before, 0L, "no orbs should be released");
    assertStored(context, barrel, 100L, "the barrel should keep everything");
    context.succeed();
  }

  @GameTest
  public void spectatorSneakingClickReleasesNothing(GameTestHelper context) {
    ExperienceBarrelBlockEntity barrel = placeBarrel(context, BARREL_POS, 100L);
    ServerPlayer player = serverPlayer(context, GameType.SPECTATOR);
    player.setShiftKeyDown(true);
    long before = orbExperience(context);

    useBarrelThroughServer(context, player, InteractionHand.MAIN_HAND);

    context.assertValueEqual(orbExperience(context) - before, 0L, "no orbs should be released");
    assertStored(context, barrel, 100L, "a spectator should not take experience from a barrel");
    context.succeed();
  }

  @GameTest
  public void bottlerOnTopOfBarrelBottlesTheBarrelsExperience(GameTestHelper context) {
    ExperienceBarrelBlockEntity barrel = placeBarrel(context, BARREL_POS, 500L);
    context.setBlock(BARREL_POS.above(), Blocks.EXPERIENCE_BOTTLER);
    Player player = survivalPlayer(context);
    ExperienceUtil.addExperience(player, 250);

    ExperienceBottlerScreenHandler handler =
        openBottlerMenu(context, BARREL_POS.above(), player);

    CompoundTag synced = syncedSourceData(handler);
    context.assertValueEqual(
        synced.getStringOr("SourceName", ""),
        Blocks.EXPERIENCE_BARREL.getName().getString(),
        "the menu should name the barrel as its source");
    context.assertValueEqual(
        synced.getLongOr("TotalExperience", -1L),
        500L,
        "the menu should show the barrel's experience");
    ItemStack taken = bottleExperience(handler, player, 100);
    context.assertValueEqual(
        BottledExperienceComponent.getExperienceValue(taken),
        100,
        "the bottle should hold the requested experience");
    assertStored(context, barrel, 400L, "bottling should take the experience from the barrel");
    assertPlayerExperience(context, player, 250L, "bottling should leave the player unchanged");
    context.succeed();
  }

  @GameTest
  public void bottlerWithoutBarrelBelowBottlesThePlayersExperience(GameTestHelper context) {
    // Another block entity below must not count as a barrel.
    context.setBlock(BARREL_POS, net.minecraft.world.level.block.Blocks.BARREL);
    context.setBlock(BARREL_POS.above(), Blocks.EXPERIENCE_BOTTLER);
    Player player = survivalPlayer(context);
    ExperienceUtil.addExperience(player, 250);

    ExperienceBottlerScreenHandler handler =
        openBottlerMenu(context, BARREL_POS.above(), player);

    context.assertValueEqual(
        syncedSourceData(handler).getStringOr("SourceName", ""),
        Component.translatable("gui.experiencebottler.label.experience_source.player").getString(),
        "the menu should name the player as its source");
    bottleExperience(handler, player, 100);
    assertPlayerExperience(context, player, 150L, "bottling should take the player's experience");
    context.succeed();
  }

  @GameTest
  public void removingTheBarrelClosesTheBottlerMenuOnTop(GameTestHelper context) {
    placeBarrel(context, BARREL_POS, 500L);
    context.setBlock(BARREL_POS.above(), Blocks.EXPERIENCE_BOTTLER);
    Player player = survivalPlayer(context);

    ExperienceBottlerScreenHandler handler =
        openBottlerMenu(context, BARREL_POS.above(), player);
    context.assertTrue(handler.stillValid(player), "the menu should be valid with the barrel");

    context.destroyBlock(BARREL_POS);

    context.assertFalse(
        handler.stillValid(player), "the menu should close once the barrel is removed");
    context.succeed();
  }

  @GameTest
  public void emptyHandClickThroughServerStoresExperience(GameTestHelper context) {
    ExperienceBarrelBlockEntity barrel = placeBarrel(context, BARREL_POS, 100L);
    ServerPlayer player = connectedPlayer(context);
    ExperienceUtil.addExperience(player, 60);

    InteractionResult result = useBarrelThroughServer(context, player, InteractionHand.MAIN_HAND);

    context.assertTrue(result.consumesAction(), "storing should consume the click");
    assertStored(context, barrel, 105L, "the barrel should gain the points above the level start");
    assertPlayerExperience(context, player, 55L, "the player should keep the level start total");
    context.assertValueEqual(player.experienceLevel, 5, "the player should stay at level 5");
    context.succeed();
  }

  @GameTest
  public void clickThroughServerWithABottlerPlacesItOnTopOfTheBarrel(GameTestHelper context) {
    ExperienceBarrelBlockEntity barrel = placeBarrel(context, BARREL_POS, 100L);
    ServerPlayer player = connectedPlayer(context);
    ExperienceUtil.addExperience(player, 60);
    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Blocks.EXPERIENCE_BOTTLER));

    useBarrelThroughServer(context, player, InteractionHand.MAIN_HAND);

    context.assertBlockPresent(Blocks.EXPERIENCE_BOTTLER, BARREL_POS.above());
    assertStored(context, barrel, 100L, "placing a block should not change the barrel");
    assertPlayerExperience(context, player, 60L, "placing a block should not store experience");
    ExperienceBottlerScreenHandler handler =
        openBottlerMenu(context, BARREL_POS.above(), survivalPlayer(context));
    context.assertValueEqual(
        syncedSourceData(handler).getStringOr("SourceName", ""),
        Blocks.EXPERIENCE_BARREL.getName().getString(),
        "the placed bottler should use the barrel below as its source");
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
          "a sneaking click on a block other than the experience barrel should pass");
    }
    context.succeed();
  }

  @GameTest
  public void twoBottlerMenusCannotTakeMoreThanTheBarrelHolds(GameTestHelper context) {
    ExperienceBarrelBlockEntity barrel = placeBarrel(context, BARREL_POS, 100L);
    context.setBlock(BARREL_POS.above(), Blocks.EXPERIENCE_BOTTLER);
    Player first = survivalPlayer(context);
    Player second = survivalPlayer(context);
    ExperienceUtil.addExperience(second, 250);
    ExperienceBottlerScreenHandler firstHandler =
        openBottlerMenu(context, BARREL_POS.above(), first);
    ExperienceBottlerScreenHandler secondHandler =
        openBottlerMenu(context, BARREL_POS.above(), second);
    prepareBottling(firstHandler, 100);
    prepareBottling(secondHandler, 100);

    ItemStack firstTaken = firstHandler.getSlot(RESULT_SLOT).safeTake(1, 1, first);

    context.assertValueEqual(
        BottledExperienceComponent.getExperienceValue(firstTaken),
        100,
        "the first player should get the barrel's experience");
    assertStored(context, barrel, 0L, "the barrel should be empty after the first bottle");
    context.assertFalse(
        secondHandler.getSlot(RESULT_SLOT).mayPickup(second),
        "the second player should not be able to take a bottle the barrel cannot fill");
    ItemStack secondTaken = secondHandler.getSlot(RESULT_SLOT).safeTake(1, 1, second);
    context.assertTrue(secondTaken.isEmpty(), "the second player should get nothing");
    assertStored(context, barrel, 0L, "the barrel should stay empty");
    assertPlayerExperience(context, second, 250L, "the second player's experience should stay");
    context.succeed();
  }

  @GameTest
  public void creativeBottlingFromABarrelDoesNotDeduct(GameTestHelper context) {
    ExperienceBarrelBlockEntity barrel = placeBarrel(context, BARREL_POS, 500L);
    context.setBlock(BARREL_POS.above(), Blocks.EXPERIENCE_BOTTLER);
    Player player = creativePlayer(context);

    ExperienceBottlerScreenHandler handler =
        openBottlerMenu(context, BARREL_POS.above(), player);
    ItemStack taken = bottleExperience(handler, player, 100);

    context.assertValueEqual(
        BottledExperienceComponent.getExperienceValue(taken),
        100,
        "a creative player should still get the bottle");
    assertStored(context, barrel, 500L, "creative bottling should not take from the barrel");
    context.succeed();
  }

  @GameTest
  public void amountsBeyondIntRangeSurviveBreakingAndPlacing(GameTestHelper context) {
    long stored = 4_294_967_297L;
    placeBarrel(context, BARREL_POS, stored);
    ServerPlayer breaker = serverPlayer(context, GameType.SURVIVAL);

    breaker.gameMode.destroyBlock(context.absolutePos(BARREL_POS));
    ItemStack dropped =
        assertSingleDroppedBarrel(context, stored, "the dropped barrel should keep every point");
    placeFromHand(context, survivalPlayer(context), dropped.copy(), BARREL_POS);

    assertStored(
        context,
        context.getBlockEntity(BARREL_POS, ExperienceBarrelBlockEntity.class),
        stored,
        "placing the barrel should restore every point");
    context.succeed();
  }

  @GameTest
  public void bottlerBottlesFromABarrelBeyondIntRange(GameTestHelper context) {
    ExperienceBarrelBlockEntity barrel = placeBarrel(context, BARREL_POS, 4_294_967_297L);
    context.setBlock(BARREL_POS.above(), Blocks.EXPERIENCE_BOTTLER);
    Player player = survivalPlayer(context);

    ExperienceBottlerScreenHandler handler =
        openBottlerMenu(context, BARREL_POS.above(), player);
    context.assertValueEqual(
        syncedSourceData(handler).getLongOr("TotalExperience", -1L),
        4_294_967_297L,
        "the menu should show the barrel's full amount");
    bottleExperience(handler, player, 100);

    assertStored(context, barrel, 4_294_967_197L, "bottling should take exactly 100 points");
    context.succeed();
  }

  @GameTest
  public void pickaxeBreakDropsBarrelKeepingItsExperience(GameTestHelper context) {
    placeBarrel(context, BARREL_POS, 6_789L);
    ServerPlayer player = serverPlayer(context, GameType.SURVIVAL);
    player.setItemInHand(
        InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE));

    context.assertTrue(
        player.gameMode.destroyBlock(context.absolutePos(BARREL_POS)),
        "the barrel should break with a pickaxe");

    assertSingleDroppedBarrel(context, 6_789L, "the dropped barrel should keep its experience");
    context.succeed();
  }

  @GameTest
  public void barrelFacingEastReleasesOrbsOnItsEastSide(GameTestHelper context) {
    placeBarrel(context, BARREL_POS, Direction.EAST, 1000L);
    ServerPlayer player = connectedSneakingPlayer(context);

    useBarrelThroughServer(context, player, InteractionHand.MAIN_HAND);

    List<ExperienceOrb> orbs = experienceOrbs(context);
    context.assertFalse(orbs.isEmpty(), "the release should create orbs");
    Vec3 centre = context.absoluteVec(Vec3.atCenterOf(BARREL_POS));
    for (ExperienceOrb orb : orbs) {
      Vec3 offset = orb.position().subtract(centre);
      context.assertTrue(
          offset.x() > 0.4 && Math.abs(offset.z()) < 0.3,
          "the orbs should appear in front of the east-facing front face");
    }
    context.succeed();
  }

  @GameTest
  public void survivalBreakKeepsTheBarrelsCustomName(GameTestHelper context) {
    Component name = Component.literal("Named Barrel");
    ItemStack named = barrelItem(321L);
    named.set(DataComponents.CUSTOM_NAME, name);
    placeFromHand(context, survivalPlayer(context), named, BARREL_POS);
    ServerPlayer breaker = serverPlayer(context, GameType.SURVIVAL);

    breaker.gameMode.destroyBlock(context.absolutePos(BARREL_POS));

    ItemStack dropped =
        assertSingleDroppedBarrel(context, 321L, "the dropped barrel should keep its experience");
    context.assertTrue(
        name.equals(dropped.getCustomName()), "the dropped barrel should keep its custom name");
    context.succeed();
  }

  @GameTest
  public void survivalBareHandBreakDropsBarrelKeepingItsExperience(GameTestHelper context) {
    BlockPos emptyPos = BARREL_POS.east(2);
    placeBarrel(context, BARREL_POS, 12_345L);
    ServerPlayer player = serverPlayer(context, GameType.SURVIVAL);

    context.assertTrue(
        player.gameMode.destroyBlock(context.absolutePos(BARREL_POS)),
        "the barrel should break by hand");

    assertSingleDroppedBarrel(context, 12_345L, "the dropped barrel should keep its experience");
    context.killAllEntities();

    placeBarrel(context, emptyPos, 0L);
    player.gameMode.destroyBlock(context.absolutePos(emptyPos));
    ItemStack empty = assertSingleDroppedBarrel(context, 0L, "an empty barrel should drop empty");
    context.assertTrue(
        ItemStack.isSameItemSameComponents(empty, new ItemStack(Blocks.EXPERIENCE_BARREL)),
        "an empty dropped barrel should stack with a crafted one");
    context.succeed();
  }

  @GameTest
  public void explosionDropsBarrelKeepingItsExperience(GameTestHelper context) {
    // Raised and small, so the blast stays inside the test area.
    BlockPos pos = new BlockPos(3, 4, 3);
    placeBarrel(context, pos, 777L);
    Vec3 centre = context.absoluteVec(Vec3.atCenterOf(pos));

    context
        .getLevel()
        .explode(null, centre.x(), centre.y(), centre.z(), 2.0F, Level.ExplosionInteraction.TNT);

    context.assertBlockNotPresent(Blocks.EXPERIENCE_BARREL, pos);
    assertSingleDroppedBarrel(context, 777L, "the exploded barrel should keep its experience");
    context.succeed();
  }

  @GameTest
  public void creativeBreakDropsFilledBarrelAndNothingForEmptyOne(GameTestHelper context) {
    BlockPos emptyPos = BARREL_POS.east(2);
    placeBarrel(context, BARREL_POS, 4_242L);
    placeBarrel(context, emptyPos, 0L);
    ServerPlayer player = serverPlayer(context, GameType.CREATIVE);

    player.gameMode.destroyBlock(context.absolutePos(BARREL_POS));
    player.gameMode.destroyBlock(context.absolutePos(emptyPos));

    context.assertBlockNotPresent(Blocks.EXPERIENCE_BARREL, BARREL_POS);
    context.assertBlockNotPresent(Blocks.EXPERIENCE_BARREL, emptyPos);
    assertSingleDroppedBarrel(
        context, 4_242L, "only the filled barrel should drop, keeping its experience");
    context.succeed();
  }

  @GameTest
  public void placingABarrelItemRestoresItsExperience(GameTestHelper context) {
    BlockPos filledPos = new BlockPos(2, 1, 2);
    BlockPos emptyPos = new BlockPos(5, 1, 2);
    Player player = survivalPlayer(context);

    placeFromHand(context, player, barrelItem(999L), filledPos);
    placeFromHand(context, player, barrelItem(0L), emptyPos);

    ExperienceBarrelBlockEntity filled =
        context.getBlockEntity(filledPos, ExperienceBarrelBlockEntity.class);
    assertStored(context, filled, 999L, "a placed filled barrel should hold the item's amount");
    ExperienceBarrelBlockEntity empty =
        context.getBlockEntity(emptyPos, ExperienceBarrelBlockEntity.class);
    assertStored(context, empty, 0L, "a placed empty barrel should hold nothing");
    context.assertFalse(
        empty.collectComponents().has(DataComponentTypes.STORED_EXPERIENCE),
        "an empty barrel should not carry the stored experience component");
    context.succeed();
  }

  @GameTest
  public void barrelSaveRoundTripKeepsItsExperienceWithoutDuplicateComponent(
      GameTestHelper context) {
    long stored = 123_456_789_012L;
    Player player = survivalPlayer(context);
    placeFromHand(context, player, barrelItem(stored), BARREL_POS);
    ExperienceBarrelBlockEntity barrel =
        context.getBlockEntity(BARREL_POS, ExperienceBarrelBlockEntity.class);
    ServerLevel level = context.getLevel();

    CompoundTag saved = barrel.saveWithoutMetadata(level.registryAccess());

    context.assertValueEqual(
        saved.getLongOr("StoredExperience", -1L), stored, "the saved data should keep the amount");
    context.assertFalse(
        saved.getCompoundOrEmpty("components").contains("experiencebottler:stored_experience"),
        "the amount should not be saved a second time as a component");
    ExperienceBarrelBlockEntity loaded =
        new ExperienceBarrelBlockEntity(barrel.getBlockPos(), barrel.getBlockState());
    loaded.loadWithComponents(
        TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved));
    assertStored(context, loaded, stored, "loading should restore the amount");

    TagValueOutput copied =
        TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
    barrel.saveCustomOnly(copied);
    barrel.removeComponentsFromTag(copied);
    context.assertFalse(
        copied.buildResult().contains("StoredExperience"),
        "copied block data should leave the amount to the item component");
    context.succeed();
  }

  @GameTest
  public void barrelAndEightIronIngotsCraftOneBarrel(GameTestHelper context) {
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
        Identifier.fromNamespaceAndPath("experiencebottler", "experience_barrel"),
        "the matching recipe should be the experience barrel recipe");
    ItemStack result = recipe.orElseThrow().value().assemble(input);
    context.assertTrue(
        result.is(Blocks.EXPERIENCE_BARREL.asItem()),
        "crafting should produce an experience barrel");
    context.assertValueEqual(result.getCount(), 1, "crafting should produce a single barrel");
    context.assertValueEqual(
        storedExperienceOf(result), 0L, "a crafted barrel should hold no experience");
    context.assertTrue(
        server
                .getAdvancements()
                .get(
                    Identifier.fromNamespaceAndPath(
                        "experiencebottler", "recipes/misc/experience_barrel"))
            != null,
        "the advancement that unlocks the recipe should be loaded");
    context.succeed();
  }

  @GameTest
  public void filledBarrelTooltipShowsStoredExperience(GameTestHelper context) {
    long stored = 1_234_567L;
    Item.TooltipContext tooltipContext = Item.TooltipContext.of(context.getLevel());
    String expected = String.format("%,d", stored);

    List<Component> filledLines =
        barrelItem(stored).getTooltipLines(tooltipContext, null, TooltipFlag.NORMAL);
    List<Component> emptyLines =
        barrelItem(0L).getTooltipLines(tooltipContext, null, TooltipFlag.NORMAL);

    context.assertTrue(
        filledLines.stream().anyMatch(line -> isStoredExperienceLine(line, expected)),
        "the tooltip should list the stored amount in the bottle tooltip's number format");
    context.assertFalse(
        emptyLines.stream().anyMatch(line -> isStoredExperienceLine(line, null)),
        "an empty barrel's tooltip should not list an amount");
    context.succeed();
  }

  private static boolean isStoredExperienceLine(Component line, String expectedAmount) {
    if (!(line.getContents() instanceof TranslatableContents contents)
        || !contents.getKey().equals("item.experiencebottler.experience_barrel.tooltip")) {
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

  @Override
  public void invokeTestMethod(GameTestHelper context, Method method)
      throws ReflectiveOperationException {
    context.killAllEntities();
    method.invoke(this, context);
  }
}
