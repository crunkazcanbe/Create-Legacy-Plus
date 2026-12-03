package nl.melonstudios.create.tileentity.actor;

import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import nl.melonstudios.create.block.actor.BlockGantryCarriage;
import nl.melonstudios.create.entity.EntityContraptionGantry;
import nl.melonstudios.create.init.SoundInit;
import nl.melonstudios.create.kinetics.contraption.Contraption;
import nl.melonstudios.create.kinetics.contraption.ContraptionAssembly;
import nl.melonstudios.create.kinetics.contraption.ContraptionResult;

/** waits for its gantry shaft to turn, then picks itself (and what is glued to it) up and rides */
public class TileEntityGantryCarriage extends TileEntity implements ITickable {
    @Override
    public void update() {
        if (this.world.isRemote || this.world.getTotalWorldTime() % 2 != 0) return;
        IBlockState s = this.world.getBlockState(this.pos);
        if (!(s.getBlock() instanceof BlockGantryCarriage)) return;
        EnumFacing facing = s.getValue(BlockGantryCarriage.FACING);
        BlockPos shaftPos = this.pos.offset(facing.getOpposite());
        TileEntity te = this.world.getTileEntity(shaftPos);
        if (!(te instanceof TileEntityGantryShaft) || !((TileEntityGantryShaft) te).canAssembleOn()) return;
        // assemble() moves this very tile entity into the contraption and re-numbers its pos: keep ours first
        BlockPos here = this.pos.toImmutable();
        net.minecraft.world.World world = this.world;
        EnumFacing.Axis line = world.getBlockState(shaftPos).getValue(nl.melonstudios.create.block.actor.BlockGantryShaft.FACING).getAxis();
        EntityContraptionGantry e = new EntityContraptionGantry(world);
        ContraptionResult r = Contraption.assemble(e, here, shaftPos::equals, ContraptionAssembly.NO_CHECKER);
        if (r.hasFailed()) return;
        e.init(r.getContraption(), here, facing, line);
        world.spawnEntity(e);
        world.playSound(null, here, SoundInit.contraption_assemble, SoundCategory.BLOCKS, 1.0F, 1.0F);
    }
}
