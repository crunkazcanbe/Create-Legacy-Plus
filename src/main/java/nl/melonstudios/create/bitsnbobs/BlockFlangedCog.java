package nl.melonstudios.create.bitsnbobs;

import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import nl.melonstudios.create.block.BlockCogwheel;
import nl.melonstudios.create.tileentity.TileEntityCogwheel;

import javax.annotation.Nullable;

/**
 * Small / large flanged cogwheel: a cogwheel with a groove between two flanges for a chain, belt or rope drive.
 * Based on Create: Bits 'n' Bobs by Industrialists of Create (MIT): EmptyFlangedGearBlock.
 */
public class BlockFlangedCog extends BlockCogwheel implements IFlangedCog {
    public BlockFlangedCog(boolean large) {
        super(MapColor.DIRT, SoundType.WOOD, large, (large ? "large" : "small") + "_flanged_cogwheel");
    }

    @net.minecraftforge.fml.relauncher.SideOnly(net.minecraftforge.fml.relauncher.Side.CLIENT)
    @Override
    public void addInformation(net.minecraft.item.ItemStack stack, @Nullable World world, java.util.List<String> tooltip, net.minecraft.client.util.ITooltipFlag flag) {
        super.addInformation(stack, world, tooltip, flag);
        tip(tooltip, "create.bitsnbobs.flanged_cogwheel.tooltip");
    }

    /** grey lines from a lang key, split on \\n (shared by the group's items) */
    static void tip(java.util.List<String> tooltip, String key) {
        for (String l : net.minecraft.util.text.translation.I18n.translateToLocal(key).split("\\\\n"))
            tooltip.add(net.minecraft.util.text.TextFormatting.GRAY + l);
    }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World worldIn, int meta) {
        return new TE();
    }

    /** own class only so it gets its own renderer; all chain logic is in TileEntityCogwheel */
    public static class TE extends TileEntityCogwheel { }
}
