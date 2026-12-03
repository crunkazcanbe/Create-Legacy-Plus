package nl.melonstudios.create.gui;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.gui.container.ContainerAttributeFilter;
import nl.melonstudios.create.gui.style.CreateGui;
import nl.melonstudios.create.gui.style.ScrollInput;
import nl.melonstudios.create.util.filter.ItemAttribute;
import org.lwjgl.input.Mouse;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Create's AttributeFilterScreen (MIT): drop a reference item in, scroll its attributes, add them (or their opposite)
 * to the list; whitelist-any / whitelist-all / blacklist modes. The name tag slot shows the selected attributes.
 */
@SideOnly(Side.CLIENT)
public class GuiAttributeFilter extends GuiGhost<ContainerAttributeFilter> {
    private IconButton whitelistDis, whitelistCon, blacklist, add, addInverted;
    private ScrollInput selector;
    private ItemStack lastScanned = ItemStack.EMPTY;
    private List<ItemAttribute> options = new ArrayList<>();

    public GuiAttributeFilter(ContainerAttributeFilter menu) {
        super(menu, CreateGui.FILTERS, 0, 99, ContainerAttributeFilter.BG_W, ContainerAttributeFilter.BG_H, -11, 7);
    }

    @Override
    protected void addButtons() {
        this.whitelistDis = new IconButton(38, 61, CreateGui.I_WHITELIST_OR, "Allow-List (Any)",
                Arrays.asList("Items pass if they have ANY of", "the selected attributes."), () -> this.send(ContainerAttributeFilter.MODE_DISJ));
        this.whitelistCon = new IconButton(56, 61, CreateGui.I_WHITELIST_AND, "Allow-List (All)",
                Arrays.asList("Items pass only if they have ALL", "of the selected attributes."), () -> this.send(ContainerAttributeFilter.MODE_CONJ));
        this.blacklist = new IconButton(74, 61, CreateGui.I_WHITELIST_NOT, "Deny-List",
                Arrays.asList("Items pass if they do NOT have", "any of the selected attributes."), () -> this.send(ContainerAttributeFilter.MODE_BLACKLIST));
        this.add = new IconButton(182, 26, CreateGui.I_ADD, "Add attribute to the list", java.util.Collections.<String>emptyList(), () -> this.addAttribute(false));
        this.addInverted = new IconButton(200, 26, CreateGui.I_ADD_INVERTED, "Add opposite attribute to the list", java.util.Collections.<String>emptyList(), () -> this.addAttribute(true));
        this.selector = new ScrollInput(this.guiLeft + 39, this.guiTop + 26, 137, 18);
        this.lastScanned = null;   // force a rescan with the new widgets
        this.referenceChanged(this.menu.ghost.getStackInSlot(0));
    }

    @Override
    protected void updateIndicators() {
        if (this.blacklist == null) return;
        this.whitelistDis.green = this.menu.whitelistMode == 0;
        this.whitelistCon.green = this.menu.whitelistMode == 1;
        this.blacklist.green = this.menu.whitelistMode == 2;
        this.updateAddButtons();
    }

    private void referenceChanged(ItemStack stack) {
        this.lastScanned = stack.copy();
        this.options = ContainerAttributeFilter.options(stack);
        if (stack.isEmpty() || this.options.isEmpty()) {
            this.selector.visible = false;
            this.add.active = this.addInverted.active = false;
            return;
        }
        List<String> names = new ArrayList<>();
        for (ItemAttribute a : this.options) names.add(a.format(false));
        this.selector.options(names).titled(stack.getDisplayName() + "...").setState(0).calling(i -> this.updateAddButtons());
        this.selector.visible = true;
        this.updateAddButtons();
    }

    /** Create: the add buttons go grey when the scrolled-to attribute is already in the list */
    private void updateAddButtons() {
        if (this.add == null || this.selector == null) return;
        boolean ok = this.selector.visible && this.selector.getState() < this.options.size()
                && !this.menu.selected.contains(this.options.get(this.selector.getState()));
        this.add.active = this.addInverted.active = ok;
    }

    private void addAttribute(boolean inverted) {
        int index = this.selector.getState();
        if (index >= this.options.size()) return;
        this.send(ContainerAttributeFilter.ADD + index * 2 + (inverted ? 1 : 0));
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        ItemStack ref = this.menu.ghost.getStackInSlot(0);
        if (this.lastScanned == null || !ItemStack.areItemStacksEqual(ref, this.lastScanned)) this.referenceChanged(ref);
    }

    @Override
    protected void drawTitle(String title) {
        this.fontRenderer.drawString(title, this.guiLeft + (this.bgW - 8) / 2 - this.fontRenderer.getStringWidth(title) / 2, this.guiTop + 4, this.titleColor());
    }

    @Override
    protected void drawBigItem() {
        CreateGui.bigItem(this.menu.holder, this.guiLeft + this.bgW + 8, this.guiTop + this.bgH - 52, 4F);
    }

    @Override
    protected void drawExtra(int mx, int my) {
        String label;
        if (!this.selector.visible) label = TextFormatting.ITALIC + "Add a reference item";
        else label = this.options.get(Math.min(this.selector.getState(), this.options.size() - 1)).format(false);
        label = this.fontRenderer.trimStringToWidth(label, 112);
        this.fontRenderer.drawStringWithShadow(label, this.guiLeft + 43, this.guiTop + 31, 0xF3EBDE);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mx, int my) {
        // Create's renderItemDecorations: how many attributes are selected, on the name tag
        String n = String.valueOf(this.menu.selected.size());
        GlStateManager.pushMatrix();
        GlStateManager.translate(0, 0, 300);
        GlStateManager.disableLighting();
        GlStateManager.disableDepth();
        this.fontRenderer.drawStringWithShadow(n, 16 + 17 - this.fontRenderer.getStringWidth(n), 62 + 9, 0xFFFFFF);
        GlStateManager.enableDepth();
        GlStateManager.popMatrix();
    }

    @Override
    public void drawScreen(int mx, int my, float pt) {
        super.drawScreen(mx, my, pt);
        if (this.selector.isHovered(mx, my)) {
            drawRect(this.selector.x, this.selector.y, this.selector.x + this.selector.w, this.selector.y + 1, 0x60FFFFFF);
            CreateGui.tooltip(this, this.selector.tooltip(), mx, my);
        }
    }

    /** the name tag slot lists the selected attributes */
    @Override
    protected void renderHoveredToolTip(int mx, int my) {
        Slot s = this.getSlotUnderMouse();
        if (this.mc.player.inventory.getItemStack().isEmpty() && s != null && s.slotNumber == 37) {
            List<String> l = new ArrayList<>();
            l.add(TextFormatting.YELLOW + (this.menu.selected.isEmpty() ? "No attributes selected" : "Selected attributes:"));
            for (int i = 0; i < this.menu.selected.size(); i++)
                l.add(TextFormatting.GRAY + "- " + this.menu.selected.get(i).format(this.menu.inverted.get(i)));
            CreateGui.tooltip(this, l, mx, my);
            return;
        }
        if (s != null && s.slotNumber == 36 && !s.getHasStack() && this.mc.player.inventory.getItemStack().isEmpty()) {
            CreateGui.tooltip(this, java.util.Collections.singletonList(TextFormatting.GOLD + "Add a reference item"), mx, my);
            return;
        }
        super.renderHoveredToolTip(mx, my);
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) return;
        int mx = Mouse.getEventX() * this.width / this.mc.displayWidth, my = this.height - Mouse.getEventY() * this.height / this.mc.displayHeight - 1;
        this.selector.scroll(mx, my, wheel, isShiftKeyDown());
    }
}
