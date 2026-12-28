package me.pirot.bowling.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import me.pirot.bowling.lane.LaneGeometry;
import me.pirot.bowling.registry.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.client.model.data.ModelData;

public final class RenderUtil {
    private static ItemStack pinStack;

    private RenderUtil() {
    }

    /** Rotate the pose so a model authored facing north lines up with {@code facing}. */
    public static void faceBlock(PoseStack ps, Direction facing) {
        ps.translate(0.5, 0, 0.5);
        ps.mulPose(Axis.YP.rotationDegrees(-LaneGeometry.modelYRot(facing)));
        ps.translate(-0.5, 0, -0.5);
    }

    public static ItemStack pinStack() {
        if (pinStack == null) {
            pinStack = new ItemStack(ModItems.BOWLING_PIN.get());
        }
        return pinStack;
    }

    /** Render an item model centred on the current pose origin (no display transform). */
    public static void renderCentred(ItemStack stack, PoseStack ps, MultiBufferSource buf, int light, Level level, int seed) {
        Minecraft.getInstance().getItemRenderer().renderStatic(stack, ItemDisplayContext.NONE, light,
                OverlayTexture.NO_OVERLAY, ps, buf, level, seed);
    }

    public static void renderBlockModel(ResourceLocation model, PoseStack ps, MultiBufferSource buf, int light, int overlay) {
        BakedModel baked = Minecraft.getInstance().getModelManager().getModel(model);
        Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(ps.last(),
                buf.getBuffer(RenderType.cutout()), null, baked, 1f, 1f, 1f, light, overlay, ModelData.EMPTY, RenderType.cutout());
    }
}
