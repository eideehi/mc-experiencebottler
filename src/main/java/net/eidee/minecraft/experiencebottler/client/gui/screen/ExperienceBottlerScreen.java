/*
 * MIT License
 *
 * Copyright (c) 2022-2024 EideeHi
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

package net.eidee.minecraft.experiencebottler.client.gui.screen;

import static net.eidee.minecraft.experiencebottler.ExperienceBottlerMod.identifier;

import javax.annotation.ParametersAreNonnullByDefault;
import net.eidee.minecraft.experiencebottler.annotation.MethodsReturnNonnullByDefault;
import net.eidee.minecraft.experiencebottler.client.gui.widget.ExperienceInput;
import net.eidee.minecraft.experiencebottler.client.gui.widget.ExperienceTypeToggleButton;
import net.eidee.minecraft.experiencebottler.network.packet.BottlingExperiencePacket;
import net.eidee.minecraft.experiencebottler.screen.ExperienceBottlerScreenHandler;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerListener;
import net.minecraft.world.item.ItemStack;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
@Environment(EnvType.CLIENT)
public class ExperienceBottlerScreen extends AbstractContainerScreen<ExperienceBottlerScreenHandler>
    implements ContainerListener {
  private static final Identifier BACKGROUND =
      identifier("textures/gui/container/experience_bottler.png");
  private static final Component BOTTLING_EXPERIENCE_LABEL =
      Component.translatable("gui.experiencebottler.label.bottling_experience");
  private static final Component AFTER_BOTTLING_EXPERIENCE_LABEL =
      Component.translatable("gui.experiencebottler.label.after_experience");

  private Component sourceExperienceLabel = Component.empty();
  private ExperienceInput sourceExperience;
  private ExperienceInput experienceValueToBottle;
  private ExperienceInput afterBottlingExperience;
  private BottlingExperiencePacket lastRequest;
  private ExperienceInput lastFocusedInput;

  public ExperienceBottlerScreen(
      ExperienceBottlerScreenHandler handler, Inventory inventory, Component title) {
    super(handler, inventory, title, 200, 210);
    inventoryLabelX = 20;
    inventoryLabelY = imageHeight - 94;
  }

  private void addField(ExperienceInput input, int y) {
    input.setPosition(leftPos + 67, topPos + y);
    addRenderableWidget(input);
    addRenderableWidget(new ExperienceTypeToggleButton(leftPos + 163, topPos + y, input));
  }

  private void syncFocusedInput() {
    if (experienceValueToBottle == null || afterBottlingExperience == null) {
      return;
    }

    if (experienceValueToBottle.isFocused() && lastFocusedInput != experienceValueToBottle) {
      onInputValueChange(experienceValueToBottle);
    } else if (afterBottlingExperience.isFocused()
        && lastFocusedInput != afterBottlingExperience) {
      onInputValueChange(afterBottlingExperience);
    }
  }

  private boolean clearEditableFocus() {
    boolean cleared = false;
    if (experienceValueToBottle != null && experienceValueToBottle.isFocused()) {
      experienceValueToBottle.setFocused(false);
      cleared = true;
    }
    if (afterBottlingExperience != null && afterBottlingExperience.isFocused()) {
      afterBottlingExperience.setFocused(false);
      cleared = true;
    }
    if (cleared) {
      setFocused(null);
    }
    return cleared;
  }

  private void refreshSourceState() {
    sourceExperienceLabel =
        Component.translatable(
            "gui.experiencebottler.label.source_experience", menu.getSourceName());
    sourceExperience.setMessage(sourceExperienceLabel);
    sourceExperience.setExperiencePoint(menu.getSourceExperience());
    onInputValueChange(sourceExperience);
  }

  private void onInputValueChange(ExperienceInput input) {
    if (input != sourceExperience) {
      lastFocusedInput = input;
    }
    long source = sourceExperience.getExperiencePoint();
    boolean keepRemainder = lastFocusedInput == afterBottlingExperience;
    if (keepRemainder) {
      experienceValueToBottle.setExperiencePoint(
          source - afterBottlingExperience.getExperiencePoint());
    } else {
      afterBottlingExperience.setExperiencePoint(
          source - experienceValueToBottle.getExperiencePoint());
    }

    int amount = toBottlingAmount(experienceValueToBottle.getExperiencePoint());
    long remaining =
        keepRemainder
                && amount > 0
                && ClientPlayNetworking.canSend(BottlingExperiencePacket.WITH_REMAINDER)
            ? afterBottlingExperience.getExperiencePoint()
            : -1L;
    var request = new BottlingExperiencePacket(amount, remaining);
    if (!request.equals(lastRequest)) {
      lastRequest = request;
      menu.setBottlingExperience(amount, remaining);
      ClientPlayNetworking.send(request);
    }
  }

  static int toBottlingAmount(long amount) {
    return amount > 0 && amount <= Integer.MAX_VALUE ? (int) amount : 0;
  }

  @Override
  protected void init() {
    super.init();

    // A resize rebuilds the widgets. Keep the exact XP, units and last edited field together.
    if (sourceExperience == null) {
      sourceExperience = new ExperienceInput(font, 0, 0, this::onInputValueChange);
      sourceExperience.active = false;
      sourceExperience.setEditable(false);
      sourceExperience.setDisabledTextColor(0xFF404040);
      experienceValueToBottle = new ExperienceInput(font, 0, 0, this::onInputValueChange);
      experienceValueToBottle.setMessage(BOTTLING_EXPERIENCE_LABEL);
      afterBottlingExperience =
          new ExperienceInput(font, 0, 0, Long.MAX_VALUE, this::onInputValueChange);
      afterBottlingExperience.setMessage(AFTER_BOTTLING_EXPERIENCE_LABEL);
    }
    addField(sourceExperience, 31);
    addField(experienceValueToBottle, 63);
    addField(afterBottlingExperience, 95);

    titleLabelX = 20;
    menu.addSlotListener(this);
    refreshSourceState();
  }

  @Override
  public void removed() {
    menu.removeSlotListener(this);
    super.removed();
  }

  @Override
  public void extractBackground(GuiGraphicsExtractor extractor) {
    super.extractBackground(extractor);
    extractor.blit(
        GuiPipeline.TEXTURED,
        BACKGROUND,
        leftPos,
        topPos,
        0.0F,
        0.0F,
        imageWidth,
        imageHeight,
        256,
        256);
  }

  @Override
  protected void extractLabels(GuiGraphicsExtractor extractor) {
    super.extractLabels(extractor);

    int labelX = 68;
    int labelY = 20;
    extractor.text(font, sourceExperienceLabel, labelX, labelY, 0xFF404040, false);

    labelY += 32;
    extractor.text(font, BOTTLING_EXPERIENCE_LABEL, labelX, labelY, 0xFF404040, false);

    labelY += 32;
    extractor.text(font, AFTER_BOTTLING_EXPERIENCE_LABEL, labelX, labelY, 0xFF404040, false);
  }

  @Override
  public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
    boolean result = super.mouseClicked(event, doubled);
    if (!experienceValueToBottle.isMouseOver(event.x(), event.y())
        && !afterBottlingExperience.isMouseOver(event.x(), event.y())) {
      clearEditableFocus();
    }
    syncFocusedInput();
    return result;
  }

  @Override
  public boolean keyPressed(KeyEvent input) {
    boolean tryInputDeactivate =
        input.isConfirmation()
            || input.isEscape()
            || minecraft.options.keyInventory.matches(input);
    if (tryInputDeactivate && clearEditableFocus()) {
      return true;
    }

    boolean result = super.keyPressed(input);
    syncFocusedInput();
    return result;
  }

  @Override
  public void slotChanged(AbstractContainerMenu handler, int slotId, ItemStack stack) {
    if (slotId == 0 || slotId == 1) {
      if (stack.isEmpty()) {
        return;
      }
      if (!experienceValueToBottle.isFocused()
          && !afterBottlingExperience.isFocused()
          && lastFocusedInput != afterBottlingExperience
          && experienceValueToBottle.getExperiencePoint() == 0) {
        experienceValueToBottle.setFocused(true);
        setFocused(experienceValueToBottle);
        syncFocusedInput();
      }
    } else if (slotId == 2) {
      refreshSourceState();
    }
  }

  @Override
  public void dataChanged(AbstractContainerMenu handler, int property, int value) {}
}
