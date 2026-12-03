package nl.melonstudios.create.schematics.client;

import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.resources.I18n;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.gui.style.CreateGui;
import nl.melonstudios.create.init.ItemInit;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.io.IOException;
import java.util.Collections;

/** Create's SchematicPromptScreen (MIT, simibubi/Create): name the selection, then save it (Enter / confirm) or drop it */
@SideOnly(Side.CLIENT)
public class GuiSchematicPrompt extends GuiScreen {
    /** schematics.png SCHEMATIC_PROMPT (0,106 213x79) */
    private static final int W = 213, H = 79, V = 106;
    private GuiTextField nameField;
    private int x, y;

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        x = (width - W) / 2;
        y = (height - H) / 2;
        nameField = new GuiTextField(0, fontRenderer, x + 49, y + 26, 131, 10);
        nameField.setTextColor(-1);
        nameField.setEnableBackgroundDrawing(false);
        nameField.setMaxStringLength(35);
        nameField.setFocused(true);
        nameField.setText(I18n.format("create.schematicAndQuill.fallbackName"));
        nameField.setCursorPositionEnd();
        nameField.setSelectionPos(0);
    }

    @Override
    public void onGuiClosed() { Keyboard.enableRepeatEvents(false); }

    @Override
    public boolean doesGuiPauseGame() { return false; }

    private boolean over(int mx, int my, int bx, int by) { return mx >= x + bx && my >= y + by && mx < x + bx + 18 && my < y + by + 18; }

    @Override
    public void drawScreen(int mx, int my, float pt) {
        drawDefaultBackground();
        CreateGui.blit(GuiSchematicBase.SHEET, x, y, 0, V, W, H);
        String title = I18n.format("create.schematicAndQuill.title");
        fontRenderer.drawString(title, x + (W - 8 - fontRenderer.getStringWidth(title)) / 2, y + 4, 0x505050);
        CreateGui.bigItem(new ItemStack(ItemInit.SCHEMATIC), x + 22, y + 24, 1F);
        CreateGui.bigItem(new ItemStack(ItemInit.SCHEMATIC_AND_QUILL), x + W + 6, y + H - 38, 3F);
        nameField.drawTextBox();
        boolean down = Mouse.isButtonDown(0);
        CreateGui.button(over(mx, my, 7, 53) ? (down ? 2 : 1) : 0, x + 7, y + 53);
        CreateGui.icon(CreateGui.I_TRASH, x + 8, y + 54);
        CreateGui.button(over(mx, my, 158, 53) ? (down ? 2 : 1) : 0, x + 158, y + 53);
        CreateGui.icon(CreateGui.I_CONFIRM, x + 159, y + 54);
        super.drawScreen(mx, my, pt);
        if (over(mx, my, 7, 53)) CreateGui.tooltip(this, Collections.singletonList(I18n.format("create.action.discard")), mx, my);
        if (over(mx, my, 158, 53)) CreateGui.tooltip(this, Collections.singletonList(I18n.format("create.action.saveToFile")), mx, my);
    }

    @Override
    protected void keyTyped(char c, int key) throws IOException {
        if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) {
            confirm();
            return;
        }
        if (key == Keyboard.KEY_ESCAPE) {
            mc.displayGuiScreen(null);
            return;
        }
        nameField.textboxKeyTyped(c, key);
    }

    @Override
    protected void mouseClicked(int mx, int my, int button) throws IOException {
        if (button == 0 && over(mx, my, 158, 53)) { click(); confirm(); return; }
        if (button == 0 && over(mx, my, 7, 53)) {
            click();
            SchematicAndQuillHandler.discard();
            mc.displayGuiScreen(null);
            return;
        }
        nameField.mouseClicked(mx, my, button);
        super.mouseClicked(mx, my, button);
    }

    private void click() { mc.getSoundHandler().playSound(PositionedSoundRecord.getMasterRecord(SoundEvents.UI_BUTTON_CLICK, 1F)); }

    private void confirm() {
        SchematicAndQuillHandler.saveSchematic(nameField.getText());
        mc.displayGuiScreen(null);
    }

    @Override
    public void updateScreen() { nameField.updateCursorCounter(); }
}
