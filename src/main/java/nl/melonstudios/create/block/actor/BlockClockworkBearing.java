package nl.melonstudios.create.block.actor;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import nl.melonstudios.create.tileentity.actor.TileEntityClockworkBearing;

import javax.annotation.Nullable;

/** Clockwork Bearing (Create, art from Create): glue a hand to it and it tells the time. */
public class BlockClockworkBearing extends BlockBearing {
    @Nullable
    @Override
    public TileEntity createNewTileEntity(World worldIn, int meta) { return new TileEntityClockworkBearing(); }
}
