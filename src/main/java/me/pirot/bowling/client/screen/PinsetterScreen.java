package me.pirot.bowling.client.screen;

import me.pirot.bowling.BowlingMod;
import me.pirot.bowling.block.entity.PinsetterBlockEntity;
import me.pirot.bowling.lane.BowlingGame;
import me.pirot.bowling.lane.LaneGeometry;
import me.pirot.bowling.lane.OilPattern;
import me.pirot.bowling.network.LaneActionPacket;
import me.pirot.bowling.network.ModNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Pinsetter control desk: standing pins, scores, new game / reset buttons. */
public class PinsetterScreen extends Screen {
    private static final ResourceLocation TEX = BowlingMod.id("textures/gui/pinsetter.png");
    private static final int W = 176, H = 166;
    private final BlockPos pos;
    private int left, top;

    public PinsetterScreen(BlockPos pos) {
        super(Component.translatable("block.bowling.pinsetter"));
        this.pos = pos;
    }

    private PinsetterBlockEntity lane() {
        return Minecraft.getInstance().level != null
                && Minecraft.getInstance().level.getBlockEntity(pos) instanceof PinsetterBlockEntity ps ? ps : null;
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        addRenderableWidget(Button.builder(Component.literal("New Game"), b ->
                ModNetwork.CHANNEL.sendToServer(new LaneActionPacket(pos, LaneActionPacket.NEW_GAME, 0)))
                .bounds(left + 8, top + 78, 78, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Reset Pins"), b ->
                ModNetwork.CHANNEL.sendToServer(new LaneActionPacket(pos, LaneActionPacket.RESET_PINS, 0)))
                .bounds(left + 90, top + 78, 78, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderBackground(g);
        g.blit(TEX, left, top, 0, 0, W, H);
        g.drawString(font, title, left + 8, top + 6, 0x404040, false);
        PinsetterBlockEntity lane = lane();
        if (lane == null) {
            onClose();
            return;
        }
        int standing = lane.lastStanding();
        for (int i = 0; i < 10; i++) {
            int px = (int) Math.round(left + 9 + LaneGeometry.PIN_SPOTS_PX[i][0] / 16.0 * 58);
            int py = (int) Math.round(top + 19 + LaneGeometry.PIN_SPOTS_PX[i][1] / 16.0 * 50) - 6;
            boolean up = (standing & (1 << i)) != 0;
            g.blit(TEX, px - 5, py, up ? 176 : 186, 0, 10, 10);
        }
        BowlingGame game = lane.game();
        int y = top + 21;
        if (game.bowlers.isEmpty()) {
            g.drawString(font, "No bowlers yet", left + 78, y, 0x9FC7FF, false);
        }
        for (BowlingGame.Bowler b : game.bowlers) {
            if (y > top + 62) {
                break;
            }
            boolean cur = b.id.equals(game.current);
            g.drawString(font, font.plainSubstrByWidth(b.name, 60), left + 78, y, cur ? 0xFFE27A : 0xFFFFFF, false);
            String t = Integer.toString(BowlingGame.total(b.rolls));
            g.drawString(font, t, left + 164 - font.width(t), y, 0xFFFFFF, false);
            y += 10;
        }
        g.drawString(font, "Phase: " + pretty(lane.phase().name()), left + 8, top + 104, 0x404040, false);
        g.drawString(font, "Oil: " + OilPattern.get(lane.oilPattern()).name(), left + 8, top + 116, 0x404040, false);
        g.drawString(font, String.format("Lane: %.0f ft (%s)", lane.geometry().lengthFeet(), lane.laneSource()),
                left + 8, top + 136, 0x404040, false);
        if (!lane.lastResult().isEmpty()) {
            g.drawString(font, "Last ball: " + lane.lastResult(), left + 8, top + 128, 0x404040, false);
        }
        g.drawString(font, "Bowl from behind the foul line.", left + 8, top + 148, 0x707070, false);
        super.render(g, mouseX, mouseY, partial);
    }

    private static String pretty(String s) {
        String t = s.replace('_', ' ').toLowerCase();
        return Character.toUpperCase(t.charAt(0)) + t.substring(1);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
