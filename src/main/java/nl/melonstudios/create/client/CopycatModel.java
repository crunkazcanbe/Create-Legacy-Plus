package nl.melonstudios.create.client;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.block.model.ItemOverrideList;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraftforge.client.event.ColorHandlerEvent;
import net.minecraftforge.client.event.ModelBakeEvent;
import net.minecraftforge.common.property.IExtendedBlockState;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import nl.melonstudios.create.block.deco.BlockCopycat;
import nl.melonstudios.create.init.BlockInit;
import org.apache.commons.lang3.tuple.Pair;

import javax.annotation.Nullable;
import javax.vecmath.Matrix4f;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Copycat rendering (after Create's CopycatModel / CopycatPanelModel / CopycatStepModel and BakedQuadHelper, MIT,
 * simibubi): the material block's own baked quads, each face moved onto the copycat box's matching face and cropped to
 * it, with the UVs cropped along. Empty copycats keep their normal model. Tints (grass, leaves) follow the material.
 */
@Mod.EventBusSubscriber(modid = "create", value = Side.CLIENT)
public final class CopycatModel implements IBakedModel {
    private final IBakedModel empty;
    private final Map<Pair<IBlockState, IBlockState>, List<BakedQuad>[]> cache = new ConcurrentHashMap<>();

    private CopycatModel(IBakedModel empty) { this.empty = empty; }

    @SubscribeEvent
    public static void bake(ModelBakeEvent event) {
        for (ModelResourceLocation key : new ArrayList<>(event.getModelRegistry().getKeys())) {
            if (!"create".equals(key.getResourceDomain()) || "inventory".equals(key.getVariant())) continue;
            String p = key.getResourcePath();
            if (p.equals("copycat_panel") || p.equals("copycat_step") || p.equals("copycat_bars") || p.equals("copycat_headstock") || p.equals("slippery_copycat"))
                event.getModelRegistry().putObject(key, new CopycatModel(event.getModelRegistry().getObject(key)));
        }
    }

