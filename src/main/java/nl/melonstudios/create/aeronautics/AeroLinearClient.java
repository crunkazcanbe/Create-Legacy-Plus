package nl.melonstudios.create.aeronautics;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockKineticDirectionalBase;
import nl.melonstudios.create.tesr.TESRKineticBase;
import nl.melonstudios.create.tileentity.TileEntityKinetic;

/** renderers for AeroLinear: spinning shafts, the cylinder's rod */
@SideOnly(Side.CLIENT)
final class AeroLinearClient {
    private AeroLinearClient() { }

    static void register() {
        ClientRegistry.bindTileEntitySpecialRenderer(AeroLinear.PortTE.class, new BackShaft<>());
        ClientRegistry.bindTileEntitySpecialRenderer(AeroLinear.AnchorTE.class, new BackShaft<>());
        ClientRegistry.bindTileEntitySpecialRenderer(AeroLinear.ConverterTE.class, new BackShaft<>());
        ClientRegistry.bindTileEntitySpecialRenderer(AeroLinear.GyroTE.class, new ThroughShaft());
        ClientRegistry.bindTileEntitySpecialRenderer(AeroLinear.CylinderTE.class, new CylinderRenderer());
    }

    static EnumFacing facing(IBlockState s) {
        return s.getPropertyKeys().contains(BlockKineticDirectionalBase.FACING) ? s.getValue(BlockKineticDirectionalBase.FACING) : EnumFacing.UP;
    }

    /** the half shaft at the back (the input side) */
    static final class BackShaft<T extends TileEntityKinetic> extends TESRKineticBase<T> {
        @Override
        protected void render(T te, float pt, float alpha) {
            EnumFacing back = facing(te.getState()).getOpposite();
            this.spinHalfShaft(te, te.getSpeed(), back, pt);
        }
    }

    static final class ThroughShaft extends TESRKineticBase<AeroLinear.GyroTE> {
        @Override
        protected void render(AeroLinear.GyroTE te, float pt, float alpha) {
            EnumFacing f = facing(te.getState());
            this.spinHalfShaft(te, te.getSpeed(), f, pt);
            this.spinHalfShaft(te, te.getSpeed(), f.getOpposite(), pt);
        }
    }

    /** rearmost block: the input shaft; front block: the rod out to the head, `ext` blocks long */
    static final class CylinderRenderer extends TESRKineticBase<AeroLinear.CylinderTE> {
        @Override
        protected void render(AeroLinear.CylinderTE te, float pt, float alpha) {
            IBlockState s = te.getState();
            if (!(s.getBlock() instanceof AeroLinear.Cylinder)) return;
            EnumFacing f = s.getValue(BlockKineticDirectionalBase.FACING);
            IBlockState behind = te.getWorld().getBlockState(te.getPos().offset(f.getOpposite()));
            if (!(behind.getBlock() instanceof AeroLinear.Cylinder && behind.getValue(BlockKineticDirectionalBase.FACING) == f))
                this.spinHalfShaft(te, te.getSpeed(), f.getOpposite(), pt);
            double ext = te.ext;
            if (!s.getValue(AeroLinear.EXTENDED) || ext < 0.01) return;
            GlStateManager.pushMatrix();
            GlStateManager.translate(0.5, 0.5, 0.5);
            switch (f) {                                         // turn +Y onto the facing
                case DOWN: GlStateManager.rotate(180, 1, 0, 0); break;
                case NORTH: GlStateManager.rotate(-90, 1, 0, 0); break;
                case SOUTH: GlStateManager.rotate(90, 1, 0, 0); break;
                case EAST: GlStateManager.rotate(-90, 0, 0, 1); break;
                case WEST: GlStateManager.rotate(90, 0, 0, 1); break;
                default: break;
            }
            GlStateManager.translate(-0.5, 12 / 16.0 - 0.5, -0.5);
            GlStateManager.scale(1, ext, 1);
            AeroClient.drawPart(AeroContent.CYLINDER_ROD.getDefaultState(), te);
            GlStateManager.popMatrix();
        }
    }
}
