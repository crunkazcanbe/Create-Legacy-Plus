package nl.melonstudios.create.gui;

import net.minecraft.block.BlockRedstoneTorch;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.gui.style.CreateGui;
import nl.melonstudios.create.gui.style.ScrollInput;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.network.CreateLegacyPacketManager;
import nl.melonstudios.create.network.CreateLegacySPackets;
import nl.melonstudios.create.tileentity.redstone.TileEntityThresholdSwitch;
import org.lwjgl.input.Mouse;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Threshold Switch screen, laid out like Create's ThresholdSwitchScreen (MIT): 182x103 window, upper / lower threshold
 * scroll inputs at x+48, an items/stacks selector, the two redstone torches showing when the output is on, the watched
 * block in the footer slot, invert + confirm buttons, the switch drawn big beside the window. Settings are sent 20
 * ticks after the last change and again when the screen closes. Art: tools/gen_create_gui.py gen_threshold_switch.
 */
@SideOnly(Side.CLIENT)
public class GuiThresholdSwitch extends GuiScreen {
    private static final ResourceLocation TEX = CreateGui.tex("threshold_switch");
    private static final int W = 182, H = 103;
    /** icons.png index of 'flip' (tools/gen_create_gui.py ICON_ORDER / icons.txt) */
    private static final int I_FLIP = 14;

    private final TileEntityThresholdSwitch te;
    private final BlockPos pos;
    private final ItemStack rendered = new ItemStack(BlockInit.STOCKPILE_SWITCH);
    private ScrollInput onAbove, offBelow, inStacks;
    private int left, top, lastModification = -1, builtFor = -1;
    private boolean inverted;

    private GuiThresholdSwitch(TileEntityThresholdSwitch te) {
        this.te = te;
        this.pos = te.getPos();
        this.inverted = te.isInverted();
    }

    public static void open(TileEntityThresholdSwitch te) { Minecraft.getMinecraft().displayGuiScreen(new GuiThresholdSwitch(te)); }

    private boolean forItems() { return this.te.type == TileEntityThresholdSwitch.ITEM; }

    private int valueStep() {
        if (this.te.type == TileEntityThresholdSwitch.FLUID) return 1000;
        return this.inStacks != null && this.inStacks.getState() == 1 ? 64 : 1;
    }

    @Override
    public void initGui() {
        this.left = (this.width - W) / 2 - 20;      // Create: setWindowOffset(-20, 0)
        this.top = (this.height - H) / 2;
        this.build(this.onAbove != null ? this.onAbove.getState() : this.te.onWhenAbove,
                this.offBelow != null ? this.offBelow.getState() : this.te.offWhenBelow,
                this.inStacks != null ? this.inStacks.getState() : (this.te.inStacks ? 1 : 0));
    }

    /** (re)creates the inputs; their width depends on the target type (Create: 48 for items, 103 otherwise) */
    private void build(int above, int below, int stacks) {
        int x = this.left, y = this.top, w = forItems() ? 48 : 103;
        this.builtFor = this.te.type;
        this.inStacks = new ScrollInput(x + 100, y + 23, 52, 42).options(Arrays.asList("Items", "Stacks"))
                .titled("Measure items in").setState(stacks).calling(s -> this.lastModification = 0);
        this.onAbove = new ScrollInput(x + 48, y + 23, w, 18).titled("...at or above:")
                .stepFunction(signed -> Math.abs(signed) > 1 ? 10 * valueStep() : valueStep());
        this.offBelow = new ScrollInput(x + 48, y + 47, w, 18).titled("...at or below:")
                .stepFunction(signed -> Math.abs(signed) > 1 ? 10 * valueStep() : valueStep());
        this.onAbove.range(Integer.MIN_VALUE, Integer.MAX_VALUE).setState(above);
        this.offBelow.range(Integer.MIN_VALUE, Integer.MAX_VALUE).setState(below);
        this.onAbove.calling(state -> {               // keep lower < upper (Create's callbacks)
            this.lastModification = 0;
            int step = valueStep();
            if (this.offBelow.getState() / step == 0 && state / step == 0) return;
            if (this.offBelow.getState() / step >= state / step) this.offBelow.setState((state - step) / step * step);
        });
        this.offBelow.calling(state -> {
            this.lastModification = 0;
            int step = valueStep();
            if (this.onAbove.getState() / step == 0 && state / step == 0) return;
            if (this.onAbove.getState() / step <= state / step) this.onAbove.setState((state + step) / step * step);
        });
        this.updateInputBoxes();
    }

