package me.pirot.bowling.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import me.pirot.bowling.block.MachineBlock;
import me.pirot.bowling.block.entity.BallHolderBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.item.ItemStack;

/** Balls sitting on a ball return's rail or in a rack. */
public class BallHolderRenderer<T extends BallHolderBlockEntity> implements BlockEntityRenderer<T> {
    public BallHolderRenderer(BlockEntityRendererProvider.Context ctx) {
    }

    @Override
    public void render(T be, float partial, PoseStack ps, MultiBufferSource buf, int light, int overlay) {
        ps.pushPose();
        RenderUtil.faceBlock(ps, be.getBlockState().getValue(MachineBlock.FACING));
        for (int i = 0; i < be.balls().size(); i++) {
            ItemStack stack = be.balls().get(i);
            if (stack.isEmpty() || !be.visible(i)) {
                continue;
            }
            float[] p = be.slotPosition(i);
            ps.pushPose();
            ps.translate(p[0] / 16f, p[1] / 16f, p[2] / 16f);
            ps.mulPose(Axis.YP.rotationDegrees(i * 67f + 20f));
            ps.mulPose(Axis.XP.rotationDegrees(i * 31f));
            RenderUtil.renderCentred(stack, ps, buf, light, be.getLevel(), i);
            ps.popPose();
        }
        ps.popPose();
    }

    @Override
    public boolean shouldRenderOffScreen(T be) {
        return true;
    }
}
