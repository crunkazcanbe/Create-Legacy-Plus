package nl.melonstudios.create.engines;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.statemap.StateMap;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.Vec3i;
import net.minecraftforge.client.event.ModelBakeEvent;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.model.IModel;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.client.model.ModelLoaderRegistry;
import net.minecraftforge.fluids.BlockFluidBase;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import nl.melonstudios.create.CreateLegacy;
import nl.melonstudios.create.block.BlockKineticRotatedPillarBase;
import nl.melonstudios.create.tesr.TESRKineticBase;
import nl.melonstudios.create.tileentity.TileEntityKinetic;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** client side of the engines: item models, the turning cranks and cams, pistons and rods that follow their crank pin */
@Mod.EventBusSubscriber(value = Side.CLIENT, modid = "create")
public final class EngClient {
    private EngClient() { }

    static final Map<String, IBakedModel> MODELS = new HashMap<>();
    private static final String[] PARTS = {"crankshaft/block", "crank_throw/block", "light_crank_throw/block", "heavy_crank_throw/block", "camshaft/block",
            "cam_lobe/block", "cast_flywheel/block", "cylinder/piston", "cylinder/forged_piston", "cylinder/rod", "balanced_crank_throw/block",
            "crank_throw/split_hub", "crank_throw/split_low", "crank_throw/split_high", "light_crank_throw/split_hub", "light_crank_throw/split_low",
            "light_crank_throw/split_high", "heavy_crank_throw/split_hub", "heavy_crank_throw/split_low", "heavy_crank_throw/split_high",
            "balanced_crank_throw/split_hub", "balanced_crank_throw/split_low", "balanced_crank_throw/split_high"};
    private static final String[] THROWS = {"crankshaft", "crank_throw", "light_crank_throw", "heavy_crank_throw", "balanced_crank_throw"};
    static final Spin SPIN = new Spin();

    @SubscribeEvent
    public static void models(ModelRegistryEvent e) {
        for (Item i : Engines.ITEMS) CreateLegacy.proxy.setItemModel(i);
        for (Block b : Engines.FLUID_BLOCKS) ModelLoader.setCustomStateMapper(b, new StateMap.Builder().ignore(BlockFluidBase.LEVEL).build());
        ClientRegistry.bindTileEntitySpecialRenderer(EngTiles.CrankTE.class, SPIN);
        ClientRegistry.bindTileEntitySpecialRenderer(EngTiles.CamTE.class, new Spin());
        ClientRegistry.bindTileEntitySpecialRenderer(EngTiles.CastFlyTE.class, new Spin());
        ClientRegistry.bindTileEntitySpecialRenderer(EngTiles.CylTE.class, new Pistons());
    }

    @SubscribeEvent
    public static void bake(ModelBakeEvent e) {
        for (String p : PARTS) {
            try {
                IModel m = ModelLoaderRegistry.getModel(new ResourceLocation("create", "block/engines/" + p));
                MODELS.put(p, m.bake(m.getDefaultState(), DefaultVertexFormats.ITEM, ModelLoader.defaultTextureGetter()));
            } catch (Exception ex) {
                CreateLegacy.logger.warn("engine part model {}", p, ex);
            }
        }
    }

    static void draw(String part) {
        IBakedModel m = MODELS.get(part);
        if (m == null) return;
        for (EnumFacing f : EnumFacing.VALUES) quads(m.getQuads(null, f, 0));
        quads(m.getQuads(null, null, 0));
    }
    private static void quads(List<BakedQuad> quads) {
        if (quads.isEmpty()) return;
        Tessellator t = Tessellator.getInstance();
        BufferBuilder b = t.getBuffer();
        b.begin(7, DefaultVertexFormats.ITEM);
        for (BakedQuad q : quads) {
            b.addVertexData(q.getVertexData());
            b.putColorRGB_F4(1, 1, 1);
            Vec3i n = q.getFace().getDirectionVec();
            b.putNormal(n.getX(), n.getY(), n.getZ());
        }
        t.draw();
    }
    /** into a part's model space (Y up), as its blockstate turns it */
    static void orient(int rx, int ry) {
        GlStateManager.translate(0.5, 0.5, 0.5);
        GlStateManager.rotate(-ry, 0, 1, 0);
        GlStateManager.rotate(-rx, 1, 0, 0);
        GlStateManager.translate(-0.5, -0.5, -0.5);
    }

    /** crankshafts, throws (pin at their throw angle), camshafts, lobes (at their lobe angle) and the cast flywheel */
    static final class Spin extends TESRKineticBase<TileEntityKinetic> {
        float angle(TileEntityKinetic te, EnumFacing.Axis axis, float pt) { return this.calculateAngle(te, axis, pt, 1.0F, true); }

