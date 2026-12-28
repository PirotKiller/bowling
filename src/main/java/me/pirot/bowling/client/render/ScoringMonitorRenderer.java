package me.pirot.bowling.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import me.pirot.bowling.block.MachineBlock;
import me.pirot.bowling.block.ScoringMonitorBlock;
import me.pirot.bowling.block.entity.PinsetterBlockEntity;
import me.pirot.bowling.block.entity.ScoringMonitorBlockEntity;
import me.pirot.bowling.lane.BowlingGame;
import me.pirot.bowling.lane.LaneGeometry;
import me.pirot.bowling.lane.LaneRegistry;
import me.pirot.bowling.lane.OilPattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.joml.Matrix4f;

import java.util.Comparator;
import java.util.List;

/** Live scores for the two lanes nearest the monitor, drawn on its screen. */
public class ScoringMonitorRenderer implements BlockEntityRenderer<ScoringMonitorBlockEntity> {
    private static final int W = 496, H = 160;   // screen in 1/256 block units
    private static final int FULL = LightTexture.FULL_BRIGHT;
    private final Font font;

    public ScoringMonitorRenderer(BlockEntityRendererProvider.Context ctx) {
        this.font = ctx.getFont();
    }

    @Override
    public void render(ScoringMonitorBlockEntity be, float partial, PoseStack ps, MultiBufferSource buf, int light, int overlay) {
        if (be.getLevel() == null) {
            return;
        }
        BlockPos pos = be.getBlockPos();
        Direction facing = be.getBlockState().getValue(MachineBlock.FACING);
        double mx = pos.getX() + 0.5, mz = pos.getZ() + 0.5;
        List<PinsetterBlockEntity> lanes = LaneRegistry.near(be.getLevel(), mx, pos.getY(), mz, 26);
        if (lanes.isEmpty()) {
            return;
        }
        // nearest two lanes, ordered left to right as the bowler sees them
        double rx = -facing.getStepZ(), rz = facing.getStepX();
        lanes.sort(Comparator.comparingDouble(l -> distToLane(l.geometry(), mx, mz)));
        List<PinsetterBlockEntity> shown = lanes.subList(0, Math.min(2, lanes.size()));
        shown.sort(Comparator.comparingDouble(l -> (l.geometry().cx - mx) * rx + (l.geometry().cz - mz) * rz));

        // must mirror the two models in tools/assetgen/machines.py (scoring_monitor[_standing])
        boolean hanging = be.getBlockState().getValue(ScoringMonitorBlock.HANGING);
        float pivotY = hanging ? 11 : 5, tilt = hanging ? 22.5f : -22.5f, screenTop = hanging ? 10.5f : 15.5f;
        ps.pushPose();
        RenderUtil.faceBlock(ps, facing);
        ps.translate(8 / 16f, pivotY / 16f, 8 / 16f);
        ps.mulPose(Axis.XP.rotationDegrees(tilt));
        ps.translate(-8 / 16f, -pivotY / 16f, -8 / 16f);
        ps.translate(-7.5f / 16f, screenTop / 16f, 9.08f / 16f);
        ps.scale(1 / 256f, -1 / 256f, 1 / 256f);
        Matrix4f m = ps.last().pose();

        rect(buf, m, 0, 0, W, H, 0xFF0A1B3D, 0);
        int laneH = H / shown.size();
        for (int li = 0; li < shown.size(); li++) {
            drawLane(shown.get(li), buf, m, li * laneH, laneH);
        }
        ps.popPose();
    }

    private static double distToLane(LaneGeometry g, double x, double z) {
        return Math.abs(g.lat(x, z)) + Math.max(0, -g.s(x, z) - 8) * 0.1;
    }

