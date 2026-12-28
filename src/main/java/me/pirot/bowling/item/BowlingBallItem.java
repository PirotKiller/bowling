package me.pirot.bowling.item;

import me.pirot.bowling.block.entity.PinsetterBlockEntity;
import me.pirot.bowling.entity.BowlingBallEntity;
import me.pirot.bowling.lane.LaneGeometry;
import me.pirot.bowling.lane.LaneRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Hold use to swing back (longer = faster), release to throw. Sneak while throwing for a
 * straight spare shot. Your main arm (Options > Skin Customization) sets the hand you bowl with.
 */
public class BowlingBallItem extends Item {
    public static final int FULL_CHARGE = 26;

    public BowlingBallItem(Properties props) {
        super(props);
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable("skin.bowling." + BallSkins.defaults(stack).id());
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.literal(BallSkins.weight(stack) + " lb").withStyle(ChatFormatting.GRAY));
        tip.add(Component.literal(String.format("Hook %.1f / 10", BallSkins.hook(stack))).withStyle(ChatFormatting.AQUA));
        float len = BallSkins.length(stack);
        String feel = len < 4 ? "early, smooth" : len < 7 ? "medium" : "long, angular";
        tip.add(Component.literal(String.format("Length %.1f / 10 (%s)", len, feel)).withStyle(ChatFormatting.AQUA));
        tip.add(Component.literal("Hold use to swing, release to bowl. Sneak = spare shot").withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.SPEAR;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    public static double speedFor(int chargeTicks, int weightLb) {
        double power = Math.min(1.0, chargeTicks / (double) FULL_CHARGE);
        double speed = 5.2 + 4.3 * power;              // 11.6 .. 21.3 mph
        return speed * (1 + (15 - weightLb) * 0.008);   // lighter balls are a touch faster
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
        if (!level.isClientSide && entity instanceof Player player && level.getGameTime() % 2 == 0) {
            int charge = getUseDuration(stack) - remaining;
            int bars = Math.min(16, charge * 16 / FULL_CHARGE);
            double mph = speedFor(charge, BallSkins.weight(stack)) * 2.23694;
            player.displayClientMessage(Component.literal("Swing ")
                    .append(Component.literal("|".repeat(bars)).withStyle(ChatFormatting.GREEN))
                    .append(Component.literal("|".repeat(16 - bars)).withStyle(ChatFormatting.DARK_GRAY))
                    .append(Component.literal(String.format("  %.1f mph", mph)).withStyle(ChatFormatting.YELLOW)), true);
        }
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int remaining) {
        if (!(entity instanceof Player player)) {
            return;
        }
        int charge = getUseDuration(stack) - remaining;
        if (charge < 3 || level.isClientSide) {
            return;
        }
        double speed = speedFor(charge, BallSkins.weight(stack));
        boolean spareShot = player.isShiftKeyDown();
        double revs = spareShot ? 90 : 340;
        double axis = spareShot ? 10 : 45;
        int side = player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;

        Vec3 look = player.getLookAngle();
        double dx = look.x, dz = look.z;
        double len = Math.hypot(dx, dz);
        if (len < 1e-3) {
            return;
        }
        dx /= len;
        dz /= len;
        double rightX = -dz, rightZ = dx;
        double x = player.getX() + dx * 0.45 + rightX * 0.17 * side;
        double z = player.getZ() + dz * 0.45 + rightZ * 0.17 * side;

        boolean foul = false;
        PinsetterBlockEntity lane = LaneRegistry.find(level, x, player.getY(), z);
        if (lane != null) {
            LaneGeometry g = lane.geometry();
            foul = g.s(player.getX(), player.getZ()) > 0.05 && g.s(player.getX(), player.getZ()) < 3;
        }

        BowlingBallEntity ball = new BowlingBallEntity(level, stack.copy(), player);
        ball.setPos(x, player.getY(), z);
        ball.launch(dx, dz, speed, revs, axis, side, foul);
        level.addFreshEntity(ball);
        level.playSound(null, x, player.getY(), z, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.5f, 0.6f);
        player.displayClientMessage(Component.literal(String.format("Release: %.1f mph%s", speed * 2.23694,
                spareShot ? "  (spare shot)" : "")).withStyle(ChatFormatting.YELLOW), true);
        stack.shrink(1);
    }
}
