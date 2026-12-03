package nl.melonstudios.create.gui;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.gui.container.ContainerFilter;
import nl.melonstudios.create.gui.style.CreateGui;

import java.util.Arrays;

/** Create's FilterScreen (MIT): 18 ghost slots, deny/allow and respect/ignore data buttons */
@SideOnly(Side.CLIENT)
public class GuiFilter extends GuiGhost<ContainerFilter> {
    private IconButton blacklist, whitelist, respect, ignore;

    public GuiFilter(ContainerFilter menu) {
        super(menu, CreateGui.FILTERS, 0, 0, ContainerFilter.BG_W, ContainerFilter.BG_H, -11, 5);
    }

    @Override
    protected void addButtons() {
        this.blacklist = new IconButton(18, 75, CreateGui.I_BLACKLIST, "Deny-List",
                Arrays.asList("Items are passed if they do NOT", "match any of the above. An empty", "Deny-List accepts everything."),
                () -> this.send(ContainerFilter.BLACKLIST));
        this.whitelist = new IconButton(36, 75, CreateGui.I_WHITELIST, "Allow-List",
                Arrays.asList("Items are passed if they match", "any of the above. An empty", "Allow-List rejects everything."),
                () -> this.send(ContainerFilter.WHITELIST));
        this.respect = new IconButton(60, 75, CreateGui.I_RESPECT_NBT, "Respect Data",
                Arrays.asList("Items only match if their durability,", "enchantments and other data", "match as well."),
                () -> this.send(ContainerFilter.RESPECT_NBT));
        this.ignore = new IconButton(78, 75, CreateGui.I_IGNORE_NBT, "Ignore Data",
                Arrays.asList("Items match regardless of", "their data."),
                () -> this.send(ContainerFilter.IGNORE_NBT));
    }

    @Override
    protected void updateIndicators() {
        if (this.blacklist == null) return;
        this.blacklist.green = this.menu.blacklist;
        this.whitelist.green = !this.menu.blacklist;
        this.respect.green = this.menu.respectNBT;
        this.ignore.green = !this.menu.respectNBT;
    }

    @Override
    protected void drawTitle(String title) {
        this.fontRenderer.drawString(title, this.guiLeft + (this.bgW - 8) / 2 - this.fontRenderer.getStringWidth(title) / 2, this.guiTop + 4, 0x303030);
    }

    @Override
    protected void drawBigItem() {
        CreateGui.bigItem(this.menu.holder, this.guiLeft + this.bgW + 8, this.guiTop + this.bgH - 52, 4F);
    }
}