    /** Create's updateInputBoxes: ranges follow the container, values snap to the step */
    private void updateInputBoxes() {
        boolean items = forItems(), supported = this.te.type != TileEntityThresholdSwitch.UNSUPPORTED;
        int step = valueStep();
        this.inStacks.visible = items;
        this.onAbove.visible = this.offBelow.visible = supported;
        if (!supported) return;
        int min = this.te.currentMinLevel + step, max = Math.max(min, this.te.currentMaxLevel);
        this.onAbove.range(min, max);
        this.onAbove.setState(MathHelper.clamp(this.onAbove.getState() / step * step, min, max));
        min = this.te.currentMinLevel;
        max = Math.max(min, this.te.currentMaxLevel - step);
        this.offBelow.range(min, max);
        this.offBelow.setState(MathHelper.clamp(this.offBelow.getState() / step * step, min, max));
    }

    private String format(int value) {
        if (this.te.type == TileEntityThresholdSwitch.ITEM) return value + " " + (this.inStacks.getState() == 1 ? "Stacks" : "Items");
        return value + " Buckets";
    }

    @Override
    public void updateScreen() {
        if (this.mc.world.getTileEntity(this.pos) != this.te) { this.mc.displayGuiScreen(null); return; }
        if (this.builtFor != this.te.type) this.build(this.onAbove.getState(), this.offBelow.getState(), this.inStacks.getState());
        if (this.lastModification >= 0 && ++this.lastModification >= 20) {
            this.lastModification = -1;
            this.send(this.inverted);
        }
        this.updateInputBoxes();
    }

    @Override
    public void drawScreen(int mx, int my, float pt) {
        this.drawDefaultBackground();
        int x = this.left, y = this.top;
        CreateGui.blit(TEX, x, y, 0, 0, W, H);
        String title = "Threshold Switch";
        this.fontRenderer.drawString(title, x + W / 2 - this.fontRenderer.getStringWidth(title) / 2, y + 4, CreateGui.TITLE);

        int type = this.te.type;
        boolean items = type == TileEntityThresholdSwitch.ITEM;
        int inputV = items ? 105 : 129;
        CreateGui.blit(TEX, x + 44, y + 21, 0, inputV, 115, 22);
        CreateGui.blit(TEX, x + 44, y + 45, 0, inputV, 115, 22);
        int step = valueStep();
        if (items) {
            String suffix = this.inStacks.getState() == 0 ? "Items" : "Stacks";
            this.fontRenderer.drawStringWithShadow(suffix, x + 105, y + 28, 0xFFFFFF);
            this.fontRenderer.drawStringWithShadow(suffix, x + 105, y + 52, 0xFFFFFF);
        }
        boolean unsupported = type == TileEntityThresholdSwitch.UNSUPPORTED;
        this.fontRenderer.drawStringWithShadow("≥ " + (unsupported ? "" : items ? this.onAbove.getState() / step : format(this.onAbove.getState() / step)), x + 53, y + 28, 0xFFFFFF);
        this.fontRenderer.drawStringWithShadow("≤ " + (unsupported ? "" : items ? this.offBelow.getState() / step : format(this.offBelow.getState() / step)), x + 53, y + 52, 0xFFFFFF);

        // torches: the framed row is the one that matches the current output
        int torchX = x + 23, torchY = y + 24;
        boolean highlightTop = this.te.isInverted() ^ this.te.isPowered();
        CreateGui.blit(TEX, torchX - 3, torchY - 4 + (highlightTop ? 0 : 24), 0, 153, 24, 24);
        drawTorch(torchX, torchY, this.te.isInverted() ^ true);
        drawTorch(torchX, torchY + 24, this.te.isInverted() ^ false);

        // watched block in the footer slot
        int itemX = x + 13, itemY = y + 80;
        ItemStack display = displayItem();
        RenderHelper.enableGUIStandardItemLighting();
        this.itemRender.renderItemAndEffectIntoGUI(display.isEmpty() ? new ItemStack(Blocks.BARRIER) : display, itemX, itemY);
        RenderHelper.disableStandardItemLighting();

        // buttons: invert (flip) and confirm
        int by = y + H - 24, flipX = x + W - 62, okX = x + W - 33;
        drawButton(flipX, by, I_FLIP, mx, my);
        drawButton(okX, by, CreateGui.I_CONFIRM, mx, my);

        CreateGui.bigItem(this.rendered, x + W + 6, y + H - 56, 5F);

        for (ScrollInput in : new ScrollInput[]{this.onAbove, this.offBelow, this.inStacks})
            if (in.isHovered(mx, my)) {
                drawRect(in.x, in.y, in.x + in.w, in.y + 1, 0x60FFFFFF);
                CreateGui.tooltip(this, in.tooltip(), mx, my);
            }
        if (in(mx, my, itemX, itemY, 16, 16)) CreateGui.tooltip(this, slotTooltip(display, step), mx, my);
        for (int row = 0; row < 2; row++)
            if (in(mx, my, torchX, torchY + row * 26, 16, 16))
                CreateGui.tooltip(this, Collections.singletonList(TextFormatting.GOLD + ((row == 0) ^ this.te.isInverted() ? "Power on when..." : "Power off when...")), mx, my);
        if (in(mx, my, flipX, by, 18, 18)) CreateGui.tooltip(this, Collections.singletonList("Invert Signal"), mx, my);
        if (in(mx, my, okX, by, 18, 18)) CreateGui.tooltip(this, Collections.singletonList("Confirm"), mx, my);
        super.drawScreen(mx, my, pt);
    }

