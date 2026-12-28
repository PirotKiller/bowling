package me.pirot.bowling.item;

import me.pirot.bowling.lane.OilPattern;
import me.pirot.bowling.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** A pattern sheet; use it on a lane conditioning machine to load that pattern. */
public class OilPatternCardItem extends Item {
    public static final String PATTERN = "Pattern";

    public OilPatternCardItem(Properties props) {
        super(props);
    }

    public static ItemStack create(int pattern) {
        ItemStack stack = new ItemStack(ModItems.OIL_PATTERN_CARD.get());
        stack.getOrCreateTag().putInt(PATTERN, pattern);
        return stack;
    }

    public static int pattern(ItemStack stack) {
        return stack.getTag() == null ? 0 : Math.floorMod(stack.getTag().getInt(PATTERN), OilPattern.ALL.size());
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable("item.bowling.oil_pattern_card")
                .append(": ")
                .append(Component.translatable("pattern.bowling." + OilPattern.get(pattern(stack)).id()));
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        OilPattern p = OilPattern.get(pattern(stack));
        tip.add(Component.literal(String.format("%.0f ft, %.2f mL, %.2f:1", p.lengthFt(), p.volumeMl(), p.ratio()))
                .withStyle(ChatFormatting.GRAY));
        tip.add(Component.literal("Use on a Lane Conditioning Machine").withStyle(ChatFormatting.DARK_GRAY));
    }
}
