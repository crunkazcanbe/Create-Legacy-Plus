package nl.melonstudios.create.schematics.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.resources.I18n;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.gui.style.CreateGui;
import nl.melonstudios.create.gui.style.ScrollInput;
import nl.melonstudios.create.init.ItemInit;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.io.IOException;
import java.util.Arrays;

/** Create's SchematicEditScreen (MIT, simibubi/Create): Shift-R-Click a schematic to type its exact position, rotation and mirror */
@SideOnly(Side.CLIENT)
public class GuiSchematicEdit extends GuiScreen {
    /** schematic_edit.png SCHEMATIC (0,0 192x123), own art */
    private static final int W = 192, H = 123;
    private GuiTextField xIn, yIn, zIn;
    private ScrollInput rotationArea, mirrorArea;
    private int x, y;

    public static void open() {
        if (SchematicHandler.isActive()) Minecraft.getMinecraft().displayGuiScreen(new GuiSchematicEdit());
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        x = (width - W) / 2 - 6;
        y = (height - H) / 2;
        SchematicTransformation t = SchematicHandler.getTransformation();
        BlockPos anchor = t.getAnchor();
        if (!SchematicHandler.isDeployed()) anchor = mc.player.getPosition();
        xIn = field(x + 50, anchor.getX());
        yIn = field(x + 90, anchor.getY());
        zIn = field(x + 130, anchor.getZ());
        rotationArea = new ScrollInput(x + 45, y + 43, 118, 18).titled(I18n.format("create.schematic.rotation")).options(Arrays.asList(
                I18n.format("create.schematic.rotation.none"), I18n.format("create.schematic.rotation.cw90"),
                I18n.format("create.schematic.rotation.cw180"), I18n.format("create.schematic.rotation.cw270")))
                .setState(t.getRotation().ordinal());
        mirrorArea = new ScrollInput(x + 45, y + 65, 118, 18).titled(I18n.format("create.schematic.mirror")).options(Arrays.asList(
                I18n.format("create.schematic.mirror.none"), I18n.format("create.schematic.mirror.leftRight"),
                I18n.format("create.schematic.mirror.frontBack"))).setState(t.getMirror().ordinal());
    }

    private GuiTextField field(int fx, int value) {
        GuiTextField f = new GuiTextField(0, fontRenderer, fx, y + 26, 34, 10);
        f.setText(Integer.toString(value));
        f.setEnableBackgroundDrawing(false);
        f.setTextColor(-1);
        f.setMaxStringLength(8);
        f.setValidator(s -> s != null && s.matches("-?\\d*"));
        return f;
    }

    @Override public void onGuiClosed() { Keyboard.enableRepeatEvents(false); }
    @Override public boolean doesGuiPauseGame() { return false; }

    private boolean overConfirm(int mx, int my) { return mx >= x + W - 33 && my >= y + H - 26 && mx < x + W - 15 && my < y + H - 8; }