    private List<String> slotTooltip(ItemStack display, int step) {
        List<String> l = new ArrayList<>();
        if (display.isEmpty()) {
            l.add("Not attached to a block");
            return l;
        }
        l.add(display.getDisplayName());
        if (this.te.type == TileEntityThresholdSwitch.UNSUPPORTED) {
            l.add(TextFormatting.GRAY + "Incompatible block");
            return l;
        }
        l.add(TextFormatting.DARK_AQUA + "Currently " + format(Math.max(0, this.te.currentLevel) / step));
        if (this.te.currentMinLevel / step == 0) l.add(TextFormatting.GRAY + "(max. " + format(this.te.currentMaxLevel / step) + ")");
        else l.add(TextFormatting.GRAY + "(" + this.te.currentMinLevel / step + " to " + format(this.te.currentMaxLevel / step) + ")");
        return l;
    }

    private ItemStack displayItem() {
        IBlockState s = this.mc.world.getBlockState(this.pos.offset(this.te.getTarget()));
        Item item = Item.getItemFromBlock(s.getBlock());
        return item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item, 1, s.getBlock().damageDropped(s));
    }

    private static boolean in(int mx, int my, int x, int y, int w, int h) { return mx >= x && my >= y && mx < x + w && my < y + h; }

    private void drawButton(int bx, int by, int icon, int mx, int my) {
        boolean hov = in(mx, my, bx, by, 18, 18);
        CreateGui.button(hov ? (Mouse.isButtonDown(0) ? 2 : 1) : 0, bx, by);
        CreateGui.icon(icon, bx + 1, by + 1);
    }

    /** a redstone torch block model like Create's GuiGameElement (rotated -22.5 / 45, scale 20) */
    private void drawTorch(int x, int y, boolean lit) {
        IBlockState torch = (lit ? Blocks.REDSTONE_TORCH : Blocks.UNLIT_REDSTONE_TORCH).getDefaultState().withProperty(BlockRedstoneTorch.FACING, EnumFacing.UP);
        GlStateManager.pushMatrix();
        GlStateManager.translate(x + 8, y + 13, 150);
        GlStateManager.scale(20F, -20F, 20F);
        GlStateManager.rotate(-22.5F, 1F, 0F, 0F);
        GlStateManager.rotate(45F, 0F, 1F, 0F);
        GlStateManager.translate(-0.5F, -0.5F, -0.5F);
        this.mc.getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        GlStateManager.enableRescaleNormal();
        RenderHelper.enableStandardItemLighting();
        this.mc.getBlockRendererDispatcher().renderBlockBrightness(torch, 1F);
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableRescaleNormal();
        GlStateManager.popMatrix();
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) return;
        int mx = Mouse.getEventX() * this.width / this.mc.displayWidth, my = this.height - Mouse.getEventY() * this.height / this.mc.displayHeight - 1;
        for (ScrollInput in : new ScrollInput[]{this.onAbove, this.offBelow, this.inStacks})
            if (in.scroll(mx, my, wheel, isShiftKeyDown())) return;
    }

    @Override
    protected void mouseClicked(int mx, int my, int button) throws IOException {
        super.mouseClicked(mx, my, button);
        if (button != 0) return;
        int by = this.top + H - 24;
        if (in(mx, my, this.left + W - 62, by, 18, 18)) {
            click();
            this.inverted = !this.te.isInverted();
            this.send(this.inverted);
        } else if (in(mx, my, this.left + W - 33, by, 18, 18)) {
            click();
            this.mc.displayGuiScreen(null);
        }
    }

    private void click() { this.mc.getSoundHandler().playSound(PositionedSoundRecord.getMasterRecord(SoundEvents.UI_BUTTON_CLICK, 1F)); }

    private void send(boolean invert) {
        CreateLegacyPacketManager.sendToServer(CreateLegacySPackets.THRESHOLD_SWITCH.create(this.pos, this.offBelow.getState(),
                this.onAbove.getState(), invert, this.inStacks.getState() == 1));
    }

    /** Create: removed() always sends */
    @Override
    public void onGuiClosed() { this.send(this.inverted); }

    @Override
    public boolean doesGuiPauseGame() { return false; }
}
