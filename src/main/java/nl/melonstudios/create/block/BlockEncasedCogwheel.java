package nl.melonstudios.create.block;

import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.World;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.tileentity.TileEntityEncasedCogwheel;
import nl.melonstudios.create.util.BlockProperties;
import nl.melonstudios.create.util.Utils;
import nl.melonstudios.create.util.interfaces.ICogwheel;
import nl.melonstudios.create.util.interfaces.IRotate;

import javax.annotation.Nullable;
import java.util.Random;

/**
 * Andesite / Brass Encased (Large) Cogwheel.
 * Port of Create's EncasedCogwheelBlock (MIT, simibubi): a cogwheel inside a casing; it still meshes with cogs next to
 * it through the casing slots, and each end can have a shaft connection (TOP_SHAFT = positive axis side) which is
 * toggled by wrenching that end face. Sneak-wrench takes the casing off again.
 */
public class BlockEncasedCogwheel extends BlockKineticRotatedPillarBase implements ITileEntityProvider, ICogwheel {
    public static final PropertyBool TOP_SHAFT = PropertyBool.create("top_shaft");
    public static final PropertyBool BOTTOM_SHAFT = PropertyBool.create("bottom_shaft");

    public final boolean large, brass;

    public BlockEncasedCogwheel(boolean brass, boolean large) {
        this(brass, large, (brass ? "brass" : "andesite") + "_encased_" + (large ? "large_" : "") + "cogwheel");
    }

    /** Bits 'n' Bobs encased flanged cogwheels reuse everything but the name */
    protected BlockEncasedCogwheel(boolean brass, boolean large, String name) {
        super(Material.ROCK, brass ? MapColor.YELLOW_STAINED_HARDENED_CLAY : MapColor.STONE);
        this.brass = brass;
        this.large = large;
        this.blockSoundType = SoundType.WOOD;
        this.setRegistryName(name);
        this.setUnlocalizedName("create." + name);
        this.setHardness(BlockProperties.WOOD_HARDNESS);
        this.setResistance(BlockProperties.WOOD_RESISTANCE);
        this.setHarvestLevel("pickaxe", 0);
        this.setDefaultState(this.getDefaultState().withProperty(TOP_SHAFT, false).withProperty(BOTTOM_SHAFT, false));
    }

    @Override
    protected BlockStateContainer createBlockState() {
        return new BlockStateContainer(this, AXIS, TOP_SHAFT, BOTTOM_SHAFT);
    }

    @Override
    public int getMetaFromState(IBlockState state) {
        return state.getValue(AXIS).ordinal() | (state.getValue(TOP_SHAFT) ? 4 : 0) | (state.getValue(BOTTOM_SHAFT) ? 8 : 0);
    }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return super.getStateFromMeta(meta & 3)
                .withProperty(TOP_SHAFT, (meta & 4) != 0)
                .withProperty(BOTTOM_SHAFT, (meta & 8) != 0);
    }

    private static PropertyBool shaftProperty(EnumFacing side) {
        return side.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE ? TOP_SHAFT : BOTTOM_SHAFT;
    }

    @Override
    public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) {
        return side.getAxis() == state.getValue(AXIS) && state.getValue(shaftProperty(side));
    }

    @Override
    public EnumFacing.Axis getRotationAxis(IBlockState state) {
        return state.getValue(AXIS);
    }

    @Override
    public boolean isLargeCog() {
        return this.large;
    }

    @Override
    public boolean isSmallCog() {
        return !this.large;
    }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World worldIn, int meta) {
        return new TileEntityEncasedCogwheel();
    }

    @Override
    public Item getItemDropped(IBlockState state, Random rand, int fortune) {
        return Item.getItemFromBlock(this.large ? BlockInit.COG_LARGE : BlockInit.COG_SMALL);
    }

    @Override
    public int damageDropped(IBlockState state) {
        return 0;
    }

    @Override
    public ItemStack getPickBlock(IBlockState state, RayTraceResult target, World world, BlockPos pos, EntityPlayer player) {
        if (target != null && target.sideHit != null && target.sideHit.getAxis() != state.getValue(AXIS))
            return new ItemStack(this.large ? BlockInit.COG_LARGE : BlockInit.COG_SMALL);
        return new ItemStack(BlockInit.CASING, 1, this.brass ? BlockCasing.Variant.BRASS.getID() : BlockCasing.Variant.ANDESITE.getID());
    }

    /** Create: wrenching an end face toggles the shaft connection on that side, other faces rotate as usual */
    @Override
    public boolean onWrenched(World world, BlockPos pos, IBlockState state, EnumFacing side, float hitX, float hitY, float hitZ) {
        if (side.getAxis() != state.getValue(AXIS)) return super.onWrenched(world, pos, state, side, hitX, hitY, hitZ);
        if (!world.isRemote) Utils.setBlockKineticTESafe(world, pos, state.cycleProperty(shaftProperty(side)), 3);
        return true;
    }

    @Override
    public boolean onSneakWrenched(World world, BlockPos pos, IBlockState state, EntityPlayer player) {
        if (!world.isRemote) {
            world.playEvent(2001, pos, net.minecraft.block.Block.getStateId(state));
            world.setBlockState(pos, (this.large ? BlockInit.COG_LARGE : BlockInit.COG_SMALL).getDefaultState()
                    .withProperty(AXIS, state.getValue(AXIS)), 3);
        }
        return true;
    }

    /** Create's EncasedCogwheelBlock#handleEncasing: shafts only on the ends that something connects to */
    public static IBlockState getEncasedState(World world, BlockPos pos, IBlockState cogState, boolean brass) {
        boolean large = ICogwheel.isLargeCog(cogState);
        BlockEncasedCogwheel block = brass
                ? (large ? BlockInit.BRASS_ENCASED_LARGE_COGWHEEL : BlockInit.BRASS_ENCASED_COGWHEEL)
                : (large ? BlockInit.ANDESITE_ENCASED_LARGE_COGWHEEL : BlockInit.ANDESITE_ENCASED_COGWHEEL);
        EnumFacing.Axis axis = cogState.getValue(AXIS);
        IBlockState encased = block.getDefaultState().withProperty(AXIS, axis);
        for (EnumFacing.AxisDirection dir : EnumFacing.AxisDirection.values()) {
            EnumFacing d = EnumFacing.getFacingFromAxis(dir, axis);
            IBlockState adjacent = world.getBlockState(pos.offset(d));
            if (!(adjacent.getBlock() instanceof IRotate)) continue;
            if (!((IRotate) adjacent.getBlock()).hasShaftTowards(world, pos.offset(d), adjacent, d.getOpposite())) continue;
            encased = encased.withProperty(shaftProperty(d), true);
        }
        return encased;
    }
}
