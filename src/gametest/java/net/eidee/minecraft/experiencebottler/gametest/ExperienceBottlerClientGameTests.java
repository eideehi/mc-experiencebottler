package net.eidee.minecraft.experiencebottler.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.Comparator;
import java.util.Properties;
import java.util.function.Function;
import java.util.function.Predicate;
import net.eidee.minecraft.experiencebottler.block.entity.ExperienceKegBlockEntity;
import net.eidee.minecraft.experiencebottler.client.gui.screen.ExperienceBottlerScreen;
import net.eidee.minecraft.experiencebottler.client.gui.widget.ExperienceInput;
import net.eidee.minecraft.experiencebottler.client.gui.widget.ExperienceType;
import net.eidee.minecraft.experiencebottler.client.gui.widget.ExperienceTypeToggleButton;
import net.eidee.minecraft.experiencebottler.component.type.BottledExperienceComponent;
import net.eidee.minecraft.experiencebottler.screen.ExperienceBottlerScreenHandler;
import net.eidee.minecraft.experiencebottler.util.ExperienceUtil;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.HttpUtil;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

public class ExperienceBottlerClientGameTests implements FabricClientGameTest {
  private static final int TIMEOUT = 200;
  private static final int INPUT_SLOT = 0;
  private static final int RESULT_SLOT = 1;
  private static final int FIRST_HOTBAR_SLOT = 30;
  private static final int GLASS_HOTBAR_SLOT = 1;
  private static final int SOURCE_FIELD = 0;
  private static final int BOTTLING_FIELD = 1;
  private static final int REMAINING_FIELD = 2;
  private static final int PLAYER_XP = 73;
  private static final int PLAYER_REMAINING_XP = 57;
  private static final int TWO_LEVELS_IN_POINTS = 16;
  private static final long KEG_XP = Long.MAX_VALUE;
  private static final long KEG_REMAINING_XP = KEG_XP - 201;
  private static final BlockPos BOTTLER_POS = new BlockPos(0, 64, 2);
  private static final BlockPos KEG_POS = BOTTLER_POS.above();

  @Override
  public void runTest(ClientGameTestContext context) {
    var serverProperties = new Properties();
    serverProperties.setProperty("server-ip", "127.0.0.1");
    serverProperties.setProperty("server-port", Integer.toString(HttpUtil.getAvailablePort()));
    try (var server = context.worldBuilder().createServer(serverProperties);
        var connection = server.connect()) {
      server.runCommand("fill -1 63 -1 1 63 2 minecraft:stone");
      server.runCommand("tp @a 0.5 64 0.5");
      server.runCommand("gamemode survival @a");
      server.runCommand("experience add @a " + PLAYER_XP + " points");
      server.runCommand("setblock 0 64 2 experiencebottler:experience_bottler[facing=south]");

      bottleAndDrinkPlayerExperience(context, server, connection);
      typeIntoArrowKeyFocusedField(context, server, connection);
      bottleKegExperience(context, server, connection);
    }
  }