    @Override
    public void drawScreen(int mx, int my, float pt) {
        drawDefaultBackground();
        CreateGui.blit(CreateGui.tex("schematic_edit"), x, y, 0, 0, W, H);
        String title = SchematicHandler.isActive() ? mc.player.getHeldItemMainhand().getDisplayName() : "";
        fontRenderer.drawString(title, x + (W - 8 - fontRenderer.getStringWidth(title)) / 2, y + 4, 0x505050);
        fontRenderer.drawStringWithShadow(I18n.format("create.schematic.position"), x + 10, y + 26, 0xFFFFFF);
        fontRenderer.drawStringWithShadow(I18n.format("create.schematic.rotation"), x + 10, y + 48, 0xFFFFFF);
        fontRenderer.drawStringWithShadow(I18n.format("create.schematic.mirror"), x + 10, y + 70, 0xFFFFFF);
        xIn.drawTextBox(); yIn.drawTextBox(); zIn.drawTextBox();
        String[] rot = {"create.schematic.rotation.none", "create.schematic.rotation.cw90", "create.schematic.rotation.cw180", "create.schematic.rotation.cw270"};
        String[] mir = {"create.schematic.mirror.none", "create.schematic.mirror.leftRight", "create.schematic.mirror.frontBack"};
        fontRenderer.drawStringWithShadow(I18n.format(rot[rotationArea.getState()]), x + 50, y + 48, 0xFFFFFF);
        fontRenderer.drawStringWithShadow(I18n.format(mir[mirrorArea.getState()]), x + 50, y + 70, 0xFFFFFF);
        CreateGui.button(overConfirm(mx, my) ? (Mouse.isButtonDown(0) ? 2 : 1) : 0, x + W - 33, y + H - 26);
        CreateGui.icon(CreateGui.I_CONFIRM, x + W - 32, y + H - 25);
        CreateGui.bigItem(new ItemStack(ItemInit.SCHEMATIC), x + W + 6, y + H - 40, 3F);
        super.drawScreen(mx, my, pt);
        if (rotationArea.isHovered(mx, my)) CreateGui.tooltip(this, rotationArea.tooltip(), mx, my);
        if (mirrorArea.isHovered(mx, my)) CreateGui.tooltip(this, mirrorArea.tooltip(), mx, my);
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) return;
        int mx = Mouse.getEventX() * width / mc.displayWidth, my = height - Mouse.getEventY() * height / mc.displayHeight - 1;
        if (!rotationArea.scroll(mx, my, wheel, isShiftKeyDown())) mirrorArea.scroll(mx, my, wheel, isShiftKeyDown());
        for (GuiTextField f : new GuiTextField[]{xIn, yIn, zIn}) {
            if (mx < f.x || my < f.y - 2 || mx >= f.x + f.width || my >= f.y + 12) continue;
            try { f.setText(Integer.toString(Integer.parseInt(f.getText()) + Integer.signum(wheel) * (isShiftKeyDown() ? 10 : 1))); } catch (NumberFormatException ignored) { }
        }
    }

    @Override
    protected void keyTyped(char c, int key) throws IOException {
        if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) { confirm(); return; }
        if (key == Keyboard.KEY_TAB) {
            GuiTextField[] fs = {xIn, yIn, zIn};
            for (int i = 0; i < 3; i++) if (fs[i].isFocused()) { fs[i].setFocused(false); fs[(i + 1) % 3].setFocused(true); return; }
            xIn.setFocused(true);
            return;
        }
        if (xIn.textboxKeyTyped(c, key) || yIn.textboxKeyTyped(c, key) || zIn.textboxKeyTyped(c, key)) return;
        super.keyTyped(c, key);
    }

    @Override
    protected void mouseClicked(int mx, int my, int button) throws IOException {
        if (button == 0 && overConfirm(mx, my)) {
            mc.getSoundHandler().playSound(PositionedSoundRecord.getMasterRecord(SoundEvents.UI_BUTTON_CLICK, 1F));
            confirm();
            return;
        }
        xIn.mouseClicked(mx, my, button); yIn.mouseClicked(mx, my, button); zIn.mouseClicked(mx, my, button);
        super.mouseClicked(mx, my, button);
    }

    @Override public void updateScreen() { xIn.updateCursorCounter(); yIn.updateCursorCounter(); zIn.updateCursorCounter(); }

    /** Create's SchematicEditScreen.onClose: re-init the hologram there, sync, deploy */
    private void confirm() {
        try {
            BlockPos pos = new BlockPos(Integer.parseInt(xIn.getText()), Integer.parseInt(yIn.getText()), Integer.parseInt(zIn.getText()));
            if (SchematicHandler.isActive() && SchematicHandler.getBounds() != null) {
                SchematicHandler.getTransformation().init(pos, Rotation.values()[rotationArea.getState()], Mirror.values()[mirrorArea.getState()], SchematicHandler.getBounds());
                SchematicHandler.markDirty();
                SchematicHandler.deploy();
            }
        } catch (NumberFormatException ignored) { }
        mc.displayGuiScreen(null);
    }
}
