package nl.melonstudios.create.tileentity;

import com.melonstudios.melonlib.misc.BlockStateProperties;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.tesr.TESRKineticBase;
import nl.melonstudios.create.util.Utils;
import nl.melonstudios.create.util.interfaces.ICogwheel;
import nl.melonstudios.create.util.interfaces.IRotate;

import java.io.IOException;
import java.util.LinkedList;

public class TileEntityCogwheel extends TileEntityKinetic {
    /** Bits 'n' Bobs chain drive membership (nl.melonstudios.create.bitsnbobs) */
    public final nl.melonstudios.create.bitsnbobs.ChainLink chain = new nl.melonstudios.create.bitsnbobs.ChainLink(this);
    /** Bits 'n' Bobs cogwheel material: planks metadata (0 oak .. 5 dark oak), -1 = the cogwheel's own wood */
    public int material = -1;

    public boolean isLarge() {
        return ((ICogwheel)this.getBlockType()).isLargeCog();
    }

    @SideOnly(Side.CLIENT)
    public EnumFacing.Axis getRenderAxis() {
        return this.getState().getValue(BlockStateProperties.AXIS);
    }

    @Override
    public LinkedList<BlockPos> addPropagationLocations(IRotate block, IBlockState state, LinkedList<BlockPos> neighbours) {
        super.addPropagationLocations(block, state, neighbours);
        this.chain.addPropagationLocations(neighbours);

        if (!this.isLarge()) return neighbours;

        EnumFacing.Axis axis = this.getState().getValue(BlockStateProperties.AXIS);

        BlockPos pos1 = this.getPos().offset(EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.POSITIVE, axis));
        for (EnumFacing facing : Utils.getSurrounding(axis)) neighbours.add(pos1.offset(facing));
        BlockPos pos2 = this.getPos().offset(EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.NEGATIVE, axis));
        for (EnumFacing facing : Utils.getSurrounding(axis)) neighbours.add(pos2.offset(facing));

        return neighbours;
    }

    @Override
    public float getAxisShift(EnumFacing.Axis axis) {
        return TESRKineticBase.isAxisShifted(this.pos, axis) ? 22.5F : (this.isLarge() ? 11.25F : 0.0F);
    }

    @Override
    protected AxisAlignedBB createRenderBoundingBox() {
        AxisAlignedBB bb = super.createRenderBoundingBox().grow(1), c = this.chain.renderBounds();
        return c == null ? bb : bb.union(c);
    }

    // ---- chain drive hooks
    @Override
    public float propagateRotationTo(TileEntityKinetic target, IBlockState stateFrom, IBlockState stateTo, BlockPos diff,
                                     boolean connectedViaAxes, boolean connectedViaCogs) {
        float c = this.chain.propagateRotationTo(target, diff, connectedViaAxes);
        return c != 0 ? c : super.propagateRotationTo(target, stateFrom, stateTo, diff, connectedViaAxes, connectedViaCogs);
    }

    @Override
    public void tick() {
        super.tick();
        this.chain.tick();
    }

    @Override
    public void remove() {
        super.remove();
        this.chain.onRemoved();
    }

    @Override
    public void onChunkUnload() {
        super.onChunkUnload();
        this.chain.onUnload();
    }

    @Override
    public net.minecraft.nbt.NBTTagCompound writeToNBT(net.minecraft.nbt.NBTTagCompound compound) {
        super.writeToNBT(compound);
        this.chain.write(compound);
        if (this.material >= 0) compound.setInteger("CogMaterial", this.material);
        return compound;
    }

    @Override
    public void readFromNBT(net.minecraft.nbt.NBTTagCompound compound) {
        super.readFromNBT(compound);
        this.chain.read(compound);
        this.material = compound.hasKey("CogMaterial") ? compound.getInteger("CogMaterial") : -1;
    }

    @Override
    public void writePacket(com.melonstudios.melonlib.network.TrackedByteBuf buf) throws IOException {
        super.writePacket(buf);
        this.chain.writePacket(buf);
        buf.writeByte(this.material);
    }

    @Override
    public void readPacket(io.netty.buffer.ByteBuf buf) throws IOException {
        super.readPacket(buf);
        this.chain.readPacket(buf);
        this.material = buf.readByte();
    }

    @Override
    @SideOnly(Side.CLIENT)
    public double getMaxRenderDistanceSquared() {
        double d = super.getMaxRenderDistanceSquared();
        return this.chain.isController() ? d + 64 * 64 : d;
    }
}