        @Override
        protected void render(TileEntityKinetic te, float pt, float alpha) {
            IBlockState s = te.getState();   // (not the world's: Ponder scenes render tiles without one)
            Block b = s.getBlock();
            if (!s.getPropertyKeys().contains(BlockKineticRotatedPillarBase.AXIS)) return;
            EnumFacing.Axis axis = s.getValue(BlockKineticRotatedPillarBase.AXIS);
            float a = this.angle(te, axis, pt);
            String part;
            if (b instanceof EngBlocks.Crank) {
                int k = ((EngBlocks.Crank) b).kind;
                EngTiles.CrankTE ct = (EngTiles.CrankTE) te;
                part = THROWS[Math.min(k, THROWS.length - 1)] + "/block";
                a += ct.throwAngle;
                if (k > 0 && ct.splitPin) {   // a split throw: the hub at the throw angle, the two pins half the split angle either side
                    String t = THROWS[Math.min(k, THROWS.length - 1)];
                    float half = ct.splitAngle / 2f;
                    float[] at = {a, a - half, a + half};
                    String[] parts = {t + "/split_hub", t + "/split_low", t + "/split_high"};
                    for (int i = 0; i < 3; i++) {
                        GlStateManager.pushMatrix();
                        orient(EngTiles.rx(axis), EngTiles.ry(axis));
                        GlStateManager.translate(0.5, 0.5, 0.5);
                        GlStateManager.rotate(at[i], 0, 1, 0);
                        GlStateManager.translate(-0.5, -0.5, -0.5);
                        draw(parts[i]);
                        GlStateManager.popMatrix();
                    }
                    return;
                }
            } else if (b instanceof EngBlocks.Cam) {
                part = ((EngBlocks.Cam) b).lobe ? "cam_lobe/block" : "camshaft/block";
                a += (float) ((EngTiles.CamTE) te).lobeAngle;
            } else part = "cast_flywheel/block";
            GlStateManager.pushMatrix();
            orient(EngTiles.rx(axis), EngTiles.ry(axis));
            GlStateManager.translate(0.5, 0.5, 0.5);
            GlStateManager.rotate(a, 0, 1, 0);
            GlStateManager.translate(-0.5, -0.5, -0.5);
            draw(part);
            GlStateManager.popMatrix();
        }
    }

    /**
     * The piston and connecting rod of a cylinder: a slider-crank on the throw below it, the original's geometry
     * (4 px throw radius, 14 px rod; the piston model's origin is its wrist pin, the rod model's its big end).
     */
    static final class Pistons extends TileEntitySpecialRenderer<EngTiles.CylTE> {
        private static final double R = 4 / 16.0, L = 14 / 16.0;

        @Override
        public void render(EngTiles.CylTE te, double x, double y, double z, float pt, int destroyStage, float alpha) {
            if (te.piston == 0 && !te.rod) return;
            if (!(te.getBlockType() instanceof EngBlocks.Cylinder)) return;
            IBlockState s = te.getBlockType().getStateFromMeta(te.getBlockMetadata());
            EnumFacing f = s.getValue(EngBlocks.FACING);
            TileEntity below = te.getWorld().getTileEntity(te.getPos().offset(f.getOpposite()));
            double[] l = {0, -R, 0};   // not on a throw: parked at the bottom
            if (below instanceof EngTiles.CrankTE && below.getBlockType() instanceof EngBlocks.Crank && ((EngBlocks.Crank) below.getBlockType()).isThrow()) {
                EngTiles.CrankTE c = (EngTiles.CrankTE) below;
                EnumFacing.Axis axis = c.axis();
                if (axis != f.getAxis()) {
                    double a = Math.toRadians(SPIN.angle(c, axis, pt) + c.throwAngle + (c.splitPin ? EngineScan.share(te.getWorld(), c.getPos(), axis, f) * c.splitAngle : 0));
                    double[] v = EngTiles.toWorld(EngTiles.rx(axis), EngTiles.ry(axis), R * Math.sin(a), 0, R * Math.cos(a));
                    l = EngTiles.toModel(EngTiles.rx(f), EngTiles.ry(f), v[0], v[1], v[2]);
                }
            }
            double wrist = l[1] + Math.sqrt(L * L - l[0] * l[0] - l[2] * l[2]);   // above the crank centre, along the bore
            GlStateManager.pushMatrix();
            GlStateManager.translate(x, y, z);
            this.bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
            orient(EngTiles.rx(f), EngTiles.ry(f));
            if (te.piston > 0) {
                GlStateManager.pushMatrix();
                GlStateManager.translate(0, wrist - 0.5, 0);
                draw(te.piston == 2 ? "cylinder/forged_piston" : "cylinder/piston");
                GlStateManager.popMatrix();
            }
            if (te.rod) {
                GlStateManager.translate(0.5 + l[0], l[1] - 0.5, 0.5 + l[2]);
                double dy = wrist - l[1];
                if (Math.abs(l[0]) > Math.abs(l[2])) {   // the crank lies along the model's Z: the rod swings in X
                    GlStateManager.rotate((float) Math.toDegrees(Math.atan2(l[0], dy)), 0, 0, 1);
                    GlStateManager.rotate(90, 0, 1, 0);
                } else GlStateManager.rotate((float) Math.toDegrees(Math.atan2(-l[2], dy)), 1, 0, 0);
                GlStateManager.translate(-0.5, 0, -0.5);
                draw("cylinder/rod");
            }
            GlStateManager.popMatrix();
        }
    }
}
