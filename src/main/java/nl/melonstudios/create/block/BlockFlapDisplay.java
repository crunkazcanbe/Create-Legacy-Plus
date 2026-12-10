package nl.melonstudios.create.block;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.util.SoundCategory;
import nl.melonstudios.create.tileentity.TileEntityFlapDisplay;
import nl.melonstudios.create.util.Utils;
import nl.melonstudios.create.util.interfaces.ICogwheel;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/**
 * Display Board (Create 6): a kinetic split-flap board. It is a small cogwheel turning on its facing axis (no shaft
 * ends, no stress), so boards next to each other in the same wall mesh and share one drive; it needs 30 RPM.
 * Rows share a 2-line text. Name tag "TOP|BOTTOM" or one line on the clicked line (needs rotation), empty hand clears
 * the clicked line (needs rotation), sneak + empty hand clears the row, dye colours the clicked line, glow ink sac /
 * glowstone dust makes it glow; a Display Link feeds it live info; wrench turns it.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockFlapDisplay extends BlockKineticBase implements ITileEntityProvider, ICogwheel {
    public BlockFlapDisplay() {
        super(Material.IRON, MapColor.GRAY);
        this.setHardness(1.0F);
        this.setSoundType(SoundType.METAL);
        this.setDefaultState(this.blockState.getBaseState().withProperty(BlockHorizontal.FACING, EnumFacing.NORTH));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, BlockHorizontal.FACING); }

    @Override
    public int getMetaFromState(IBlockState s) { return s.getValue(BlockHorizontal.FACING).getHorizontalIndex(); }

    @Override
    public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(BlockHorizontal.FACING, EnumFacing.getHorizontal(meta)); }

    /** the front faces you */
    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
        for (EnumFacing f : EnumFacing.VALUES) {
            IBlockState n = world.getBlockState(pos.offset(f));
            if (n.getBlock() == this && f.getAxis() != n.getValue(BlockHorizontal.FACING).getAxis()) return n;
        }
        return this.getDefaultState().withProperty(BlockHorizontal.FACING, placer.getHorizontalFacing().getOpposite());
    }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TileEntityFlapDisplay(); }

    @Override
    public EnumFacing.Axis getRotationAxis(IBlockState state) { return state.getValue(BlockHorizontal.FACING).getAxis(); }

    @Override
    public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) { return false; }

    @Override
    public boolean onWrenched(World world, BlockPos pos, IBlockState state, EnumFacing side, float hx, float hy, float hz) {
        Utils.setBlockKineticTESafe(world, pos, state.withProperty(BlockHorizontal.FACING, state.getValue(BlockHorizontal.FACING).rotateY()), 3);
        return true;
    }

    private static boolean isGlowItem(ItemStack s) {
        if (s.getItem() == Items.GLOWSTONE_DUST) return true;
        return s.getItem().getRegistryName() != null && s.getItem().getRegistryName().getResourcePath().equals("glow_ink_sac");
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        ItemStack held = player.getHeldItem(hand);
        TileEntity te = world.getTileEntity(pos);
        if (!(te instanceof TileEntityFlapDisplay)) return false;
        TileEntityFlapDisplay d = (TileEntityFlapDisplay) te;
        int line = hy >= 0.5F ? 0 : 1;
        boolean running = world.isRemote ? d.mode == TileEntityFlapDisplay.MODE_RUNNING : d.isRunning();
        boolean writable = running || d.mode == TileEntityFlapDisplay.MODE_STATIC;
        if (held.isEmpty()) {
            if (player.isSneaking()) { if (!world.isRemote) TileEntityFlapDisplay.writeRow(world, pos, "|"); return true; }
            if (!writable) return false;
            if (!world.isRemote) TileEntityFlapDisplay.writeLine(world, pos, line, "");
            return true;
        }
        if (player.isSneaking()) return false;
        if (isGlowItem(held)) {
            if (!world.isRemote) {
                world.playSound(null, pos, SoundEvents.ENTITY_SLIME_SQUISH, SoundCategory.BLOCKS, 0.6F, 1.6F);
                TileEntityFlapDisplay.setGlowing(world, pos, line);
            }
            return true;
        }
        if (held.getItem() == Items.DYE) {
            if (!world.isRemote) {
                world.playSound(null, pos, SoundEvents.ENTITY_SLIME_SQUISH, SoundCategory.BLOCKS, 0.6F, 1.0F);
                TileEntityFlapDisplay.setColour(world, pos, line, EnumDyeColor.byDyeDamage(held.getMetadata()));
            }
            return true;
        }
        if (held.getItem() == Items.NAME_TAG && held.hasDisplayName()) {
            if (!writable) return false;
            if (!world.isRemote) {
                String name = held.getDisplayName();
                if (name.contains("|")) TileEntityFlapDisplay.writeRow(world, pos, name);
                else TileEntityFlapDisplay.writeLine(world, pos, line, name);
            }
            return true;
        }
        return false;
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
        return state.getValue(BlockHorizontal.FACING).getAxis() == EnumFacing.Axis.Z
                ? new AxisAlignedBB(0, 0, 3 / 16.0, 1, 1, 13 / 16.0) : new AxisAlignedBB(3 / 16.0, 0, 0, 13 / 16.0, 1, 1);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
}
