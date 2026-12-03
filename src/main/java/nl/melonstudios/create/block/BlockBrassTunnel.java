package nl.melonstudios.create.block;

import net.minecraft.block.material.MapColor;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import nl.melonstudios.create.tileentity.TileEntityBrassTunnel;
import nl.melonstudios.create.util.SubInteractionBox;
import nl.melonstudios.create.util.interfaces.IGoggleInfo;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.List;

/** Brass Tunnel. Port of Create's BrassTunnelBlock (MIT, simibubi); the logic lives in {@link TileEntityBrassTunnel}. */
public class BlockBrassTunnel extends BlockBeltTunnel implements IGoggleInfo {
    public BlockBrassTunnel() {
        super("brass", MapColor.YELLOW_STAINED_HARDENED_CLAY);
    }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World worldIn, int meta) {
        return new TileEntityBrassTunnel();
    }

    @Override
    public boolean onBlockActivated(World worldIn, BlockPos pos, IBlockState state, EntityPlayer playerIn, EnumHand hand,
                                    EnumFacing facing, float hitX, float hitY, float hitZ) {
        if (hand != EnumHand.MAIN_HAND) return false;
        return SubInteractionBox.handleInteraction(worldIn, pos, playerIn, false, playerIn.isSneaking(),
                playerIn.getHeldItem(hand), hitX, hitY, hitZ);
    }

    @Override
    public void breakBlock(World worldIn, BlockPos pos, IBlockState state) {
        TileEntity te = worldIn.getTileEntity(pos);
        if (te instanceof TileEntityBrassTunnel && !worldIn.isRemote) ((TileEntityBrassTunnel) te).dropContents();
        super.breakBlock(worldIn, pos, state);
    }

    @Override
    public List<String> getGoggleInfo(World world, BlockPos pos, IBlockState state) {
        TileEntity te = world.getTileEntity(pos);
        return te instanceof TileEntityBrassTunnel ? ((TileEntityBrassTunnel) te).getGoggleLines() : Collections.emptyList();
    }
}
