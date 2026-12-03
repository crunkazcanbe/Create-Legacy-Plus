package nl.melonstudios.create.kinetics.contraption.accessor;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import nl.melonstudios.create.kinetics.contraption.ActorContext;
import nl.melonstudios.create.kinetics.contraption.Contraption;
import nl.melonstudios.create.kinetics.contraption.ContraptionInventory;
import nl.melonstudios.create.util.BlockRotationHelper;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Accessor for contraptions that only translate and turn about Y (minecart contraptions; with angle 0 also pistons and
 * gantries). Local (0,0,0) is the anchor block, whose centre sits at (cx, cy, cz) in the world; angle uses the bearing
 * convention (GlStateManager.rotate(angle, 0, 1, 0) / BlockRotationHelper.rotateNormal on Y).
 */
public class CAccessorYaw implements IContraptionAccessor {
    public double cx, cy, cz;
    public float angle;
    private final Contraption contraption;
    private final Runnable pause;

    public CAccessorYaw(Contraption contraption, Runnable pause) {
        this.contraption = contraption;
        this.pause = pause;
    }

    public CAccessorYaw at(double cx, double cy, double cz, float angle) {
        this.cx = cx; this.cy = cy; this.cz = cz; this.angle = angle;
        return this;
    }

    @Override
    public BlockPos getWorldPos(BlockPos localPos) {
        Vector3f v = new Vector3f();
        this.getWorldPos(localPos, v);
        return new BlockPos(Math.floor(v.x), Math.floor(v.y), Math.floor(v.z));
    }

    @Override
    public BlockPos getWorldPos(Vector3fc localPos) {
        Vector3f v = new Vector3f();
        this.getWorldPos(localPos, v);
        return new BlockPos(Math.floor(v.x), Math.floor(v.y), Math.floor(v.z));
    }

    @Override
    public void getWorldPos(BlockPos localPos, Vector3f store) {
        BlockRotationHelper.rotateNormal(localPos, EnumFacing.Axis.Y, this.angle, store);
        store.add((float) this.cx, (float) this.cy, (float) this.cz);
    }

    @Override
    public void getWorldPos(Vector3fc localPos, Vector3f store) {
        BlockRotationHelper.rotateNormal(localPos, EnumFacing.Axis.Y, this.angle, store);
        store.add((float) this.cx, (float) this.cy, (float) this.cz);
    }

    @Override
    public void getNormal(EnumFacing facing, Vector3f store) {
        BlockRotationHelper.rotateNormal(facing.getDirectionVec(), EnumFacing.Axis.Y, this.angle, store);
    }

    @Override
    public void pauseContraption() { this.pause.run(); }

    @Override
    public ContraptionInventory getInventory() { return this.contraption.inventory; }

    /** ticks every actor of the contraption at the accessor's current placement (Create's tickActors) */
    public void tickActors(net.minecraft.world.World world) { this.tickActors(world, a -> true); }

    public void tickActors(net.minecraft.world.World world, java.util.function.Predicate<nl.melonstudios.create.kinetics.contraption.IContraptionActor> which) {
        if (this.contraption.actors.isEmpty()) return;
        Vector3f old = new Vector3f(), movement = new Vector3f();
        for (ActorContext ctx : this.contraption.actors) {
            if (!which.test(ctx.actor)) continue;
            if (nl.melonstudios.create.legacyplus.ContraptionControls.isActorDisabled(this.contraption, ctx)) continue;   // Contraption Controls
            old.set(ctx.worldPos);
            this.getWorldPos(ctx.pos, ctx.worldPos);
            int ox = ctx.actorWorldPos.getX(), oy = ctx.actorWorldPos.getY(), oz = ctx.actorWorldPos.getZ();
            ctx.actorWorldPos.setPos(Math.floor(ctx.worldPos.x), Math.floor(ctx.worldPos.y), Math.floor(ctx.worldPos.z));
            movement.set(ctx.worldPos).sub(old);
            ctx.actor.contraptionTick(this, world, ctx.worldPos, ctx.actorWorldPos,
                    ox != ctx.actorWorldPos.getX() || oy != ctx.actorWorldPos.getY() || oz != ctx.actorWorldPos.getZ(), movement);
        }
    }
}