  private static void bottleAndDrinkPlayerExperience(
      ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
    openWithGlassBottle(context, server, connection, PLAYER_XP);

    typeAmount(context, BOTTLING_FIELD, "41");
    waitForServerPreview(server, connection, 41);
    clickWidget(context, screen -> toggleForField(screen, BOTTLING_FIELD));
    waitForClient(
        context,
        client ->
            client.gui.screen() instanceof ExperienceBottlerScreen screen
                && field(screen, BOTTLING_FIELD).getExperienceType() == ExperienceType.LEVEL,
        "the bottling field to switch to levels");
    context.runOnClient(
        client -> {
          var screen = (ExperienceBottlerScreen) client.gui.screen();
          screen.resize(screen.width + 20, screen.height + 20);
          screen.resize(screen.width - 20, screen.height - 20);
          var input = field(screen, BOTTLING_FIELD);
          assertEquals(41, input.getExperiencePoint(), "Bottling XP after resizing");
          if (input.getExperienceType() != ExperienceType.LEVEL) {
            throw new AssertionError("Resizing reset the bottling unit");
          }
        });
    typeAmount(context, BOTTLING_FIELD, "2");
    takeBottle(context, server, connection, TWO_LEVELS_IN_POINTS);
    server.runOnServer(
        ignored ->
            assertEquals(
                PLAYER_REMAINING_XP,
                ExperienceUtil.getTotalExperience(connection.getServerPlayer()),
                "Player XP after bottling"));
    waitForClient(
        context,
        client -> fieldShows(client, SOURCE_FIELD, PLAYER_REMAINING_XP),
        "the reduced player XP");
    closeBottler(context, server, connection);

    context.getInput().lookAt(0, -45);
    waitForClient(
        context,
        client -> client.hitResult != null && client.hitResult.getType() == HitResult.Type.MISS,
        "the crosshair to point at empty space");
    context.getInput().holdKey(options -> options.keyUse);
    try {
      waitForServer(
          server,
          ignored -> connection.getServerPlayer().getMainHandItem().is(Items.GLASS_BOTTLE),
          "drinking to replace the XP bottle with glass");
    } finally {
      context.getInput().releaseKey(options -> options.keyUse);
    }
    server.runOnServer(
        ignored -> {
          var player = connection.getServerPlayer();
          assertEquals(
              PLAYER_XP, ExperienceUtil.getTotalExperience(player), "Player XP after drinking");
          assertEquals(
              1,
              player.getInventory().countItem(Items.GLASS_BOTTLE),
              "Glass bottles after drinking");
          assertEquals(
              0,
              player
                  .getInventory()
                  .countItem(net.eidee.minecraft.experiencebottler.item.Items.BOTTLED_EXPERIENCE),
              "Filled bottles after drinking");
        });
    waitForClient(
        context,
        client ->
            client.player != null
                && client.player.getMainHandItem().is(Items.GLASS_BOTTLE)
                && client.player.getInventory().countItem(Items.GLASS_BOTTLE) == 1
                && ExperienceUtil.getTotalExperience(client.player) == PLAYER_XP,
        "the restored XP and one empty bottle to sync after drinking");
  }

  private static void typeIntoArrowKeyFocusedField(
      ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
    openWithGlassBottle(context, server, connection, PLAYER_XP);

    // Start from the clicked bottling field, step right to its unit toggle, then come back with
    // the left arrow so that the field gains focus through arrow-key navigation.
    clickWidget(context, screen -> field(screen, BOTTLING_FIELD));
    waitForClient(
        context,
        client -> isFocused(client, screen -> field(screen, BOTTLING_FIELD)),
        "the clicked bottling field to take focus");
    context.getInput().pressKey(InputConstants.KEY_RIGHT);
    waitForClient(
        context,
        client -> isFocused(client, screen -> toggleForField(screen, BOTTLING_FIELD)),
        "the right arrow key to move focus to the bottling unit toggle");
    context.getInput().pressKey(InputConstants.KEY_LEFT);
    waitForClient(
        context,
        client -> isFocused(client, screen -> field(screen, BOTTLING_FIELD)),
        "the left arrow key to move focus back to the bottling field");
    context.runOnClient(
        client -> {
          var input = field((ExperienceBottlerScreen) client.gui.screen(), BOTTLING_FIELD);
          if (!input.capturesInput()) {
            throw new AssertionError(
                "The bottling field focused by the arrow keys should capture text input");
          }
        });

    context.getInput().typeChars("41");
    context.getInput().pressKey(InputConstants.KEY_RETURN);
    waitForServerPreview(server, connection, 41);
    waitForClient(
        context,
        client ->
            fieldShows(client, BOTTLING_FIELD, 41)
                && !field((ExperienceBottlerScreen) client.gui.screen(), BOTTLING_FIELD)
                    .isFocused(),
        "the bottling field to keep 41 after Enter confirms it");
    closeBottler(context, server, connection);
  }

