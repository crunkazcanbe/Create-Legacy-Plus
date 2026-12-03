package nl.melonstudios.create.schematics.client;

import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.gui.style.CreateGui;
import nl.melonstudios.create.gui.style.ScrollInput;
import nl.melonstudios.create.schematics.ContainerSchematic;
import nl.melonstudios.create.schematics.Schematic;
import nl.melonstudios.create.schematics.TileEntitySchematicTable;
import org.lwjgl.input.Mouse;

import java.io.IOException;
import java.util.Collections;
import java.util.List;

/**
 * Create's SchematicTableScreen (MIT, simibubi/Create): scroll through schematics/*.nbt, confirm to upload onto the
 * Empty Schematic, open-folder and refresh buttons, upload progress bar.
 */
@SideOnly(Side.CLIENT)
public class GuiSchematicTable extends GuiSchematicBase {
    /** schematics.png: SCHEMATIC_TABLE (0,0 214x85), SCHEMATIC_TABLE_PROGRESS (0,88 84x16) */
    public static final int W = 214, H = 85;
    private final ContainerSchematic menu;
    private final TileEntitySchematicTable table;
    private ScrollInput schematicsArea;
    private IconButton confirm;
    private float progress, chasingProgress, lastChasingProgress;

    public GuiSchematicTable(ContainerSchematic menu) {
        super(menu, W, H, -11, 8);
        this.menu = menu;
        this.table = (TileEntitySchematicTable) menu.te;
    }

    @Override protected int invPanelX() { return 30; }
    @Override protected int invPanelY() { return H + 4; }

    @Override
    protected void addWidgets() {
        ClientSchematicLoader.refresh();
        buildArea();
        confirm = new IconButton(44, 58, CreateGui.I_CONFIRM, false, null).on(() -> {
            if (menu.canWrite() && schematicsArea != null) {
                lastChasingProgress = chasingProgress = progress = 0;
                ClientSchematicLoader.startNewUpload(ClientSchematicLoader.getAvailableSchematics().get(schematicsArea.getState()));
            }
        });
        new IconButton(20, 23, I_OPEN_FOLDER, true, I18n.format("create.gui.schematicTable.open_folder")).on(() -> {
            Schematic.SCHEMATICS_DIR.mkdirs();
            net.minecraft.util.Util.EnumOS os = net.minecraft.util.Util.getOSType();
            try {
                if (os == net.minecraft.util.Util.EnumOS.OSX) Runtime.getRuntime().exec(new String[]{"open", Schematic.SCHEMATICS_DIR.getAbsolutePath()});
                else if (os == net.minecraft.util.Util.EnumOS.WINDOWS) Runtime.getRuntime().exec(new String[]{"explorer", Schematic.SCHEMATICS_DIR.getAbsolutePath()});
                else Runtime.getRuntime().exec(new String[]{"xdg-open", Schematic.SCHEMATICS_DIR.getAbsolutePath()});
            } catch (IOException e) {
                nl.melonstudios.create.CreateLegacy.logger.warn("Could not open {}", Schematic.SCHEMATICS_DIR, e);
            }
        });
        new IconButton(188, 23, I_REFRESH, true, I18n.format("create.gui.schematicTable.refresh")).on(() -> {
            ClientSchematicLoader.refresh();
            buildArea();
        });
    }

    private void buildArea() {
        List<String> files = ClientSchematicLoader.getAvailableSchematics();
        schematicsArea = files.isEmpty() ? null : new ScrollInput(guiLeft + 45, guiTop + 23, 139, 18)
                .options(files).titled(I18n.format("create.gui.schematicTable.availableSchematics"));
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        boolean finished = menu.getSlot(1).getHasStack();
        if (table.isUploading || finished) {
            if (finished) chasingProgress = lastChasingProgress = progress = 1;
            else {
                lastChasingProgress = chasingProgress;
                progress = table.uploadingProgress;
                chasingProgress += (progress - chasingProgress) * .5F;
            }
            confirm.active = false;
            if (schematicsArea != null) schematicsArea.visible = false;
        } else {
            progress = chasingProgress = lastChasingProgress = 0;
            confirm.active = true;
            if (schematicsArea != null) schematicsArea.visible = true;
        }
    }

    @Override
    protected void drawBackground(int mx, int my, float pt) {
        int x = guiLeft, y = guiTop;
        CreateGui.blit(SHEET, x, y, 0, 0, W, H);
        String title = table.isUploading ? I18n.format("create.gui.schematicTable.uploading")
                : menu.getSlot(1).getHasStack() ? I18n.format("create.gui.schematicTable.finished")
                : I18n.format("create.gui.schematicTable.title");
        fontRenderer.drawString(title, x + (W - 8 - fontRenderer.getStringWidth(title)) / 2, y + 4, 0x505050);

        String label = null;
        int labelColor = 0xFFFFFF;
        if (table.isUploading || menu.getSlot(1).getHasStack()) {
            label = table.uploadingSchematic;
            labelColor = 0xCCDDFF;
        } else if (schematicsArea != null) label = ClientSchematicLoader.getAvailableSchematics().get(schematicsArea.getState());
        if (label != null) fontRenderer.drawStringWithShadow(fontRenderer.trimStringToWidth(label, 130), x + 51, y + 28, labelColor);
        else if (schematicsArea == null) fontRenderer.drawStringWithShadow(I18n.format("create.gui.schematicTable.noSchematics"), x + 54, y + 28, 0xD3D3D3);

        CreateGui.bigItem(new ItemStack(nl.melonstudios.create.init.BlockInit.SCHEMATIC_TABLE), x + W, y + H - 40, 3F);
        bar(SHEET, x + 70, y + 59, 0, 88, 84, 16, lastChasingProgress + (chasingProgress - lastChasingProgress) * pt);
    }

    @Override
    protected void drawForeground(int mx, int my) {
        if (schematicsArea != null && schematicsArea.isHovered(mx, my)) CreateGui.tooltip(this, schematicsArea.tooltip(), mx, my);
        if (getSlotUnderMouse() != null && !getSlotUnderMouse().getHasStack() && getSlotUnderMouse().slotNumber == 0)
            CreateGui.tooltip(this, Collections.singletonList(TextFormatting.GRAY + I18n.format("item.create.empty_schematic.name")), mx, my);
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0 || schematicsArea == null) return;
        int mx = Mouse.getEventX() * width / mc.displayWidth, my = height - Mouse.getEventY() * height / mc.displayHeight - 1;
        schematicsArea.scroll(mx, my, wheel, isShiftKeyDown());
    }
}
