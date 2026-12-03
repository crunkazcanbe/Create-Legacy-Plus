package nl.melonstudios.create.tileentity;

import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import nl.melonstudios.create.tileentity.marker.ITileEntityWithSubInteractions;
import nl.melonstudios.create.util.SubInteractionBox;
import nl.melonstudios.create.util.interfaces.ICogwheel;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Its own speed comes from the shaft; the large cog above gets ratio target/own, so it runs at exactly the target. */
public class TileEntityRotationSpeedController extends TileEntityKinetic implements ITileEntityWithSubInteractions {
    public static final int MAX = 256;
    public int target = 16;
    private float appliedFor = Float.NaN;
    private int appliedTarget = Integer.MIN_VALUE;
    private final List<SubInteractionBox> boxes = new ArrayList<>();

    public TileEntityRotationSpeedController() {
        SubInteractionBox.ScrollInteraction scroll = (player, sneaking, held, direction) -> {
            if (!SubInteractionBox.Helper.basicScrollRequirements(held, sneaking)) return false;
            int step = Math.abs(this.target) >= 64 ? 8 : Math.abs(this.target) >= 16 ? 4 : 1;
            this.target = Math.max(-MAX, Math.min(MAX, this.target + (int) Math.signum(direction) * step));
            if (player != null && !this.world.isRemote) player.sendStatusMessage(new TextComponentString("Target speed: " + this.target + " RPM"), true);
            this.sync();
            return true;
        };
        for (EnumFacing side : EnumFacing.HORIZONTALS) this.boxes.add(SubInteractionBox.Helper.createCenteredSide(side, 0.25F, scroll));
    }

    @Override
    public List<SubInteractionBox> getSubInteractionBoxes() { return this.boxes; }

    private boolean isOutput(BlockPos p) { return p.equals(this.pos.up()) && ICogwheel.isLargeCog(this.world.getBlockState(p)); }

    @Override
    public float propagateRotationTo(TileEntityKinetic target, IBlockState stateFrom, IBlockState stateTo, BlockPos diff, boolean viaAxes, boolean viaCogs) {
        if (!diff.equals(new BlockPos(0, 1, 0)) || !ICogwheel.isLargeCog(stateTo) || this.getSpeed() == 0) return 0;
        return this.target / this.getSpeed();
    }

    @Override
    public boolean isCustomConnection(TileEntityKinetic other, IBlockState state, IBlockState otherState) {
        return this.isOutput(other.getPos()) && this.getSpeed() != 0 && this.target != 0;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.world.isRemote) return;
        // when the input speed or the target changes, re-link only the output cog so it picks up the new ratio
        if (this.getSpeed() == this.appliedFor && this.target == this.appliedTarget) return;
        this.appliedFor = this.getSpeed(); this.appliedTarget = this.target;
        TileEntity te = this.world.getTileEntity(this.pos.up());
        if (te instanceof TileEntityKinetic && this.isOutputCog(te)) {
            TileEntityKinetic cog = (TileEntityKinetic) te;
            cog.detachKinetics();                 // drop everything the cog was driving
            cog.clearKineticInformation();        // no stale speed left to clash with the new one
            cog.sync();
            cog.attachKinetics();                 // pick up the new ratio from us
        }
    }

    private boolean isOutputCog(TileEntity te) { return ICogwheel.isLargeCog(this.world.getBlockState(te.getPos())); }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) { super.writeToNBT(nbt); nbt.setInteger("Target", this.target); return nbt; }

    @Override
    public void readFromNBT(NBTTagCompound nbt) { super.readFromNBT(nbt); if (nbt.hasKey("Target")) this.target = nbt.getInteger("Target"); }

    @Override
    public void writePacket(TrackedByteBuf buf) throws IOException { super.writePacket(buf); buf.writeShort(this.target); }

    @Override
    public void readPacket(ByteBuf buf) throws IOException { super.readPacket(buf); this.target = buf.readShort(); }
}
