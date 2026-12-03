package nl.melonstudios.create.clockwork;

import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.aeronautics.AeroBlocks;
import nl.melonstudios.create.block.BlockKineticDirectionalBase;
import nl.melonstudios.create.tileentity.TileEntityKineticGeneratorBase;
import nl.melonstudios.create.util.interfaces.IHeatProvider;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.io.IOException;

/**
 * Clockwork's Sterling Engine (SterlingEngineBlockEntity + GasEngineLogic, Apache-2.0): a hot-air engine that turns
 * heat into rotation on its shaft (both ends, along its facing). Efficiency = one bar per 60 K above 290 K, 20 bars
 * = full; speed 16 x (1 + up to 3) RPM; stress capacity = efficiency x 16384 SU in total. Clockwork reads the gas
 * duct's temperature (Kelvin); until our gas network exists (phase 2) it reads the heat source below it or beside it:
 * fire 700 K, magma 650 K, lava 1100 K, a Blaze Burner 450 / 1000 / 1500 K (smouldering / kindled / seething).
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class CwEngine {
    private CwEngine() { }

    static final double OFFSET = 290.0;

    /** temperature (K) a block gives a Sterling Engine touching it; 290 = nothing */
    static double heatOf(World w, BlockPos p) {
        IBlockState s = w.getBlockState(p);
        if (s.getBlock() instanceof CwGas.GasBlock) {                       // phase 2: the gas in a duct (Clockwork's own rule)
            CwGas.Node n = CwGas.node(w, p);
            return n != null ? n.temperature() : OFFSET;
        }
        if (s.getBlock() instanceof IHeatProvider) {
            int h = ((IHeatProvider) s.getBlock()).getHeat(w, p, s);
            return h >= 2 ? 1500 : h == 1 ? 1000 : 450;
        }
        if (s.getBlock() == Blocks.LAVA || s.getBlock() == Blocks.FLOWING_LAVA) return 1100;
        if (s.getBlock() == Blocks.FIRE) return 700;
        if (s.getBlock() == Blocks.MAGMA) return 650;
        if (s.getBlock() == Blocks.LIT_FURNACE) return 600;
        return OFFSET;
    }

    /** Clockwork GasEngineLogic.tempToEfficiency */
    static float efficiency(double kelvin) {
        int steps = (int) Math.floor((kelvin - OFFSET) / CwContent.Cfg.sterlingTemperatureStep);
        return Math.max(0, Math.min(1, steps / 20F));
    }

    /** Clockwork GasEngineLogic.getSpeedModifier */
    static int speedModifier(float eff) { return 1 + (eff >= 1 ? 3 : Math.min(2, (int) Math.floor(eff * 4))); }

    public static class SterlingEngine extends BlockKineticDirectionalBase implements ITileEntityProvider {
        public SterlingEngine() {
            super(Material.IRON, MapColor.IRON);
            this.setHardness(2.5F);
            this.setSoundType(SoundType.METAL);
        }

        @Override
        public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side.getAxis() == state.getValue(FACING).getAxis(); }

        @Override
        public EnumFacing.Axis getRotationAxis(IBlockState state) { return state.getValue(FACING).getAxis(); }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new SterlingTE(); }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isOpaqueCube(IBlockState s) { return false; }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isFullCube(IBlockState s) { return false; }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || !player.getHeldItem(hand).isEmpty()) return false;
            TileEntity te = world.getTileEntity(pos);
            if (!world.isRemote && te instanceof SterlingTE) {
                SterlingTE s = (SterlingTE) te;
                AeroBlocks.say(player, "create.clockwork.sterling_status", Math.round(s.kelvin), Math.round(s.efficiency * 20), Math.round(s.getGeneratedSpeed()),
                        Math.round(s.efficiency * CwContent.Cfg.sterlingStressCapacity));
            }
            return true;
        }

        @Override
        public void randomDisplayTick(IBlockState state, World w, BlockPos p, java.util.Random r) {
            TileEntity te = w.getTileEntity(p);
            if (te instanceof SterlingTE && ((SterlingTE) te).efficiency > 0 && r.nextInt(3) == 0)
                w.spawnParticle(EnumParticleTypes.SMOKE_NORMAL, p.getX() + 0.3 + r.nextDouble() * 0.4, p.getY() + 1.0, p.getZ() + 0.3 + r.nextDouble() * 0.4, 0, 0.03, 0);
        }
    }

    public static class SterlingTE extends TileEntityKineticGeneratorBase {
        double kelvin = OFFSET;
        float efficiency;

        EnumFacing facing() {
            IBlockState s = this.getState();
            return s.getBlock() instanceof SterlingEngine ? s.getValue(BlockKineticDirectionalBase.FACING) : EnumFacing.NORTH;
        }

        @Override
        public void tickLazy() {
            super.tickLazy();
            if (this.world == null || this.world.isRemote || this.isVirtual()) return;
            EnumFacing.Axis shaft = this.facing().getAxis();
            BlockPos src = this.pos.down();
            double best = heatOf(this.world, src);
            for (EnumFacing f : EnumFacing.HORIZONTALS) {
                if (f.getAxis() == shaft) continue;
                double h = heatOf(this.world, this.pos.offset(f));
                if (h > best) { best = h; src = this.pos.offset(f); }
            }
            // a duct pays for the work: Clockwork's sterlingEngineMaxHeatLoss, 5 kJ a tick at full efficiency
            CwGas.Node n = this.world.getBlockState(src).getBlock() instanceof CwGas.GasBlock ? CwGas.node(this.world, src) : null;
            if (n != null && this.efficiency > 0) n.heat(-this.efficiency * 5000.0);                    // tickLazy runs every tick here
            // like Clockwork's efficiency smoothing: the engine warms up / cools down over a few seconds
            this.kelvin += (best - this.kelvin) * CwContent.Cfg.sterlingSmoothing;
            float eff = efficiency(this.kelvin);
            if (eff != this.efficiency) {
                this.efficiency = eff;
                this.updateGeneratedRotation();
            }
        }

        @Override
        public float getGeneratedSpeed() {
            if (this.efficiency <= 0) return 0;
            float dir = this.facing().getAxisDirection() == EnumFacing.AxisDirection.POSITIVE ? 1 : -1;
            return dir * 16F * speedModifier(this.efficiency);
        }

        /** capacity per RPM so the total is efficiency x sterlingStressCapacity SU */
        @Override
        public float calculateCapacity() {
            float rpm = 16F * speedModifier(this.efficiency);
            float total = (float) Math.floor(this.efficiency * CwContent.Cfg.sterlingStressCapacity);
            return this.lastCapacityProvided = this.efficiency <= 0 ? 0 : total / rpm;
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
            super.writeToNBT(nbt);
            nbt.setDouble("Kelvin", this.kelvin);
            nbt.setFloat("TotalEfficiency", this.efficiency);
            return nbt;
        }

        @Override
        public void readFromNBT(NBTTagCompound nbt) {
            super.readFromNBT(nbt);
            this.kelvin = nbt.hasKey("Kelvin") ? nbt.getDouble("Kelvin") : OFFSET;
            this.efficiency = nbt.getFloat("TotalEfficiency");
        }

        @Override
        public void writePacket(TrackedByteBuf buf) throws IOException {
            super.writePacket(buf);
            buf.writeFloat(this.efficiency);
        }

        @Override
        public void readPacket(ByteBuf buf) throws IOException {
            super.readPacket(buf);
            this.efficiency = buf.readFloat();
        }
    }
}
