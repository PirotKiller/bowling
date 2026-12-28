package me.pirot.bowling.client.screen;

import me.pirot.bowling.BowlingMod;
import me.pirot.bowling.block.entity.OilMachineBlockEntity;
import me.pirot.bowling.lane.OilPattern;
import me.pirot.bowling.network.LaneActionPacket;
import me.pirot.bowling.network.ModNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Lane machine console: pick a pattern (lane graph preview) and run it. */
public class OilMachineScreen extends Screen {
    private static final ResourceLocation TEX = BowlingMod.id("textures/gui/oil_machine.png");
    private static final int W = 176, H = 166;
    private final BlockPos pos;
    private int left, top, pattern = -1;
    private Button start;

    public OilMachineScreen(BlockPos pos) {
        super(Component.translatable("block.bowling.oil_machine"));
        this.pos = pos;
    }

    private OilMachineBlockEntity machine() {
        return Minecraft.getInstance().level != null
                && Minecraft.getInstance().level.getBlockEntity(pos) instanceof OilMachineBlockEntity be ? be : null;
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        OilMachineBlockEntity be = machine();
        if (pattern < 0) {
            pattern = be == null ? 0 : be.pattern();
        }
        addRenderableWidget(Button.builder(Component.literal("<"), b -> cycle(-1)).bounds(left + 8, top + 116, 30, 20).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> cycle(1)).bounds(left + 42, top + 116, 30, 20).build());
        start = addRenderableWidget(Button.builder(Component.literal("Condition Lane"), b ->
                        ModNetwork.CHANNEL.sendToServer(new LaneActionPacket(pos, LaneActionPacket.OIL_START, 0)))
                .bounds(left + 78, top + 116, 90, 20).build());
    }

    private void cycle(int d) {
        pattern = Math.floorMod(pattern + d, OilPattern.ALL.size());
        ModNetwork.CHANNEL.sendToServer(new LaneActionPacket(pos, LaneActionPacket.OIL_SET_PATTERN, pattern));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderBackground(g);
        OilMachineBlockEntity be = machine();
        if (be == null) {
            onClose();
            return;
        }
        OilPattern p = OilPattern.get(pattern);
        g.blit(TEX, left, top, 0, 0, W, H);
        g.drawString(font, title, left + 8, top + 6, 0x404040, false);
        g.blit(BowlingMod.id("textures/gui/oil_pattern/" + p.id() + ".png"), left + 9, top + 19, 0, 0, 128, 40, 128, 40);
        g.blit(TEX, left + 149, top + 19, 176, 0, 18, 40);
        g.drawString(font, p.name(), left + 12, top + 67, 0xFFFFFF, false);
        g.drawString(font, String.format("Length %.0f ft   Volume %.2f mL", p.lengthFt(), p.volumeMl()), left + 12, top + 77, 0xB8C7D9, false);
        boolean lane = be.findLane() != null;
        g.drawString(font, String.format("Ratio %.2f:1", p.ratio()), left + 12, top + 87, 0xB8C7D9, false);
        g.drawString(font, lane ? "Lane found" : "No lane here", left + 100, top + 87, lane ? 0x7FFFB0 : 0xFF6B6B, false);
        float prog = be.runProgress();
        if (prog > 0) {
            g.blit(TEX, left + 9, top + 103, 0, 166, (int) (158 * prog), 6);
        }
        start.active = !be.running() && lane;
        start.setMessage(Component.literal(be.running() ? "Running..." : "Condition Lane"));
        super.render(g, mouseX, mouseY, partial);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
