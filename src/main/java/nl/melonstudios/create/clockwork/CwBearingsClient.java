package nl.melonstudios.create.clockwork;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockKineticDirectionalBase;
import nl.melonstudios.create.block.BlockPistonPole;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.tesr.TESRKineticBase;

/** Clockwork port, phase 3 client: the phys bearing / piston shafts and the piston's poles (copter + jury-rigged use CwClient's PropRenderer). */
@Mod.EventBusSubscriber(value = Side.CLIENT, modid = "create")
@SideOnly(Side.CLIENT)
public final class CwBearingsClient {
    private CwBearingsClient() { }

    @SubscribeEvent
    public static void models(ModelRegistryEvent event) {
        if (!ClockworkInit.enabled()) return;
        ClientRegistry.bindTileEntitySpecialRenderer(CwPhys.PhysBearingTE.class, new BearingRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(CwPhys.PistonTE.class, new PistonRenderer());
    }

    static final class BearingRenderer extends TESRKineticBase<CwPhys.PhysBearingTE> {
        @Override
        protected void render(CwPhys.PhysBearingTE te, float pt, float alpha) {
            IBlockState s = te.getState();
            if (!(s.getBlock() instanceof CwPhys.PhysBearing)) return;
            this.spinHalfShaft(te, te.getSpeed(), s.getValue(BlockKineticDirectionalBase.FACING).getOpposite(), pt);
        }
    }

    /** back shaft + extension poles from the piston's top to its (moving) head */
    static final class PistonRenderer extends TESRKineticBase<CwPhys.PistonTE> {
        @Override
        protected void render(CwPhys.PistonTE te, float pt, float alpha) {
            IBlockState s = te.getState();
            if (!(s.getBlock() instanceof CwPhys.PhysPiston)) return;
            EnumFacing f = s.getValue(BlockKineticDirectionalBase.FACING);
            this.spinHalfShaft(te, te.getSpeed(), f.getOpposite(), pt);
            float e = te.shownExtOld + (te.shownExt - te.shownExtOld) * pt;
            if (e < 0.02F) return;
            IBlockState pole = BlockInit.PISTON_POLE.getDefaultState().withProperty(BlockPistonPole.AXIS, f.getAxis());
            IBakedModel m = this.mc.getBlockRendererDispatcher().getModelForState(pole);
            float ax = Math.abs(f.getFrontOffsetX()), ay = Math.abs(f.getFrontOffsetY()), az = Math.abs(f.getFrontOffsetZ());
            boolean positive = f.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE;
            for (float done = 0; done < e; done += 1) {
                float len = Math.min(1, e - done);
                float start = 0.75F + done;                                   // the head plate starts in the top quarter
                float c = (positive ? start + len / 2 : 1 - start - len / 2) - 0.5F;   // segment centre along the axis
                GlStateManager.pushMatrix();
                GlStateManager.translate(ax * c + 0.5, ay * c + 0.5, az * c + 0.5);
                GlStateManager.scale(ax > 0 ? len : 1, ay > 0 ? len : 1, az > 0 ? len : 1);
                GlStateManager.translate(-0.5, -0.5, -0.5);
                this.renderBakedModel(1.0F, m, pole);
                GlStateManager.popMatrix();
            }
        }
    }
}
