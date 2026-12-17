package nl.melonstudios.create.tileentity.actor;

import com.melonstudios.melonlib.tileentity.ISyncedTE;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityMinecart;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Rotation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import nl.melonstudios.create.block.actor.BlockBearingBase;
import nl.melonstudios.create.block.actor.BlockMechanicalPiston;
import nl.melonstudios.create.block.actor.BlockMechanicalPistonHead;
import nl.melonstudios.create.block.BlockPistonPole;
import nl.melonstudios.create.entity.EntityContraptionBase;
import nl.melonstudios.create.entity.EntityContraptionBearing;
import nl.melonstudios.create.entity.EntityContraptionCart;
import nl.melonstudios.create.entity.EntityContraptionPiston;
import nl.melonstudios.create.entity.EntityContraptionPulley;
import nl.melonstudios.create.entity.EntityGlue;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.init.SoundInit;
import nl.melonstudios.create.kinetics.contraption.Contraption;
import nl.melonstudios.create.kinetics.contraption.GluedSurface;
import nl.melonstudios.create.kinetics.contraption.IContraptionActor;
import nl.melonstudios.create.kinetics.contraption.TrackedPouf;
import nl.melonstudios.create.tileentity.TileEntityKinetic;
import nl.melonstudios.create.util.BlockRotationHelper;

import javax.annotation.Nullable;
import java.util.Map;

/**
 * Creative Mover, server side: set any contraption down somewhere else, turned in quarter turns about Y. Its blocks
 * land at the new spot and the block that drives it (bearing, piston + poles, rope pulley + rope) moves along; then
 * bearings / pistons pick it up again straight away ("keep"). Pulleys and gantries pick their load up again by
 * themselves once they turn. Carts: the minecart is teleported. Trains go through EntityContraptionTrain.relocate.
 * Lives in this package so it can call the controllers' own (protected) assemble code instead of copying it.
 */
public final class ContraptionMover {
    private ContraptionMover() { }

    public static final Rotation[] TURNS = {Rotation.NONE, Rotation.CLOCKWISE_90, Rotation.CLOCKWISE_180, Rotation.COUNTERCLOCKWISE_90};

    /** where the contraption's local origin goes so that its {@code grabbed} block lands on {@code target} */
    public static BlockPos anchor(BlockPos target, BlockPos grabbed, int turns) {
        return target.subtract(BlockRotationHelper.transform(BlockPos.ORIGIN, EnumFacing.Axis.Y, TURNS[turns & 3], grabbed));
    }

    public static boolean free(World w, BlockPos p, @Nullable BlockPos ignore) {
        return p.equals(ignore) || w.isAirBlock(p) || w.getBlockState(p).getBlock().isReplaceable(w, p);
    }

    /** does every block fit at {@code a}? (the old controller cell counts as free: it moves away) */
    public static boolean fits(World w, Contraption c, BlockPos a, int turns, @Nullable BlockPos ignore) {
        Rotation rot = TURNS[turns & 3];
        for (BlockPos l : c.blocks.keySet())
            if (!free(w, BlockRotationHelper.transform(a, EnumFacing.Axis.Y, rot, l), ignore)) return false;
        return true;
    }

    /** the block that drives a contraption: its cell now and its cell in the contraption's own frame */
    private static final class Controller {
        final BlockPos pos, local;
        final TileEntity te;
        Controller(BlockPos pos, BlockPos local, TileEntity te) { this.pos = pos; this.local = local; this.te = te; }
    }

    @Nullable
    private static Controller controllerOf(World w, EntityContraptionBase e) {
        if (e instanceof EntityContraptionBearing && ((EntityContraptionBearing) e).bearingPos != null) {
            TileEntity te = w.getTileEntity(((EntityContraptionBearing) e).bearingPos);
            if (te instanceof TileEntityBearingBase)    // contraption origin = the block in front of the bearing
                return new Controller(te.getPos(), BlockPos.ORIGIN.offset(((TileEntityBearingBase) te).getFacing().getOpposite()), te);
        }
        if (e instanceof EntityContraptionPiston && ((EntityContraptionPiston) e).pistonPos != null) {
            TileEntity te = w.getTileEntity(((EntityContraptionPiston) e).pistonPos);
            if (te instanceof TileEntityMechanicalPiston) {   // origin = in front of the head, 1 + extension blocks out
                TileEntityMechanicalPiston p = (TileEntityMechanicalPiston) te;
                return new Controller(te.getPos(), BlockPos.ORIGIN.offset(p.getFacing().getOpposite(), 1 + Math.max(0, Math.round(p.extension))), te);
            }
        }
        if (e instanceof EntityContraptionPulley) {
            EntityContraptionPulley pe = (EntityContraptionPulley) e;
            TileEntity te = w.getTileEntity(pe.pulleyPos);
            if (te instanceof TileEntityRopePulley) return new Controller(pe.pulleyPos, pe.pulleyPos.subtract(pe.start), te);
        }
        return null;
    }

