package nl.melonstudios.create.equipment;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import nl.melonstudios.create.tileentity.TileEntityBrassDiode;
import nl.melonstudios.create.tileentity.TileEntitySequencedGearshift;
import nl.melonstudios.create.tileentity.redstone.TileEntityThresholdSwitch;

import java.util.ArrayList;

/**
 * Create's ClipboardValueSettingsHandler / ClipboardCloneable (MIT): R-click copies a block's settings onto the
 * clipboard, L-click applies them to another block of the same kind. Supported here: Threshold Switch (thresholds,
 * invert, items/stacks), Sequenced Gearshift (instruction list), Brass Pulse Repeater / Extender (delay).
 */
public final class ClipboardCopy {
    public static String typeOf(TileEntity te) {
        if (te instanceof TileEntityThresholdSwitch) return "threshold_switch";
        if (te instanceof TileEntitySequencedGearshift) return "sequenced_gearshift";
        if (te instanceof TileEntityBrassDiode) return "brass_diode";
        return null;
    }

    public static boolean canCopy(TileEntity te) { return typeOf(te) != null; }

    private static NBTTagCompound write(TileEntity te) {
        NBTTagCompound c = new NBTTagCompound();
        if (te instanceof TileEntityThresholdSwitch) {
            TileEntityThresholdSwitch t = (TileEntityThresholdSwitch) te;
            c.setInteger("OffBelow", t.offWhenBelow);
            c.setInteger("OnAbove", t.onWhenAbove);
            c.setBoolean("Inverted", t.isInverted());
            c.setBoolean("InStacks", t.inStacks);
        } else if (te instanceof TileEntitySequencedGearshift) {
            c.setTag("Instructions", te.writeToNBT(new NBTTagCompound()).getTag("Instructions"));
        } else if (te instanceof TileEntityBrassDiode) {
            c.setInteger("Max", ((TileEntityBrassDiode) te).max());
        }
        return c;
    }

    private static void read(TileEntity te, NBTTagCompound c) {
        if (te instanceof TileEntityThresholdSwitch) {
            ((TileEntityThresholdSwitch) te).configure(c.getInteger("OffBelow"), c.getInteger("OnAbove"), c.getBoolean("Inverted"), c.getBoolean("InStacks"));
        } else if (te instanceof TileEntitySequencedGearshift) {
            TileEntitySequencedGearshift g = (TileEntitySequencedGearshift) te;
            NBTTagCompound full = g.writeToNBT(new NBTTagCompound());
            full.setTag("Instructions", c.getTag("Instructions"));
            g.readFromNBT(full);
            g.setInstructions(new ArrayList<>(g.instructions));
        } else if (te instanceof TileEntityBrassDiode) {
            TileEntityBrassDiode d = (TileEntityBrassDiode) te;
            d.maxState = Math.max(TileEntityBrassDiode.MIN, Math.min(TileEntityBrassDiode.MAX, c.getInteger("Max")));
            d.sync();
        }
    }

    private static String name(World world, BlockPos pos) {
        return world.getBlockState(pos).getBlock().getLocalizedName();
    }

    public static void copy(EntityPlayer player, ItemStack clipboard, World world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        String type = typeOf(te);
        if (type == null) return;
        if (!clipboard.hasTagCompound()) clipboard.setTagCompound(new NBTTagCompound());
        NBTTagCompound copied = new NBTTagCompound();
        copied.setString("Type", type);
        copied.setString("Source", name(world, pos));
        copied.setTag("Data", write(te));
        clipboard.getTagCompound().setTag("CopiedValues", copied);
        player.sendStatusMessage(new TextComponentString(TextFormatting.WHITE + "Copying settings from " + name(world, pos)), true);
        world.playSound(null, pos, net.minecraft.init.SoundEvents.ENTITY_ITEMFRAME_ADD_ITEM, net.minecraft.util.SoundCategory.BLOCKS, .5F, 1F);
    }

    /** @return true if handled (the click should not break the block) */
    public static boolean paste(EntityPlayer player, ItemStack clipboard, World world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        String type = typeOf(te);
        if (type == null) return false;
        NBTTagCompound copied = clipboard.hasTagCompound() ? clipboard.getTagCompound().getCompoundTag("CopiedValues") : new NBTTagCompound();
        if (!type.equals(copied.getString("Type"))) return true;
        read(te, copied.getCompoundTag("Data"));
        player.sendStatusMessage(new TextComponentString(TextFormatting.WHITE + "Applied settings to " + name(world, pos)), true);
        world.playSound(null, pos, net.minecraft.init.SoundEvents.ENTITY_ITEMFRAME_ROTATE_ITEM, net.minecraft.util.SoundCategory.BLOCKS, .5F, 1F);
        return true;
    }

    private ClipboardCopy() { }
}