    private void drawLane(PinsetterBlockEntity lane, MultiBufferSource buf, Matrix4f m, int y0, int h) {
        BowlingGame game = lane.game();
        rect(buf, m, 0, y0, W, y0 + 11, 0xFF1F6FD1, 1);
        text(buf, m, OilPattern.get(lane.oilPattern()).name(), 4, y0 + 2, 0xFFFFFFFF);
        String res = lane.lastResult();
        if (!res.isEmpty()) {
            text(buf, m, res, W - 4 - font.width(res), y0 + 2, 0xFFFFD34A);
        }
        if (game.bowlers.isEmpty()) {
            text(buf, m, "Lane open - grab a ball!", 4, y0 + 18, 0xFF9FC7FF);
            return;
        }
        int rows = Math.min(3, game.bowlers.size());
        int rowH = Math.min(22, (h - 13) / rows);
        for (int k = 0; k < rows; k++) {
            BowlingGame.Bowler b = game.bowlers.get(game.bowlers.size() - rows + k);
            int y = y0 + 13 + k * rowH;
            boolean current = b.id.equals(game.current);
            rect(buf, m, 0, y, 78, y + rowH - 2, current ? 0xFF2D5AA8 : 0xFF16305E, 1);
            text(buf, m, font.plainSubstrByWidth(b.name, 74), 3, y + 2, current ? 0xFFFFE27A : 0xFFFFFFFF);
            if (b.lastGame >= 0) {
                text(buf, m, "last " + b.lastGame, 3, y + 11, 0xFF8FB6EA);
            }
            String[][] marks = BowlingGame.frameMarks(b.rolls);
            int[] totals = BowlingGame.frameTotals(b.rolls);
            for (int f = 0; f < 10; f++) {
                int fx = 80 + f * 38, fw = f < 9 ? 38 : 46;
                rect(buf, m, fx, y, fx + 1, y + rowH - 2, 0xFF5FA8FF, 2);
                String[] mk = marks[f];
                for (int bi = 0; bi < mk.length; bi++) {
                    String s = mk[bi];
                    if (!s.isEmpty()) {
                        int bx = fx + fw - (mk.length - bi) * 11;
                        int col = s.equals("X") ? 0xFFFFD34A : s.equals("/") ? 0xFF7FFFB0 : s.equals("F") ? 0xFFFF5050 : 0xFFFFFFFF;
                        text(buf, m, s, bx + 5 - font.width(s) / 2, y + 2, col);
                    }
                }
                if (totals[f] >= 0) {
                    String t = Integer.toString(totals[f]);
                    text(buf, m, t, fx + fw / 2 - font.width(t) / 2, y + 11, 0xFFE6F2FF);
                }
            }
            rect(buf, m, 80 + 9 * 38 + 46, y, 80 + 9 * 38 + 47, y + rowH - 2, 0xFF5FA8FF, 2);
            String total = Integer.toString(BowlingGame.total(b.rolls));
            text(buf, m, total, W - 3 - font.width(total), y + 6, 0xFFFFFFFF);
        }
    }

    private void text(MultiBufferSource buf, Matrix4f m, String s, int x, int y, int color) {
        Matrix4f mm = new Matrix4f(m).translate(0, 0, 0.6f);
        font.drawInBatch(s, x, y, color, false, mm, buf, Font.DisplayMode.NORMAL, 0, FULL);
    }

    private static void rect(MultiBufferSource buf, Matrix4f m, float x0, float y0, float x1, float y1, int argb, int layer) {
        VertexConsumer vc = buf.getBuffer(RenderType.textBackground());
        float z = 0.15f * layer;
        float a = (argb >>> 24) / 255f, r = (argb >> 16 & 255) / 255f, g = (argb >> 8 & 255) / 255f, b = (argb & 255) / 255f;
        // both windings so it shows regardless of culling
        float[][] quad = {{x0, y0}, {x0, y1}, {x1, y1}, {x1, y0}};
        for (int k = 0; k < 4; k++) {
            vc.vertex(m, quad[k][0], quad[k][1], z).color(r, g, b, a).uv2(FULL).endVertex();
        }
        for (int k = 3; k >= 0; k--) {
            vc.vertex(m, quad[k][0], quad[k][1], z).color(r, g, b, a).uv2(FULL).endVertex();
        }
    }

    @Override
    public boolean shouldRenderOffScreen(ScoringMonitorBlockEntity be) {
        return true;
    }
}