  private static void bottleKegExperience(
      ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
    server.runCommand("clear @a");
    server.runCommand("setblock 0 65 2 experiencebottler:experience_keg");
    server.runOnServer(
        ignored -> {
          var keg = (ExperienceKegBlockEntity) connection.getServerLevel().getBlockEntity(KEG_POS);
          if (keg == null || !keg.addExperience(KEG_XP)) {
            throw new AssertionError("Could not fill the keg for the bottling test");
          }
        });
    openWithGlassBottle(context, server, connection, KEG_XP);

    typeAmount(context, REMAINING_FIELD, Long.toString(KEG_REMAINING_XP));
    takeBottle(context, server, connection, 201);
    server.runOnServer(
        ignored -> {
          var keg = (ExperienceKegBlockEntity) connection.getServerLevel().getBlockEntity(KEG_POS);
          assertEquals(KEG_REMAINING_XP, keg.getStoredExperience(), "Keg XP after bottling");
          assertEquals(
              PLAYER_XP,
              ExperienceUtil.getTotalExperience(connection.getServerPlayer()),
              "Player XP after bottling from the keg");
        });
    waitForClient(
        context,
        client ->
            fieldShows(client, SOURCE_FIELD, KEG_REMAINING_XP)
                && fieldShows(client, REMAINING_FIELD, KEG_REMAINING_XP),
        "the reduced keg XP in the source and remaining fields");
    closeBottler(context, server, connection);

    // Shift-click normally repeats a craft. A requested remaining balance must stop it.
    server.runCommand("clear @a");
    openWithGlassBottle(context, server, connection, KEG_REMAINING_XP, 3);
    long target = KEG_REMAINING_XP - 201;
    typeAmount(context, REMAINING_FIELD, Long.toString(target));
    waitForServerPreview(server, connection, 201);
    quickMoveResult(context);
    waitForServer(
        server,
        ignored ->
            connection.getServerPlayer().getInventory()
                    .countItem(net.eidee.minecraft.experiencebottler.item.Items.BOTTLED_EXPERIENCE)
                > 0,
        "shift-click to move a bottle");
    server.runOnServer(
        ignored -> {
          var keg = (ExperienceKegBlockEntity) connection.getServerLevel().getBlockEntity(KEG_POS);
          assertEquals(target, keg.getStoredExperience(), "Keg XP after shift-click");
        });
    waitForClient(
        context, client -> fieldShows(client, SOURCE_FIELD, target), "the requested balance");

    typeAmount(context, BOTTLING_FIELD, "201");
    waitForServerPreview(server, connection, 201);
    quickMoveResult(context);
    waitForClient(
        context, client -> fieldShows(client, SOURCE_FIELD, target - 402), "both remaining bottles");
    typeAmount(context, BOTTLING_FIELD, "5");
    clickWidget(context, screen -> toggleForField(screen, BOTTLING_FIELD));
    clickWidget(context, screen -> field(screen, BOTTLING_FIELD));
    context.getInput().pressKey(InputConstants.KEY_DELETE);
    context.runOnClient(
        client ->
            assertEquals(
                0,
                field(client.gui.screen(), BOTTLING_FIELD).getExperiencePoint(),
                "Clearing level zero must also clear fractional-level XP"));
    context.getInput().pressKey(InputConstants.KEY_RETURN);
    closeBottler(context, server, connection);
  }

  private static void openWithGlassBottle(
      ClientGameTestContext context,
      TestServerContext server,
      TestServerConnection connection,
      long sourceExperience) {
    openWithGlassBottle(context, server, connection, sourceExperience, 1);
  }

