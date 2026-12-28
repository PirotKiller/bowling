package me.pirot.bowling.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import me.pirot.bowling.BowlingMod;
import me.pirot.bowling.block.PinsetterBlock;
import me.pirot.bowling.block.entity.PinsetterBlockEntity;
import me.pirot.bowling.client.ClientSetup;
import me.pirot.bowling.lane.LaneGeometry;
import me.pirot.bowling.lane.LaneOil;
import me.pirot.bowling.lane.PinPhysics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Draws the moving sweep + setting table, the ten pins and the oil on the lane. */
public class PinsetterRenderer implements BlockEntityRenderer<PinsetterBlockEntity> {
    private static final ResourceLocation OIL = BowlingMod.id("block/lane/oil_sheen");

    public PinsetterRenderer(BlockEntityRendererProvider.Context ctx) {
    }

    @Override
    public void render(PinsetterBlockEntity be, float partial, PoseStack ps, MultiBufferSource buf, int light, int overlay) {
        Level level = be.getLevel();
        if (level == null) {
            return;
        }
        Direction facing = be.getBlockState().getValue(PinsetterBlock.FACING);
        float[] a = PinsetterBlockEntity.anim(be.phase(), be.progress(partial));

        // sweep bar + setting table
        ps.pushPose();
        RenderUtil.faceBlock(ps, facing);
        ps.pushPose();
        ps.translate(0, a[0] / 16f, a[1] / 16f);
        RenderUtil.renderBlockModel(ClientSetup.SWEEP_MODEL, ps, buf, light, overlay);
        ps.popPose();
        ps.pushPose();
        ps.translate(0, a[2] / 16f, 0);
        RenderUtil.renderBlockModel(ClientSetup.TABLE_MODEL, ps, buf, light, overlay);
        ps.popPose();
        ps.popPose();

        renderPins(be, level, partial, a[2], ps, buf);
        renderOil(be, level, ps, buf);
    }

    private void renderPins(PinsetterBlockEntity be, Level level, float partial, float tableY, PoseStack ps, MultiBufferSource buf) {
        LaneGeometry g = be.geometry();
        BlockPos origin = be.getBlockPos();
        Vector3f p = new Vector3f();
        Quaternionf q = new Quaternionf();
        for (int i = 0; i < PinPhysics.PINS; i++) {
            int state = be.clientState[i];
            if (state == PinPhysics.GONE) {
                continue;
            }
            if (state == PinPhysics.TABLE) {
                Vec3 spot = g.spotWorld(i);
                p.set((float) (spot.x - origin.getX()), (float) (spot.y - origin.getY() + PinPhysics.COM_HEIGHT + tableY / 16f),
                        (float) (spot.z - origin.getZ()));
                q.identity();
            } else {
                be.prevPos[i].lerp(be.curPos[i], partial, p);
                be.prevRot[i].slerp(be.curRot[i], partial, q);
            }
            int pinLight = LevelRenderer.getLightColor(level, BlockPos.containing(origin.getX() + p.x, origin.getY() + p.y, origin.getZ() + p.z));
            ps.pushPose();
            ps.translate(p.x, p.y, p.z);
            ps.mulPose(q);
            ps.translate(0, PinPhysics.MODEL_CENTRE_OFFSET, 0);
            RenderUtil.renderCentred(RenderUtil.pinStack(), ps, buf, pinLight, level, i);
            ps.popPose();
        }
    }

    private void renderOil(PinsetterBlockEntity be, Level level, PoseStack ps, MultiBufferSource buf) {
        LaneOil oil = be.oil();
        LaneGeometry g = be.geometry();
        BlockPos origin = be.getBlockPos();
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(OIL);
        VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS));
        Matrix4f m = ps.last().pose();
        Matrix3f n = ps.last().normal();
        final int groups = 13;
        for (int row = 0; row < LaneOil.ROWS; row++) {
            double scale = g.oilScale();
            double s0 = row * LaneGeometry.FT / scale, s1 = Math.min(g.headS - 0.15, (row + 1) * LaneGeometry.FT / scale);
            if (s1 <= s0) {
                break;
            }
            int rowLight = LevelRenderer.getLightColor(level, BlockPos.containing(g.worldX(s0, 0), g.laneY + 0.1, g.worldZ(s0, 0)));
            float v0 = sprite.getV((row % 3) / 3f * 16f), v1 = sprite.getV((row % 3 + 1) / 3f * 16f);
            for (int c = 0; c < groups; c++) {
                float sum = 0;
                for (int b = c * 3; b < c * 3 + 3; b++) {
                    sum += oil.get(b, row);
                }
                float alpha = Math.min(0.34f, sum / 3f * 0.36f);
                if (alpha < 0.015f) {
                    continue;
                }
                double latHi = 0.5 - c * 3 / 39.0, latLo = 0.5 - (c * 3 + 3) / 39.0;
                float u0 = sprite.getU(c / (float) groups * 16f), u1 = sprite.getU((c + 1) / (float) groups * 16f);
                vertex(vc, m, n, g, origin, s0, latLo, u0, v1, alpha, rowLight);
                vertex(vc, m, n, g, origin, s1, latLo, u0, v0, alpha, rowLight);
                vertex(vc, m, n, g, origin, s1, latHi, u1, v0, alpha, rowLight);
                vertex(vc, m, n, g, origin, s0, latHi, u1, v1, alpha, rowLight);
            }
        }
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, Matrix3f n, LaneGeometry g, BlockPos o,
                               double s, double lat, float u, float v, float alpha, int light) {
        float x = (float) (g.worldX(s, lat) - o.getX());
        float z = (float) (g.worldZ(s, lat) - o.getZ());
        float y = (float) (g.laneY - o.getY() + 0.004);
        vc.vertex(m, x, y, z).color(1f, 1f, 1f, alpha).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(light).normal(n, 0, 1, 0).endVertex();
    }

    @Override
    public boolean shouldRenderOffScreen(PinsetterBlockEntity be) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 96;
    }
}
