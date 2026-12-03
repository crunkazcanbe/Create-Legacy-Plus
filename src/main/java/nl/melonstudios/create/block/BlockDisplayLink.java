package nl.melonstudios.create.block;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.tileentity.TileEntityDisplayLink;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/**
 * Display Link (Create, art from Create). Right-click a Flap Display with it to pick the target, then stick it on a
 * source block (chest, vault, tank, anything that spins, a nixie...). It writes that info to the board every second.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockDisplayLink extends Block implements ITileEntityProvider {
    public static final PropertyDirection FACING = PropertyDirection.create("facing");

    public BlockDisplayLink() {
        super(Material.IRON, MapColor.YELLOW);
        this.setHardness(1.0F);
        this.setSoundType(SoundType.METAL);
        this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.UP));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING); }

    @Override
    public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getIndex(); }

    @Override
    public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(FACING, EnumFacing.getFront(meta & 7)); }

    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
        return this.getDefaultState().withProperty(FACING, facing);
    }

    @Override
    public void onBlockPlacedBy(World world, BlockPos pos, IBlockState state, EntityLivingBase placer, ItemStack stack) {
        TileEntity te = world.getTileEntity(pos);
        if (!(te instanceof TileEntityDisplayLink)) return;
        NBTTagCompound tag = stack.getTagCompound();
        ((TileEntityDisplayLink) te).target = tag != null && tag.hasKey("Target") ? BlockPos.fromLong(tag.getLong("Target")) : TileEntityDisplayLink.nearestBoard(world, pos);
        te.markDirty();
        if (placer instanceof EntityPlayer && !world.isRemote)
            ((EntityPlayer) placer).sendStatusMessage(new TextComponentString(((TileEntityDisplayLink) te).target == null ? "No Flap Display found - right-click one with the link first" : "Display Link connected"), true);
    }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TileEntityDisplayLink(); }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    @SideOnly(Side.CLIENT)
    public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.TRANSLUCENT; }

    /** connected factory gauges forget a removed link */
    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        net.minecraft.tileentity.TileEntity te = world.getTileEntity(pos);
        if (!world.isRemote && te instanceof nl.melonstudios.create.tileentity.TileEntityDisplayLink)
            nl.melonstudios.create.legacyplus.FactoryPanels.linkRemoved(world, pos, ((nl.melonstudios.create.tileentity.TileEntityDisplayLink) te).panelSupport);
        super.breakBlock(world, pos, state);
    }
}