  private static void openWithGlassBottle(
      ClientGameTestContext context,
      TestServerContext server,
      TestServerConnection connection,
      long sourceExperience,
      int count) {
    server.runCommand(
        "item replace entity @a hotbar." + GLASS_HOTBAR_SLOT + " with minecraft:glass_bottle " + count);
    waitForClient(
        context,
        client ->
            client.player != null
                && client.player.getInventory().getItem(GLASS_HOTBAR_SLOT).is(Items.GLASS_BOTTLE)
                && client.player.getInventory().getItem(GLASS_HOTBAR_SLOT).getCount() == count,
        "the input glass bottle to sync to the second hotbar slot");
    context.getInput().lookAt(BOTTLER_POS);
    waitForClient(
        context,
        client ->
            client.hitResult instanceof BlockHitResult hit
                && hit.getType() == HitResult.Type.BLOCK
                && hit.getBlockPos().equals(BOTTLER_POS),
        "the crosshair to point at the bottler");
    context.getInput().pressKey(options -> options.keyUse);
    waitForClient(
        context,
        client -> fieldShows(client, SOURCE_FIELD, sourceExperience),
        "a bottler screen showing source XP " + sourceExperience);

    clickSlot(context, FIRST_HOTBAR_SLOT + GLASS_HOTBAR_SLOT);
    clickSlot(context, INPUT_SLOT);
    waitForServer(
        server,
        ignored ->
            connection.getServerPlayer().containerMenu instanceof ExperienceBottlerScreenHandler menu
                && menu.getSlot(INPUT_SLOT).getItem().is(Items.GLASS_BOTTLE),
        "the server bottler input slot to receive the glass bottle");
  }

  private static void waitForServerPreview(
      TestServerContext server, TestServerConnection connection, int xp) {
    // The screen predicts its preview, so verify the server-generated result as well.
    waitForServer(
        server,
        ignored ->
            connection.getServerPlayer().containerMenu instanceof ExperienceBottlerScreenHandler menu
                && hasBottledExperience(menu.getSlot(RESULT_SLOT).getItem(), xp),
        "the server result slot to contain bottled XP " + xp);
  }

  private static void quickMoveResult(ClientGameTestContext context) {
    context.runOnClient(
        client ->
            client.gameMode.handleContainerInput(
                client.player.containerMenu.containerId,
                RESULT_SLOT,
                0,
                ContainerInput.QUICK_MOVE,
                client.player));
  }

  private static void takeBottle(
      ClientGameTestContext context,
      TestServerContext server,
      TestServerConnection connection,
      int xp) {
    waitForServerPreview(server, connection, xp);
    waitForClient(
        context,
        client ->
            client.gui.screen() instanceof ExperienceBottlerScreen screen
                && hasBottledExperience(screen.getMenu().getSlot(RESULT_SLOT).getItem(), xp),
        "the client result slot to contain bottled XP " + xp);

    clickSlot(context, RESULT_SLOT);
    clickSlot(context, FIRST_HOTBAR_SLOT);
    waitForServer(
        server,
        ignored -> hasBottledExperience(connection.getServerPlayer().getInventory().getItem(0), xp),
        "the crafted XP bottle to reach the server's first hotbar slot");
    server.runOnServer(
        ignored -> {
          ServerPlayer player = connection.getServerPlayer();
          if (!player.containerMenu.getSlot(INPUT_SLOT).getItem().isEmpty()) {
            throw new AssertionError(
                "Taking the result should consume the glass bottle in the input slot");
          }
          assertEquals(
              0,
              player.getInventory().countItem(Items.GLASS_BOTTLE),
              "Empty glass bottles in the player's inventory after taking the result");
        });
  }

  private static void closeBottler(
      ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
    context.getInput().pressKey(InputConstants.KEY_ESCAPE);
    waitForClient(context, client -> client.gui.screen() == null, "the bottler screen to close");
    waitForServer(
        server,
        ignored -> {
          var player = connection.getServerPlayer();
          return player.containerMenu == player.inventoryMenu;
        },
        "the server to close the bottler menu");
  }

  private static boolean hasBottledExperience(ItemStack stack, int xp) {
    return stack.is(net.eidee.minecraft.experiencebottler.item.Items.BOTTLED_EXPERIENCE)
        && stack.getCount() == 1
        && BottledExperienceComponent.getExperienceValue(stack) == xp;
  }

