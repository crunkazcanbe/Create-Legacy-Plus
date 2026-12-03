package nl.melonstudios.create.tileentity.redstone;

import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import nl.melonstudios.create.block.redstone.BlockRedstoneContact;
import nl.melonstudios.create.kinetics.contraption.IContraptionActor;
import nl.melonstudios.create.kinetics.contraption.accessor.IContraptionAccessor;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import javax.annotation.Nullable;

/**
 * Contraption side of the Redstone Contact, ported from Create's ContactMovementBehaviour (MIT): whenever the moving
 * contact reaches a new block, the contact it now faces (if that one faces back) is switched on; the previous one is
 * handed a block tick so it checks itself and switches off again.
 */
public class TileEntityRedstoneContact extends TileEntity implements IContraptionActor {
    private boolean moving;
    private boolean firstMovement = true;
    @Nullable
    private BlockPos lastContact;
    @Nullable
    private World lastWorld;

    @Override
    public void setOnContraption(boolean onContraption) {
        if (!onContraption) this.deactivateLastVisitedContact();
        this.moving = onContraption;
        this.firstMovement = true;
    }

    @Override
    public boolean isOnContraption() { return this.moving; }

    @Override
    public void contraptionTick(IContraptionAccessor contraption, World world, Vector3fc position, BlockPos blockPosition, boolean moved, Vector3fc movement) {
        if (world.isRemote || !moved) return;
        this.lastWorld = world;
        if (this.firstMovement) { this.firstMovement = false; return; }
        this.deactivateLastVisitedContact();

        EnumFacing local = this.localFacing();
        if (local == null) return;
        Vector3f n = new Vector3f();
        contraption.getNormal(local, n);
        EnumFacing dir = EnumFacing.getFacingFromVector(n.x, n.y, n.z);
        // Create: getActiveAreaOffset = 0.65 * facing, i.e. the contact visits the block just in front of its face
        BlockPos visited = blockPosition.offset(dir);
        IBlockState s = world.getBlockState(visited);
        if (!(s.getBlock() instanceof BlockRedstoneContact) || s.getValue(BlockRedstoneContact.FACING) != dir.getOpposite()) return;
        world.setBlockState(visited, s.withProperty(BlockRedstoneContact.POWERED, true), 3);
        this.lastContact = visited;
    }

    /** the contact's facing in contraption space: the contraption hands its tile entities their stored block state */
    @Nullable
    private EnumFacing localFacing() {
        return this.getBlockType() instanceof BlockRedstoneContact ? EnumFacing.getFront(this.getBlockMetadata() & 7) : null;
    }

    private void deactivateLastVisitedContact() {
        if (this.lastContact == null) return;
        World w = this.lastWorld != null ? this.lastWorld : this.world;
        BlockPos last = this.lastContact;
        this.lastContact = null;
        if (w == null || w.isRemote) return;
        IBlockState s = w.getBlockState(last);
        if (s.getBlock() instanceof BlockRedstoneContact) w.scheduleUpdate(last, s.getBlock(), 1);
    }
}
