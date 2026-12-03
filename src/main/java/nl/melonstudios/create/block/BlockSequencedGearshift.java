package nl.melonstudios.create.block;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import nl.melonstudios.create.tileentity.TileEntitySequencedGearshift;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/**
 * Sequenced Gearshift (Create, art from Create): right-click to write up to 5 steps (turn an angle, move a distance,
 * wait, wait for a pulse, end). A redstone signal plays them: the output shaft only turns during turn steps.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockSequencedGearshift extends BlockEncasedShaftBase implements ITileEntityProvider {
    public static final PropertyInteger STATE = PropertyInteger.create("state", 0, 5);   // which step is lit (from the TE)

    public BlockSequencedGearshift() {
        super(MapColor.GOLD, SoundType.WOOD);
        this.setHardness(1.5F);
        this.setDefaultState(this.getDefaultState().withProperty(STATE, 0));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, AXIS, STATE); }

    @Override
    public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        return state.withProperty(STATE, te instanceof TileEntitySequencedGearshift ? ((TileEntitySequencedGearshift) te).current + 1 : 0);
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        if (!player.getHeldItem(hand).isEmpty()) return false;
        TileEntity te = world.getTileEntity(pos);
        if (world.isRemote && te instanceof TileEntitySequencedGearshift)
            nl.melonstudios.create.gui.GuiSequencedGearshift.open(pos, ((TileEntitySequencedGearshift) te).instructions);
        return true;
    }

    @Override
    public void neighborChanged(IBlockState state, World world, BlockPos pos, Block block, BlockPos from) {
        if (world.isRemote) return;
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof TileEntitySequencedGearshift) ((TileEntitySequencedGearshift) te).onRedstone(world.isBlockPowered(pos));
    }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TileEntitySequencedGearshift(); }
}