  private static ExperienceInput field(Screen screen, int row) {
    return screen.children().stream()
        .filter(ExperienceInput.class::isInstance)
        .map(ExperienceInput.class::cast)
        .sorted(Comparator.comparingInt(ExperienceInput::getY))
        .toList()
        .get(row);
  }

  private static boolean fieldShows(Minecraft client, int row, long value) {
    return client.gui.screen() instanceof ExperienceBottlerScreen screen
        && field(screen, row).getValue().equals(Long.toString(value));
  }

  private static boolean isFocused(
      Minecraft client, Function<ExperienceBottlerScreen, AbstractWidget> findWidget) {
    if (!(client.gui.screen() instanceof ExperienceBottlerScreen screen)) {
      return false;
    }
    var widget = findWidget.apply(screen);
    return screen.getFocused() == widget && widget.isFocused();
  }

  private static ExperienceTypeToggleButton toggleForField(ExperienceBottlerScreen screen, int row) {
    int fieldY = field(screen, row).getY();
    return screen.children().stream()
        .filter(ExperienceTypeToggleButton.class::isInstance)
        .map(ExperienceTypeToggleButton.class::cast)
        .filter(toggle -> toggle.getY() == fieldY)
        .findFirst()
        .orElseThrow(() -> new AssertionError("Missing unit toggle for bottling field row " + row));
  }

  private static void typeAmount(ClientGameTestContext context, int row, String digits) {
    clickWidget(context, screen -> field(screen, row));
    context.getInput().pressKey(InputConstants.KEY_DELETE);
    context.getInput().typeChars(digits);
  }

  private static void clickWidget(
      ClientGameTestContext context, Function<ExperienceBottlerScreen, AbstractWidget> findWidget) {
    var center =
        context.computeOnClient(
            client -> {
              var widget = findWidget.apply((ExperienceBottlerScreen) client.gui.screen());
              return cursorPosition(
                  client,
                  widget.getX() + widget.getWidth() / 2,
                  widget.getY() + widget.getHeight() / 2);
            });
    click(context, center);
  }

  private static void clickSlot(ClientGameTestContext context, int slotIndex) {
    var center =
        context.computeOnClient(
            client -> {
              var screen = (ExperienceBottlerScreen) client.gui.screen();
              Slot slot = screen.getMenu().getSlot(slotIndex);
              int guiX = (screen.width - 200) / 2 + slot.x + 8;
              int guiY = (screen.height - 210) / 2 + slot.y + 8;
              return cursorPosition(client, guiX, guiY);
            });
    click(context, center);
  }

  private static CursorPosition cursorPosition(Minecraft client, double guiX, double guiY) {
    var window = client.getWindow();
    return new CursorPosition(
        guiX * window.getScreenWidth() / window.getGuiScaledWidth(),
        guiY * window.getScreenHeight() / window.getGuiScaledHeight());
  }

  private static void click(ClientGameTestContext context, CursorPosition position) {
    context.getInput().setCursorPos(position.x(), position.y());
    context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
  }

  private static void waitForClient(
      ClientGameTestContext context, Predicate<Minecraft> condition, String description) {
    try {
      context.waitFor(condition, TIMEOUT);
    } catch (AssertionError error) {
      throw new AssertionError("Client timed out waiting for " + description, error);
    }
  }

  private static void waitForServer(
      TestServerContext server, Predicate<MinecraftServer> condition, String description) {
    try {
      server.waitFor(condition, TIMEOUT);
    } catch (AssertionError error) {
      throw new AssertionError("Server timed out waiting for " + description, error);
    }
  }

  private static void assertEquals(long expected, long actual, String description) {
    if (actual != expected) {
      throw new AssertionError(description + " should be " + expected + ", but was " + actual);
    }
  }

  private record CursorPosition(double x, double y) {}
}
