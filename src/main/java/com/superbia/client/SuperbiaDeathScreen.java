package com.superbia.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** 兜底的「你死了」界面，外观与按钮对齐原版死亡界面。 */
public class SuperbiaDeathScreen extends Screen {
    private int delayTicker;
    private final Component causeOfDeath;
    private final boolean hardcore;
    private final List<Button> exitButtons = new ArrayList<>();
    private Component deathScore;

    public SuperbiaDeathScreen(Component causeOfDeath, boolean hardcore) {
        super(Component.translatable(hardcore ? "deathScreen.title.hardcore" : "deathScreen.title"));
        this.causeOfDeath = causeOfDeath;
        this.hardcore = hardcore;
    }

    @Override
    protected void init() {
        this.delayTicker = 0;
        this.exitButtons.clear();
        Component respawnLabel = Component.translatable(this.hardcore ? "deathScreen.spectate" : "deathScreen.respawn");
        this.exitButtons.add(this.addRenderableWidget(Button.builder(respawnLabel, button -> {
            if (this.minecraft != null && this.minecraft.player != null) {
                this.minecraft.player.respawn();
            }
            button.active = false;
        }).bounds(this.width / 2 - 100, this.height / 4 + 72, 200, 20).build()));
        this.exitButtons.add(this.addRenderableWidget(Button.builder(
                Component.translatable("deathScreen.titleScreen"),
                button -> this.handleExitToTitleScreen())
                .bounds(this.width / 2 - 100, this.height / 4 + 96, 200, 20).build()));
        this.setButtonsActive(false);
        int score = this.minecraft != null && this.minecraft.player != null ? this.minecraft.player.getScore() : 0;
        this.deathScore = Component.translatable("deathScreen.score.value",
                Component.literal(Integer.toString(score)).withStyle(ChatFormatting.YELLOW));
    }

    private void handleExitToTitleScreen() {
        if (this.hardcore) {
            this.exitToTitleScreen();
            return;
        }
        if (this.minecraft == null) {
            return;
        }
        ConfirmScreen confirm = new ConfirmScreen(confirmed -> {
            if (confirmed) {
                this.exitToTitleScreen();
            } else if (this.minecraft != null) {
                if (this.minecraft.player != null) {
                    this.minecraft.player.respawn();
                }
                this.minecraft.setScreen(null);
            }
        }, Component.translatable("deathScreen.quit.confirm"), CommonComponents.EMPTY,
                Component.translatable("deathScreen.titleScreen"), Component.translatable("deathScreen.respawn"));
        this.minecraft.setScreen(confirm);
        confirm.setDelay(20);
    }

    private void exitToTitleScreen() {
        if (this.minecraft == null) {
            return;
        }
        if (this.minecraft.level != null) {
            this.minecraft.level.disconnect(ClientLevel.DEFAULT_QUIT_MESSAGE);
        }
        this.minecraft.disconnectWithSavingScreen();
        this.minecraft.setScreen(new TitleScreen());
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        this.delayTicker++;
        if (this.delayTicker == 20) {
            this.setButtonsActive(true);
        }
    }

    private void setButtonsActive(boolean active) {
        for (Button button : this.exitButtons) {
            button.active = active;
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.pose().pushMatrix();
        graphics.pose().scale(2.0F, 2.0F);
        graphics.centeredText(this.font, this.title, this.width / 2 / 2, 30, 0xFFFFFF);
        graphics.pose().popMatrix();
        if (this.causeOfDeath != null) {
            graphics.centeredText(this.font, this.causeOfDeath, this.width / 2, 85, 0xFFFFFF);
        }
        graphics.centeredText(this.font, this.deathScore, this.width / 2, 100, 0xFFFFFF);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fillGradient(0, 0, this.width, this.height, 1615855616, -1602211792);
    }
}
