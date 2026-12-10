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
import net.minecraft.util.math.MathHelper;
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
 * Create's steam engine (MIT, 6cd9c9be): the boiler it sits on (TileEntityFluidTank's BoilerData port) gives each engine an
 * efficiency; the engine turns its shaft at 16 rpm x (1 + 3 at full efficiency, else min(2, floor(eff x 4))) with
 * eff x 1024 su of capacity spread over that speed (Create PoweredShaftBlockEntity).
 */
public class TileEntitySteamEngine extends TileEntityKineticGeneratorBase {
    /** 0..1 share of the boiler; kept as 'level' 0..18 for the TESR/goggles (eff x 18) */
    public float efficiency;
    public int level;

    public EnumFacing facing() { return this.getState().getValue(BlockKineticDirectionalBase.FACING); }

    public BlockPos shaftPos() { return this.pos.offset(this.facing(), 2); }

    /** the shaft this engine drives, if it is a plain shaft across the engine */
    public boolean shaftOk() {
        IBlockState s = this.world.getBlockState(this.shaftPos());
        return s.getBlock() instanceof BlockShaft && s.getValue(BlockKineticRotatedPillarBase.AXIS) != this.facing().getAxis();
    }

    private int speedModifier() {
        return (int) (1 + (this.efficiency >= 1 ? 3 : Math.min(2, Math.floor(this.efficiency * 4))));
    }

    @Override
    public float getGeneratedSpeed() {
        return this.efficiency > 0 && this.world != null && this.shaftOk() ? 16 * this.speedModifier() : 0.0F;
    }

    @Override
    public float calculateCapacity() { return this.lastCapacityProvided = this.efficiency * 1024.0F / this.speedModifier(); }

    @Override
    public void tick() {
        super.tick();
        if (this.isVirtual() || this.world.isRemote || this.world.getTotalWorldTime() % 20 != 0) return;
        float old = this.efficiency;
        boolean hadShaft = this.lastShaft;
        this.efficiency = this.boil();
        this.level = Math.round(this.efficiency * 18);
        this.lastShaft = this.shaftOk();
        if (old != this.efficiency || hadShaft != this.lastShaft) { this.updateGeneratedRotation(); this.sync(); }
    }
    private boolean lastShaft;

    private float boil() {
        TileEntity t = this.world.getTileEntity(this.pos.offset(this.facing().getOpposite()));
        if (t instanceof nl.melonstudios.create.util.SteamHeatSource)   // Clockwork gas engine: level 0..9
            return Math.max(0, Math.min(9, ((nl.melonstudios.create.util.SteamHeatSource) t).steamEngineLevel())) / 9F;
        if (!(t instanceof TileEntityFluidTank)) return 0;
        TileEntityFluidTank tank = (TileEntityFluidTank) t;
        TileEntityFluidTank boiler = tank.controller(tank.boilerGroup());
        boiler.evaluateBoiler();
        return MathHelper.clamp(boiler.engineEfficiency(), 0, 1);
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
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) { super.writeToNBT(nbt); nbt.setFloat("Efficiency", this.efficiency); return nbt; }

    @Override
    public void readFromNBT(NBTTagCompound nbt) { super.readFromNBT(nbt); this.efficiency = nbt.getFloat("Efficiency"); this.level = Math.round(this.efficiency * 18); }

    @Override
    public void writePacket(TrackedByteBuf buf) throws IOException { super.writePacket(buf); buf.writeFloat(this.efficiency); }

    @Override
    public void readPacket(ByteBuf buf) throws IOException { super.readPacket(buf); this.efficiency = buf.readFloat(); this.level = Math.round(this.efficiency * 18); }

    @Override
    protected AxisAlignedBB createRenderBoundingBox() { return AABB.wrap(this.pos, 3); }
}
