package me.pirot.bowling.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import me.pirot.bowling.block.MachineBlock;
import me.pirot.bowling.block.entity.BallStationBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.item.ItemStack;

/** The ball clamped in the drill vise, grip facing up under the bit. */
public class BallStationRenderer implements BlockEntityRenderer<BallStationBlockEntity> {
    public BallStationRenderer(BlockEntityRendererProvider.Context ctx) {
    }

    @Override
    public void render(BallStationBlockEntity be, float partial, PoseStack ps, MultiBufferSource buf, int light, int overlay) {
        ItemStack ball = be.ball();
        if (ball.isEmpty()) {
            return;
        }
        ps.pushPose();
        RenderUtil.faceBlock(ps, be.getBlockState().getValue(MachineBlock.FACING));
        ps.translate(8 / 16f, 13.7f / 16f, 9 / 16f);
        ps.mulPose(Axis.XP.rotationDegrees(-90));
        RenderUtil.renderCentred(ball, ps, buf, light, be.getLevel(), 0);
        ps.popPose();
    }
}
