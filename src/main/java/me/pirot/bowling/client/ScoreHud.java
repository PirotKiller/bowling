package me.pirot.bowling.client;

import me.pirot.bowling.BowlingMod;
import me.pirot.bowling.block.entity.PinsetterBlockEntity;
import me.pirot.bowling.lane.BowlingGame;
import me.pirot.bowling.lane.LaneGeometry;
import me.pirot.bowling.lane.LaneRegistry;
import me.pirot.bowling.lane.OilPattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.client.gui.overlay.ForgeGui;

/** Scoresheet at the top of the screen while you stand on a lane's approach. */
public final class ScoreHud {
    private static final ResourceLocation SHEET = BowlingMod.id("textures/gui/scoresheet.png");

    private ScoreHud() {
    }

    public static void render(ForgeGui gui, GuiGraphics g, float partial, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.level == null || mc.options.hideGui || mc.screen != null) {
            return;
        }
        PinsetterBlockEntity lane = LaneRegistry.find(mc.level, player.getX(), player.getY(), player.getZ());
        if (lane == null) {
            return;
        }
        LaneGeometry geo = lane.geometry();
        if (geo.s(player.getX(), player.getZ()) > 2.0) {
            return;
        }
        Font font = mc.font;
        BowlingGame game = lane.game();
        int x0 = (width - 253 - 46) / 2, y = 4;
        int rows = Math.min(4, game.bowlers.size());
        if (rows == 0) {
            g.blit(SHEET, x0, y, 0, 0, 253, 24, 256, 64);
            g.drawString(font, font.plainSubstrByWidth(player.getGameProfile().getName(), 36), x0 + 3, y + 8, 0xFFFFFF, false);
            y += 25;
        }
        for (int k = 0; k < rows; k++) {
            BowlingGame.Bowler b = game.bowlers.get(game.bowlers.size() - rows + k);
            drawRow(g, font, b, b.id.equals(game.current), x0, y);
            y += 25;
        }
        String info = OilPattern.get(lane.oilPattern()).name();
        if (!lane.lastResult().isEmpty()) {
            info += "  |  " + lane.lastResult();
        }
        g.drawString(font, info, x0 + 2, y + 1, 0xFFE6F2FF, true);
        drawPins(g, lane.lastStanding(), x0 + 258, 6);
    }

    private static void drawRow(GuiGraphics g, Font font, BowlingGame.Bowler b, boolean current, int x0, int y) {
        g.blit(SHEET, x0, y, 0, 0, 253, 24, 256, 64);
        g.drawString(font, font.plainSubstrByWidth(b.name, 36), x0 + 3, y + 8, current ? 0xFFFFE27A : 0xFFFFFFFF, false);
        String[][] marks = BowlingGame.frameMarks(b.rolls);
        int[] totals = BowlingGame.frameTotals(b.rolls);
        int cur = BowlingGame.isComplete(b.rolls) ? -1 : BowlingGame.currentFrame(b.rolls);
        for (int f = 0; f < 10; f++) {
            int fx = x0 + 40 + f * 18, fw = f < 9 ? 18 : 27;
            if (current && f == cur) {
                g.blit(SHEET, fx, y, f < 9 ? 0 : 20, 24, f < 9 ? 19 : 28, 24, 256, 64);
            }
            String[] mk = marks[f];
            for (int bi = 0; bi < mk.length; bi++) {
                String s = mk[bi];
                if (s.isEmpty()) {
                    continue;
                }
                int bx = fx + fw - (mk.length - bi) * 8;
                if (s.equals("X")) {
                    g.blit(SHEET, bx + 1, y + 1, 0, 52, 7, 7, 256, 64);
                } else if (s.equals("/")) {
                    g.blit(SHEET, bx + 1, y + 1, 8, 52, 7, 7, 256, 64);
                } else {
                    int col = s.equals("F") ? 0xFFFF5050 : 0xFFFFFFFF;
                    g.pose().pushPose();
                    g.pose().translate(bx + 2.5f, y + 1.5f, 0);
                    g.pose().scale(0.75f, 0.75f, 1);
                    g.drawString(font, s, 0, 0, col, false);
                    g.pose().popPose();
                }
            }
            if (totals[f] >= 0) {
                String t = Integer.toString(totals[f]);
                g.drawString(font, t, fx + (fw - font.width(t)) / 2 + 1, y + 13, 0xFFE6F2FF, false);
            }
        }
        String total = Integer.toString(BowlingGame.total(b.rolls));
        g.drawString(font, total, x0 + 229 + (24 - font.width(total)) / 2, y + 8, 0xFFFFFFFF, false);
    }

    /** Little pin diagram (head pin at the bottom) showing what's standing. */
    private static void drawPins(GuiGraphics g, int standing, int x, int y) {
        g.fill(x - 2, y - 2, x + 42, y + 34, 0xAA0B1730);
        for (int i = 0; i < 10; i++) {
            double px = (LaneGeometry.PIN_SPOTS_PX[i][0] - 8) / 16.0;
            double pz = LaneGeometry.PIN_SPOTS_PX[i][1];
            int cx = x + 20 + (int) Math.round(px * 44);
            int cy = y + (int) Math.round((pz - 1.7) / 12.7 * 26);
            boolean up = (standing & (1 << i)) != 0;
            g.fill(cx - 3, cy, cx + 3, cy + 6, up ? 0xFFF4F3EE : 0xFF3A3F46);
            if (up) {
                g.fill(cx - 3, cy + 1, cx + 3, cy + 2, 0xFFC8102E);
            }
        }
    }
}
