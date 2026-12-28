package me.pirot.bowling.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import me.pirot.bowling.block.OilMachineBlock;
import me.pirot.bowling.block.entity.OilMachineBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;

/** While the machine runs, its block is hidden and drawn here walking down the lane and back. */
public class OilMachineRenderer implements BlockEntityRenderer<OilMachineBlockEntity> {
    public OilMachineRenderer(BlockEntityRendererProvider.Context ctx) {
    }

    @Override
    public void render(OilMachineBlockEntity be, float partial, PoseStack ps, MultiBufferSource buf, int light, int overlay) {
        if (!be.running() || be.getLevel() == null) {
            return;
        }
        double off = be.offsetAt(partial);
        Direction d = be.travelDir();
        BlockState state = be.getBlockState().setValue(OilMachineBlock.RUNNING, false);
        BlockPos at = BlockPos.containing(be.getBlockPos().getX() + 0.5 + d.getStepX() * off, be.getBlockPos().getY() + 0.5,
                be.getBlockPos().getZ() + 0.5 + d.getStepZ() * off);
        ps.pushPose();
        ps.translate(d.getStepX() * off, 0, d.getStepZ() * off);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state, ps, buf,
                LevelRenderer.getLightColor(be.getLevel(), at), OverlayTexture.NO_OVERLAY, ModelData.EMPTY, RenderType.cutout());
        ps.popPose();
    }

    @Override
    public boolean shouldRenderOffScreen(OilMachineBlockEntity be) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 96;
    }
}
