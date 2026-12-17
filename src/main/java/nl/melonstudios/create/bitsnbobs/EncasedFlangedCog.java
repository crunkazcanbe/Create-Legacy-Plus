package nl.melonstudios.create.bitsnbobs;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockCasing;
import nl.melonstudios.create.block.BlockEncasedCogwheel;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.tesr.TESRKineticBase;
import nl.melonstudios.create.tileentity.TileEntityEncasedCogwheel;
import nl.melonstudios.create.util.interfaces.IRotate;

import javax.annotation.Nullable;
import java.util.Random;

/**
 * Andesite / brass encased (large) flanged cogwheel: the casing goes on like on a plain cogwheel, the chain drive
 * stays on. Based on Create: Bits 'n' Bobs by Industrialists of Create (MIT): BnbEncasedFlangedCogBlock (+ renderer).
 */
public class EncasedFlangedCog extends BlockEncasedCogwheel implements IFlangedCog {
    public EncasedFlangedCog(boolean brass, boolean large) {
        super(brass, large, (brass ? "brass" : "andesite") + "_encased_" + (large ? "large_" : "") + "flanged_cogwheel");
    }

    /** industrial / weathered iron casings (IronEncased) reuse everything but the name */
    protected EncasedFlangedCog(boolean brass, boolean large, String name) { super(brass, large, name); }

    private BlockFlangedCog bare() { return this.large ? BnbInit.LARGE_FLANGED_COGWHEEL : BnbInit.SMALL_FLANGED_COGWHEEL; }

    /** same shaft rule as Create's casing: shafts only on the ends something connects to */
    public static IBlockState getEncasedState(World world, BlockPos pos, IBlockState cogState, boolean brass) {
        boolean large = ((BlockFlangedCog) cogState.getBlock()).isLargeCog();
        EncasedFlangedCog block = brass ? (large ? BnbInit.BRASS_ENCASED_LARGE_FLANGED : BnbInit.BRASS_ENCASED_FLANGED)
                : (large ? BnbInit.ANDESITE_ENCASED_LARGE_FLANGED : BnbInit.ANDESITE_ENCASED_FLANGED);
        EnumFacing.Axis axis = cogState.getValue(AXIS);
        IBlockState encased = block.getDefaultState().withProperty(AXIS, axis);
        for (EnumFacing.AxisDirection dir : EnumFacing.AxisDirection.values()) {
            EnumFacing d = EnumFacing.getFacingFromAxis(dir, axis);
            IBlockState adjacent = world.getBlockState(pos.offset(d));
            if (!(adjacent.getBlock() instanceof IRotate)) continue;
            if (!((IRotate) adjacent.getBlock()).hasShaftTowards(world, pos.offset(d), adjacent, d.getOpposite())) continue;
            encased = encased.withProperty(dir == EnumFacing.AxisDirection.POSITIVE ? TOP_SHAFT : BOTTOM_SHAFT, true);
        }
        return encased;
    }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World worldIn, int meta) { return new TE(); }

    @Override
    public Item getItemDropped(IBlockState state, Random rand, int fortune) { return Item.getItemFromBlock(this.bare()); }

    @Override
    public ItemStack getPickBlock(IBlockState state, RayTraceResult target, World world, BlockPos pos, EntityPlayer player) {
        if (target != null && target.sideHit != null && target.sideHit.getAxis() != state.getValue(AXIS)) return new ItemStack(this.bare());
        return new ItemStack(BlockInit.CASING, 1, this.brass ? BlockCasing.Variant.BRASS.getID() : BlockCasing.Variant.ANDESITE.getID());
    }

    @Override
    public boolean onSneakWrenched(World world, BlockPos pos, IBlockState state, EntityPlayer player) {
        if (!world.isRemote) {
            world.playEvent(2001, pos, net.minecraft.block.Block.getStateId(state));
            world.setBlockState(pos, this.bare().getDefaultState().withProperty(AXIS, state.getValue(AXIS)), 3);
        }
        return true;
    }

    public static class TE extends TileEntityEncasedCogwheel { }

    /** the flanged cogwheel (no shaft) turning inside, half shafts on connected ends, and the chain */
    @SideOnly(Side.CLIENT)
    public static class Renderer extends TESRKineticBase<TE> {
        @Override
        protected void render(TE te, float pt, float alpha) {
            IBlockState state = te.getState();
            if (!(state.getBlock() instanceof EncasedFlangedCog)) return;
            EnumFacing.Axis axis = state.getValue(AXIS);
            float speed = te.getSpeed();
            IBlockState cog = BnbRender.of(te.isLarge() ? BnbRender.Part.LARGE_FLANGED_SHAFTLESS : BnbRender.Part.SMALL_FLANGED_SHAFTLESS, axis);
            this.rotateModel(this.calculateAngle(te, axis, pt, speed), axis, this.mc.getBlockRendererDispatcher().getModelForState(cog), cog, 1.0F);
            if (state.getValue(TOP_SHAFT)) this.spinHalfShaft(te, speed, EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.POSITIVE, axis), pt);
            if (state.getValue(BOTTOM_SHAFT)) this.spinHalfShaft(te, speed, EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.NEGATIVE, axis), pt);
            if (te.chain.isController()) ChainRenderer.render(te, this.getAdjustedTime(pt));
        }
    }
}
