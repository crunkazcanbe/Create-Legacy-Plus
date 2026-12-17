package nl.melonstudios.create.gui;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.network.IGuiHandler;
import nl.melonstudios.create.gui.container.ContainerAttributeFilter;
import nl.melonstudios.create.gui.container.ContainerFilter;
import nl.melonstudios.create.gui.container.ContainerLinkedController;
import nl.melonstudios.create.item.ItemFilter;
import nl.melonstudios.create.item.ItemLinkedController;

import javax.annotation.Nullable;

/**
 * Container screens (Create's MenuTypes). Held-item screens read the main hand; x/y/z are free for block screens.
 * Open with player.openGui("create", ID, world, x, y, z). Add new screens with the next free id.
 */
public class CreateGuiHandler implements IGuiHandler {
    public static final int LINKED_CONTROLLER = 0, FILTER = 1, ATTRIBUTE_FILTER = 2;
    /** block screens: x/y/z = the block */
    public static final int SCHEMATIC_TABLE = 3, SCHEMATICANNON = 4;
    /** equipment group: toolbox (x/y/z = block), crafting blueprint (x = entity id) */
    public static final int TOOLBOX = 5, BLUEPRINT = 6;
    /** Legacy+ group: Redstone Requester / Factory Gauge order screen (x/y/z = block), see legacyplus.LPGhost */
    public static final int LP_ORDER = nl.melonstudios.create.legacyplus.LPGhost.GUI_ID;

    @Nullable
    @Override
    public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        ItemStack held = player.getHeldItemMainhand();
        switch (id) {
            case LINKED_CONTROLLER: return held.getItem() instanceof ItemLinkedController ? new ContainerLinkedController(player, held) : null;
            case FILTER: return isFilter(held, false) ? new ContainerFilter(player, held) : null;
            case ATTRIBUTE_FILTER: return isFilter(held, true) ? new ContainerAttributeFilter(player, held) : null;
            case SCHEMATIC_TABLE: case SCHEMATICANNON: {
                net.minecraft.tileentity.TileEntity te = world.getTileEntity(new net.minecraft.util.math.BlockPos(x, y, z));
                boolean ok = id == SCHEMATIC_TABLE ? te instanceof nl.melonstudios.create.schematics.TileEntitySchematicTable
                        : te instanceof nl.melonstudios.create.schematics.TileEntitySchematicannon;
                return ok ? new nl.melonstudios.create.schematics.ContainerSchematic(player, te) : null;
            }
            case TOOLBOX: {
                net.minecraft.tileentity.TileEntity te = world.getTileEntity(new net.minecraft.util.math.BlockPos(x, y, z));
                return te instanceof nl.melonstudios.create.equipment.TileEntityToolbox
                        ? new nl.melonstudios.create.equipment.ContainerToolbox(player, (nl.melonstudios.create.equipment.TileEntityToolbox) te) : null;
            }
            case BLUEPRINT: {
                net.minecraft.entity.Entity e = world.getEntityByID(x);
                return e instanceof nl.melonstudios.create.equipment.EntityBlueprint
                        ? new nl.melonstudios.create.equipment.ContainerBlueprint(player, (nl.melonstudios.create.equipment.EntityBlueprint) e) : null;
            }
            case LP_ORDER: return nl.melonstudios.create.legacyplus.LPGhost.HANDLER.getServerGuiElement(id, player, world, x, y, z);
            case nl.melonstudios.create.nuclear.Nuclear.GUI_ID: return nl.melonstudios.create.nuclear.Nuclear.serverGui(player, world, x, y, z);   // Going Nuclear control desk
            case nl.melonstudios.create.loconautics.BogeyPieces.GUI_ID: {   // Loconautics Bogey Toolbox
                net.minecraft.tileentity.TileEntity te = world.getTileEntity(new net.minecraft.util.math.BlockPos(x, y, z));
                return te instanceof nl.melonstudios.create.loconautics.BoilerBogey.TE
                        ? new nl.melonstudios.create.loconautics.BogeyPieces.Toolbox(player, (nl.melonstudios.create.loconautics.BoilerBogey.TE) te) : null;
            }
            default: return null;
        }
    }

    @Nullable
    @Override
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        Object c = this.getServerGuiElement(id, player, world, x, y, z);
        if (c instanceof ContainerLinkedController) return new GuiLinkedController((ContainerLinkedController) c);
        if (c instanceof ContainerAttributeFilter) return new GuiAttributeFilter((ContainerAttributeFilter) c);
        if (c instanceof ContainerFilter) return new GuiFilter((ContainerFilter) c);
        if (c instanceof nl.melonstudios.create.equipment.ContainerToolbox)
            return new nl.melonstudios.create.equipment.GuiToolbox((nl.melonstudios.create.equipment.ContainerToolbox) c);
        if (c instanceof nl.melonstudios.create.equipment.ContainerBlueprint)
            return new nl.melonstudios.create.equipment.GuiBlueprint((nl.melonstudios.create.equipment.ContainerBlueprint) c);
        if (c instanceof nl.melonstudios.create.schematics.ContainerSchematic) {
            nl.melonstudios.create.schematics.ContainerSchematic s = (nl.melonstudios.create.schematics.ContainerSchematic) c;
            return id == SCHEMATIC_TABLE ? new nl.melonstudios.create.schematics.client.GuiSchematicTable(s)
                    : new nl.melonstudios.create.schematics.client.GuiSchematicannon(s);
        }
        if (c instanceof nl.melonstudios.create.loconautics.BogeyPieces.Toolbox) return new nl.melonstudios.create.loconautics.BogeyPieces.ToolboxScreen((nl.melonstudios.create.loconautics.BogeyPieces.Toolbox) c);
        if (c instanceof nl.melonstudios.create.nuclear.DeskContainer) return nl.melonstudios.create.nuclear.Nuclear.clientGui(c);
        if (id == LP_ORDER) return nl.melonstudios.create.legacyplus.LPGhost.HANDLER.getClientGuiElement(id, player, world, x, y, z);
        return null;
    }

    private static boolean isFilter(ItemStack s, boolean attribute) {
        return s.getItem() instanceof ItemFilter && ((ItemFilter) s.getItem()).attribute == attribute;
    }
}
