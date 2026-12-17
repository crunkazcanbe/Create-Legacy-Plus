package nl.melonstudios.create.nuclear;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.block.statemap.StateMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import nl.melonstudios.create.CreateLegacy;
import org.lwjgl.opengl.GL11;

/** client: item models, nozzle mode in the model, the turbine's spinning fan faces */
@Mod.EventBusSubscriber(value = Side.CLIENT, modid = "create")
public final class NucClient {
    private NucClient() { }

    @SubscribeEvent
    public static void models(ModelRegistryEvent e) {
        for (Item i : Nuclear.ITEMS) CreateLegacy.proxy.setItemModel(i);
        ClientRegistry.bindTileEntitySpecialRenderer(NucTiles.TurbineTE.class, new Fan());
    }

    /** the 3x3 fan disc on both open ends of a turbine stack */
    static final class Fan extends TileEntitySpecialRenderer<NucTiles.TurbineTE> {
        static final ResourceLocation TEX = new ResourceLocation("create", "textures/block/nuclear/turbine_fan.png");

        @Override public boolean isGlobalRenderer(NucTiles.TurbineTE te) { return true; }

        @Override
        public void render(NucTiles.TurbineTE te, double x, double y, double z, float pt, int destroyStage, float alpha) {
            IBlockState st = te.getState();   // (Ponder scenes render tiles without a world state)
            if (!(st.getBlock() instanceof NucBlocks.Turbine)) return;
            EnumFacing.Axis a = st.getValue(NucBlocks.Turbine.AXIS);
            long time = te.getWorld() == null ? 0 : te.getWorld().getTotalWorldTime();
            float ang = ((time % 7200) + pt) * te.getSpeed() * 0.3f;
            for (EnumFacing.AxisDirection d : EnumFacing.AxisDirection.values()) {
                EnumFacing f = EnumFacing.getFacingFromAxis(d, a);
                TileEntity n = te.getWorld() == null ? null : te.getWorld().getTileEntity(te.getPos().offset(f));
                if (n instanceof NucTiles.TurbineTE) continue;
                BlockPos lp = te.getPos().offset(f);
                int light = te.getWorld() == null ? 0xF000F0 : te.getWorld().getCombinedLight(lp, 0);
                OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, light % 65536, light / 65536f);
                GlStateManager.pushMatrix();
                GlStateManager.translate(x + 0.5, y + 0.5, z + 0.5);
                switch (f) {   // turn the disc (drawn facing +Z) to face f
                    case NORTH: GlStateManager.rotate(180, 0, 1, 0); break;
                    case EAST: GlStateManager.rotate(90, 0, 1, 0); break;
                    case WEST: GlStateManager.rotate(-90, 0, 1, 0); break;
                    case UP: GlStateManager.rotate(-90, 1, 0, 0); break;
                    case DOWN: GlStateManager.rotate(90, 1, 0, 0); break;
                    default:
                }
                GlStateManager.translate(0, 0, 0.503);
                GlStateManager.rotate(f.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE ? ang : -ang, 0, 0, 1);
                this.bindTexture(TEX);
                GlStateManager.disableLighting();
                GlStateManager.enableAlpha(); GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1f);
                GlStateManager.color(1, 1, 1, 1);
                BufferBuilder b = Tessellator.getInstance().getBuffer();
                b.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
                b.pos(-1.5, -1.5, 0).tex(0, 1).endVertex(); b.pos(1.5, -1.5, 0).tex(1, 1).endVertex();
                b.pos(1.5, 1.5, 0).tex(1, 0).endVertex(); b.pos(-1.5, 1.5, 0).tex(0, 0).endVertex();
                Tessellator.getInstance().draw();
                GlStateManager.enableLighting();
                GlStateManager.popMatrix();
            }
        }
    }
}