    /** where the driving block would land, or null (no controller); the client draws it in the ghost */
    @Nullable
    public static BlockPos controllerTarget(World w, EntityContraptionBase e, BlockPos target, BlockPos grabbed, int turns) {
        Controller k = controllerOf(w, e);
        return k == null ? null : BlockRotationHelper.transform(anchor(target, grabbed, turns), EnumFacing.Axis.Y, TURNS[turns & 3], k.local);
    }

    /** contraption + its driving block fit there (same check on the client ghost and the server) */
    public static boolean fitsAt(World w, EntityContraptionBase e, BlockPos target, BlockPos grabbed, int turns) {
        Contraption c = e.attachedContraption();
        if (c == null) return false;
        Controller k = controllerOf(w, e);
        BlockPos a = anchor(target, grabbed, turns);
        if (!fits(w, c, a, turns, k == null ? null : k.pos)) return false;
        if (k == null) return true;
        BlockPos kNew = BlockRotationHelper.transform(a, EnumFacing.Axis.Y, TURNS[turns & 3], k.local);
        return free(w, kNew, k.pos) && !c.blocks.containsKey(k.local);
    }

    /**
     * Set {@code e} down with its {@code grabbed} block on {@code target}. keep = stay a contraption where the
     * controller can (bearings, pistons) / teleport a cart; else it all turns into blocks. Returns null or a lang key.
     */
    @Nullable
    public static String setDown(World w, EntityContraptionBase e, BlockPos target, BlockPos grabbed, int turns, boolean keep) {
        Contraption c = e.attachedContraption();
        if (c == null || e.isDead) return "create.mover.why.gone";
        if (keep && e instanceof EntityContraptionCart) {
            Entity cart = e.getRidingEntity();
            if (!(cart instanceof EntityMinecart)) return "create.mover.why.gone";
            cart.setPositionAndUpdate(target.getX() + 0.5, target.getY(), target.getZ() + 0.5);
            cart.motionX = cart.motionY = cart.motionZ = 0;
            return null;
        }
        Rotation rot = TURNS[turns & 3];
        BlockPos a = anchor(target, grabbed, turns);
        Controller k = controllerOf(w, e);
        BlockPos kNew = k == null ? null : BlockRotationHelper.transform(a, EnumFacing.Axis.Y, rot, k.local);
        if (!fitsAt(w, e, target, grabbed, turns)) return "create.mover.why.obstructed";

        // take the controller apart from its contraption first, so breaking it does not drop the blocks where they were
        IBlockState kState = null;
        NBTTagCompound kNbt = null;
        if (k != null) {
            kState = w.getBlockState(k.pos);
            if (k.te instanceof TileEntityBearingBase) { ((TileEntityBearingBase) k.te).attachedContraptionEntity = null; ((TileEntityBearingBase) k.te).attachedContraptionUUID = null; }
            if (k.te instanceof TileEntityMechanicalPiston) { ((TileEntityMechanicalPiston) k.te).attachedContraptionEntity = null; ((TileEntityMechanicalPiston) k.te).attachedContraptionUUID = null; }
            if (k.te instanceof TileEntityRopePulley) { ((TileEntityRopePulley) k.te).load = null; ((TileEntityRopePulley) k.te).running = false; }
            kNbt = k.te.writeToNBT(new NBTTagCompound());
        }
        if (e.isRiding()) e.dismountRidingEntity();
        w.removeEntity(e);
        if (k != null) w.setBlockToAir(k.pos);

        place(w, c, a, rot);
        if (k != null) placeController(w, k, kState, kNbt, kNew, rot, keep);
        w.playSound(null, target, SoundInit.contraption_disassemble, SoundCategory.BLOCKS, 1F, 1F);
        return null;
    }

