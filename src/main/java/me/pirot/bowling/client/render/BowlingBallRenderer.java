package me.pirot.bowling.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import me.pirot.bowling.entity.BowlingBallEntity;
import me.pirot.bowling.lane.BallPhysics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import org.joml.Quaternionf;

public class BowlingBallRenderer extends EntityRenderer<BowlingBallEntity> {
    public BowlingBallRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.09f;
        this.shadowStrength = 0.6f;
    }

    @Override
    public void render(BowlingBallEntity ball, float yaw, float partial, PoseStack ps, MultiBufferSource buf, int light) {
        ps.pushPose();
        ps.translate(0, BallPhysics.RADIUS, 0);
        ps.mulPose(new Quaternionf(ball.prevRot).slerp(ball.rot, partial));
        RenderUtil.renderCentred(ball.getItem(), ps, buf, light, ball.level(), ball.getId());
        ps.popPose();
        super.render(ball, yaw, partial, ps, buf, light);
    }

    @Override
    public ResourceLocation getTextureLocation(BowlingBallEntity ball) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
