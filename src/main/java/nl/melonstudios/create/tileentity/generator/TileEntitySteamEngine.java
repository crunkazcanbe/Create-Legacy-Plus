package nl.melonstudios.create.tileentity.generator;

import com.melonstudios.melonlib.misc.AABB;
import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.FluidRegistry;
import nl.melonstudios.create.block.BlockShaft;
import nl.melonstudios.create.block.BlockKineticDirectionalBase;
import nl.melonstudios.create.block.BlockKineticRotatedPillarBase;
import nl.melonstudios.create.tileentity.TileEntityBlazeBurner;
import nl.melonstudios.create.tileentity.TileEntityFluidTank;
import nl.melonstudios.create.tileentity.TileEntityKinetic;
import nl.melonstudios.create.tileentity.TileEntityKineticGeneratorBase;

import java.io.IOException;
import java.util.LinkedList;
import java.util.List;

/**
 * Boiler rules (simplified Create): level = min(heat, size, water) capped at 9.
 *  heat: blaze burner 4 (superheated 8), fire / lava / magma 1, under the bottom tank of the column.
 *  size: 2 per tank block.  water: each level boils 10 mB of water per second from the column.
 * Output: 16 rpm per level up to 64 rpm, 64 stress capacity per level.
 * ponytail: every engine on one boiler gets the full level (Create shares it); split when people stack engines.
 */
public class TileEntitySteamEngine extends TileEntityKineticGeneratorBase {
    public static final int MAX_LEVEL = 9, WATER_PER_LEVEL = 10;
    public int level;

    public EnumFacing facing() { return this.getState().getValue(BlockKineticDirectionalBase.FACING); }

    public BlockPos shaftPos() { return this.pos.offset(this.facing(), 2); }

    /** the shaft this engine drives, if it is a plain shaft across the engine */
    public boolean shaftOk() {
        IBlockState s = this.world.getBlockState(this.shaftPos());
        return s.getBlock() instanceof BlockShaft && s.getValue(BlockKineticRotatedPillarBase.AXIS) != this.facing().getAxis();
    }

    @Override
    public float getGeneratedSpeed() {
        return this.level > 0 && this.world != null && this.shaftOk() ? Math.min(64, 16 * this.level) : 0.0F;
    }

    @Override
    public float calculateCapacity() { return this.lastCapacityProvided = 64.0F * this.level; }

    @Override
    public void tick() {
        super.tick();
        if (this.isVirtual() || this.world.isRemote || this.world.getTotalWorldTime() % 20 != 0) return;
        int old = this.level;
        boolean hadShaft = this.lastShaft;
        this.level = this.boil();
        this.lastShaft = this.shaftOk();
        if (old != this.level || hadShaft != this.lastShaft) { this.updateGeneratedRotation(); this.sync(); }
    }
    private boolean lastShaft;

    private int boil() {
        TileEntity t = this.world.getTileEntity(this.pos.offset(this.facing().getOpposite()));
        if (t instanceof nl.melonstudios.create.util.SteamHeatSource) return Math.max(0, Math.min(MAX_LEVEL, ((nl.melonstudios.create.util.SteamHeatSource) t).steamEngineLevel()));
        if (!(t instanceof TileEntityFluidTank)) return 0;
        List<TileEntityFluidTank> col = ((TileEntityFluidTank) t).columnTanks();
        int heat = heatAt(col.get(0).getPos().down());
        int water = 0;
        for (TileEntityFluidTank c : col)
            if (c.tank.getFluid() != null && c.tank.getFluid().getFluid() == FluidRegistry.WATER) water += c.tank.getFluidAmount();
        int lvl = Math.min(MAX_LEVEL, Math.min(heat, Math.min(col.size() * 2, water / WATER_PER_LEVEL)));
        int use = lvl * WATER_PER_LEVEL;                                   // boil it off, top tanks first
        for (int i = col.size() - 1; i >= 0 && use > 0; i--) {
            TileEntityFluidTank c = col.get(i);
            if (c.tank.getFluid() == null || c.tank.getFluid().getFluid() != FluidRegistry.WATER) continue;
            int d = Math.min(use, c.tank.getFluidAmount());
            c.tank.drainInternal(d, true); use -= d;
        }
        return lvl;
    }

    private int heatAt(BlockPos p) {
        TileEntity te = this.world.getTileEntity(p);
        if (te instanceof TileEntityBlazeBurner) {
            int f = ((TileEntityBlazeBurner) te).fuelTicks;
            return f > 8000 ? 8 : f > 0 ? 4 : 0;
        }
        int newAge = nl.melonstudios.create.newage.NABlocks.boilerHeat(this.world.getBlockState(p));   // New Age heater
        if (newAge >= 0) return newAge;
        IBlockState hs = this.world.getBlockState(p);
        if (hs.getBlock() instanceof nl.melonstudios.create.util.interfaces.IHeatProvider) {          // Clockwork gas heater
            int h = ((nl.melonstudios.create.util.interfaces.IHeatProvider) hs.getBlock()).boilerHeat(this.world, p, hs);
            if (h >= 0) return h;
        }
        Block b = hs.getBlock();
        return b == Blocks.FIRE || b == Blocks.LAVA || b == Blocks.FLOWING_LAVA || b == Blocks.MAGMA ? 1 : 0;
    }

    // --- the 2-block link to the driven shaft ---
    @Override
    public LinkedList<BlockPos> addPropagationLocations(nl.melonstudios.create.util.interfaces.IRotate block, IBlockState state, LinkedList<BlockPos> neighbours) {
        neighbours.add(this.shaftPos());
        return neighbours;
    }

    @Override
    public float propagateRotationTo(TileEntityKinetic target, IBlockState stateFrom, IBlockState stateTo, BlockPos diff, boolean viaAxes, boolean viaCogs) {
        return target.getPos().equals(this.shaftPos()) && this.shaftOk() ? 1.0F : 0.0F;
    }

    @Override
    public boolean isCustomConnection(TileEntityKinetic other, IBlockState state, IBlockState otherState) {
        return other.getPos().equals(this.shaftPos()) && this.shaftOk();
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) { super.writeToNBT(nbt); nbt.setByte("boiler", (byte) this.level); return nbt; }

    @Override
    public void readFromNBT(NBTTagCompound nbt) { super.readFromNBT(nbt); this.level = nbt.getByte("boiler"); }

    @Override
    public void writePacket(TrackedByteBuf buf) throws IOException { super.writePacket(buf); buf.writeByte(this.level); }

    @Override
    public void readPacket(ByteBuf buf) throws IOException { super.readPacket(buf); this.level = buf.readUnsignedByte(); }

    @Override
    protected AxisAlignedBB createRenderBoundingBox() { return AABB.wrap(this.pos, 3); }
}