    @SubscribeEvent
    public static void colors(ColorHandlerEvent.Block event) {
        event.getBlockColors().registerBlockColorHandler((state, world, pos, tint) -> {
            if (world == null || pos == null) return -1;
            IBlockState m = BlockCopycat.material(world, pos);
            return m == null ? -1 : Minecraft.getMinecraft().getBlockColors().colorMultiplier(m, world, pos, tint);
        }, BlockInit.COPYCAT_PANEL, BlockInit.COPYCAT_STEP, BlockInit.COPYCAT_BARS, nl.melonstudios.create.loconautics.LocoExtras.COPYCAT_HEADSTOCK);
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<BakedQuad> getQuads(@Nullable IBlockState state, @Nullable EnumFacing side, long rand) {
        if (!(state instanceof IExtendedBlockState) || !(state.getBlock() instanceof BlockCopycat))
            return this.empty.getQuads(state, side, rand);
        IBlockState material = ((IExtendedBlockState) state).getValue(BlockCopycat.MATERIAL);
        if (material == null) return this.empty.getQuads(state, side, rand);
        IBlockState clean = ((IExtendedBlockState) state).getClean();
        List<BakedQuad>[] lists = this.cache.computeIfAbsent(Pair.of(clean, material), k -> build(material, ((BlockCopycat) clean.getBlock()).boxes(clean)));
        return lists[side == null ? 6 : side.getIndex()];
    }

    @SuppressWarnings("unchecked")
    private static List<BakedQuad>[] build(IBlockState material, List<AxisAlignedBB> boxes) {
        List<BakedQuad>[] out = new List[7];
        for (int i = 0; i < 7; i++) out[i] = new ArrayList<>();
        IBakedModel model = Minecraft.getMinecraft().getBlockRendererDispatcher().getModelForState(material);
        List<BakedQuad> all = new ArrayList<>();
        for (EnumFacing f : EnumFacing.VALUES) all.addAll(model.getQuads(material, f, 0));
        all.addAll(model.getQuads(material, null, 0));
        for (AxisAlignedBB box : boxes) {
        double[] min = {box.minX, box.minY, box.minZ}, max = {box.maxX, box.maxY, box.maxZ};
        for (BakedQuad q : all) {
            EnumFacing d = q.getFace();
            BakedQuad c = crop(q, d, min, max);
            if (c == null) continue;
            int a = d.getAxis().ordinal();
            double plane = d.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE ? max[a] : min[a];
            boolean outer = plane < 1e-4 || plane > 1 - 1e-4;
            out[outer ? d.getIndex() : 6].add(c);
        }
        }
        for (int i = 0; i < 7; i++) out[i] = Collections.unmodifiableList(out[i]);
        return out;
    }

    /** move a material quad onto the box face of its direction and crop it (and its UVs) to the box */
    @Nullable
    private static BakedQuad crop(BakedQuad q, EnumFacing d, double[] min, double[] max) {
        VertexFormat fmt = q.getFormat();
        int stride = fmt.getIntegerSize();
        int uvOff = fmt.getUvOffsetById(0) / 4;
        int[] data = q.getVertexData().clone();
        int n = d.getAxis().ordinal();
        int a = (n + 1) % 3, b = (n + 2) % 3;
        float[][] pos = new float[4][3];
        float[] u = new float[4], v = new float[4];
        for (int i = 0; i < 4; i++) {
            for (int k = 0; k < 3; k++) pos[i][k] = Float.intBitsToFloat(data[i * stride + k]);
            u[i] = Float.intBitsToFloat(data[i * stride + uvOff]);
            v[i] = Float.intBitsToFloat(data[i * stride + uvOff + 1]);
        }
        double[] gu = gradient(pos, u, a, b), gv = gradient(pos, v, a, b);
        if (gu == null || gv == null) return null;
        double shift = d.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE ? max[n] - 1 : min[n];
        float a0 = Float.MAX_VALUE, a1 = -Float.MAX_VALUE, b0 = Float.MAX_VALUE, b1 = -Float.MAX_VALUE;
        for (int i = 0; i < 4; i++) {
            float na = (float) Math.max(min[a], Math.min(max[a], pos[i][a]));
            float nb = (float) Math.max(min[b], Math.min(max[b], pos[i][b]));
            float nu = (float) (u[i] + gu[0] * (na - pos[i][a]) + gu[1] * (nb - pos[i][b]));
            float nv = (float) (v[i] + gv[0] * (na - pos[i][a]) + gv[1] * (nb - pos[i][b]));
            pos[i][a] = na;
            pos[i][b] = nb;
            pos[i][n] = (float) (pos[i][n] + shift);
            a0 = Math.min(a0, na); a1 = Math.max(a1, na); b0 = Math.min(b0, nb); b1 = Math.max(b1, nb);
            for (int k = 0; k < 3; k++) data[i * stride + k] = Float.floatToRawIntBits(pos[i][k]);
            data[i * stride + uvOff] = Float.floatToRawIntBits(nu);
            data[i * stride + uvOff + 1] = Float.floatToRawIntBits(nv);
        }
        if (a1 - a0 < 1e-4 || b1 - b0 < 1e-4) return null;
        return new BakedQuad(data, q.getTintIndex(), d, q.getSprite(), q.shouldApplyDiffuseLighting(), fmt);
    }

    /** d(value)/da and d(value)/db over the quad's plane (UVs are affine on an axis-aligned quad) */
    @Nullable
    private static double[] gradient(float[][] p, float[] val, int a, int b) {
        for (int j = 2; j < 4; j++) {
            double a1 = p[1][a] - p[0][a], b1 = p[1][b] - p[0][b];
            double a2 = p[j][a] - p[0][a], b2 = p[j][b] - p[0][b];
            double det = a1 * b2 - b1 * a2;
            if (Math.abs(det) < 1e-9) continue;
            double v1 = val[1] - val[0], v2 = val[j] - val[0];
            return new double[]{(v1 * b2 - b1 * v2) / det, (a1 * v2 - v1 * a2) / det};
        }
        return null;
    }

    @Override public boolean isAmbientOcclusion() { return this.empty.isAmbientOcclusion(); }
    @Override public boolean isGui3d() { return this.empty.isGui3d(); }
    @Override public boolean isBuiltInRenderer() { return false; }
    @Override public TextureAtlasSprite getParticleTexture() { return this.empty.getParticleTexture(); }
    @Override public ItemOverrideList getOverrides() { return this.empty.getOverrides(); }
    @Override public ItemCameraTransforms getItemCameraTransforms() { return this.empty.getItemCameraTransforms(); }
    @Override public Pair<? extends IBakedModel, Matrix4f> handlePerspective(ItemCameraTransforms.TransformType t) { return this.empty.handlePerspective(t); }
}
