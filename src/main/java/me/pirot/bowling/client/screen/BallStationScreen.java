package me.pirot.bowling.client.screen;

import me.pirot.bowling.BowlingMod;
import me.pirot.bowling.item.BallSkins;
import me.pirot.bowling.menu.BallStationMenu;
import me.pirot.bowling.network.BallStationPacket;
import me.pirot.bowling.network.ModNetwork;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** Pro shop: choose the coverstock (skin), weight, hook and length, then drill. */
public class BallStationScreen extends AbstractContainerScreen<BallStationMenu> {
    private static final ResourceLocation TEX = BowlingMod.id("textures/gui/ball_station.png");

    private int skin;
    private Slider weight, hook, length;
    private Button drill;
    private ItemStack lastBall = ItemStack.EMPTY;

    public BallStationScreen(BallStationMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 176;
        imageHeight = 166;
        inventoryLabelY = 72;
    }

    @Override
    protected void init() {
        super.init();
        addRenderableWidget(Button.builder(Component.literal("<"), b -> skin = Math.floorMod(skin - 1, BallSkins.SKINS.size()))
                .bounds(leftPos + 70, topPos + 2, 12, 11).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> skin = Math.floorMod(skin + 1, BallSkins.SKINS.size()))
                .bounds(leftPos + 158, topPos + 2, 12, 11).build());
        weight = addRenderableWidget(new Slider(leftPos + 72, topPos + 22, 6, 16, 1, 15));
        hook = addRenderableWidget(new Slider(leftPos + 72, topPos + 40, 1, 10, 0.5, 5));
        length = addRenderableWidget(new Slider(leftPos + 72, topPos + 58, 1, 10, 0.5, 5));
        drill = addRenderableWidget(Button.builder(Component.literal("Drill"), b -> ModNetwork.CHANNEL.sendToServer(
                        new BallStationPacket(skin, (int) weight.value, (float) hook.value, (float) length.value)))
                .bounds(leftPos + 128, topPos + 68, 40, 13).build());
        lastBall = ItemStack.EMPTY;
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        ItemStack ball = menu.ball();
        if (!ItemStack.matches(ball, lastBall)) {
            if (!ball.isEmpty() && (lastBall.isEmpty() || !ItemStack.isSameItem(ball, lastBall))) {
                skin = BallSkins.skin(ball);
                weight.value = BallSkins.weight(ball);
                hook.value = BallSkins.hook(ball);
                length.value = BallSkins.length(ball);
            }
            lastBall = ball.copy();
        }
        drill.active = !ball.isEmpty();
    }

    @Override
    protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        g.blit(TEX, leftPos, topPos, 0, 0, imageWidth, imageHeight);
        ItemStack ball = menu.ball();
        if (!ball.isEmpty()) {
            ItemStack preview = ball.copy();
            BallSkins.apply(preview, skin, (int) weight.value, (float) hook.value, (float) length.value);
            g.pose().pushPose();
            g.pose().translate(leftPos + 16, topPos + 14, 0);
            g.pose().scale(2.5f, 2.5f, 1);
            g.renderItem(preview, 0, 0);
            g.pose().popPose();
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        String name = Component.translatable("skin.bowling." + BallSkins.SKINS.get(skin).id()).getString();
        name = font.plainSubstrByWidth(name, 72);
        g.drawString(font, name, 120 - font.width(name) / 2, 4, 0x404040, false);
        g.drawString(font, String.format("Weight %d lb", (int) weight.value), 72, 13, 0x404040, false);
        g.drawString(font, String.format("Hook %.1f", hook.value), 72, 31, 0x404040, false);
        String feel = length.value < 4 ? "early" : length.value < 7 ? "medium" : "long";
        g.drawString(font, String.format("Length %.1f (%s)", length.value, feel), 72, 49, 0x404040, false);
        g.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0x404040, false);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderBackground(g);
        super.render(g, mouseX, mouseY, partial);
        renderTooltip(g, mouseX, mouseY);
    }

    /** Slider drawn with the knob sprite on the texture's track. */
    private static final class Slider extends AbstractWidget {
        private static final int TRACK = 96, KNOB = 6;
        final double min, max, step;
        double value;

        Slider(int x, int trackY, double min, double max, double step, double value) {
            super(x, trackY - 3, TRACK, 14, Component.empty());
            this.min = min;
            this.max = max;
            this.step = step;
            this.value = value;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partial) {
            int kx = getX() + (int) Math.round((value - min) / (max - min) * (TRACK - KNOB));
            g.blit(TEX, kx, getY(), isHoveredOrFocused() ? 182 : 176, 0, KNOB, 14);
        }

        private void setFromMouse(double mouseX) {
            double t = (mouseX - getX() - KNOB / 2.0) / (TRACK - KNOB);
            t = Math.max(0, Math.min(1, t));
            double v = min + t * (max - min);
            value = Math.max(min, Math.min(max, Math.round(v / step) * step));
        }

        @Override
        public void onClick(double mouseX, double mouseY) {
            setFromMouse(mouseX);
        }

        @Override
        protected void onDrag(double mouseX, double mouseY, double dx, double dy) {
            setFromMouse(mouseX);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) {
            defaultButtonNarrationText(out);
        }
    }
}