    /** the contraption's blocks, tile entities, glue and seats at anchor {@code a} (cf. EntityContraptionCart.disassemble) */
    public static void place(World w, Contraption c, BlockPos a, Rotation rot) {
        for (Map.Entry<BlockPos, IBlockState> e : c.blocks.entrySet()) {
            BlockPos at = BlockRotationHelper.transform(a, EnumFacing.Axis.Y, rot, e.getKey());
            w.setBlockState(at, BlockRotationHelper.rotate(e.getValue(), EnumFacing.Axis.Y, rot), 2);
            w.removeTileEntity(at);
            TileEntity te = c.tileEntities.get(e.getKey());
            if (te == null) continue;
            if (te instanceof IContraptionActor) ((IContraptionActor) te).setOnContraption(false);
            te.setPos(at);
            TileEntity copy = TileEntity.create(w, te.writeToNBT(new NBTTagCompound()));
            if (copy == null) continue;
            copy.validate();
            w.setTileEntity(at, copy);
            if (copy instanceof TileEntityKinetic) { ((TileEntityKinetic) copy).speed = 0; ((TileEntityKinetic) copy).attachKinetics(); }
            if (copy instanceof ISyncedTE) ((ISyncedTE) copy).sync();
            else copy.markDirty();
        }
        nl.melonstudios.create.entity.EntityGlueBox.respawn(w, c.glueBoxes, q -> BlockRotationHelper.transform(a, EnumFacing.Axis.Y, rot, q));
        for (GluedSurface g : c.gluedSurfaces) {
            EntityGlue glue = new EntityGlue(w, new GluedSurface(BlockRotationHelper.transform(a, EnumFacing.Axis.Y, rot, g.pos),
                    BlockRotationHelper.rotate(g.side, EnumFacing.Axis.Y, rot)));
            glue.wasCovered = true;
            w.spawnEntity(glue);
        }
        for (TrackedPouf pf : c.poufs) if (pf.entity != null) w.removeEntity(pf.entity);
        for (Map.Entry<BlockPos, IBlockState> e : c.blocks.entrySet())
            w.notifyNeighborsOfStateChange(BlockRotationHelper.transform(a, EnumFacing.Axis.Y, rot, e.getKey()), e.getValue().getBlock(), false);
    }

    private static void placeController(World w, Controller k, IBlockState state, NBTTagCompound nbt, BlockPos at, Rotation rot, boolean keep) {
        state = BlockRotationHelper.rotate(state, EnumFacing.Axis.Y, rot);
        int ext = k.te instanceof TileEntityMechanicalPiston ? Math.max(0, Math.round(((TileEntityMechanicalPiston) k.te).extension)) : 0;
        if (k.te instanceof TileEntityBearingBase) state = state.withProperty(BlockBearingBase.ASSEMBLED, false);
        if (k.te instanceof TileEntityMechanicalPiston && ext == 0) state = BlockMechanicalPiston.setAssembled(state, false);
        w.setBlockState(at, state, 3);
        nbt.setInteger("x", at.getX()); nbt.setInteger("y", at.getY()); nbt.setInteger("z", at.getZ());
        TileEntity te = TileEntity.create(w, nbt);
        if (te == null) return;
        te.validate();
        w.setTileEntity(at, te);
        if (te instanceof TileEntityKinetic) { ((TileEntityKinetic) te).speed = 0; ((TileEntityKinetic) te).attachKinetics(); }

        if (te instanceof TileEntityBearingBase) {
            TileEntityBearingBase b = (TileEntityBearingBase) te;
            b.attachedContraptionEntity = null; b.attachedContraptionUUID = null;
            b.angle = b.angleOld = 0;
            if (keep) b.assemble();
            b.sync();
        } else if (te instanceof TileEntityMechanicalPiston) {
            // poles + head back into the world like TileEntityMechanicalPiston.disassemble, then pick it all up again
            TileEntityMechanicalPiston p = (TileEntityMechanicalPiston) te;
            TileEntityMechanicalPiston old = (TileEntityMechanicalPiston) k.te;
            p.attachedContraptionEntity = null; p.attachedContraptionUUID = null;
            EnumFacing facing = p.getFacing();
            int behind = Math.max(0, old.numExtensionPoles - ext);
            IBlockState pole = BlockInit.PISTON_POLE.getDefaultState().withProperty(BlockPistonPole.AXIS, facing.getAxis());
            for (int i = -behind; i <= ext; i++) {
                BlockPos q = at.offset(facing, i);
                if (i == 0 || !free(w, q, null) && !(w.getBlockState(q).getBlock() instanceof nl.melonstudios.create.bitsnbobs.IronEncased.Pole)) continue;
                if (i != ext) { nl.melonstudios.create.bitsnbobs.IronEncased.putPole(w, q, facing.getAxis()); continue; }
                w.setBlockState(q, BlockInit.PISTON_HEAD.getDefaultState().withProperty(BlockMechanicalPistonHead.FACING, facing)
                        .withProperty(BlockMechanicalPistonHead.STICKY, p.isSticky()));
            }
            p.numExtensionPoles = -1;
            if (keep && (behind > 0 || ext > 0 && p.isSticky())) { p.assemblyChanged = false; p.assemble(behind > 0); }
            p.sync();
        } else if (te instanceof TileEntityRopePulley) {
            // hang the rope down to just above the load, magnet at the end (like TileEntityRopePulley.stop)
            TileEntityRopePulley p = (TileEntityRopePulley) te;
            int n = k.local.getY() - 1, hung = 0;
            for (int i = 1; i <= n; i++) {
                BlockPos q = at.down(i);
                if (!free(w, q, null)) break;
                w.setBlockState(q, (i == n ? p.magnetBlock() : p.ropeBlock()).getDefaultState());
                hung = i;
            }
            if (hung > 0 && hung < n) w.setBlockState(at.down(hung), p.magnetBlock().getDefaultState());
            p.load = null; p.running = false;
            p.offset = p.prevOffset = hung;
            p.sync();
        }
    }
}
