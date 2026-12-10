package nl.melonstudios.create.tesr.actor;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockRender;
import nl.melonstudios.create.block.actor.BlockMechanicalPump;
import nl.melonstudios.create.tesr.TESRKineticBase;
import nl.melonstudios.create.tileentity.actor.TileEntityMechanicalPump;
import nl.melonstudios.create.util.EnumRenderPart;

/** spins the pump's cog about the flow axis (Create PumpRenderer: cog partial faces the pump's FACING) */
@SideOnly(Side.CLIENT)
public class TESRMechanicalPump extends TESRKineticBase<TileEntityMechanicalPump> {
    @Override
    protected void render(TileEntityMechanicalPump te, float pt, float alpha) {
        EnumFacing facing = te.getState().getValue(BlockMechanicalPump.FACING);
        IBlockState s = BlockRender.byEnum(EnumRenderPart.getPumpCog(facing));
        EnumFacing.Axis axis = facing.getAxis();
        this.spinModel(te, pt, axis, this.mc.getBlockRendererDispatcher().getModelForState(s), s, 1.0F);
    }
}
