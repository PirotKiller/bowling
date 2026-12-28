package me.pirot.bowling.item;

import me.pirot.bowling.registry.ModItems;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Ball skins (same order as tools/assetgen/balls.py SKINS and the item model overrides)
 * with realistic default specs. Hook 1-10 = coverstock strength, Length 1-10 = how far the
 * ball skids before it reads the lane (1 = early/smooth, 10 = long/angular).
 */
public final class BallSkins {
    public record Skin(String id, int weight, float hook, float length) {
    }

    public static final List<Skin> SKINS = List.of(
            new Skin("house_red", 8, 2.0f, 8.5f),
            new Skin("house_orange", 9, 2.0f, 8.5f),
            new Skin("house_yellow", 10, 2.0f, 8.5f),
            new Skin("house_green", 11, 2.0f, 8.5f),
            new Skin("house_blue", 12, 2.0f, 8.5f),
            new Skin("house_purple", 13, 2.0f, 8.5f),
            new Skin("house_pink", 14, 2.0f, 8.5f),
            new Skin("house_black", 16, 2.0f, 8.5f),
            new Skin("motiv_jackal", 15, 9.0f, 4.0f),
            new Skin("motiv_jackal_ghost", 15, 8.5f, 3.5f),
            new Skin("motiv_jackal_onyx", 15, 9.5f, 3.0f),
            new Skin("motiv_apex_jackal", 15, 8.0f, 6.0f),
            new Skin("storm_ice_black_white_gold", 15, 1.5f, 9.0f),
            new Skin("storm_ice_ocean_blue_white", 15, 1.5f, 9.0f),
            new Skin("storm_ice_teal_silver_graphite", 15, 1.5f, 9.0f),
            new Skin("storm_pitch_black", 15, 4.5f, 2.5f)
    );

    public static final String SKIN = "Skin", WEIGHT = "Weight", HOOK = "Hook", LENGTH = "Length";

    private BallSkins() {
    }

    public static ItemStack create(int skin) {
        Skin s = SKINS.get(Mth.clamp(skin, 0, SKINS.size() - 1));
        ItemStack stack = new ItemStack(ModItems.BOWLING_BALL.get());
        CompoundTag tag = stack.getOrCreateTag();
        tag.putInt(SKIN, skin);
        tag.putInt(WEIGHT, s.weight());
        tag.putFloat(HOOK, s.hook());
        tag.putFloat(LENGTH, s.length());
        return stack;
    }

    public static int skin(ItemStack stack) {
        CompoundTag t = stack.getTag();
        return t == null ? 0 : Mth.clamp(t.getInt(SKIN), 0, SKINS.size() - 1);
    }

    public static Skin defaults(ItemStack stack) {
        return SKINS.get(skin(stack));
    }

    public static int weight(ItemStack stack) {
        CompoundTag t = stack.getTag();
        return t != null && t.contains(WEIGHT) ? Mth.clamp(t.getInt(WEIGHT), 6, 16) : defaults(stack).weight();
    }

    public static float hook(ItemStack stack) {
        CompoundTag t = stack.getTag();
        return t != null && t.contains(HOOK) ? Mth.clamp(t.getFloat(HOOK), 1, 10) : defaults(stack).hook();
    }

    public static float length(ItemStack stack) {
        CompoundTag t = stack.getTag();
        return t != null && t.contains(LENGTH) ? Mth.clamp(t.getFloat(LENGTH), 1, 10) : defaults(stack).length();
    }

    public static void apply(ItemStack stack, int skin, int weight, float hook, float length) {
        CompoundTag tag = stack.getOrCreateTag();
        tag.putInt(SKIN, Mth.clamp(skin, 0, SKINS.size() - 1));
        tag.putInt(WEIGHT, Mth.clamp(weight, 6, 16));
        tag.putFloat(HOOK, Mth.clamp(Math.round(hook * 2) / 2f, 1, 10));
        tag.putFloat(LENGTH, Mth.clamp(Math.round(length * 2) / 2f, 1, 10));
    }
}
